package com.soulmotors.api.cita.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import com.fasterxml.jackson.annotation.JsonAlias;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CitaRequest(
        @NotNull(message = "El clienteId es obligatorio")
        @JsonAlias("clientId")
        Long clienteId,

        Long vehiculoId,

        @Size(max = 120, message = "El nombre del cliente no puede superar 120 caracteres")
        @JsonAlias({"clienteNombre", "nombreCliente"})
        String cliente,

        @NotNull(message = "La fecha es obligatoria")
        @JsonAlias("date")
        LocalDate fecha,

        @NotNull(message = "La hora es obligatoria")
        @JsonAlias("time24")
        LocalTime hora,

        @Size(max = 120, message = "La moto no puede superar 120 caracteres")
        String moto,

        @Size(max = 20, message = "La placa no puede superar 20 caracteres")
        String placa,

        String estado,

        String observaciones
) {

    @AssertTrue(message = "La moto y la placa son obligatorias cuando no se envía vehiculoId")
    public boolean isVehiculoOMotoYPlacaValidos() {
        if (vehiculoId != null) {
            return true;
        }
        return moto != null && !moto.isBlank() && placa != null && !placa.isBlank();
    }
}
