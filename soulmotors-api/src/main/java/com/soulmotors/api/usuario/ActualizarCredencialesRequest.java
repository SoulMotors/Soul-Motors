package com.soulmotors.api.usuario;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ActualizarCredencialesRequest(
        @NotBlank @Size(max = 100) String nombre,
        @NotBlank @Email @Size(max = 120) String correo,
        @Size(max = 30) String telefono,
        @Size(min = 8, max = 64) String password // opcional: si es null o vacío, no se cambia
) {}