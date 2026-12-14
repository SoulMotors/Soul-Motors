package com.soulmotors.api.cita.dto;

import jakarta.validation.constraints.NotBlank;

public record ActualizarEstadoCitaRequest(
        @NotBlank(message = "El estado es obligatorio")
        String estado,
        String observaciones
) {
}
