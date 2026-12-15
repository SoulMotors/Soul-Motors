package com.soulmotors.api.pedidoproveedor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ReasignarPedidoRequest(
        @NotNull(message = "El proveedor alternativo es obligatorio")
        Long nuevoProveedorId,

        @NotBlank(message = "El motivo de reasignación es obligatorio")
        String motivo
) {
}