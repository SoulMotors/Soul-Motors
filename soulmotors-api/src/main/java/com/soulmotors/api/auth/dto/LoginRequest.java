package com.soulmotors.api.auth.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @Size(max = 120) String correo,
        @Size(max = 120) String username,
        @NotBlank(message = "La contraseña es obligatoria") @Size(max = 100) String password) {

    public LoginRequest(String username, String password) {
        this(null, username, password);
    }

    @AssertTrue(message = "El correo o usuario es obligatorio")
    public boolean isIdentificadorValido() {
        return (correo != null && !correo.isBlank()) || (username != null && !username.isBlank());
    }

    public String identificador() {
        if (correo != null && !correo.isBlank()) {
            return correo.trim();
        }
        return username != null ? username.trim() : "";
    }
}