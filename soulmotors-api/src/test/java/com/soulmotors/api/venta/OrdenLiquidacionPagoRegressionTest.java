package com.soulmotors.api.venta;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.detalleorden.ActualizarManoObraRequest;
import com.soulmotors.api.detalleorden.DetalleOrdenController;
import com.soulmotors.api.detalleorden.DetalleOrdenRepository;
import com.soulmotors.api.detalleorden.DetalleOrdenService;
import com.soulmotors.api.garantia.GarantiaOrdenService;
import com.soulmotors.api.inventario.repository.PiezaRepository;
import com.soulmotors.api.orden.EstadoOrden;
import com.soulmotors.api.orden.OrdenTrabajo;
import com.soulmotors.api.orden.OrdenTrabajoController;
import com.soulmotors.api.orden.OrdenTrabajoRepository;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.bind.annotation.PatchMapping;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrdenLiquidacionPagoRegressionTest {

    private MovimientoCajaRepository movRepo;
    private PagoRepository pagoRepo;
    private UsuarioRepository usuarioRepo;
    private GarantiaOrdenService garantiaOrdenService;
    private EntityManager em;
    private CajaFinanzasService service;
    private Validator validator;

    @BeforeEach
    void setUp() {
        movRepo = mock(MovimientoCajaRepository.class);
        pagoRepo = mock(PagoRepository.class);
        usuarioRepo = mock(UsuarioRepository.class);
        garantiaOrdenService = mock(GarantiaOrdenService.class);
        em = mock(EntityManager.class);

        service = new CajaFinanzasService(movRepo, pagoRepo, usuarioRepo, garantiaOrdenService);
        ReflectionTestUtils.setField(service, "em", em);

        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void noExisteRutaDuplicadaPatchManoObraEntreControladores() {
        long mappingsEnOrdenController = Arrays.stream(OrdenTrabajoController.class.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(PatchMapping.class))
                .map(m -> m.getAnnotation(PatchMapping.class))
                .flatMap(ann -> Arrays.stream(ann.value()))
                .filter(path -> path.contains("mano-obra"))
                .count();

        long mappingsEnDetalleController = Arrays.stream(DetalleOrdenController.class.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(PatchMapping.class))
                .map(m -> m.getAnnotation(PatchMapping.class))
                .flatMap(ann -> Arrays.stream(ann.value()))
                .filter(path -> path.contains("mano-obra"))
                .count();

        assertEquals(0L, mappingsEnOrdenController, "OrdenTrabajoController no debe exponer PATCH mano-obra duplicado");
        assertEquals(1L, mappingsEnDetalleController, "DetalleOrdenController debe ser el unico manejador de PATCH mano-obra");
    }

    @Test
    void pagarOrdenConMarcarEntregadaTrueActualizaEstadoAEntregada() {
        configurarEscenarioOrdenFinalizada(19L, "FINALIZADA", false, true, new BigDecimal("40000.00"));

        PagarOrdenRequest req = new PagarOrdenRequest(
                new BigDecimal("40000.00"), "EFECTIVO", true, "COMP-001"
        );

        Map<String, Object> resp = service.cobrarOrdenTrabajo(19L, req, "admin");

        assertEquals("ENTREGADA", resp.get("estado"));
        assertEquals("PAGADO", resp.get("estadoPago"));
        assertEquals(new BigDecimal("40000.00"), resp.get("totalOrden"));
        verify(garantiaOrdenService).validarChecklistYGarantiaCompletos(19L, "cobrar y entregar");
    }

    @Test
    void pagarOrdenConGarantiaIncompletaLanzaConflictoYNoRegistraPago() {
        configurarEscenarioOrdenFinalizada(19L, "FINALIZADA", false, false, new BigDecimal("40000.00"));

        PagarOrdenRequest req = new PagarOrdenRequest(
                new BigDecimal("40000.00"), "EFECTIVO", true, null
        );

        assertThrows(ConflictoException.class, () -> service.cobrarOrdenTrabajo(19L, req, "admin"));
        verify(pagoRepo, never()).save(any());
        verify(movRepo, never()).save(any());
    }

    @Test
    void pagarOrdenConMarcarEntregadaFalseMantieneEstadoFinalizada() {
        configurarEscenarioOrdenFinalizada(19L, "FINALIZADA", false, true, new BigDecimal("40000.00"));

        PagarOrdenRequest req = new PagarOrdenRequest(
                new BigDecimal("40000.00"), "EFECTIVO", false, null
        );

        Map<String, Object> resp = service.cobrarOrdenTrabajo(19L, req, "admin");

        assertEquals("FINALIZADA", resp.get("estado"));
        assertEquals("PAGADO", resp.get("estadoPago"));
    }

    @Test
    void pagarOrdenDuplicadaLanzaConflictoException() {
        configurarEscenarioOrdenFinalizada(19L, "FINALIZADA", true, true, new BigDecimal("40000.00"));

        PagarOrdenRequest req = new PagarOrdenRequest(
                new BigDecimal("40000.00"), "EFECTIVO", true, null
        );

        ConflictoException ex = assertThrows(ConflictoException.class,
                () -> service.cobrarOrdenTrabajo(19L, req, "admin"));
        assertTrue(ex.getMessage().contains("ya cuenta con un pago registrado"));
        verify(pagoRepo, never()).save(any());
    }

    @Test
    void referenciaComprobanteMayorA100CaracteresEsRechazadaPorValidacionYServicio() {
        String refLarga = "R".repeat(101);
        PagarOrdenRequest req = new PagarOrdenRequest(
                new BigDecimal("40000.00"), "EFECTIVO", true, refLarga
        );

        assertFalse(validator.validate(req).isEmpty(), "Bean Validation debe rechazar referenciaComprobante > 100");

        configurarEscenarioOrdenFinalizada(19L, "FINALIZADA", false, true, new BigDecimal("40000.00"));
        assertThrows(ConflictoException.class, () -> service.cobrarOrdenTrabajo(19L, req, "admin"));
    }

    @Test
    void listarPendientesCobroExcluyeOrdenesConPagoRegistrado() {
        Query qPendientes = mock(Query.class);
        when(qPendientes.setParameter(eq("filtro"), any())).thenReturn(qPendientes);
        when(qPendientes.getResultList()).thenReturn(java.util.List.of());
        when(em.createNativeQuery(contains("NOT EXISTS (SELECT 1 FROM pago p WHERE p.orden_id = ot.id)"))).thenReturn(qPendientes);

        java.util.List<java.util.Map<String, Object>> resultado = service.listarOrdenesPendientesCobro(null);

        assertTrue(resultado.isEmpty());
        verify(em).createNativeQuery(contains("NOT EXISTS (SELECT 1 FROM pago p WHERE p.orden_id = ot.id)"));
    }

    @Test
    void actualizarManoObraEnOrdenYaPagadaTomaLockForUpdateYLanzaConflictoException() {
        DetalleOrdenRepository detalleRepo = mock(DetalleOrdenRepository.class);
        OrdenTrabajoRepository ordenRepo = mock(OrdenTrabajoRepository.class);
        PiezaRepository piezaRepo = mock(PiezaRepository.class);
        EntityManager emDetalle = mock(EntityManager.class);

        DetalleOrdenService detalleService = new DetalleOrdenService(
                detalleRepo, ordenRepo, piezaRepo, usuarioRepo, emDetalle
        );

        OrdenTrabajo ordenPagada = new OrdenTrabajo();
        ReflectionTestUtils.setField(ordenPagada, "id", 19L);
        ReflectionTestUtils.setField(ordenPagada, "estado", EstadoOrden.FINALIZADA);
        when(ordenRepo.findByIdForUpdate(19L)).thenReturn(Optional.of(ordenPagada));

        Query qPago = mock(Query.class);
        when(qPago.setParameter("id", 19L)).thenReturn(qPago);
        when(qPago.getSingleResult()).thenReturn(true);
        when(emDetalle.createNativeQuery("SELECT EXISTS(SELECT 1 FROM pago WHERE orden_id = :id)")).thenReturn(qPago);

        ActualizarManoObraRequest req = new ActualizarManoObraRequest(new BigDecimal("35000.00"));

        ConflictoException ex = assertThrows(ConflictoException.class,
                () -> detalleService.actualizarManoObra(19L, req));
        assertTrue(ex.getMessage().contains("ya tiene un pago registrado"));
        verify(ordenRepo).findByIdForUpdate(19L);
        verify(ordenRepo, never()).findById(any());
        verify(ordenRepo, never()).save(any());
    }

    @Test
    void rechazarPiezaEnOrdenYaPagadaLanzaMensajeCorrectoDeRechazo() {
        DetalleOrdenRepository detalleRepo = mock(DetalleOrdenRepository.class);
        OrdenTrabajoRepository ordenRepo = mock(OrdenTrabajoRepository.class);
        PiezaRepository piezaRepo = mock(PiezaRepository.class);
        EntityManager emDetalle = mock(EntityManager.class);

        DetalleOrdenService detalleService = new DetalleOrdenService(
                detalleRepo, ordenRepo, piezaRepo, usuarioRepo, emDetalle
        );

        OrdenTrabajo ordenPagada = new OrdenTrabajo();
        ReflectionTestUtils.setField(ordenPagada, "id", 19L);
        ReflectionTestUtils.setField(ordenPagada, "estado", EstadoOrden.FINALIZADA);
        when(ordenRepo.findByIdForUpdate(19L)).thenReturn(Optional.of(ordenPagada));

        Query qPago = mock(Query.class);
        when(qPago.setParameter("id", 19L)).thenReturn(qPago);
        when(qPago.getSingleResult()).thenReturn(true);
        when(emDetalle.createNativeQuery("SELECT EXISTS(SELECT 1 FROM pago WHERE orden_id = :id)")).thenReturn(qPago);

        ConflictoException ex = assertThrows(ConflictoException.class,
                () -> detalleService.rechazarPieza(19L, 5L));
        assertEquals("No se pueden rechazar repuestos en una orden que ya tiene un pago registrado.", ex.getMessage());
        verify(ordenRepo).findByIdForUpdate(19L);
        verify(ordenRepo, never()).findById(any());
        verify(detalleRepo, never()).save(any());
    }

    private void configurarEscenarioOrdenFinalizada(
            Long ordenId, String estado, boolean yaPagada, boolean tieneGarantia, BigDecimal total) {
        Usuario admin = mock(Usuario.class);
        when(admin.getId()).thenReturn(1L);
        when(admin.getUsername()).thenReturn("admin");
        when(admin.getNombre()).thenReturn("Administrador");
        when(usuarioRepo.findByUsername("admin")).thenReturn(Optional.of(admin));

        OrdenTrabajo orden = new OrdenTrabajo();
        ReflectionTestUtils.setField(orden, "id", ordenId);
        when(em.find(OrdenTrabajo.class, ordenId)).thenReturn(orden);

        Query qEstado = mock(Query.class);
        when(qEstado.setParameter("id", ordenId)).thenReturn(qEstado);
        when(qEstado.getSingleResult()).thenReturn(estado);
        when(em.createNativeQuery("SELECT estado FROM orden_trabajo WHERE id = :id FOR UPDATE")).thenReturn(qEstado);

        Query qPago = mock(Query.class);
        when(qPago.setParameter("id", ordenId)).thenReturn(qPago);
        when(qPago.getSingleResult()).thenReturn(yaPagada);
        when(em.createNativeQuery("SELECT EXISTS(SELECT 1 FROM pago WHERE orden_id = :id)")).thenReturn(qPago);

        if (!tieneGarantia) {
            doThrow(new ConflictoException("Debe registrar el Checklist T\u00e9cnico de calidad y los datos de garant\u00eda antes de cobrar y entregar la orden."))
                    .when(garantiaOrdenService).validarChecklistYGarantiaCompletos(ordenId, "cobrar y entregar");
        } else {
            doNothing().when(garantiaOrdenService).validarChecklistYGarantiaCompletos(ordenId, "cobrar y entregar");
        }

        Query qTotal = mock(Query.class);
        when(qTotal.setParameter("id", ordenId)).thenReturn(qTotal);
        when(qTotal.getSingleResult()).thenReturn(total);
        when(em.createNativeQuery("SELECT COALESCE(total_orden, 0) FROM orden_trabajo WHERE id = :id")).thenReturn(qTotal);

        Query qUpdate = mock(Query.class);
        when(qUpdate.setParameter(anyString(), any())).thenReturn(qUpdate);
        when(qUpdate.executeUpdate()).thenReturn(1);
        when(em.createNativeQuery(startsWith("UPDATE orden_trabajo SET"))).thenReturn(qUpdate);

        when(pagoRepo.save(any(Pago.class))).thenAnswer(inv -> {
            Pago p = inv.getArgument(0);
            ReflectionTestUtils.setField(p, "id", 99L);
            return p;
        });

        when(movRepo.save(any(MovimientoCaja.class))).thenAnswer(inv -> {
            MovimientoCaja m = inv.getArgument(0);
            ReflectionTestUtils.setField(m, "id", 199L);
            return m;
        });
    }
}
