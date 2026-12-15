package com.soulmotors.api.auditoria;

import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.BeanUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditoriaSesionBdTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private EntityManager entityManager;

    private AuditoriaSesionBd auditoriaSesionBd;

    @BeforeEach
    void setUp() {
        auditoriaSesionBd = new AuditoriaSesionBd(usuarioRepository);
        ReflectionTestUtils.setField(auditoriaSesionBd, "entityManager", entityManager);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void registrarActorActual_sinAutenticacion_permiteOperacionInternaSistema() {
        SecurityContextHolder.clearContext();

        assertDoesNotThrow(() -> auditoriaSesionBd.registrarActorActual());
        verifyNoInteractions(usuarioRepository);
        verifyNoInteractions(entityManager);
    }

    @Test
    void registrarActorActual_usuarioAnonimo_lanzaAccessDenied() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("anonymousUser", null, List.of())
        );

        assertThrows(AccessDeniedException.class, () -> auditoriaSesionBd.registrarActorActual());
        verifyNoInteractions(entityManager);
    }

    @Test
    void registrarActorActual_usuarioAutenticadoInexistenteEnBd_lanzaAccessDeniedSinContinuarSilenciosamente() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("fantasma@soulmotors.co", null, List.of())
        );
        when(usuarioRepository.findByCorreoOrUsername("fantasma@soulmotors.co")).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> auditoriaSesionBd.registrarActorActual());
        verifyNoInteractions(entityManager);
    }

    @Test
    void registrarActorActual_usuarioValido_configuraCurrentUserIdEnSesionBd() {
        Usuario admin = BeanUtils.instantiateClass(Usuario.class);
        ReflectionTestUtils.setField(admin, "id", 1L);
        ReflectionTestUtils.setField(admin, "rol", Rol.ADMINISTRADOR);

        Query query = mock(Query.class);
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(entityManager.createNativeQuery("SELECT set_config('app.current_user_id', :uid, true)")).thenReturn(query);
        when(query.setParameter("uid", "1")).thenReturn(query);
        when(query.getSingleResult()).thenReturn("1");

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", null, List.of())
        );

        auditoriaSesionBd.registrarActorActual();

        verify(query).setParameter("uid", "1");
        verify(query).getSingleResult();
    }

    @Test
    void registrarActorAutenticadoRequerido_sinAutenticacion_lanzaAccessDenied() {
        SecurityContextHolder.clearContext();

        assertThrows(AccessDeniedException.class, () -> auditoriaSesionBd.registrarActorAutenticadoRequerido());
    }

    @Test
    void registrarActor_usuarioNuloOSinId_lanzaAccessDenied() {
        assertThrows(AccessDeniedException.class, () -> auditoriaSesionBd.registrarActor(null));

        Usuario sinId = BeanUtils.instantiateClass(Usuario.class);
        assertThrows(AccessDeniedException.class, () -> auditoriaSesionBd.registrarActor(sinId));
    }
}
