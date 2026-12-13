package com.soulmotors.api.cita;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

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
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Service
public class CitaService {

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
        if (fecha != null) {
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
        return CitaDto.from(buscarCita(id));
    }

    @Transactional
    public CitaDto crear(CitaRequest req) {
        Usuario actor = obtenerUsuarioAutenticadoRequerido();
        registrarActorEnSesionBd(actor);

        Cliente cliente = clienteRepository.findById(req.clienteId())
                .orElseThrow(() -> new NoEncontradoException("No existe el cliente con id " + req.clienteId()));

        Vehiculo vehiculo = resolverVehiculo(req.vehiculoId(), cliente.getId());
        String clienteNombre = resolverClienteNombre(req.cliente(), cliente);
        String moto = Normalizar.texto(req.moto());
        String placa = normalizarPlaca(req.placa());
        EstadoCita estado = parsearEstado(req.estado(), EstadoCita.PROGRAMADA);
        String observaciones = Normalizar.opcional(req.observaciones());

        Cita cita = new Cita(
                cliente,
                vehiculo,
                clienteNombre,
                req.fecha(),
                req.hora(),
                moto,
                placa,
                estado,
                observaciones
        );

        return CitaDto.from(citaRepository.saveAndFlush(cita));
    }

    @Transactional
    public CitaDto actualizar(Long id, CitaRequest req) {
        Usuario actor = obtenerUsuarioAutenticadoRequerido();
        registrarActorEnSesionBd(actor);

        Cita cita = buscarCita(id);
        Cliente cliente = clienteRepository.findById(req.clienteId())
                .orElseThrow(() -> new NoEncontradoException("No existe el cliente con id " + req.clienteId()));

        Vehiculo vehiculo = resolverVehiculo(req.vehiculoId(), cliente.getId());
        cita.setCliente(cliente);
        cita.setVehiculo(vehiculo);
        cita.setClienteNombre(resolverClienteNombre(req.cliente(), cliente));
        cita.setFecha(req.fecha());
        cita.setHora(req.hora());
        cita.setMoto(Normalizar.texto(req.moto()));
        cita.setPlaca(normalizarPlaca(req.placa()));
        if (req.estado() != null && !req.estado().isBlank()) {
            cita.setEstado(parsearEstado(req.estado(), cita.getEstado()));
        }
        if (req.observaciones() != null) {
            cita.setObservaciones(Normalizar.opcional(req.observaciones()));
        }

        return CitaDto.from(citaRepository.saveAndFlush(cita));
    }

    @Transactional
    public CitaDto cambiarEstado(Long id, ActualizarEstadoCitaRequest req) {
        Usuario actor = obtenerUsuarioAutenticadoRequerido();
        registrarActorEnSesionBd(actor);

        Cita cita = buscarCita(id);
        EstadoCita nuevoEstado = parsearEstado(req.estado(), null);
        if (cita.getEstado() == EstadoCita.COMPLETADA && nuevoEstado == EstadoCita.CANCELADA) {
            throw new ConflictoException("No se puede cancelar una cita que ya fue COMPLETADA.");
        }

        cita.setEstado(nuevoEstado);
        if (req.observaciones() != null) {
            cita.setObservaciones(Normalizar.opcional(req.observaciones()));
        }

        return CitaDto.from(citaRepository.saveAndFlush(cita));
    }

    @Transactional
    public void eliminar(Long id) {
        Usuario actor = obtenerUsuarioAutenticadoRequerido();
        registrarActorEnSesionBd(actor);

        Cita cita = buscarCita(id);
        citaRepository.delete(cita);
        citaRepository.flush();
    }

    private Cita buscarCita(Long id) {
        return citaRepository.findConDetalleById(id)
                .orElseThrow(() -> new NoEncontradoException("No existe la cita con id " + id));
    }

    private Vehiculo resolverVehiculo(Long vehiculoId, Long clienteId) {
        if (vehiculoId == null) {
            return null;
        }
        Vehiculo vehiculo = vehiculoRepository.findById(vehiculoId)
                .orElseThrow(() -> new NoEncontradoException("No existe el vehículo con id " + vehiculoId));
        if (vehiculo.getCliente() != null && !vehiculo.getCliente().getId().equals(clienteId)) {
            throw new ConflictoException("El vehículo con id " + vehiculoId + " no pertenece al cliente seleccionado.");
        }
        return vehiculo;
    }

    private static String resolverClienteNombre(String nombrePayload, Cliente cliente) {
        String limpio = Normalizar.opcional(nombrePayload);
        if (limpio != null) {
            return limpio;
        }
        return Normalizar.texto(cliente.getNombre());
    }

    private static String normalizarPlaca(String placa) {
        String limpia = Normalizar.texto(placa);
        return limpia != null ? limpia.toUpperCase(Locale.ROOT) : null;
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
                    "Estado de cita inválido: " + estadoRaw + ". Valores permitidos: PROGRAMADA, CONFIRMADA, EN_ATENCION, COMPLETADA, CANCELADA.");
        }
    }

    private Usuario obtenerUsuarioAutenticadoRequerido() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Sesión no autenticada.");
        }
        String identificador = auth.getName();
        if (identificador == null || identificador.isBlank()) {
            throw new AccessDeniedException("Usuario autenticado inválido.");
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
