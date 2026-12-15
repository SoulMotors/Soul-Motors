 package com.soulmotors.api.orden;

import jakarta.validation.constraints.NotBlank;

public record CronometroRequest(
        @NotBlank(message = "La acción del cronómetro es obligatoria (INICIAR o PAUSAR)")
        String accion
) {}