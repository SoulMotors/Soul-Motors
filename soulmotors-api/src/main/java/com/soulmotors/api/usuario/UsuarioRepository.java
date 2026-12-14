package com.soulmotors.api.usuario;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByUsername(String username);

    Optional<Usuario> findByCorreoIgnoreCase(String correo);

    @Query("""
            SELECT u FROM Usuario u
            WHERE LOWER(u.correo) = LOWER(:identificador)
               OR LOWER(u.username) = LOWER(:identificador)
            """)
    Optional<Usuario> findByCorreoOrUsername(@Param("identificador") String identificador);

    boolean existsByCorreoIgnoreCase(String correo);

    boolean existsByCorreoIgnoreCaseAndIdNot(String correo, Long id);

    boolean existsByCedula(String cedula);

    boolean existsByCedulaAndIdNot(String cedula, Long id);

    boolean existsByUsernameIgnoreCase(String username);

    long countByRolAndActivoTrue(Rol rol);

    List<Usuario> findByRolAndActivoTrueOrderByNombreAsc(Rol rol);

    List<Usuario> findAllByOrderByNombreAsc();
}
