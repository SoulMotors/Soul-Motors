 package com.soulmotors.api.tarea;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record TareaDto(
        Long id,
        Long asignadoAId,
        String asignadoANombre,
        Long creadoPorId,
        String creadoPorNombre,
        Long reasignadoDeId,
        String reasignadoDeNombre,
        Long ordenId,
        String titulo,
        String descripcion,
        PrioridadTarea prioridad,
        EstadoTarea estado,
        LocalDate fechaProgramada,
        LocalDateTime creadoAt,
        LocalDateTime actualizadoAt
) {
    public static TareaDto from(Tarea t) {
        return new TareaDto(
                t.getId(),
                t.getAsignadoA() != null ? t.getAsignadoA().getId() : null,
                t.getAsignadoA() != null ? t.getAsignadoA().getNombre() : null,
                t.getCreadoPor() != null ? t.getCreadoPor().getId() : null,
                t.getCreadoPor() != null ? t.getCreadoPor().getNombre() : null,
                t.getReasignadoDe() != null ? t.getReasignadoDe().getId() : null,
                t.getReasignadoDe() != null ? t.getReasignadoDe().getNombre() : null,
                t.getOrden() != null ? t.getOrden().getId() : null,
                t.getTitulo(),
                t.getDescripcion(),
                t.getPrioridad(),
                t.getEstado(),
                t.getFechaProgramada(),
                t.getCreadoAt(),
                t.getActualizadoAt()
        );
    }
}