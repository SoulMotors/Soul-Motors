package com.soulmotors.api.tarea;

public record CargaEmpleadoDto(
        Long usuarioId,
        String nombre,
        String rol,
        long tareasActivasDia,
        long ordenesActivas,
        long cargaTotal
) {}