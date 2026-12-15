package com.soulmotors.api.bi.model;

import com.soulmotors.api.common.ConflictoException;

public enum GranularidadBi {
    DIA, SEMANA, MES, TRIMESTRE, ANIO;

    public static GranularidadBi from(String v) {
        if (v == null || v.isBlank()) return MES;
        String norm = v.trim().toUpperCase().replace("Ñ", "N");
        try {
            return GranularidadBi.valueOf(norm);
        } catch (IllegalArgumentException e) {
            throw new ConflictoException("Granularidad no valida: " + v);
        }
    }
}