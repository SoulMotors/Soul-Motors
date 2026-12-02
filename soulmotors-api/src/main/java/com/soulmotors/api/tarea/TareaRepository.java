package com.soulmotors.api.tarea;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;

public interface TareaRepository extends JpaRepository<Tarea, Long> {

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