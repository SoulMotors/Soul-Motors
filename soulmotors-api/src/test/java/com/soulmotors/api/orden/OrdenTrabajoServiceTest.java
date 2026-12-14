package com.soulmotors.api.orden;

import com.soulmotors.api.auditoria.AuditoriaSesionBd;
import com.soulmotors.api.cliente.Cliente;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.garantia.EstadoGarantia;
import com.soulmotors.api.garantia.GarantiaOrden;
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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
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

    @Mock
    private AuditoriaSesionBd auditoriaSesionBd;

    @InjectMocks
    private OrdenTrabajoService ordenTrabajoService;

    private Usuario mecanico;
    private Usuario otroMecanico;
    private Usuario admin;
    private Usuario vendedor;
    private Usuario gerente;
    private Cliente cliente;
    private Vehiculo vehiculo;

    @BeforeEach
    void setUp() {
        admin = crearUsuario(1L, "Admin General", "admin", Rol.ADMINISTRADOR, true);
        mecanico = crearUsuario(2L, "Mec\u00e1nico Juan", "empleado1", Rol.MECANICO, true);
        otroMecanico = crearUsuario(3L, "Mec\u00e1nico Pedro", "empleado2", Rol.MECANICO, true);
        vendedor = crearUsuario(4L, "Vendedor Luis", "vendedor1", Rol.VENDEDOR, true);
        gerente = crearUsuario(5L, "Gerente Ana", "gerente1", Rol.GERENTE, true);

        cliente = new Cliente("1090123456", "Carlos Mendoza", "3001112233");
        ReflectionTestUtils.setField(cliente, "id", 5L);

        vehiculo = BeanUtils.instantiateClass(Vehiculo.class);
        ReflectionTestUtils.setField(vehiculo, "id", 10L);
        ReflectionTestUtils.setField(vehiculo, "cliente", cliente);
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
    void crear_controladorRestringeSoloAdministradorYVendedor() throws NoSuchMethodException {
        Method metodoCrear = OrdenTrabajoController.class.getMethod("crear", CrearOrdenRequest.class);
        PreAuthorize preAuthorize = metodoCrear.getAnnotation(PreAuthorize.class);

        assertNotNull(preAuthorize);
        assertEquals("hasAnyRole('ADMINISTRADOR', 'VENDEDOR')", preAuthorize.value());
    }

    @Test
    void crear_gerenteNoAutorizado_lanzaAccessDenied() {
        autenticar("gerente1");
        CrearOrdenRequest req = new CrearOrdenRequest(
                10L, 2L, null, null, "Intento de creaci\u00f3n por gerente", BigDecimal.ZERO, "MEDIA", 15000
        );
        when(usuarioRepository.findByCorreoOrUsername("gerente1")).thenReturn(Optional.of(gerente));

        assertThrows(AccessDeniedException.class, () -> ordenTrabajoService.crear(req));
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void crear_vendedorActivo_creaOrdenCorrectamente() {
        autenticar("vendedor1");
        CrearOrdenRequest req = new CrearOrdenRequest(
                10L, 2L, null, null, "Ingreso desde mostrador", new BigDecimal("35000"), "ALTA", 11000
        );
        when(usuarioRepository.findByCorreoOrUsername("vendedor1")).thenReturn(Optional.of(vendedor));
        when(vehiculoRepository.findById(10L)).thenReturn(Optional.of(vehiculo));
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(mecanico));
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> {
            OrdenTrabajo guardada = inv.getArgument(0);
            ReflectionTestUtils.setField(guardada, "id", 46L);
            return guardada;
        });

        OrdenTrabajoDto resultado = ordenTrabajoService.crear(req);

        assertEquals(46L, resultado.id());
        assertEquals(4L, resultado.vendedorId());
        verify(auditoriaSesionBd).registrarActor(vendedor);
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
    void crear_mecanicoAutoasignado_lanzaAccessDenied() {
        CrearOrdenRequest req = new CrearOrdenRequest(
                10L, 2L, null, null, "Mantenimiento general", BigDecimal.ZERO, "alta", 18450
        );
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));

        assertThrows(AccessDeniedException.class, () -> ordenTrabajoService.crear(req));
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void crear_sinPrioridad_asignaMediaPorDefectoYDevuelveContratoCompleto() {
        autenticar("admin");
        CrearOrdenRequest req = new CrearOrdenRequest(
                10L, 2L, null, null, "Revisi\u00f3n de frenos", new BigDecimal("40000"), null, 9200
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
        assertEquals(5L, resultado.clienteId());
        assertEquals("Carlos Mendoza", resultado.clienteNombre());
        assertEquals("Honda", resultado.vehiculoMarca());
        assertEquals("CB190R", resultado.vehiculoModelo());
        assertEquals("Mec\u00e1nico Juan", resultado.mecanicoAsignadoNombre());
        assertEquals("PENDIENTE", resultado.estadoGarantia());
        assertFalse(resultado.tieneGarantia());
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

        verify(auditoriaSesionBd).registrarActor(mecanico);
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
        Query qTryLockNuevo = mock(Query.class);

        when(em.createNativeQuery("SELECT mecanico_asignado_id FROM orden_trabajo WHERE id = :id")).thenReturn(qPreMecanico);
        when(qPreMecanico.setParameter("id", 13L)).thenReturn(qPreMecanico);
        when(qPreMecanico.getResultList()).thenReturn(List.of(2L));

        when(em.createNativeQuery("SELECT 1 FROM (SELECT pg_advisory_xact_lock(:lockKey)) AS l")).thenReturn(qAdvLockAnterior);
        when(qAdvLockAnterior.setParameter("lockKey", OrdenTrabajoService.LOCK_CRONOMETRO_NAMESPACE + 2L)).thenReturn(qAdvLockAnterior);
        when(qAdvLockAnterior.getSingleResult()).thenReturn(1);

        when(em.createNativeQuery("SELECT pg_try_advisory_xact_lock(:lockKey)")).thenReturn(qTryLockNuevo);
        when(qTryLockNuevo.setParameter("lockKey", OrdenTrabajoService.LOCK_CRONOMETRO_NAMESPACE + 3L)).thenReturn(qTryLockNuevo);
        when(qTryLockNuevo.getSingleResult()).thenReturn(Boolean.TRUE);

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
        verify(auditoriaSesionBd).registrarActor(admin);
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
        Query qTryLockNuevo = mock(Query.class);

        when(em.createNativeQuery("SELECT mecanico_asignado_id FROM orden_trabajo WHERE id = :id")).thenReturn(qPreMecanico);
        when(qPreMecanico.setParameter("id", 13L)).thenReturn(qPreMecanico);
        when(qPreMecanico.getResultList()).thenReturn(List.of(2L));

        when(em.createNativeQuery("SELECT 1 FROM (SELECT pg_advisory_xact_lock(:lockKey)) AS l")).thenReturn(qAdvLockAnterior);
        when(qAdvLockAnterior.setParameter("lockKey", OrdenTrabajoService.LOCK_CRONOMETRO_NAMESPACE + 2L)).thenReturn(qAdvLockAnterior);
        when(qAdvLockAnterior.getSingleResult()).thenReturn(1);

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
        verify(auditoriaSesionBd).registrarActor(admin);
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

        when(em.createNativeQuery("SELECT mecanico_asignado_id FROM orden_trabajo WHERE id = :id")).thenReturn(qPreMecanico);
        when(qPreMecanico.setParameter("id", 13L)).thenReturn(qPreMecanico);
        when(qPreMecanico.getResultList()).thenReturn(List.of(2L));

        when(em.createNativeQuery("SELECT 1 FROM (SELECT pg_advisory_xact_lock(:lockKey)) AS l")).thenReturn(qAdvLockAnterior);
        when(qAdvLockAnterior.setParameter("lockKey", OrdenTrabajoService.LOCK_CRONOMETRO_NAMESPACE + 2L)).thenReturn(qAdvLockAnterior);
        when(qAdvLockAnterior.getSingleResult()).thenReturn(1);

        OrdenTrabajo ordenReasignada = crearOrden(13L, EstadoOrden.EN_PROCESO);
        ordenReasignada.setMecanicoAsignado(otroMecanico);

        CronometroRequest req = mock(CronometroRequest.class);
        when(req.accion()).thenReturn("INICIAR");
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(ordenReasignada));

        assertThrows(AccessDeniedException.class, () -> ordenTrabajoService.gestionarCronometro(13L, req));
        verify(auditoriaSesionBd).registrarActor(mecanico);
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
        when(garantiaRepository.findByOrdenId(13L)).thenReturn(Optional.empty());
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> inv.getArgument(0));

        OrdenTrabajoDto resultado = ordenTrabajoService.reasignarMecanico(13L, 3L);

        assertEquals(3L, resultado.mecanicoAsignadoId());
        assertEquals("Mec\u00e1nico Pedro", resultado.mecanicoAsignadoNombre());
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
    void avanzarEstado_deEnProcesoAFinalizada_conChecklistIncompleto_lanzaConflicto() {
        OrdenTrabajo orden = crearOrden(13L, EstadoOrden.EN_PROCESO);
        GarantiaOrden incompleta = crearGarantiaValida(orden);
        incompleta.setChkPruebaRutaAprobada(false);

        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(orden));
        when(ordenRepository.contarPiezasPendientesAprobacion(13L)).thenReturn(0L);
        when(garantiaRepository.findByOrdenId(13L)).thenReturn(Optional.of(incompleta));

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.avanzarEstado(13L, null)
        );

        assertTrue(ex.getMessage().contains("5 par\u00e1metros del Checklist T\u00e9cnico"));
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void avanzarEstado_deEnProcesoAFinalizada_sinVigenciaGarantiaValida_lanzaConflicto() {
        OrdenTrabajo orden = crearOrden(13L, EstadoOrden.EN_PROCESO);
        GarantiaOrden sinVigencia = crearGarantiaValida(orden);
        sinVigencia.setDiasCobertura(0);

        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(orden));
        when(ordenRepository.contarPiezasPendientesAprobacion(13L)).thenReturn(0L);
        when(garantiaRepository.findByOrdenId(13L)).thenReturn(Optional.of(sinVigencia));

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.avanzarEstado(13L, null)
        );

        assertTrue(ex.getMessage().contains("vigencia v\u00e1lida de garant\u00eda"));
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
        when(garantiaRepository.findByOrdenId(13L)).thenReturn(Optional.of(crearGarantiaValida(orden)));
        when(ordenRepository.contarPiezasActivas(13L)).thenReturn(3);
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> inv.getArgument(0));

        OrdenTrabajoDto resultado = ordenTrabajoService.avanzarEstado(13L, null);

        assertEquals(EstadoOrden.FINALIZADA, resultado.estado());
        assertEquals(Boolean.FALSE, resultado.cronometroActivo());
        assertNull(resultado.cronometroInicioAt());
        assertTrue(resultado.tiempoTrabajadoMin() >= 35, "Debe acumular los 15 min previos + al menos 20 min transcurridos");
        assertEquals(3, resultado.cantidadPiezas());
        assertEquals(5, resultado.checklistCompletados());
        assertEquals("VIGENTE", resultado.estadoGarantia());
        assertEquals(Long.valueOf(2L), resultado.mecanicoAsignadoId());
    }

    @Test
    void avanzarEstado_deFinalizadaAEntregada_sinPagoRegistrado_lanzaConflicto() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(19L, EstadoOrden.FINALIZADA);
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(19L)).thenReturn(Optional.of(orden));
        when(garantiaRepository.findByOrdenId(19L)).thenReturn(Optional.of(crearGarantiaValida(orden)));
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
        when(garantiaRepository.findByOrdenId(19L)).thenReturn(Optional.of(crearGarantiaValida(orden)));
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
        when(garantiaRepository.findByOrdenId(20L)).thenReturn(Optional.empty());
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
    void listar_devuelveConteosRealesDatosClienteGarantiaYChecklistEnLoteSinNMasUno() {
        autenticar("admin");
        OrdenTrabajo conChecklist = crearOrden(13L, EstadoOrden.EN_PROCESO);
        OrdenTrabajo sinChecklist = crearOrden(19L, EstadoOrden.DIAGNOSTICO);

        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findAllByOrderByCreadoAtDesc()).thenReturn(List.of(conChecklist, sinChecklist));
        when(ordenRepository.contarPiezasActivasPorOrdenIds(List.of(13L, 19L)))
                .thenReturn(List.<Object[]>of(new Object[]{13L, 3L}));
        when(garantiaRepository.findByOrdenIdIn(List.of(13L, 19L)))
                .thenReturn(List.of(crearGarantiaValida(conChecklist)));

        List<OrdenTrabajoDto> lista = ordenTrabajoService.listar(null);

        assertEquals(2, lista.size());
        assertEquals(3, lista.get(0).cantidadPiezas());
        assertEquals(5, lista.get(0).checklistCompletados());
        assertEquals("VIGENTE", lista.get(0).estadoGarantia());
        assertTrue(lista.get(0).tieneGarantia());
        assertEquals("Carlos Mendoza", lista.get(0).clienteNombre());
        assertEquals("Honda", lista.get(0).vehiculoMarca());
        assertEquals("CB190R", lista.get(0).vehiculoModelo());
        assertEquals("Mec\u00e1nico Juan", lista.get(0).mecanicoAsignadoNombre());

        assertEquals(0, lista.get(1).cantidadPiezas());
        assertEquals(0, lista.get(1).checklistCompletados());
        assertEquals("PENDIENTE", lista.get(1).estadoGarantia());
        assertFalse(lista.get(1).tieneGarantia());

        verify(ordenRepository, times(1)).contarPiezasActivasPorOrdenIds(anyCollection());
        verify(garantiaRepository, times(1)).findByOrdenIdIn(anyCollection());
        verify(ordenRepository, never()).contarPiezasActivas(any());
        verify(garantiaRepository, never()).existsByOrdenId(any());
    }

    @Test
    void consultarHistorialPorPlaca_normalizaGuionesYMayusculasYOcultaMontosParaMecanico() {
        autenticar("empleado1");
        OrdenTrabajo entregada = crearOrden(6L, EstadoOrden.ENTREGADA);
        OrdenTrabajo enProceso = crearOrden(13L, EstadoOrden.EN_PROCESO);

        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));
        when(ordenRepository.findHistorialPorPlacaNormalizada("CCC789")).thenReturn(List.of(enProceso, entregada));
        when(ordenRepository.contarPiezasActivasPorOrdenIds(List.of(13L, 6L)))
                .thenReturn(List.<Object[]>of(new Object[]{13L, 4L}));
        when(garantiaRepository.findByOrdenIdIn(List.of(13L, 6L)))
                .thenReturn(List.of(crearGarantiaValida(entregada)));

        List<OrdenTrabajoDto> historial = ordenTrabajoService.consultarHistorialPorPlaca(" ccc-789 ", false);

        assertEquals(2, historial.size());
        assertNull(historial.get(0).costoManoObra());
        assertNull(historial.get(0).totalOrden());
        assertEquals(4, historial.get(0).cantidadPiezas());
        assertEquals("VIGENTE", historial.get(1).estadoGarantia());
        verify(ordenRepository).findHistorialPorPlacaNormalizada("CCC789");
    }

    @Test
    void consultarHistorialPorPlaca_conSoloEntregadasTrue_filtraUnicamenteEntregadas() {
        autenticar("admin");
        OrdenTrabajo entregada = crearOrden(6L, EstadoOrden.ENTREGADA);
        OrdenTrabajo enProceso = crearOrden(13L, EstadoOrden.EN_PROCESO);

        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findHistorialPorPlacaNormalizada("CCC789")).thenReturn(List.of(enProceso, entregada));
        when(ordenRepository.contarPiezasActivasPorOrdenIds(List.of(6L))).thenReturn(List.of());
        when(garantiaRepository.findByOrdenIdIn(List.of(6L))).thenReturn(List.of(crearGarantiaValida(entregada)));

        List<OrdenTrabajoDto> historial = ordenTrabajoService.consultarHistorialPorPlaca("CCC-789", true);

        assertEquals(1, historial.size());
        assertEquals(6L, historial.get(0).id());
        assertEquals(new BigDecimal("40000"), historial.get(0).costoManoObra());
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

    private GarantiaOrden crearGarantiaValida(OrdenTrabajo orden) {
        GarantiaOrden g = new GarantiaOrden();
        ReflectionTestUtils.setField(g, "id", 100L + orden.getId());
        g.setOrden(orden);
        g.setKmEntrega(15000);
        g.setDiasCobertura(30);
        g.setKmLimiteCobertura(17000);
        g.setFechaVencimiento(LocalDate.now().plusDays(30));
        g.setChkTorqueSeguridad(true);
        g.setChkFrenosTransmision(true);
        g.setChkSistemaElectrico(true);
        g.setChkEstanqueidadEmpaques(true);
        g.setChkPruebaRutaAprobada(true);
        g.setEstadoGarantia(EstadoGarantia.VIGENTE);
        return g;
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
