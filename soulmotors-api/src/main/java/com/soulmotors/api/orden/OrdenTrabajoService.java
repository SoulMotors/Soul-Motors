package com.soulmotors.api.orden;

import com.soulmotors.api.auditoria.AuditoriaSesionBd;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.garantia.GarantiaOrden;
import com.soulmotors.api.garantia.GarantiaOrdenRepository;
import com.soulmotors.api.garantia.GarantiaOrdenService;
import com.soulmotors.api.moto.Vehiculo;
import com.soulmotors.api.moto.VehiculoRepository;
import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
public class OrdenTrabajoService {

    public static final long LOCK_CRONOMETRO_NAMESPACE = 71_001_000_000L;

    private final OrdenTrabajoRepository ordenRepository;
    private final VehiculoRepository vehiculoRepository;
    private final UsuarioRepository usuarioRepository;
    private final GarantiaOrdenRepository garantiaRepository;
    private final AuditoriaSesionBd auditoriaSesionBd;

    @PersistenceContext
    private EntityManager entityManager;

    public OrdenTrabajoService(OrdenTrabajoRepository ordenRepository,
                               VehiculoRepository vehiculoRepository,
                               UsuarioRepository usuarioRepository,
                               GarantiaOrdenRepository garantiaRepository,
                               AuditoriaSesionBd auditoriaSesionBd) {
        this.ordenRepository = ordenRepository;
        this.vehiculoRepository = vehiculoRepository;
        this.usuarioRepository = usuarioRepository;
        this.garantiaRepository = garantiaRepository;
        this.auditoriaSesionBd = auditoriaSesionBd;
    }

    @Transactional(readOnly = true)
    public List<OrdenTrabajoDto> listar(EstadoOrden estado) {
        Usuario actual = obtenerUsuarioAutenticado();
        boolean esMecanico = actual.getRol() == Rol.MECANICO;
        List<OrdenTrabajo> ordenes;

        if (esMecanico) {
            ordenes = ordenRepository.findByMecanicoAsignadoIdOrderByCreadoAtDesc(actual.getId());
            if (estado != null) {
                ordenes = ordenes.stream().filter(o -> o.getEstado() == estado).toList();
            }
        } else if (estado != null) {
            ordenes = ordenRepository.findByEstadoOrderByCreadoAtDesc(estado);
        } else {
            ordenes = ordenRepository.findAllByOrderByCreadoAtDesc();
        }
        return mapearDtosConConteos(ordenes, esMecanico);
    }

