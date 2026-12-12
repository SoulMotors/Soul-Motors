package com.soulmotors.api.usuario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.soulmotors.api.common.GlobalExceptionHandler;
import com.soulmotors.api.config.CorsConfig;
import com.soulmotors.api.config.JwtConfig;
import com.soulmotors.api.config.SecurityConfig;
import com.soulmotors.api.orden.OrdenTrabajoService;

@WebMvcTest(controllers = UsuarioController.class,
        properties = "app.jwt.secret=clave-de-pruebas-de-al-menos-32-caracteres")
@Import({SecurityConfig.class, JwtConfig.class, CorsConfig.class, GlobalExceptionHandler.class, UsuarioAdminService.class})
class UsuarioControllerTest {

    private static final PasswordEncoder ENCODER = new BCryptPasswordEncoder();
    private static final String HASH_ORIGINAL = ENCODER.encode("ClaveOriginal123*");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UsuarioRepository usuarios;

    @MockitoBean
    private OrdenTrabajoService ordenService;

    private Usuario admin;
    private Usuario mecanico;

    @BeforeEach
    void setUp() {
        admin = crearUsuario(1L, "Admin General", "admin@soulmotors.co", "3001112233", Rol.ADMINISTRADOR, "admin");
        mecanico = crearUsuario(5L, "Carlos Mendoza", "carlos@soulmotors.co", "3001234567", Rol.MECANICO, "carlos");

        when(usuarios.findAllByOrderByNombreAsc()).thenReturn(List.of(admin, mecanico));
        when(usuarios.findById(5L)).thenReturn(Optional.of(mecanico));
        when(usuarios.findById(999L)).thenReturn(Optional.empty());
        when(usuarios.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void listarUsuariosPermiteAdminYBloqueaOtrosRoles() throws Exception {
        mockMvc.perform(get("/usuarios").with(rol("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].correo").value("admin@soulmotors.co"))
                .andExpect(jsonPath("$[0].password").doesNotExist());

        mockMvc.perform(get("/usuarios").with(rol("MECANICO")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/usuarios").with(rol("GERENTE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/usuarios").with(rol("VENDEDOR")))
                .andExpect(status().isForbidden());
    }

    @Test
    void actualizarCredencialesBloqueaRolesNoAdmin() throws Exception {
        String body = """
                {"nombre":"Carlos M.","correo":"carlos@soulmotors.co","telefono":"3009998877"}
                """;
        mockMvc.perform(put("/usuarios/5/credenciales").with(rol("MECANICO"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/usuarios/5/credenciales").with(rol("GERENTE"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/usuarios/5/credenciales").with(rol("VENDEDOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void actualizarUsuarioInexistenteDa404() throws Exception {
        String body = """
                {"nombre":"No Existe","correo":"nadie@soulmotors.co","telefono":"3000000000"}
                """;
        mockMvc.perform(put("/usuarios/999/credenciales").with(rol("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void actualizarCorreoDuplicadoDa409YPropioCorreoDa200() throws Exception {
        when(usuarios.existsByCorreoIgnoreCaseAndIdNot("ADMIN@SOULMOTORS.CO", 5L)).thenReturn(true);

        String bodyDuplicado = """
                {"nombre":"Carlos Mendoza","correo":"ADMIN@SOULMOTORS.CO","telefono":"3001234567"}
                """;
        mockMvc.perform(put("/usuarios/5/credenciales").with(rol("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyDuplicado))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        when(usuarios.existsByCorreoIgnoreCaseAndIdNot("carlos@soulmotors.co", 5L)).thenReturn(false);
        String bodyPropio = """
                {"nombre":"  Carlos Actualizado  ","correo":"carlos@soulmotors.co","telefono":"  3007776655  "}
                """;
        mockMvc.perform(put("/usuarios/5/credenciales").with(rol("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyPropio))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Carlos Actualizado"))
                .andExpect(jsonPath("$.correo").value("carlos@soulmotors.co"))
                .andExpect(jsonPath("$.telefono").value("3007776655"));
    }

    @Test
    void validacionPasswordOpcionalConservaValidaORechaza() throws Exception {
        // 1. Password null -> conserva el hash original
        String bodyNull = """
                {"nombre":"Carlos Mendoza","correo":"carlos@soulmotors.co","telefono":"3001234567","password":null}
                """;
        mockMvc.perform(put("/usuarios/5/credenciales").with(rol("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyNull))
                .andExpect(status().isOk());
        assertEquals(HASH_ORIGINAL, mecanico.getPassword());

        // 2. Password "" -> conserva el hash original
        String bodyVacia = """
                {"nombre":"Carlos Mendoza","correo":"carlos@soulmotors.co","telefono":"3001234567","password":""}
                """;
        mockMvc.perform(put("/usuarios/5/credenciales").with(rol("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyVacia))
                .andExpect(status().isOk());
        assertEquals(HASH_ORIGINAL, mecanico.getPassword());

        // 3. Password < 8 caracteres -> 400 Bad Request
        String bodyCorta = """
                {"nombre":"Carlos Mendoza","correo":"carlos@soulmotors.co","password":"1234567"}
                """;
        mockMvc.perform(put("/usuarios/5/credenciales").with(rol("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyCorta))
                .andExpect(status().isBadRequest());

        // 4. Password solo espacios -> 400 Bad Request
        String bodyEspacios = """
                {"nombre":"Carlos Mendoza","correo":"carlos@soulmotors.co","password":"        "}
                """;
        mockMvc.perform(put("/usuarios/5/credenciales").with(rol("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyEspacios))
                .andExpect(status().isBadRequest());

        // 5. Password válida -> actualiza el hash BCrypt
        String bodyValida = """
                {"nombre":"Carlos Mendoza","correo":"carlos@soulmotors.co","password":"NuevaClave2026*"}
                """;
        mockMvc.perform(put("/usuarios/5/credenciales").with(rol("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyValida))
                .andExpect(status().isOk());
        assertTrue(ENCODER.matches("NuevaClave2026*", mecanico.getPassword()));
    }

    private static RequestPostProcessor rol(String rol) {
        return user("tester").roles(rol);
    }

    private static Usuario crearUsuario(Long id, String nombre, String correo, String telefono, Rol rol, String username) {
        Usuario u = new Usuario(nombre, rol, username, HASH_ORIGINAL);
        ReflectionTestUtils.setField(u, "id", id);
        u.setCorreo(correo);
        u.setTelefono(telefono);
        return u;
    }
}