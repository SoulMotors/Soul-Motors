package com.soulmotors.api.cliente.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.soulmotors.api.cliente.Cliente;

public record ClienteDto(
        Long id,
        String documento,
        String nombre,
        String telefono,
        LocalDateTime creadoAt,
        LocalDateTime actualizadoAt,
        List<VehiculoResumenDto> vehiculos
) {
    public ClienteDto(Long id, String documento, String nombre, String telefono,
                      LocalDateTime creadoAt, LocalDateTime actualizadoAt) {
        this(id, documento, nombre, telefono, creadoAt, actualizadoAt, List.of());
    }

    public static ClienteDto de(Cliente c) {
        return de(c, List.of());
    }

    public static ClienteDto de(Cliente c, List<VehiculoResumenDto> vehiculos) {
        return new ClienteDto(
                c.getId(),
                c.getDocumento(),
                c.getNombre(),
                c.getTelefono(),
                c.getCreadoAt(),
                c.getActualizadoAt(),
                vehiculos != null ? vehiculos : List.of()
        );
    }
}
