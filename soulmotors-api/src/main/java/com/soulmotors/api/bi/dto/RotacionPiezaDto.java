package com.soulmotors.api.bi.dto;
import java.math.BigDecimal;
public record RotacionPiezaDto(Long piezaId, String sku, String piezaNombre, String categoria, int stockActual, int stockMinimo, BigDecimal precioVenta, long unidadesConsumidas30d, long unidadesCompradas30d, long pedidosRecibidos30d, BigDecimal ritmoConsumoDiario, BigDecimal diasCoberturaEstimados, String clasificacionRotacion) {}
