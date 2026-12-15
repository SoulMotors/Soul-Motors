package com.soulmotors.api.usuario;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "usuario")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private Rol rol;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    /** Hash BCrypt, nunca la contraseña en texto plano. */
    @Column(nullable = false, length = 255)
    private String password;

    @Column(unique = true, length = 120)
    private String correo;

    @Column(unique = true, length = 30)
    private String cedula;

    @Column(length = 30)
    private String telefono;

    @Column(name = "horas_laborales_sem")
    private Integer horasLaboralesSem = 48;

    @Column(length = 80)
    private String cargo;

    @Column(length = 80)
    private String especialidad;

    @Column
    private Boolean activo = Boolean.TRUE;

    @Column(name = "creado_at", insertable = false, updatable = false)
    private LocalDateTime creadoAt;

    @Column(name = "actualizado_at", insertable = false, updatable = false)
    private LocalDateTime actualizadoAt;

    protected Usuario() {
    }

    public Usuario(String nombre, Rol rol, String username, String password) {
        this.nombre = nombre;
        this.rol = rol;
        this.username = username;
        this.password = password;
    }

    public Long getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public Rol getRol() {
        return rol;
    }

    public void setRol(Rol rol) {
        this.rol = rol;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getCorreo() {
        return correo;
    }

    public void setCorreo(String correo) {
        this.correo = correo;
    }

    public String getCedula() {
        return cedula;
    }

    public void setCedula(String cedula) {
        this.cedula = cedula;
    }

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }

    public Integer getHorasLaboralesSem() {
        return horasLaboralesSem;
    }

    public void setHorasLaboralesSem(Integer horasLaboralesSem) {
        this.horasLaboralesSem = horasLaboralesSem;
    }

    public String getCargo() {
        return cargo;
    }

    public void setCargo(String cargo) {
        this.cargo = cargo;
    }

    public String getEspecialidad() {
        return especialidad;
    }

    public void setEspecialidad(String especialidad) {
        this.especialidad = especialidad;
    }

    public Boolean getActivo() {
        return activo;
    }

    public void setActivo(Boolean activo) {
        this.activo = activo;
    }

    public boolean isActivo() {
        return !Boolean.FALSE.equals(activo);
    }

    public LocalDateTime getCreadoAt() {
        return creadoAt;
    }

    public LocalDateTime getActualizadoAt() {
        return actualizadoAt;
    }
}