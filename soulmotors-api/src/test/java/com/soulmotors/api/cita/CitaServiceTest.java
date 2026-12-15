package com.soulmotors.api.cita;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import com.soulmotors.api.cita.dto.ActualizarEstadoCitaRequest;
import com.soulmotors.api.cita.dto.CitaDto;
import com.soulmotors.api.cita.dto.CitaRequest;
import com.soulmotors.api.cliente.Cliente;
import com.soulmotors.api.cliente.ClienteRepository;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.moto.Vehiculo;
import com.soulmotors.api.moto.VehiculoRepository;
import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

@ExtendWith(MockitoExtension.class)
class CitaServiceTest {

    @Mock
    private CitaRepository citaRepository;

    @Mock
    private ClienteRepository clienteRepository;

    @Mock
    private VehiculoRepository vehiculoRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private EntityManager entityManager;

    @Mock
    private Query nativeQuery;

    @InjectMocks
    private CitaService citaService;

    private Usuario vendedor;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(citaService, "entityManager", entityManager);

        vendedor = crearUsuario(7L, "Vendedor Test", "vendedor@soulmotors.co", Rol.VENDEDOR);
        autenticar(vendedor);

        lenient().when(entityManager.createNativeQuery(any(String.class))).thenReturn(nativeQuery);
        lenient().when(nativeQuery.setParameter(any(String.class), any())).thenReturn(nativeQuery);
        lenient().when(nativeQuery.getSingleResult()).thenReturn(1L);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Usuario crearUsuario(Long id, String nombre, String correo, Rol rol) {
        Usuario u = BeanUtils.instantiateClass(Usuario.class);
        ReflectionTestUtils.setField(u, "id", id);
        ReflectionTestUtils.setField(u, "nombre", nombre);
        ReflectionTestUtils.setField(u, "correo", correo);
        ReflectionTestUtils.setField(u, "rol", rol);
        ReflectionTestUtils.setField(u, "activo", true);
        lenient().when(usuarioRepository.findByCorreoOrUsername(correo)).thenReturn(Optional.of(u));
        return u;
    }

