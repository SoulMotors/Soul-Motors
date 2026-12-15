package com.soulmotors.api.cita;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import com.soulmotors.api.cliente.Cliente;
import com.soulmotors.api.moto.Vehiculo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "cita")
public class Cita {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehiculo_id")
    private Vehiculo vehiculo;

    @Column(name = "cliente_nombre", nullable = false, length = 120)
    private String clienteNombre;

    @Column(name = "fecha", nullable = false)
    private LocalDate fecha;

    @Column(name = "hora", nullable = false)
    private LocalTime hora;

    @Column(name = "moto", nullable = false, length = 120)
    private String moto;

    @Column(name = "placa", nullable = false, length = 20)
    private String placa;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    private EstadoCita estado = EstadoCita.PROGRAMADA;

    @Column(name = "observaciones", columnDefinition = "TEXT")
    private String observaciones;

    @Generated(event = EventType.INSERT)
    @Column(name = "creado_at", insertable = false, updatable = false)
    private LocalDateTime creadoAt;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "actualizado_at", insertable = false, updatable = false)
    private LocalDateTime actualizadoAt;

    protected Cita() {
    }

    public Cita(Cliente cliente,
                Vehiculo vehiculo,
                String clienteNombre,
                LocalDate fecha,
                LocalTime hora,
                String moto,
                String placa,
                EstadoCita estado,
                String observaciones) {
        this.cliente = cliente;
        this.vehiculo = vehiculo;
        this.clienteNombre = clienteNombre;
        this.fecha = fecha;
        this.hora = hora;
        this.moto = moto;
        this.placa = placa;
        this.estado = estado != null ? estado : EstadoCita.PROGRAMADA;
        this.observaciones = observaciones;
    }

    public Long getId() {
        return id;
    }

    public Cliente getCliente() {
        return cliente;
    }

    public void setCliente(Cliente cliente) {
        this.cliente = cliente;
    }

    public Vehiculo getVehiculo() {
        return vehiculo;
    }

    public void setVehiculo(Vehiculo vehiculo) {
        this.vehiculo = vehiculo;
    }

    public String getClienteNombre() {
        return clienteNombre;
    }

    public void setClienteNombre(String clienteNombre) {
        this.clienteNombre = clienteNombre;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public void setFecha(LocalDate fecha) {
        this.fecha = fecha;
    }

    public LocalTime getHora() {
        return hora;
    }

    public void setHora(LocalTime hora) {
        this.hora = hora;
    }

    public String getMoto() {
        return moto;
    }

    public void setMoto(String moto) {
        this.moto = moto;
    }

    public String getPlaca() {
        return placa;
    }

    public void setPlaca(String placa) {
        this.placa = placa;
    }

    public EstadoCita getEstado() {
        return estado;
    }

    public void setEstado(EstadoCita estado) {
        this.estado = estado;
    }

    public String getObservaciones() {
        return observaciones;
    }

    public void setObservaciones(String observaciones) {
        this.observaciones = observaciones;
    }

    public LocalDateTime getCreadoAt() {
        return creadoAt;
    }

    public LocalDateTime getActualizadoAt() {
        return actualizadoAt;
    }
}
