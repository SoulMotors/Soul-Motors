package com.soulmotors.api.auditoria;

import java.time.LocalDateTime;
import java.util.Map;

public record RegistroAuditoriaDto(
        Long id,
        String tablaAfectada,
        String accion,
        Long usuarioId,
        String usuarioNombre,
        String usuarioUsername,
        Map<String, Object> detalle,
        LocalDateTime creadoAt
) {
    public static RegistroAuditoriaDto from(RegistroAuditoria r) {
        Long uId = r.getUsuario() != null ? r.getUsuario().getId() : null;
        String uNombre = r.getUsuario() != null ? r.getUsuario().getNombre() : "Sistema / Trigger BD";
        String uUsername = r.getUsuario() != null ? r.getUsuario().getUsername() : null;

        return new RegistroAuditoriaDto(
                r.getId(),
                r.getTablaAfectada(),
                r.getAccion(),
                uId,
                uNombre,
                uUsername,
                r.getDetalle(),
                r.getCreadoAt()
        );
    }
}