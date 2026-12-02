package com.soulmotors.api.venta;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PagoRepository extends JpaRepository<Pago, Long> {

    Optional<Pago> findFirstByVentaIdOrderByFechaPagoDesc(Long ventaId);

    List<Pago> findByVentaIdInOrderByFechaPagoDesc(Collection<Long> ventaIds);
}