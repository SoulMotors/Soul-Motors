package com.soulmotors.api.auditoria;

import com.soulmotors.api.detalleorden.ActualizarManoObraRequest;
import com.soulmotors.api.detalleorden.DetalleOrdenDto;
import com.soulmotors.api.detalleorden.DetalleOrdenService;
import com.soulmotors.api.detalleorden.SolicitarPiezaRequest;
import com.soulmotors.api.inventario.dto.EntradaStockRequest;
import com.soulmotors.api.inventario.dto.PiezaRequest;
import com.soulmotors.api.inventario.dto.PiezaResponse;
import com.soulmotors.api.inventario.model.TipoPieza;
import com.soulmotors.api.inventario.service.PiezaService;
import com.soulmotors.api.venta.CajaFinanzasService;
import com.soulmotors.api.venta.CrearMovimientoCajaRequest;
import com.soulmotors.api.venta.MovimientoCajaDto;
import com.soulmotors.api.venta.PagarOrdenRequest;
import com.soulmotors.api.venta.TipoMovimientoCaja;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Date;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AuditoriaUsuarioPostgresTest {

    private static EmbeddedPostgres postgres;

    @Autowired
    private DetalleOrdenService detalleOrdenService;

    @Autowired
    private CajaFinanzasService cajaFinanzasService;

    @Autowired
    private PiezaService piezaService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long adminId;
    private String adminUsername;
    private Long mecId;
    private String mecUsername;
    private Long vehiculoId;

    @BeforeAll
    static void iniciarPostgresYEsquema() throws Exception {
        postgres = EmbeddedPostgres.builder().start();

        Path scriptPath = Path.of("database/scripts/schema_and_seed.sql");
        if (!Files.exists(scriptPath)) {
            scriptPath = Path.of("soulmotors-api/database/scripts/schema_and_seed.sql");
        }
        assertTrue(Files.exists(scriptPath), "No se encontr\u00f3 schema_and_seed.sql en " + scriptPath.toAbsolutePath());

        String sqlCompleto = Files.readString(scriptPath, StandardCharsets.UTF_8).replace("\r\n", "\n");
        int idxBegin = sqlCompleto.indexOf("\nBEGIN;");
        int idxSeedOperativo = idxBegin > 0 ? sqlCompleto.indexOf("\nDO $$", idxBegin) : -1;
        assertTrue(idxSeedOperativo > 0, "No se encontr\u00f3 el bloque DO $$ del seed operativo en schema_and_seed.sql");

        String sqlEsquemaYCatalogos = sqlCompleto.substring(0, idxSeedOperativo) + "\nCOMMIT;\n";
        try (Connection conn = postgres.getPostgresDatabase().getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sqlEsquemaYCatalogos);
        }
    }

    @AfterAll
    static void detenerPostgres() throws IOException {
        if (postgres != null) {
            postgres.close();
        }
    }

    @DynamicPropertySource
    static void registrarPropiedadesDatasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "10");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("app.jwt.secret", () -> "clave-integracion-postgres-soulmotors-2026-32bytes");
        registry.add("app.keepalive.enabled", () -> "false");
    }

    @BeforeEach
    void prepararUsuariosBase() {
        Map<String, Object> admin = jdbcTemplate.queryForMap(
                "SELECT id, username FROM usuario WHERE rol = 'ADMINISTRADOR' AND activo = true ORDER BY id LIMIT 1"
        );
        adminId = ((Number) admin.get("id")).longValue();
        adminUsername = (String) admin.get("username");

        Map<String, Object> mec = jdbcTemplate.queryForMap(
                "SELECT id, username FROM usuario WHERE rol = 'MECANICO' AND activo = true ORDER BY id LIMIT 1"
        );
        mecId = ((Number) mec.get("id")).longValue();
        mecUsername = (String) mec.get("username");

        vehiculoId = jdbcTemplate.queryForObject("SELECT id FROM vehiculo ORDER BY id LIMIT 1", Long.class);
    }

    @AfterEach
    void limpiarContextoSeguridad() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void detallesOrden_registraUsuarioAutenticadoEnAuditoria() throws Exception {
        Long ordenId = insertarOrden(mecId, "EN_PROCESO", new BigDecimal("50000.00"));
        PiezaResponse pieza = ejecutarConUsuario(adminUsername, () ->
                piezaService.crear(new PiezaRequest(
                        "AUD-DET-" + UUID.randomUUID().toString().substring(0, 6),
                        "Bujia Iridium Test",
                        TipoPieza.Repuesto,
                        "GENERAL",
                        null,
                        new BigDecimal("25000.00"),
                        10,
                        2,
                        50
                ))
        );

        DetalleOrdenDto sol1 = ejecutarConUsuario(mecUsername, () ->
                detalleOrdenService.solicitarPieza(ordenId, new SolicitarPiezaRequest(pieza.id(), 1, false))
        );
        assertEquals(mecId, obtenerUltimoUsuarioAuditoria("detalle_orden", sol1.id(), "INSERT"));

        ejecutarConUsuario(adminUsername, () ->
                detalleOrdenService.aprobarPieza(ordenId, sol1.id(), adminUsername)
        );
        assertEquals(adminId, obtenerUltimoUsuarioAuditoria("detalle_orden", sol1.id(), "APROBACION_PIEZA"));

        DetalleOrdenDto sol2 = ejecutarConUsuario(mecUsername, () ->
                detalleOrdenService.solicitarPieza(ordenId, new SolicitarPiezaRequest(pieza.id(), 1, false))
        );
        ejecutarConUsuario(adminUsername, () ->
                detalleOrdenService.rechazarPieza(ordenId, sol2.id())
        );
        assertEquals(adminId, obtenerUltimoUsuarioAuditoria("detalle_orden", sol2.id(), "UPDATE"));

        ejecutarConUsuario(mecUsername, () ->
                detalleOrdenService.actualizarManoObra(ordenId, new ActualizarManoObraRequest(new BigDecimal("80000.00")))
        );
        assertEquals(mecId, obtenerUltimoUsuarioAuditoria("orden_trabajo", ordenId, "UPDATE"));
    }

    @Test
    void cajaYPagos_registraUsuarioAutenticadoEnAuditoria() {
        MovimientoCajaDto mov = cajaFinanzasService.registrarMovimientoManual(
                new CrearMovimientoCajaRequest(TipoMovimientoCaja.INGRESO, "OPERATIVO", "Base turno test", new BigDecimal("100000.00")),
                adminUsername
        );
        assertEquals(adminId, obtenerUltimoUsuarioAuditoria("mov_caja", mov.id(), "INSERT"));

        Long ordenId = insertarOrden(mecId, "FINALIZADA", new BigDecimal("120000.00"));
        jdbcTemplate.update(
                """
                INSERT INTO garantia_orden (
                    orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento,
                    chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico,
                    chk_estanqueidad_empaques, chk_prueba_ruta_aprobada
                ) VALUES (?, 15000, 30, 16500, ?, TRUE, TRUE, TRUE, TRUE, TRUE)
                """,
                ordenId,
                Date.valueOf(LocalDate.now().plusDays(30))
        );

        Map<String, Object> respCobro = cajaFinanzasService.cobrarOrdenTrabajo(
                ordenId,
                new PagarOrdenRequest(new BigDecimal("120000.00"), "EFECTIVO", true, "REF-AUD-01"),
                adminUsername
        );
        @SuppressWarnings("unchecked")
        Map<String, Object> pagoMap = (Map<String, Object>) respCobro.get("pago");
        Long pagoId = ((Number) pagoMap.get("id")).longValue();
        Long movPagoId = ((Number) respCobro.get("id")).longValue();

        assertEquals(adminId, obtenerUltimoUsuarioAuditoria("pago", pagoId, "INSERT"));
        assertEquals(adminId, obtenerUltimoUsuarioAuditoria("mov_caja", movPagoId, "INSERT"));
        assertEquals(adminId, obtenerUltimoUsuarioAuditoria("orden_trabajo", ordenId, "UPDATE"));
    }

    @Test
    void inventarioPiezas_registraUsuarioAutenticadoEnAuditoria() throws Exception {
        String sku = "AUD-INV-" + UUID.randomUUID().toString().substring(0, 6);

        PiezaResponse creada = ejecutarConUsuario(adminUsername, () ->
                piezaService.crear(new PiezaRequest(
                        sku,
                        "Filtro Aceite Test",
                        TipoPieza.Repuesto,
                        "GENERAL",
                        null,
                        new BigDecimal("40000.00"),
                        5,
                        2,
                        30
                ))
        );
        assertEquals(adminId, obtenerUltimoUsuarioAuditoria("pieza", creada.id(), "INSERT"));

        ejecutarConUsuario(adminUsername, () ->
                piezaService.actualizar(creada.id(), new PiezaRequest(
                        sku,
                        "Filtro Aceite Premium Test",
                        TipoPieza.Repuesto,
                        "GENERAL",
                        null,
                        new BigDecimal("45000.00"),
                        null,
                        2,
                        30
                ))
        );
        assertEquals(adminId, obtenerUltimoUsuarioAuditoria("pieza", creada.id(), "UPDATE"));

        ejecutarConUsuario(adminUsername, () ->
                piezaService.registrarEntrada(creada.id(), new EntradaStockRequest(4))
        );
        assertEquals(adminId, obtenerUltimoUsuarioAuditoria("pieza", creada.id(), "UPDATE"));
    }

    @Test
    void aislamientoEntreTransacciones_noTransfiereActorEntreUsuariosNiOperacionSistema() throws Exception {
        Long ordenId = insertarOrden(mecId, "EN_PROCESO", new BigDecimal("30000.00"));

        ejecutarConUsuario(adminUsername, () ->
                detalleOrdenService.actualizarManoObra(ordenId, new ActualizarManoObraRequest(new BigDecimal("35000.00")))
        );
        assertEquals(adminId, obtenerUltimoUsuarioAuditoria("orden_trabajo", ordenId, "UPDATE"));

        ejecutarConUsuario(mecUsername, () ->
                detalleOrdenService.actualizarManoObra(ordenId, new ActualizarManoObraRequest(new BigDecimal("45000.00")))
        );
        assertEquals(mecId, obtenerUltimoUsuarioAuditoria("orden_trabajo", ordenId, "UPDATE"));

        SecurityContextHolder.clearContext();
        detalleOrdenService.actualizarManoObra(ordenId, new ActualizarManoObraRequest(new BigDecimal("55000.00")));
        assertNull(obtenerUltimoUsuarioAuditoria("orden_trabajo", ordenId, "UPDATE"),
                "El contexto de usuario anterior no debe filtrarse a transacciones posteriores.");

        assertThrows(AccessDeniedException.class, () ->
                ejecutarConUsuario("usuario_inexistente_qa", () ->
                        detalleOrdenService.actualizarManoObra(ordenId, new ActualizarManoObraRequest(new BigDecimal("60000.00")))
                )
        );
    }

    private Long insertarOrden(Long mecanicoId, String estado, BigDecimal manoObra) {
        return jdbcTemplate.queryForObject(
                """
                INSERT INTO orden_trabajo (
                    vehiculo_id, mecanico_asignado_id, estado, prioridad,
                    tiempo_trabajado_min, cronometro_activo,
                    descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden
                ) VALUES (?, ?, ?, 'MEDIA', 0, false, 'Orden test auditoria PG', true, ?, ?)
                RETURNING id
                """,
                Long.class,
                vehiculoId,
                mecanicoId,
                estado,
                manoObra,
                manoObra
        );
    }

    private Long obtenerUltimoUsuarioAuditoria(String tabla, Long registroId, String accion) {
        String idStr = String.valueOf(registroId);
        return jdbcTemplate.queryForObject(
                """
                SELECT usuario_id
                FROM registro_auditoria
                WHERE tabla_afectada = ?
                  AND accion = ?
                  AND (detalle->>'registro_id' = ? OR detalle->>'detalle_id' = ?)
                ORDER BY id DESC
                LIMIT 1
                """,
                Long.class,
                tabla,
                accion,
                idStr,
                idStr
        );
    }

    private <T> T ejecutarConUsuario(String username, CallableConExcepcion<T> accion) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, null, List.of())
        );
        try {
            return accion.call();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @FunctionalInterface
    private interface CallableConExcepcion<T> {
        T call() throws Exception;
    }
}
