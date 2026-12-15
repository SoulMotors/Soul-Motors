package com.soulmotors.api.tarea;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record TransferirTareasRequest(
        @NotNull(message = "El empleadoAusenteId es obligatorio")
        Long empleadoAusenteId,

        LocalDate fecha,

        boolean incluirOrdenesTrabajo
) {}