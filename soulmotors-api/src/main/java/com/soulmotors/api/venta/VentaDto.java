package com.soulmotors.api.venta;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record VentaDto(
        Long id,
        Long clienteId,
        String clienteDocumento,
        String clienteNombre,
        Long vendedorId,
        String vendedorNombre,
        LocalDateTime fechaVenta,
        BigDecimal subtotal,
        BigDecimal iva,
        BigDecimal total,
        EstadoVenta estado,
        String metodoPago,
        String observaciones,
        List<DetalleVentaDto> detalles,
        LocalDateTime creadoAt
) {}