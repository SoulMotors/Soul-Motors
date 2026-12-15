package com.soulmotors.api.orden;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public record OrdenTecnicoDto(
        Long id,
        String codigo,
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
        Integer tiempoTrabajadoSeg,
        Boolean cronometroActivo,
        OffsetDateTime cronometroInicioAt,
        String descripcionIngreso,
        Boolean viabilidadTecnica,
        LocalDateTime creadoAt,
        LocalDateTime actualizadoAt,
        Integer horasLaboralesSem
) {
    public static OrdenTecnicoDto from(OrdenTrabajo o) {
        String placa = o.getVehiculo() != null ? o.getVehiculo().getPlaca() : null;
        String descMoto = o.getVehiculo() != null
                ? o.getVehiculo().getMarca() + " " + o.getVehiculo().getModelo()
                : null;
        Long mecId = o.getMecanicoAsignado() != null ? o.getMecanicoAsignado().getId() : null;
        String mecNombre = o.getMecanicoAsignado() != null ? o.getMecanicoAsignado().getNombre() : null;

        Integer horasSem = null;
        if (o.getMecanicoAsignado() != null) {
            horasSem = o.getMecanicoAsignado().getHorasLaboralesSem() != null
                    ? o.getMecanicoAsignado().getHorasLaboralesSem()
                    : 48;
        }

        OffsetDateTime inicioUtc = o.getCronometroInicioAt() != null
                ? o.getCronometroInicioAt().atOffset(ZoneOffset.UTC)
                : null;

        Integer seg = o.getTiempoTrabajadoSeg() != null
                ? o.getTiempoTrabajadoSeg()
                : (o.getTiempoTrabajadoMin() != null ? o.getTiempoTrabajadoMin() * 60 : 0);

        return new OrdenTecnicoDto(
                o.getId(),
                o.getId() != null ? "#OT-" + o.getId() : null,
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
                seg,
                o.getCronometroActivo(),
                inicioUtc,
                o.getDescripcionIngreso(),
                o.getViabilidadTecnica(),
                o.getCreadoAt(),
                o.getActualizadoAt(),
                horasSem
        );
    }
}
