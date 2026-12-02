package com.soulmotors.api.bi.model;
import com.soulmotors.api.common.ConflictoException;
public enum GranularidadBi {
    DIA, SEMANA, MES;
    public static GranularidadBi from(String v) {
        if (v == null || v.isBlank()) return MES;
        try { return GranularidadBi.valueOf(v.trim().toUpperCase()); }
        catch (IllegalArgumentException e) { throw new ConflictoException("Granularidad no valida: " + v); }
    }
}
