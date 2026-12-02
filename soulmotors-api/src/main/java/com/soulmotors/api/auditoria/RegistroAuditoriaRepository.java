package com.soulmotors.api.auditoria;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface RegistroAuditoriaRepository
        extends JpaRepository<RegistroAuditoria, Long>, JpaSpecificationExecutor<RegistroAuditoria> {

    @Query("""
            SELECT r FROM RegistroAuditoria r
            LEFT JOIN FETCH r.usuario u
            WHERE (:usuarioId IS NULL OR u.id = :usuarioId)
              AND (:tabla IS NULL OR LOWER(r.tablaAfectada) = LOWER(:tabla))
              AND (:accion IS NULL OR LOWER(r.accion) = LOWER(:accion))
              AND (:desde IS NULL OR r.creadoAt >= :desde)
              AND (:hasta IS NULL OR r.creadoAt <= :hasta)
            ORDER BY r.creadoAt DESC, r.id DESC
            """)
    List<RegistroAuditoria> buscarFiltrado(
            @Param("usuarioId") Long usuarioId,
            @Param("tabla") String tabla,
            @Param("accion") String accion,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta
    );

    @Query(value = """
            SELECT r FROM RegistroAuditoria r
            LEFT JOIN FETCH r.usuario u
            WHERE (:usuarioId IS NULL OR u.id = :usuarioId)
              AND (:tabla IS NULL OR LOWER(r.tablaAfectada) = LOWER(:tabla))
              AND (:accion IS NULL OR LOWER(r.accion) = LOWER(:accion))
              AND (:desde IS NULL OR r.creadoAt >= :desde)
              AND (:hasta IS NULL OR r.creadoAt <= :hasta)
            """,
            countQuery = """
            SELECT COUNT(r) FROM RegistroAuditoria r
            WHERE (:usuarioId IS NULL OR r.usuario.id = :usuarioId)
              AND (:tabla IS NULL OR LOWER(r.tablaAfectada) = LOWER(:tabla))
              AND (:accion IS NULL OR LOWER(r.accion) = LOWER(:accion))
              AND (:desde IS NULL OR r.creadoAt >= :desde)
              AND (:hasta IS NULL OR r.creadoAt <= :hasta)
            """)
    Page<RegistroAuditoria> buscarPaginado(
            @Param("usuarioId") Long usuarioId,
            @Param("tabla") String tabla,
            @Param("accion") String accion,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            Pageable pageable
    );

    @Query("SELECT DISTINCT r.tablaAfectada FROM RegistroAuditoria r ORDER BY r.tablaAfectada ASC")
    List<String> listarTablasAuditadas();
}