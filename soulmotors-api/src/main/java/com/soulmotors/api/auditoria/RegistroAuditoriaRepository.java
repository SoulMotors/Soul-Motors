package com.soulmotors.api.auditoria;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface RegistroAuditoriaRepository
        extends JpaRepository<RegistroAuditoria, Long>, JpaSpecificationExecutor<RegistroAuditoria> {

    @Override
    @EntityGraph(attributePaths = "usuario")
    Page<RegistroAuditoria> findAll(Specification<RegistroAuditoria> spec, Pageable pageable);

    @EntityGraph(attributePaths = "usuario")
    Optional<RegistroAuditoria> findConUsuarioById(Long id);

    @Query("SELECT DISTINCT r.tablaAfectada FROM RegistroAuditoria r ORDER BY r.tablaAfectada ASC")
    List<String> listarTablasAuditadas();
}