package com.soulmotors.api.orden;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrdenTrabajoRepository extends JpaRepository<OrdenTrabajo, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM OrdenTrabajo o WHERE o.id = :id")
    Optional<OrdenTrabajo> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT o FROM OrdenTrabajo o
            WHERE o.mecanicoAsignado.id = :mecanicoId
              AND o.cronometroActivo = true
              AND o.id <> :ordenId
            ORDER BY o.id ASC
            """)
    List<OrdenTrabajo> findOtrasActivasConCronometroForUpdate(@Param("mecanicoId") Long mecanicoId,
                                                              @Param("ordenId") Long ordenId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT o FROM OrdenTrabajo o
            WHERE o.mecanicoAsignado.id = :mecanicoId
              AND o.estado IN :estados
            ORDER BY o.id ASC
            """)
    List<OrdenTrabajo> findActivasPorMecanicoForUpdate(@Param("mecanicoId") Long mecanicoId,
                                                       @Param("estados") Collection<EstadoOrden> estados);

    @EntityGraph(attributePaths = {"vehiculo", "vehiculo.cliente", "mecanicoAsignado", "vendedor"})
    List<OrdenTrabajo> findByMecanicoAsignadoIdOrderByCreadoAtDesc(Long mecanicoId);

    @EntityGraph(attributePaths = {"vehiculo", "vehiculo.cliente", "mecanicoAsignado", "vendedor"})
    List<OrdenTrabajo> findByEstadoOrderByCreadoAtDesc(EstadoOrden estado);

    @EntityGraph(attributePaths = {"vehiculo", "vehiculo.cliente", "mecanicoAsignado", "vendedor"})
    List<OrdenTrabajo> findAllByOrderByCreadoAtDesc();

    @EntityGraph(attributePaths = {"vehiculo", "vehiculo.cliente", "mecanicoAsignado", "vendedor"})
    @Query("""
            SELECT o FROM OrdenTrabajo o
            JOIN o.vehiculo v
            WHERE REPLACE(REPLACE(UPPER(v.placa), '-', ''), ' ', '') = :placaNorm
            ORDER BY o.creadoAt DESC
            """)
    List<OrdenTrabajo> findHistorialPorPlacaNormalizada(@Param("placaNorm") String placaNorm);

    @Query(value = """
            SELECT COUNT(*) FROM detalle_orden d
            JOIN pieza p ON p.id = d.pieza_id
            WHERE d.orden_id = :ordenId
              AND d.estado_solicitud = 'SOLICITADA'
              AND p.stock_actual < d.cantidad
            """, nativeQuery = true)
    long contarPiezasSinStockSuficiente(@Param("ordenId") Long ordenId);

    @Query(value = """
            SELECT COUNT(*) FROM detalle_orden d
            WHERE d.orden_id = :ordenId
              AND d.estado_solicitud = 'SOLICITADA'
            """, nativeQuery = true)
    long contarPiezasPendientesAprobacion(@Param("ordenId") Long ordenId);

    @Query(value = """
            SELECT COUNT(*) FROM detalle_orden d
            WHERE d.orden_id = :ordenId
              AND d.estado_solicitud IN ('SOLICITADA', 'APROBADA')
            """, nativeQuery = true)
    int contarPiezasActivas(@Param("ordenId") Long ordenId);

    @Query(value = """
            SELECT d.orden_id, COUNT(*)
            FROM detalle_orden d
            WHERE d.orden_id IN (:ordenIds)
              AND d.estado_solicitud IN ('SOLICITADA', 'APROBADA')
            GROUP BY d.orden_id
            """, nativeQuery = true)
    List<Object[]> contarPiezasActivasPorOrdenIds(@Param("ordenIds") Collection<Long> ordenIds);

    @Query(value = """
            SELECT EXISTS(
                SELECT 1 FROM pago p
                WHERE p.orden_id = :ordenId
            )
            """, nativeQuery = true)
    boolean tienePagoRegistrado(@Param("ordenId") Long ordenId);
}
