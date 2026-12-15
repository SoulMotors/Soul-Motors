package com.soulmotors.api.venta;

import java.math.BigDecimal;

public record ResumenTurnoDto(
        BigDecimal ingresosTurno,
        BigDecimal egresosTurno,
        BigDecimal balanceNeto,
        boolean cajaAbierta
) {}