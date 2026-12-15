package com.soulmotors.api.pedidoproveedor.dto;

import com.soulmotors.api.pedidoproveedor.model.EstadoPedido;
import com.soulmotors.api.pedidoproveedor.model.PedidoProveedor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record PedidoProveedorDto(
        Long id,
        Long proveedorId,
        String proveedorNit,
        String proveedorNombre,
        Long usuarioId,
        String usuarioNombre,
        Long pedidoOrigenId,
        LocalDateTime fechaPedido,
        LocalDate fechaEntregaEstimada,
        LocalDateTime fechaEntregaReal,
        EstadoPedido estado,
        BigDecimal totalCosto,
        String motivoIncumplimiento,
        LocalDateTime creadoAt,
        LocalDateTime actualizadoAt,
        List<DetallePedidoDto> detalles
) {
    public static PedidoProveedorDto from(PedidoProveedor p) {
        List<DetallePedidoDto> items = p.getDetalles() == null
                ? List.of()
                : p.getDetalles().stream().map(DetallePedidoDto::from).toList();

        return new PedidoProveedorDto(
                p.getId(),
                p.getProveedor().getId(),
                p.getProveedor().getNit(),
                p.getProveedor().getNombre(),
                p.getUsuario().getId(),
                p.getUsuario().getNombre(),
                p.getPedidoOrigen() != null ? p.getPedidoOrigen().getId() : null,
                p.getFechaPedido(),
                p.getFechaEntregaEstimada(),
                p.getFechaEntregaReal(),
                p.getEstado(),
                p.getTotalCosto(),
                p.getMotivoIncumplimiento(),
                p.getCreadoAt(),
                p.getActualizadoAt(),
                items
        );
    }
}