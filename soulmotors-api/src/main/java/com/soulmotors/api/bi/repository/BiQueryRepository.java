package com.soulmotors.api.bi.repository;

import com.soulmotors.api.bi.dto.*;
import com.soulmotors.api.bi.model.ClasificacionRotacionBi;
import com.soulmotors.api.bi.model.GranularidadBi;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

@Repository
public class BiQueryRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @SuppressWarnings("unchecked")
    public List<IngresosPnlDto> consultarIngresosPnl(GranularidadBi granularidad, LocalDate desde, LocalDate hasta) {
        LocalDate desdeAjustado = normalizarInicioPeriodo(granularidad, desde);
        StringBuilder sql = new StringBuilder("""
                SELECT granularidad, periodo, cantidad_ordenes_pagadas, cantidad_ventas_mostrador,
                       ingresos_taller, ingresos_mostrador, ingresos_totales,
                       egresos_compras_proveedor, margen_operativo_neto
                FROM vw_bi_ingresos_pnl
                WHERE granularidad = :granularidad
                """);
        agregarFiltroPeriodo(sql, desdeAjustado, hasta);
        sql.append(" ORDER BY periodo ASC");

        Query query = entityManager.createNativeQuery(sql.toString())
                .setParameter("granularidad", granularidad.name());
        asignarParametrosPeriodo(query, desdeAjustado, hasta);

        List<Object[]> rows = query.getResultList();
        return rows.stream().map(r -> new IngresosPnlDto(
                asString(r[0]), asLocalDate(r[1]), asLong(r[2]), asLong(r[3]),
                asBigDecimal(r[4]), asBigDecimal(r[5]), asBigDecimal(r[6]),
                asBigDecimal(r[7]), asBigDecimal(r[8])
        )).toList();
    }

    @SuppressWarnings("unchecked")
    public List<VentasVendedorDto> consultarVentasVendedor(GranularidadBi granularidad, LocalDate desde, LocalDate hasta, Long vendedorId) {
        LocalDate desdeAjustado = normalizarInicioPeriodo(granularidad, desde);
        StringBuilder sql = new StringBuilder("""
                SELECT granularidad, periodo, vendedor_id, vendedor_nombre,
                       total_operaciones, operaciones_mostrador, operaciones_taller,
                       monto_total_vendido, ticket_promedio
                FROM vw_bi_ventas_vendedor
                WHERE granularidad = :granularidad
                """);
        if (vendedorId != null) {
            sql.append(" AND vendedor_id = :vendedorId");
        }
        agregarFiltroPeriodo(sql, desdeAjustado, hasta);
        sql.append(" ORDER BY periodo DESC, monto_total_vendido DESC");

        Query query = entityManager.createNativeQuery(sql.toString())
                .setParameter("granularidad", granularidad.name());
        if (vendedorId != null) {
            query.setParameter("vendedorId", vendedorId);
        }
        asignarParametrosPeriodo(query, desdeAjustado, hasta);

        List<Object[]> rows = query.getResultList();
        return rows.stream().map(r -> new VentasVendedorDto(
                asString(r[0]), asLocalDate(r[1]), asLong(r[2]), asString(r[3]),
                asLong(r[4]), asLong(r[5]), asLong(r[6]),
                asBigDecimal(r[7]), asBigDecimal(r[8])
        )).toList();
    }

    @SuppressWarnings("unchecked")
    public List<RotacionPiezaDto> consultarRotacionPiezas(ClasificacionRotacionBi clasificacion) {
        StringBuilder sql = new StringBuilder("""
                SELECT pieza_id, sku, pieza_nombre, categoria,
                       stock_actual, stock_minimo, precio_venta,
                       unidades_salidas_30d, unidades_compradas_30d, frecuencia_compra_30d,
                       ritmo_consumo_diario, dias_cobertura_estimados, clasificacion_rotacion
                FROM vw_bi_rotacion_ritmo_piezas
                """);
        if (clasificacion != null) {
            sql.append(" WHERE clasificacion_rotacion = :clasificacion");
        }
        sql.append(" ORDER BY unidades_salidas_30d DESC, pieza_nombre ASC");

        Query query = entityManager.createNativeQuery(sql.toString());
        if (clasificacion != null) {
            query.setParameter("clasificacion", clasificacion.name());
        }

        List<Object[]> rows = query.getResultList();
        return rows.stream().map(r -> new RotacionPiezaDto(
                asLong(r[0]), asString(r[1]), asString(r[2]), asString(r[3]),
                asInt(r[4]), asInt(r[5]), asBigDecimal(r[6]),
                asLong(r[7]), asLong(r[8]), asLong(r[9]),
                asBigDecimal(r[10]), r[11] != null ? asBigDecimal(r[11]) : null, asString(r[12])
        )).toList();
    }

    @SuppressWarnings("unchecked")
    public List<TopPiezaDto> consultarTopPiezas(GranularidadBi granularidad, LocalDate desde, LocalDate hasta, int limite) {
        LocalDate desdeAjustado = normalizarInicioPeriodo(granularidad, desde);
        StringBuilder sql = new StringBuilder("""
                SELECT granularidad, periodo, ranking, pieza_id, sku,
                       pieza_nombre, categoria, total_unidades, total_facturado
                FROM vw_bi_top_piezas
                WHERE granularidad = :granularidad
                  AND ranking <= :limite
                """);
        agregarFiltroPeriodo(sql, desdeAjustado, hasta);
        sql.append(" ORDER BY periodo DESC, ranking ASC");

        Query query = entityManager.createNativeQuery(sql.toString())
                .setParameter("granularidad", granularidad.name())
                .setParameter("limite", limite);
        asignarParametrosPeriodo(query, desdeAjustado, hasta);

        List<Object[]> rows = query.getResultList();
        return rows.stream().map(r -> new TopPiezaDto(
                asString(r[0]), asLocalDate(r[1]), asLong(r[2]), asLong(r[3]),
                asString(r[4]), asString(r[5]), asString(r[6]),
                asLong(r[7]), asBigDecimal(r[8])
        )).toList();
    }

    @SuppressWarnings("unchecked")
    public List<TasaGarantiaDto> consultarTasaGarantias(GranularidadBi granularidad, LocalDate desde, LocalDate hasta) {
        LocalDate desdeAjustado = normalizarInicioPeriodo(granularidad, desde);
        StringBuilder sql = new StringBuilder("""
                SELECT granularidad, periodo, total_garantias_emitidas,
                       garantias_activas, garantias_vencidas, garantias_reclamadas,
                       garantias_anuladas, tasa_reclamo_porcentaje
                FROM vw_bi_tasa_garantias
                WHERE granularidad = :granularidad
                """);
        agregarFiltroPeriodo(sql, desdeAjustado, hasta);
        sql.append(" ORDER BY periodo ASC");

        Query query = entityManager.createNativeQuery(sql.toString())
                .setParameter("granularidad", granularidad.name());
        asignarParametrosPeriodo(query, desdeAjustado, hasta);

        List<Object[]> rows = query.getResultList();
        return rows.stream().map(r -> new TasaGarantiaDto(
                asString(r[0]), asLocalDate(r[1]), asLong(r[2]),
                asLong(r[3]), asLong(r[4]), asLong(r[5]),
                asLong(r[6]), asBigDecimal(r[7])
        )).toList();
    }

    @SuppressWarnings("unchecked")
    public List<CumplimientoProveedorDto> consultarCumplimientoProveedores() {
        String sql = """
                SELECT proveedor_id, nit, proveedor_nombre, tiempo_pactado_dias, activo,
                       total_pedidos, pedidos_recibidos, recibidos_a_tiempo,
                       recibidos_con_retraso, pedidos_incumplidos_o_reasignados,
                       tasa_cumplimiento_porcentaje, promedio_dias_entrega_real
                FROM vw_bi_cumplimiento_proveedores
                ORDER BY tasa_cumplimiento_porcentaje DESC NULLS LAST, proveedor_nombre ASC
                """;

        List<Object[]> rows = entityManager.createNativeQuery(sql).getResultList();
        return rows.stream().map(r -> new CumplimientoProveedorDto(
                asLong(r[0]), asString(r[1]), asString(r[2]),
                r[3] != null ? asInt(r[3]) : null, Boolean.TRUE.equals(r[4]),
                asLong(r[5]), asLong(r[6]), asLong(r[7]), asLong(r[8]), asLong(r[9]),
                asBigDecimal(r[10]), r[11] != null ? asBigDecimal(r[11]) : null
        )).toList();
    }

    @SuppressWarnings("unchecked")
    public List<ArqueoCajaDto> consultarArqueoCaja(GranularidadBi granularidad, LocalDate desde, LocalDate hasta) {
        LocalDate desdeAjustado = normalizarInicioPeriodo(granularidad, desde);
        StringBuilder sql = new StringBuilder("""
                SELECT granularidad, periodo, metodo_pago, cantidad_movimientos,
                       total_ingresos, total_egresos, saldo_neto
                FROM vw_bi_arqueo_caja
                WHERE granularidad = :granularidad
                """);
        agregarFiltroPeriodo(sql, desdeAjustado, hasta);
        sql.append(" ORDER BY periodo ASC, metodo_pago ASC");

        Query query = entityManager.createNativeQuery(sql.toString())
                .setParameter("granularidad", granularidad.name());
        asignarParametrosPeriodo(query, desdeAjustado, hasta);

        List<Object[]> rows = query.getResultList();
        return rows.stream().map(r -> new ArqueoCajaDto(
                asString(r[0]), asLocalDate(r[1]), asString(r[2]),
                asLong(r[3]), asBigDecimal(r[4]), asBigDecimal(r[5]), asBigDecimal(r[6])
        )).toList();
    }

    @SuppressWarnings("unchecked")
    public List<ConteoEstadoDto> consultarConteoEstados() {
        String sql = """
                SELECT entidad, estado, cantidad
                FROM vw_bi_conteo_estados
                ORDER BY entidad ASC, estado ASC
                """;

        List<Object[]> rows = entityManager.createNativeQuery(sql).getResultList();
        return rows.stream().map(r -> new ConteoEstadoDto(
                asString(r[0]), asString(r[1]), asLong(r[2])
        )).toList();
    }

    @SuppressWarnings("unchecked")
    public List<AlertaStockDto> consultarAlertasStock() {
        String sql = """
                SELECT pieza_id, sku, pieza_nombre, categoria,
                       stock_actual, stock_minimo, unidades_faltantes, nivel_alerta,
                       proveedor_principal_id, proveedor_principal_nombre,
                       costo_reposicion_unitario, tiempo_entrega_dias
                FROM vw_bi_alertas_stock
                ORDER BY unidades_faltantes DESC, stock_actual ASC, pieza_nombre ASC
                """;

        List<Object[]> rows = entityManager.createNativeQuery(sql).getResultList();
        return rows.stream().map(r -> new AlertaStockDto(
                asLong(r[0]), asString(r[1]), asString(r[2]), asString(r[3]),
                asInt(r[4]), asInt(r[5]), asInt(r[6]), asString(r[7]),
                r[8] != null ? asLong(r[8]) : null, asString(r[9]),
                r[10] != null ? asBigDecimal(r[10]) : null, r[11] != null ? asInt(r[11]) : null
        )).toList();
    }

    public static LocalDate normalizarInicioPeriodo(GranularidadBi granularidad, LocalDate desde) {
        if (desde == null || granularidad == null) {
            return desde;
        }
        return switch (granularidad) {
            case DIA -> desde;
            case SEMANA -> desde.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MES -> desde.withDayOfMonth(1);
            case TRIMESTRE -> desde.withMonth(((desde.getMonthValue() - 1) / 3) * 3 + 1).withDayOfMonth(1);
            case ANIO -> desde.withDayOfYear(1);
        };
    }

    private void agregarFiltroPeriodo(StringBuilder sql, LocalDate desde, LocalDate hasta) {
        if (desde != null) sql.append(" AND periodo >= :desde");
        if (hasta != null) sql.append(" AND periodo <= :hasta");
    }

    private void asignarParametrosPeriodo(Query query, LocalDate desde, LocalDate hasta) {
        if (desde != null) query.setParameter("desde", desde);
        if (hasta != null) query.setParameter("hasta", hasta);
    }

    private String asString(Object val) {
        return val != null ? val.toString() : null;
    }

    private LocalDate asLocalDate(Object val) {
        if (val == null) return null;
        if (val instanceof Date d) return d.toLocalDate();
        if (val instanceof LocalDate ld) return ld;
        return LocalDate.parse(val.toString());
    }

    private long asLong(Object val) {
        return val instanceof Number n ? n.longValue() : 0L;
    }

    private int asInt(Object val) {
        return val instanceof Number n ? n.intValue() : 0;
    }

    private BigDecimal asBigDecimal(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd;
        if (val instanceof Number n) return new BigDecimal(n.toString());
        return new BigDecimal(val.toString());
    }
}