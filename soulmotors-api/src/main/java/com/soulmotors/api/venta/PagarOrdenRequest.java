package com.soulmotors.api.venta;

import java.math.BigDecimal;

public record PagarOrdenRequest(
        BigDecimal monto,
        String metodoPago,
        Boolean marcarEntregada,
        String referenciaComprobante
) {}
