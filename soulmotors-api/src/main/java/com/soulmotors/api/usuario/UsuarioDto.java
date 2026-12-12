package com.soulmotors.api.usuario;

public record UsuarioDto(
        Long id,
        String nombre,
        String correo,
        String telefono,
        String rol
) {}