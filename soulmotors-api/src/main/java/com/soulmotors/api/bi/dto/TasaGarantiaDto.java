package com.soulmotors.api.bi.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
public record TasaGarantiaDto(String granularidad, LocalDate periodo, long totalGarantiasEmitidas, long garantiasActivas, long garantiasVencidas, long garantiasReclamadas, long garantiasAnuladas, BigDecimal tasaReclamoPorcentaje) {}
