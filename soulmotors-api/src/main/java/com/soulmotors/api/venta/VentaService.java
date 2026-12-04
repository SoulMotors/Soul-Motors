package com.soulmotors.api.venta;

import com.soulmotors.api.cliente.Cliente;
import com.soulmotors.api.cliente.ClienteRepository;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.inventario.model.MovInventario;
import com.soulmotors.api.inventario.model.Pieza;
import com.soulmotors.api.inventario.model.TipoMovimiento;
import com.soulmotors.api.inventario.repository.MovInventarioRepository;
import com.soulmotors.api.inventario.repository.PiezaRepository;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class VentaService {

    private static final String NOMBRE_CONSUMIDOR_FINAL = "Consumidor Final";
    private static final BigDecimal FACTOR_IVA = new BigDecimal("1.19");

    private final VentaMostradorRepository ventaRepository;
    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final PiezaRepository piezaRepository;
    private final MovInventarioRepository movInventarioRepository;
    private final PagoRepository pagoRepository;
    private final MovimientoCajaRepository movimientoCajaRepository;

    public VentaService(VentaMostradorRepository ventaRepository,
                        ClienteRepository clienteRepository,
                        UsuarioRepository usuarioRepository,
                        PiezaRepository piezaRepository,
                        MovInventarioRepository movInventarioRepository,
                        PagoRepository pagoRepository,
                        MovimientoCajaRepository movimientoCajaRepository) {
        this.ventaRepository = ventaRepository;
        this.clienteRepository = clienteRepository;
        this.usuarioRepository = usuarioRepository;
        this.piezaRepository = piezaRepository;
        this.movInventarioRepository = movInventarioRepository;
        this.pagoRepository = pagoRepository;
        this.movimientoCajaRepository = movimientoCajaRepository;
    }

    @Transactional(readOnly = true)
    public List<VentaDto> listarVentas() {
        List<VentaMostrador> ventas = ventaRepository.findAllByOrderByFechaVentaDesc();
        if (ventas.isEmpty()) {
            return List.of();
        }

        List<Long> ventaIds = ventas.stream()
                .map(v -> v.getId())
                .filter(Objects::nonNull)
                .toList();

        Map<Long, String> metodoPagoPorVenta = new HashMap<>();
        if (!ventaIds.isEmpty()) {
            for (Pago pago : pagoRepository.findByVentaIdInOrderByFechaPagoDesc(ventaIds)) {
                if (pago.getVenta() != null && pago.getVenta().getId() != null) {
                    metodoPagoPorVenta.putIfAbsent(pago.getVenta().getId(), pago.getMetodoPago().name());
                }
            }
        }

        return ventas.stream()
                .map(v -> toDto(v, metodoPagoPorVenta.getOrDefault(v.getId(), MetodoPago.EFECTIVO.name())))
                .toList();
    }

    @Transactional(readOnly = true)
    public VentaDto obtenerVenta(Long id) {
        VentaMostrador venta = ventaRepository.findDetalleById(id)
                .orElseThrow(() -> new NoEncontradoException("Venta no encontrada"));

        String metodoPago = pagoRepository.findFirstByVentaIdOrderByFechaPagoDesc(venta.getId())
                .map(p -> p.getMetodoPago().name())
                .orElse(MetodoPago.EFECTIVO.name());

        return toDto(venta, metodoPago);
    }

    @Transactional
    public VentaDto registrarVenta(CrearVentaRequest request, String principalVendedor) {
        Usuario vendedor = usuarioRepository.findByUsername(principalVendedor)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado"));

        Cliente cliente = null;
        if (request.clienteId() != null) {
            cliente = clienteRepository.findById(request.clienteId())
                    .orElseThrow(() -> new NoEncontradoException("Cliente no encontrado"));
        }

        Map<Long, Integer> cantidadesPorPieza = new TreeMap<>();
        for (ItemVentaRequest item : request.items()) {
            cantidadesPorPieza.merge(item.piezaId(), item.cantidad(), Integer::sum);
        }

        LocalDateTime ahora = LocalDateTime.now();
        VentaMostrador venta = new VentaMostrador();
        venta.setCliente(cliente);
        venta.setVendedor(vendedor);
        venta.setFechaVenta(ahora);
        venta.setEstado(EstadoVenta.COMPLETADA);
        venta.setObservaciones(request.observaciones());

        BigDecimal totalVenta = BigDecimal.ZERO;

        for (Map.Entry<Long, Integer> entry : cantidadesPorPieza.entrySet()) {
            Long piezaId = entry.getKey();
            int cantidadTotal = entry.getValue();

            Pieza pieza = piezaRepository.findByIdForUpdate(piezaId)
                    .orElseThrow(() -> new NoEncontradoException("Pieza no encontrada con id: " + piezaId));

            BigDecimal precioUnitario = pieza.getPrecioVenta();
            if (precioUnitario == null || precioUnitario.compareTo(BigDecimal.ZERO) <= 0) {
                throw new ConflictoException(
                        "La pieza '" + pieza.getNombre() + "' no tiene un precio de venta válido configurado.");
            }

            int stockDisponible = pieza.getStockActual() != null ? pieza.getStockActual() : 0;
            if (stockDisponible < cantidadTotal) {
                throw new ConflictoException(
                        "Stock insuficiente para la pieza '" + pieza.getNombre() + "'. Disponible: " + stockDisponible);
            }

            pieza.setStockActual(stockDisponible - cantidadTotal);
            piezaRepository.save(pieza);

            MovInventario salidaKardex = new MovInventario();
            salidaKardex.setPieza(pieza);
            salidaKardex.setTipoMovimiento(TipoMovimiento.Salida);
            salidaKardex.setCantidad(cantidadTotal);
            movInventarioRepository.save(salidaKardex);

            BigDecimal subtotal = precioUnitario.multiply(BigDecimal.valueOf(cantidadTotal));

            DetalleVenta detalle = new DetalleVenta();
            detalle.setPieza(pieza);
            detalle.setCantidad(cantidadTotal);
            detalle.setPrecioUnitarioHistorico(precioUnitario);
            detalle.setSubtotal(subtotal);
            venta.agregarDetalle(detalle);

            totalVenta = totalVenta.add(subtotal);
        }

        venta.setTotal(totalVenta);
        VentaMostrador guardada = ventaRepository.save(venta);

        MetodoPago metodo = request.metodoPago() != null ? request.metodoPago() : MetodoPago.EFECTIVO;

        Pago pago = new Pago();
        pago.setVenta(guardada);
        pago.setUsuario(vendedor);
        pago.setMetodoPago(metodo);
        pago.setMonto(totalVenta);
        pago.setReferenciaComprobante(request.referenciaComprobante());
        pago.setFechaPago(ahora);
        Pago pagoGuardado = pagoRepository.save(pago);

        MovimientoCaja movimiento = new MovimientoCaja();
        movimiento.setPago(pagoGuardado);
        movimiento.setUsuario(vendedor);
        movimiento.setTipoMovimiento(TipoMovimientoCaja.INGRESO);
        movimiento.setConcepto("Venta mostrador #" + guardada.getId());
        movimiento.setMetodoPago(metodo);
        movimiento.setMonto(totalVenta);
        movimiento.setFechaMovimiento(ahora);
        movimientoCajaRepository.save(movimiento);

        return toDto(guardada, metodo.name());
    }

    private VentaDto toDto(VentaMostrador venta, String metodoPago) {
        Cliente cliente = venta.getCliente();
        Long clienteId = cliente != null ? cliente.getId() : null;
        String clienteDocumento = cliente != null ? cliente.getDocumento() : null;
        String clienteNombre = (cliente != null && cliente.getNombre() != null && !cliente.getNombre().isBlank())
                ? cliente.getNombre()
                : NOMBRE_CONSUMIDOR_FINAL;

        Usuario vendedor = venta.getVendedor();
        Long vendedorId = vendedor != null ? vendedor.getId() : null;
        String vendedorNombre = vendedor != null ? vendedor.getNombre() : null;

        BigDecimal total = venta.getTotal() != null ? venta.getTotal() : BigDecimal.ZERO;
        BigDecimal subtotalSinIva = total.divide(FACTOR_IVA, 2, RoundingMode.HALF_UP);
        BigDecimal iva = total.subtract(subtotalSinIva);

        List<DetalleVentaDto> detallesDto = venta.getDetalles() == null
                ? List.of()
                : venta.getDetalles().stream()
                        .map(d -> new DetalleVentaDto(
                                d.getId(),
                                d.getPieza() != null ? d.getPieza().getId() : null,
                                d.getPieza() != null ? d.getPieza().getSku() : null,
                                d.getPieza() != null ? d.getPieza().getNombre() : null,
                                d.getCantidad(),
                                d.getPrecioUnitarioHistorico(),
                                d.getSubtotal()
                        ))
                        .toList();

        return new VentaDto(
                venta.getId(),
                clienteId,
                clienteDocumento,
                clienteNombre,
                vendedorId,
                vendedorNombre,
                venta.getFechaVenta(),
                subtotalSinIva,
                iva,
                total,
                venta.getEstado(),
                metodoPago,
                venta.getObservaciones(),
                detallesDto,
                venta.getCreadoAt()
        );
    }
}