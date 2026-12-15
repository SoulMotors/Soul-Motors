package com.soulmotors.api.orden;

import com.soulmotors.api.cliente.Cliente;
import com.soulmotors.api.moto.Vehiculo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public record OrdenTrabajoDto(
        Long id,
        Long clienteId,
        String clienteNombre,
        Long vehiculoId,
        String placa,
        String vehiculoMarca,
        String vehiculoModelo,
        String vehiculoDescripcion,
        Long mecanicoAsignadoId,
        String mecanicoNombre,
        String mecanicoAsignadoNombre,
        Long vendedorId,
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
        BigDecimal costoManoObra,
        BigDecimal totalOrden,
        Integer cantidadPiezas,
        Integer checklistCompletados,
        Boolean tieneGarantia,
        String estadoGarantia,
        String motivoCancelacion,
        LocalDateTime creadoAt,
        LocalDateTime actualizadoAt
) {
    public static OrdenTrabajoDto from(OrdenTrabajo o) {
        return from(o, false, 0, 0, "PENDIENTE");
    }

    public static OrdenTrabajoDto from(OrdenTrabajo o, boolean ocultarMontos) {
        return from(o, ocultarMontos, 0, 0, "PENDIENTE");
    }

    public static OrdenTrabajoDto from(OrdenTrabajo o, boolean ocultarMontos, int cantidadPiezas, int checklistCompletados) {
        return from(o, ocultarMontos, cantidadPiezas, checklistCompletados, "PENDIENTE");
    }

    public static OrdenTrabajoDto from(OrdenTrabajo o,
                                       boolean ocultarMontos,
                                       int cantidadPiezas,
                                       int checklistCompletados,
                                       String estadoGarantia) {
        Vehiculo vehiculo = o.getVehiculo();
        Cliente cliente = (vehiculo != null) ? vehiculo.getCliente() : null;

        Long clienteId = cliente != null ? cliente.getId() : null;
        String clienteNombre = cliente != null ? cliente.getNombre() : null;

        String placa = vehiculo != null ? vehiculo.getPlaca() : null;
        String marca = vehiculo != null ? vehiculo.getMarca() : null;
        String modelo = vehiculo != null ? vehiculo.getModelo() : null;
        String descMoto = vehiculo != null ? marca + " " + modelo : null;

        Long mecId = o.getMecanicoAsignado() != null ? o.getMecanicoAsignado().getId() : null;
        String mecNombre = o.getMecanicoAsignado() != null ? o.getMecanicoAsignado().getNombre() : null;
        OffsetDateTime inicioUtc = o.getCronometroInicioAt() != null
                ? o.getCronometroInicioAt().atOffset(ZoneOffset.UTC)
                : null;

        String estadoGarantiaFinal = (estadoGarantia != null && !estadoGarantia.isBlank())
                ? estadoGarantia
                : "PENDIENTE";
        boolean tieneGarantia = !"PENDIENTE".equalsIgnoreCase(estadoGarantiaFinal);

        Integer seg = o.getTiempoTrabajadoSeg() != null
                ? o.getTiempoTrabajadoSeg()
                : (o.getTiempoTrabajadoMin() != null ? o.getTiempoTrabajadoMin() * 60 : 0);

        return new OrdenTrabajoDto(
                o.getId(),
                clienteId,
                clienteNombre,
                vehiculo != null ? vehiculo.getId() : null,
                placa,
                marca,
                modelo,
                descMoto,
                mecId,
                mecNombre,
                mecNombre,
                o.getVendedor() != null ? o.getVendedor().getId() : null,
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
                ocultarMontos ? null : o.getCostoManoObra(),
                ocultarMontos ? null : o.getTotalOrden(),
                cantidadPiezas,
                checklistCompletados,
                tieneGarantia,
                estadoGarantiaFinal,
                o.getMotivoCancelacion(),
                o.getCreadoAt(),
                o.getActualizadoAt()
        );
    }
}