    private void autenticar(Usuario u) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        u.getCorreo(),
                        "token",
                        List.of(new SimpleGrantedAuthority("ROLE_" + u.getRol().name()))
                )
        );
    }

    @Test
    void crear_conVehiculoVinculado_autocompletaDatosRealesYFuerzaEstadoProgramada() {
        Cliente cliente = new Cliente("1001234567", "Carlos P\u00e9rez", "3001112233");
        ReflectionTestUtils.setField(cliente, "id", 10L);

        Vehiculo vehiculo = new Vehiculo(cliente, "abc-12d", "Yamaha", "FZ 25");
        ReflectionTestUtils.setField(vehiculo, "id", 20L);

        LocalDate fecha = LocalDate.of(2026, 12, 15);
        LocalTime hora = LocalTime.of(9, 30);

        when(clienteRepository.findById(10L)).thenReturn(Optional.of(cliente));
        when(vehiculoRepository.findById(20L)).thenReturn(Optional.of(vehiculo));
        when(citaRepository.existsByPlacaIgnoreCaseAndFechaAndHoraAndEstadoNot("ABC12D", fecha, hora, EstadoCita.CANCELADA)).thenReturn(false);
        when(citaRepository.saveAndFlush(any(Cita.class))).thenAnswer(inv -> {
            Cita c = inv.getArgument(0);
            ReflectionTestUtils.setField(c, "id", 99L);
            return c;
        });

        CitaRequest req = new CitaRequest(
                10L,
                20L,
                null,
                fecha,
                hora,
                null,
                null,
                "COMPLETADA",
                "Cambio de aceite"
        );

        CitaDto res = citaService.crear(req);

        assertEquals(99L, res.id());
        assertEquals(10L, res.clienteId());
        assertEquals("Carlos P\u00e9rez", res.clienteNombre());
        assertEquals(20L, res.vehiculoId());
        assertEquals("Yamaha FZ 25", res.moto());
        assertEquals("ABC12D", res.placa());
        assertEquals("09:30", res.hora());
        assertEquals("PROGRAMADA", res.estado());
        verify(nativeQuery).setParameter("uid", "7");
    }

    @Test
    void crear_citaDuplicadaMismaPlacaFechaYHora_lanzaConflicto() {
        Cliente cliente = new Cliente("1001234567", "Carlos P\u00e9rez", "3001112233");
        ReflectionTestUtils.setField(cliente, "id", 10L);

        LocalDate fecha = LocalDate.of(2026, 12, 15);
        LocalTime hora = LocalTime.of(9, 30);

        Cita existente = new Cita(
                cliente, null, "Carlos P\u00e9rez", fecha, hora,
                "Yamaha FZ 25", "ABC12D", EstadoCita.PROGRAMADA, null
        );
        ReflectionTestUtils.setField(existente, "id", 44L);

        when(clienteRepository.findById(10L)).thenReturn(Optional.of(cliente));
        when(citaRepository.existsByPlacaIgnoreCaseAndFechaAndHoraAndEstadoNot("ABC12D", fecha, hora, EstadoCita.CANCELADA)).thenReturn(true);

        CitaRequest req = new CitaRequest(
                10L,
                null,
                "Carlos P\u00e9rez",
                fecha,
                hora,
                "Yamaha FZ 25",
                "abc-12d",
                null,
                null
        );

        assertThrows(ConflictoException.class, () -> citaService.crear(req));
        verify(citaRepository, never()).saveAndFlush(any());
    }

    @Test
    void crear_dataIntegrityNoRelacionadaConDuplicidad_sePropagaSinEnmascarar() {
        Cliente cliente = new Cliente("1001234567", "Carlos P\u00e9rez", "3001112233");
        ReflectionTestUtils.setField(cliente, "id", 10L);

        LocalDate fecha = LocalDate.of(2026, 12, 15);
        LocalTime hora = LocalTime.of(9, 30);

        when(clienteRepository.findById(10L)).thenReturn(Optional.of(cliente));
        when(citaRepository.existsByPlacaIgnoreCaseAndFechaAndHoraAndEstadoNot("ABC12D", fecha, hora, EstadoCita.CANCELADA)).thenReturn(false);
        when(citaRepository.saveAndFlush(any(Cita.class))).thenThrow(
                new DataIntegrityViolationException("fk_cita_cliente", new SQLException("violates foreign key", "23503"))
        );

        CitaRequest req = new CitaRequest(
                10L, null, "Carlos P\u00e9rez", fecha, hora, "Yamaha FZ 25", "ABC12D", null, null
        );

        assertThrows(DataIntegrityViolationException.class, () -> citaService.crear(req));
    }

    @Test
    void crear_vehiculoDeOtroCliente_lanzaConflicto() {
        Cliente cliente1 = new Cliente("1001234567", "Carlos P\u00e9rez", "3001112233");
        ReflectionTestUtils.setField(cliente1, "id", 10L);

        Cliente cliente2 = new Cliente("1009998887", "Ana G\u00f3mez", "3004445566");
        ReflectionTestUtils.setField(cliente2, "id", 11L);

        Vehiculo vehiculoAjeno = new Vehiculo(cliente2, "XYZ99A", "Honda", "CB 190R");
        ReflectionTestUtils.setField(vehiculoAjeno, "id", 30L);

        when(clienteRepository.findById(10L)).thenReturn(Optional.of(cliente1));
        when(vehiculoRepository.findById(30L)).thenReturn(Optional.of(vehiculoAjeno));

        CitaRequest req = new CitaRequest(
                10L,
                30L,
                "Carlos P\u00e9rez",
                LocalDate.of(2026, 12, 15),
                LocalTime.of(10, 0),
                "Honda CB 190R",
                "XYZ99A",
                null,
                null
        );

        assertThrows(ConflictoException.class, () -> citaService.crear(req));
    }

    @Test
    void crear_placaConFormatoInvalido_lanzaIllegalArgument() {
        Cliente cliente = new Cliente("1001234567", "Carlos P\u00e9rez", "3001112233");
        ReflectionTestUtils.setField(cliente, "id", 10L);
        when(clienteRepository.findById(10L)).thenReturn(Optional.of(cliente));

        CitaRequest req = new CitaRequest(
                10L,
                null,
                "Carlos P\u00e9rez",
                LocalDate.of(2026, 12, 15),
                LocalTime.of(10, 0),
                "Yamaha FZ 25",
                "INVALIDA",
                null,
                null
        );

        assertThrows(IllegalArgumentException.class, () -> citaService.crear(req));
    }

    @Test
    void gerente_intentandoCrearActualizarOCambiarEstado_lanzaAccessDenied() {
        Usuario gerente = crearUsuario(3L, "Gerente", "gerente@soulmotors.co", Rol.GERENTE);
        autenticar(gerente);

        CitaRequest req = new CitaRequest(
                10L,
                null,
                "Carlos P\u00e9rez",
                LocalDate.of(2026, 12, 15),
                LocalTime.of(11, 0),
                "Yamaha MT-03",
                "PQR78F",
                null,
                null
        );

        assertThrows(AccessDeniedException.class, () -> citaService.crear(req));
        assertThrows(AccessDeniedException.class, () -> citaService.actualizar(50L, req));
        assertThrows(AccessDeniedException.class,
                () -> citaService.cambiarEstado(50L, new ActualizarEstadoCitaRequest("CONFIRMADA", null)));
    }

    @Test
    void cambiarEstado_enCitaCompletadaOCancelada_bloqueaInclusoConMismoEstadoYObservaciones() {
        Cliente cliente = new Cliente("1001234567", "Carlos P\u00e9rez", "3001112233");
        ReflectionTestUtils.setField(cliente, "id", 10L);

        Cita citaCompletada = new Cita(
                cliente, null, "Carlos P\u00e9rez", LocalDate.of(2026, 12, 14),
                LocalTime.of(8, 0), "Pulsar NS200", "MNO45E", EstadoCita.COMPLETADA, "Obs inicial"
        );
        ReflectionTestUtils.setField(citaCompletada, "id", 50L);

        Cita citaCancelada = new Cita(
                cliente, null, "Carlos P\u00e9rez", LocalDate.of(2026, 12, 14),
                LocalTime.of(10, 0), "Pulsar NS200", "MNO45E", EstadoCita.CANCELADA, "Cancelada"
        );
        ReflectionTestUtils.setField(citaCancelada, "id", 51L);

        when(citaRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(citaCompletada));
        when(citaRepository.findByIdForUpdate(51L)).thenReturn(Optional.of(citaCancelada));

        assertThrows(ConflictoException.class,
                () -> citaService.cambiarEstado(50L, new ActualizarEstadoCitaRequest("COMPLETADA", "Intentando editar")));
        assertThrows(ConflictoException.class,
                () -> citaService.cambiarEstado(51L, new ActualizarEstadoCitaRequest("CANCELADA", "Intentando editar")));

        assertEquals("Obs inicial", citaCompletada.getObservaciones());
        assertEquals("Cancelada", citaCancelada.getObservaciones());
        verify(citaRepository, never()).saveAndFlush(any());
    }

    @Test
    void mecanico_noPuedeModificarObservacionesEnEstadoProgramadaNiCancelar() {
        Usuario mecanico = crearUsuario(4L, "Mec\u00e1nico", "mecanico@soulmotors.co", Rol.MECANICO);
        autenticar(mecanico);

        Cliente cliente = new Cliente("1001234567", "Carlos P\u00e9rez", "3001112233");
        ReflectionTestUtils.setField(cliente, "id", 10L);

        Cita citaProgramada = new Cita(
                cliente, null, "Carlos P\u00e9rez", LocalDate.of(2026, 12, 15),
                LocalTime.of(9, 0), "Yamaha FZ 25", "ABC12D", EstadoCita.PROGRAMADA, "Original"
        );
        ReflectionTestUtils.setField(citaProgramada, "id", 50L);

        Cita citaCerrada = new Cita(
                cliente, null, "Carlos P\u00e9rez", LocalDate.of(2026, 12, 14),
                LocalTime.of(9, 0), "Yamaha FZ 25", "ABC12D", EstadoCita.COMPLETADA, "Cerrada"
        );
        ReflectionTestUtils.setField(citaCerrada, "id", 52L);

        when(citaRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(citaProgramada));
        when(citaRepository.findByIdForUpdate(52L)).thenReturn(Optional.of(citaCerrada));
        when(citaRepository.saveAndFlush(any(Cita.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThrows(AccessDeniedException.class,
                () -> citaService.cambiarEstado(50L, new ActualizarEstadoCitaRequest("PROGRAMADA", "Alterando obs")));
        assertThrows(AccessDeniedException.class,
                () -> citaService.cambiarEstado(50L, new ActualizarEstadoCitaRequest("CANCELADA", "No vino")));
        assertThrows(AccessDeniedException.class,
                () -> citaService.cambiarEstado(52L, new ActualizarEstadoCitaRequest("CANCELADA", "Cerrada")));

        CitaDto enAtencion = citaService.cambiarEstado(50L, new ActualizarEstadoCitaRequest("EN_ATENCION", "En bah\u00eda 1"));
        assertEquals("EN_ATENCION", enAtencion.estado());

        CitaDto completada = citaService.cambiarEstado(50L, new ActualizarEstadoCitaRequest("COMPLETADA", "Listo"));
        assertEquals("COMPLETADA", completada.estado());
    }

    @Test
    void actualizar_citaCompletadaOCancelada_lanzaConflictoParaPreservarHistorial() {
        Cliente cliente = new Cliente("1001234567", "Carlos P\u00e9rez", "3001112233");
        ReflectionTestUtils.setField(cliente, "id", 10L);

        Cita citaCompletada = new Cita(
                cliente, null, "Carlos P\u00e9rez", LocalDate.of(2026, 12, 14),
                LocalTime.of(8, 0), "Pulsar NS200", "MNO45E", EstadoCita.COMPLETADA, null
        );
        ReflectionTestUtils.setField(citaCompletada, "id", 50L);

        Cita citaCancelada = new Cita(
                cliente, null, "Carlos P\u00e9rez", LocalDate.of(2026, 12, 14),
                LocalTime.of(10, 0), "Pulsar NS200", "MNO45E", EstadoCita.CANCELADA, null
        );
        ReflectionTestUtils.setField(citaCancelada, "id", 51L);

        when(clienteRepository.findById(10L)).thenReturn(Optional.of(cliente));
        when(citaRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(citaCompletada));
        when(citaRepository.findByIdForUpdate(51L)).thenReturn(Optional.of(citaCancelada));

        CitaRequest req = new CitaRequest(
                10L, null, "Carlos P\u00e9rez", LocalDate.of(2026, 12, 16),
                LocalTime.of(9, 0), "Pulsar NS200", "MNO45E", null, "Editando"
        );

        assertThrows(ConflictoException.class, () -> citaService.actualizar(50L, req));
        assertThrows(ConflictoException.class, () -> citaService.actualizar(51L, req));
    }

    @Test
    void eliminar_citaCompletadaPorAdmin_lanzaConflictoParaPreservarHistorial() {
        Usuario admin = crearUsuario(1L, "Admin", "admin@soulmotors.co", Rol.ADMINISTRADOR);
        autenticar(admin);

        Cliente cliente = new Cliente("1001234567", "Carlos P\u00e9rez", "3001112233");
        ReflectionTestUtils.setField(cliente, "id", 10L);

        Cita citaCompletada = new Cita(
                cliente, null, "Carlos P\u00e9rez", LocalDate.of(2026, 12, 14),
                LocalTime.of(8, 0), "Pulsar NS200", "MNO45E", EstadoCita.COMPLETADA, null
        );
        ReflectionTestUtils.setField(citaCompletada, "id", 50L);

        when(citaRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(citaCompletada));

        assertThrows(ConflictoException.class, () -> citaService.eliminar(50L));
        verify(citaRepository, never()).delete(any());
    }

    @Test
    void listar_conFechaYClienteIdCombinados_usaConsultaCombinada() {
        LocalDate fecha = LocalDate.of(2026, 12, 15);
        when(citaRepository.findByFechaAndClienteIdOrderByHoraAscIdAsc(fecha, 10L)).thenReturn(List.of());

        List<CitaDto> res = citaService.listar(fecha, 10L);

        assertEquals(0, res.size());
        verify(citaRepository).findByFechaAndClienteIdOrderByHoraAscIdAsc(fecha, 10L);
    }

    @Test
    void crear_sinAutenticacion_lanzaAccessDenied() {
        SecurityContextHolder.clearContext();

        CitaRequest req = new CitaRequest(
                10L,
                null,
                "Carlos P\u00e9rez",
                LocalDate.of(2026, 12, 15),
                LocalTime.of(11, 0),
                "Yamaha MT-03",
                "PQR78F",
                null,
                null
        );

        assertThrows(AccessDeniedException.class, () -> citaService.crear(req));
    }
}
