package com.soulmotors.api.cita;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.soulmotors.api.cita.dto.ActualizarEstadoCitaRequest;
import com.soulmotors.api.cita.dto.CitaDto;
import com.soulmotors.api.cita.dto.CitaRequest;
import com.soulmotors.api.cliente.Cliente;
import com.soulmotors.api.cliente.ClienteRepository;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.common.Normalizar;
import com.soulmotors.api.moto.Vehiculo;
import com.soulmotors.api.moto.VehiculoRepository;
import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Service
public class CitaService {

    private static final Pattern PATRON_PLACA = Pattern.compile("^[A-Z]{3}[0-9]{2}[A-Z0-9]$");
    private static final String INDICE_CITA_ACTIVA_UNICA = "uq_cita_activa_placa_fecha_hora";
    private static final Set<EstadoCita> ESTADOS_PERMITIDOS_MECANICO = Set.of(
            EstadoCita.EN_ATENCION,
            EstadoCita.COMPLETADA
    );

    private final CitaRepository citaRepository;
    private final ClienteRepository clienteRepository;
    private final VehiculoRepository vehiculoRepository;
    private final UsuarioRepository usuarioRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public CitaService(CitaRepository citaRepository,
                       ClienteRepository clienteRepository,
                       VehiculoRepository vehiculoRepository,
                       UsuarioRepository usuarioRepository) {
        this.citaRepository = citaRepository;
        this.clienteRepository = clienteRepository;
        this.vehiculoRepository = vehiculoRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional(readOnly = true)
    public List<CitaDto> listar(LocalDate fecha, Long clienteId) {
        List<Cita> lista;
        if (fecha != null && clienteId != null) {
            lista = citaRepository.findByFechaAndClienteIdOrderByHoraAscIdAsc(fecha, clienteId);
        } else if (fecha != null) {
            lista = citaRepository.findByFechaOrderByHoraAscIdAsc(fecha);
        } else if (clienteId != null) {
            lista = citaRepository.findByClienteIdOrderByFechaDescHoraDescIdDesc(clienteId);
        } else {
            lista = citaRepository.findAllByOrderByFechaAscHoraAscIdAsc();
        }
        return lista.stream().map(CitaDto::from).toList();
    }

    @Transactional(readOnly = true)
    public CitaDto obtener(Long id) {
        return CitaDto.from(buscarCitaDetalle(id));
    }

    @Transactional
    public CitaDto crear(CitaRequest req) {
        Usuario actor = obtenerUsuarioAutenticadoRequerido();
        verificarPermisoEscrituraGeneral(actor);
        registrarActorEnSesionBd(actor);

        Cliente cliente = clienteRepository.findById(req.clienteId())
                .orElseThrow(() -> new NoEncontradoException("No existe el cliente con id " + req.clienteId()));

        Vehiculo vehiculo = resolverVehiculo(req.vehiculoId(), cliente.getId());
        String clienteNombre = resolverClienteNombre(req.cliente(), cliente);
        String moto = resolverMoto(req.moto(), vehiculo);
        String placa = resolverPlaca(req.placa(), vehiculo);
        String observaciones = Normalizar.opcional(req.observaciones());
        LocalTime horaNormalizada = normalizarHora(req.hora());

        verificarSinCitaActivaEnHorario(placa, req.fecha(), horaNormalizada, null);

        Cita cita = new Cita(
                cliente,
                vehiculo,
                clienteNombre,
                req.fecha(),
                horaNormalizada,
                moto,
                placa,
                EstadoCita.PROGRAMADA,
                observaciones
        );

        try {
            return CitaDto.from(citaRepository.saveAndFlush(cita));
        } catch (DataIntegrityViolationException ex) {
            if (esViolacionDuplicidadCita(ex)) {
                throw new ConflictoException(
                        "Ya existe una cita activa para la placa " + placa + " el " + req.fecha() + " a las " + horaNormalizada + ".");
            }
            throw ex;
        }
    }

    @Transactional
    public CitaDto actualizar(Long id, CitaRequest req) {
        Usuario actor = obtenerUsuarioAutenticadoRequerido();
        verificarPermisoEscrituraGeneral(actor);
        registrarActorEnSesionBd(actor);

        Cliente cliente = clienteRepository.findById(req.clienteId())
                .orElseThrow(() -> new NoEncontradoException("No existe el cliente con id " + req.clienteId()));

        Vehiculo vehiculo = resolverVehiculo(req.vehiculoId(), cliente.getId());
        String moto = resolverMoto(req.moto(), vehiculo);
        String placa = resolverPlaca(req.placa(), vehiculo);
        LocalTime horaNormalizada = normalizarHora(req.hora());

        Cita cita = buscarCitaParaActualizar(id);
        verificarHistorialEditable(cita);

        EstadoCita nuevoEstado = cita.getEstado();
        if (req.estado() != null && !req.estado().isBlank()) {
            nuevoEstado = parsearEstado(req.estado(), cita.getEstado());
            validarTransicionEstado(cita.getEstado(), nuevoEstado, actor);
        }

        if (nuevoEstado != EstadoCita.CANCELADA) {
            verificarSinCitaActivaEnHorario(placa, req.fecha(), horaNormalizada, cita.getId());
        }

        cita.setEstado(nuevoEstado);
        cita.setCliente(cliente);
        cita.setVehiculo(vehiculo);
        cita.setClienteNombre(resolverClienteNombre(req.cliente(), cliente));
        cita.setFecha(req.fecha());
        cita.setHora(horaNormalizada);
        cita.setMoto(moto);
        cita.setPlaca(placa);
        if (req.observaciones() != null) {
            cita.setObservaciones(Normalizar.opcional(req.observaciones()));
        }

        try {
            return CitaDto.from(citaRepository.saveAndFlush(cita));
        } catch (DataIntegrityViolationException ex) {
            if (esViolacionDuplicidadCita(ex)) {
                throw new ConflictoException(
                        "Ya existe una cita activa para la placa " + placa + " el " + req.fecha() + " a las " + horaNormalizada + ".");
            }
            throw ex;
        }
    }

    @Transactional
    public CitaDto cambiarEstado(Long id, ActualizarEstadoCitaRequest req) {
        Usuario actor = obtenerUsuarioAutenticadoRequerido();
        if (actor.getRol() == Rol.GERENTE) {
            throw new AccessDeniedException("El rol GERENTE tiene permisos de solo lectura sobre citas.");
        }
        registrarActorEnSesionBd(actor);

        Cita cita = buscarCitaParaActualizar(id);
        EstadoCita nuevoEstado = parsearEstado(req.estado(), null);
        validarTransicionEstado(cita.getEstado(), nuevoEstado, actor);

        cita.setEstado(nuevoEstado);
        if (req.observaciones() != null) {
            cita.setObservaciones(Normalizar.opcional(req.observaciones()));
        }

        return CitaDto.from(citaRepository.saveAndFlush(cita));
    }

    @Transactional
    public void eliminar(Long id) {
        Usuario actor = obtenerUsuarioAutenticadoRequerido();
        if (actor.getRol() != Rol.ADMINISTRADOR) {
            throw new AccessDeniedException("Solo el rol ADMINISTRADOR puede eliminar citas.");
        }
        registrarActorEnSesionBd(actor);

        Cita cita = buscarCitaParaActualizar(id);
        if (cita.getEstado() == EstadoCita.COMPLETADA || cita.getEstado() == EstadoCita.EN_ATENCION) {
            throw new ConflictoException(
                    "No se puede eliminar una cita en estado " + cita.getEstado().name() + " para preservar el historial operativo.");
        }

        citaRepository.delete(cita);
        citaRepository.flush();
    }

    private static LocalTime normalizarHora(LocalTime hora) {
        return hora != null ? hora.truncatedTo(ChronoUnit.MINUTES) : null;
    }

    private Cita buscarCitaDetalle(Long id) {
        return citaRepository.findConDetalleById(id)
                .orElseThrow(() -> new NoEncontradoException("No existe la cita con id " + id));
    }

    private Cita buscarCitaParaActualizar(Long id) {
        return citaRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NoEncontradoException("No existe la cita con id " + id));
    }

