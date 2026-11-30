package com.soulmotors.api.venta;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VentaMostradorRepository extends JpaRepository<VentaMostrador, Long> {
    List<VentaMostrador> findAllByOrderByFechaVentaDesc();
    List<VentaMostrador> findByVendedorIdOrderByFechaVentaDesc(Long vendedorId);
}