package com.soulmotors.api.pedidoproveedor.repository;

import com.soulmotors.api.pedidoproveedor.model.EstadoPedido;
import com.soulmotors.api.pedidoproveedor.model.PedidoProveedor;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PedidoProveedorRepository extends JpaRepository<PedidoProveedor, Long> {

    @EntityGraph(attributePaths = {"proveedor", "usuario", "pedidoOrigen", "detalles", "detalles.pieza"})
    List<PedidoProveedor> findAllByOrderByCreadoAtDesc();

    @EntityGraph(attributePaths = {"proveedor", "usuario", "pedidoOrigen", "detalles", "detalles.pieza"})
    List<PedidoProveedor> findByEstadoOrderByCreadoAtDesc(EstadoPedido estado);

    @EntityGraph(attributePaths = {"proveedor", "usuario", "pedidoOrigen", "detalles", "detalles.pieza"})
    List<PedidoProveedor> findByProveedor_IdOrderByCreadoAtDesc(Long proveedorId);

    @EntityGraph(attributePaths = {"proveedor", "usuario", "pedidoOrigen", "detalles", "detalles.pieza"})
    List<PedidoProveedor> findByEstadoAndProveedor_IdOrderByCreadoAtDesc(EstadoPedido estado, Long proveedorId);

    @EntityGraph(attributePaths = {"proveedor", "usuario", "pedidoOrigen", "detalles", "detalles.pieza"})
    @Query("SELECT p FROM PedidoProveedor p WHERE p.id = :id")
    Optional<PedidoProveedor> findDetalleById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PedidoProveedor p WHERE p.id = :id")
    Optional<PedidoProveedor> findByIdForUpdate(@Param("id") Long id);
}