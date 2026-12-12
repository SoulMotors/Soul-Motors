 package com.soulmotors.api.tarea;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.orden.OrdenTrabajoRepository;
import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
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
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TareaServiceTest {

    @Mock
    private TareaRepository tareaRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private OrdenTrabajoRepository ordenTrabajoRepository;

    @InjectMocks
    private TareaService tareaService;

    private Usuario admin;
    private Usuario mecanico1;
    private Usuario mecanico2;

    @BeforeEach
    void setUp() {
        admin = crearUsuario(1L, "Admin General", "admin", Rol.ADMINISTRADOR, true);
        mecanico1 = crearUsuario(2L, "Mecánico Juan", "empleado1", Rol.MECANICO, true);
        mecanico2 = crearUsuario(5L, "Mecánico Pedro", "empleado2", Rol.MECANICO, true);
        autenticar("admin");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void crear_sinAsignadoExplicito_asignaAlMecanicoConMenorCarga() {
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        List<Object[]> carga = List.<Object[]>of(
                new Object[]{5L, "Mecánico Pedro", "MECANICO", 0L, 1L, 1L},
                new Object[]{2L, "Mecánico Juan", "MECANICO", 2L, 2L, 4L}
        );
        when(tareaRepository.consultarCargaEmpleados(any(LocalDate.class), eq("MECANICO"), isNull()))
                .thenReturn(carga);
        when(usuarioRepository.findById(5L)).thenReturn(Optional.of(mecanico2));
        when(tareaRepository.save(any(Tarea.class))).thenAnswer(inv -> {
            Tarea t = inv.getArgument(0);
            t.setId(10L);
            return t;
        });

        CrearTareaRequest req = new CrearTareaRequest(
                null, null, "Calibrar válvulas", "Revisión preventiva", PrioridadTarea.ALTA, LocalDate.now()
        );

        TareaDto resultado = tareaService.crear(req);

        assertEquals(Long.valueOf(10L), resultado.id());
        assertEquals(Long.valueOf(5L), resultado.asignadoAId());
        assertEquals(PrioridadTarea.ALTA, resultado.prioridad());
        assertEquals(EstadoTarea.PENDIENTE, resultado.estado());
    }

    @Test
    void crear_aUsuarioNoMecanicoOInactivo_lanzaConflicto() {
        Usuario gerente = crearUsuario(3L, "Gerente", "gerente1", Rol.GERENTE, true);
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(gerente));

        CrearTareaRequest req = new CrearTareaRequest(
                3L, null, "Revisar freno", null, PrioridadTarea.MEDIA, LocalDate.now()
        );

        assertThrows(ConflictoException.class, () -> tareaService.crear(req));
        verify(tareaRepository, never()).save(any());
    }

    @Test
    void listarMisTareas_ordenaPorPrioridadDescendenteYFiltraPorFecha() {
        autenticar("empleado1");
        LocalDate hoy = LocalDate.now();

        Tarea baja = new Tarea();
        baja.setId(1L);
        baja.setAsignadoA(mecanico1);
        baja.setPrioridad(PrioridadTarea.BAJA);
        baja.setEstado(EstadoTarea.PENDIENTE);
        baja.setFechaProgramada(hoy);

        Tarea alta = new Tarea();
        alta.setId(2L);
        alta.setAsignadoA(mecanico1);
        alta.setPrioridad(PrioridadTarea.ALTA);
        alta.setEstado(EstadoTarea.PENDIENTE);
        alta.setFechaProgramada(hoy);

        Tarea media = new Tarea();
        media.setId(3L);
        media.setAsignadoA(mecanico1);
        media.setPrioridad(PrioridadTarea.MEDIA);
        media.setEstado(EstadoTarea.PENDIENTE);
        media.setFechaProgramada(hoy);

        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico1));
        when(tareaRepository.findByAsignadoAIdOrderByFechaProgramadaAscIdDesc(2L))
                .thenReturn(List.of(baja, media, alta));

        List<TareaDto> resultado = tareaService.listarMisTareas(null, hoy);

        assertEquals(3, resultado.size());
        assertEquals(PrioridadTarea.ALTA, resultado.get(0).prioridad());
        assertEquals(PrioridadTarea.MEDIA, resultado.get(1).prioridad());
        assertEquals(PrioridadTarea.BAJA, resultado.get(2).prioridad());
    }

    @Test
    void avanzarEstado_porTitular_avanzaDePendienteAEnProcesoYCompletada() {
        autenticar("empleado1");
        Tarea tarea = new Tarea();
        tarea.setId(20L);
        tarea.setAsignadoA(mecanico1);
        tarea.setCreadoPor(admin);
        tarea.setTitulo("Cambio de kit de arrastre");
        tarea.setPrioridad(PrioridadTarea.BAJA);
        tarea.setEstado(EstadoTarea.PENDIENTE);

        when(tareaRepository.findById(20L)).thenReturn(Optional.of(tarea));
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico1));
        when(tareaRepository.save(any(Tarea.class))).thenAnswer(inv -> inv.getArgument(0));

        TareaDto paso1 = tareaService.avanzarEstado(20L);
        assertEquals(EstadoTarea.EN_PROCESO, paso1.estado());

        TareaDto paso2 = tareaService.avanzarEstado(20L);
        assertEquals(EstadoTarea.COMPLETADA, paso2.estado());
    }

    @Test
    void avanzarEstado_porOtroMecanico_lanzaAccessDenied() {
        autenticar("empleado2");
        Tarea tarea = new Tarea();
        tarea.setId(21L);
        tarea.setAsignadoA(mecanico1);
        tarea.setEstado(EstadoTarea.PENDIENTE);

        when(tareaRepository.findById(21L)).thenReturn(Optional.of(tarea));
        when(usuarioRepository.findByCorreoOrUsername("empleado2")).thenReturn(Optional.of(mecanico2));

        assertThrows(AccessDeniedException.class, () -> tareaService.avanzarEstado(21L));
    }

    
   @Test
    void transferirPorInasistencia_trasladaTareasActivasYRegistraReasignadoDe() {
        LocalDate hoy = LocalDate.now();
        Tarea t1 = new Tarea();
        t1.setId(30L);
        t1.setAsignadoA(mecanico1);
        t1.setCreadoPor(admin);
        t1.setTitulo("Sincronización");
        t1.setEstado(EstadoTarea.PENDIENTE);
        t1.setFechaProgramada(hoy);

        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(mecanico1));
        when(tareaRepository.findByAsignadoAIdAndFechaProgramadaAndEstadoIn(
                eq(2L), eq(hoy), eq(List.of(EstadoTarea.PENDIENTE, EstadoTarea.EN_PROCESO))))
                .thenReturn(List.of(t1));
        when(tareaRepository.consultarCargaEmpleados(eq(hoy), eq("MECANICO"), eq(2L)))
                .thenReturn(List.<Object[]>of(new Object[]{5L, "Mecánico Pedro", "MECANICO", 1L, 0L, 1L}));
        when(usuarioRepository.findById(5L)).thenReturn(Optional.of(mecanico2));
        when(tareaRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        ResultadoTransferenciaDto res = tareaService.transferirPorInasistencia(
                new TransferirTareasRequest(2L, hoy, false)
        );

        assertEquals(Long.valueOf(2L), res.empleadoAusenteId());
        assertEquals(Long.valueOf(5L), res.empleadoReceptorId());
        assertEquals(1, res.tareasTransferidas());
        assertEquals(Long.valueOf(5L), t1.getAsignadoA().getId());
        assertEquals(Long.valueOf(2L), t1.getReasignadoDe().getId());
        assertEquals(Long.valueOf(2L), res.detalleTareas().get(0).reasignadoDeId());
    }

    private void autenticar(String username) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, null, List.of())
        );
    }

    private Usuario crearUsuario(Long id, String nombre, String username, Rol rol, boolean activo) {
        Usuario u = BeanUtils.instantiateClass(Usuario.class);
        ReflectionTestUtils.setField(u, "id", id);
        ReflectionTestUtils.setField(u, "nombre", nombre);
        ReflectionTestUtils.setField(u, "username", username);
        ReflectionTestUtils.setField(u, "rol", rol);
        ReflectionTestUtils.setField(u, "activo", activo);
        return u;
    }
}