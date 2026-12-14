package com.soulmotors.api.moto;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VehiculoRepository extends JpaRepository<Vehiculo, Long> {

    boolean existsByPlaca(String placa);

    boolean existsByPlacaAndIdNot(String placa, Long id);

    long countByClienteId(Long clienteId);

    List<Vehiculo> findByClienteIdOrderByPlaca(Long clienteId);

    @EntityGraph(attributePaths = "cliente")
    List<Vehiculo> findByClienteIdInOrderByPlacaAsc(Collection<Long> clienteIds);

    @EntityGraph(attributePaths = "cliente")
    Optional<Vehiculo> findWithClienteById(Long id);

    @EntityGraph(attributePaths = "cliente")
    Page<Vehiculo> findAllBy(Pageable pageable);

    @EntityGraph(attributePaths = "cliente")
    Page<Vehiculo> findByPlacaContaining(String placa, Pageable pageable);

    @EntityGraph(attributePaths = "cliente")
    @Query("""
            SELECT v FROM Vehiculo v
            WHERE REPLACE(REPLACE(UPPER(v.placa), '-', ''), ' ', '') LIKE CONCAT('%', :placaNorm, '%')
            """)
    Page<Vehiculo> buscarPorPlacaNormalizada(@Param("placaNorm") String placaNorm, Pageable pageable);
}
