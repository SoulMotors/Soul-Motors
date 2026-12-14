 package com.soulmotors.api.orden;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.garantia.GarantiaOrdenRepository;
import com.soulmotors.api.moto.Vehiculo;
import com.soulmotors.api.moto.VehiculoRepository;
import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrdenTrabajoServiceTest {

    @Mock
    private OrdenTrabajoRepository ordenRepository;

    @Mock
    private VehiculoRepository vehiculoRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private GarantiaOrdenRepository garantiaRepository;

    @InjectMocks
    private OrdenTrabajoService ordenTrabajoService;

    private Usuario mecanico;
    private Usuario otroMecanico;
    private Usuario admin;
    private Vehiculo vehiculo;

    @BeforeEach
    void setUp() {
        admin = crearUsuario(1L, "Admin General", "admin", Rol.ADMINISTRADOR, true);
        mecanico = crearUsuario(2L, "Mecánico Juan", "empleado1", Rol.MECANICO, true);
        otroMecanico = crearUsuario(3L, "Mecánico Pedro", "empleado2", Rol.MECANICO, true);

        vehiculo = BeanUtils.instantiateClass(Vehiculo.class);
        ReflectionTestUtils.setField(vehiculo, "id", 10L);
        ReflectionTestUtils.setField(vehiculo, "placa", "CCC789");
        ReflectionTestUtils.setField(vehiculo, "marca", "Honda");
        ReflectionTestUtils.setField(vehiculo, "modelo", "CB190R");

        autenticar("empleado1");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listar_cuandoUsuarioAutenticadoNoExisteEnBd_lanzaAccessDenied() {
        autenticar("desconocido@soulmotors.com");
        when(usuarioRepository.findByCorreoOrUsername("desconocido@soulmotors.com")).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> ordenTrabajoService.listar(null));
        verify(ordenRepository, never()).findAllByOrderByCreadoAtDesc();
    }

    @Test
    void listar_sinAutenticacion_lanzaAccessDenied() {
        SecurityContextHolder.clearContext();

        assertThrows(AccessDeniedException.class, () -> ordenTrabajoService.listar(null));
        verify(ordenRepository, never()).findAllByOrderByCreadoAtDesc();
    }

    @Test
    void crear_mecanicoAsignandoAOtroMecanico_lanzaAccessDenied() {
        CrearOrdenRequest req = new CrearOrdenRequest(
                10L, 3L, null, null, "Cambio de kit de arrastre", BigDecimal.ZERO, "ALTA", 15000
        );
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));

        assertThrows(AccessDeniedException.class, () -> ordenTrabajoService.crear(req));
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void crear_mecanicoConCostoManoObraPositivo_lanzaAccessDenied() {
        CrearOrdenRequest req = new CrearOrdenRequest(
                10L, 2L, null, null, "Cambio de kit de arrastre", new BigDecimal("50000"), "ALTA", 15000
        );
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));

        assertThrows(AccessDeniedException.class, () -> ordenTrabajoService.crear(req));
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void crear_mecanicoAsignandoVendedor_lanzaAccessDenied() {
        CrearOrdenRequest req = new CrearOrdenRequest(
                10L, 2L, 1L, null, "Cambio de kit de arrastre", BigDecimal.ZERO, "MEDIA", 15000
        );
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));

        assertThrows(AccessDeniedException.class, () -> ordenTrabajoService.crear(req));
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void crear_mecanicoAutoasignado_persistePrioridadYKilometrajeSinVendedorNiMontos() {
        CrearOrdenRequest req = new CrearOrdenRequest(
                10L, 2L, null, null, "Mantenimiento general", BigDecimal.ZERO, "alta", 18450
        );
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));
        when(vehiculoRepository.findById(10L)).thenReturn(Optional.of(vehiculo));
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(mecanico));
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> {
            OrdenTrabajo guardada = inv.getArgument(0);
            ReflectionTestUtils.setField(guardada, "id", 44L);
            return guardada;
        });

        OrdenTrabajoDto resultado = ordenTrabajoService.crear(req);

        assertEquals(44L, resultado.id());
        assertEquals("ALTA", resultado.prioridad());
        assertEquals(18450, resultado.kilometrajeIngreso());
        assertEquals(2L, resultado.mecanicoAsignadoId());
        assertNull(resultado.vendedorId());
        assertNull(resultado.costoManoObra());
        assertNull(resultado.totalOrden());
    }

    @Test
    void crear_sinPrioridad_asignaMediaPorDefecto() {
        autenticar("admin");
        CrearOrdenRequest req = new CrearOrdenRequest(
                10L, 2L, null, null, "Revisión de frenos", new BigDecimal("40000"), null, 9200
        );
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(vehiculoRepository.findById(10L)).thenReturn(Optional.of(vehiculo));
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(mecanico));
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> {
            OrdenTrabajo guardada = inv.getArgument(0);
            ReflectionTestUtils.setField(guardada, "id", 45L);
            return guardada;
        });

        OrdenTrabajoDto resultado = ordenTrabajoService.crear(req);

        assertEquals("MEDIA", resultado.prioridad());
        assertEquals(9200, resultado.kilometrajeIngreso());
        assertEquals(1L, resultado.vendedorId());
        assertEquals(new BigDecimal("40000"), resultado.costoManoObra());
    }

    @Test
    void gestionarCronometro_iniciar_tomaLockForUpdatePausaOtraOrdenActivaYExponeUtc() {
        OrdenTrabajo ordenObjetivo = crearOrden(13L, EstadoOrden.EN_PROCESO);
        OrdenTrabajo otraActiva = crearOrden(14L, EstadoOrden.EN_PROCESO);
        otraActiva.setTiempoTrabajadoMin(10);
        otraActiva.setCronometroActivo(Boolean.TRUE);
        otraActiva.setCronometroInicioAt(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(15));

        CronometroRequest req = mock(CronometroRequest.class);
        when(req.accion()).thenReturn("INICIAR");
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(ordenObjetivo));
        when(ordenRepository.findOtrasActivasConCronometroForUpdate(2L, 13L)).thenReturn(List.of(otraActiva));
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> inv.getArgument(0));

        OrdenTecnicoDto resultado = ordenTrabajoService.gestionarCronometro(13L, req);

        assertEquals(Boolean.TRUE, resultado.cronometroActivo());
        assertNotNull(resultado.cronometroInicioAt());
        assertEquals(ZoneOffset.UTC, resultado.cronometroInicioAt().getOffset());

        assertEquals(Boolean.FALSE, otraActiva.getCronometroActivo());
        assertNull(otraActiva.getCronometroInicioAt());
        assertTrue(otraActiva.getTiempoTrabajadoMin() >= 25);

        verify(ordenRepository).findByIdForUpdate(13L);
        verify(ordenRepository, never()).findById(any());
        verify(ordenRepository).save(otraActiva);
    }

    @Test
    void gestionarCronometro_reasignacionConcurrente_revalidaYAdquiereLockDelNuevoMecanico() {
        autenticar("admin");
        EntityManager em = mock(EntityManager.class);
        ReflectionTestUtils.setField(ordenTrabajoService, "entityManager", em);

        Query qPreMecanico = mock(Query.class);
        Query qAdvLockAnterior = mock(Query.class);
        Query qSetActor = mock(Query.class);
        Query qTryLockNuevo = mock(Query.class);

        when(em.createNativeQuery("SELECT mecanico_asignado_id FROM orden_trabajo WHERE id = :id")).thenReturn(qPreMecanico);
        when(qPreMecanico.setParameter("id", 13L)).thenReturn(qPreMecanico);
        when(qPreMecanico.getResultList()).thenReturn(List.of(2L));

        when(em.createNativeQuery("SELECT 1 FROM (SELECT pg_advisory_xact_lock(:lockKey)) AS l")).thenReturn(qAdvLockAnterior);
        when(qAdvLockAnterior.setParameter("lockKey", OrdenTrabajoService.LOCK_CRONOMETRO_NAMESPACE + 2L)).thenReturn(qAdvLockAnterior);
        when(qAdvLockAnterior.getSingleResult()).thenReturn(1);

        when(em.createNativeQuery("SELECT set_config('app.current_user_id', :uid, true)")).thenReturn(qSetActor);
        when(qSetActor.setParameter("uid", "1")).thenReturn(qSetActor);
        when(qSetActor.getSingleResult()).thenReturn("1");

        when(em.createNativeQuery("SELECT pg_try_advisory_xact_lock(:lockKey)")).thenReturn(qTryLockNuevo);
        when(qTryLockNuevo.setParameter("lockKey", OrdenTrabajoService.LOCK_CRONOMETRO_NAMESPACE + 3L)).thenReturn(qTryLockNuevo);
        when(qTryLockNuevo.getSingleResult()).thenReturn(Boolean.TRUE);

        // Tras findByIdForUpdate, la orden ya fue reasignada del mecánico 2 al mecánico 3
        OrdenTrabajo ordenReasignada = crearOrden(13L, EstadoOrden.EN_PROCESO);
        ordenReasignada.setMecanicoAsignado(otroMecanico);

        OrdenTrabajo otraDelNuevoMecanico = crearOrden(15L, EstadoOrden.EN_PROCESO);
        otraDelNuevoMecanico.setMecanicoAsignado(otroMecanico);
        otraDelNuevoMecanico.setTiempoTrabajadoMin(4);
        otraDelNuevoMecanico.setCronometroActivo(Boolean.TRUE);
        otraDelNuevoMecanico.setCronometroInicioAt(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(6));

        CronometroRequest req = mock(CronometroRequest.class);
        when(req.accion()).thenReturn("INICIAR");
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(ordenReasignada));
        when(ordenRepository.findOtrasActivasConCronometroForUpdate(3L, 13L)).thenReturn(List.of(otraDelNuevoMecanico));
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> inv.getArgument(0));

        OrdenTecnicoDto resultado = ordenTrabajoService.gestionarCronometro(13L, req);

        assertEquals(Boolean.TRUE, resultado.cronometroActivo());
        assertEquals(3L, resultado.mecanicoAsignadoId());
        assertEquals(Boolean.FALSE, otraDelNuevoMecanico.getCronometroActivo());
        assertTrue(otraDelNuevoMecanico.getTiempoTrabajadoMin() >= 10);
        verify(qTryLockNuevo).setParameter("lockKey", OrdenTrabajoService.LOCK_CRONOMETRO_NAMESPACE + 3L);
        verify(ordenRepository).findOtrasActivasConCronometroForUpdate(3L, 13L);
    }

    @Test
    void gestionarCronometro_reasignacionConcurrenteConLockNuevoContendido_lanzaConflictoSinGuardar() {
        autenticar("admin");
        EntityManager em = mock(EntityManager.class);
        ReflectionTestUtils.setField(ordenTrabajoService, "entityManager", em);

        Query qPreMecanico = mock(Query.class);
        Query qAdvLockAnterior = mock(Query.class);
        Query qSetActor = mock(Query.class);
        Query qTryLockNuevo = mock(Query.class);

        when(em.createNativeQuery("SELECT mecanico_asignado_id FROM orden_trabajo WHERE id = :id")).thenReturn(qPreMecanico);
        when(qPreMecanico.setParameter("id", 13L)).thenReturn(qPreMecanico);
        when(qPreMecanico.getResultList()).thenReturn(List.of(2L));

        when(em.createNativeQuery("SELECT 1 FROM (SELECT pg_advisory_xact_lock(:lockKey)) AS l")).thenReturn(qAdvLockAnterior);
        when(qAdvLockAnterior.setParameter("lockKey", OrdenTrabajoService.LOCK_CRONOMETRO_NAMESPACE + 2L)).thenReturn(qAdvLockAnterior);
        when(qAdvLockAnterior.getSingleResult()).thenReturn(1);

        when(em.createNativeQuery("SELECT set_config('app.current_user_id', :uid, true)")).thenReturn(qSetActor);
        when(qSetActor.setParameter("uid", "1")).thenReturn(qSetActor);
        when(qSetActor.getSingleResult()).thenReturn("1");

        when(em.createNativeQuery("SELECT pg_try_advisory_xact_lock(:lockKey)")).thenReturn(qTryLockNuevo);
        when(qTryLockNuevo.setParameter("lockKey", OrdenTrabajoService.LOCK_CRONOMETRO_NAMESPACE + 3L)).thenReturn(qTryLockNuevo);
        when(qTryLockNuevo.getSingleResult()).thenReturn(Boolean.FALSE);

        OrdenTrabajo ordenReasignada = crearOrden(13L, EstadoOrden.EN_PROCESO);
        ordenReasignada.setMecanicoAsignado(otroMecanico);

        CronometroRequest req = mock(CronometroRequest.class);
        when(req.accion()).thenReturn("INICIAR");
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(ordenReasignada));

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.gestionarCronometro(13L, req)
        );

        assertTrue(ex.getMessage().contains("reasignada concurrentemente"));
        verify(ordenRepository, never()).findOtrasActivasConCronometroForUpdate(any(), any());
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void gestionarCronometro_reasignacionConcurrenteCuandoMecanicoPierdeTitularidad_lanzaAccessDeniedSinTocarLockNuevo() {
        autenticar("empleado1");
        EntityManager em = mock(EntityManager.class);
        ReflectionTestUtils.setField(ordenTrabajoService, "entityManager", em);

        Query qPreMecanico = mock(Query.class);
        Query qAdvLockAnterior = mock(Query.class);
        Query qSetActor = mock(Query.class);

        when(em.createNativeQuery("SELECT mecanico_asignado_id FROM orden_trabajo WHERE id = :id")).thenReturn(qPreMecanico);
        when(qPreMecanico.setParameter("id", 13L)).thenReturn(qPreMecanico);
        when(qPreMecanico.getResultList()).thenReturn(List.of(2L));

        when(em.createNativeQuery("SELECT 1 FROM (SELECT pg_advisory_xact_lock(:lockKey)) AS l")).thenReturn(qAdvLockAnterior);
        when(qAdvLockAnterior.setParameter("lockKey", OrdenTrabajoService.LOCK_CRONOMETRO_NAMESPACE + 2L)).thenReturn(qAdvLockAnterior);
        when(qAdvLockAnterior.getSingleResult()).thenReturn(1);

        when(em.createNativeQuery("SELECT set_config('app.current_user_id', :uid, true)")).thenReturn(qSetActor);
        when(qSetActor.setParameter("uid", "2")).thenReturn(qSetActor);
        when(qSetActor.getSingleResult()).thenReturn("2");

        OrdenTrabajo ordenReasignada = crearOrden(13L, EstadoOrden.EN_PROCESO);
        ordenReasignada.setMecanicoAsignado(otroMecanico);

        CronometroRequest req = mock(CronometroRequest.class);
        when(req.accion()).thenReturn("INICIAR");
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(ordenReasignada));

        assertThrows(AccessDeniedException.class, () -> ordenTrabajoService.gestionarCronometro(13L, req));
        verify(em, never()).createNativeQuery("SELECT pg_try_advisory_xact_lock(:lockKey)");
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void reasignarMecanico_tomaLockForUpdateYDetieneCronometroActivo() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(13L, EstadoOrden.EN_PROCESO);
        orden.setTiempoTrabajadoMin(5);
        orden.setCronometroActivo(Boolean.TRUE);
        orden.setCronometroInicioAt(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(10));

        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(orden));
        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(otroMecanico));
        when(ordenRepository.contarPiezasActivas(13L)).thenReturn(0);
        when(garantiaRepository.existsByOrdenId(13L)).thenReturn(false);
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> inv.getArgument(0));

        OrdenTrabajoDto resultado = ordenTrabajoService.reasignarMecanico(13L, 3L);

        assertEquals(3L, resultado.mecanicoAsignadoId());
        assertEquals(Boolean.FALSE, resultado.cronometroActivo());
        assertNull(resultado.cronometroInicioAt());
        assertTrue(resultado.tiempoTrabajadoMin() >= 15);
        verify(ordenRepository).findByIdForUpdate(13L);
        verify(ordenRepository, never()).findById(any());
    }

    @Test
    void avanzarEstado_deEnProcesoAFinalizada_conPiezasPendientes_lanzaConflicto() {
        OrdenTrabajo orden = crearOrden(13L, EstadoOrden.EN_PROCESO);
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(orden));
        when(ordenRepository.contarPiezasPendientesAprobacion(13L)).thenReturn(2L);

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.avanzarEstado(13L, null)
        );

        assertTrue(ex.getMessage().contains("2 solicitud(es) de piezas pendientes"));
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void avanzarEstado_deEnProcesoAFinalizada_detieneCronometroYAcumulaTiempoTrabajado() {
        OrdenTrabajo orden = crearOrden(13L, EstadoOrden.EN_PROCESO);
        orden.setTiempoTrabajadoMin(15);
        orden.setCronometroActivo(Boolean.TRUE);
        orden.setCronometroInicioAt(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(20));

        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(orden));
        when(ordenRepository.contarPiezasPendientesAprobacion(13L)).thenReturn(0L);
        when(garantiaRepository.existsByOrdenId(13L)).thenReturn(true);
        when(ordenRepository.contarPiezasActivas(13L)).thenReturn(3);
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> inv.getArgument(0));

        OrdenTrabajoDto resultado = ordenTrabajoService.avanzarEstado(13L, null);

        assertEquals(EstadoOrden.FINALIZADA, resultado.estado());
        assertEquals(Boolean.FALSE, resultado.cronometroActivo());
        assertNull(resultado.cronometroInicioAt());
        assertTrue(resultado.tiempoTrabajadoMin() >= 35, "Debe acumular los 15 min previos + al menos 20 min transcurridos");
        assertEquals(3, resultado.cantidadPiezas());
        assertEquals(5, resultado.checklistCompletados());
        assertEquals(Long.valueOf(2L), resultado.mecanicoAsignadoId());
    }

    @Test
    void avanzarEstado_deFinalizadaAEntregada_sinPagoRegistrado_lanzaConflicto() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(19L, EstadoOrden.FINALIZADA);
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(19L)).thenReturn(Optional.of(orden));
        when(garantiaRepository.existsByOrdenId(19L)).thenReturn(true);
        when(ordenRepository.tienePagoRegistrado(19L)).thenReturn(false);

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.avanzarEstado(19L, null)
        );

        assertTrue(ex.getMessage().contains("registrar el pago"));
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void avanzarEstado_deFinalizadaAEntregada_conGarantiaYPago_entregaOrdenYDetieneCronometro() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(19L, EstadoOrden.FINALIZADA);
        orden.setTiempoTrabajadoMin(10);
        orden.setCronometroActivo(Boolean.TRUE);
        orden.setCronometroInicioAt(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(5));

        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(19L)).thenReturn(Optional.of(orden));
        when(garantiaRepository.existsByOrdenId(19L)).thenReturn(true);
        when(ordenRepository.tienePagoRegistrado(19L)).thenReturn(true);
        when(ordenRepository.contarPiezasActivas(19L)).thenReturn(1);
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> inv.getArgument(0));

        OrdenTrabajoDto resultado = ordenTrabajoService.avanzarEstado(19L, null);

        assertEquals(EstadoOrden.ENTREGADA, resultado.estado());
        assertEquals(Boolean.FALSE, resultado.cronometroActivo());
        assertNull(resultado.cronometroInicioAt());
        assertTrue(resultado.tiempoTrabajadoMin() >= 15);
    }

    @Test
    void avanzarEstado_modificarManoObraEnOrdenPagada_lanzaConflicto() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(19L, EstadoOrden.FINALIZADA);
        AvanzarEstadoRequest req = mock(AvanzarEstadoRequest.class);
        when(req.costoManoObra()).thenReturn(new BigDecimal("60000"));
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(19L)).thenReturn(Optional.of(orden));
        when(ordenRepository.tienePagoRegistrado(19L)).thenReturn(true);

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.avanzarEstado(19L, req)
        );

        assertTrue(ex.getMessage().contains("pago registrado"));
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void retrocederEstado_enOrdenPagada_lanzaConflictoSinFallback() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(19L, EstadoOrden.FINALIZADA);
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(19L)).thenReturn(Optional.of(orden));
        when(ordenRepository.tienePagoRegistrado(19L)).thenReturn(true);

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.retrocederEstado(19L)
        );

        assertTrue(ex.getMessage().contains("pago registrado"));
        verify(ordenRepository, never()).findById(any());
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void cancelar_enOrdenPagada_lanzaConflictoSinFallback() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(19L, EstadoOrden.FINALIZADA);
        CancelarOrdenRequest req = mock(CancelarOrdenRequest.class);
        when(req.motivoCancelacion()).thenReturn("Cliente desiste");
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(19L)).thenReturn(Optional.of(orden));
        when(ordenRepository.tienePagoRegistrado(19L)).thenReturn(true);

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.cancelar(19L, req)
        );

        assertTrue(ex.getMessage().contains("pago registrado"));
        verify(ordenRepository, never()).findById(any());
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void cancelar_conCronometroActivo_detieneCronometroYAcumulaTiempoTrabajado() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(20L, EstadoOrden.EN_PROCESO);
        orden.setTiempoTrabajadoMin(12);
        orden.setCronometroActivo(Boolean.TRUE);
        orden.setCronometroInicioAt(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(8));

        CancelarOrdenRequest req = mock(CancelarOrdenRequest.class);
        when(req.motivoCancelacion()).thenReturn("Cliente retira moto");
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(orden));
        when(ordenRepository.tienePagoRegistrado(20L)).thenReturn(false);
        when(ordenRepository.contarPiezasActivas(20L)).thenReturn(0);
        when(garantiaRepository.existsByOrdenId(20L)).thenReturn(false);
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> inv.getArgument(0));

        OrdenTrabajoDto resultado = ordenTrabajoService.cancelar(20L, req);

        assertEquals(EstadoOrden.CANCELADA, resultado.estado());
        assertEquals(Boolean.FALSE, resultado.cronometroActivo());
        assertNull(resultado.cronometroInicioAt());
        assertTrue(resultado.tiempoTrabajadoMin() >= 20);
    }

    @Test
    void avanzarEstado_cuandoOrdenNoExiste_noHaceFallbackAFindById() {
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));
        when(ordenRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

        assertThrows(
                NoEncontradoException.class,
                () -> ordenTrabajoService.avanzarEstado(999L, null)
        );

        verify(ordenRepository, never()).findById(any());
    }

    @Test
    void listar_devuelveConteosRealesDePiezasYChecklistEnLoteSinNMasUno() {
        autenticar("admin");
        OrdenTrabajo conChecklist = crearOrden(13L, EstadoOrden.EN_PROCESO);
        OrdenTrabajo sinChecklist = crearOrden(19L, EstadoOrden.DIAGNOSTICO);

        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findAllByOrderByCreadoAtDesc()).thenReturn(List.of(conChecklist, sinChecklist));
        when(ordenRepository.contarPiezasActivasPorOrdenIds(List.of(13L, 19L)))
                .thenReturn(List.<Object[]>of(new Object[]{13L, 3L}));
        when(garantiaRepository.findOrdenIdsConGarantia(List.of(13L, 19L)))
                .thenReturn(Set.of(13L));

        List<OrdenTrabajoDto> lista = ordenTrabajoService.listar(null);

        assertEquals(2, lista.size());
        assertEquals(3, lista.get(0).cantidadPiezas());
        assertEquals(5, lista.get(0).checklistCompletados());
        assertEquals(0, lista.get(1).cantidadPiezas());
        assertEquals(0, lista.get(1).checklistCompletados());
        verify(ordenRepository, times(1)).contarPiezasActivasPorOrdenIds(anyCollection());
        verify(garantiaRepository, times(1)).findOrdenIdsConGarantia(anyCollection());
        verify(ordenRepository, never()).contarPiezasActivas(any());
        verify(garantiaRepository, never()).existsByOrdenId(any());
    }

    private OrdenTrabajo crearOrden(Long id, EstadoOrden estado) {
        OrdenTrabajo o = new OrdenTrabajo();
        ReflectionTestUtils.setField(o, "id", id);
        o.setVehiculo(vehiculo);
        o.setMecanicoAsignado(mecanico);
        o.setEstado(estado);
        o.setViabilidadTecnica(Boolean.TRUE);
        o.setCostoManoObra(new BigDecimal("40000"));
        o.setTotalOrden(new BigDecimal("40000"));
        return o;
    }

    private void autenticar(String principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of())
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