package com.soulmotors.api.venta;

import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record PagarOrdenRequest(
        BigDecimal monto,
        String metodoPago,
        Boolean marcarEntregada,
        @Size(max = 100, message = "La referencia del comprobante no puede superar los 100 caracteres.")
        String referenciaComprobante
) {}
