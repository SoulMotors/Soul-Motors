 package com.soulmotors.api.orden;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.tarea.EstadoTarea;
import com.soulmotors.api.tarea.ResultadoTransferenciaDto;
import com.soulmotors.api.tarea.TareaDto;
import com.soulmotors.api.tarea.TareaService;
import com.soulmotors.api.tarea.TransferirTareasRequest;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Date;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class OrdenTrabajoConcurrenciaPostgresTest {

    private static EmbeddedPostgres postgres;

    @Autowired
    private OrdenTrabajoService ordenTrabajoService;

    @Autowired
    private TareaService tareaService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Long adminId;
    private String adminUsername;
    private Long mec1Id;
    private String mec1Username;
    private Long mec2Id;
    private Long vehiculoId;

    @BeforeAll
    static void iniciarPostgresYEsquema() throws Exception {
        postgres = EmbeddedPostgres.builder().start();

        Path scriptPath = Path.of("database/scripts/schema_and_seed.sql");
        if (!Files.exists(scriptPath)) {
            scriptPath = Path.of("soulmotors-api/database/scripts/schema_and_seed.sql");
        }
        assertTrue(Files.exists(scriptPath), "No se encontró schema_and_seed.sql en " + scriptPath.toAbsolutePath());

        String sqlCompleto = Files.readString(scriptPath, StandardCharsets.UTF_8).replace("\r\n", "\n");
        int idxBegin = sqlCompleto.indexOf("\nBEGIN;");
        int idxSeedOperativo = idxBegin > 0 ? sqlCompleto.indexOf("\nDO $$", idxBegin) : -1;
        assertTrue(idxSeedOperativo > 0, "No se encontró el bloque DO $$ del seed operativo en schema_and_seed.sql");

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
    void prepararDatosBase() {
        String jdbcUrl = postgres.getJdbcUrl("postgres", "postgres");
        assertTrue(jdbcUrl.contains("localhost") || jdbcUrl.contains("127.0.0.1"),
                "Las pruebas de integración deben ejecutarse solo contra PostgreSQL local embebido.");

        Map<String, Object> admin = jdbcTemplate.queryForMap(
                "SELECT id, username FROM usuario WHERE rol = 'ADMINISTRADOR' AND activo = true ORDER BY id LIMIT 1"
        );
        adminId = ((Number) admin.get("id")).longValue();
        adminUsername = (String) admin.get("username");

        var mecanicos = jdbcTemplate.queryForList(
                "SELECT id, username FROM usuario WHERE rol = 'MECANICO' AND activo = true ORDER BY id LIMIT 2"
        );
        assertTrue(mecanicos.size() >= 2, "Se requieren al menos 2 mecánicos activos en el seed.");
        mec1Id = ((Number) mecanicos.get(0).get("id")).longValue();
        mec1Username = (String) mecanicos.get(0).get("username");
        mec2Id = ((Number) mecanicos.get(1).get("id")).longValue();

        vehiculoId = jdbcTemplate.queryForObject("SELECT id FROM vehiculo ORDER BY id LIMIT 1", Long.class);

        // Garantizar estado limpio de cronómetros para los mecánicos bajo prueba
        jdbcTemplate.update(
                "UPDATE orden_trabajo SET cronometro_activo = false, cronometro_inicio_at = NULL WHERE mecanico_asignado_id IN (?, ?)",
                mec1Id, mec2Id
        );
    }

    @AfterEach
    void limpiarContextoSeguridad() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void gestionarCronometro_inicioConcurrenteEnDosOrdenesDelMismoMecanico_soloUnaQuedaActivaEnPostgres() throws Exception {
        Long ordenA = insertarOrden(mec1Id, "EN_PROCESO", 0, false, null);
        Long ordenB = insertarOrden(mec1Id, "EN_PROCESO", 0, false, null);

        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch disparar = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Future<OrdenTecnicoDto> f1 = pool.submit(() -> ejecutarConUsuario(mec1Username, () -> {
                listos.countDown();
                assertTrue(disparar.await(5, TimeUnit.SECONDS));
                return ordenTrabajoService.gestionarCronometro(ordenA, new CronometroRequest("INICIAR"));
            }));

            Future<OrdenTecnicoDto> f2 = pool.submit(() -> ejecutarConUsuario(mec1Username, () -> {
                listos.countDown();
                assertTrue(disparar.await(5, TimeUnit.SECONDS));
                return ordenTrabajoService.gestionarCronometro(ordenB, new CronometroRequest("INICIAR"));
            }));

            assertTrue(listos.await(5, TimeUnit.SECONDS));
            disparar.countDown();

            OrdenTecnicoDto r1 = f1.get(10, TimeUnit.SECONDS);
            OrdenTecnicoDto r2 = f2.get(10, TimeUnit.SECONDS);
            assertNotNull(r1);
            assertNotNull(r2);

            Integer activas = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM orden_trabajo WHERE mecanico_asignado_id = ? AND cronometro_activo = true",
                    Integer.class,
                    mec1Id
            );
            assertEquals(1, activas, "El advisory lock por mecánico debe garantizar como máximo 1 cronómetro activo.");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void gestionarCronometro_reasignacionConcurrenteConLockNuevoContendido_lanzaConflictoSinDeadlock() throws Exception {
        Long ordenId = insertarOrden(mec1Id, "EN_PROCESO", 0, false, null);

        CountDownLatch filaBloqueadaYReasignada = new CountDownLatch(1);
        CountDownLatch lockMec2Tomado = new CountDownLatch(1);
        CountDownLatch liberarReasignacion = new CountDownLatch(1);
        CountDownLatch liberarLockMec2 = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            // T1: bloquea la fila de la orden y la reasigna de mec1 -> mec2 (mantiene TX abierta)
            Future<?> txReasignacion = pool.submit(() -> nuevaTransaccion().executeWithoutResult(status -> {
                jdbcTemplate.queryForObject("SELECT id FROM orden_trabajo WHERE id = ? FOR UPDATE", Long.class, ordenId);
                jdbcTemplate.update("UPDATE orden_trabajo SET mecanico_asignado_id = ? WHERE id = ?", mec2Id, ordenId);
                filaBloqueadaYReasignada.countDown();
                esperar(liberarReasignacion);
            }));

            // T3: mantiene ocupado el advisory lock del mec2 (simula otra operación de cronómetro sobre mec2)
            Future<?> txLockMec2 = pool.submit(() -> nuevaTransaccion().executeWithoutResult(status -> {
                jdbcTemplate.queryForObject(
                        "SELECT 1 FROM (SELECT pg_advisory_xact_lock(?)) AS l",
                        Integer.class,
                        OrdenTrabajoService.LOCK_CRONOMETRO_NAMESPACE + mec2Id
                );
                lockMec2Tomado.countDown();
                esperar(liberarLockMec2);
            }));

            assertTrue(filaBloqueadaYReasignada.await(5, TimeUnit.SECONDS));
            assertTrue(lockMec2Tomado.await(5, TimeUnit.SECONDS));

            // T2: inicia cronómetro como ADMIN -> lee mec1 (aún committed), toma advisory lock de mec1, y se bloquea en FOR UPDATE
            Future<Throwable> txCronometro = pool.submit(() -> ejecutarConUsuario(adminUsername, () -> {
                try {
                    ordenTrabajoService.gestionarCronometro(ordenId, new CronometroRequest("INICIAR"));
                    return null;
                } catch (Throwable ex) {
                    return ex;
                }
            }));

            // Dar tiempo breve para que T2 tome el advisory lock de mec1 y quede esperando en FOR UPDATE
            Thread.sleep(300);

            // Confirmar la reasignación en T1 -> T2 despierta, detecta cambio a mec2, intenta try_lock(mec2)=false y falla con 409
            liberarReasignacion.countDown();
            txReasignacion.get(10, TimeUnit.SECONDS);

            Throwable error = txCronometro.get(10, TimeUnit.SECONDS);
            assertNotNull(error, "Debe rechazar con ConflictoException cuando la orden se reasignó y el lock del nuevo mecánico está contendido.");
            assertInstanceOf(ConflictoException.class, error);
            assertTrue(error.getMessage().contains("reasignada concurrentemente"));

            Boolean activo = jdbcTemplate.queryForObject(
                    "SELECT cronometro_activo FROM orden_trabajo WHERE id = ?",
                    Boolean.class,
                    ordenId
            );
            assertEquals(Boolean.FALSE, activo);
        } finally {
            liberarReasignacion.countDown();
            liberarLockMec2.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void gestionarCronometro_reasignacionConcurrenteConLockNuevoLibre_pausaOtraOrdenDelNuevoMecanico() throws Exception {
        Long ordenObjetivo = insertarOrden(mec1Id, "EN_PROCESO", 0, false, null);
        Long otraActivaMec2 = insertarOrden(
                mec2Id, "EN_PROCESO", 7, true, LocalDateTime.now(ZoneOffset.UTC).minusMinutes(8)
        );

        CountDownLatch filaBloqueadaYReasignada = new CountDownLatch(1);
        CountDownLatch liberarReasignacion = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // T1: bloquea la orden y la reasigna a mec2 mientras T2 intenta iniciar su cronómetro
            Future<?> txReasignacion = pool.submit(() -> nuevaTransaccion().executeWithoutResult(status -> {
                jdbcTemplate.queryForObject("SELECT id FROM orden_trabajo WHERE id = ? FOR UPDATE", Long.class, ordenObjetivo);
                jdbcTemplate.update("UPDATE orden_trabajo SET mecanico_asignado_id = ? WHERE id = ?", mec2Id, ordenObjetivo);
                filaBloqueadaYReasignada.countDown();
                esperar(liberarReasignacion);
            }));

            assertTrue(filaBloqueadaYReasignada.await(5, TimeUnit.SECONDS));

            Future<OrdenTecnicoDto> txCronometro = pool.submit(() -> ejecutarConUsuario(adminUsername, () ->
                    ordenTrabajoService.gestionarCronometro(ordenObjetivo, new CronometroRequest("INICIAR"))
            ));

            Thread.sleep(300);
            liberarReasignacion.countDown();

            txReasignacion.get(10, TimeUnit.SECONDS);
            OrdenTecnicoDto resultado = txCronometro.get(10, TimeUnit.SECONDS);

            assertEquals(Boolean.TRUE, resultado.cronometroActivo());
            assertEquals(mec2Id, resultado.mecanicoAsignadoId());

            Map<String, Object> estadoOtra = jdbcTemplate.queryForMap(
                    "SELECT cronometro_activo, cronometro_inicio_at, tiempo_trabajado_min FROM orden_trabajo WHERE id = ?",
                    otraActivaMec2
            );
            assertEquals(Boolean.FALSE, estadoOtra.get("cronometro_activo"),
                    "Debe pausar el cronómetro previo del nuevo mecánico tras revalidar titularidad.");
            assertNull(estadoOtra.get("cronometro_inicio_at"));
            assertTrue(((Number) estadoOtra.get("tiempo_trabajado_min")).intValue() >= 15);
        } finally {
            liberarReasignacion.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void transferirPorInasistencia_esperaAdvisoryLockDetieneCronometroYReasignaEnPostgres() throws Exception {
        Long ordenConCronometro = insertarOrden(
                mec1Id, "EN_PROCESO", 5, true, LocalDateTime.now(ZoneOffset.UTC).minusMinutes(15)
        );

        CountDownLatch lockMec1Adquirido = new CountDownLatch(1);
        CountDownLatch liberarLockMec1 = new CountDownLatch(1);
        CountDownLatch transferenciaFinalizada = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // T1: retiene el advisory lock de mec1 para probar que transferirPorInasistencia realmente se serializa en PostgreSQL
            Future<?> txHoldLock = pool.submit(() -> nuevaTransaccion().executeWithoutResult(status -> {
                jdbcTemplate.queryForObject(
                        "SELECT 1 FROM (SELECT pg_advisory_xact_lock(?)) AS l",
                        Integer.class,
                        OrdenTrabajoService.LOCK_CRONOMETRO_NAMESPACE + mec1Id
                );
                lockMec1Adquirido.countDown();
                esperar(liberarLockMec1);
            }));

            assertTrue(lockMec1Adquirido.await(5, TimeUnit.SECONDS));

            Future<ResultadoTransferenciaDto> txTransferencia = pool.submit(() -> ejecutarConUsuario(adminUsername, () -> {
                ResultadoTransferenciaDto dto = tareaService.transferirPorInasistencia(
                        new TransferirTareasRequest(mec1Id, LocalDate.now(), true)
                );
                transferenciaFinalizada.countDown();
                return dto;
            }));

            // Mientras T1 retiene el advisory lock, la transferencia debe permanecer bloqueada esperando
            assertFalse(transferenciaFinalizada.await(400, TimeUnit.MILLISECONDS),
                    "transferirPorInasistencia debe bloquearse esperando el advisory lock del mecánico ausente.");

            liberarLockMec1.countDown();
            txHoldLock.get(10, TimeUnit.SECONDS);

            ResultadoTransferenciaDto resultado = txTransferencia.get(10, TimeUnit.SECONDS);
            assertEquals(mec1Id, resultado.empleadoAusenteId());
            assertNotEquals(mec1Id, resultado.empleadoReceptorId());
            assertTrue(resultado.ordenesTransferidas() >= 1);

            Map<String, Object> ordenActualizada = jdbcTemplate.queryForMap(
                    "SELECT mecanico_asignado_id, cronometro_activo, cronometro_inicio_at, tiempo_trabajado_min FROM orden_trabajo WHERE id = ?",
                    ordenConCronometro
            );
            assertEquals(resultado.empleadoReceptorId(), ((Number) ordenActualizada.get("mecanico_asignado_id")).longValue());
            assertEquals(Boolean.FALSE, ordenActualizada.get("cronometro_activo"));
            assertNull(ordenActualizada.get("cronometro_inicio_at"));
            assertTrue(((Number) ordenActualizada.get("tiempo_trabajado_min")).intValue() >= 20,
                    "Debe acumular 5 min previos + al menos 15 min transcurridos al detener el cronómetro.");
        } finally {
            liberarLockMec1.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void transferirPorInasistencia_tareaCompletadaConcurrentemente_noRevierteEstadoNiLaTransfiereEnPostgres() throws Exception {
        LocalDate fechaAislada = LocalDate.of(2099, 5, 10);
        Long tareaCompletandose = insertarTarea(mec1Id, "EN_PROCESO", fechaAislada, "Tarea completándose en paralelo");
        Long tareaPendiente = insertarTarea(mec1Id, "PENDIENTE", fechaAislada, "Tarea pendiente transferible");

        CountDownLatch filaBloqueadaYCompletada = new CountDownLatch(1);
        CountDownLatch liberarCompletado = new CountDownLatch(1);
        CountDownLatch transferenciaFinalizada = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // T1: bloquea la tarea y la pasa a COMPLETADA (mantiene TX abierta hasta que T2 quede esperando el lock)
            Future<?> txCompletar = pool.submit(() -> nuevaTransaccion().executeWithoutResult(status -> {
                jdbcTemplate.queryForObject("SELECT id FROM tarea WHERE id = ? FOR UPDATE", Long.class, tareaCompletandose);
                jdbcTemplate.update("UPDATE tarea SET estado = 'COMPLETADA' WHERE id = ?", tareaCompletandose);
                filaBloqueadaYCompletada.countDown();
                esperar(liberarCompletado);
            }));

            assertTrue(filaBloqueadaYCompletada.await(5, TimeUnit.SECONDS));

            // T2: transferencia por inasistencia debe esperar el FOR UPDATE y luego excluir la tarea ya COMPLETADA
            Future<ResultadoTransferenciaDto> txTransferencia = pool.submit(() -> ejecutarConUsuario(adminUsername, () -> {
                ResultadoTransferenciaDto dto = tareaService.transferirPorInasistencia(
                        new TransferirTareasRequest(mec1Id, fechaAislada, false)
                );
                transferenciaFinalizada.countDown();
                return dto;
            }));

            assertFalse(transferenciaFinalizada.await(400, TimeUnit.MILLISECONDS),
                    "transferirPorInasistencia debe bloquearse esperando el FOR UPDATE sobre la tarea en actualización.");

            liberarCompletado.countDown();
            txCompletar.get(10, TimeUnit.SECONDS);

            ResultadoTransferenciaDto resultado = txTransferencia.get(10, TimeUnit.SECONDS);
            assertEquals(1, resultado.tareasTransferidas(), "Solo debe transferir la tarea que siguió activa.");
            assertEquals(tareaPendiente, resultado.detalleTareas().get(0).id());

            Map<String, Object> rowCompletada = jdbcTemplate.queryForMap(
                    "SELECT estado, asignado_a_id, reasignado_de_id FROM tarea WHERE id = ?",
                    tareaCompletandose
            );
            assertEquals("COMPLETADA", rowCompletada.get("estado"),
                    "No debe revertir el estado COMPLETADA de la tarea finalizada concurrentemente.");
            assertEquals(mec1Id, ((Number) rowCompletada.get("asignado_a_id")).longValue());
            assertNull(rowCompletada.get("reasignado_de_id"));

            Map<String, Object> rowPendiente = jdbcTemplate.queryForMap(
                    "SELECT estado, asignado_a_id, reasignado_de_id FROM tarea WHERE id = ?",
                    tareaPendiente
            );
            assertEquals("PENDIENTE", rowPendiente.get("estado"));
            assertEquals(resultado.empleadoReceptorId(), ((Number) rowPendiente.get("asignado_a_id")).longValue());
            assertEquals(mec1Id, ((Number) rowPendiente.get("reasignado_de_id")).longValue());
        } finally {
            liberarCompletado.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void avanzarEstadoTarea_transferidaConcurrentementePorInasistencia_rechazaTitularAnteriorEnPostgres() throws Exception {
        LocalDate fechaAislada = LocalDate.of(2099, 5, 11);
        Long tareaId = insertarTarea(mec1Id, "PENDIENTE", fechaAislada, "Tarea transferida en paralelo");

        CountDownLatch filaBloqueadaYTransferida = new CountDownLatch(1);
        CountDownLatch liberarTransferencia = new CountDownLatch(1);
        CountDownLatch avanceFinalizado = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // T1: bloquea la tarea y la reasigna de mec1 -> mec2 (mantiene TX abierta)
            Future<?> txReasignar = pool.submit(() -> nuevaTransaccion().executeWithoutResult(status -> {
                jdbcTemplate.queryForObject("SELECT id FROM tarea WHERE id = ? FOR UPDATE", Long.class, tareaId);
                jdbcTemplate.update(
                        "UPDATE tarea SET asignado_a_id = ?, reasignado_de_id = ? WHERE id = ?",
                        mec2Id, mec1Id, tareaId
                );
                filaBloqueadaYTransferida.countDown();
                esperar(liberarTransferencia);
            }));

            assertTrue(filaBloqueadaYTransferida.await(5, TimeUnit.SECONDS));

            // T2: mec1 intenta avanzar la tarea -> debe bloquearse en FOR UPDATE, ver el nuevo titular y lanzar AccessDeniedException
            Future<Throwable> txAvanzar = pool.submit(() -> ejecutarConUsuario(mec1Username, () -> {
                try {
                    tareaService.avanzarEstado(tareaId);
                    return null;
                } catch (Throwable ex) {
                    return ex;
                } finally {
                    avanceFinalizado.countDown();
                }
            }));

            assertFalse(avanceFinalizado.await(400, TimeUnit.MILLISECONDS),
                    "avanzarEstado debe bloquearse esperando el FOR UPDATE de la transferencia.");

            liberarTransferencia.countDown();
            txReasignar.get(10, TimeUnit.SECONDS);

            Throwable error = txAvanzar.get(10, TimeUnit.SECONDS);
            assertNotNull(error, "El mecánico ausente debe ser rechazado tras transferirse la tarea.");
            assertInstanceOf(AccessDeniedException.class, error);

            Map<String, Object> row = jdbcTemplate.queryForMap(
                    "SELECT estado, asignado_a_id, reasignado_de_id FROM tarea WHERE id = ?",
                    tareaId
            );
            assertEquals("PENDIENTE", row.get("estado"));
            assertEquals(mec2Id, ((Number) row.get("asignado_a_id")).longValue(),
                    "No debe revertir la reasignación al mecánico receptor.");
            assertEquals(mec1Id, ((Number) row.get("reasignado_de_id")).longValue());
        } finally {
            liberarTransferencia.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void transferirPorInasistencia_yAvanzarEstadoEnParalelo_mantienenConsistenciaTotalEnPostgres() throws Exception {
        LocalDate fechaAislada = LocalDate.of(2099, 5, 12);
        Long tareaId = insertarTarea(mec1Id, "EN_PROCESO", fechaAislada, "Carrera paralela real");

        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch disparar = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Future<Object> fAvanzar = pool.submit(() -> ejecutarConUsuario(mec1Username, () -> {
                listos.countDown();
                assertTrue(disparar.await(5, TimeUnit.SECONDS));
                try {
                    return tareaService.avanzarEstado(tareaId);
                } catch (Throwable ex) {
                    return ex;
                }
            }));

            Future<Object> fTransferir = pool.submit(() -> ejecutarConUsuario(adminUsername, () -> {
                listos.countDown();
                assertTrue(disparar.await(5, TimeUnit.SECONDS));
                try {
                    return tareaService.transferirPorInasistencia(
                            new TransferirTareasRequest(mec1Id, fechaAislada, false)
                    );
                } catch (Throwable ex) {
                    return ex;
                }
            }));

            assertTrue(listos.await(5, TimeUnit.SECONDS));
            disparar.countDown();

            Object resAvanzar = fAvanzar.get(10, TimeUnit.SECONDS);
            Object resTransferir = fTransferir.get(10, TimeUnit.SECONDS);

            Map<String, Object> row = jdbcTemplate.queryForMap(
                    "SELECT estado, asignado_a_id, reasignado_de_id FROM tarea WHERE id = ?",
                    tareaId
            );

            if (resAvanzar instanceof TareaDto dto) {
                assertEquals(EstadoTarea.COMPLETADA, dto.estado());
                assertInstanceOf(ConflictoException.class, resTransferir,
                        "Si avanzarEstado completó primero, transferirPorInasistencia no debe encontrar tareas activas.");
                assertEquals("COMPLETADA", row.get("estado"));
                assertEquals(mec1Id, ((Number) row.get("asignado_a_id")).longValue());
                assertNull(row.get("reasignado_de_id"));
            } else {
                assertInstanceOf(AccessDeniedException.class, resAvanzar,
                        "Si transferirPorInasistencia reasignó primero, avanzarEstado del mecánico ausente debe ser rechazado.");
                assertInstanceOf(ResultadoTransferenciaDto.class, resTransferir);
                ResultadoTransferenciaDto dto = (ResultadoTransferenciaDto) resTransferir;
                assertEquals(1, dto.tareasTransferidas());
                assertEquals("EN_PROCESO", row.get("estado"));
                assertEquals(dto.empleadoReceptorId(), ((Number) row.get("asignado_a_id")).longValue());
                assertEquals(mec1Id, ((Number) row.get("reasignado_de_id")).longValue());
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private Long insertarOrden(Long mecanicoId, String estado, int tiempoMin, boolean activo, LocalDateTime inicioUtc) {
        return jdbcTemplate.queryForObject(
                """
                INSERT INTO orden_trabajo (
                    vehiculo_id, mecanico_asignado_id, estado, prioridad,
                    tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at,
                    descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden
                ) VALUES (?, ?, ?, 'MEDIA', ?, ?, ?, 'Orden test concurrencia PG', true, 0, 0)
                RETURNING id
                """,
                Long.class,
                vehiculoId,
                mecanicoId,
                estado,
                tiempoMin,
                activo,
                inicioUtc != null ? Timestamp.valueOf(inicioUtc) : null
        );
    }

    private Long insertarTarea(Long mecanicoId, String estado, LocalDate fechaProgramada, String titulo) {
        return jdbcTemplate.queryForObject(
                """
                INSERT INTO tarea (
                    asignado_a_id, creado_por_id, titulo, descripcion,
                    prioridad, estado, fecha_programada, creado_at, actualizado_at
                ) VALUES (?, ?, ?, 'Tarea test concurrencia PG', 'MEDIA', ?, ?, NOW(), NOW())
                RETURNING id
                """,
                Long.class,
                mecanicoId,
                adminId,
                titulo,
                estado,
                Date.valueOf(fechaProgramada)
        );
    }

    private TransactionTemplate nuevaTransaccion() {
        TransactionTemplate tt = new TransactionTemplate(transactionManager);
        tt.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return tt;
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

    private void esperar(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS), "Timeout esperando coordinación de hilos en test.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            fail("Hilo interrumpido durante test de concurrencia.");
        }
    }

    @FunctionalInterface
    private interface CallableConExcepcion<T> {
        T call() throws Exception;
    }
}