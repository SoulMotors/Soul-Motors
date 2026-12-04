package com.soulmotors.api.venta;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record MovimientoCajaDto(
        Long id,
        String hora,
        TipoMovimientoCaja tipo,
        String concepto,
        String usuario,
        BigDecimal monto,
        LocalDateTime creadoAt
) {}