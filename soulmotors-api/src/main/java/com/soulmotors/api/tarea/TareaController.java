package com.soulmotors.api.tarea;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/tareas")
public class TareaController {

    private final TareaService tareaService;

    public TareaController(TareaService tareaService) {
        this.tareaService = tareaService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE', 'MECANICO')")
    public ResponseEntity<List<TareaDto>> listar(
            @RequestParam(required = false) EstadoTarea estado,
            @RequestParam(required = false) PrioridadTarea prioridad,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return ResponseEntity.ok(tareaService.listar(estado, prioridad, fecha));
    }

    @GetMapping("/mis-tareas")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'MECANICO')")
    public ResponseEntity<List<TareaDto>> misTareas(
            @RequestParam(required = false) EstadoTarea estado,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return ResponseEntity.ok(tareaService.listarMisTareas(estado, fecha));
    }

    @GetMapping("/carga-mecanicos")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE')")
    public ResponseEntity<List<CargaEmpleadoDto>> cargaMecanicos(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) Long excluirUsuarioId) {
        return ResponseEntity.ok(tareaService.obtenerCargaMecanicos(fecha, excluirUsuarioId));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<TareaDto> crear(@Valid @RequestBody CrearTareaRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tareaService.crear(req));
    }

    @PatchMapping("/{id}/avanzar")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'MECANICO')")
    public ResponseEntity<TareaDto> avanzar(@PathVariable Long id) {
        return ResponseEntity.ok(tareaService.avanzarEstado(id));
    }

    @PatchMapping("/{id}/transferir-automatico")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<TareaDto> transferirAutomatico(@PathVariable Long id) {
        return ResponseEntity.ok(tareaService.transferirAutomatico(id));
    }

    @PostMapping("/transferir-inasistencia")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<ResultadoTransferenciaDto> transferirPorInasistencia(
            @Valid @RequestBody TransferirTareasRequest req) {
        return ResponseEntity.ok(tareaService.transferirPorInasistencia(req));
    }

    @PatchMapping("/{id}/cancelar")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<TareaDto> cancelar(@PathVariable Long id) {
        return ResponseEntity.ok(tareaService.cancelar(id));
    }
}