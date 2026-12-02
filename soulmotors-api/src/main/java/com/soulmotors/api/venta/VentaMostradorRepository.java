package com.soulmotors.api.venta;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface VentaMostradorRepository extends JpaRepository<VentaMostrador, Long> {

    @EntityGraph(attributePaths = {"cliente", "vendedor", "detalles", "detalles.pieza"})
    List<VentaMostrador> findAllByOrderByFechaVentaDesc();

    @EntityGraph(attributePaths = {"cliente", "vendedor", "detalles", "detalles.pieza"})
    @Query("SELECT v FROM VentaMostrador v WHERE v.id = :id")
    Optional<VentaMostrador> findDetalleById(@Param("id") Long id);
}