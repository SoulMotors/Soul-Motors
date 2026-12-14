package com.soulmotors.api.venta;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.orden.OrdenTrabajo;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CajaFinanzasService {

    private static final DateTimeFormatter HORA_FMT = DateTimeFormatter.ofPattern("HH:mm");

    @PersistenceContext
    private EntityManager em;

    private final MovimientoCajaRepository movimientoCajaRepository;
    private final PagoRepository pagoRepository;
    private final UsuarioRepository usuarioRepository;

    public CajaFinanzasService(MovimientoCajaRepository movimientoCajaRepository,
                               PagoRepository pagoRepository,
                               UsuarioRepository usuarioRepository) {
        this.movimientoCajaRepository = movimientoCajaRepository;
        this.pagoRepository = pagoRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional(readOnly = true)
    public ResumenTurnoDto obtenerResumenTurno() {
        LocalDate hoy = LocalDate.now();
        LocalDateTime inicio = hoy.atStartOfDay();
        LocalDateTime fin = hoy.plusDays(1).atStartOfDay();

        Object[] row = (Object[]) em.createNativeQuery("""
                SELECT
                    COALESCE(SUM(CASE WHEN tipo_movimiento = 'INGRESO' THEN monto ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN tipo_movimiento = 'EGRESO' THEN monto ELSE 0 END), 0)
                FROM mov_caja
                WHERE creado_at >= :inicio AND creado_at < :fin
                """)
                .setParameter("inicio", Timestamp.valueOf(inicio))
                .setParameter("fin", Timestamp.valueOf(fin))
                .getSingleResult();

        BigDecimal ingresos = toBigDecimal(row[0]);
        BigDecimal egresos = toBigDecimal(row[1]);
        return new ResumenTurnoDto(ingresos, egresos, ingresos.subtract(egresos), true);
    }

    @Transactional(readOnly = true)
    public List<MovimientoCajaDto> listarMovimientos(String fecha, LocalDate desde, LocalDate hasta) {
        LocalDateTime ini = null;
        LocalDateTime fin = null;

        if ("HOY".equalsIgnoreCase(fecha)) {
            LocalDate hoy = LocalDate.now();
            ini = hoy.atStartOfDay();
            fin = hoy.plusDays(1).atStartOfDay();
        } else {
            if (desde != null) {
                ini = desde.atStartOfDay();
            }
            if (hasta != null) {
                fin = hasta.plusDays(1).atStartOfDay();
            }
        }

        StringBuilder jpql = new StringBuilder(
                "SELECT m FROM MovimientoCaja m JOIN FETCH m.usuario WHERE 1=1");
        if (ini != null) {
            jpql.append(" AND m.creadoAt >= :ini");
        }
        if (fin != null) {
            jpql.append(" AND m.creadoAt < :fin");
        }
        jpql.append(" ORDER BY m.creadoAt DESC");

        var query = em.createQuery(jpql.toString(), MovimientoCaja.class);
        if (ini != null) {
            query.setParameter("ini", ini);
        }
        if (fin != null) {
            query.setParameter("fin", fin);
        }

        return query.getResultList().stream()
                .map(m -> new MovimientoCajaDto(
                        m.getId(),
                        m.getCreadoAt() != null ? m.getCreadoAt().format(HORA_FMT) : "--:--",
                        m.getTipoMovimiento(),
                        m.getConcepto(),
                        m.getUsuario() != null ? m.getUsuario().getNombre() : "Sistema",
                        m.getMonto(),
                        m.getCreadoAt()
                ))
                .toList();
    }

    @Transactional
    public MovimientoCajaDto registrarMovimientoManual(CrearMovimientoCajaRequest req, String username) {
        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado"));
        registrarActorEnSesionBd(usuario);

        String conceptoFinal = (req.categoria() != null && !req.categoria().isBlank())
                ? "[" + req.categoria().trim().toUpperCase() + "] " + req.concepto().trim()
                : req.concepto().trim();

        LocalDateTime ahora = LocalDateTime.now();
        MovimientoCaja mov = new MovimientoCaja();
        mov.setUsuario(usuario);
        mov.setTipoMovimiento(req.tipo());
        mov.setConcepto(conceptoFinal);
        mov.setMetodoPago(MetodoPago.EFECTIVO);
        mov.setMonto(req.monto());
        mov.setFechaMovimiento(ahora);

        MovimientoCaja guardado = movimientoCajaRepository.save(mov);
        return new MovimientoCajaDto(
                guardado.getId(),
                guardado.getCreadoAt() != null ? guardado.getCreadoAt().format(HORA_FMT) : ahora.format(HORA_FMT),
                guardado.getTipoMovimiento(),
                guardado.getConcepto(),
                usuario.getNombre(),
                guardado.getMonto(),
                guardado.getCreadoAt()
        );
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> listarOrdenesPendientesCobro(String q) {
        String filtro = (q == null || q.isBlank()) ? null : "%" + q.trim().toLowerCase() + "%";
        List<Object[]> rows = em.createNativeQuery("""
                SELECT
                    ot.id,
                    ot.total_orden,
                    v.placa,
                    v.marca,
                    v.modelo,
                    c.nombre AS cliente,
                    (g.id IS NOT NULL) AS garantia_certificada
                FROM orden_trabajo ot
                JOIN vehiculo v ON ot.vehiculo_id = v.id
                JOIN cliente c ON v.cliente_id = c.id
                LEFT JOIN garantia_orden g ON g.orden_id = ot.id
                WHERE ot.estado = 'FINALIZADA'
                  AND NOT EXISTS (SELECT 1 FROM pago p WHERE p.orden_id = ot.id)
                  AND (:filtro IS NULL
                       OR LOWER(v.placa) LIKE :filtro
                       OR LOWER(c.nombre) LIKE :filtro
                       OR CAST(ot.id AS TEXT) LIKE :filtro)
                ORDER BY ot.actualizado_at DESC
                """)
                .setParameter("filtro", filtro)
                .getResultList();

        return rows.stream().map(r -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", r[0]);
            item.put("totalOrden", toBigDecimal(r[1]));
            item.put("placa", r[2] != null ? r[2] : "");
            item.put("marca", r[3] != null ? r[3] : "");
            item.put("modelo", r[4] != null ? r[4] : "");
            item.put("cliente", r[5] != null ? r[5] : "");
            item.put("garantiaCertificada", Boolean.TRUE.equals(r[6]));
            return item;
        }).toList();
    }

    @Transactional
    public Map<String, Object> cobrarOrdenTrabajo(Long ordenId, PagarOrdenRequest req, String username) {
        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado"));
        registrarActorEnSesionBd(usuario);

        OrdenTrabajo orden = em.find(OrdenTrabajo.class, ordenId);
        if (orden == null) {
            throw new NoEncontradoException("Orden de trabajo no encontrada: " + ordenId);
        }

        // Bloqueo pesimista FOR UPDATE para evitar cobros duplicados concurrentes
        Object estadoActual = em.createNativeQuery("SELECT estado FROM orden_trabajo WHERE id = :id FOR UPDATE")
                .setParameter("id", ordenId)
                .getSingleResult();
        if (!"FINALIZADA".equals(String.valueOf(estadoActual))) {
            throw new ConflictoException("Solo se pueden cobrar \u00f3rdenes en estado FINALIZADA");
        }

        Boolean yaPagada = (Boolean) em.createNativeQuery(
                "SELECT EXISTS(SELECT 1 FROM pago WHERE orden_id = :id)")
                .setParameter("id", ordenId)
                .getSingleResult();
        if (Boolean.TRUE.equals(yaPagada)) {
            throw new ConflictoException("La orden #" + ordenId + " ya cuenta con un pago registrado.");
        }

        Boolean tieneGarantia = (Boolean) em.createNativeQuery(
                "SELECT EXISTS(SELECT 1 FROM garantia_orden WHERE orden_id = :id)")
                .setParameter("id", ordenId)
                .getSingleResult();
        if (!Boolean.TRUE.equals(tieneGarantia)) {
            throw new ConflictoException("No se puede cobrar ni marcar como ENTREGADA la orden #" + ordenId + " sin garant\u00eda emitida.");
        }

        MetodoPago metodo = MetodoPago.EFECTIVO;
        if (req != null && req.metodoPago() != null && !req.metodoPago().isBlank()) {
            try {
                metodo = MetodoPago.valueOf(req.metodoPago().trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new ConflictoException("M\u00e9todo de pago no soportado en caja: " + req.metodoPago());
            }
        }

        String refComprobante = null;
        if (req != null && req.referenciaComprobante() != null && !req.referenciaComprobante().isBlank()) {
            refComprobante = req.referenciaComprobante().trim();
            if (refComprobante.length() > 100) {
                throw new ConflictoException("La referencia del comprobante no puede superar los 100 caracteres.");
            }
        }

        BigDecimal totalOrden = (BigDecimal) em.createNativeQuery(
                "SELECT COALESCE(total_orden, 0) FROM orden_trabajo WHERE id = :id")
                .setParameter("id", ordenId)
                .getSingleResult();

        BigDecimal montoPagado = req != null ? req.monto() : null;
        if (montoPagado != null && montoPagado.compareTo(totalOrden) != 0) {
            throw new ConflictoException("El monto pagado (" + montoPagado + ") debe coincidir exactamente con el total de la orden (" + totalOrden + ").");
        }

        BigDecimal montoFinal = totalOrden;
        LocalDateTime ahora = LocalDateTime.now();

        Pago pago = new Pago();
        pago.setOrden(orden);
        pago.setUsuario(usuario);
        pago.setMetodoPago(metodo);
        pago.setMonto(montoFinal);
        if (refComprobante != null) {
            pago.setReferenciaComprobante(refComprobante);
        }
        pago.setFechaPago(ahora);
        Pago pagoGuardado = pagoRepository.save(pago);

        MovimientoCaja mov = new MovimientoCaja();
        mov.setPago(pagoGuardado);
        mov.setUsuario(usuario);
        mov.setTipoMovimiento(TipoMovimientoCaja.INGRESO);
        mov.setConcepto("Pago OT-" + ordenId);
        mov.setMetodoPago(metodo);
        mov.setMonto(montoFinal);
        mov.setFechaMovimiento(ahora);
        MovimientoCaja movGuardado = movimientoCajaRepository.save(mov);

        boolean marcarEntregada = req == null || req.marcarEntregada() == null || Boolean.TRUE.equals(req.marcarEntregada());
        String estadoFinal = marcarEntregada ? "ENTREGADA" : "FINALIZADA";

        if (marcarEntregada) {
            em.createNativeQuery(
                    "UPDATE orden_trabajo SET estado = 'ENTREGADA', actualizado_at = :ahora WHERE id = :id")
                    .setParameter("ahora", Timestamp.valueOf(ahora))
                    .setParameter("id", ordenId)
                    .executeUpdate();
        } else {
            em.createNativeQuery(
                    "UPDATE orden_trabajo SET actualizado_at = :ahora WHERE id = :id")
                    .setParameter("ahora", Timestamp.valueOf(ahora))
                    .setParameter("id", ordenId)
                    .executeUpdate();
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id", movGuardado.getId());
        resp.put("hora", ahora.format(HORA_FMT));
        resp.put("tipo", movGuardado.getTipoMovimiento());
        resp.put("concepto", movGuardado.getConcepto());
        resp.put("usuario", usuario.getNombre());
        resp.put("monto", movGuardado.getMonto());
        resp.put("creadoAt", movGuardado.getCreadoAt());
        resp.put("ordenId", ordenId);
        resp.put("estado", estadoFinal);
        resp.put("estadoPago", "PAGADO");
        resp.put("totalOrden", montoFinal);
        resp.put("pago", Map.of(
                "id", pagoGuardado.getId(),
                "metodoPago", metodo.name(),
                "monto", montoFinal,
                "fecha", ahora.toString(),
                "estado", "PAGADO"
        ));
        return resp;
    }

    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<TendenciaFinancieraDto> obtenerTendencias(String periodo, LocalDate desde, LocalDate hasta, boolean incluirEgresos) {
        String unidad = switch (periodo == null ? "MES" : periodo.trim().toUpperCase()) {
            case "SEMANA", "WEEK" -> "week";
            case "TRIMESTRE", "QUARTER" -> "quarter";
            case "ANIO", "AÑO", "YEAR" -> "year";
            default -> "month";
        };

        LocalDate hoy = LocalDate.now();
        LocalDateTime f1 = (desde != null) ? desde.atStartOfDay() : hoy.minusMonths(6).withDayOfMonth(1).atStartOfDay();
        LocalDateTime f2 = (hasta != null) ? hasta.plusDays(1).atStartOfDay() : hoy.plusDays(1).atStartOfDay();

        String sql = """
                SELECT
                    TO_CHAR(DATE_TRUNC('%s', creado_at), 'YYYY-MM-DD') AS periodo,
                    COALESCE(SUM(CASE WHEN tipo_movimiento = 'INGRESO' THEN monto ELSE 0 END), 0) AS ingresos,
                    COALESCE(SUM(CASE WHEN tipo_movimiento = 'EGRESO' THEN monto ELSE 0 END), 0) AS egresos
                FROM mov_caja
                WHERE creado_at >= :f1 AND creado_at < :f2
                GROUP BY DATE_TRUNC('%s', creado_at)
                ORDER BY DATE_TRUNC('%s', creado_at) ASC
                """.formatted(unidad, unidad, unidad);

        List<Object[]> rows = em.createNativeQuery(sql)
                .setParameter("f1", Timestamp.valueOf(f1))
                .setParameter("f2", Timestamp.valueOf(f2))
                .getResultList();

        return rows.stream().map(r -> {
            BigDecimal ing = toBigDecimal(r[1]);
            BigDecimal egr = incluirEgresos ? toBigDecimal(r[2]) : BigDecimal.ZERO;
            return new TendenciaFinancieraDto(String.valueOf(r[0]), ing, egr, ing.subtract(egr));
        }).toList();
    }

    private void registrarActorEnSesionBd(Usuario actual) {
        if (actual == null || actual.getId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No se pudo verificar la identidad del usuario autenticado.");
        }
        if (em != null) {
            var q = em.createNativeQuery("SELECT set_config('app.current_user_id', :uid, true)");
            if (q != null) {
                q.setParameter("uid", actual.getId().toString()).getSingleResult();
            }
        }
    }

    private BigDecimal toBigDecimal(Object val) {
        if (val == null) return BigDecimal.ZERO;
        if (val instanceof BigDecimal bd) return bd;
        return new BigDecimal(val.toString());
    }
}
