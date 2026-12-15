package com.soulmotors.api.venta;

import com.soulmotors.api.cliente.ClienteRepository;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.inventario.model.MovInventario;
import com.soulmotors.api.inventario.model.Pieza;
import com.soulmotors.api.inventario.model.TipoMovimiento;
import com.soulmotors.api.inventario.repository.MovInventarioRepository;
import com.soulmotors.api.inventario.repository.PiezaRepository;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

class VentaValidationTest {

    private VentaMostradorRepository ventaRepo;
    private ClienteRepository clienteRepo;
    private UsuarioRepository usuarioRepo;
    private PiezaRepository piezaRepo;
    private MovInventarioRepository movInventarioRepo;
    private PagoRepository pagoRepo;
    private MovimientoCajaRepository movCajaRepo;
    private VentaService service;

    @BeforeEach
    void setUp() {
        ventaRepo = mock(VentaMostradorRepository.class);
        clienteRepo = mock(ClienteRepository.class);
        usuarioRepo = mock(UsuarioRepository.class);
        piezaRepo = mock(PiezaRepository.class);
        movInventarioRepo = mock(MovInventarioRepository.class);
        pagoRepo = mock(PagoRepository.class);
        movCajaRepo = mock(MovimientoCajaRepository.class);

        service = new VentaService(
                ventaRepo, clienteRepo, usuarioRepo, piezaRepo, movInventarioRepo, pagoRepo, movCajaRepo
        );
    }

    @Test
    void listarVentasConClienteNullDevuelveConsumidorFinalSinNullPointerException() {
        Usuario vendedor = mock(Usuario.class);
        when(vendedor.getId()).thenReturn(2L);
        when(vendedor.getNombre()).thenReturn("Vendedor Prueba");

        VentaMostrador ventaSinCliente = new VentaMostrador();
        ReflectionTestUtils.setField(ventaSinCliente, "id", 15L);
        ventaSinCliente.setCliente(null);
        ventaSinCliente.setVendedor(vendedor);
        ventaSinCliente.setFechaVenta(LocalDateTime.now());
        ventaSinCliente.setTotal(new BigDecimal("45000.00"));
        ventaSinCliente.setEstado(EstadoVenta.COMPLETADA);

        when(ventaRepo.findAllByOrderByFechaVentaDesc()).thenReturn(List.of(ventaSinCliente));
        when(pagoRepo.findByVentaIdInOrderByFechaPagoDesc(anyCollection())).thenReturn(List.of());

        List<VentaDto> resultado = assertDoesNotThrow(service::listarVentas);

        assertEquals(1, resultado.size());
        assertNull(resultado.get(0).clienteId());
        assertEquals("Consumidor Final", resultado.get(0).clienteNombre());
        assertEquals("EFECTIVO", resultado.get(0).metodoPago());
    }

    @Test
    void registrarVentaCalculaTotalesDescuentaStockYRegistraPagoCajaYKardex() {
        Usuario vendedor = mock(Usuario.class);
        when(vendedor.getId()).thenReturn(2L);
        when(vendedor.getNombre()).thenReturn("Carlos Vendedor");
        when(usuarioRepo.findByUsername("carlos")).thenReturn(Optional.of(vendedor));

        Pieza filtro = new Pieza();
        filtro.setId(10L);
        filtro.setSku("FIL-010");
        filtro.setNombre("Filtro de Aceite");
        filtro.setPrecioVenta(new BigDecimal("25000.00"));
        filtro.setStockActual(8);

        when(piezaRepo.findByIdForUpdate(10L)).thenReturn(Optional.of(filtro));
        when(ventaRepo.save(any(VentaMostrador.class))).thenAnswer(inv -> {
            VentaMostrador v = inv.getArgument(0);
            ReflectionTestUtils.setField(v, "id", 99L);
            return v;
        });
        when(pagoRepo.save(any(Pago.class))).thenAnswer(inv -> inv.getArgument(0));

        CrearVentaRequest req = new CrearVentaRequest(
                null, MetodoPago.EFECTIVO, null, "Venta rápida",
                List.of(new ItemVentaRequest(10L, 3))
        );

        VentaDto dto = service.registrarVenta(req, "carlos");

        assertEquals(99L, dto.id());
        assertEquals("Consumidor Final", dto.clienteNombre());
        assertEquals(new BigDecimal("75000.00"), dto.total());
        assertEquals(1, dto.detalles().size());
        assertEquals(new BigDecimal("75000.00"), dto.detalles().get(0).subtotal());
        assertEquals(5, filtro.getStockActual());

        ArgumentCaptor<MovInventario> kardexCaptor = ArgumentCaptor.forClass(MovInventario.class);
        verify(movInventarioRepo).save(kardexCaptor.capture());
        assertEquals(TipoMovimiento.Salida, kardexCaptor.getValue().getTipoMovimiento());
        assertEquals(3, kardexCaptor.getValue().getCantidad());
        assertEquals(filtro, kardexCaptor.getValue().getPieza());

        ArgumentCaptor<Pago> pagoCaptor = ArgumentCaptor.forClass(Pago.class);
        verify(pagoRepo).save(pagoCaptor.capture());
        assertEquals(MetodoPago.EFECTIVO, pagoCaptor.getValue().getMetodoPago());
        assertEquals(new BigDecimal("75000.00"), pagoCaptor.getValue().getMonto());

        ArgumentCaptor<MovimientoCaja> cajaCaptor = ArgumentCaptor.forClass(MovimientoCaja.class);
        verify(movCajaRepo).save(cajaCaptor.capture());
        assertEquals(TipoMovimientoCaja.INGRESO, cajaCaptor.getValue().getTipoMovimiento());
        assertEquals(new BigDecimal("75000.00"), cajaCaptor.getValue().getMonto());
        assertEquals("Venta mostrador #99", cajaCaptor.getValue().getConcepto());
    }

