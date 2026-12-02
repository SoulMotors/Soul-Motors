package com.soulmotors.api.bi.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
public record IngresosPnlDto(String granularidad, LocalDate periodo, long cantidadOrdenesPagadas, long cantidadVentasMostrador, BigDecimal ingresosTaller, BigDecimal ingresosMostrador, BigDecimal ingresosTotales, BigDecimal egresosComprasProveedor, BigDecimal margenOperativoNeto) {}
