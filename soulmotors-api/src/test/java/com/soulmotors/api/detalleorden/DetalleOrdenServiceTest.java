 package com.soulmotors.api.detalleorden;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.inventario.repository.PiezaRepository;
import com.soulmotors.api.orden.EstadoOrden;
import com.soulmotors.api.orden.OrdenTrabajo;
import com.soulmotors.api.orden.OrdenTrabajoRepository;
import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.BeanUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DetalleOrdenServiceTest {

    @Mock
    private DetalleOrdenRepository detalleRepository;

    @Mock
    private OrdenTrabajoRepository ordenRepository;

    @Mock
    private PiezaRepository piezaRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private DetalleOrdenService detalleOrdenService;

    private Usuario mecanicoAsignado;
    private Usuario otroMecanico;
    private Usuario admin;
    private OrdenTrabajo orden;

    @BeforeEach
    void setUp() {
        admin = crearUsuario(1L, "Admin", "admin", "admin@soulmotors.com", Rol.ADMINISTRADOR);
        mecanicoAsignado = crearUsuario(2L, "Juan", "empleado1", "juan@soulmotors.com", Rol.MECANICO);
        otroMecanico = crearUsuario(3L, "Pedro", "empleado2", "pedro@soulmotors.com", Rol.MECANICO);

        orden = new OrdenTrabajo();
        ReflectionTestUtils.setField(orden, "id", 13L);
        orden.setMecanicoAsignado(mecanicoAsignado);
        orden.setEstado(EstadoOrden.EN_PROCESO);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listarPorOrden_sinAutenticacion_lanzaAccessDeniedYNoOmiteValidacion() {
        SecurityContextHolder.clearContext();
        when(ordenRepository.findById(13L)).thenReturn(Optional.of(orden));

        assertThrows(AccessDeniedException.class, () -> detalleOrdenService.listarPorOrden(13L));
        verify(detalleRepository, never()).findByOrdenIdOrderByCreadoAtAsc(any());
    }

    @Test
    void listarPorOrden_usuarioAnonimo_lanzaAccessDenied() {
        autenticarConRol("anonymousUser", "ROLE_ANONYMOUS");
        when(ordenRepository.findById(13L)).thenReturn(Optional.of(orden));

        assertThrows(AccessDeniedException.class, () -> detalleOrdenService.listarPorOrden(13L));
        verify(detalleRepository, never()).findByOrdenIdOrderByCreadoAtAsc(any());
    }

    @Test
    void listarPorOrden_mecanicoAutenticadoPorCorreo_permiteAccesoAOrdenPropia() {
        autenticarConRol("juan@soulmotors.com", "ROLE_MECANICO");
        when(ordenRepository.findById(13L)).thenReturn(Optional.of(orden));
        when(usuarioRepository.findByCorreoOrUsername("juan@soulmotors.com")).thenReturn(Optional.of(mecanicoAsignado));
        when(detalleRepository.findByOrdenIdOrderByCreadoAtAsc(13L)).thenReturn(List.of());

        List<DetalleOrdenDto> detalles = detalleOrdenService.listarPorOrden(13L);

        assertTrue(detalles.isEmpty());
        verify(usuarioRepository).findByCorreoOrUsername("juan@soulmotors.com");
    }

    @Test
    void listarPorOrden_mecanicoAutenticadoPorCorreoEnOrdenAjena_lanzaAccessDenied() {
        autenticarConRol("pedro@soulmotors.com", "ROLE_MECANICO");
        when(ordenRepository.findById(13L)).thenReturn(Optional.of(orden));
        when(usuarioRepository.findByCorreoOrUsername("pedro@soulmotors.com")).thenReturn(Optional.of(otroMecanico));

        assertThrows(AccessDeniedException.class, () -> detalleOrdenService.listarPorOrden(13L));
    }

    @Test
    void listarPorOrden_mecanicoNoEncontrado_lanzaAccessDenied() {
        autenticarConRol("fantasma@soulmotors.com", "ROLE_MECANICO");
        when(ordenRepository.findById(13L)).thenReturn(Optional.of(orden));
        when(usuarioRepository.findByCorreoOrUsername("fantasma@soulmotors.com")).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> detalleOrdenService.listarPorOrden(13L));
    }

    @Test
    void aprobarPieza_adminIdentificadoPorCorreo_resuelveConFindByCorreoOrUsername() {
        orden.setEstado(EstadoOrden.ENTREGADA);
        when(usuarioRepository.findByCorreoOrUsername("admin@soulmotors.com")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(orden));

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> detalleOrdenService.aprobarPieza(13L, 5L, "admin@soulmotors.com")
        );

        assertTrue(ex.getMessage().contains("ENTREGADA"));
        verify(usuarioRepository).findByCorreoOrUsername("admin@soulmotors.com");
        verify(usuarioRepository, never()).findByUsername(any());
    }

    @Test
    void aprobarPieza_adminInexistente_lanzaUnauthorized() {
        when(usuarioRepository.findByCorreoOrUsername("inexistente@soulmotors.com")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> detalleOrdenService.aprobarPieza(13L, 5L, "inexistente@soulmotors.com")
        );

        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
    }

    private void autenticarConRol(String principal, String rolAuthority) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        List.of(new SimpleGrantedAuthority(rolAuthority))
                )
        );
    }

    private Usuario crearUsuario(Long id, String nombre, String username, String correo, Rol rol) {
        Usuario u = BeanUtils.instantiateClass(Usuario.class);
        ReflectionTestUtils.setField(u, "id", id);
        ReflectionTestUtils.setField(u, "nombre", nombre);
        ReflectionTestUtils.setField(u, "username", username);
        ReflectionTestUtils.setField(u, "correo", correo);
        ReflectionTestUtils.setField(u, "rol", rol);
        ReflectionTestUtils.setField(u, "activo", true);
        return u;
    }
}