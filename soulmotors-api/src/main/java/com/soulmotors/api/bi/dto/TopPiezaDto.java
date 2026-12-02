package com.soulmotors.api.bi.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
public record TopPiezaDto(String granularidad, LocalDate periodo, long ranking, Long piezaId, String sku, String piezaNombre, String categoria, long totalUnidades, BigDecimal totalFacturado) {}
