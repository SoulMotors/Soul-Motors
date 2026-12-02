package com.soulmotors.api.bi.dto;
import com.soulmotors.api.bi.model.GranularidadBi;
import java.time.LocalDate;
import java.util.List;
public record DashboardBiResumenDto(GranularidadBi granularidad, LocalDate desde, LocalDate hasta, List<IngresosPnlDto> ingresosPnl, List<ArqueoCajaDto> arqueoCaja, List<VentasVendedorDto> ventasVendedor, List<TopPiezaDto> topPiezas, List<RotacionPiezaDto> rotacionPiezas, List<TasaGarantiaDto> tasaGarantias, List<CumplimientoProveedorDto> cumplimientoProveedores, List<ConteoEstadoDto> conteoEstados, List<AlertaStockDto> alertasStock) {}
