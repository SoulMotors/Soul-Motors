package com.soulmotors.api.trabajador;

import java.util.List;
import java.util.Locale;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.soulmotors.api.auditoria.AuditoriaSesionBd;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Service
public class TrabajadorService {

    public static final long LOCK_ADMINS_ACTIVOS_KEY = 71_002_000_001L;

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaSesionBd auditoriaSesionBd;

    @PersistenceContext
    private EntityManager entityManager;

    public TrabajadorService(UsuarioRepository usuarios,
                             PasswordEncoder passwordEncoder,
                             AuditoriaSesionBd auditoriaSesionBd) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.auditoriaSesionBd = auditoriaSesionBd;
    }

    @Transactional(readOnly = true)
    public List<TrabajadorDto> listar(String q, Boolean activo) {
        String filtro = q != null ? q.trim().toLowerCase(Locale.ROOT) : "";
        return usuarios.findAllByOrderByNombreAsc().stream()
                .filter(u -> activo == null || u.isActivo() == activo)
                .filter(u -> filtro.isEmpty()
                        || contiene(u.getNombre(), filtro)
                        || contiene(u.getCorreo(), filtro)
                        || contiene(u.getCedula(), filtro)
                        || contiene(u.getCargo(), filtro)
                        || contiene(u.getEspecialidad(), filtro))
                .map(TrabajadorDto::de)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MecanicoResumenDto> listarMecanicosActivos() {
        return usuarios.findByRolAndActivoTrueOrderByNombreAsc(Rol.MECANICO).stream()
                .map(u -> new MecanicoResumenDto(u.getId(), u.getNombre()))
                .toList();
    }

    @Transactional(readOnly = true)
    public TrabajadorDto obtenerPorId(Long id) {
        Usuario u = usuarios.findById(id)
                .orElseThrow(() -> new NoEncontradoException("Trabajador no encontrado con id: " + id));
        return TrabajadorDto.de(u);
    }

    @Transactional
    public TrabajadorDto crear(CrearTrabajadorRequest req) {
        Usuario actual = obtenerAdminSolicitanteActivo();
        auditoriaSesionBd.registrarActor(actual);

        String correo = req.correo().trim().toLowerCase(Locale.ROOT);
        String cedula = req.cedula().trim();

        if (usuarios.existsByCorreoIgnoreCase(correo)) {
            throw new ConflictoException("Ya existe un trabajador registrado con el correo: " + correo);
        }
        if (usuarios.existsByCedula(cedula)) {
            throw new ConflictoException("Ya existe un trabajador registrado con la c\u00e9dula: " + cedula);
        }

        String username = resolverUsernameUnico(req.username(), correo);
        Usuario nuevo = new Usuario(
                req.nombre().trim(),
                req.rol(),
                username,
                passwordEncoder.encode(req.password()));
        nuevo.setCorreo(correo);
        nuevo.setCedula(cedula);
        nuevo.setTelefono(limpiar(req.telefono()));
        nuevo.setHorasLaboralesSem(req.horasLaboralesSem() != null ? req.horasLaboralesSem() : 48);
        nuevo.setCargo(limpiar(req.cargo()));
        nuevo.setEspecialidad(limpiar(req.especialidad()));
        nuevo.setActivo(Boolean.TRUE);

        return TrabajadorDto.de(usuarios.saveAndFlush(nuevo));
    }

    @Transactional
    public TrabajadorDto actualizar(Long id, ActualizarTrabajadorRequest req) {
        adquirirLockAdministradoresActivos();

        Usuario actual = obtenerAdminSolicitanteActivo();
        auditoriaSesionBd.registrarActor(actual);

        Usuario u = usuarios.findById(id)
                .orElseThrow(() -> new NoEncontradoException("Trabajador no encontrado con id: " + id));

        String correo = req.correo().trim().toLowerCase(Locale.ROOT);
        String cedula = req.cedula().trim();

        if (usuarios.existsByCorreoIgnoreCaseAndIdNot(correo, id)) {
            throw new ConflictoException("Otro trabajador ya usa el correo: " + correo);
        }
        if (usuarios.existsByCedulaAndIdNot(cedula, id)) {
            throw new ConflictoException("Otro trabajador ya usa la c\u00e9dula: " + cedula);
        }

        if (u.getRol() == Rol.ADMINISTRADOR && u.isActivo() && req.rol() != Rol.ADMINISTRADOR
                && usuarios.countByRolAndActivoTrue(Rol.ADMINISTRADOR) <= 1) {
            throw new ConflictoException("No se puede cambiar el rol del \u00faltimo administrador activo del sistema.");
        }

        u.setNombre(req.nombre().trim());
        u.setCorreo(correo);
        u.setRol(req.rol());
        u.setCedula(cedula);
        u.setTelefono(limpiar(req.telefono()));
        if (req.horasLaboralesSem() != null) {
            u.setHorasLaboralesSem(req.horasLaboralesSem());
        }
        u.setCargo(limpiar(req.cargo()));
        u.setEspecialidad(limpiar(req.especialidad()));

        if (req.password() != null && !req.password().isBlank()) {
            u.setPassword(passwordEncoder.encode(req.password()));
        }

        return TrabajadorDto.de(usuarios.saveAndFlush(u));
    }

    @Transactional
    public TrabajadorDto desvincular(Long id) {
        adquirirLockAdministradoresActivos();

        Usuario actual = obtenerAdminSolicitanteActivo();
        auditoriaSesionBd.registrarActor(actual);

        Usuario u = usuarios.findById(id)
                .orElseThrow(() -> new NoEncontradoException("Trabajador no encontrado con id: " + id));

        if (id.equals(actual.getId())) {
            throw new ConflictoException("No puedes desvincular tu propia cuenta activa.");
        }

        if (u.getRol() == Rol.ADMINISTRADOR && u.isActivo()
                && usuarios.countByRolAndActivoTrue(Rol.ADMINISTRADOR) <= 1) {
            throw new ConflictoException("No se puede desvincular al \u00faltimo administrador activo del sistema.");
        }

        u.setActivo(Boolean.FALSE);
        return TrabajadorDto.de(usuarios.saveAndFlush(u));
    }

    private void adquirirLockAdministradoresActivos() {
        if (entityManager == null) {
            return;
        }
        entityManager.createNativeQuery("SELECT 1 FROM (SELECT pg_advisory_xact_lock(:lockKey)) AS l")
                .setParameter("lockKey", LOCK_ADMINS_ACTIVOS_KEY)
                .getSingleResult();
    }

    private Usuario obtenerAdminSolicitanteActivo() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()
                || auth.getName() == null || auth.getName().isBlank()
                || "anonymousUser".equalsIgnoreCase(auth.getName())) {
            throw new AccessDeniedException("Usuario no autenticado.");
        }
        Usuario actual = usuarios.findByCorreoOrUsername(auth.getName())
                .orElseThrow(() -> new AccessDeniedException(
                        "No se pudo verificar la identidad del usuario autenticado."));
        if (!actual.isActivo() || actual.getRol() != Rol.ADMINISTRADOR) {
            throw new AccessDeniedException(
                    "Tu cuenta ya no tiene permisos de ADMINISTRADOR activo.");
        }
        return actual;
    }

    private String resolverUsernameUnico(String usernameSolicitado, String correo) {
        String base = (usernameSolicitado != null && !usernameSolicitado.isBlank())
                ? usernameSolicitado.trim().toLowerCase(Locale.ROOT)
                : correo.split("@")[0].replaceAll("[^a-z0-9._-]", "");
        if (base.isBlank()) {
            base = "user";
        }
        if (base.length() > 44) {
            base = base.substring(0, 44);
        }
        String candidato = base;
        int sufijo = 1;
        while (usuarios.existsByUsernameIgnoreCase(candidato)) {
            candidato = base + sufijo++;
        }
        return candidato;
    }

    private boolean contiene(String valor, String filtro) {
        return valor != null && valor.toLowerCase(Locale.ROOT).contains(filtro);
    }

    private String limpiar(String valor) {
        return (valor == null || valor.isBlank()) ? null : valor.trim();
    }
}
