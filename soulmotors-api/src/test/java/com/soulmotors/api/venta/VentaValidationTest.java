package com.soulmotors.api.venta;

import com.soulmotors.api.cliente.ClienteRepository;
import com.soulmotors.api.inventario.repository.PiezaRepository;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VentaValidationTest {

    @Test
    void listarVentasConClienteNullDevuelveConsumidorFinalSinNullPointerException() {
        VentaMostradorRepository ventaRepo = mock(VentaMostradorRepository.class);
        ClienteRepository clienteRepo = mock(ClienteRepository.class);
        UsuarioRepository usuarioRepo = mock(UsuarioRepository.class);
        PiezaRepository piezaRepo = mock(PiezaRepository.class);
        PagoRepository pagoRepo = mock(PagoRepository.class);
        MovimientoCajaRepository movCajaRepo = mock(MovimientoCajaRepository.class);

        Usuario vendedor = mock(Usuario.class);
        when(vendedor.getId()).thenReturn(2L);
        when(vendedor.getNombre()).thenReturn("Vendedor Prueba");

        VentaMostrador ventaSinCliente = new VentaMostrador();
        ventaSinCliente.setCliente(null);
        ventaSinCliente.setVendedor(vendedor);
        ventaSinCliente.setFechaVenta(LocalDateTime.now());
        ventaSinCliente.setTotal(new BigDecimal("45000.00"));
        ventaSinCliente.setEstado(EstadoVenta.COMPLETADA);

        when(ventaRepo.findAllByOrderByFechaVentaDesc()).thenReturn(List.of(ventaSinCliente));
        when(pagoRepo.findFirstByVentaIdOrderByFechaPagoDesc(any())).thenReturn(Optional.empty());

        VentaService service = new VentaService(
                ventaRepo, clienteRepo, usuarioRepo, piezaRepo, pagoRepo, movCajaRepo
        );

        List<VentaDto> resultado = assertDoesNotThrow(service::listarVentas);

        assertEquals(1, resultado.size());
        assertNull(resultado.get(0).clienteId());
        assertEquals("Consumidor Final", resultado.get(0).clienteNombre());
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