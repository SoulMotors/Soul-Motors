package com.soulmotors.api.usuario;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.soulmotors.api.orden.CargaMecanicoDto;
import com.soulmotors.api.orden.OrdenTrabajoService;

@RestController
@RequestMapping("/usuarios")
public class UsuarioController {

    private final OrdenTrabajoService ordenService;

    public UsuarioController(OrdenTrabajoService ordenService) {
        this.ordenService = ordenService;
    }

    @GetMapping("/mecanicos/carga")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'GERENTE')")
    public List<CargaMecanicoDto> cargaMecanicos() {
        return ordenService.obtenerCargaMecanicos();
    }
}