    private void verificarSinCitaActivaEnHorario(String placa, LocalDate fecha, LocalTime hora, Long citaIdExcluir) {
        boolean hayDuplicada = (citaIdExcluir == null)
                ? citaRepository.existsByPlacaIgnoreCaseAndFechaAndHoraAndEstadoNot(
                        placa, fecha, hora, EstadoCita.CANCELADA)
                : citaRepository.existsByPlacaIgnoreCaseAndFechaAndHoraAndEstadoNotAndIdNot(
                        placa, fecha, hora, EstadoCita.CANCELADA, citaIdExcluir);
        if (hayDuplicada) {
            throw new ConflictoException(
                    "Ya existe una cita activa para la placa " + placa + " el " + fecha + " a las " + hora + ".");
        }
    }

    private static boolean esViolacionDuplicidadCita(DataIntegrityViolationException ex) {
        Throwable actual = ex;
        while (actual != null) {
            if (actual instanceof ConstraintViolationException cve) {
                String constraint = cve.getConstraintName();
                if (constraint != null
                        && constraint.toLowerCase(Locale.ROOT).contains(INDICE_CITA_ACTIVA_UNICA)) {
                    return true;
                }
            }
            if (actual instanceof SQLException sqlEx && "23505".equals(sqlEx.getSQLState())) {
                String msg = sqlEx.getMessage();
                if (msg != null && msg.toLowerCase(Locale.ROOT).contains(INDICE_CITA_ACTIVA_UNICA)) {
                    return true;
                }
            }
            actual = actual.getCause();
        }
        return false;
    }

