package com.soulmotors.api.trabajador;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.BeanUtils;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TrabajadorServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private TrabajadorService trabajadorService;

    private Usuario adminActivo;
    private Usuario otroAdminActivo;
    private Usuario mecanicoActivo;

    @BeforeEach
    void setUp() {
        adminActivo = crearUsuario(1L, "Admin Principal", "admin", "admin@soulmotors.com", Rol.ADMINISTRADOR, true);
        otroAdminActivo = crearUsuario(2L, "Admin Respaldo", "admin2", "admin2@soulmotors.com", Rol.ADMINISTRADOR, true);
        mecanicoActivo = crearUsuario(3L, "Mecánico Juan", "empleado1", "juan@soulmotors.com", Rol.MECANICO, true);
        autenticar("admin");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void desvincular_propiaCuentaActiva_lanzaConflictoYSinModificarEstado() {
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(adminActivo));
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(adminActivo));

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> trabajadorService.desvincular(1L)
        );

        assertEquals("No puedes desvincular tu propia cuenta activa.", ex.getMessage());
        assertTrue(adminActivo.isActivo());
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void desvincular_ultimoAdministradorActivo_lanzaConflictoYSinModificarEstado() {
        autenticar("admin");
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(otroAdminActivo));
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(adminActivo));
        when(usuarioRepository.countByRolAndActivoTrue(Rol.ADMINISTRADOR)).thenReturn(1L);

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> trabajadorService.desvincular(2L)
        );

        assertTrue(ex.getMessage().contains("último administrador activo"));
        assertTrue(otroAdminActivo.isActivo());
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void desvincular_otroAdminCuandoExistenMasDeUno_desactivaCorrectamente() {
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(otroAdminActivo));
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(adminActivo));
        when(usuarioRepository.countByRolAndActivoTrue(Rol.ADMINISTRADOR)).thenReturn(2L);
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        TrabajadorDto dto = trabajadorService.desvincular(2L);

        assertFalse(otroAdminActivo.isActivo());
        assertEquals(Boolean.FALSE, dto.activo());
        verify(usuarioRepository).save(otroAdminActivo);
    }

    @Test
    void desvincular_mecanico_desactivaCorrectamente() {
        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(mecanicoActivo));
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(adminActivo));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        TrabajadorDto dto = trabajadorService.desvincular(3L);

        assertFalse(mecanicoActivo.isActivo());
        assertEquals(Boolean.FALSE, dto.activo());
        verify(usuarioRepository).save(mecanicoActivo);
    }

    private void autenticar(String principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of())
        );
    }

    private Usuario crearUsuario(Long id, String nombre, String username, String correo, Rol rol, boolean activo) {
        Usuario u = BeanUtils.instantiateClass(Usuario.class);
        ReflectionTestUtils.setField(u, "id", id);
        ReflectionTestUtils.setField(u, "nombre", nombre);
        ReflectionTestUtils.setField(u, "username", username);
        ReflectionTestUtils.setField(u, "correo", correo);
        ReflectionTestUtils.setField(u, "rol", rol);
        ReflectionTestUtils.setField(u, "activo", activo);
        return u;
    }
}
