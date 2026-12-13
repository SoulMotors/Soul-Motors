package com.soulmotors.api.cita;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

        vendedor = BeanUtils.instantiateClass(Usuario.class);
        ReflectionTestUtils.setField(vendedor, "id", 7L);
        ReflectionTestUtils.setField(vendedor, "nombre", "Vendedor Test");
        ReflectionTestUtils.setField(vendedor, "correo", "vendedor@soulmotors.co");
        ReflectionTestUtils.setField(vendedor, "rol", Rol.VENDEDOR);
        ReflectionTestUtils.setField(vendedor, "activo", true);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "vendedor@soulmotors.co",
                        "token",
                        List.of(new SimpleGrantedAuthority("ROLE_VENDEDOR"))
                )
        );

        lenient().when(usuarioRepository.findByCorreoOrUsername("vendedor@soulmotors.co"))
                .thenReturn(Optional.of(vendedor));
        lenient().when(entityManager.createNativeQuery("SELECT set_config('app.current_user_id', :uid, true)"))
                .thenReturn(nativeQuery);
        lenient().when(nativeQuery.setParameter("uid", "7")).thenReturn(nativeQuery);
        lenient().when(nativeQuery.getSingleResult()).thenReturn("7");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void crear_conDatosValidos_normalizaPlacaYRegistraActor() {
        Cliente cliente = new Cliente("1001234567", "Carlos Pérez", "3001112233");
        ReflectionTestUtils.setField(cliente, "id", 10L);

        Vehiculo vehiculo = new Vehiculo(cliente, "abc12d", "Yamaha", "FZ 25");
        ReflectionTestUtils.setField(vehiculo, "id", 20L);

        when(clienteRepository.findById(10L)).thenReturn(Optional.of(cliente));
        when(vehiculoRepository.findById(20L)).thenReturn(Optional.of(vehiculo));
        when(citaRepository.saveAndFlush(any(Cita.class))).thenAnswer(inv -> {
            Cita c = inv.getArgument(0);
            ReflectionTestUtils.setField(c, "id", 99L);
            return c;
        });

        CitaRequest req = new CitaRequest(
                10L,
                20L,
                null,
                LocalDate.of(2026, 12, 15),
                LocalTime.of(9, 30),
                "Yamaha FZ 25",
                "abc12d",
                null,
                "Cambio de aceite"
        );

        CitaDto res = citaService.crear(req);

        assertEquals(99L, res.id());
        assertEquals(10L, res.clienteId());
        assertEquals("Carlos Pérez", res.clienteNombre());
        assertEquals(20L, res.vehiculoId());
        assertEquals("ABC12D", res.placa());
        assertEquals("09:30", res.hora());
        assertEquals("PROGRAMADA", res.estado());
        verify(nativeQuery).setParameter("uid", "7");
    }

    @Test
    void crear_vehiculoDeOtroCliente_lanzaConflicto() {
        Cliente cliente1 = new Cliente("1001234567", "Carlos Pérez", "3001112233");
        ReflectionTestUtils.setField(cliente1, "id", 10L);

        Cliente cliente2 = new Cliente("1009998887", "Ana Gómez", "3004445566");
        ReflectionTestUtils.setField(cliente2, "id", 11L);

        Vehiculo vehiculoAjeno = new Vehiculo(cliente2, "XYZ99A", "Honda", "CB 190R");
        ReflectionTestUtils.setField(vehiculoAjeno, "id", 30L);

        when(clienteRepository.findById(10L)).thenReturn(Optional.of(cliente1));
        when(vehiculoRepository.findById(30L)).thenReturn(Optional.of(vehiculoAjeno));

        CitaRequest req = new CitaRequest(
                10L,
                30L,
                "Carlos Pérez",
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
    void cambiarEstado_citaCompletadaACancelada_lanzaConflicto() {
        Cliente cliente = new Cliente("1001234567", "Carlos Pérez", "3001112233");
        ReflectionTestUtils.setField(cliente, "id", 10L);

        Cita cita = new Cita(
                cliente,
                null,
                "Carlos Pérez",
                LocalDate.of(2026, 12, 14),
                LocalTime.of(8, 0),
                "Pulsar NS200",
                "MNO45E",
                EstadoCita.COMPLETADA,
                null
        );
        ReflectionTestUtils.setField(cita, "id", 50L);

        when(citaRepository.findConDetalleById(50L)).thenReturn(Optional.of(cita));

        assertThrows(
                ConflictoException.class,
                () -> citaService.cambiarEstado(50L, new ActualizarEstadoCitaRequest("CANCELADA", "Cliente no asistió"))
        );
    }

    @Test
    void crear_sinAutenticacion_lanzaAccessDenied() {
        SecurityContextHolder.clearContext();

        CitaRequest req = new CitaRequest(
                10L,
                null,
                "Carlos Pérez",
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
