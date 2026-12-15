package com.soulmotors.api.inventario.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.soulmotors.api.inventario.dto.EntradaStockRequest;
import com.soulmotors.api.inventario.dto.MovimientoResponse;
import com.soulmotors.api.inventario.dto.PiezaRequest;
import com.soulmotors.api.inventario.dto.PiezaResponse;
import com.soulmotors.api.inventario.dto.PiezaTallerResponse;
import com.soulmotors.api.inventario.model.TipoPieza;
import com.soulmotors.api.inventario.service.PiezaService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/piezas")
@RequiredArgsConstructor
public class PiezaController {

    private final PiezaService service;

    @PostMapping
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<PiezaResponse> crear(@Valid @RequestBody PiezaRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crear(r));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE', 'VENDEDOR')")
    public Page<PiezaResponse> listar(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) TipoPieza tipo,
            @RequestParam(required = false) String sistema,
            @RequestParam(defaultValue = "false") boolean bajoMinimo,
            @RequestParam(required = false) String sort,
            @PageableDefault(size = 50, sort = "stockActual", direction = Sort.Direction.ASC) Pageable pageable) {
        Pageable efectivo = resolverOrden(sort, pageable);
        return service.listar(q, tipo, sistema, bajoMinimo, false, efectivo);
    }

    @GetMapping("/disponibles")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'VENDEDOR')")
    public Page<PiezaResponse> listarDisponibles(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) TipoPieza categoria,
            @RequestParam(required = false) String sistema,
            @PageableDefault(size = 50, sort = "sku", direction = Sort.Direction.ASC) Pageable pageable) {
        return service.listar(q, categoria, sistema, false, true, pageable);
    }

    @GetMapping("/consulta-taller")
    @PreAuthorize("hasAnyRole('MECANICO', 'ADMINISTRADOR')")
    public Page<PiezaTallerResponse> consultaTaller(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) TipoPieza tipo,
            @RequestParam(required = false) String sistema,
            @PageableDefault(size = 50, sort = "nombre", direction = Sort.Direction.ASC) Pageable pageable) {
        return service.listarConsultaTaller(q, tipo, sistema, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE', 'VENDEDOR')")
    public PiezaResponse obtener(@PathVariable Long id) {
        return service.obtener(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public PiezaResponse actualizar(@PathVariable Long id, @Valid @RequestBody PiezaRequest r) {
        return service.actualizar(id, r);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<Void> desactivar(@PathVariable Long id) {
        service.desactivar(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/entradas")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<PiezaResponse> entrada(@PathVariable Long id, @Valid @RequestBody EntradaStockRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registrarEntrada(id, r));
    }

    @PostMapping("/{id}/salidas")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<PiezaResponse> salida(@PathVariable Long id, @Valid @RequestBody EntradaStockRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registrarSalida(id, r));
    }

    @GetMapping("/{id}/movimientos")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE')")
    public Page<MovimientoResponse> movimientos(@PathVariable Long id,
                                                @PageableDefault(size = 20) Pageable pageable) {
        return service.movimientos(id, pageable);
    }

    private Pageable resolverOrden(String sort, Pageable pageable) {
        if ("stock_asc".equalsIgnoreCase(sort)) {
            return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("stockActual").ascending());
        }
        if ("stock_desc".equalsIgnoreCase(sort)) {
            return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("stockActual").descending());
        }
        return pageable;
    }
}
