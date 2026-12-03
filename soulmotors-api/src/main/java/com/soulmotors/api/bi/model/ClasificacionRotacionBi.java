package com.soulmotors.api.bi.model;

import com.soulmotors.api.common.ConflictoException;

public enum ClasificacionRotacionBi {
    ALTA_ROTACION,
    MEDIA_ROTACION,
    BAJA_ROTACION;

    public static ClasificacionRotacionBi from(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String normalizado = valor.trim().toUpperCase();
        return switch (normalizado) {
            case "ALTA", "ALTA_ROTACION" -> ALTA_ROTACION;
            case "MEDIA", "MEDIA_ROTACION" -> MEDIA_ROTACION;
            case "BAJA", "BAJA_ROTACION" -> BAJA_ROTACION;
            default -> throw new ConflictoException(
                    "Clasificación de rotación inválida: '" + valor
                            + "'. Valores permitidos: ALTA_ROTACION, MEDIA_ROTACION, BAJA_ROTACION."
            );
        };
    }
}