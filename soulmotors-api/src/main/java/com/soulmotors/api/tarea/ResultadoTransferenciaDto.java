package com.soulmotors.api.tarea;

import java.util.List;

public record ResultadoTransferenciaDto(
        Long empleadoAusenteId,
        String empleadoAusenteNombre,
        Long empleadoReceptorId,
        String empleadoReceptorNombre,
        int tareasTransferidas,
        int ordenesTransferidas,
        List<TareaDto> detalleTareas
) {}