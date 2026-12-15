package com.soulmotors.api.pedidoproveedor.service;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.inventario.model.MovInventario;
import com.soulmotors.api.inventario.model.Pieza;
import com.soulmotors.api.inventario.model.TipoMovimiento;
import com.soulmotors.api.inventario.repository.MovInventarioRepository;
import com.soulmotors.api.inventario.repository.PiezaRepository;
import com.soulmotors.api.pedidoproveedor.dto.*;
import com.soulmotors.api.pedidoproveedor.model.DetallePedidoProveedor;
import com.soulmotors.api.pedidoproveedor.model.EstadoPedido;
import com.soulmotors.api.pedidoproveedor.model.PedidoProveedor;
import com.soulmotors.api.pedidoproveedor.repository.PedidoProveedorRepository;
import com.soulmotors.api.proveedores.model.PiezaProveedor;
import com.soulmotors.api.proveedores.model.Proveedor;
import com.soulmotors.api.proveedores.repository.PiezaProveedorRepository;
import com.soulmotors.api.proveedores.repository.ProveedorRepository;
import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import org.springframework.dao.DataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class PedidoProveedorService {

    private final PedidoProveedorRepository pedidoRepository;
    private final ProveedorRepository proveedorRepository;
    private final PiezaRepository piezaRepository;
    private final PiezaProveedorRepository piezaProveedorRepository;
    private final MovInventarioRepository movInventarioRepository;
    private final UsuarioRepository usuarioRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public PedidoProveedorService(PedidoProveedorRepository pedidoRepository,
                                  ProveedorRepository proveedorRepository,
                                  PiezaRepository piezaRepository,
                                  PiezaProveedorRepository piezaProveedorRepository,
                                  MovInventarioRepository movInventarioRepository,
                                  UsuarioRepository usuarioRepository) {
        this.pedidoRepository = pedidoRepository;
        this.proveedorRepository = proveedorRepository;
        this.piezaRepository = piezaRepository;
        this.piezaProveedorRepository = piezaProveedorRepository;
        this.movInventarioRepository = movInventarioRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional(readOnly = true)
    public List<PedidoProveedorDto> listar(EstadoPedido estado, Long proveedorId) {
        List<PedidoProveedor> pedidos;
        if (estado != null && proveedorId != null) {
            pedidos = pedidoRepository.findByEstadoAndProveedor_IdOrderByCreadoAtDesc(estado, proveedorId);
        } else if (estado != null) {
            pedidos = pedidoRepository.findByEstadoOrderByCreadoAtDesc(estado);
        } else if (proveedorId != null) {
            pedidos = pedidoRepository.findByProveedor_IdOrderByCreadoAtDesc(proveedorId);
        } else {
            pedidos = pedidoRepository.findAllByOrderByCreadoAtDesc();
        }
        return pedidos.stream().map(PedidoProveedorDto::from).toList();
    }

    @Transactional(readOnly = true)
    public PedidoProveedorDto obtenerPorId(Long id) {
        return PedidoProveedorDto.from(buscarPedidoDetalle(id));
    }

    @Transactional(readOnly = true)
    public List<ProveedorAlternativoDto> sugerirAlternativos(Long pedidoId) {
        PedidoProveedor pedido = buscarPedidoDetalle(pedidoId);
        Long proveedorActualId = pedido.getProveedor().getId();
        int totalPiezas = pedido.getDetalles().size();

        Map<Long, Proveedor> candidatos = new LinkedHashMap<>();
        Map<Long, Map<Long, BigDecimal>> tarifasPorProveedor = new HashMap<>();

        for (DetallePedidoProveedor det : pedido.getDetalles()) {
            Long piezaId = det.getPieza().getId();
            List<PiezaProveedor> vinculos = piezaProveedorRepository.findByPieza_IdOrderByPrioridadAsc(piezaId);
            for (PiezaProveedor pp : vinculos) {
                Proveedor prov = pp.getProveedor();
                if (prov == null || !Boolean.TRUE.equals(prov.getActivo()) || prov.getId().equals(proveedorActualId)) {
                    continue;
                }
                candidatos.putIfAbsent(prov.getId(), prov);
                tarifasPorProveedor
                        .computeIfAbsent(prov.getId(), k -> new HashMap<>())
                        .put(piezaId, pp.getCostoPactado());
            }
        }

        List<ProveedorAlternativoDto> resultado = new ArrayList<>();
        for (Proveedor prov : candidatos.values()) {
            Map<Long, BigDecimal> tarifas = tarifasPorProveedor.getOrDefault(prov.getId(), Map.of());
            BigDecimal totalEstimado = BigDecimal.ZERO;
            int pactadas = 0;

            for (DetallePedidoProveedor det : pedido.getDetalles()) {
                BigDecimal costo = tarifas.get(det.getPieza().getId());
                if (costo != null) {
                    pactadas++;
                } else {
                    costo = det.getCostoUnitarioPactado();
                }
                totalEstimado = totalEstimado.add(
                        costo.multiply(BigDecimal.valueOf(det.getCantidad())).setScale(2, RoundingMode.HALF_UP)
                );
            }

            BigDecimal diferencia = totalEstimado.subtract(pedido.getTotalCosto()).setScale(2, RoundingMode.HALF_UP);
            resultado.add(new ProveedorAlternativoDto(
                    prov.getId(),
                    prov.getNit(),
                    prov.getNombre(),
                    prov.getTiempoEntregaDias(),
                    totalEstimado,
                    diferencia,
                    pactadas,
                    totalPiezas
            ));
        }

        resultado.sort(Comparator
                .comparingInt(ProveedorAlternativoDto::piezasConTarifaPactada).reversed()
                .thenComparing(ProveedorAlternativoDto::tiempoEntregaDias, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(ProveedorAlternativoDto::costoTotalEstimado));

        return resultado;
    }

    @Transactional
    public PedidoProveedorDto crear(CrearPedidoProveedorRequest req) {
        Usuario actual = exigirAdministrador();
        registrarActorEnSesionBd(actual);

        Proveedor proveedor = proveedorRepository.findById(req.proveedorId())
                .orElseThrow(() -> new NoEncontradoException("No existe el proveedor con id=" + req.proveedorId()));

        if (!Boolean.TRUE.equals(proveedor.getActivo())) {
            throw new ConflictoException("El proveedor " + proveedor.getNombre() + " está inactivo.");
        }

        LocalDate hoy = LocalDate.now();
        int diasEntrega = proveedor.getTiempoEntregaDias() != null ? proveedor.getTiempoEntregaDias() : 0;
        LocalDate fechaEstimada = req.fechaEntregaEstimada() != null
                ? req.fechaEntregaEstimada()
                : hoy.plusDays(diasEntrega);

        if (fechaEstimada.isBefore(hoy)) {
            throw new ConflictoException("La fecha de entrega estimada no puede ser anterior a hoy.");
        }

        Set<Long> piezasVistas = new HashSet<>();
        PedidoProveedor pedido = new PedidoProveedor();
        pedido.setProveedor(proveedor);
        pedido.setUsuario(actual);
        pedido.setFechaEntregaEstimada(fechaEstimada);
        pedido.setEstado(Boolean.TRUE.equals(req.emitirInmediatamente()) ? EstadoPedido.ENVIADO : EstadoPedido.GENERADO);

        BigDecimal totalCosto = BigDecimal.ZERO;

        for (ItemPedidoRequest item : req.items()) {
            if (!piezasVistas.add(item.piezaId())) {
                throw new ConflictoException("La pieza con id=" + item.piezaId() + " está repetida en el pedido.");
            }

            Pieza pieza = piezaRepository.findById(item.piezaId())
                    .orElseThrow(() -> new NoEncontradoException("No existe la pieza con id=" + item.piezaId()));

            BigDecimal costoUnitario = resolverCostoUnitario(pieza, proveedor.getId(), item.costoUnitarioPactado());
            BigDecimal subtotal = costoUnitario
                    .multiply(BigDecimal.valueOf(item.cantidad()))
                    .setScale(2, RoundingMode.HALF_UP);

            DetallePedidoProveedor detalle = new DetallePedidoProveedor();
            detalle.setPieza(pieza);
            detalle.setCantidad(item.cantidad());
            detalle.setCostoUnitarioPactado(costoUnitario);
            detalle.setSubtotal(subtotal);

            pedido.agregarDetalle(detalle);
            totalCosto = totalCosto.add(subtotal);
        }

        pedido.setTotalCosto(totalCosto.setScale(2, RoundingMode.HALF_UP));
        return PedidoProveedorDto.from(pedidoRepository.save(pedido));
    }

    @Transactional
    public PedidoProveedorDto enviarSolicitud(Long id) {
        Usuario actual = exigirAdministrador();
        registrarActorEnSesionBd(actual);

        PedidoProveedor pedido = buscarPedidoParaActualizar(id);
        if (pedido.getEstado() != EstadoPedido.GENERADO) {
            throw new ConflictoException("Solo se pueden emitir solicitudes en estado GENERADO (estado actual: " + pedido.getEstado() + ").");
        }

        pedido.setEstado(EstadoPedido.ENVIADO);
        return PedidoProveedorDto.from(pedidoRepository.save(pedido));
    }

    @Transactional
    public PedidoProveedorDto recibirPedido(Long id) {
        Usuario actual = exigirAdministrador();
        registrarActorEnSesionBd(actual);

        PedidoProveedor pedido = buscarPedidoParaActualizar(id);
        if (pedido.getEstado() != EstadoPedido.GENERADO && pedido.getEstado() != EstadoPedido.ENVIADO) {
            throw new ConflictoException("No se puede recibir un pedido en estado " + pedido.getEstado() + ".");
        }

        List<DetallePedidoProveedor> detallesOrdenados = pedido.getDetalles().stream()
                .sorted(Comparator.comparing(det -> det.getPieza().getId()))
                .toList();

        for (DetallePedidoProveedor det : detallesOrdenados) {
            Pieza pieza = piezaRepository.findByIdForUpdate(det.getPieza().getId())
                    .orElseThrow(() -> new NoEncontradoException("No existe la pieza con id=" + det.getPieza().getId()));

            int stockAnterior = pieza.getStockActual() != null ? pieza.getStockActual() : 0;
            pieza.setStockActual(stockAnterior + det.getCantidad());
            piezaRepository.save(pieza);

            MovInventario mov = new MovInventario();
            mov.setPieza(pieza);
            mov.setTipoMovimiento(TipoMovimiento.Entrada);
            mov.setCantidad(det.getCantidad());
            movInventarioRepository.save(mov);
        }

        pedido.setEstado(EstadoPedido.RECIBIDO);
        pedido.setFechaEntregaReal(LocalDateTime.now());
        return PedidoProveedorDto.from(pedidoRepository.save(pedido));
    }

    @Transactional
    public PedidoProveedorDto marcarIncumplimiento(Long id, MarcarIncumplimientoRequest req) {
        Usuario actual = exigirAdministrador();
        registrarActorEnSesionBd(actual);

        if (req == null || req.motivoIncumplimiento() == null || req.motivoIncumplimiento().trim().isEmpty()) {
            throw new ConflictoException("El motivo de incumplimiento es obligatorio.");
        }

        PedidoProveedor pedido = buscarPedidoParaActualizar(id);
        if (pedido.getEstado() != EstadoPedido.GENERADO && pedido.getEstado() != EstadoPedido.ENVIADO) {
            throw new ConflictoException("Solo se puede marcar incumplimiento en pedidos GENERADO o ENVIADO (estado actual: " + pedido.getEstado() + ").");
        }

        pedido.setEstado(EstadoPedido.INCUMPLIDO);
        pedido.setMotivoIncumplimiento(req.motivoIncumplimiento().trim());
        return PedidoProveedorDto.from(pedidoRepository.save(pedido));
    }

    @Transactional
    public ReasignacionPedidoResponse reasignar(Long id, ReasignarPedidoRequest req) {
        Usuario actual = exigirAdministrador();
        registrarActorEnSesionBd(actual);

        if (req == null || req.motivo() == null || req.motivo().trim().isEmpty()) {
            throw new ConflictoException("Debe indicar un motivo obligatorio para reasignar el pedido.");
        }

        if (entityManager != null) {
            entityManager.flush();
        }

        Long nuevoPedidoId;
        try {
            Object raw = entityManager.createNativeQuery(
                            "SELECT fn_reasignar_pedido_proveedor(:pedidoId, :nuevoProveedorId, :usuarioId, :motivo)")
                    .setParameter("pedidoId", id)
                    .setParameter("nuevoProveedorId", req.nuevoProveedorId())
                    .setParameter("usuarioId", actual.getId())
                    .setParameter("motivo", req.motivo().trim())
                    .getSingleResult();
            nuevoPedidoId = ((Number) raw).longValue();
        } catch (PersistenceException | DataAccessException ex) {
            throw traducirExcepcionSql(ex);
        }

        if (entityManager != null) {
            entityManager.clear();
        }

        PedidoProveedor original = buscarPedidoDetalle(id);
        PedidoProveedor nuevo = buscarPedidoDetalle(nuevoPedidoId);

        return new ReasignacionPedidoResponse(
                "Pedido #" + id + " reasignado exitosamente al proveedor " + nuevo.getProveedor().getNombre()
                        + " mediante el nuevo pedido #" + nuevoPedidoId + ".",
                PedidoProveedorDto.from(original),
                PedidoProveedorDto.from(nuevo)
        );
    }

    private BigDecimal resolverCostoUnitario(Pieza pieza, Long proveedorId, BigDecimal costoManual) {
        if (costoManual != null) {
            return costoManual.setScale(2, RoundingMode.HALF_UP);
        }
        return piezaProveedorRepository.findByPieza_IdOrderByPrioridadAsc(pieza.getId()).stream()
                .filter(pp -> pp.getProveedor() != null && proveedorId.equals(pp.getProveedor().getId()))
                .findFirst()
                .map(pp -> pp.getCostoPactado().setScale(2, RoundingMode.HALF_UP))
                .orElseThrow(() -> new ConflictoException(
                        "La pieza " + pieza.getSku() + " (" + pieza.getNombre()
                                + ") no tiene costo pactado con el proveedor seleccionado; indique costoUnitarioPactado."
                ));
    }

    private PedidoProveedor buscarPedidoDetalle(Long id) {
        return pedidoRepository.findDetalleById(id)
                .orElseThrow(() -> new NoEncontradoException("No existe el pedido a proveedor con id=" + id));
    }

    private PedidoProveedor buscarPedidoParaActualizar(Long id) {
        return pedidoRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NoEncontradoException("No existe el pedido a proveedor con id=" + id));
    }

    private Usuario exigirAdministrador() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccessDeniedException("Usuario no autenticado.");
        }
        Usuario usuario = usuarioRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new AccessDeniedException("Usuario autenticado no encontrado en base de datos."));
        if (!usuario.isActivo() || usuario.getRol() != Rol.ADMINISTRADOR) {
            throw new AccessDeniedException("Solo un ADMINISTRADOR activo puede gestionar pedidos a proveedor.");
        }
        return usuario;
    }

    private void registrarActorEnSesionBd(Usuario actual) {
        if (actual != null && actual.getId() != null && entityManager != null) {
            entityManager.createNativeQuery("SELECT set_config('app.current_user_id', :uid, true)")
                    .setParameter("uid", actual.getId().toString())
                    .getSingleResult();
        }
    }

    private RuntimeException traducirExcepcionSql(Throwable ex) {
        Throwable cause = ex;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        String msg = cause.getMessage() != null ? cause.getMessage() : "Error al reasignar el pedido a proveedor.";
        int idxError = msg.indexOf("ERROR:");
        if (idxError >= 0) {
            msg = msg.substring(idxError + 6).trim();
        }
        int idxWhere = msg.indexOf("Where:");
        if (idxWhere > 0) {
            msg = msg.substring(0, idxWhere).trim();
        }

        if (msg.startsWith("Acceso denegado")) {
            return new AccessDeniedException(msg);
        }
        if (msg.startsWith("No existe el pedido")) {
            return new NoEncontradoException(msg);
        }
        return new ConflictoException(msg);
    }
}