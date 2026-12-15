package com.soulmotors.api.usuario;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.soulmotors.api.orden.CargaMecanicoDto;
import com.soulmotors.api.orden.OrdenTrabajoService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/usuarios")
public class UsuarioController {

    private final OrdenTrabajoService ordenService;
    private final UsuarioAdminService usuarioAdminService;

    public UsuarioController(OrdenTrabajoService ordenService,
                             UsuarioAdminService usuarioAdminService) {
        this.ordenService = ordenService;
        this.usuarioAdminService = usuarioAdminService;
    }

    @GetMapping("/mecanicos/carga")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE')")
    public List<CargaMecanicoDto> cargaMecanicos() {
        return ordenService.obtenerCargaMecanicos();
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<UsuarioDto> listar() {
        return usuarioAdminService.listar();
    }

    @PutMapping("/{id}/credenciales")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public UsuarioDto actualizarCredenciales(
            @PathVariable Long id,
            @Valid @RequestBody ActualizarCredencialesRequest req) {
        return usuarioAdminService.actualizarCredenciales(id, req);
    }
}