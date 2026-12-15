package com.soulmotors.api.orden;

import jakarta.validation.constraints.NotNull;

public record ReasignarMecanicoRequest(
        @NotNull(message = "El mecanicoAsignadoId es obligatorio")
        Long mecanicoAsignadoId
) {}