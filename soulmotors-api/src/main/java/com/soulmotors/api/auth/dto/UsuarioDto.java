package com.soulmotors.api.auth.dto;

import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;

public record UsuarioDto(
        Long id,
        String nombre,
        String correo,
        String username,
        Rol rol,
        String cargo,
        String especialidad,
        Integer horasLaboralesSem) {

    public static UsuarioDto de(Usuario u) {
        return new UsuarioDto(
                u.getId(),
                u.getNombre(),
                u.getCorreo(),
                u.getUsername(),
                u.getRol(),
                u.getCargo(),
                u.getEspecialidad(),
                u.getHorasLaboralesSem() != null ? u.getHorasLaboralesSem() : 48);
    }
}