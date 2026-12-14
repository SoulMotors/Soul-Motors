package com.soulmotors.api.garantia;

import com.soulmotors.api.auditoria.AuditoriaSesionBd;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.orden.EstadoOrden;
import com.soulmotors.api.orden.OrdenTrabajo;
import com.soulmotors.api.orden.OrdenTrabajoRepository;
import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
public class GarantiaOrdenService {

    private final GarantiaOrdenRepository garantiaRepository;
    private final OrdenTrabajoRepository ordenRepository;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaSesionBd auditoriaSesionBd;

    public GarantiaOrdenService(GarantiaOrdenRepository garantiaRepository,
                                OrdenTrabajoRepository ordenRepository,
                                UsuarioRepository usuarioRepository,
                                AuditoriaSesionBd auditoriaSesionBd) {
        this.garantiaRepository = garantiaRepository;
        this.ordenRepository = ordenRepository;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaSesionBd = auditoriaSesionBd;
    }

    @Transactional(readOnly = true)
    public GarantiaDto obtenerPorOrden(Long ordenId) {
        OrdenTrabajo orden = ordenRepository.findById(ordenId)
                .orElseThrow(() -> new NoEncontradoException("No existe la orden de trabajo con id=" + ordenId));

        validarTitularidadMecanico(
                orden,
                "No tienes permiso para consultar la garant\u00eda de una orden asignada a otro mec\u00e1nico."
        );

        GarantiaOrden garantia = garantiaRepository.findByOrdenId(ordenId)
                .orElseThrow(() -> new NoEncontradoException("La orden id=" + ordenId + " a\u00fan no tiene certificado de garant\u00eda."));
        return GarantiaDto.from(garantia);
    }

    /**
     * Validaci\u00f3n centralizada y reutilizable (BUG-02) para finalizar, cobrar o entregar una orden.
     * Puede invocarse desde OrdenTrabajoService y CajaFinanzasService para garantizar consistencia.
     */
    @Transactional(readOnly = true)
    public void validarChecklistYGarantiaCompletos(Long ordenId, String accion) {
        GarantiaOrden garantia = garantiaRepository.findByOrdenId(ordenId)
                .orElseThrow(() -> new ConflictoException(
                        "Debe registrar el Checklist T\u00e9cnico de calidad y los datos de garant\u00eda antes de " + accion + " la orden."
                ));
        validarChecklistYGarantiaCompletos(garantia, accion);
    }

    public static void validarChecklistYGarantiaCompletos(GarantiaOrden garantia, String accion) {
        if (garantia == null) {
            throw new ConflictoException(
                    "Debe registrar el Checklist T\u00e9cnico de calidad y los datos de garant\u00eda antes de " + accion + " la orden."
            );
        }
        if (contarChecklistAprobados(garantia) < 5) {
            throw new ConflictoException(
                    "Los 5 par\u00e1metros del Checklist T\u00e9cnico deben estar aprobados antes de " + accion + " la orden."
            );
        }
        if (garantia.getKmEntrega() == null || garantia.getKmEntrega() < 0) {
            throw new ConflictoException(
                    "Debe registrar un kilometraje de entrega v\u00e1lido en la garant\u00eda antes de " + accion + " la orden."
            );
        }
        if (garantia.getDiasCobertura() == null || garantia.getDiasCobertura() <= 0
                || garantia.getFechaVencimiento() == null) {
            throw new ConflictoException(
                    "Debe registrar una vigencia v\u00e1lida de garant\u00eda (d\u00edas de cobertura y fecha de vencimiento) antes de " + accion + " la orden."
            );
        }
        if (garantia.getKmLimiteCobertura() == null || garantia.getKmLimiteCobertura() < garantia.getKmEntrega()) {
            throw new ConflictoException(
                    "El kilometraje l\u00edmite de cobertura debe ser mayor o igual al kilometraje de entrega."
            );
        }
    }

    public static int contarChecklistAprobados(GarantiaOrden g) {
        if (g == null) {
            return 0;
        }
        int total = 0;
        if (Boolean.TRUE.equals(g.getChkTorqueSeguridad())) total++;
        if (Boolean.TRUE.equals(g.getChkFrenosTransmision())) total++;
        if (Boolean.TRUE.equals(g.getChkSistemaElectrico())) total++;
        if (Boolean.TRUE.equals(g.getChkEstanqueidadEmpaques())) total++;
        if (Boolean.TRUE.equals(g.getChkPruebaRutaAprobada())) total++;
        return total;
    }

