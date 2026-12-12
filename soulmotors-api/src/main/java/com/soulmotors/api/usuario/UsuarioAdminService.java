 package com.soulmotors.api.usuario;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UsuarioAdminService {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;

    public UsuarioAdminService(UsuarioRepository usuarios, PasswordEncoder passwordEncoder) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<UsuarioDto> listar() {
        return usuarios.findAllByOrderByNombreAsc().stream()
                .map(u -> new UsuarioDto(
                        u.getId(),
                        u.getNombre(),
                        u.getCorreo(),
                        u.getTelefono(),
                        u.getRol().name()))
                .toList();
    }

    @Transactional
    public UsuarioDto actualizarCredenciales(Long id, ActualizarCredencialesRequest req) {
        Usuario u = usuarios.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Usuario no encontrado"));

        // Correo único (ignora al propio usuario)
        if (usuarios.existsByCorreoIgnoreCaseAndIdNot(req.correo(), id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "El correo ya esta registrado");
        }

        u.setNombre(req.nombre());
        u.setCorreo(req.correo());
        u.setTelefono(req.telefono());

        // La clave SOLO se re-hashea si mandaron una nueva
        if (req.password() != null && !req.password().isBlank()) {
            u.setPassword(passwordEncoder.encode(req.password()));
        }

        usuarios.save(u);
        return new UsuarioDto(
                u.getId(),
                u.getNombre(),
                u.getCorreo(),
                u.getTelefono(),
                u.getRol().name());
    }
}