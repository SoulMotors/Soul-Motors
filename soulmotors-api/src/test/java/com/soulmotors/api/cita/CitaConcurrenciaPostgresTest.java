package com.soulmotors.api.cita;

import com.soulmotors.api.cita.dto.ActualizarEstadoCitaRequest;
import com.soulmotors.api.cita.dto.CitaDto;
import com.soulmotors.api.cita.dto.CitaRequest;
import com.soulmotors.api.common.ConflictoException;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CitaConcurrenciaPostgresTest {

    private static EmbeddedPostgres postgres;

    @Autowired
    private CitaService citaService;

    @Autowired
    private CitaRepository citaRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String vendedorUsername;
    private Long clienteId;
    private String clienteNombre;

    @BeforeAll
    static void iniciarPostgresYEsquema() throws Exception {
        postgres = EmbeddedPostgres.builder().start();

        Path scriptPath = Path.of("database/scripts/schema_and_seed.sql");
        if (!Files.exists(scriptPath)) {
            scriptPath = Path.of("soulmotors-api/database/scripts/schema_and_seed.sql");
        }
        assertTrue(Files.exists(scriptPath), "No se encontr\u00f3 schema_and_seed.sql en " + scriptPath.toAbsolutePath());

        String sqlEsquema = Files.readString(scriptPath, StandardCharsets.UTF_8).replace("\r\n", "\n");
        sqlEsquema = quitarBloqueSeedConFuncion(sqlEsquema, "fn_reasignar_pedido_proveedor");

        try (Connection conn = postgres.getPostgresDatabase().getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sqlEsquema);
            stmt.execute("""
                    CREATE UNIQUE INDEX IF NOT EXISTS uq_cita_activa_placa_fecha_hora
                    ON cita (UPPER(placa), fecha, hora)
                    WHERE estado <> 'CANCELADA';
                    """);
        }
    }

    private static String quitarBloqueSeedConFuncion(String sql, String nombreFuncion) {
        Pattern patronDo = Pattern.compile(
                "(?ims)^\\s*DO\\s+\\$\\$.*?\\$\\$(?:\\s+LANGUAGE\\s+plpgsql)?\\s*;"
        );
        Matcher matcher = patronDo.matcher(sql);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String bloque = matcher.group();
            if (bloque.contains(nombreFuncion)) {
                matcher.appendReplacement(sb, "");
            } else {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(bloque));
            }
        }
        matcher.appendTail(sb);
        return sb.toString();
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
        registry.add("app.jwt.secret", () -> "clave-integracion-citas-postgres-2026-32bytes");
        registry.add("app.keepalive.enabled", () -> "false");
    }

    @BeforeEach
    void prepararDatosBase() {
        vendedorUsername = jdbcTemplate.queryForObject(
                "SELECT username FROM usuario WHERE rol IN ('VENDEDOR', 'ADMINISTRADOR') AND activo = true ORDER BY id LIMIT 1",
                String.class
        );
        Map<String, Object> cliente = jdbcTemplate.queryForMap(
                "SELECT id, nombre FROM cliente ORDER BY id LIMIT 1"
        );
        clienteId = ((Number) cliente.get("id")).longValue();
        clienteNombre = (String) cliente.get("nombre");
    }

    @AfterEach
    void limpiarContexto() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void caso1_crearConcurrenteEnPostgres_dosHilosMismaPlacaFechaYHora_soloUnoInsertaYElOtroRecibeConflicto() throws Exception {
        LocalDate fecha = LocalDate.of(2026, 12, 20);
        LocalTime hora = LocalTime.of(10, 0);
        String placa = "PGC12A";

        CitaRequest req = new CitaRequest(
                clienteId,
                null,
                clienteNombre,
                fecha,
                hora,
                "Yamaha MT-03",
                placa,
                null,
                "Prueba concurrencia PG crear"
        );

        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch disparo = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Callable<ResultadoConcurrencia> tarea = () -> {
            autenticarVendedor();
            listos.countDown();
            assertTrue(disparo.await(5, TimeUnit.SECONDS));
            try {
                CitaDto creada = citaService.crear(req);
                return new ResultadoConcurrencia(true, creada.id(), null);
            } catch (ConflictoException ex) {
                return new ResultadoConcurrencia(false, null, ex);
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Future<ResultadoConcurrencia> f1 = pool.submit(tarea);
        Future<ResultadoConcurrencia> f2 = pool.submit(tarea);
        assertTrue(listos.await(5, TimeUnit.SECONDS));
        disparo.countDown();

        ResultadoConcurrencia r1 = f1.get(15, TimeUnit.SECONDS);
        ResultadoConcurrencia r2 = f2.get(15, TimeUnit.SECONDS);
        pool.shutdownNow();

        int exitosos = (r1.exito() ? 1 : 0) + (r2.exito() ? 1 : 0);
        assertEquals(1, exitosos, "Exactamente una transacci\u00f3n debe crear la cita bajo el \u00edndice \u00fanico parcial uq_cita_activa_placa_fecha_hora.");
        assertTrue((!r1.exito() && r1.error() instanceof ConflictoException)
                || (!r2.exito() && r2.error() instanceof ConflictoException));

        assertEquals(1, contarCitasActivasEnSlot(placa, fecha, hora),
                "En PostgreSQL debe existir exactamente una cita activa para ese slot.");
    }

    @Test
    void caso2_crearYActualizarConcurrentesAlMismoHorarioEnPostgres_sinDeadlockYSoloUnaCitaEnSlotDestino() throws Exception {
        LocalDate fecha = LocalDate.of(2026, 12, 21);
        LocalTime horaOriginal = LocalTime.of(8, 30);
        LocalTime horaDestino = LocalTime.of(14, 0);
        String placa = "PGU34B";

        autenticarVendedor();
        CitaDto citaExistente = citaService.crear(new CitaRequest(
                clienteId,
                null,
                clienteNombre,
                fecha,
                horaOriginal,
                "Honda CB 190R",
                placa,
                null,
                "Cita inicial para reprogramar"
        ));
        SecurityContextHolder.clearContext();

        CitaRequest reqReprogramar = new CitaRequest(
                clienteId,
                null,
                clienteNombre,
                fecha,
                horaDestino,
                "Honda CB 190R",
                placa,
                null,
                "Reprogramada concurrentemente"
        );

        CitaRequest reqNuevaEnDestino = new CitaRequest(
                clienteId,
                null,
                clienteNombre,
                fecha,
                horaDestino,
                "Honda CB 190R",
                placa,
                null,
                "Nueva cita compitiendo por el mismo slot"
        );

        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch disparo = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Callable<Boolean> tareaActualizar = () -> {
            autenticarVendedor();
            listos.countDown();
            assertTrue(disparo.await(5, TimeUnit.SECONDS));
            try {
                citaService.actualizar(citaExistente.id(), reqReprogramar);
                return true;
            } catch (ConflictoException ex) {
                return false;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Callable<Boolean> tareaCrear = () -> {
            autenticarVendedor();
            listos.countDown();
            assertTrue(disparo.await(5, TimeUnit.SECONDS));
            try {
                citaService.crear(reqNuevaEnDestino);
                return true;
            } catch (ConflictoException ex) {
                return false;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Future<Boolean> fAct = pool.submit(tareaActualizar);
        Future<Boolean> fCrear = pool.submit(tareaCrear);
        assertTrue(listos.await(5, TimeUnit.SECONDS));
        disparo.countDown();

        boolean ganoActualizar = fAct.get(15, TimeUnit.SECONDS);
        boolean ganoCrear = fCrear.get(15, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertEquals(1, (ganoActualizar ? 1 : 0) + (ganoCrear ? 1 : 0),
                "El \u00edndice \u00fanico parcial uq_cita_activa_placa_fecha_hora debe garantizar solo una cita activa entre crear() y actualizar() sin deadlocks.");

        assertEquals(1, contarCitasActivasEnSlot(placa, fecha, horaDestino),
                "El horario destino debe tener exactamente una cita activa.");
    }

    @Test
    void caso3_dosActualizarConcurrentesAlMismoHorarioEnPostgres_sinDeadlockYSoloUnaCitaEnSlotDestino() throws Exception {
        LocalDate fecha = LocalDate.of(2026, 12, 22);
        LocalTime horaA = LocalTime.of(9, 0);
        LocalTime horaB = LocalTime.of(10, 0);
        LocalTime horaDestino = LocalTime.of(16, 0);
        String placa = "PGD56C";

        autenticarVendedor();
        CitaDto citaA = citaService.crear(new CitaRequest(
                clienteId, null, clienteNombre, fecha, horaA, "Suzuki Gixxer 150", placa, null, "Cita A"
        ));
        CitaDto citaB = citaService.crear(new CitaRequest(
                clienteId, null, clienteNombre, fecha, horaB, "Suzuki Gixxer 150", placa, null, "Cita B"
        ));
        SecurityContextHolder.clearContext();

        CitaRequest reqDestinoA = new CitaRequest(
                clienteId, null, clienteNombre, fecha, horaDestino, "Suzuki Gixxer 150", placa, null, "Mover A a destino"
        );
        CitaRequest reqDestinoB = new CitaRequest(
                clienteId, null, clienteNombre, fecha, horaDestino, "Suzuki Gixxer 150", placa, null, "Mover B a destino"
        );

        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch disparo = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Callable<Boolean> moverA = () -> {
            autenticarVendedor();
            listos.countDown();
            assertTrue(disparo.await(5, TimeUnit.SECONDS));
            try {
                citaService.actualizar(citaA.id(), reqDestinoA);
                return true;
            } catch (ConflictoException ex) {
                return false;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Callable<Boolean> moverB = () -> {
            autenticarVendedor();
            listos.countDown();
            assertTrue(disparo.await(5, TimeUnit.SECONDS));
            try {
                citaService.actualizar(citaB.id(), reqDestinoB);
                return true;
            } catch (ConflictoException ex) {
                return false;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        Future<Boolean> fA = pool.submit(moverA);
        Future<Boolean> fB = pool.submit(moverB);
        assertTrue(listos.await(5, TimeUnit.SECONDS));
        disparo.countDown();

        boolean ganoA = fA.get(15, TimeUnit.SECONDS);
        boolean ganoB = fB.get(15, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertEquals(1, (ganoA ? 1 : 0) + (ganoB ? 1 : 0),
                "Dos actualizar() concurrentes al mismo slot deben serializarse por uq_cita_activa_placa_fecha_hora sin deadlock.");
        assertEquals(1, contarCitasActivasEnSlot(placa, fecha, horaDestino),
                "El horario destino debe tener exactamente una cita activa.");
    }

    @Test
    void caso4_cancelacionYReservarNuevamenteMismoSlotEnPostgres_indiceParcialPermiteNuevaCitaActiva() {
        LocalDate fecha = LocalDate.of(2026, 12, 23);
        LocalTime hora = LocalTime.of(11, 30);
        String placa = "PGX78D";

        autenticarVendedor();
        CitaDto inicial = citaService.crear(new CitaRequest(
                clienteId, null, clienteNombre, fecha, hora, "Kawasaki Z400", placa, null, "Cita inicial"
        ));
        assertEquals(1, contarCitasActivasEnSlot(placa, fecha, hora));

        CitaDto cancelada = citaService.cambiarEstado(
                inicial.id(),
                new ActualizarEstadoCitaRequest("CANCELADA", "Cancelada por cliente")
        );
        assertEquals("CANCELADA", cancelada.estado());
        assertEquals(0, contarCitasActivasEnSlot(placa, fecha, hora));

        CitaDto nuevaReserva = citaService.crear(new CitaRequest(
                clienteId, null, clienteNombre, fecha, hora, "Kawasaki Z400", placa, null, "Nueva reserva tras cancelar"
        ));
        assertNotNull(nuevaReserva.id());
        assertNotEquals(inicial.id(), nuevaReserva.id());
        assertEquals("PROGRAMADA", nuevaReserva.estado());
        assertEquals(1, contarCitasActivasEnSlot(placa, fecha, hora),
                "El \u00edndice \u00fanico parcial uq_cita_activa_placa_fecha_hora debe permitir reservar de nuevo un slot cancelado.");
    }

    @Test
    void caso5_modificarCitaCompletadaEnPostgres_rechazaActualizarYCambiarEstadoPreservandoHistorial() {
        LocalDate fecha = LocalDate.of(2026, 12, 24);
        LocalTime hora = LocalTime.of(15, 0);
        String placa = "PGF90E";

        autenticarVendedor();
        CitaDto cita = citaService.crear(new CitaRequest(
                clienteId, null, clienteNombre, fecha, hora, "Bajaj Pulsar NS200", placa, null, "Cita a completar"
        ));
        citaService.cambiarEstado(cita.id(), new ActualizarEstadoCitaRequest("EN_ATENCION", "En taller"));
        CitaDto completada = citaService.cambiarEstado(cita.id(), new ActualizarEstadoCitaRequest("COMPLETADA", "Finalizada"));
        assertEquals("COMPLETADA", completada.estado());

        CitaRequest reqEditar = new CitaRequest(
                clienteId, null, clienteNombre, fecha, LocalTime.of(17, 0), "Bajaj Pulsar NS200", placa, "PROGRAMADA", "Intento editar completada"
        );
        assertThrows(ConflictoException.class, () -> citaService.actualizar(cita.id(), reqEditar),
                "No debe permitirse editar una cita en estado COMPLETADA.");

        assertThrows(ConflictoException.class,
                () -> citaService.cambiarEstado(cita.id(), new ActualizarEstadoCitaRequest("CANCELADA", "Intento cancelar completada")),
                "No debe permitirse cambiar el estado de una cita COMPLETADA.");

        String estadoEnBd = jdbcTemplate.queryForObject(
                "SELECT estado FROM cita WHERE id = ?",
                String.class,
                cita.id()
        );
        assertEquals("COMPLETADA", estadoEnBd, "La cita debe permanecer en estado COMPLETADA en PostgreSQL.");
    }

    private int contarCitasActivasEnSlot(String placa, LocalDate fecha, LocalTime hora) {
        long countJpa = citaRepository.findAll().stream()
                .filter(c -> c.getPlaca() != null && c.getPlaca().equalsIgnoreCase(placa))
                .filter(c -> fecha.equals(c.getFecha()) && hora.equals(c.getHora()))
                .filter(c -> c.getEstado() != EstadoCita.CANCELADA)
                .count();
        return (int) countJpa;
    }

    private void autenticarVendedor() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        vendedorUsername,
                        "token",
                        List.of(new SimpleGrantedAuthority("ROLE_VENDEDOR"))
                )
        );
    }

    private record ResultadoConcurrencia(boolean exito, Long citaId, Exception error) {
    }
}
