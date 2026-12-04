package com.soulmotors.api.orden;

public record CargaMecanicoDto(
        Long usuarioId,
        String nombre,
        String especialidad,
        long ordenesActivas
) {}