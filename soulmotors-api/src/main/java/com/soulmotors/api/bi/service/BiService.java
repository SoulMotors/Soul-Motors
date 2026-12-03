package com.soulmotors.api.bi.service;

import com.soulmotors.api.bi.dto.*;
import com.soulmotors.api.bi.model.ClasificacionRotacionBi;
import com.soulmotors.api.bi.model.GranularidadBi;
import com.soulmotors.api.bi.repository.BiQueryRepository;
import com.soulmotors.api.common.ConflictoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class BiService {

    private final BiQueryRepository biQueryRepository;

    public BiService(BiQueryRepository biQueryRepository) {
        this.biQueryRepository = biQueryRepository;
    }

    @Transactional(readOnly = true)
    public DashboardBiResumenDto obtenerResumenDashboard(String granularidadParam, LocalDate desde, LocalDate hasta, int limiteTop, Long vendedorId) {
        GranularidadBi granularidad = GranularidadBi.from(granularidadParam);
        validarRangoFechas(desde, hasta);
        int topNormalizado = normalizarLimite(limiteTop);

        return new DashboardBiResumenDto(
                granularidad,
                desde,
                hasta,
                biQueryRepository.consultarIngresosPnl(granularidad, desde, hasta),
                biQueryRepository.consultarArqueoCaja(granularidad, desde, hasta),
                biQueryRepository.consultarVentasVendedor(granularidad, desde, hasta, vendedorId),
                biQueryRepository.consultarTopPiezas(granularidad, desde, hasta, topNormalizado),
                biQueryRepository.consultarRotacionPiezas(null),
                biQueryRepository.consultarTasaGarantias(granularidad, desde, hasta),
                biQueryRepository.consultarCumplimientoProveedores(),
                biQueryRepository.consultarConteoEstados(),
                biQueryRepository.consultarAlertasStock()
        );
    }

    @Transactional(readOnly = true)
    public List<IngresosPnlDto> obtenerIngresosPnl(String granularidadParam, LocalDate desde, LocalDate hasta) {
        GranularidadBi granularidad = GranularidadBi.from(granularidadParam);
        validarRangoFechas(desde, hasta);
        return biQueryRepository.consultarIngresosPnl(granularidad, desde, hasta);
    }

    @Transactional(readOnly = true)
    public List<VentasVendedorDto> obtenerVentasVendedor(String granularidadParam, LocalDate desde, LocalDate hasta, Long vendedorId) {
        GranularidadBi granularidad = GranularidadBi.from(granularidadParam);
        validarRangoFechas(desde, hasta);
        return biQueryRepository.consultarVentasVendedor(granularidad, desde, hasta, vendedorId);
    }

    @Transactional(readOnly = true)
    public List<RotacionPiezaDto> obtenerRotacionPiezas(String clasificacion) {
        ClasificacionRotacionBi clasificacionEnum = ClasificacionRotacionBi.from(clasificacion);
        return biQueryRepository.consultarRotacionPiezas(clasificacionEnum);
    }

    @Transactional(readOnly = true)
    public List<TopPiezaDto> obtenerTopPiezas(String granularidadParam, LocalDate desde, LocalDate hasta, int limite) {
        GranularidadBi granularidad = GranularidadBi.from(granularidadParam);
        validarRangoFechas(desde, hasta);
        return biQueryRepository.consultarTopPiezas(granularidad, desde, hasta, normalizarLimite(limite));
    }

    @Transactional(readOnly = true)
    public List<TasaGarantiaDto> obtenerTasaGarantias(String granularidadParam, LocalDate desde, LocalDate hasta) {
        GranularidadBi granularidad = GranularidadBi.from(granularidadParam);
        validarRangoFechas(desde, hasta);
        return biQueryRepository.consultarTasaGarantias(granularidad, desde, hasta);
    }

    @Transactional(readOnly = true)
    public List<CumplimientoProveedorDto> obtenerCumplimientoProveedores() {
        return biQueryRepository.consultarCumplimientoProveedores();
    }

    @Transactional(readOnly = true)
    public List<ArqueoCajaDto> obtenerArqueoCaja(String granularidadParam, LocalDate desde, LocalDate hasta) {
        GranularidadBi granularidad = GranularidadBi.from(granularidadParam);
        validarRangoFechas(desde, hasta);
        return biQueryRepository.consultarArqueoCaja(granularidad, desde, hasta);
    }

    @Transactional(readOnly = true)
    public List<ConteoEstadoDto> obtenerConteoEstados() {
        return biQueryRepository.consultarConteoEstados();
    }

    @Transactional(readOnly = true)
    public List<AlertaStockDto> obtenerAlertasStock() {
        return biQueryRepository.consultarAlertasStock();
    }

    private void validarRangoFechas(LocalDate desde, LocalDate hasta) {
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new ConflictoException("La fecha 'desde' no puede ser posterior a 'hasta'.");
        }
    }

    private int normalizarLimite(int limite) {
        if (limite <= 0) return 10;
        return Math.min(limite, 50);
    }
}