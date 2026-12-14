package com.soulmotors.api.usuario;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.soulmotors.api.auditoria.AuditoriaSesionBd;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;

@Service
public class UsuarioAdminService {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;

    @Autowired(required = false)
    private AuditoriaSesionBd auditoriaSesionBd;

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
        registrarActorAuditoria();
        Usuario u = usuarios.findById(id)
                .orElseThrow(() -> new NoEncontradoException("Usuario no encontrado con id: " + id));

        String nombreLimpio = req.nombre().trim();
        String correoLimpio = req.correo().trim();
        String telefonoLimpio = (req.telefono() == null || req.telefono().trim().isEmpty())
                ? null
                : req.telefono().trim();

        if (usuarios.existsByCorreoIgnoreCaseAndIdNot(correoLimpio, id)) {
            throw new ConflictoException("El correo ya está registrado por otro usuario");
        }

        String nuevaPassword = req.password();
        if (nuevaPassword != null && !nuevaPassword.isEmpty()) {
            if (nuevaPassword.isBlank() || nuevaPassword.length() < 8 || nuevaPassword.length() > 64) {
                throw new IllegalArgumentException(
                        "La contraseña debe tener entre 8 y 64 caracteres y no puede contener solo espacios");
            }
            u.setPassword(passwordEncoder.encode(nuevaPassword));
        }

        u.setNombre(nombreLimpio);
        u.setCorreo(correoLimpio);
        u.setTelefono(telefonoLimpio);

        usuarios.save(u);
        return new UsuarioDto(
                u.getId(),
                u.getNombre(),
                u.getCorreo(),
                u.getTelefono(),
                u.getRol().name());
    }

    private void registrarActorAuditoria() {
        if (auditoriaSesionBd != null) {
            auditoriaSesionBd.registrarActorActual();
        }
    }
}
