package com.soulmotors.api.auditoria;

import com.soulmotors.api.common.NoEncontradoException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class AuditoriaService {

    private static final int MAX_PAGE_SIZE = 100;

    private final RegistroAuditoriaRepository auditoriaRepository;

    public AuditoriaService(RegistroAuditoriaRepository auditoriaRepository) {
        this.auditoriaRepository = auditoriaRepository;
    }

    public PaginaAuditoriaDto consultarPaginado(
            Long usuarioId,
            String tabla,
            String accion,
            LocalDate desde,
            LocalDate hasta,
            int page,
            int size) {

        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new IllegalArgumentException("La fecha 'desde' no puede ser posterior a la fecha 'hasta'.");
        }

        int paginaSegura = Math.max(page, 0);
        int tamanioSeguro = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        Pageable pageable = PageRequest.of(
                paginaSegura,
                tamanioSeguro,
                Sort.by(Sort.Order.desc("creadoAt"), Sort.Order.desc("id"))
        );

        String tablaLimpia = normalizarFiltro(tabla);
        String accionLimpia = normalizarFiltro(accion);
        LocalDateTime fechaDesde = desde != null ? desde.atStartOfDay() : null;
        LocalDateTime fechaHasta = hasta != null ? hasta.atTime(LocalTime.MAX) : null;

        Page<RegistroAuditoriaDto> resultado = auditoriaRepository
                .buscarPaginado(usuarioId, tablaLimpia, accionLimpia, fechaDesde, fechaHasta, pageable)
                .map(RegistroAuditoriaDto::from);

        return PaginaAuditoriaDto.from(resultado);
    }

    public RegistroAuditoriaDto obtenerPorId(Long id) {
        RegistroAuditoria registro = auditoriaRepository.findById(id)
                .orElseThrow(() -> new NoEncontradoException("Registro de auditoría no encontrado con id: " + id));
        return RegistroAuditoriaDto.from(registro);
    }

    public List<String> listarTablasAuditadas() {
        return auditoriaRepository.listarTablasAuditadas();
    }

    private String normalizarFiltro(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim();
    }
}