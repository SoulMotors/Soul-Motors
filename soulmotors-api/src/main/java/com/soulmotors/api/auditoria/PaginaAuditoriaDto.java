package com.soulmotors.api.auditoria;

import org.springframework.data.domain.Page;
import java.util.List;

public record PaginaAuditoriaDto(
        List<RegistroAuditoriaDto> contenido,
        int pagina,
        int tamanio,
        long totalElementos,
        int totalPaginas
) {
    public static PaginaAuditoriaDto from(Page<RegistroAuditoriaDto> page) {
        return new PaginaAuditoriaDto(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}