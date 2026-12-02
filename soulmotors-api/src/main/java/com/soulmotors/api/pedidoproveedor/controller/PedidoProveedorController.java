package com.soulmotors.api.pedidoproveedor.controller;

import com.soulmotors.api.pedidoproveedor.dto.*;
import com.soulmotors.api.pedidoproveedor.model.EstadoPedido;
import com.soulmotors.api.pedidoproveedor.service.PedidoProveedorService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pedidos-proveedor")
@RequiredArgsConstructor
public class PedidoProveedorController {

    private final PedidoProveedorService service;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE', 'VENDEDOR')")
    public List<PedidoProveedorDto> listar(@RequestParam(required = false) EstadoPedido estado,
                                           @RequestParam(required = false) Long proveedorId) {
        return service.listar(estado, proveedorId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE', 'VENDEDOR')")
    public PedidoProveedorDto obtener(@PathVariable Long id) {
        return service.obtenerPorId(id);
    }

    @GetMapping("/{id}/alternativos")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE')")
    public List<ProveedorAlternativoDto> alternativos(@PathVariable Long id) {
        return service.sugerirAlternativos(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<PedidoProveedorDto> crear(@Valid @RequestBody CrearPedidoProveedorRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crear(request));
    }

    @PatchMapping("/{id}/enviar")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public PedidoProveedorDto enviar(@PathVariable Long id) {
        return service.enviarSolicitud(id);
    }

    @PatchMapping("/{id}/recibir")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public PedidoProveedorDto recibir(@PathVariable Long id) {
        return service.recibirPedido(id);
    }

    @PatchMapping("/{id}/incumplir")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public PedidoProveedorDto incumplir(@PathVariable Long id,
                                        @Valid @RequestBody MarcarIncumplimientoRequest request) {
        return service.marcarIncumplimiento(id, request);
    }

    @PostMapping("/{id}/reasignar")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<ReasignacionPedidoResponse> reasignar(@PathVariable Long id,
                                                                @Valid @RequestBody ReasignarPedidoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.reasignar(id, request));
    }
}