package com.soulmotors.api.auditoria;

import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class AuditoriaSesionBd {

    private final UsuarioRepository usuarioRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public AuditoriaSesionBd(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    /**
     * Propaga app.current_user_id siguiendo la resoluci\u00f3n estricta acordada en el PR #82:
     * - Si auth == null, corresponde a una operaci\u00f3n interna del sistema sin sesi\u00f3n web.
     * - Si existe Authentication pero es an\u00f3nima, inv\u00e1lida o no corresponde a un usuario en BD,
     *   lanza AccessDeniedException sin continuar silenciosamente.
     */
    public void registrarActorActual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            // Operaci\u00f3n ejecutada internamente por el sistema sin sesi\u00f3n web autenticada
            return;
        }
        registrarActor(resolverUsuarioDesdeAuth(auth));
    }

    /**
     * Resuelve y propaga obligatoriamente el actor autenticado; rechaza incluso cuando auth == null.
     */
    public Usuario registrarActorAutenticadoRequerido() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            throw new AccessDeniedException("Usuario no autenticado.");
        }
        Usuario actual = resolverUsuarioDesdeAuth(auth);
        registrarActor(actual);
        return actual;
    }

    /**
     * Marca expl\u00edcitamente una operaci\u00f3n interna del sistema limpiando app.current_user_id en la transacci\u00f3n.
     */
    public void registrarOperacionInternaSistema() {
        if (entityManager != null) {
            var q = entityManager.createNativeQuery("SELECT set_config('app.current_user_id', '', true)");
            if (q != null) {
                q.getSingleResult();
            }
        }
    }

    public void registrarActor(Usuario usuario) {
        if (usuario == null || usuario.getId() == null) {
            throw new AccessDeniedException("No se pudo verificar la identidad del usuario autenticado.");
        }
        if (entityManager != null) {
            var q = entityManager.createNativeQuery("SELECT set_config('app.current_user_id', :uid, true)");
            if (q != null) {
                q.setParameter("uid", usuario.getId().toString()).getSingleResult();
            }
        }
    }

    private Usuario resolverUsuarioDesdeAuth(Authentication auth) {
        if (!auth.isAuthenticated()
                || auth.getName() == null || auth.getName().isBlank()
                || "anonymousUser".equalsIgnoreCase(auth.getName())) {
            throw new AccessDeniedException("Usuario no autenticado.");
        }
        Usuario actual = usuarioRepository.findByCorreoOrUsername(auth.getName())
                .orElseThrow(() -> new AccessDeniedException(
                        "No se pudo verificar la identidad del usuario autenticado."));
        if (actual.getId() == null) {
            throw new AccessDeniedException("No se pudo verificar la identidad del usuario autenticado.");
        }
        return actual;
    }
}
