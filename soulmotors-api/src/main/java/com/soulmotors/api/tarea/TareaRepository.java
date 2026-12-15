package com.soulmotors.api.tarea;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TareaRepository extends JpaRepository<Tarea, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Tarea t WHERE t.id = :id")
    Optional<Tarea> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT t FROM Tarea t
            WHERE t.asignadoA.id = :asignadoAId
              AND t.fechaProgramada = :fechaProgramada
              AND t.estado IN :estados
            ORDER BY t.id ASC
            """)
    List<Tarea> findActivasPorAsignadoYFechaForUpdate(
            @Param("asignadoAId") Long asignadoAId,
            @Param("fechaProgramada") LocalDate fechaProgramada,
            @Param("estados") Collection<EstadoTarea> estados);

    List<Tarea> findByAsignadoAIdOrderByFechaProgramadaAscIdDesc(Long asignadoAId);

    List<Tarea> findByAsignadoAIdAndEstadoIn(Long asignadoAId, List<EstadoTarea> estados);

    List<Tarea> findByAsignadoAIdAndFechaProgramadaAndEstadoIn(
            Long asignadoAId, LocalDate fechaProgramada, List<EstadoTarea> estados);

    List<Tarea> findAllByOrderByFechaProgramadaDescIdDesc();

    @Query(value = """
            SELECT usuario_id, nombre, rol, tareas_activas_dia, ordenes_activas, carga_total
            FROM fn_obtener_empleado_menor_carga(:fecha, :rol, :excluirId)
            """, nativeQuery = true)
    List<Object[]> consultarCargaEmpleados(
            @Param("fecha") LocalDate fecha,
            @Param("rol") String rol,
            @Param("excluirId") Long excluirId
    );
}