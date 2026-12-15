package com.soulmotors.api.cita.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

import com.soulmotors.api.cita.Cita;

public record CitaDto(
        Long id,
        Long clienteId,
        String cliente,
        String clienteNombre,
        Long vehiculoId,
        LocalDate fecha,
        LocalDate date,
        String hora,
        String time24,
        String moto,
        String placa,
        String estado,
        String observaciones,
        LocalDateTime creadoAt,
        LocalDateTime actualizadoAt
) {
    private static final DateTimeFormatter HORA_HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    public static CitaDto from(Cita cita) {
        LocalTime h = cita.getHora();
        String horaFormateada = h != null ? h.format(HORA_HH_MM) : null;
        Long cliId = cita.getCliente() != null ? cita.getCliente().getId() : null;
        Long vehId = cita.getVehiculo() != null ? cita.getVehiculo().getId() : null;
        String nombre = cita.getClienteNombre();

        return new CitaDto(
                cita.getId(),
                cliId,
                nombre,
                nombre,
                vehId,
                cita.getFecha(),
                cita.getFecha(),
                horaFormateada,
                horaFormateada,
                cita.getMoto(),
                cita.getPlaca(),
                cita.getEstado() != null ? cita.getEstado().name() : null,
                cita.getObservaciones(),
                cita.getCreadoAt(),
                cita.getActualizadoAt()
        );
    }
}
