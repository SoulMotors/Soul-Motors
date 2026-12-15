package com.soulmotors.api.bi.controller;

import com.soulmotors.api.bi.dto.*;
import com.soulmotors.api.bi.service.BiService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/bi")
@PreAuthorize("hasAnyRole('GERENTE', 'ADMINISTRADOR')")
public class BiController {

    private final BiService biService;

    public BiController(BiService biService) {
        this.biService = biService;
    }

    @GetMapping({"/resumen", "/gerencia"})
    public DashboardBiResumenDto obtenerResumen(
            @RequestParam(required = false) String periodo,
            @RequestParam(defaultValue = "MES") String granularidad,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "10") int topLimit,
            @RequestParam(required = false) Long vendedorId) {
        String gran = (periodo != null && !periodo.isBlank()) ? periodo : granularidad;
        return biService.obtenerResumenDashboard(gran, desde, hasta, topLimit, vendedorId);
    }

    @GetMapping("/ingresos-pnl")
    public List<IngresosPnlDto> obtenerIngresosPnl(
            @RequestParam(required = false) String periodo,
            @RequestParam(defaultValue = "MES") String granularidad,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        String gran = (periodo != null && !periodo.isBlank()) ? periodo : granularidad;
        return biService.obtenerIngresosPnl(gran, desde, hasta);
    }

    @GetMapping("/ventas-vendedor")
    public List<VentasVendedorDto> obtenerVentasVendedor(
            @RequestParam(required = false) String periodo,
            @RequestParam(defaultValue = "MES") String granularidad,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long vendedorId) {
        String gran = (periodo != null && !periodo.isBlank()) ? periodo : granularidad;
        return biService.obtenerVentasVendedor(gran, desde, hasta, vendedorId);
    }

    @GetMapping("/rotacion-piezas")
    public List<RotacionPiezaDto> obtenerRotacionPiezas(
            @RequestParam(required = false) String clasificacion) {
        return biService.obtenerRotacionPiezas(clasificacion);
    }

    @GetMapping("/top-piezas")
    public List<TopPiezaDto> obtenerTopPiezas(
            @RequestParam(required = false) String periodo,
            @RequestParam(defaultValue = "MES") String granularidad,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "10") int limite) {
        String gran = (periodo != null && !periodo.isBlank()) ? periodo : granularidad;
        return biService.obtenerTopPiezas(gran, desde, hasta, limite);
    }

    @GetMapping("/tasa-garantias")
    public List<TasaGarantiaDto> obtenerTasaGarantias(
            @RequestParam(required = false) String periodo,
            @RequestParam(defaultValue = "MES") String granularidad,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        String gran = (periodo != null && !periodo.isBlank()) ? periodo : granularidad;
        return biService.obtenerTasaGarantias(gran, desde, hasta);
    }

    @GetMapping("/cumplimiento-proveedores")
    public List<CumplimientoProveedorDto> obtenerCumplimientoProveedores() {
        return biService.obtenerCumplimientoProveedores();
    }

    @GetMapping({"/arqueo-caja", "/gerencia/flujo-caja"})
    public List<ArqueoCajaDto> obtenerArqueoCaja(
            @RequestParam(required = false) String periodo,
            @RequestParam(defaultValue = "MES") String granularidad,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        String gran = (periodo != null && !periodo.isBlank()) ? periodo : granularidad;
        return biService.obtenerArqueoCaja(gran, desde, hasta);
    }

    @GetMapping("/conteo-estados")
    public List<ConteoEstadoDto> obtenerConteoEstados() {
        return biService.obtenerConteoEstados();
    }

    @GetMapping({"/alertas-stock", "/stock-critico"})
    public List<AlertaStockDto> obtenerAlertasStock() {
        return biService.obtenerAlertasStock();
    }
}