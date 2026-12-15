package com.soulmotors.api.pedidoproveedor.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public record CrearPedidoProveedorRequest(
        @NotNull(message = "El proveedor es obligatorio")
        Long proveedorId,

        LocalDate fechaEntregaEstimada,

        Boolean emitirInmediatamente,

        @NotEmpty(message = "Debe incluir al menos una pieza en el pedido")
        @Valid
        List<ItemPedidoRequest> items
) {
}