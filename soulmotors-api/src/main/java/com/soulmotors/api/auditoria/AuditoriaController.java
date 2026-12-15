package com.soulmotors.api.auditoria;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping({"/auditoria", "/audit-log"})
@PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE')")
public class AuditoriaController {

    private final AuditoriaService auditoriaService;

    public AuditoriaController(AuditoriaService auditoriaService) {
        this.auditoriaService = auditoriaService;
    }

    @GetMapping
    public ResponseEntity<PaginaAuditoriaDto> consultar(
            @RequestParam(required = false) Long usuarioId,
            @RequestParam(required = false) String tabla,
            @RequestParam(required = false) String accion,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return ResponseEntity.ok(
                auditoriaService.consultarPaginado(usuarioId, tabla, accion, desde, hasta, page, size)
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<RegistroAuditoriaDto> obtenerPorId(@PathVariable Long id) {
        return ResponseEntity.ok(auditoriaService.obtenerPorId(id));
    }

    @GetMapping("/tablas")
    public ResponseEntity<List<String>> listarTablas() {
        return ResponseEntity.ok(auditoriaService.listarTablasAuditadas());
    }
}