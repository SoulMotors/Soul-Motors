package com.soulmotors.api.trabajador;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/trabajadores")
public class TrabajadorController {

    private final TrabajadorService service;

    public TrabajadorController(TrabajadorService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE')")
    public List<TrabajadorDto> listar(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean activo) {
        return service.listar(q, activo);
    }

    @GetMapping("/mecanicos-activos")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'VENDEDOR')")
    public List<MecanicoResumenDto> listarMecanicosActivos() {
        return service.listarMecanicosActivos();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE')")
    public TrabajadorDto obtenerPorId(@PathVariable Long id) {
        return service.obtenerPorId(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public TrabajadorDto crear(@Valid @RequestBody CrearTrabajadorRequest request) {
        return service.crear(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public TrabajadorDto actualizar(
            @PathVariable Long id,
            @Valid @RequestBody ActualizarTrabajadorRequest request) {
        return service.actualizar(id, request);
    }

    @PatchMapping("/{id}/desvincular")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public TrabajadorDto desvincular(@PathVariable Long id) {
        return service.desvincular(id);
    }
}
