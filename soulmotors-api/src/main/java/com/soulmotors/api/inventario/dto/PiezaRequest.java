package com.soulmotors.api.inventario.dto;

import com.soulmotors.api.inventario.model.TipoPieza;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record PiezaRequest(
        @NotBlank(message = "El SKU es obligatorio")
        @Size(max = 50, message = "El SKU no puede superar 50 caracteres")
        String sku,

        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 100, message = "El nombre no puede superar 100 caracteres")
        String nombre,

        @NotNull(message = "La categoría es obligatoria (Repuesto o Accesorio)")
        TipoPieza categoria,

        @Size(max = 50, message = "El sistema no puede superar 50 caracteres")
        String sistema,

        String imagenUrl,

        @NotNull(message = "El precio de venta es obligatorio")
        @DecimalMin(value = "0.00", message = "El precio de venta debe ser mayor o igual a 0")
        BigDecimal precioVenta,

        @Min(value = 0, message = "El stock inicial no puede ser negativo")
        Integer stockInicial,

        @NotNull(message = "El stock mínimo es obligatorio")
        @Min(value = 0, message = "El stock mínimo no puede ser negativo")
        Integer stockMinimo,

        @Min(value = 1, message = "El stock máximo debe ser mayor a 0")
        Integer stockMaximo
) {}