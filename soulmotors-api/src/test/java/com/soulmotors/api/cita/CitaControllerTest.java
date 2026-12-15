package com.soulmotors.api.cita;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.soulmotors.api.cita.dto.CitaDto;
import com.soulmotors.api.cliente.Cliente;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.GlobalExceptionHandler;
import com.soulmotors.api.config.CorsConfig;
import com.soulmotors.api.config.JwtConfig;
import com.soulmotors.api.config.SecurityConfig;
import com.soulmotors.api.moto.Vehiculo;

@WebMvcTest(controllers = CitaController.class,
        properties = "app.jwt.secret=clave-de-pruebas-de-al-menos-32-caracteres")
@Import({SecurityConfig.class, JwtConfig.class, CorsConfig.class, GlobalExceptionHandler.class})
class CitaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CitaService service;

    private static RequestPostProcessor conRol(String rol) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + rol));
    }

    private static CitaDto construirDtoEjemplo(EstadoCita estado, String observaciones) {
        Cliente cliente = new Cliente("1001234567", "Carlos Pérez", "3001112233");
        ReflectionTestUtils.setField(cliente, "id", 10L);

        Vehiculo vehiculo = new Vehiculo(cliente, "ABC12D", "Yamaha", "FZ 25");
        ReflectionTestUtils.setField(vehiculo, "id", 20L);

        Cita cita = new Cita(
                cliente, vehiculo, "Carlos Pérez",
                LocalDate.of(2026, 12, 20), LocalTime.of(9, 30),
                "Yamaha FZ 25", "ABC12D", estado, observaciones
        );
        ReflectionTestUtils.setField(cita, "id", 15L);
        return CitaDto.from(cita);
    }

    @Test
    void crear_conVehiculoIdSinMotoNiPlaca_responde201() throws Exception {
        when(service.crear(any())).thenReturn(construirDtoEjemplo(EstadoCita.PROGRAMADA, "Revisión"));

        String body = """
                {
                  "clienteId": 10,
                  "vehiculoId": 20,
                  "fecha": "2026-12-20",
                  "hora": "09:30",
                  "observaciones": "Revisión"
                }
                """;

        mockMvc.perform(post("/citas")
                        .with(conRol("VENDEDOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(15))
                .andExpect(jsonPath("$.estado").value("PROGRAMADA"))
                .andExpect(jsonPath("$.placa").value("ABC12D"));
    }

    @Test
    void crear_sinVehiculoIdNiMotoOPlaca_responde400BadRequest() throws Exception {
        String body = """
                {
                  "clienteId": 10,
                  "fecha": "2026-12-20",
                  "hora": "09:30"
                }
                """;

        mockMvc.perform(post("/citas")
                        .with(conRol("VENDEDOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verify(service, never()).crear(any());
    }

    @Test
    void gerente_intentandoEscribirOEditarEstado_responde403Forbidden() throws Exception {
        String body = """
                {
                  "clienteId": 10,
                  "fecha": "2026-12-20",
                  "hora": "09:30",
                  "moto": "Yamaha FZ 25",
                  "placa": "ABC12D"
                }
                """;

        mockMvc.perform(post("/citas")
                        .with(conRol("GERENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/citas/15")
                        .with(conRol("GERENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/citas/15/estado")
                        .with(conRol("GERENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"CONFIRMADA\"}"))
                .andExpect(status().isForbidden());

        verify(service, never()).crear(any());
        verify(service, never()).actualizar(any(), any());
        verify(service, never()).cambiarEstado(any(), any());
    }

    @Test
    void mecanico_noPuedeCrearNiEditarPut_peroPuedeCambiarEstadoPatch() throws Exception {
        String body = """
                {
                  "clienteId": 10,
                  "fecha": "2026-12-20",
                  "hora": "09:30",
                  "moto": "Yamaha FZ 25",
                  "placa": "ABC12D"
                }
                """;

        mockMvc.perform(post("/citas")
                        .with(conRol("MECANICO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/citas/15")
                        .with(conRol("MECANICO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        when(service.cambiarEstado(eq(15L), any()))
                .thenReturn(construirDtoEjemplo(EstadoCita.EN_ATENCION, "En bahía"));

        mockMvc.perform(patch("/citas/15/estado")
                        .with(conRol("MECANICO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"EN_ATENCION\",\"observaciones\":\"En bahía\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_ATENCION"));
    }

    @Test
    void actualizar_citaCompletada_responde409Conflict() throws Exception {
        when(service.actualizar(eq(15L), any()))
                .thenThrow(new ConflictoException("No se pueden modificar los datos de una cita en estado COMPLETADA."));

        String body = """
                {
                  "clienteId": 10,
                  "fecha": "2026-12-20",
                  "hora": "10:00",
                  "moto": "Yamaha FZ 25",
                  "placa": "ABC12D"
                }
                """;

        mockMvc.perform(put("/citas/15")
                        .with(conRol("VENDEDOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict());
    }

    @Test
    void eliminar_porVendedor_responde403Forbidden() throws Exception {
        mockMvc.perform(delete("/citas/15")
                        .with(conRol("VENDEDOR")))
                .andExpect(status().isForbidden());

        verify(service, never()).eliminar(any());
    }
}
