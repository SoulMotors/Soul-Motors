package com.soulmotors.api.orden;

import java.math.BigDecimal;

public record LiquidacionOrdenDto(
        Long ordenId,
        EstadoOrden estado,
        BigDecimal costoManoObra,
        BigDecimal totalPiezas,
        BigDecimal totalOrden,
        boolean garantiaEmitida
) {}