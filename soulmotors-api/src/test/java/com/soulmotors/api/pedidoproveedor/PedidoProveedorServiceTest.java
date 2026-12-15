package com.soulmotors.api.pedidoproveedor;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.inventario.model.MovInventario;
import com.soulmotors.api.inventario.model.Pieza;
import com.soulmotors.api.inventario.model.TipoMovimiento;
import com.soulmotors.api.inventario.model.TipoPieza;
import com.soulmotors.api.inventario.repository.MovInventarioRepository;
import com.soulmotors.api.inventario.repository.PiezaRepository;
import com.soulmotors.api.pedidoproveedor.dto.*;
import com.soulmotors.api.pedidoproveedor.model.DetallePedidoProveedor;
import com.soulmotors.api.pedidoproveedor.model.EstadoPedido;
import com.soulmotors.api.pedidoproveedor.model.PedidoProveedor;
import com.soulmotors.api.pedidoproveedor.repository.PedidoProveedorRepository;
import com.soulmotors.api.pedidoproveedor.service.PedidoProveedorService;
import com.soulmotors.api.proveedores.model.PiezaProveedor;
import com.soulmotors.api.proveedores.model.Proveedor;
import com.soulmotors.api.proveedores.repository.PiezaProveedorRepository;
import com.soulmotors.api.proveedores.repository.ProveedorRepository;
import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.Query;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PedidoProveedorServiceTest {

    @Mock private PedidoProveedorRepository pedidoRepository;
    @Mock private ProveedorRepository proveedorRepository;
    @Mock private PiezaRepository piezaRepository;
    @Mock private PiezaProveedorRepository piezaProveedorRepository;
    @Mock private MovInventarioRepository movInventarioRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private EntityManager entityManager;
    @Mock private Query nativeQuery;

    @InjectMocks
    private PedidoProveedorService service;

    private Usuario admin;
    private Proveedor provPrincipal;
    private Proveedor provAlternativo;
    private Pieza pieza;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "entityManager", entityManager);
        lenient().when(entityManager.createNativeQuery(anyString())).thenReturn(nativeQuery);
        lenient().when(nativeQuery.setParameter(anyString(), any())).thenReturn(nativeQuery);
        lenient().when(nativeQuery.getSingleResult()).thenReturn("1");

        admin = new Usuario("Admin General", Rol.ADMINISTRADOR, "admin", "hash");
        ReflectionTestUtils.setField(admin, "id", 1L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", null, List.of())
        );
        lenient().when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.of(admin));

        provPrincipal = new Proveedor();
        provPrincipal.setId(10L);
        provPrincipal.setNit("900123456-1");
        provPrincipal.setNombre("Distribuidora Motopartes S.A.S.");
        provPrincipal.setTiempoEntregaDias(2);
        provPrincipal.setActivo(true);

        provAlternativo = new Proveedor();
        provAlternativo.setId(20L);
        provAlternativo.setNit("800987654-2");
        provAlternativo.setNombre("Importadora Yamaha & Racing");
        provAlternativo.setTiempoEntregaDias(0);
        provAlternativo.setActivo(true);

        pieza = new Pieza();
        pieza.setId(100L);
        pieza.setSku("REP-001");
        pieza.setNombre("Pastillas de Freno");
        pieza.setCategoria(TipoPieza.Repuesto);
        pieza.setPrecioVenta(new BigDecimal("45000.00"));
        pieza.setStockActual(4);
        pieza.setStockMinimo(5);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void crearPedidoUsaTarifaPactadaYCalculaTotalYFecha() {
        PiezaProveedor vinculo = new PiezaProveedor();
        vinculo.setPieza(pieza);
        vinculo.setProveedor(provPrincipal);
        vinculo.setPrioridad(1);
        vinculo.setCostoPactado(new BigDecimal("28000.00"));

        when(proveedorRepository.findById(10L)).thenReturn(Optional.of(provPrincipal));
        when(piezaRepository.findById(100L)).thenReturn(Optional.of(pieza));
        when(piezaProveedorRepository.findByPieza_IdOrderByPrioridadAsc(100L)).thenReturn(List.of(vinculo));
        when(pedidoRepository.save(any(PedidoProveedor.class))).thenAnswer(inv -> {
            PedidoProveedor p = inv.getArgument(0);
            p.setId(50L);
            return p;
        });

        PedidoProveedorDto dto = service.crear(new CrearPedidoProveedorRequest(
                10L, null, true, List.of(new ItemPedidoRequest(100L, 3, null))
        ));

        assertEquals(50L, dto.id());
        assertEquals(EstadoPedido.ENVIADO, dto.estado());
        assertEquals(LocalDate.now().plusDays(2), dto.fechaEntregaEstimada());
        assertEquals(new BigDecimal("84000.00"), dto.totalCosto());
    }

    @Test
    void crearPedidoRechazaPiezasDuplicadas() {
        when(proveedorRepository.findById(10L)).thenReturn(Optional.of(provPrincipal));
        when(piezaRepository.findById(100L)).thenReturn(Optional.of(pieza));

        CrearPedidoProveedorRequest req = new CrearPedidoProveedorRequest(
                10L, LocalDate.now().plusDays(1), false,
                List.of(
                        new ItemPedidoRequest(100L, 2, new BigDecimal("28000.00")),
                        new ItemPedidoRequest(100L, 1, new BigDecimal("28000.00"))
                )
        );
        assertThrows(ConflictoException.class, () -> service.crear(req));
    }

    @Test
    void enviarSolicitudCambiaEstadoDeGeneradoAEnviado() {
        PedidoProveedor pedido = construirPedidoBase(50L, provPrincipal, EstadoPedido.GENERADO);
        when(pedidoRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(pedido));
        when(pedidoRepository.save(any(PedidoProveedor.class))).thenAnswer(inv -> inv.getArgument(0));

        PedidoProveedorDto dto = service.enviarSolicitud(50L);

        assertEquals(EstadoPedido.ENVIADO, dto.estado());
    }

    @Test
    void enviarSolicitudRechazaPedidoQueNoEstaGenerado() {
        PedidoProveedor pedido = construirPedidoBase(50L, provPrincipal, EstadoPedido.ENVIADO);
        when(pedidoRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(pedido));

        assertThrows(ConflictoException.class, () -> service.enviarSolicitud(50L));
        verify(pedidoRepository, never()).save(any());
    }

    @Test
    void recibirPedidoIncrementaStockYRegistraMovimientoEntrada() {
        PedidoProveedor pedido = construirPedidoBase(50L, provPrincipal, EstadoPedido.ENVIADO);
        when(pedidoRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(pedido));
        when(piezaRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(pieza));
        when(pedidoRepository.save(any(PedidoProveedor.class))).thenAnswer(inv -> inv.getArgument(0));

        PedidoProveedorDto dto = service.recibirPedido(50L);

        assertEquals(EstadoPedido.RECIBIDO, dto.estado());
        assertNotNull(dto.fechaEntregaReal());
        assertEquals(7, pieza.getStockActual());

        ArgumentCaptor<MovInventario> movCaptor = ArgumentCaptor.forClass(MovInventario.class);
        verify(movInventarioRepository).save(movCaptor.capture());
        assertEquals(TipoMovimiento.Entrada, movCaptor.getValue().getTipoMovimiento());
        assertEquals(3, movCaptor.getValue().getCantidad());
    }

    @Test
    void sugerirAlternativosOrdenaPorTarifasTiempoEntregaYCostoSinFallarConTiempoNulo() {
        Pieza pieza2 = new Pieza();
        pieza2.setId(101L);
        pieza2.setSku("REP-002");
        pieza2.setNombre("Filtro de Aceite");
        pieza2.setCategoria(TipoPieza.Repuesto);
        pieza2.setPrecioVenta(new BigDecimal("25000.00"));
        pieza2.setStockActual(2);
        pieza2.setStockMinimo(5);

        PedidoProveedor pedido = construirPedidoBase(50L, provPrincipal, EstadoPedido.INCUMPLIDO);
        DetallePedidoProveedor d2 = new DetallePedidoProveedor();
        d2.setId(2L);
        d2.setPieza(pieza2);
        d2.setCantidad(2);
        d2.setCostoUnitarioPactado(new BigDecimal("15000.00"));
        d2.setSubtotal(new BigDecimal("30000.00"));
        pedido.agregarDetalle(d2);
        pedido.setTotalCosto(new BigDecimal("114000.00"));

        // Proveedor A (id=20): 2 tarifas pactadas, tiempoEntregaDias = 3
        provAlternativo.setTiempoEntregaDias(3);

        // Proveedor B (id=30): 2 tarifas pactadas, tiempoEntregaDias = 1 (debe quedar primero)
        Proveedor provRapido = new Proveedor();
        provRapido.setId(30L);
        provRapido.setNit("700111222-3");
        provRapido.setNombre("Repuestos Express");
        provRapido.setTiempoEntregaDias(1);
        provRapido.setActivo(true);

        // Proveedor C (id=40): 1 tarifa pactada, tiempoEntregaDias = null (no debe lanzar NPE y queda al final)
        Proveedor provSinTiempo = new Proveedor();
        provSinTiempo.setId(40L);
        provSinTiempo.setNit("600333444-4");
        provSinTiempo.setNombre("Suministros Norte");
        provSinTiempo.setTiempoEntregaDias(null);
        provSinTiempo.setActivo(true);

        PiezaProveedor pp1A = new PiezaProveedor();
        pp1A.setPieza(pieza);
        pp1A.setProveedor(provAlternativo);
        pp1A.setCostoPactado(new BigDecimal("27000.00"));

        PiezaProveedor pp2A = new PiezaProveedor();
        pp2A.setPieza(pieza2);
        pp2A.setProveedor(provAlternativo);
        pp2A.setCostoPactado(new BigDecimal("14000.00"));

        PiezaProveedor pp1B = new PiezaProveedor();
        pp1B.setPieza(pieza);
        pp1B.setProveedor(provRapido);
        pp1B.setCostoPactado(new BigDecimal("29000.00"));

        PiezaProveedor pp2B = new PiezaProveedor();
        pp2B.setPieza(pieza2);
        pp2B.setProveedor(provRapido);
        pp2B.setCostoPactado(new BigDecimal("15000.00"));

        PiezaProveedor pp1C = new PiezaProveedor();
        pp1C.setPieza(pieza);
        pp1C.setProveedor(provSinTiempo);
        pp1C.setCostoPactado(new BigDecimal("26000.00"));

        when(pedidoRepository.findDetalleById(50L)).thenReturn(Optional.of(pedido));
        when(piezaProveedorRepository.findByPieza_IdOrderByPrioridadAsc(100L))
                .thenReturn(List.of(pp1C, pp1A, pp1B));
        when(piezaProveedorRepository.findByPieza_IdOrderByPrioridadAsc(101L))
                .thenReturn(List.of(pp2A, pp2B));

        List<ProveedorAlternativoDto> alternativos = service.sugerirAlternativos(50L);

        assertEquals(3, alternativos.size());
        assertEquals(30L, alternativos.get(0).proveedorId());
        assertEquals(2, alternativos.get(0).piezasConTarifaPactada());
        assertEquals(20L, alternativos.get(1).proveedorId());
        assertEquals(2, alternativos.get(1).piezasConTarifaPactada());
        assertEquals(40L, alternativos.get(2).proveedorId());
        assertNull(alternativos.get(2).tiempoEntregaDias());
        assertEquals(new BigDecimal("108000.00"), alternativos.get(2).costoTotalEstimado());
        assertEquals(new BigDecimal("-6000.00"), alternativos.get(2).diferenciaCosto());
    }

    @Test
    void marcarIncumplimientoActualizaEstadoYMotivo() {
        PedidoProveedor pedido = construirPedidoBase(50L, provPrincipal, EstadoPedido.ENVIADO);
        when(pedidoRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(pedido));
        when(pedidoRepository.save(any(PedidoProveedor.class))).thenAnswer(inv -> inv.getArgument(0));

        PedidoProveedorDto dto = service.marcarIncumplimiento(
                50L, new MarcarIncumplimientoRequest("  Proveedor no entregó en fecha pactada  ")
        );
        assertEquals(EstadoPedido.INCUMPLIDO, dto.estado());
        assertEquals("Proveedor no entregó en fecha pactada", dto.motivoIncumplimiento());
    }

    @Test
    void reasignarInvocaFuncionSqlYRetornaPedidoOriginalYNuevo() {
        PedidoProveedor originalReasignado = construirPedidoBase(50L, provPrincipal, EstadoPedido.REASIGNADO);
        originalReasignado.setMotivoIncumplimiento("Retraso crítico");

        PedidoProveedor nuevoGenerado = construirPedidoBase(51L, provAlternativo, EstadoPedido.GENERADO);
        nuevoGenerado.setPedidoOrigen(originalReasignado);
        nuevoGenerado.setTotalCosto(new BigDecimal("93000.00"));

        when(nativeQuery.getSingleResult()).thenReturn("1", 51L);
        when(pedidoRepository.findDetalleById(50L)).thenReturn(Optional.of(originalReasignado));
        when(pedidoRepository.findDetalleById(51L)).thenReturn(Optional.of(nuevoGenerado));

        ReasignacionPedidoResponse resp = service.reasignar(50L, new ReasignarPedidoRequest(20L, "Retraso crítico"));

        assertEquals(EstadoPedido.REASIGNADO, resp.pedidoOriginal().estado());
        assertEquals(51L, resp.pedidoNuevo().id());
        assertEquals(50L, resp.pedidoNuevo().pedidoOrigenId());
        assertEquals(EstadoPedido.GENERADO, resp.pedidoNuevo().estado());
    }

    @Test
    void reasignarTraduceErrorDeFuncionSqlAConflicto() {
        when(nativeQuery.getSingleResult()).thenReturn("1")
                .thenThrow(new PersistenceException(new RuntimeException("ERROR: No se puede reasignar un pedido en estado RECIBIDO.")));

        ConflictoException ex = assertThrows(ConflictoException.class,
                () -> service.reasignar(50L, new ReasignarPedidoRequest(20L, "Motivo")));
        assertTrue(ex.getMessage().contains("No se puede reasignar"));
    }

    private PedidoProveedor construirPedidoBase(Long id, Proveedor prov, EstadoPedido estado) {
        PedidoProveedor p = new PedidoProveedor();
        p.setId(id);
        p.setProveedor(prov);
        p.setUsuario(admin);
        p.setFechaEntregaEstimada(LocalDate.now().plusDays(1));
        p.setEstado(estado);
        p.setTotalCosto(new BigDecimal("84000.00"));

        DetallePedidoProveedor d = new DetallePedidoProveedor();
        d.setId(1L);
        d.setPieza(pieza);
        d.setCantidad(3);
        d.setCostoUnitarioPactado(new BigDecimal("28000.00"));
        d.setSubtotal(new BigDecimal("84000.00"));
        p.agregarDetalle(d);
        return p;
    }
}