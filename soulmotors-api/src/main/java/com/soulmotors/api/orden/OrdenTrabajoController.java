package com.soulmotors.api.orden;

import com.soulmotors.api.tarea.ResultadoTransferenciaDto;
import com.soulmotors.api.tarea.TareaService;
import com.soulmotors.api.tarea.TransferirTareasRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/ordenes")
public class OrdenTrabajoController {

    private final OrdenTrabajoService ordenService;
    private final TareaService tareaService;

    public OrdenTrabajoController(OrdenTrabajoService ordenService, TareaService tareaService) {
        this.ordenService = ordenService;
        this.tareaService = tareaService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'MECANICO', 'GERENTE')")
    public List<OrdenTrabajoDto> listar(@RequestParam(required = false) EstadoOrden estado) {
        return ordenService.listar(estado);
    }

    @GetMapping("/mis-ordenes")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'MECANICO')")
    public List<OrdenTecnicoDto> misOrdenes(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean soloActivas) {
        return ordenService.listarMisOrdenesTecnico(q, soloActivas);
    }

    @GetMapping("/historial")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE', 'MECANICO')")
    public List<OrdenTrabajoDto> historialPorPlaca(
            @RequestParam String placa,
            @RequestParam(required = false, defaultValue = "false") Boolean soloEntregadas) {
        return ordenService.consultarHistorialPorPlaca(placa, soloEntregadas);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'MECANICO', 'GERENTE')")
    public OrdenTrabajoDto obtener(@PathVariable Long id) {
        return ordenService.obtenerPorId(id);
    }

    @GetMapping("/{id}/tecnico")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'MECANICO')")
    public OrdenTecnicoDto obtenerTecnico(@PathVariable Long id) {
        return ordenService.obtenerDetalleTecnico(id);
    }

    @GetMapping("/{id}/liquidacion")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE')")
    public LiquidacionOrdenDto obtenerLiquidacion(@PathVariable Long id) {
        return ordenService.obtenerLiquidacion(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'VENDEDOR')")
    public ResponseEntity<OrdenTrabajoDto> crear(@Valid @RequestBody CrearOrdenRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ordenService.crear(request));
    }

    @PostMapping("/reasignar-carga")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<ResultadoTransferenciaDto> reasignarCarga(
            @Valid @RequestBody TransferirTareasRequest request) {
        return ResponseEntity.ok(tareaService.transferirPorInasistencia(request));
    }

    @PatchMapping("/{id}/cronometro")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'MECANICO')")
    public OrdenTecnicoDto cronometro(@PathVariable Long id,
                                      @Valid @RequestBody CronometroRequest request) {
        return ordenService.gestionarCronometro(id, request);
    }

    @PatchMapping("/{id}/mecanico")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public OrdenTrabajoDto reasignarMecanico(@PathVariable Long id,
                                             @Valid @RequestBody ReasignarMecanicoRequest request) {
        return ordenService.reasignarMecanico(id, request.mecanicoAsignadoId());
    }

    @PatchMapping("/{id}/avanzar")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'MECANICO')")
    public OrdenTrabajoDto avanzar(@PathVariable Long id,
                                   @RequestBody(required = false) @Valid AvanzarEstadoRequest request) {
        return ordenService.avanzarEstado(id, request);
    }

    @PatchMapping("/{id}/retroceder")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public OrdenTrabajoDto retroceder(@PathVariable Long id) {
        return ordenService.retrocederEstado(id);
    }

    @PatchMapping("/{id}/cancelar")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public OrdenTrabajoDto cancelar(@PathVariable Long id,
                                    @Valid @RequestBody CancelarOrdenRequest request) {
        return ordenService.cancelar(id, request);
    }
}
