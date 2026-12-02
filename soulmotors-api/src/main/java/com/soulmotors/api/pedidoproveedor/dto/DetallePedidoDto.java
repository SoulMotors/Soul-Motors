package com.soulmotors.api.pedidoproveedor.dto;

import com.soulmotors.api.pedidoproveedor.model.DetallePedidoProveedor;

import java.math.BigDecimal;

public record DetallePedidoDto(
        Long id,
        Long piezaId,
        String piezaSku,
        String piezaNombre,
        Integer cantidad,
        BigDecimal costoUnitarioPactado,
        BigDecimal subtotal
) {
    public static DetallePedidoDto from(DetallePedidoProveedor d) {
        return new DetallePedidoDto(
                d.getId(),
                d.getPieza().getId(),
                d.getPieza().getSku(),
                d.getPieza().getNombre(),
                d.getCantidad(),
                d.getCostoUnitarioPactado(),
                d.getSubtotal()
        );
    }
}