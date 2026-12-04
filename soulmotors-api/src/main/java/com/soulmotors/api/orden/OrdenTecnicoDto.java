 package com.soulmotors.api.orden;

import java.time.LocalDateTime;

public record OrdenTecnicoDto(
        Long id,
        Long vehiculoId,
        String placa,
        String vehiculoDescripcion,
        Long mecanicoAsignadoId,
        String mecanicoNombre,
        Long ordenPadreGarantiaId,
        EstadoOrden estado,
        String prioridad,
        Integer kilometrajeIngreso,
        Integer tiempoTrabajadoMin,
        Boolean cronometroActivo,
        LocalDateTime cronometroInicioAt,
        String descripcionIngreso,
        Boolean viabilidadTecnica,
        LocalDateTime creadoAt,
        LocalDateTime actualizadoAt
) {
    public static OrdenTecnicoDto from(OrdenTrabajo o) {
        String placa = o.getVehiculo() != null ? o.getVehiculo().getPlaca() : null;
        String descMoto = o.getVehiculo() != null
                ? o.getVehiculo().getMarca() + " " + o.getVehiculo().getModelo()
                : null;
        Long mecId = o.getMecanicoAsignado() != null ? o.getMecanicoAsignado().getId() : null;
        String mecNombre = o.getMecanicoAsignado() != null ? o.getMecanicoAsignado().getNombre() : null;

        return new OrdenTecnicoDto(
                o.getId(),
                o.getVehiculo() != null ? o.getVehiculo().getId() : null,
                placa,
                descMoto,
                mecId,
                mecNombre,
                o.getOrdenPadreGarantia() != null ? o.getOrdenPadreGarantia().getId() : null,
                o.getEstado(),
                o.getPrioridad(),
                o.getKilometrajeIngreso(),
                o.getTiempoTrabajadoMin(),
                o.getCronometroActivo(),
                o.getCronometroInicioAt(),
                o.getDescripcionIngreso(),
                o.getViabilidadTecnica(),
                o.getCreadoAt(),
                o.getActualizadoAt()
        );
    }
}