    @Test
    void registrarVentaAgrupaPiezasRepetidasYOrdenaBloqueosPorId() {
        Usuario vendedor = mock(Usuario.class);
        when(usuarioRepo.findByUsername("carlos")).thenReturn(Optional.of(vendedor));

        Pieza pieza10 = new Pieza();
        pieza10.setId(10L);
        pieza10.setSku("P-10");
        pieza10.setNombre("Bujía");
        pieza10.setPrecioVenta(new BigDecimal("15000.00"));
        pieza10.setStockActual(10);

        Pieza pieza20 = new Pieza();
        pieza20.setId(20L);
        pieza20.setSku("P-20");
        pieza20.setNombre("Pastillas");
        pieza20.setPrecioVenta(new BigDecimal("40000.00"));
        pieza20.setStockActual(10);

        when(piezaRepo.findByIdForUpdate(10L)).thenReturn(Optional.of(pieza10));
        when(piezaRepo.findByIdForUpdate(20L)).thenReturn(Optional.of(pieza20));
        when(ventaRepo.save(any(VentaMostrador.class))).thenAnswer(inv -> inv.getArgument(0));
        when(pagoRepo.save(any(Pago.class))).thenAnswer(inv -> inv.getArgument(0));

        CrearVentaRequest req = new CrearVentaRequest(
                null, null, null, null,
                List.of(
                        new ItemVentaRequest(20L, 1),
                        new ItemVentaRequest(10L, 2),
                        new ItemVentaRequest(20L, 2)
                )
        );

        VentaDto dto = service.registrarVenta(req, "carlos");

        InOrder ordenBloqueo = inOrder(piezaRepo);
        ordenBloqueo.verify(piezaRepo).findByIdForUpdate(10L);
        ordenBloqueo.verify(piezaRepo).findByIdForUpdate(20L);

        assertEquals(2, dto.detalles().size());
        assertEquals(new BigDecimal("150000.00"), dto.total());
        assertEquals(8, pieza10.getStockActual());
        assertEquals(7, pieza20.getStockActual());
        verify(movInventarioRepo, times(2)).save(any(MovInventario.class));
    }

    @Test
    void registrarVentaLanzaConflictoCuandoStockEsInsuficiente() {
        Usuario vendedor = mock(Usuario.class);
        when(usuarioRepo.findByUsername("carlos")).thenReturn(Optional.of(vendedor));

        Pieza pieza = new Pieza();
        pieza.setId(10L);
        pieza.setNombre("Kit Arrastre");
        pieza.setPrecioVenta(new BigDecimal("120000.00"));
        pieza.setStockActual(2);

        when(piezaRepo.findByIdForUpdate(10L)).thenReturn(Optional.of(pieza));

        CrearVentaRequest req = new CrearVentaRequest(
                null, MetodoPago.EFECTIVO, null, null,
                List.of(new ItemVentaRequest(10L, 3))
        );

        assertThrows(ConflictoException.class, () -> service.registrarVenta(req, "carlos"));
        verify(ventaRepo, never()).save(any());
        verify(movInventarioRepo, never()).save(any());
    }

    @Test
    void registrarVentaLanzaConflictoCuandoPrecioVentaEsNuloOCero() {
        Usuario vendedor = mock(Usuario.class);
        when(usuarioRepo.findByUsername("carlos")).thenReturn(Optional.of(vendedor));

        Pieza piezaSinPrecio = new Pieza();
        piezaSinPrecio.setId(10L);
        piezaSinPrecio.setNombre("Pieza Sin Precio");
        piezaSinPrecio.setPrecioVenta(null);
        piezaSinPrecio.setStockActual(5);

        when(piezaRepo.findByIdForUpdate(10L)).thenReturn(Optional.of(piezaSinPrecio));

        CrearVentaRequest req = new CrearVentaRequest(
                null, MetodoPago.EFECTIVO, null, null,
                List.of(new ItemVentaRequest(10L, 1))
        );

        assertThrows(ConflictoException.class, () -> service.registrarVenta(req, "carlos"));
        verify(ventaRepo, never()).save(any());
    }

    @Test
    void ventaControllerPermiteGerenteSoloEnGetYLoBloqueaEnPost() throws NoSuchMethodException {
        RequestMapping mapping = VentaController.class.getAnnotation(RequestMapping.class);
        assertNotNull(mapping);
        assertArrayEquals(new String[]{"/ventas"}, mapping.value());

        Method listar = VentaController.class.getMethod("listarVentas");
        PreAuthorize authListar = listar.getAnnotation(PreAuthorize.class);
        assertNotNull(authListar);
        assertTrue(authListar.value().contains("GERENTE"));

        Method obtenerPorId = VentaController.class.getMethod("obtenerVenta", Long.class);
        PreAuthorize authObtener = obtenerPorId.getAnnotation(PreAuthorize.class);
        assertNotNull(authObtener);
        assertTrue(authObtener.value().contains("GERENTE"));

        Method registrar = VentaController.class.getMethod(
                "registrarVenta", CrearVentaRequest.class, Authentication.class
        );
        PreAuthorize authPost = registrar.getAnnotation(PreAuthorize.class);
        assertNotNull(authPost);
        assertFalse(authPost.value().contains("GERENTE"));
        assertTrue(authPost.value().contains("ADMINISTRADOR"));
        assertTrue(authPost.value().contains("VENDEDOR"));
    }
}