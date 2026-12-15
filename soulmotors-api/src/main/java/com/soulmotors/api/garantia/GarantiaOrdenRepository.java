package com.soulmotors.api.garantia;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface GarantiaOrdenRepository extends JpaRepository<GarantiaOrden, Long> {

    Optional<GarantiaOrden> findByOrdenId(Long ordenId);

    boolean existsByOrdenId(Long ordenId);

    @Query("SELECT g.orden.id FROM GarantiaOrden g WHERE g.orden.id IN :ordenIds")
    Set<Long> findOrdenIdsConGarantia(@Param("ordenIds") Collection<Long> ordenIds);

    List<GarantiaOrden> findByOrdenIdIn(Collection<Long> ordenIds);
}
