package com.soulmotors.api.bi.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
public record ArqueoCajaDto(String granularidad, LocalDate periodo, String metodoPago, long cantidadMovimientos, BigDecimal totalIngresos, BigDecimal totalEgresos, BigDecimal saldoNeto) {}
