package com.soulmotors.api.orden;

import com.soulmotors.api.common.GlobalExceptionHandler;
import com.soulmotors.api.config.CorsConfig;
import com.soulmotors.api.config.JwtConfig;
import com.soulmotors.api.config.SecurityConfig;
import com.soulmotors.api.tarea.TareaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = OrdenTrabajoController.class,
        properties = "app.jwt.secret=clave-de-pruebas-de-al-menos-32-caracteres")
@Import({SecurityConfig.class, JwtConfig.class, CorsConfig.class, GlobalExceptionHandler.class})
class OrdenTrabajoControllerPermisosTest {

    private static final String BODY_CREAR_ORDEN = """
            {
              "vehiculoId": 10,
              "mecanicoAsignadoId": 2,
              "descripcionIngreso": "Mantenimiento preventivo general",
              "costoManoObra": 50000,
              "prioridad": "MEDIA",
              "kilometrajeIngreso": 12000
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrdenTrabajoService ordenService;

    @MockitoBean
    private TareaService tareaService;

    @BeforeEach
    void setUp() {
        OrdenTrabajoDto dto = new OrdenTrabajoDto(
                50L, 5L, "Carlos Mendoza", 10L, "CCC789", "Honda", "CB190R", "Honda CB190R",
                2L, "Mec\u00e1nico Juan", "Mec\u00e1nico Juan", 1L, null,
                EstadoOrden.DIAGNOSTICO, "MEDIA", 12000, 0, 0, false, null,
                "Mantenimiento preventivo general", true, new BigDecimal("50000"), new BigDecimal("50000"),
                0, 0, false, "PENDIENTE", null, null, null
        );
        when(ordenService.crear(any(CrearOrdenRequest.class))).thenReturn(dto);
        when(ordenService.consultarHistorialPorPlaca("CCC-789", false)).thenReturn(List.of(dto));
    }

    @Test
    void crearOrden_permiteSoloAdministradorYVendedorYBloqueaMecanicoYGerente() throws Exception {
        mockMvc.perform(post("/ordenes").with(rol("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY_CREAR_ORDEN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(50));

        mockMvc.perform(post("/ordenes").with(rol("VENDEDOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY_CREAR_ORDEN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(50));

        mockMvc.perform(post("/ordenes").with(rol("MECANICO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY_CREAR_ORDEN))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/ordenes").with(rol("GERENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY_CREAR_ORDEN))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/ordenes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY_CREAR_ORDEN))
                .andExpect(status().isUnauthorized());

        verify(ordenService, times(2)).crear(any(CrearOrdenRequest.class));
    }

    @Test
    void historialPorPlaca_permiteAdminGerenteMecanicoYBloqueaVendedor() throws Exception {
        mockMvc.perform(get("/ordenes/historial").param("placa", "CCC-789").with(rol("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/ordenes/historial").param("placa", "CCC-789").with(rol("GERENTE")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/ordenes/historial").param("placa", "CCC-789").with(rol("MECANICO")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/ordenes/historial").param("placa", "CCC-789").with(rol("VENDEDOR")))
                .andExpect(status().isForbidden());
    }

    private static RequestPostProcessor rol(String rol) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + rol));
    }
}
