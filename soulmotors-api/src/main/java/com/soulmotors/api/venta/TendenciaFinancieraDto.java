package com.soulmotors.api.venta;

import java.math.BigDecimal;

public record TendenciaFinancieraDto(
        String periodo,
        BigDecimal ingresos,
        BigDecimal egresos,
        BigDecimal utilidadNeta
) {}