    @Transactional
    public GarantiaDto registrarChecklistYGarantia(Long ordenId, EmitirGarantiaRequest req) {
        OrdenTrabajo orden = ordenRepository.findByIdForUpdate(ordenId)
                .orElseThrow(() -> new NoEncontradoException("No existe la orden de trabajo con id=" + ordenId));

        Usuario actual = validarTitularidadMecanico(
                orden,
                "Solo el mec\u00e1nico asignado o un administrador puede registrar el checklist."
        );
        auditoriaSesionBd.registrarActor(actual);

        if (orden.getEstado() == EstadoOrden.ENTREGADA || orden.getEstado() == EstadoOrden.CANCELADA) {
            throw new ConflictoException("No se puede modificar el checklist de una orden en estado " + orden.getEstado());
        }

        if (garantiaRepository.existsByOrdenId(ordenId)) {
            throw new ConflictoException(
                    "La orden id=" + ordenId + " ya cuenta con un certificado de garant\u00eda registrado y no puede recertificarse."
            );
        }

        boolean todosAprobados = Boolean.TRUE.equals(req.chkTorqueSeguridad())
                && Boolean.TRUE.equals(req.chkFrenosTransmision())
                && Boolean.TRUE.equals(req.chkSistemaElectrico())
                && Boolean.TRUE.equals(req.chkEstanqueidadEmpaques())
                && Boolean.TRUE.equals(req.chkPruebaRutaAprobada());

        if (!todosAprobados) {
            throw new ConflictoException("Todos los 5 par\u00e1metros del Checklist T\u00e9cnico deben estar aprobados para emitir garant\u00eda.");
        }

        if (req.kmLimiteCobertura() < req.kmEntrega()) {
            throw new ConflictoException("El kilometraje l\u00edmite de cobertura debe ser mayor o igual al km de entrega.");
        }

        int dias = (req.diasCobertura() != null) ? req.diasCobertura() : 30;

        GarantiaOrden garantia = new GarantiaOrden();
        garantia.setOrden(orden);
        garantia.setKmEntrega(req.kmEntrega());
        garantia.setDiasCobertura(dias);
        garantia.setKmLimiteCobertura(req.kmLimiteCobertura());
        garantia.setFechaVencimiento(LocalDate.now().plusDays(dias));
        garantia.setChkTorqueSeguridad(true);
        garantia.setChkFrenosTransmision(true);
        garantia.setChkSistemaElectrico(true);
        garantia.setChkEstanqueidadEmpaques(true);
        garantia.setChkPruebaRutaAprobada(true);
        garantia.setSeriesLotesPiezas(req.seriesLotesPiezas());
        garantia.setObservacionesTecnicas(req.observacionesTecnicas());
        garantia.setEstadoGarantia(EstadoGarantia.VIGENTE);

        try {
            return GarantiaDto.from(garantiaRepository.saveAndFlush(garantia));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictoException(
                    "La orden id=" + ordenId + " ya cuenta con un certificado de garant\u00eda registrado y no puede recertificarse."
            );
        }
    }

    @Transactional
    public GarantiaDto actualizarEstado(Long ordenId, EstadoGarantia nuevoEstado) {
        Usuario actual = obtenerUsuarioAutenticadoRequerido();
        auditoriaSesionBd.registrarActor(actual);

        GarantiaOrden garantia = garantiaRepository.findByOrdenId(ordenId)
                .orElseThrow(() -> new NoEncontradoException("La orden id=" + ordenId + " no tiene certificado de garant\u00eda."));
        garantia.setEstadoGarantia(nuevoEstado);
        return GarantiaDto.from(garantiaRepository.save(garantia));
    }

    private Usuario validarTitularidadMecanico(OrdenTrabajo orden, String mensajeDenegado) {
        Usuario actual = obtenerUsuarioAutenticadoRequerido();
        if (actual.getRol() == Rol.MECANICO
                && (orden.getMecanicoAsignado() == null
                || !orden.getMecanicoAsignado().getId().equals(actual.getId()))) {
            throw new AccessDeniedException(mensajeDenegado);
        }
        return actual;
    }

    private Usuario obtenerUsuarioAutenticadoRequerido() {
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
