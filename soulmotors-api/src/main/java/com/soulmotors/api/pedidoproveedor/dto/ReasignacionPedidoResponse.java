package com.soulmotors.api.pedidoproveedor.dto;

public record ReasignacionPedidoResponse(
        String mensaje,
        PedidoProveedorDto pedidoOriginal,
        PedidoProveedorDto pedidoNuevo
) {
}