    private static void verificarHistorialEditable(Cita cita) {
        if (cita.getEstado() == EstadoCita.COMPLETADA || cita.getEstado() == EstadoCita.CANCELADA) {
            throw new ConflictoException(
                    "No se pueden modificar los datos de una cita en estado " + cita.getEstado().name() + ".");
        }
    }

    private static void verificarPermisoEscrituraGeneral(Usuario actor) {
        if (actor.getRol() != Rol.ADMINISTRADOR && actor.getRol() != Rol.VENDEDOR) {
            throw new AccessDeniedException("El rol " + actor.getRol() + " no tiene permisos para crear o editar datos de citas.");
        }
    }

    private static void validarTransicionEstado(EstadoCita actual, EstadoCita nuevo, Usuario actor) {
        if (actor.getRol() == Rol.MECANICO && !ESTADOS_PERMITIDOS_MECANICO.contains(nuevo)) {
            throw new AccessDeniedException("El rol MECANICO solo puede operar sobre estados EN_ATENCION o COMPLETADA.");
        }
        if (actual == EstadoCita.COMPLETADA || actual == EstadoCita.CANCELADA) {
            throw new ConflictoException("No se puede modificar una cita que ya est\u00e1 " + actual.name() + ".");
        }
        if (actual == nuevo) {
            return;
        }

        boolean transicionValida = switch (actual) {
            case PROGRAMADA -> nuevo == EstadoCita.CONFIRMADA
                    || nuevo == EstadoCita.EN_ATENCION
                    || nuevo == EstadoCita.CANCELADA;
            case CONFIRMADA -> nuevo == EstadoCita.EN_ATENCION
                    || nuevo == EstadoCita.CANCELADA;
            case EN_ATENCION -> nuevo == EstadoCita.COMPLETADA
                    || nuevo == EstadoCita.CANCELADA;
            case COMPLETADA, CANCELADA -> false;
        };

        if (!transicionValida) {
            throw new ConflictoException("Transici\u00f3n de estado inv\u00e1lida de " + actual.name() + " a " + nuevo.name() + ".");
        }
    }

