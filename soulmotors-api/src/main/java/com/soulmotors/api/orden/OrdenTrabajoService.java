package com.soulmotors.api.orden;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.garantia.GarantiaOrdenRepository;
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
import java.util.List;
import java.util.Locale;

@Service
public class OrdenTrabajoService {

    private final OrdenTrabajoRepository ordenRepository;
    private final VehiculoRepository vehiculoRepository;
    private final UsuarioRepository usuarioRepository;
    private final GarantiaOrdenRepository garantiaRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public OrdenTrabajoService(OrdenTrabajoRepository ordenRepository,
                               VehiculoRepository vehiculoRepository,
                               UsuarioRepository usuarioRepository,
                               GarantiaOrdenRepository garantiaRepository) {
        this.ordenRepository = ordenRepository;
        this.vehiculoRepository = vehiculoRepository;
        this.usuarioRepository = usuarioRepository;
        this.garantiaRepository = garantiaRepository;
    }

    @Transactional(readOnly = true)
    public List<OrdenTrabajoDto> listar(EstadoOrden estado) {
        Usuario actual = obtenerUsuarioAutenticado();
        boolean esMecanico = actual != null && actual.getRol() == Rol.MECANICO;
        List<OrdenTrabajo> ordenes;

        if (actual != null && actual.getRol() == Rol.MECANICO) {
            ordenes = ordenRepository.findByMecanicoAsignadoIdOrderByCreadoAtDesc(actual.getId());
            if (estado != null) {
                ordenes = ordenes.stream().filter(o -> o.getEstado() == estado).toList();
            }
        } else if (estado != null) {
            ordenes = ordenRepository.findByEstadoOrderByCreadoAtDesc(estado);
        } else {
            ordenes = ordenRepository.findAllByOrderByCreadoAtDesc();
        }
        return ordenes.stream().map(o -> mapearDtoConConteos(o, esMecanico)).toList();
    }
    @Transactional(readOnly = true)
    public List<OrdenTecnicoDto> listarMisOrdenesTecnico(String q, Boolean soloActivas) {
        Usuario actual = obtenerUsuarioAutenticado();
        if (actual == null) {
            throw new AccessDeniedException("Usuario no autenticado.");
        }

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
    public OrdenTrabajoDto obtenerPorId(Long id) {
        OrdenTrabajo orden = buscarOrden(id);
        validarAccesoLecturaMecanico(orden);
        Usuario actual = obtenerUsuarioAutenticado();
        boolean esMecanico = actual != null && actual.getRol() == Rol.MECANICO;
        return mapearDtoConConteos(orden, esMecanico);
    }

    @Transactional(readOnly = true)
    public OrdenTecnicoDto obtenerDetalleTecnico(Long id) {
        OrdenTrabajo orden = buscarOrden(id);
        validarAccesoLecturaMecanico(orden);
        return OrdenTecnicoDto.from(orden);
    }

    @Transactional
    public OrdenTrabajoDto crear(CrearOrdenRequest req) {
        Usuario actual = obtenerUsuarioAutenticado();
        registrarActorEnSesionBd(actual);

        Vehiculo vehiculo = vehiculoRepository.findById(req.vehiculoId())
                .orElseThrow(() -> new NoEncontradoException("No existe el vehículo con id=" + req.vehiculoId()));

        Usuario mecanico = usuarioRepository.findById(req.mecanicoAsignadoId())
                .orElseThrow(() -> new NoEncontradoException("No existe el mecánico con id=" + req.mecanicoAsignadoId()));

        if (!mecanico.isActivo() || mecanico.getRol() != Rol.MECANICO) {
            throw new ConflictoException("El empleado asignado debe tener rol MECANICO y estar activo.");
        }

        OrdenTrabajo orden = new OrdenTrabajo();
        orden.setVehiculo(vehiculo);
        orden.setMecanicoAsignado(mecanico);
        orden.setDescripcionIngreso(req.descripcionIngreso().trim());
        orden.setEstado(EstadoOrden.DIAGNOSTICO);
        orden.setViabilidadTecnica(Boolean.TRUE);

        BigDecimal manoObra = req.costoManoObra() != null ? req.costoManoObra() : BigDecimal.ZERO;
        orden.setCostoManoObra(manoObra);
        orden.setTotalOrden(manoObra);

        if (req.vendedorId() != null) {
            Usuario vendedor = usuarioRepository.findById(req.vendedorId())
                    .orElseThrow(() -> new NoEncontradoException("No existe el usuario vendedor con id=" + req.vendedorId()));
            orden.setVendedor(vendedor);
        } else if (actual != null) {
            orden.setVendedor(actual);
        }

        if (req.ordenPadreGarantiaId() != null) {
            OrdenTrabajo ordenPadre = buscarOrden(req.ordenPadreGarantiaId());
            if (!ordenPadre.getVehiculo().getId().equals(vehiculo.getId())) {
                throw new ConflictoException("La orden padre de garantía pertenece a otro vehículo.");
            }
            orden.setOrdenPadreGarantia(ordenPadre);
        }

        return mapearDtoConConteos(ordenRepository.saveAndFlush(orden), false);
    }

    @Transactional
    public OrdenTecnicoDto gestionarCronometro(Long id, CronometroRequest req) {
        OrdenTrabajo orden = buscarOrden(id);
        Usuario actual = obtenerUsuarioAutenticado();
        registrarActorEnSesionBd(actual);

        if (actual != null && actual.getRol() == Rol.MECANICO
                && !orden.getMecanicoAsignado().getId().equals(actual.getId())) {
            throw new AccessDeniedException("Solo el mecánico asignado puede controlar el cronómetro de esta orden.");
        }
        if (orden.getEstado() == EstadoOrden.ENTREGADA || orden.getEstado() == EstadoOrden.CANCELADA) {
            throw new ConflictoException("No se puede modificar el cronómetro de una orden cerrada (" + orden.getEstado() + ").");
        }

        String accion = req.accion().trim().toUpperCase(Locale.ROOT);
        LocalDateTime ahora = LocalDateTime.now();

        if ("INICIAR".equals(accion)) {
            if (!Boolean.TRUE.equals(orden.getCronometroActivo())) {
                orden.setCronometroActivo(Boolean.TRUE);
                orden.setCronometroInicioAt(ahora);
            }
        } else if ("PAUSAR".equals(accion)) {
            if (Boolean.TRUE.equals(orden.getCronometroActivo())) {
                int acumulado = orden.getTiempoTrabajadoMin() != null ? orden.getTiempoTrabajadoMin() : 0;
                if (orden.getCronometroInicioAt() != null) {
                    long transcurrido = Math.max(0, Duration.between(orden.getCronometroInicioAt(), ahora).toMinutes());
                    acumulado += (int) transcurrido;
                }
                orden.setTiempoTrabajadoMin(acumulado);
                orden.setCronometroActivo(Boolean.FALSE);
                orden.setCronometroInicioAt(null);
            }
        } else {
            throw new ConflictoException("Acción de cronómetro inválida. Use INICIAR o PAUSAR.");
        }

        return OrdenTecnicoDto.from(ordenRepository.saveAndFlush(orden));
    }

    @Transactional
    public OrdenTrabajoDto reasignarMecanico(Long id, Long nuevoMecanicoId) {
        Usuario actual = obtenerUsuarioAutenticado();
        if (actual != null && actual.getRol() != Rol.ADMINISTRADOR) {
            throw new AccessDeniedException("Solo un ADMINISTRADOR puede reasignar el mecánico de una orden.");
        }
        registrarActorEnSesionBd(actual);

        OrdenTrabajo orden = buscarOrden(id);
        if (orden.getEstado() == EstadoOrden.ENTREGADA || orden.getEstado() == EstadoOrden.CANCELADA) {
            throw new ConflictoException("No se puede reasignar mecánico en una orden " + orden.getEstado() + ".");
        }

        Usuario nuevoMecanico = usuarioRepository.findById(nuevoMecanicoId)
                .orElseThrow(() -> new NoEncontradoException("No existe el mecánico con id=" + nuevoMecanicoId));

        if (!nuevoMecanico.isActivo() || nuevoMecanico.getRol() != Rol.MECANICO) {
            throw new ConflictoException("El empleado seleccionado debe tener rol MECANICO y estar activo.");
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

    @Transactional
    public OrdenTrabajoDto actualizarManoObra(Long id, BigDecimal nuevaManoObra) {
        Usuario actual = obtenerUsuarioAutenticado();
        if (actual != null && actual.getRol() != Rol.ADMINISTRADOR) {
            throw new AccessDeniedException("Solo un ADMINISTRADOR puede modificar el costo de mano de obra.");
        }
        if (nuevaManoObra == null || nuevaManoObra.compareTo(BigDecimal.ZERO) < 0) {
            throw new ConflictoException("El costo de mano de obra es obligatorio y debe ser mayor o igual a 0.");
        }
        registrarActorEnSesionBd(actual);

        OrdenTrabajo orden = buscarOrden(id);
        if (orden.getEstado() == EstadoOrden.ENTREGADA || orden.getEstado() == EstadoOrden.CANCELADA) {
            throw new ConflictoException("No se puede modificar mano de obra en una orden " + orden.getEstado() + ".");
        }

        BigDecimal manoObraAnterior = orden.getCostoManoObra() != null ? orden.getCostoManoObra() : BigDecimal.ZERO;
        BigDecimal totalActual = orden.getTotalOrden() != null ? orden.getTotalOrden() : BigDecimal.ZERO;
        BigDecimal totalPiezas = totalActual.subtract(manoObraAnterior).max(BigDecimal.ZERO);

        orden.setCostoManoObra(nuevaManoObra);
        orden.setTotalOrden(totalPiezas.add(nuevaManoObra));

        return mapearDtoConConteos(ordenRepository.saveAndFlush(orden), false);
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
        OrdenTrabajo orden = buscarOrden(id);
        Usuario actual = obtenerUsuarioAutenticado();
        boolean esMecanico = actual != null && actual.getRol() == Rol.MECANICO;
        registrarActorEnSesionBd(actual);

        if (orden.getEstado() == EstadoOrden.ENTREGADA || orden.getEstado() == EstadoOrden.CANCELADA) {
            throw new ConflictoException("La orden está en estado " + orden.getEstado() + " y es de solo lectura.");
        }

        if (actual != null && actual.getRol() == Rol.MECANICO) {
            if (!orden.getMecanicoAsignado().getId().equals(actual.getId())) {
                throw new AccessDeniedException("Solo puedes gestionar las órdenes asignadas a tu usuario.");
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
                if (actual != null && actual.getRol() != Rol.ADMINISTRADOR) {
                    throw new AccessDeniedException("Solo un ADMINISTRADOR puede modificar el costo de mano de obra.");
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
                            "No se puede finalizar la orden porque existen " + piezasPendientes + " solicitud(es) de piezas pendientes de aprobación."
                    );
                }
                if (!garantiaRepository.existsByOrdenId(orden.getId())) {
                    throw new ConflictoException("Debe registrar el Checklist Técnico de calidad antes de finalizar la orden.");
                }
                yield EstadoOrden.FINALIZADA;
            }
            case FINALIZADA -> {
                if (!garantiaRepository.existsByOrdenId(orden.getId())) {
                    throw new ConflictoException("Debe emitir el certificado de garantía antes de entregar la orden.");
                }
                yield EstadoOrden.ENTREGADA;
            }
            default -> throw new ConflictoException("Transición de estado no permitida desde " + orden.getEstado());
        };

        orden.setEstado(siguiente);
        return mapearDtoConConteos(ordenRepository.saveAndFlush(orden), esMecanico);
    }

    @Transactional
    public OrdenTrabajoDto retrocederEstado(Long id) {
        Usuario actual = obtenerUsuarioAutenticado();
        if (actual != null && actual.getRol() != Rol.ADMINISTRADOR) {
            throw new AccessDeniedException("Solo un ADMINISTRADOR puede retroceder el estado de una orden.");
        }
        registrarActorEnSesionBd(actual);

        OrdenTrabajo orden = buscarOrden(id);
        EstadoOrden anterior = switch (orden.getEstado()) {
            case FINALIZADA -> EstadoOrden.EN_PROCESO;
            case EN_PROCESO -> EstadoOrden.PENDIENTE;
            case PENDIENTE -> EstadoOrden.DIAGNOSTICO;
            case DIAGNOSTICO -> throw new ConflictoException("La orden ya se encuentra en el estado inicial DIAGNOSTICO.");
            case ENTREGADA -> throw new ConflictoException("No se puede retroceder una orden que ya fue ENTREGADA.");
            case CANCELADA -> throw new ConflictoException("No se puede retroceder una orden que ya fue CANCELADA.");
        };

        orden.setEstado(anterior);
        return mapearDtoConConteos(ordenRepository.saveAndFlush(orden), false);
    }

    @Transactional
    public OrdenTrabajoDto cancelar(Long id, CancelarOrdenRequest req) {
        Usuario actual = obtenerUsuarioAutenticado();
        if (actual != null && actual.getRol() != Rol.ADMINISTRADOR) {
            throw new AccessDeniedException("Solo un ADMINISTRADOR puede cancelar una orden de trabajo.");
        }
        registrarActorEnSesionBd(actual);

        if (req == null || req.motivoCancelacion() == null || req.motivoCancelacion().trim().isEmpty()) {
            throw new ConflictoException("El motivo de cancelación es obligatorio.");
        }

        OrdenTrabajo orden = buscarOrden(id);
        if (orden.getEstado() == EstadoOrden.CANCELADA) {
            throw new ConflictoException("La orden ya se encuentra CANCELADA.");
        }
        if (orden.getEstado() == EstadoOrden.ENTREGADA) {
            throw new ConflictoException("No se puede cancelar una orden que ya fue ENTREGADA.");
        }

        orden.setEstado(EstadoOrden.CANCELADA);
        orden.setMotivoCancelacion(req.motivoCancelacion().trim());

        return mapearDtoConConteos(ordenRepository.saveAndFlush(orden), false);
    }

    private OrdenTrabajoDto mapearDtoConConteos(OrdenTrabajo o, boolean ocultarMontos) {
        int piezas = (o.getId() != null) ? ordenRepository.contarPiezasActivas(o.getId()) : 0;
        int checklist = (o.getId() != null && garantiaRepository.existsByOrdenId(o.getId())) ? 5 : 0;
        return OrdenTrabajoDto.from(o, ocultarMontos, piezas, checklist);
    }

    private void registrarActorEnSesionBd(Usuario actual) {
        if (actual != null && actual.getId() != null && entityManager != null) {
            entityManager.createNativeQuery("SELECT set_config('app.current_user_id', :uid, true)")
                    .setParameter("uid", actual.getId().toString())
                    .getSingleResult();
        }
    }

    private void validarRequisitosParaPendiente(OrdenTrabajo orden) {
        Usuario mec = orden.getMecanicoAsignado();
        if (mec == null || !mec.isActivo() || mec.getRol() != Rol.MECANICO) {
            throw new ConflictoException("Validación fallida: el mecánico asignado no está activo.");
        }
        if (!Boolean.TRUE.equals(orden.getViabilidadTecnica())) {
            throw new ConflictoException("Validación fallida: la orden no tiene viabilidad técnica aprobada.");
        }
        long sinStock = ordenRepository.contarPiezasSinStockSuficiente(orden.getId());
        if (sinStock > 0) {
            throw new ConflictoException("Validación fallida: hay " + sinStock + " pieza(s) solicitada(s) sin stock suficiente.");
        }
    }

    private OrdenTrabajo buscarOrden(Long id) {
        return ordenRepository.findById(id)
                .orElseThrow(() -> new NoEncontradoException("No existe la orden de trabajo con id=" + id));
    }

    private void validarAccesoLecturaMecanico(OrdenTrabajo orden) {
        Usuario actual = obtenerUsuarioAutenticado();
        if (actual != null && actual.getRol() == Rol.MECANICO
                && !orden.getMecanicoAsignado().getId().equals(actual.getId())) {
            throw new AccessDeniedException("No tienes permiso para consultar una orden asignada a otro mecánico.");
        }
    }

    private Usuario obtenerUsuarioAutenticado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        return usuarioRepository.findByCorreoOrUsername(auth.getName()).orElse(null);
    }
}