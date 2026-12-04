package com.soulmotors.api.inventario.dto;

import com.soulmotors.api.inventario.model.TipoPieza;

public record PiezaTallerResponse(
        Long id,
        String sku,
        String nombre,
        TipoPieza categoria,
        String sistema,
        String imagenUrl,
        Integer stockActual,
        Integer stockMinimo,
        Integer stockMaximo,
        boolean bajoMinimo
) {}