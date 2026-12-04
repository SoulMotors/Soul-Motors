package com.soulmotors.api.venta;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
public class CajaFinanzasController {

    private final CajaFinanzasService service;

    public CajaFinanzasController(CajaFinanzasService service) {
        this.service = service;
    }

    @GetMapping("/caja/resumen-turno")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'VENDEDOR', 'GERENTE')")
    public ResumenTurnoDto resumenTurno() {
        return service.obtenerResumenTurno();
    }

    @GetMapping("/caja")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'VENDEDOR', 'GERENTE')")
    public List<MovimientoCajaDto> listarCaja(
            @RequestParam(required = false) String fecha,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return service.listarMovimientos(fecha, desde, hasta);
    }

    @PostMapping("/caja")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<MovimientoCajaDto> crearMovimiento(
            @Valid @RequestBody CrearMovimientoCajaRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.registrarMovimientoManual(request, authentication.getName()));
    }

    @GetMapping("/finanzas/tendencias")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE')")
    public List<TendenciaFinancieraDto> tendenciasFinancieras(
            @RequestParam(defaultValue = "MES") String periodo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "true") boolean incluirEgresos) {
        return service.obtenerTendencias(periodo, desde, hasta, incluirEgresos);
    }

    @GetMapping("/ordenes/pendientes-cobro")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'VENDEDOR', 'GERENTE')")
    public List<Map<String, Object>> ordenesPendientesCobro(@RequestParam(required = false) String q) {
        return service.listarOrdenesPendientesCobro(q);
    }

    @PostMapping("/ordenes/{ordenId}/pagos")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'VENDEDOR')")
    public ResponseEntity<MovimientoCajaDto> pagarOrden(
            @PathVariable Long ordenId,
            @RequestBody(required = false) Map<String, BigDecimal> body,
            Authentication authentication) {
        BigDecimal monto = body != null ? body.get("monto") : null;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.cobrarOrdenTrabajo(ordenId, monto, authentication.getName()));
    }
}