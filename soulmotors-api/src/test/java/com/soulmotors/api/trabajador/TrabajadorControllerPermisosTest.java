package com.soulmotors.api.trabajador;

import com.soulmotors.api.common.GlobalExceptionHandler;
import com.soulmotors.api.config.CorsConfig;
import com.soulmotors.api.config.JwtConfig;
import com.soulmotors.api.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = TrabajadorController.class,
        properties = "app.jwt.secret=clave-de-pruebas-de-al-menos-32-caracteres")
@Import({SecurityConfig.class, JwtConfig.class, CorsConfig.class, GlobalExceptionHandler.class})
class TrabajadorControllerPermisosTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TrabajadorService service;

    @BeforeEach
    void setUp() {
        when(service.listarMecanicosActivos()).thenReturn(List.of(
                new MecanicoResumenDto(2L, "Mec\u00e1nico Juan"),
                new MecanicoResumenDto(3L, "Mec\u00e1nico Pedro")
        ));
    }

    @Test
    void mecanicosActivos_permiteSoloAdministradorYVendedorYExponeSoloIdYNombre() throws Exception {
        mockMvc.perform(get("/trabajadores/mecanicos-activos").with(rol("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(2))
                .andExpect(jsonPath("$[0].nombre").value("Mec\u00e1nico Juan"))
                .andExpect(jsonPath("$[0].correo").doesNotExist())
                .andExpect(jsonPath("$[0].cedula").doesNotExist())
                .andExpect(jsonPath("$[0].telefono").doesNotExist())
                .andExpect(jsonPath("$[0].username").doesNotExist())
                .andExpect(jsonPath("$[0].password").doesNotExist())
                .andExpect(jsonPath("$[0].rol").doesNotExist());

        mockMvc.perform(get("/trabajadores/mecanicos-activos").with(rol("VENDEDOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].id").value(3))
                .andExpect(jsonPath("$[1].nombre").value("Mec\u00e1nico Pedro"));

        mockMvc.perform(get("/trabajadores/mecanicos-activos").with(rol("MECANICO")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/trabajadores/mecanicos-activos").with(rol("GERENTE")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/trabajadores/mecanicos-activos"))
                .andExpect(status().isUnauthorized());

        verify(service, times(2)).listarMecanicosActivos();
    }

    private static RequestPostProcessor rol(String rol) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + rol));
    }
}
