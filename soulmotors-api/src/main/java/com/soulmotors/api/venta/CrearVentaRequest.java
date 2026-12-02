package com.soulmotors.api.venta;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record CrearVentaRequest(
        Long clienteId,
        MetodoPago metodoPago,
        String referenciaComprobante,
        String observaciones,

        @NotEmpty(message = "La venta debe incluir al menos una pieza")
        @Valid
        List<ItemVentaRequest> items
) {}