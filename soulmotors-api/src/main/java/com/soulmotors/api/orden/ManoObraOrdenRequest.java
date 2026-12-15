package com.soulmotors.api.orden;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

public record ManoObraOrdenRequest(
        @NotNull(message = "El costo de mano de obra es obligatorio")
        @PositiveOrZero(message = "El costo de mano de obra no puede ser negativo")
        BigDecimal costoManoObra
) {}