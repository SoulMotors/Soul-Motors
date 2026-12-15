package com.soulmotors.api;

import com.soulmotors.api.cita.CitaService;
import com.soulmotors.api.cita.dto.CitaDto;
import com.soulmotors.api.cita.dto.CitaRequest;
import com.soulmotors.api.common.BusinessException;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.inventario.dto.EntradaStockRequest;
import com.soulmotors.api.inventario.dto.PiezaResponse;
import com.soulmotors.api.inventario.model.Pieza;
import com.soulmotors.api.inventario.model.TipoPieza;
import com.soulmotors.api.inventario.repository.PiezaRepository;
import com.soulmotors.api.inventario.service.PiezaService;
import com.soulmotors.api.orden.CronometroRequest;
import com.soulmotors.api.orden.OrdenTecnicoDto;
import com.soulmotors.api.orden.OrdenTrabajoDto;
import com.soulmotors.api.orden.OrdenTrabajoService;
import com.soulmotors.api.tarea.ResultadoTransferenciaDto;
import com.soulmotors.api.tarea.TareaService;
import com.soulmotors.api.tarea.TransferirTareasRequest;
import com.soulmotors.api.venta.CajaFinanzasService;
import com.soulmotors.api.venta.PagarOrdenRequest;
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
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CierrePoIntegracionPostgresTest {

    private static EmbeddedPostgres postgres;

    @Autowired
    private OrdenTrabajoService ordenTrabajoService;

    @Autowired
    private TareaService tareaService;

    @Autowired
    private PiezaService piezaService;

    @Autowired
    private PiezaRepository piezaRepository;

    @Autowired
    private CajaFinanzasService cajaFinanzasService;

    @Autowired
    private CitaService citaService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String adminUsername;
    private Long mec1Id;
    private String mec1Username;
    private Long mec2Id;
    private Long vehiculoId;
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

        String sqlCompleto = Files.readString(scriptPath, StandardCharsets.UTF_8).replace("\r\n", "\n");
        int idxBegin = sqlCompleto.indexOf("\nBEGIN;");
        int idxSeedOperativo = idxBegin > 0 ? sqlCompleto.indexOf("\nDO $$", idxBegin) : -1;
        assertTrue(idxSeedOperativo > 0, "No se encontr\u00f3 el bloque DO $$ en schema_and_seed.sql");

        String sqlEsquemaYCatalogos = sqlCompleto.substring(0, idxSeedOperativo) + "\nCOMMIT;\n";
        try (Connection conn = postgres.getPostgresDatabase().getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sqlEsquemaYCatalogos);
            stmt.execute("""
                    CREATE UNIQUE INDEX IF NOT EXISTS uq_cita_activa_placa_fecha_hora
                    ON cita (UPPER(placa), fecha, hora)
                    WHERE estado <> 'CANCELADA';
                    """);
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
        registry.add("app.jwt.secret", () -> "clave-integracion-cierre-po-soulmotors-2026-32bytes");
        registry.add("app.keepalive.enabled", () -> "false");
    }

    @BeforeEach
    void prepararDatosBase() {
        adminUsername = jdbcTemplate.queryForObject(
                "SELECT username FROM usuario WHERE rol = 'ADMINISTRADOR' AND activo = true ORDER BY id LIMIT 1",
                String.class
        );
        var mecanicos = jdbcTemplate.queryForList(
                "SELECT id, username FROM usuario WHERE rol = 'MECANICO' AND activo = true ORDER BY id LIMIT 2"
        );
        mec1Id = ((Number) mecanicos.get(0).get("id")).longValue();
        mec1Username = (String) mecanicos.get(0).get("username");
        mec2Id = ((Number) mecanicos.get(1).get("id")).longValue();

        vehiculoId = jdbcTemplate.queryForObject("SELECT id FROM vehiculo ORDER BY id LIMIT 1", Long.class);
        Map<String, Object> cliente = jdbcTemplate.queryForMap("SELECT id, nombre FROM cliente ORDER BY id LIMIT 1");
        clienteId = ((Number) cliente.get("id")).longValue();
        clienteNombre = (String) cliente.get("nombre");

        jdbcTemplate.update(
                "UPDATE orden_trabajo SET cronometro_activo = false, cronometro_inicio_at = NULL WHERE mecanico_asignado_id IN (?, ?)",
                mec1Id, mec2Id
        );
    }

    @AfterEach
    void limpiarContexto() {
        SecurityContextHolder.clearContext();
    }

    // ==================== P1 — CRONOMETRO EN SEGUNDOS ====================

    @Test
    void p1_cronometro_acumulaMultiplesSesionesMenoresA60SegYConservaEnPausasYDtos() throws Exception {
        // Sesion 1: 35 segundos (< 60s)
        Long ordenId = insertarOrden(mec1Id, "EN_PROCESO", 0, 0, false, null);
        ejecutarConUsuario(mec1Username, () -> ordenTrabajoService.gestionarCronometro(ordenId, new CronometroRequest("INICIAR")));
        jdbcTemplate.update("UPDATE orden_trabajo SET cronometro_inicio_at = cronometro_inicio_at - INTERVAL '35 seconds' WHERE id = ?", ordenId);

        OrdenTecnicoDto trasPausa1 = ejecutarConUsuario(mec1Username, () ->
                ordenTrabajoService.gestionarCronometro(ordenId, new CronometroRequest("PAUSAR"))
        );
        assertEquals(Boolean.FALSE, trasPausa1.cronometroActivo());
        assertTrue(trasPausa1.tiempoTrabajadoSeg() >= 35 && trasPausa1.tiempoTrabajadoSeg() < 60,
                "Debe conservar los ~35 segundos reales sin perderlos al pausar.");
        assertEquals(0, trasPausa1.tiempoTrabajadoMin(), "Con < 60s, tiempoTrabajadoMin debe seguir en 0.");

        // Sesion 2: otros 40 segundos (< 60s) -> total >= 75s (>= 1 min)
        ejecutarConUsuario(mec1Username, () -> ordenTrabajoService.gestionarCronometro(ordenId, new CronometroRequest("INICIAR")));
        jdbcTemplate.update("UPDATE orden_trabajo SET cronometro_inicio_at = cronometro_inicio_at - INTERVAL '40 seconds' WHERE id = ?", ordenId);

        OrdenTecnicoDto trasPausa2 = ejecutarConUsuario(mec1Username, () ->
                ordenTrabajoService.gestionarCronometro(ordenId, new CronometroRequest("PAUSAR"))
        );
        assertTrue(trasPausa2.tiempoTrabajadoSeg() >= 75,
                "Debe acumular 35s + 40s >= 75s reales entre multiples sesiones menores a 60s.");
        assertEquals(trasPausa2.tiempoTrabajadoSeg() / 60, trasPausa2.tiempoTrabajadoMin(),
                "tiempoTrabajadoMin debe mantenerse compatible con tiempoTrabajadoSeg / 60.");

        // Verificar persistencia en PostgreSQL y exposicion en OrdenTrabajoDto
        Map<String, Object> filaBd = jdbcTemplate.queryForMap(
                "SELECT tiempo_trabajado_seg, tiempo_trabajado_min FROM orden_trabajo WHERE id = ?",
                ordenId
        );
        assertEquals(trasPausa2.tiempoTrabajadoSeg(), ((Number) filaBd.get("tiempo_trabajado_seg")).intValue());
        assertEquals(trasPausa2.tiempoTrabajadoMin(), ((Number) filaBd.get("tiempo_trabajado_min")).intValue());

        OrdenTrabajoDto dtoGeneral = ejecutarConUsuario(adminUsername, () -> ordenTrabajoService.obtenerPorId(ordenId));
        assertEquals(trasPausa2.tiempoTrabajadoSeg(), dtoGeneral.tiempoTrabajadoSeg());
        assertEquals(trasPausa2.tiempoTrabajadoMin(), dtoGeneral.tiempoTrabajadoMin());
    }

    @Test
    void p1_cronometro_conservaSegundosEnReasignacionYTransferenciaPorInasistencia() throws Exception {
        // 1. Reasignacion de mecanico con 45s previos + 25s activos -> >= 70s
        Long ordenReasignada = insertarOrden(mec1Id, "EN_PROCESO", 0, 45, true, LocalDateTime.now(ZoneOffset.UTC).minusSeconds(25));
        OrdenTrabajoDto dtoReasignada = ejecutarConUsuario(adminUsername, () ->
                ordenTrabajoService.reasignarMecanico(ordenReasignada, mec2Id)
        );
        assertEquals(mec2Id, dtoReasignada.mecanicoAsignadoId());
        assertEquals(Boolean.FALSE, dtoReasignada.cronometroActivo());
        assertTrue(dtoReasignada.tiempoTrabajadoSeg() >= 70, "Debe conservar 45s + 25s al reasignar mecanico.");
        assertEquals(dtoReasignada.tiempoTrabajadoSeg() / 60, dtoReasignada.tiempoTrabajadoMin());

        // 2. Transferencia por inasistencia con 50s previos + 20s activos -> >= 70s
        Long ordenTransferida = insertarOrden(mec1Id, "EN_PROCESO", 0, 50, true, LocalDateTime.now(ZoneOffset.UTC).minusSeconds(20));
        ResultadoTransferenciaDto resTransfer = ejecutarConUsuario(adminUsername, () ->
                tareaService.transferirPorInasistencia(new TransferirTareasRequest(mec1Id, LocalDate.now(), true))
        );
        assertTrue(resTransfer.ordenesTransferidas() >= 1);

        Map<String, Object> filaTransferida = jdbcTemplate.queryForMap(
                "SELECT cronometro_activo, tiempo_trabajado_seg, tiempo_trabajado_min FROM orden_trabajo WHERE id = ?",
                ordenTransferida
        );
        assertEquals(Boolean.FALSE, filaTransferida.get("cronometro_activo"));
        int segFinal = ((Number) filaTransferida.get("tiempo_trabajado_seg")).intValue();
        int minFinal = ((Number) filaTransferida.get("tiempo_trabajado_min")).intValue();
        assertTrue(segFinal >= 70, "Debe conservar 50s + 20s al transferir por inasistencia.");
        assertEquals(segFinal / 60, minFinal);
    }

    // ==================== P1 — SALIDAS DE INVENTARIO ====================

    @Test
    void p1_inventario_salidaValidaStockInsuficienteCantidadesInvalidasYSalidaExactaACero() throws Exception {
        Long piezaId = crearPiezaTest("SKU-SAL-01", 10);

        // 1. Salida valida (10 -> 7) + persistencia de movimiento Salida
        PiezaResponse trasSalida = ejecutarConUsuario(adminUsername, () ->
                piezaService.registrarSalida(piezaId, new EntradaStockRequest(3))
        );
        assertEquals(7, trasSalida.stockActual());
        assertEquals(1, contarMovimientosSalida(piezaId));

        // 2. Stock insuficiente (7 < 8) -> rechazo sin modificar stock ni crear movimiento
        assertThrows(BusinessException.class, () -> ejecutarConUsuario(adminUsername, () ->
                piezaService.registrarSalida(piezaId, new EntradaStockRequest(8))
        ));
        assertEquals(7, consultarStock(piezaId));
        assertEquals(1, contarMovimientosSalida(piezaId));

        // 3. Cantidades invalidas (null, 0, -2) -> rechazo sin modificar stock ni crear movimiento
        for (Integer invalida : new Integer[]{null, 0, -2}) {
            assertThrows(BusinessException.class, () -> ejecutarConUsuario(adminUsername, () ->
                    piezaService.registrarSalida(piezaId, new EntradaStockRequest(invalida))
            ));
        }
        assertEquals(7, consultarStock(piezaId));
        assertEquals(1, contarMovimientosSalida(piezaId));

        // 4. Salida exacta que deja stock en 0 (7 -> 0) + movimiento Salida
        PiezaResponse enCero = ejecutarConUsuario(adminUsername, () ->
                piezaService.registrarSalida(piezaId, new EntradaStockRequest(7))
        );
        assertEquals(0, enCero.stockActual());
        assertEquals(0, consultarStock(piezaId));
        assertEquals(2, contarMovimientosSalida(piezaId));
    }

    @Test
    void p1_inventario_dosSalidasConcurrentesConStockInsuficiente_soloUnaProsperaSinStockNegativo() throws Exception {
        Long piezaId = crearPiezaTest("SKU-CONC-01", 5);

        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch disparar = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Callable<Boolean> tareaSalida = () -> ejecutarConUsuario(adminUsername, () -> {
            listos.countDown();
            assertTrue(disparar.await(5, TimeUnit.SECONDS));
            try {
                piezaService.registrarSalida(piezaId, new EntradaStockRequest(4));
                return true;
            } catch (BusinessException ex) {
                return false;
            }
        });

        try {
            Future<Boolean> f1 = pool.submit(tareaSalida);
            Future<Boolean> f2 = pool.submit(tareaSalida);
            assertTrue(listos.await(5, TimeUnit.SECONDS));
            disparar.countDown();

            boolean ok1 = f1.get(10, TimeUnit.SECONDS);
            boolean ok2 = f2.get(10, TimeUnit.SECONDS);

            assertEquals(1, (ok1 ? 1 : 0) + (ok2 ? 1 : 0),
                    "Solo una de las dos salidas concurrentes por 4 unidades sobre stock 5 debe prosperar.");
            assertEquals(1, consultarStock(piezaId), "El stock final debe quedar exactamente en 1 (nunca negativo).");
            assertEquals(1, contarMovimientosSalida(piezaId),
                    "Solo debe persistirse 1 movimiento Salida y ninguno por la operacion rechazada.");
        } finally {
            pool.shutdownNow();
        }
    }

    // ==================== P2 — GARANTIA INCOMPLETA EN COBRO ====================

    @Test
    void p2_cobroConGarantiaIncompletaEnPostgres_noRegistraPagoNiMovimientoCajaNiEntrega() {
        Long ordenId = insertarOrden(mec1Id, "FINALIZADA", 0, 0, false, null);
        jdbcTemplate.update("UPDATE orden_trabajo SET total_orden = 150000.00 WHERE id = ?", ordenId);

        // Garantia real en PostgreSQL pero con checklist incompleto (4/5 aprobados, falta prueba de ruta)
        jdbcTemplate.update(
                """
                INSERT INTO garantia_orden (
                    orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento,
                    chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico,
                    chk_estanqueidad_empaques, chk_prueba_ruta_aprobada
                ) VALUES (?, 12000, 30, 13500, ?, TRUE, TRUE, TRUE, TRUE, FALSE)
                """,
                ordenId,
                Date.valueOf(LocalDate.now().plusDays(30))
        );

        assertThrows(ConflictoException.class, () -> cajaFinanzasService.cobrarOrdenTrabajo(
                ordenId,
                new PagarOrdenRequest(new BigDecimal("150000.00"), "EFECTIVO", true, "REF-INC-01"),
                adminUsername
        ));

        Integer pagos = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pago WHERE orden_id = ?", Integer.class, ordenId);
        Integer movs = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mov_caja WHERE concepto = ?", Integer.class, "Pago OT-" + ordenId);
        String estado = jdbcTemplate.queryForObject("SELECT estado FROM orden_trabajo WHERE id = ?", String.class, ordenId);

        assertEquals(0, pagos, "No debe registrarse pago si la garantia esta incompleta.");
        assertEquals(0, movs, "No debe registrarse movimiento de caja si la garantia esta incompleta.");
        assertEquals("FINALIZADA", estado, "La orden no debe pasar a ENTREGADA si la garantia esta incompleta.");
    }

    // ==================== P2 — NORMALIZACION HORARIA DE CITAS ====================

    @Test
    void p2_citas_dosReservasMismaPlacaFechaYMinutoConSegundosDiferentes_generanConflicto() throws Exception {
        LocalDate fecha = LocalDate.of(2026, 12, 28);
        String placa = "PGS45F";

        CitaDto creada = ejecutarConUsuario(adminUsername, () -> citaService.crear(new CitaRequest(
                clienteId, null, clienteNombre, fecha, LocalTime.of(10, 15, 10),
                "Yamaha FZ 25", placa, null, "Reserva con 10 segundos"
        )));
        assertEquals("10:15", creada.hora(), "La hora debe normalizarse truncando segundos a :00.");

        assertThrows(ConflictoException.class, () -> ejecutarConUsuario(adminUsername, () -> citaService.crear(new CitaRequest(
                clienteId, null, clienteNombre, fecha, LocalTime.of(10, 15, 45),
                "Yamaha FZ 25", placa, null, "Reserva mismo minuto con 45 segundos"
        ))));
    }

    // ==================== HELPERS ====================

    private Long insertarOrden(Long mecanicoId, String estado, int tiempoMin, int tiempoSeg, boolean activo, LocalDateTime inicioUtc) {
        return jdbcTemplate.queryForObject(
                """
                INSERT INTO orden_trabajo (
                    vehiculo_id, mecanico_asignado_id, estado, prioridad,
                    tiempo_trabajado_min, tiempo_trabajado_seg, cronometro_activo, cronometro_inicio_at,
                    descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden
                ) VALUES (?, ?, ?, 'MEDIA', ?, ?, ?, ?, 'Orden test cierre PO', true, 0, 0)
                RETURNING id
                """,
                Long.class,
                vehiculoId,
                mecanicoId,
                estado,
                tiempoMin,
                tiempoSeg,
                activo,
                inicioUtc != null ? Timestamp.valueOf(inicioUtc) : null
        );
    }

    private Long crearPiezaTest(String sku, int stockInicial) {
        Pieza p = new Pieza();
        p.setSku(sku);
        p.setNombre("Repuesto Test " + sku);
        p.setCategoria(TipoPieza.values()[0]);
        p.setSistema(jdbcTemplate.queryForObject("SELECT sistema FROM pieza ORDER BY id LIMIT 1", String.class));
        p.setPrecioVenta(new BigDecimal("25000.00"));
        p.setStockActual(stockInicial);
        p.setStockMinimo(1);
        p.setStockMaximo(50);
        return piezaRepository.saveAndFlush(p).getId();
    }

    private int consultarStock(Long piezaId) {
        return jdbcTemplate.queryForObject("SELECT stock_actual FROM pieza WHERE id = ?", Integer.class, piezaId);
    }

    private int contarMovimientosSalida(Long piezaId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM movimiento_inventario WHERE pieza_id = ? AND tipo_movimiento = 'Salida'",
                Integer.class,
                piezaId
        );
    }

    private <T> T ejecutarConUsuario(String username, Callable<T> accion) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, null, List.of())
        );
        try {
            return accion.call();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
