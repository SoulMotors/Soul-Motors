package com.soulmotors.api.tarea;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CrearTareaRequest(
        Long asignadoAId,

        Long ordenId,

        @NotBlank(message = "El título de la tarea es obligatorio")
        @Size(max = 120, message = "El título no puede superar los 120 caracteres")
        String titulo,

        String descripcion,

        PrioridadTarea prioridad,

        LocalDate fechaProgramada
) {}