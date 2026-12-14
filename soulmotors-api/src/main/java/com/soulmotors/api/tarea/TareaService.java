package com.soulmotors.api.tarea;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.orden.EstadoOrden;
import com.soulmotors.api.orden.OrdenTrabajo;
import com.soulmotors.api.orden.OrdenTrabajoRepository;
import com.soulmotors.api.orden.OrdenTrabajoService;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

@Service
public class TareaService {

    private static final List<EstadoOrden> ESTADOS_ORDEN_TRANSFERIBLES = List.of(
            EstadoOrden.DIAGNOSTICO,
            EstadoOrden.PENDIENTE,
            EstadoOrden.EN_PROCESO
    );

    private final TareaRepository tareaRepository;
    private final UsuarioRepository usuarioRepository;
    private final OrdenTrabajoRepository ordenTrabajoRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public TareaService(TareaRepository tareaRepository,
                        UsuarioRepository usuarioRepository,
                        OrdenTrabajoRepository ordenTrabajoRepository) {
        this.tareaRepository = tareaRepository;
        this.usuarioRepository = usuarioRepository;
        this.ordenTrabajoRepository = ordenTrabajoRepository;
    }

    @Transactional(readOnly = true)
    public List<TareaDto> listar(EstadoTarea estado, PrioridadTarea prioridad, LocalDate fecha) {
        Usuario actual = obtenerUsuarioAutenticado();
        List<Tarea> tareas = (actual.getRol() == Rol.MECANICO)
                ? tareaRepository.findByAsignadoAIdOrderByFechaProgramadaAscIdDesc(actual.getId())
                : tareaRepository.findAllByOrderByFechaProgramadaDescIdDesc();

        return tareas.stream()
                .filter(t -> estado == null || t.getEstado() == estado)
                .filter(t -> prioridad == null || t.getPrioridad() == prioridad)
                .filter(t -> fecha == null || fecha.equals(t.getFechaProgramada()))
                .map(TareaDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TareaDto> listarMisTareas(EstadoTarea estado, LocalDate fecha) {
        Usuario actual = obtenerUsuarioAutenticado();
        return tareaRepository.findByAsignadoAIdOrderByFechaProgramadaAscIdDesc(actual.getId())
                .stream()
                .filter(t -> estado == null || t.getEstado() == estado)
                .filter(t -> fecha == null || fecha.equals(t.getFechaProgramada()))
                .sorted(Comparator.comparingInt(t -> t.getPrioridad().ordinal()))
                .map(TareaDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CargaEmpleadoDto> obtenerCargaMecanicos(LocalDate fecha, Long excluirUsuarioId) {
        LocalDate fechaConsulta = fecha != null ? fecha : LocalDate.now();
        List<Object[]> filas = tareaRepository.consultarCargaEmpleados(fechaConsulta, Rol.MECANICO.name(), excluirUsuarioId);

        return filas.stream().map(f -> new CargaEmpleadoDto(
                ((Number) f[0]).longValue(),
                (String) f[1],
                (String) f[2],
                ((Number) f[3]).longValue(),
                ((Number) f[4]).longValue(),
                ((Number) f[5]).longValue()
        )).toList();
    }

    @Transactional
    public TareaDto crear(CrearTareaRequest req) {
        Usuario actual = obtenerUsuarioAutenticado();
        registrarActorEnSesionBd(actual);

        LocalDate fecha = req.fechaProgramada() != null ? req.fechaProgramada() : LocalDate.now();
        Usuario asignadoA;

        if (req.asignadoAId() == null) {
            CargaEmpleadoDto menorCarga = obtenerMenorCargaDisponible(fecha, null);
            asignadoA = usuarioRepository.findById(menorCarga.usuarioId())
                    .orElseThrow(() -> new NoEncontradoException("No se encontró el mecánico recomendado."));
        } else {
            asignadoA = usuarioRepository.findById(req.asignadoAId())
                    .orElseThrow(() -> new NoEncontradoException("No existe el usuario asignado con id=" + req.asignadoAId()));
            if (!asignadoA.isActivo() || asignadoA.getRol() != Rol.MECANICO) {
                throw new ConflictoException("La tarea solo puede asignarse a un MECANICO activo.");
            }
        }

        Tarea tarea = new Tarea();
        tarea.setAsignadoA(asignadoA);
        tarea.setCreadoPor(actual);
        tarea.setTitulo(req.titulo().trim());
        tarea.setDescripcion(req.descripcion() != null ? req.descripcion().trim() : null);
        tarea.setPrioridad(req.prioridad() != null ? req.prioridad() : PrioridadTarea.MEDIA);
        tarea.setEstado(EstadoTarea.PENDIENTE);
        tarea.setFechaProgramada(fecha);

        if (req.ordenId() != null) {
            OrdenTrabajo orden = ordenTrabajoRepository.findById(req.ordenId())
                    .orElseThrow(() -> new NoEncontradoException("No existe la orden de trabajo con id=" + req.ordenId()));
            tarea.setOrden(orden);
        }

        return TareaDto.from(tareaRepository.save(tarea));
    }

    @Transactional
    public TareaDto avanzarEstado(Long id) {
        Usuario actual = obtenerUsuarioAutenticado();
        registrarActorEnSesionBd(actual);
        Tarea tarea = buscarTareaConBloqueo(id);

        boolean esTitular = tarea.getAsignadoA() != null && tarea.getAsignadoA().getId().equals(actual.getId());
        if (!esTitular && actual.getRol() != Rol.ADMINISTRADOR) {
            throw new AccessDeniedException("Solo el titular asignado a la tarea puede avanzar su estado.");
        }

        EstadoTarea siguiente = switch (tarea.getEstado()) {
            case PENDIENTE -> EstadoTarea.EN_PROCESO;
            case EN_PROCESO -> EstadoTarea.COMPLETADA;
            case COMPLETADA -> throw new ConflictoException("La tarea ya se encuentra COMPLETADA.");
            case CANCELADA -> throw new ConflictoException("No se puede avanzar una tarea CANCELADA.");
        };

        tarea.setEstado(siguiente);
        return TareaDto.from(tareaRepository.saveAndFlush(tarea));
    }

    @Transactional
    public TareaDto cancelar(Long id) {
        Usuario actual = obtenerUsuarioAutenticado();
        registrarActorEnSesionBd(actual);
        Tarea tarea = buscarTareaConBloqueo(id);

        if (tarea.getEstado() == EstadoTarea.COMPLETADA) {
            throw new ConflictoException("No se puede cancelar una tarea que ya fue COMPLETADA.");
        }
        if (tarea.getEstado() == EstadoTarea.CANCELADA) {
            throw new ConflictoException("La tarea ya se encuentra CANCELADA.");
        }

        tarea.setEstado(EstadoTarea.CANCELADA);
        return TareaDto.from(tareaRepository.saveAndFlush(tarea));
    }

    @Transactional
    public TareaDto transferirAutomatico(Long id) {
        Usuario actual = obtenerUsuarioAutenticado();
        registrarActorEnSesionBd(actual);
        Tarea tarea = buscarTareaConBloqueo(id);

        if (tarea.getEstado() == EstadoTarea.COMPLETADA || tarea.getEstado() == EstadoTarea.CANCELADA) {
            throw new ConflictoException("Solo se pueden transferir tareas en estado PENDIENTE o EN_PROCESO.");
        }

        Long excluirId = tarea.getAsignadoA() != null ? tarea.getAsignadoA().getId() : null;
        CargaEmpleadoDto menorCarga = obtenerMenorCargaDisponible(tarea.getFechaProgramada(), excluirId);

        Usuario receptor = usuarioRepository.findById(menorCarga.usuarioId())
                .orElseThrow(() -> new NoEncontradoException("No existe el mecánico receptor con id=" + menorCarga.usuarioId()));

        tarea.setReasignadoDe(tarea.getAsignadoA());
        tarea.setAsignadoA(receptor);
        return TareaDto.from(tareaRepository.saveAndFlush(tarea));
    }

    @Transactional
    public ResultadoTransferenciaDto transferirPorInasistencia(TransferirTareasRequest req) {
        Usuario actual = obtenerUsuarioAutenticado();
        if (actual.getRol() != Rol.ADMINISTRADOR) {
            throw new AccessDeniedException("Solo un ADMINISTRADOR puede transferir carga por inasistencia.");
        }
        registrarActorEnSesionBd(actual);

        Usuario ausente = usuarioRepository.findById(req.empleadoAusenteId())
                .orElseThrow(() -> new NoEncontradoException("No existe el empleado con id=" + req.empleadoAusenteId()));

        LocalDate fecha = req.fecha() != null ? req.fecha() : LocalDate.now();
        List<EstadoTarea> estadosActivos = List.of(EstadoTarea.PENDIENTE, EstadoTarea.EN_PROCESO);

        List<Tarea> tareasActivas = tareaRepository.findActivasPorAsignadoYFechaForUpdate(
                ausente.getId(), fecha, estadosActivos);

        List<OrdenTrabajo> ordenesActivas = List.of();
        if (req.incluirOrdenesTrabajo()) {
            OrdenTrabajoService.adquirirLockCronometroMecanico(entityManager, ausente.getId());
            ordenesActivas = ordenTrabajoRepository.findActivasPorMecanicoForUpdate(
                    ausente.getId(), ESTADOS_ORDEN_TRANSFERIBLES);
        }

        if (tareasActivas.isEmpty() && ordenesActivas.isEmpty()) {
            throw new ConflictoException("El mecánico " + ausente.getNombre() + " no tiene tareas ni órdenes activas para transferir.");
        }

        CargaEmpleadoDto menorCarga = obtenerMenorCargaDisponible(fecha, ausente.getId());
        Usuario receptor = usuarioRepository.findById(menorCarga.usuarioId())
                .orElseThrow(() -> new NoEncontradoException("No existe el mecánico receptor con id=" + menorCarga.usuarioId()));

        if (!receptor.isActivo() || receptor.getRol() != Rol.MECANICO) {
            throw new ConflictoException("El mecánico receptor debe tener rol MECANICO y estar activo.");
        }

        List<Tarea> tareasGuardadas = List.of();
        if (!tareasActivas.isEmpty()) {
            for (Tarea t : tareasActivas) {
                t.setReasignadoDe(t.getAsignadoA());
                t.setAsignadoA(receptor);
            }
            tareasGuardadas = tareaRepository.saveAllAndFlush(tareasActivas);
        }

        if (!ordenesActivas.isEmpty()) {
            LocalDateTime ahoraUtc = OrdenTrabajoService.ahoraUtc();
            for (OrdenTrabajo ot : ordenesActivas) {
                if (ot.getMecanicoAsignado() == null
                        || !ot.getMecanicoAsignado().getId().equals(receptor.getId())) {
                    OrdenTrabajoService.detenerCronometroSiActivo(ot, ahoraUtc);
                }
                ot.setMecanicoAsignado(receptor);
            }
            ordenTrabajoRepository.saveAllAndFlush(ordenesActivas);
        }

        return new ResultadoTransferenciaDto(
                ausente.getId(),
                ausente.getNombre(),
                receptor.getId(),
                receptor.getNombre(),
                tareasGuardadas.size(),
                ordenesActivas.size(),
                tareasGuardadas.stream().map(TareaDto::from).toList()
        );
    }

    private CargaEmpleadoDto obtenerMenorCargaDisponible(LocalDate fecha, Long excluirUsuarioId) {
        List<CargaEmpleadoDto> candidatos = obtenerCargaMecanicos(fecha, excluirUsuarioId);
        if (candidatos.isEmpty()) {
            throw new ConflictoException("No hay mecánicos activos disponibles para recibir la asignación.");
        }
        return candidatos.get(0);
    }

    private Tarea buscarTareaConBloqueo(Long id) {
        return tareaRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NoEncontradoException("No existe la tarea con id=" + id));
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

    private void registrarActorEnSesionBd(Usuario usuario) {
        if (usuario != null && usuario.getId() != null && entityManager != null) {
            entityManager.createNativeQuery("SELECT set_config('app.current_user_id', :uid, true)")
                    .setParameter("uid", String.valueOf(usuario.getId()))
                    .getSingleResult();
        }
    }
}