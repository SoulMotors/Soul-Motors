 package com.soulmotors.api.trabajador;

import com.soulmotors.api.usuario.Rol;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CrearTrabajadorRequest(
        @NotBlank(message = "El nombre es obligatorio") @Size(max = 100) String nombre,
        @NotBlank(message = "El correo es obligatorio") @Email(message = "Correo inválido") @Size(max = 120) String correo,
        @Size(max = 50) String username,
        @NotBlank(message = "La contraseña es obligatoria") @Size(min = 6, max = 100) String password,
        @NotNull(message = "El rol es obligatorio") Rol rol,
        @NotBlank(message = "La cédula es obligatoria") @Size(max = 30) String cedula,
        @Size(max = 30) String telefono,
        @Min(1) @Max(80) Integer horasLaboralesSem,
        @Size(max = 80) String cargo,
        @Size(max = 80) String especialidad) {
}