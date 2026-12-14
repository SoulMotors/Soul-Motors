package com.soulmotors.api.cita;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface CitaRepository extends JpaRepository<Cita, Long> {

    @EntityGraph(attributePaths = {"cliente", "vehiculo"})
    List<Cita> findAllByOrderByFechaAscHoraAscIdAsc();

    @EntityGraph(attributePaths = {"cliente", "vehiculo"})
    List<Cita> findByFechaOrderByHoraAscIdAsc(LocalDate fecha);

    @EntityGraph(attributePaths = {"cliente", "vehiculo"})
    List<Cita> findByClienteIdOrderByFechaDescHoraDescIdDesc(Long clienteId);

    @EntityGraph(attributePaths = {"cliente", "vehiculo"})
    List<Cita> findByFechaAndClienteIdOrderByHoraAscIdAsc(LocalDate fecha, Long clienteId);

    @EntityGraph(attributePaths = {"cliente", "vehiculo"})
    Optional<Cita> findConDetalleById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Cita c WHERE c.id = :id")
    Optional<Cita> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT c FROM Cita c
            WHERE UPPER(c.placa) = :placa
              AND c.fecha = :fecha
              AND c.hora = :hora
              AND c.estado <> com.soulmotors.api.cita.EstadoCita.CANCELADA
            """)
    List<Cita> findActivasEnHorarioForUpdate(
            @Param("placa") String placa,
            @Param("fecha") LocalDate fecha,
            @Param("hora") LocalTime hora
    );

    boolean existsByPlacaIgnoreCaseAndFechaAndHoraAndEstadoNot(
            String placa, LocalDate fecha, LocalTime hora, EstadoCita estado);

    boolean existsByPlacaIgnoreCaseAndFechaAndHoraAndEstadoNotAndIdNot(
            String placa, LocalDate fecha, LocalTime hora, EstadoCita estado, Long id);
}
