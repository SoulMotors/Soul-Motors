package com.soulmotors.api.cliente.dto;

import com.soulmotors.api.moto.Vehiculo;

public record VehiculoResumenDto(
        Long id,
        String placa,
        String marca,
        String modelo,
        Integer anio
) {
    public static VehiculoResumenDto de(Vehiculo v) {
        return new VehiculoResumenDto(
                v.getId(),
                v.getPlaca(),
                v.getMarca(),
                v.getModelo(),
                null
        );
    }
}
