package com.soulmotors.api.inventario.dto;

import com.soulmotors.api.inventario.model.TipoPieza;
import java.math.BigDecimal;

public record PiezaResponse(
        Long id,
        String sku,
        String nombre,
        TipoPieza categoria,
        String sistema,
        String imagenUrl,
        BigDecimal precioVenta,
        Integer stockActual,
        Integer stockMinimo,
        Integer stockMaximo,
        boolean bajoMinimo
) {}