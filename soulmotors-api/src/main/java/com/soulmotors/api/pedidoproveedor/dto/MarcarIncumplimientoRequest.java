package com.soulmotors.api.pedidoproveedor.dto;

import jakarta.validation.constraints.NotBlank;

public record MarcarIncumplimientoRequest(
        @NotBlank(message = "El motivo de incumplimiento es obligatorio")
        String motivoIncumplimiento
) {
}