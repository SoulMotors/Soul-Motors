package com.soulmotors.api.trabajador;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.orden.CrearOrdenRequest;
import com.soulmotors.api.orden.OrdenTrabajoDto;
import com.soulmotors.api.orden.OrdenTrabajoService;
import com.soulmotors.api.usuario.Rol;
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
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class TrabajadorConcurrenciaPostgresTest {

    private static EmbeddedPostgres postgres;

    @Autowired
    private TrabajadorService trabajadorService;

    @Autowired
    private OrdenTrabajoService ordenTrabajoService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long admin1Id;
    private String admin1Username;
    private String admin1Correo;
    private String admin1Cedula;

    private Long admin2Id;
    private String admin2Username;
    private String admin2Correo;
    private String admin2Cedula;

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
    void prepararDosAdministradoresActivos() {
        Map<String, Object> adminBase = jdbcTemplate.queryForMap(
                "SELECT id, username, correo, cedula FROM usuario WHERE rol = 'ADMINISTRADOR' ORDER BY id LIMIT 1"
        );
        admin1Id = ((Number) adminBase.get("id")).longValue();
        admin1Username = (String) adminBase.get("username");
        admin1Correo = (String) adminBase.get("correo");
        admin1Cedula = adminBase.get("cedula") != null ? (String) adminBase.get("cedula") : "1000000001";

        jdbcTemplate.update("UPDATE usuario SET activo = false WHERE rol = 'ADMINISTRADOR' AND id <> ?", admin1Id);
        jdbcTemplate.update("UPDATE usuario SET rol = 'ADMINISTRADOR', activo = true, cedula = ? WHERE id = ?",
                admin1Cedula, admin1Id);

        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        admin2Username = "admin_qa_" + sufijo;
        admin2Correo = "admin.qa." + sufijo + "@soulmotors.co";
        admin2Cedula = "99" + sufijo;

        admin2Id = jdbcTemplate.queryForObject(
                """
                INSERT INTO usuario (
                    nombre, correo, username, password, rol, cedula, telefono,
                    horas_laborales_sem, cargo, especialidad, activo
                ) VALUES (?, ?, ?, '$2a$10$hashDePruebaParaIntegracionPG123456789012345678901234',
                          'ADMINISTRADOR', ?, '3001112233', 48, 'Admin QA', NULL, true)
                RETURNING id
                """,
                Long.class,
                "Admin QA " + sufijo,
                admin2Correo,
                admin2Username,
                admin2Cedula
        );

        Integer activos = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM usuario WHERE rol = 'ADMINISTRADOR' AND activo = true",
                Integer.class
        );
        assertEquals(2, activos, "El escenario de prueba debe iniciar exactamente con 2 administradores activos.");
    }

    @AfterEach
    void restaurarEstado() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("UPDATE usuario SET rol = 'ADMINISTRADOR', activo = true WHERE id = ?", admin1Id);
        if (admin2Id != null) {
            jdbcTemplate.update("DELETE FROM usuario WHERE id = ?", admin2Id);
            admin2Id = null;
        }
    }

    @Test
    void desvincular_dosAdministradoresConcurrentemente_garantizaQueSiempreQuedeUnoActivo() throws Exception {
        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch disparar = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Future<ResultadoOperacion> f1 = pool.submit(() -> ejecutarConUsuario(admin1Username, () -> {
                listos.countDown();
                assertTrue(disparar.await(5, TimeUnit.SECONDS));
                trabajadorService.desvincular(admin2Id);
            }));

            Future<ResultadoOperacion> f2 = pool.submit(() -> ejecutarConUsuario(admin2Username, () -> {
                listos.countDown();
                assertTrue(disparar.await(5, TimeUnit.SECONDS));
                trabajadorService.desvincular(admin1Id);
            }));

            assertTrue(listos.await(5, TimeUnit.SECONDS));
            disparar.countDown();

            ResultadoOperacion r1 = f1.get(10, TimeUnit.SECONDS);
            ResultadoOperacion r2 = f2.get(10, TimeUnit.SECONDS);

            int exitosos = (r1.exito() ? 1 : 0) + (r2.exito() ? 1 : 0);
            int fallidos = (!r1.exito() ? 1 : 0) + (!r2.exito() ? 1 : 0);

            assertEquals(1, exitosos, "Exactamente una desvinculaci\u00f3n debe completarse.");
            assertEquals(1, fallidos, "La segunda operaci\u00f3n concurrente debe rechazarse tras el lock.");

            Throwable error = !r1.exito() ? r1.error() : r2.error();
            assertTrue(error instanceof AccessDeniedException || error instanceof ConflictoException,
                    "Error esperado AccessDeniedException o ConflictoException, obtenido: " + error);

            Integer adminsActivos = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM usuario WHERE rol = 'ADMINISTRADOR' AND activo = true",
                    Integer.class
            );
            assertEquals(1, adminsActivos, "Siempre debe permanecer al menos 1 ADMINISTRADOR activo en PostgreSQL.");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void actualizarRol_dosAdministradoresIntentanDegradarseConcurrentemente_garantizaUnoActivo() throws Exception {
        ActualizarTrabajadorRequest degradarAdmin2 = new ActualizarTrabajadorRequest(
                "Admin QA Degradado", admin2Correo, Rol.MECANICO, admin2Cedula,
                "3001112233", 48, "Mec\u00e1nico", "General", null
        );
        ActualizarTrabajadorRequest degradarAdmin1 = new ActualizarTrabajadorRequest(
                "Admin Base Degradado", admin1Correo, Rol.MECANICO, admin1Cedula,
                "3001112233", 48, "Mec\u00e1nico", "General", null
        );

        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch disparar = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Future<ResultadoOperacion> f1 = pool.submit(() -> ejecutarConUsuario(admin1Username, () -> {
                listos.countDown();
                assertTrue(disparar.await(5, TimeUnit.SECONDS));
                trabajadorService.actualizar(admin2Id, degradarAdmin2);
            }));

            Future<ResultadoOperacion> f2 = pool.submit(() -> ejecutarConUsuario(admin2Username, () -> {
                listos.countDown();
                assertTrue(disparar.await(5, TimeUnit.SECONDS));
                trabajadorService.actualizar(admin1Id, degradarAdmin1);
            }));

            assertTrue(listos.await(5, TimeUnit.SECONDS));
            disparar.countDown();

            ResultadoOperacion r1 = f1.get(10, TimeUnit.SECONDS);
            ResultadoOperacion r2 = f2.get(10, TimeUnit.SECONDS);

            assertEquals(1, (r1.exito() ? 1 : 0) + (r2.exito() ? 1 : 0),
                    "Exactamente un cambio de rol debe completarse.");

            Throwable error = !r1.exito() ? r1.error() : r2.error();
            assertTrue(error instanceof AccessDeniedException || error instanceof ConflictoException,
                    "Error esperado AccessDeniedException o ConflictoException, obtenido: " + error);

            Integer adminsActivos = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM usuario WHERE rol = 'ADMINISTRADOR' AND activo = true",
                    Integer.class
            );
            assertEquals(1, adminsActivos, "Siempre debe permanecer 1 ADMINISTRADOR activo tras cambios de rol concurrentes.");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void desvincularYCambioDeRolConcurrentes_serializadosEnLockComun_garantizanUltimoAdminActivo() throws Exception {
        ActualizarTrabajadorRequest autoDegradarAdmin1 = new ActualizarTrabajadorRequest(
                "Admin Base Cambio Rol", admin1Correo, Rol.VENDEDOR, admin1Cedula,
                "3001112233", 48, "Vendedor", null, null
        );

        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch disparar = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Future<ResultadoOperacion> fDesvincular = pool.submit(() -> ejecutarConUsuario(admin1Username, () -> {
                listos.countDown();
                assertTrue(disparar.await(5, TimeUnit.SECONDS));
                trabajadorService.desvincular(admin2Id);
            }));

            Future<ResultadoOperacion> fCambioRol = pool.submit(() -> ejecutarConUsuario(admin1Username, () -> {
                listos.countDown();
                assertTrue(disparar.await(5, TimeUnit.SECONDS));
                trabajadorService.actualizar(admin1Id, autoDegradarAdmin1);
            }));

            assertTrue(listos.await(5, TimeUnit.SECONDS));
            disparar.countDown();

            ResultadoOperacion r1 = fDesvincular.get(10, TimeUnit.SECONDS);
            ResultadoOperacion r2 = fCambioRol.get(10, TimeUnit.SECONDS);

            assertEquals(1, (r1.exito() ? 1 : 0) + (r2.exito() ? 1 : 0),
                    "El bloqueo com\u00fan debe serializar desvincular y cambio de rol impidiendo quedar en 0 admins.");

            Integer adminsActivos = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM usuario WHERE rol = 'ADMINISTRADOR' AND activo = true",
                    Integer.class
            );
            assertEquals(1, adminsActivos, "Nunca debe quedar 0 administradores activos en PostgreSQL.");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void auditoria_crearOrdenEnPostgres_registraUsuarioRealEnRegistroAuditoria() {
        Long vehiculoId = jdbcTemplate.queryForObject("SELECT id FROM vehiculo ORDER BY id LIMIT 1", Long.class);
        Long mecId = jdbcTemplate.queryForObject(
                "SELECT id FROM usuario WHERE rol = 'MECANICO' AND activo = true ORDER BY id LIMIT 1",
                Long.class
        );

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin1Username, null, List.of())
        );

        OrdenTrabajoDto creada = ordenTrabajoService.crear(new CrearOrdenRequest(
                vehiculoId, mecId, null, null, "Prueba auditor\u00eda PG BUG-14",
                new BigDecimal("30000"), "MEDIA", 15000
        ));

        Long usuarioAuditado = jdbcTemplate.queryForObject(
                """
                SELECT usuario_id
                FROM registro_auditoria
                WHERE tabla_afectada = 'orden_trabajo'
                  AND accion = 'INSERT'
                ORDER BY id DESC
                LIMIT 1
                """,
                Long.class
        );

        assertNotNull(creada.id());
        assertEquals(admin1Id, usuarioAuditado,
                "El trigger trg_audit_orden_trabajo debe capturar app.current_user_id del actor autenticado.");
    }

    private ResultadoOperacion ejecutarConUsuario(String username, AccionConExcepcion accion) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, null, List.of())
        );
        try {
            accion.ejecutar();
            return new ResultadoOperacion(true, null);
        } catch (Throwable ex) {
            return new ResultadoOperacion(false, ex);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private record ResultadoOperacion(boolean exito, Throwable error) {}

    @FunctionalInterface
    private interface AccionConExcepcion {
        void ejecutar() throws Exception;
    }
}