    @Transactional(readOnly = true)
    public List<OrdenTecnicoDto> listarMisOrdenesTecnico(String q, Boolean soloActivas) {
        Usuario actual = obtenerUsuarioAutenticado();

        List<OrdenTrabajo> ordenes = (actual.getRol() == Rol.MECANICO)
                ? ordenRepository.findByMecanicoAsignadoIdOrderByCreadoAtDesc(actual.getId())
                : ordenRepository.findAllByOrderByCreadoAtDesc();

        String filtro = (q != null) ? q.trim().toLowerCase(Locale.ROOT) : "";

        return ordenes.stream()
                .filter(o -> !Boolean.TRUE.equals(soloActivas)
                        || (o.getEstado() != EstadoOrden.ENTREGADA && o.getEstado() != EstadoOrden.CANCELADA))
                .filter(o -> filtro.isEmpty()
                        || String.valueOf(o.getId()).contains(filtro)
                        || (o.getVehiculo() != null && o.getVehiculo().getPlaca() != null
                            && o.getVehiculo().getPlaca().toLowerCase(Locale.ROOT).contains(filtro))
                        || (o.getDescripcionIngreso() != null
                            && o.getDescripcionIngreso().toLowerCase(Locale.ROOT).contains(filtro)))
                .map(OrdenTecnicoDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OrdenTrabajoDto> consultarHistorialPorPlaca(String placa, Boolean soloEntregadas) {
        Usuario actual = obtenerUsuarioAutenticado();
        if (placa == null || placa.isBlank()) {
            throw new IllegalArgumentException("La placa es obligatoria para consultar el historial.");
        }
        String placaNorm = placa.trim().toUpperCase(Locale.ROOT).replace("-", "").replace(" ", "");
        if (placaNorm.isEmpty()) {
            throw new IllegalArgumentException("La placa ingresada no es v\u00e1lida.");
        }

        List<OrdenTrabajo> ordenes = ordenRepository.findHistorialPorPlacaNormalizada(placaNorm);
        if (Boolean.TRUE.equals(soloEntregadas)) {
            ordenes = ordenes.stream()
                    .filter(o -> o.getEstado() == EstadoOrden.ENTREGADA)
                    .toList();
        }
        return mapearDtosConConteos(ordenes, actual.getRol() == Rol.MECANICO);
    }

    @Transactional(readOnly = true)
    public OrdenTrabajoDto obtenerPorId(Long id) {
        Usuario actual = obtenerUsuarioAutenticado();
        OrdenTrabajo orden = buscarOrden(id);
        validarAccesoLecturaMecanico(orden, actual);
        return mapearDtoConConteos(orden, actual.getRol() == Rol.MECANICO);
    }

    @Transactional(readOnly = true)
    public OrdenTecnicoDto obtenerDetalleTecnico(Long id) {
        Usuario actual = obtenerUsuarioAutenticado();
        OrdenTrabajo orden = buscarOrden(id);
        validarAccesoLecturaMecanico(orden, actual);
        return OrdenTecnicoDto.from(orden);
    }

    @Transactional
    public OrdenTrabajoDto crear(CrearOrdenRequest req) {
        Usuario actual = obtenerUsuarioAutenticado();
        if (!actual.isActivo()
                || (actual.getRol() != Rol.ADMINISTRADOR && actual.getRol() != Rol.VENDEDOR)) {
            throw new AccessDeniedException(
                    "Solo los roles ADMINISTRADOR y VENDEDOR activos tienen permiso para crear \u00f3rdenes de trabajo.");
        }

        auditoriaSesionBd.registrarActor(actual);

        Vehiculo vehiculo = vehiculoRepository.findById(req.vehiculoId())
                .orElseThrow(() -> new NoEncontradoException("No existe el veh\u00edculo con id=" + req.vehiculoId()));

        Usuario mecanico = usuarioRepository.findById(req.mecanicoAsignadoId())
                .orElseThrow(() -> new NoEncontradoException("No existe el mec\u00e1nico con id=" + req.mecanicoAsignadoId()));

        if (!mecanico.isActivo() || mecanico.getRol() != Rol.MECANICO) {
            throw new ConflictoException("El empleado asignado debe tener rol MECANICO y estar activo.");
        }

        String prioridad = normalizarPrioridad(req.prioridad());
        if (req.kilometrajeIngreso() != null && req.kilometrajeIngreso() < 0) {
            throw new ConflictoException("El kilometraje de ingreso no puede ser negativo.");
        }

        OrdenTrabajo orden = new OrdenTrabajo();
        orden.setVehiculo(vehiculo);
        orden.setMecanicoAsignado(mecanico);
        orden.setDescripcionIngreso(req.descripcionIngreso().trim());
        orden.setEstado(EstadoOrden.DIAGNOSTICO);
        orden.setPrioridad(prioridad);
        orden.setKilometrajeIngreso(req.kilometrajeIngreso());
        orden.setViabilidadTecnica(Boolean.TRUE);

        BigDecimal manoObra = req.costoManoObra() != null ? req.costoManoObra() : BigDecimal.ZERO;
        orden.setCostoManoObra(manoObra);
        orden.setTotalOrden(manoObra);

        if (req.vendedorId() != null) {
            Usuario vendedor = usuarioRepository.findById(req.vendedorId())
                    .orElseThrow(() -> new NoEncontradoException("No existe el usuario vendedor con id=" + req.vendedorId()));
            orden.setVendedor(vendedor);
        } else {
            orden.setVendedor(actual);
        }

        if (req.ordenPadreGarantiaId() != null) {
            OrdenTrabajo ordenPadre = buscarOrden(req.ordenPadreGarantiaId());
            if (!ordenPadre.getVehiculo().getId().equals(vehiculo.getId())) {
                throw new ConflictoException("La orden padre de garant\u00eda pertenece a otro veh\u00edculo.");
            }
            orden.setOrdenPadreGarantia(ordenPadre);
        }

        return OrdenTrabajoDto.from(ordenRepository.saveAndFlush(orden), false, 0, 0, "PENDIENTE");
    }

    @Transactional
    public OrdenTecnicoDto gestionarCronometro(Long id, CronometroRequest req) {
        Usuario actual = obtenerUsuarioAutenticado();
        auditoriaSesionBd.registrarActor(actual);
        String accion = req.accion().trim().toUpperCase(Locale.ROOT);

        Long mecanicoPreLock = null;
        if ("INICIAR".equals(accion)) {
            mecanicoPreLock = serializarCronometroPorMecanico(id);
        }

        OrdenTrabajo orden = buscarOrdenConBloqueo(id);

        if (actual.getRol() == Rol.MECANICO
                && (orden.getMecanicoAsignado() == null
                || !orden.getMecanicoAsignado().getId().equals(actual.getId()))) {
            throw new AccessDeniedException("Solo el mec\u00e1nico asignado puede controlar el cron\u00f3metro de esta orden.");
        }
        if (orden.getEstado() == EstadoOrden.ENTREGADA || orden.getEstado() == EstadoOrden.CANCELADA) {
            throw new ConflictoException("No se puede modificar el cron\u00f3metro de una orden cerrada (" + orden.getEstado() + ").");
        }

        LocalDateTime ahoraUtc = ahoraUtc();

        if ("INICIAR".equals(accion)) {
            if (orden.getEstado() == EstadoOrden.FINALIZADA) {
                throw new ConflictoException("No se puede iniciar el cron\u00f3metro en una orden FINALIZADA.");
            }
            Long mecanicoActual = orden.getMecanicoAsignado() != null ? orden.getMecanicoAsignado().getId() : null;
            if (mecanicoActual != null && !mecanicoActual.equals(mecanicoPreLock)) {
                boolean adquirido = intentarLockCronometroMecanico(entityManager, mecanicoActual);
                if (!adquirido) {
                    throw new ConflictoException(
                            "La orden fue reasignada concurrentemente mientras se iniciaba el cron\u00f3metro. Intente nuevamente."
                    );
                }
            }
            if (mecanicoActual != null) {
                List<OrdenTrabajo> otrasActivas = ordenRepository.findOtrasActivasConCronometroForUpdate(
                        mecanicoActual, orden.getId()
                );
                if (otrasActivas != null) {
                    for (OrdenTrabajo otra : otrasActivas) {
                        detenerCronometroSiActivo(otra, ahoraUtc);
                        ordenRepository.save(otra);
                    }
                }
            }
            if (!Boolean.TRUE.equals(orden.getCronometroActivo())) {
                orden.setCronometroActivo(Boolean.TRUE);
                orden.setCronometroInicioAt(ahoraUtc);
            }
        } else if ("PAUSAR".equals(accion)) {
            detenerCronometroSiActivo(orden, ahoraUtc);
        } else {
            throw new ConflictoException("Acci\u00f3n de cron\u00f3metro inv\u00e1lida. Use INICIAR o PAUSAR.");
        }

        return OrdenTecnicoDto.from(ordenRepository.saveAndFlush(orden));
    }

    @Transactional
    public OrdenTrabajoDto reasignarMecanico(Long id, Long nuevoMecanicoId) {
        Usuario actual = obtenerUsuarioAutenticado();
        if (actual.getRol() != Rol.ADMINISTRADOR) {
            throw new AccessDeniedException("Solo un ADMINISTRADOR puede reasignar el mec\u00e1nico de una orden.");
        }
        auditoriaSesionBd.registrarActor(actual);

        OrdenTrabajo orden = buscarOrdenConBloqueo(id);
        if (orden.getEstado() == EstadoOrden.ENTREGADA || orden.getEstado() == EstadoOrden.CANCELADA) {
            throw new ConflictoException("No se puede reasignar mec\u00e1nico en una orden " + orden.getEstado() + ".");
        }

        Usuario nuevoMecanico = usuarioRepository.findById(nuevoMecanicoId)
                .orElseThrow(() -> new NoEncontradoException("No existe el mec\u00e1nico con id=" + nuevoMecanicoId));

        if (!nuevoMecanico.isActivo() || nuevoMecanico.getRol() != Rol.MECANICO) {
            throw new ConflictoException("El empleado seleccionado debe tener rol MECANICO y estar activo.");
        }

        if (orden.getMecanicoAsignado() == null || !orden.getMecanicoAsignado().getId().equals(nuevoMecanico.getId())) {
            detenerCronometroSiActivo(orden, ahoraUtc());
        }

        orden.setMecanicoAsignado(nuevoMecanico);
        return mapearDtoConConteos(ordenRepository.saveAndFlush(orden), false);
    }

    @Transactional(readOnly = true)
    public LiquidacionOrdenDto obtenerLiquidacion(Long id) {
        OrdenTrabajo orden = buscarOrden(id);
        BigDecimal manoObra = orden.getCostoManoObra() != null ? orden.getCostoManoObra() : BigDecimal.ZERO;
        BigDecimal total = orden.getTotalOrden() != null ? orden.getTotalOrden() : BigDecimal.ZERO;
        BigDecimal piezas = total.subtract(manoObra).max(BigDecimal.ZERO);

        return new LiquidacionOrdenDto(
                orden.getId(),
                orden.getEstado(),
                manoObra,
                piezas,
                total,
                garantiaRepository.existsByOrdenId(orden.getId())
        );
    }

    @Transactional(readOnly = true)
    public List<CargaMecanicoDto> obtenerCargaMecanicos() {
        List<Usuario> mecanicos = usuarioRepository.findByRolAndActivoTrueOrderByNombreAsc(Rol.MECANICO);
        List<OrdenTrabajo> todas = ordenRepository.findAllByOrderByCreadoAtDesc();

        return mecanicos.stream().map(m -> {
            long activas = todas.stream()
                    .filter(o -> o.getMecanicoAsignado() != null && o.getMecanicoAsignado().getId().equals(m.getId()))
                    .filter(o -> o.getEstado() != EstadoOrden.ENTREGADA && o.getEstado() != EstadoOrden.CANCELADA)
                    .count();
            return new CargaMecanicoDto(m.getId(), m.getNombre(), m.getEspecialidad(), activas);
        }).toList();
    }

    @Transactional
    public OrdenTrabajoDto avanzarEstado(Long id, AvanzarEstadoRequest req) {
        Usuario actual = obtenerUsuarioAutenticado();
        auditoriaSesionBd.registrarActor(actual);
        boolean esMecanico = actual.getRol() == Rol.MECANICO;
        OrdenTrabajo orden = buscarOrdenConBloqueo(id);

        if (orden.getEstado() == EstadoOrden.ENTREGADA || orden.getEstado() == EstadoOrden.CANCELADA) {
            throw new ConflictoException("La orden est\u00e1 en estado " + orden.getEstado() + " y es de solo lectura.");
        }

        if (esMecanico) {
            if (orden.getMecanicoAsignado() == null || !orden.getMecanicoAsignado().getId().equals(actual.getId())) {
                throw new AccessDeniedException("Solo puedes gestionar las \u00f3rdenes asignadas a tu usuario.");
            }
            if (orden.getEstado() == EstadoOrden.DIAGNOSTICO) {
                throw new AccessDeniedException("Solo un ADMINISTRADOR puede avanzar la orden de DIAGNOSTICO a PENDIENTE.");
            }
            if (orden.getEstado() == EstadoOrden.FINALIZADA) {
                throw new AccessDeniedException("Solo un ADMINISTRADOR puede marcar la orden como ENTREGADA.");
            }
        }

        if (req != null) {
            if (req.viabilidadTecnica() != null) {
                orden.setViabilidadTecnica(req.viabilidadTecnica());
            }
            if (req.costoManoObra() != null) {
                if (actual.getRol() != Rol.ADMINISTRADOR) {
                    throw new AccessDeniedException("Solo un ADMINISTRADOR puede modificar el costo de mano de obra.");
                }
                if (ordenRepository.tienePagoRegistrado(orden.getId())) {
                    throw new ConflictoException("No se puede modificar el costo de mano de obra de una orden que ya tiene un pago registrado.");
                }
                BigDecimal manoObraAnterior = orden.getCostoManoObra() != null ? orden.getCostoManoObra() : BigDecimal.ZERO;
                BigDecimal totalActual = orden.getTotalOrden() != null ? orden.getTotalOrden() : BigDecimal.ZERO;
                BigDecimal totalPiezas = totalActual.subtract(manoObraAnterior).max(BigDecimal.ZERO);

                orden.setCostoManoObra(req.costoManoObra());
                orden.setTotalOrden(totalPiezas.add(req.costoManoObra()));
            }
        }

        EstadoOrden siguiente = switch (orden.getEstado()) {
            case DIAGNOSTICO -> {
                validarRequisitosParaPendiente(orden);
                yield EstadoOrden.PENDIENTE;
            }
            case PENDIENTE -> EstadoOrden.EN_PROCESO;
            case EN_PROCESO -> {
                long piezasPendientes = ordenRepository.contarPiezasPendientesAprobacion(orden.getId());
                if (piezasPendientes > 0) {
                    throw new ConflictoException(
                            "No se puede finalizar la orden porque existen " + piezasPendientes + " solicitud(es) de piezas pendientes de aprobaci\u00f3n."
                    );
                }
                validarChecklistYGarantiaValidos(orden.getId(), "finalizar");
                yield EstadoOrden.FINALIZADA;
            }
            case FINALIZADA -> {
                validarChecklistYGarantiaValidos(orden.getId(), "entregar");
                if (!ordenRepository.tienePagoRegistrado(orden.getId())) {
                    throw new ConflictoException("Debe registrar el pago de la orden antes de marcarla como ENTREGADA.");
                }
                yield EstadoOrden.ENTREGADA;
            }
            default -> throw new ConflictoException("Transici\u00f3n de estado no permitida desde " + orden.getEstado());
        };

        if (siguiente == EstadoOrden.FINALIZADA || siguiente == EstadoOrden.ENTREGADA) {
            detenerCronometroSiActivo(orden, ahoraUtc());
        }

        orden.setEstado(siguiente);
        return mapearDtoConConteos(ordenRepository.saveAndFlush(orden), esMecanico);
    }

    @Transactional
    public OrdenTrabajoDto retrocederEstado(Long id) {
        Usuario actual = obtenerUsuarioAutenticado();
        if (actual.getRol() != Rol.ADMINISTRADOR) {
            throw new AccessDeniedException("Solo un ADMINISTRADOR puede retroceder el estado de una orden.");
        }
        auditoriaSesionBd.registrarActor(actual);

        OrdenTrabajo orden = buscarOrdenConBloqueo(id);
        EstadoOrden anterior = switch (orden.getEstado()) {
            case FINALIZADA -> EstadoOrden.EN_PROCESO;
            case EN_PROCESO -> EstadoOrden.PENDIENTE;
            case PENDIENTE -> EstadoOrden.DIAGNOSTICO;
            case DIAGNOSTICO -> throw new ConflictoException("La orden ya se encuentra en el estado inicial DIAGNOSTICO.");
            case ENTREGADA -> throw new ConflictoException("No se puede retroceder una orden que ya fue ENTREGADA.");
            case CANCELADA -> throw new ConflictoException("No se puede retroceder una orden que ya fue CANCELADA.");
        };

        if (ordenRepository.tienePagoRegistrado(orden.getId())) {
            throw new ConflictoException("No se puede retroceder una orden que ya tiene un pago registrado.");
        }

        orden.setEstado(anterior);
        return mapearDtoConConteos(ordenRepository.saveAndFlush(orden), false);
    }

    @Transactional
    public OrdenTrabajoDto cancelar(Long id, CancelarOrdenRequest req) {
        Usuario actual = obtenerUsuarioAutenticado();
        if (actual.getRol() != Rol.ADMINISTRADOR) {
            throw new AccessDeniedException("Solo un ADMINISTRADOR puede cancelar una orden de trabajo.");
        }
        auditoriaSesionBd.registrarActor(actual);

        if (req == null || req.motivoCancelacion() == null || req.motivoCancelacion().trim().isEmpty()) {
            throw new ConflictoException("El motivo de cancelaci\u00f3n es obligatorio.");
        }

        OrdenTrabajo orden = buscarOrdenConBloqueo(id);
        if (orden.getEstado() == EstadoOrden.CANCELADA) {
            throw new ConflictoException("La orden ya se encuentra CANCELADA.");
        }
        if (orden.getEstado() == EstadoOrden.ENTREGADA) {
            throw new ConflictoException("No se puede cancelar una orden que ya fue ENTREGADA.");
        }
        if (ordenRepository.tienePagoRegistrado(orden.getId())) {
            throw new ConflictoException("No se puede cancelar una orden que ya tiene un pago registrado.");
        }

        detenerCronometroSiActivo(orden, ahoraUtc());
        orden.setEstado(EstadoOrden.CANCELADA);
        orden.setMotivoCancelacion(req.motivoCancelacion().trim());

        return mapearDtoConConteos(ordenRepository.saveAndFlush(orden), false);
    }

    public static LocalDateTime ahoraUtc() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    public static void adquirirLockCronometroMecanico(EntityManager em, Long mecanicoId) {
        if (em == null || mecanicoId == null) {
            return;
        }
        em.createNativeQuery("SELECT 1 FROM (SELECT pg_advisory_xact_lock(:lockKey)) AS l")
                .setParameter("lockKey", LOCK_CRONOMETRO_NAMESPACE + mecanicoId)
                .getSingleResult();
    }

    public static boolean intentarLockCronometroMecanico(EntityManager em, Long mecanicoId) {
        if (em == null || mecanicoId == null) {
            return true;
        }
        Object resultado = em.createNativeQuery("SELECT pg_try_advisory_xact_lock(:lockKey)")
                .setParameter("lockKey", LOCK_CRONOMETRO_NAMESPACE + mecanicoId)
                .getSingleResult();
        return Boolean.TRUE.equals(resultado);
    }

    public static void detenerCronometroSiActivo(OrdenTrabajo orden, LocalDateTime ahoraUtc) {
        if (Boolean.TRUE.equals(orden.getCronometroActivo())) {
            int segActual = orden.getTiempoTrabajadoSeg() != null ? orden.getTiempoTrabajadoSeg() : 0;
            int minActualSeg = orden.getTiempoTrabajadoMin() != null ? orden.getTiempoTrabajadoMin() * 60 : 0;
            int acumuladoSeg = Math.max(segActual, minActualSeg);
            if (orden.getCronometroInicioAt() != null) {
                long transcurridoSeg = Math.max(0L, Duration.between(orden.getCronometroInicioAt(), ahoraUtc).getSeconds());
                acumuladoSeg += (int) transcurridoSeg;
            }
            orden.setTiempoTrabajadoSeg(acumuladoSeg);
            orden.setTiempoTrabajadoMin(acumuladoSeg / 60);
            orden.setCronometroActivo(Boolean.FALSE);
            orden.setCronometroInicioAt(null);
        }
    }

    private void validarChecklistYGarantiaValidos(Long ordenId, String accion) {
        GarantiaOrden garantia = garantiaRepository.findByOrdenId(ordenId).orElse(null);
        GarantiaOrdenService.validarChecklistYGarantiaCompletos(garantia, accion);
    }

    private Long serializarCronometroPorMecanico(Long ordenId) {
        if (entityManager == null) {
            return null;
        }
        List<?> resultado = entityManager.createNativeQuery(
                        "SELECT mecanico_asignado_id FROM orden_trabajo WHERE id = :id")
                .setParameter("id", ordenId)
                .getResultList();
        if (!resultado.isEmpty() && resultado.get(0) instanceof Number mecId) {
            long mecanicoId = mecId.longValue();
            adquirirLockCronometroMecanico(entityManager, mecanicoId);
            return mecanicoId;
        }
        return null;
    }

    private String normalizarPrioridad(String prioridadReq) {
        if (prioridadReq == null || prioridadReq.isBlank()) {
            return "MEDIA";
        }
        String normalizada = prioridadReq.trim().toUpperCase(Locale.ROOT);
        if (!"ALTA".equals(normalizada) && !"MEDIA".equals(normalizada) && !"BAJA".equals(normalizada)) {
            throw new ConflictoException("La prioridad debe ser ALTA, MEDIA o BAJA.");
        }
        return normalizada;
    }

    private List<OrdenTrabajoDto> mapearDtosConConteos(List<OrdenTrabajo> ordenes, boolean ocultarMontos) {
        if (ordenes.isEmpty()) {
            return List.of();
        }
        List<Long> ordenIds = ordenes.stream()
                .map(OrdenTrabajo::getId)
                .filter(Objects::nonNull)
                .toList();

        if (ordenIds.isEmpty()) {
            return ordenes.stream()
                    .map(o -> OrdenTrabajoDto.from(o, ocultarMontos, 0, 0, "PENDIENTE"))
                    .toList();
        }

        Map<Long, Integer> piezasPorOrden = new HashMap<>();
        List<Object[]> conteosPiezas = ordenRepository.contarPiezasActivasPorOrdenIds(ordenIds);
        if (conteosPiezas != null) {
            for (Object[] fila : conteosPiezas) {
                if (fila != null && fila.length >= 2 && fila[0] != null && fila[1] != null) {
                    piezasPorOrden.put(((Number) fila[0]).longValue(), ((Number) fila[1]).intValue());
                }
            }
        }

        Map<Long, GarantiaOrden> garantiaPorOrden = new HashMap<>();
        List<GarantiaOrden> garantias = garantiaRepository.findByOrdenIdIn(ordenIds);
        if (garantias != null) {
            for (GarantiaOrden g : garantias) {
                if (g != null && g.getOrden() != null && g.getOrden().getId() != null) {
                    garantiaPorOrden.put(g.getOrden().getId(), g);
                }
            }
        }

        return ordenes.stream()
                .map(o -> {
                    Long ordenId = o.getId();
                    int piezas = (ordenId != null) ? piezasPorOrden.getOrDefault(ordenId, 0) : 0;
                    GarantiaOrden garantia = (ordenId != null) ? garantiaPorOrden.get(ordenId) : null;
                    int checklist = GarantiaOrdenService.contarChecklistAprobados(garantia);
                    String estadoGarantia = (garantia != null && garantia.getEstadoGarantia() != null)
                            ? garantia.getEstadoGarantia().name()
                            : "PENDIENTE";
                    return OrdenTrabajoDto.from(o, ocultarMontos, piezas, checklist, estadoGarantia);
                })
                .toList();
    }

    private OrdenTrabajoDto mapearDtoConConteos(OrdenTrabajo o, boolean ocultarMontos) {
        int piezas = (o.getId() != null) ? ordenRepository.contarPiezasActivas(o.getId()) : 0;
        GarantiaOrden garantia = (o.getId() != null)
                ? garantiaRepository.findByOrdenId(o.getId()).orElse(null)
                : null;
        int checklist = GarantiaOrdenService.contarChecklistAprobados(garantia);
        String estadoGarantia = (garantia != null && garantia.getEstadoGarantia() != null)
                ? garantia.getEstadoGarantia().name()
                : "PENDIENTE";
        return OrdenTrabajoDto.from(o, ocultarMontos, piezas, checklist, estadoGarantia);
    }

    private void validarRequisitosParaPendiente(OrdenTrabajo orden) {
        Usuario mec = orden.getMecanicoAsignado();
        if (mec == null || !mec.isActivo() || mec.getRol() != Rol.MECANICO) {
            throw new ConflictoException("Validaci\u00f3n fallida: el mec\u00e1nico asignado no est\u00e1 activo.");
        }
        if (!Boolean.TRUE.equals(orden.getViabilidadTecnica())) {
            throw new ConflictoException("Validaci\u00f3n fallida: la orden no tiene viabilidad t\u00e9cnica aprobada.");
        }
        long sinStock = ordenRepository.contarPiezasSinStockSuficiente(orden.getId());
        if (sinStock > 0) {
            throw new ConflictoException("Validaci\u00f3n fallida: hay " + sinStock + " pieza(s) solicitada(s) sin stock suficiente.");
        }
    }

    private OrdenTrabajo buscarOrden(Long id) {
        return ordenRepository.findById(id)
                .orElseThrow(() -> new NoEncontradoException("No existe la orden de trabajo con id=" + id));
    }

    private OrdenTrabajo buscarOrdenConBloqueo(Long id) {
        return ordenRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NoEncontradoException("No existe la orden de trabajo con id=" + id));
    }

    private void validarAccesoLecturaMecanico(OrdenTrabajo orden, Usuario actual) {
        if (actual.getRol() == Rol.MECANICO
                && (orden.getMecanicoAsignado() == null
                || !orden.getMecanicoAsignado().getId().equals(actual.getId()))) {
            throw new AccessDeniedException("No tienes permiso para consultar una orden asignada a otro mec\u00e1nico.");
        }
    }

    private Usuario obtenerUsuarioAutenticado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()
                || auth.getName() == null || auth.getName().isBlank()
                || "anonymousUser".equalsIgnoreCase(auth.getName())) {
            throw new AccessDeniedException("Usuario no autenticado.");
        }
        return usuarioRepository.findByCorreoOrUsername(auth.getName())
                .orElseThrow(() -> new AccessDeniedException("No se pudo verificar la identidad del usuario autenticado."));
    }
}