    private Vehiculo resolverVehiculo(Long vehiculoId, Long clienteId) {
        if (vehiculoId == null) {
            return null;
        }
        Vehiculo vehiculo = vehiculoRepository.findById(vehiculoId)
                .orElseThrow(() -> new NoEncontradoException("No existe el veh\u00edculo con id " + vehiculoId));
        if (vehiculo.getCliente() != null && !vehiculo.getCliente().getId().equals(clienteId)) {
            throw new ConflictoException("El veh\u00edculo con id " + vehiculoId + " no pertenece al cliente seleccionado.");
        }
        return vehiculo;
    }

    private static String resolverClienteNombre(String nombrePayload, Cliente cliente) {
        String nombreReal = Normalizar.texto(cliente.getNombre());
        String limpio = Normalizar.opcional(nombrePayload);
        if (limpio != null && !limpio.equalsIgnoreCase(nombreReal)) {
            throw new ConflictoException("El nombre del cliente no coincide con el cliente seleccionado.");
        }
        return nombreReal;
    }

    private static String resolverMoto(String motoPayload, Vehiculo vehiculo) {
        if (vehiculo != null) {
            String motoVehiculo = Normalizar.texto(vehiculo.getMarca() + " " + vehiculo.getModelo());
            String limpio = Normalizar.opcional(motoPayload);
            if (limpio != null && !limpio.equalsIgnoreCase(motoVehiculo)) {
                throw new ConflictoException("La motocicleta indicada no coincide con el veh\u00edculo registrado vinculado.");
            }
            return motoVehiculo;
        }
        String motoTexto = Normalizar.texto(motoPayload);
        if (motoTexto == null || motoTexto.isBlank()) {
            throw new IllegalArgumentException("La descripci\u00f3n de la moto es obligatoria.");
        }
        return motoTexto;
    }

    private static String resolverPlaca(String placaPayload, Vehiculo vehiculo) {
        if (vehiculo != null) {
            String placaVehiculo = normalizarYValidarPlaca(vehiculo.getPlaca());
            String limpio = Normalizar.opcional(placaPayload);
            if (limpio != null) {
                String placaNormalizada = normalizarYValidarPlaca(limpio);
                if (!placaNormalizada.equals(placaVehiculo)) {
                    throw new ConflictoException("La placa indicada no coincide con la del veh\u00edculo registrado vinculado.");
                }
            }
            return placaVehiculo;
        }
        return normalizarYValidarPlaca(placaPayload);
    }

    private static String normalizarYValidarPlaca(String placaRaw) {
        String limpia = Normalizar.placa(placaRaw);
        if (limpia == null || !PATRON_PLACA.matcher(limpia).matches()) {
            throw new IllegalArgumentException("Formato de placa inv\u00e1lido (ej: ABC12D o ABC123).");
        }
        return limpia;
    }

    private static EstadoCita parsearEstado(String estadoRaw, EstadoCita valorPorDefecto) {
        if (estadoRaw == null || estadoRaw.isBlank()) {
            if (valorPorDefecto != null) {
                return valorPorDefecto;
            }
            throw new IllegalArgumentException("El estado de la cita es obligatorio.");
        }
        try {
            return EstadoCita.valueOf(estadoRaw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "Estado de cita inv\u00e1lido: " + estadoRaw + ". Valores permitidos: PROGRAMADA, CONFIRMADA, EN_ATENCION, COMPLETADA, CANCELADA.");
        }
    }

    private Usuario obtenerUsuarioAutenticadoRequerido() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Sesi\u00f3n no autenticada.");
        }
        String identificador = auth.getName();
        if (identificador == null || identificador.isBlank()) {
            throw new AccessDeniedException("Usuario autenticado inv\u00e1lido.");
        }
        return usuarioRepository.findByCorreoOrUsername(identificador.trim())
                .orElseThrow(() -> new AccessDeniedException("Usuario autenticado no encontrado en base de datos."));
    }

    private void registrarActorEnSesionBd(Usuario actual) {
        if (actual != null && actual.getId() != null && entityManager != null) {
            entityManager.createNativeQuery("SELECT set_config('app.current_user_id', :uid, true)")
                    .setParameter("uid", actual.getId().toString())
                    .getSingleResult();
        }
    }
}
