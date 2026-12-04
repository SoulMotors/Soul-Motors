package com.soulmotors.api.venta;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CrearMovimientoCajaRequest(
        @NotNull(message = "El tipo de movimiento es obligatorio (INGRESO o EGRESO)")
        TipoMovimientoCaja tipo,

        @Size(max = 50)
        String categoria,

        @NotBlank(message = "El concepto es obligatorio")
        @Size(max = 150, message = "El concepto no puede superar 150 caracteres")
        String concepto,

        @NotNull(message = "El monto es obligatorio")
        @DecimalMin(value = "0.01", message = "El monto debe ser mayor a 0")
        BigDecimal monto
) {}