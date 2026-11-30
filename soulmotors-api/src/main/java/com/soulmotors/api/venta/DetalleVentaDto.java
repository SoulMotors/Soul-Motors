package com.soulmotors.api.venta;

import java.math.BigDecimal;

public record DetalleVentaDto(
        Long id,
        Long piezaId,
        String piezaSku,
        String piezaNombre,
        Integer cantidad,
        BigDecimal precioUnitarioHistorico,
        BigDecimal subtotal
) {}