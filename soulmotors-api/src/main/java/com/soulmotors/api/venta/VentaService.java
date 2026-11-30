package com.soulmotors.api.venta;

import com.soulmotors.api.cliente.Cliente;
import com.soulmotors.api.cliente.ClienteRepository;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.inventario.model.Pieza;
import com.soulmotors.api.inventario.repository.PiezaRepository;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class VentaService {

    private static final String NOMBRE_CONSUMIDOR_FINAL = "Consumidor Final";

    private final VentaMostradorRepository ventaRepository;
    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final PiezaRepository piezaRepository;
    private final PagoRepository pagoRepository;
    private final MovimientoCajaRepository movimientoCajaRepository;

    public VentaService(VentaMostradorRepository ventaRepository,
                        ClienteRepository clienteRepository,
                        UsuarioRepository usuarioRepository,
                        PiezaRepository piezaRepository,
                        PagoRepository pagoRepository,
                        MovimientoCajaRepository movimientoCajaRepository) {
        this.ventaRepository = ventaRepository;
        this.clienteRepository = clienteRepository;
        this.usuarioRepository = usuarioRepository;
        this.piezaRepository = piezaRepository;
        this.pagoRepository = pagoRepository;
        this.movimientoCajaRepository = movimientoCajaRepository;
    }

    @Transactional(readOnly = true)
    public List<VentaDto> listarVentas() {
        return ventaRepository.findAllByOrderByFechaVentaDesc()
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public VentaDto obtenerVenta(Long id) {
        VentaMostrador venta = ventaRepository.findById(id)
                .orElseThrow(() -> new NoEncontradoException("Venta no encontrada"));
        return toDto(venta);
    }

    @Transactional
    public VentaDto registrarVenta(CrearVentaRequest request, String usernameVendedor) {
        Usuario vendedor = usuarioRepository.findByUsername(usernameVendedor)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado"));

        Cliente cliente = null;
        if (request.clienteId() != null) {
            cliente = clienteRepository.findById(request.clienteId())
                    .orElseThrow(() -> new NoEncontradoException("Cliente no encontrado"));
        }

        LocalDateTime ahora = LocalDateTime.now();
        VentaMostrador venta = new VentaMostrador();
        venta.setCliente(cliente);
        venta.setVendedor(vendedor);
        venta.setFechaVenta(ahora);
        venta.setEstado(EstadoVenta.COMPLETADA);
        venta.setObservaciones(request.observaciones());

        BigDecimal totalVenta = BigDecimal.ZERO;

        for (ItemVentaRequest item : request.items()) {
            Pieza pieza = piezaRepository.findById(item.piezaId())
                    .orElseThrow(() -> new NoEncontradoException("Pieza no encontrada con id: " + item.piezaId()));

            int stockDisponible = pieza.getStockActual() != null ? pieza.getStockActual() : 0;
            if (stockDisponible < item.cantidad()) {
                throw new ConflictoException(
                        "Stock insuficiente para la pieza '" + pieza.getNombre() + "'. Disponible: " + stockDisponible);
            }

            pieza.setStockActual(stockDisponible - item.cantidad());
            piezaRepository.save(pieza);

            BigDecimal precioUnitario = pieza.getPrecioVenta() != null ? pieza.getPrecioVenta() : BigDecimal.ZERO;
            BigDecimal subtotal = precioUnitario.multiply(BigDecimal.valueOf(item.cantidad()));

            DetalleVenta detalle = new DetalleVenta();
            detalle.setPieza(pieza);
            detalle.setCantidad(item.cantidad());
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

    private VentaDto toDto(VentaMostrador venta) {
        String metodoPago = pagoRepository.findFirstByVentaIdOrderByFechaPagoDesc(venta.getId())
                .map(p -> p.getMetodoPago().name())
                .orElse(MetodoPago.EFECTIVO.name());
        return toDto(venta, metodoPago);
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
                venta.getTotal(),
                venta.getEstado(),
                metodoPago,
                venta.getObservaciones(),
                detallesDto,
                venta.getCreadoAt()
        );
    }
}