package com.soulmotors.api.trabajador;

import java.time.LocalDateTime;

import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;

public record TrabajadorDto(
        Long id,
        String nombre,
        String correo,
        String username,
        Rol rol,
        String cedula,
        String telefono,
        Integer horasLaboralesSem,
        String cargo,
        String especialidad,
        boolean activo,
        LocalDateTime creadoAt,
        LocalDateTime actualizadoAt) {

    public static TrabajadorDto de(Usuario u) {
        return new TrabajadorDto(
                u.getId(),
                u.getNombre(),
                u.getCorreo(),
                u.getUsername(),
                u.getRol(),
                u.getCedula(),
                u.getTelefono(),
                u.getHorasLaboralesSem(),
                u.getCargo(),
                u.getEspecialidad(),
                u.isActivo(),
                u.getCreadoAt(),
                u.getActualizadoAt());
    }
}