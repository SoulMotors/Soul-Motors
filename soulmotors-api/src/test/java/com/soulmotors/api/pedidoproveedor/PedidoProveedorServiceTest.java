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
    void recibirPedidoIncrementaStockYRegistraMovimientoEntrada() {
        PedidoProveedor pedido = construirPedidoBase(50L, provPrincipal, EstadoPedido.ENVIADO);
        when(pedidoRepository.findDetalleById(50L)).thenReturn(Optional.of(pedido));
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
    void marcarIncumplimientoActualizaEstadoYMotivo() {
        PedidoProveedor pedido = construirPedidoBase(50L, provPrincipal, EstadoPedido.ENVIADO);
        when(pedidoRepository.findDetalleById(50L)).thenReturn(Optional.of(pedido));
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