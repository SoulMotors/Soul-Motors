package com.soulmotors.api.bi.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
public record VentasVendedorDto(String granularidad, LocalDate periodo, Long vendedorId, String vendedorNombre, long totalOperaciones, long operacionesMostrador, long operacionesTaller, BigDecimal montoTotalVendido, BigDecimal ticketPromedio) {}
