package com.soulmotors.api.cita;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CitaRepository extends JpaRepository<Cita, Long> {

    @EntityGraph(attributePaths = {"cliente", "vehiculo"})
    List<Cita> findAllByOrderByFechaAscHoraAscIdAsc();

    @EntityGraph(attributePaths = {"cliente", "vehiculo"})
    List<Cita> findByFechaOrderByHoraAscIdAsc(LocalDate fecha);

    @EntityGraph(attributePaths = {"cliente", "vehiculo"})
    List<Cita> findByClienteIdOrderByFechaDescHoraDescIdDesc(Long clienteId);

    @EntityGraph(attributePaths = {"cliente", "vehiculo"})
    Optional<Cita> findConDetalleById(Long id);
}
