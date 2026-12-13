package com.soulmotors.api.orden;

import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.garantia.GarantiaOrdenRepository;
import com.soulmotors.api.moto.Vehiculo;
import com.soulmotors.api.moto.VehiculoRepository;
import com.soulmotors.api.usuario.Rol;
import com.soulmotors.api.usuario.Usuario;
import com.soulmotors.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.BeanUtils;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrdenTrabajoServiceTest {

    @Mock
    private OrdenTrabajoRepository ordenRepository;

    @Mock
    private VehiculoRepository vehiculoRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private GarantiaOrdenRepository garantiaRepository;

    @InjectMocks
    private OrdenTrabajoService ordenTrabajoService;

    private Usuario mecanico;
    private Usuario admin;
    private Vehiculo vehiculo;

    @BeforeEach
    void setUp() {
        admin = crearUsuario(1L, "Admin General", "admin", Rol.ADMINISTRADOR, true);
        mecanico = crearUsuario(2L, "Mecánico Juan", "empleado1", Rol.MECANICO, true);

        vehiculo = BeanUtils.instantiateClass(Vehiculo.class);
        ReflectionTestUtils.setField(vehiculo, "id", 10L);
        ReflectionTestUtils.setField(vehiculo, "placa", "CCC789");
        ReflectionTestUtils.setField(vehiculo, "marca", "Honda");
        ReflectionTestUtils.setField(vehiculo, "modelo", "CB190R");

        autenticar("empleado1");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void avanzarEstado_deEnProcesoAFinalizada_conPiezasPendientes_lanzaConflicto() {
        OrdenTrabajo orden = crearOrden(13L, EstadoOrden.EN_PROCESO);
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(orden));
        when(ordenRepository.contarPiezasPendientesAprobacion(13L)).thenReturn(2L);

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.avanzarEstado(13L, null)
        );

        assertTrue(ex.getMessage().contains("2 solicitud(es) de piezas pendientes"));
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void avanzarEstado_deEnProcesoAFinalizada_sinPiezasPendientesYConChecklist_finalizaOrden() {
        OrdenTrabajo orden = crearOrden(13L, EstadoOrden.EN_PROCESO);
        when(usuarioRepository.findByCorreoOrUsername("empleado1")).thenReturn(Optional.of(mecanico));
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(orden));
        when(ordenRepository.contarPiezasPendientesAprobacion(13L)).thenReturn(0L);
        when(garantiaRepository.existsByOrdenId(13L)).thenReturn(true);
        when(ordenRepository.contarPiezasActivas(13L)).thenReturn(3);
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> inv.getArgument(0));

        OrdenTrabajoDto resultado = ordenTrabajoService.avanzarEstado(13L, null);

        assertEquals(EstadoOrden.FINALIZADA, resultado.estado());
        assertEquals(3, resultado.cantidadPiezas());
        assertEquals(5, resultado.checklistCompletados());
        assertEquals(Long.valueOf(2L), resultado.mecanicoAsignadoId());
    }

    @Test
    void avanzarEstado_deFinalizadaAEntregada_sinPagoRegistrado_lanzaConflicto() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(19L, EstadoOrden.FINALIZADA);
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(19L)).thenReturn(Optional.of(orden));
        when(garantiaRepository.existsByOrdenId(19L)).thenReturn(true);
        when(ordenRepository.tienePagoRegistrado(19L)).thenReturn(false);

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.avanzarEstado(19L, null)
        );

        assertTrue(ex.getMessage().contains("registrar el pago"));
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void avanzarEstado_deFinalizadaAEntregada_conGarantiaYPago_entregaOrden() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(19L, EstadoOrden.FINALIZADA);
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(19L)).thenReturn(Optional.of(orden));
        when(garantiaRepository.existsByOrdenId(19L)).thenReturn(true);
        when(ordenRepository.tienePagoRegistrado(19L)).thenReturn(true);
        when(ordenRepository.contarPiezasActivas(19L)).thenReturn(1);
        when(ordenRepository.saveAndFlush(any(OrdenTrabajo.class))).thenAnswer(inv -> inv.getArgument(0));

        OrdenTrabajoDto resultado = ordenTrabajoService.avanzarEstado(19L, null);

        assertEquals(EstadoOrden.ENTREGADA, resultado.estado());
    }

    @Test
    void avanzarEstado_modificarManoObraEnOrdenPagada_lanzaConflicto() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(19L, EstadoOrden.FINALIZADA);
        AvanzarEstadoRequest req = mock(AvanzarEstadoRequest.class);
        when(req.costoManoObra()).thenReturn(new BigDecimal("60000"));
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(19L)).thenReturn(Optional.of(orden));
        when(ordenRepository.tienePagoRegistrado(19L)).thenReturn(true);

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.avanzarEstado(19L, req)
        );

        assertTrue(ex.getMessage().contains("pago registrado"));
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void retrocederEstado_enOrdenPagada_lanzaConflictoSinFallback() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(19L, EstadoOrden.FINALIZADA);
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(19L)).thenReturn(Optional.of(orden));
        when(ordenRepository.tienePagoRegistrado(19L)).thenReturn(true);

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.retrocederEstado(19L)
        );

        assertTrue(ex.getMessage().contains("pago registrado"));
        verify(ordenRepository, never()).findById(any());
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void cancelar_enOrdenPagada_lanzaConflictoSinFallback() {
        autenticar("admin");
        OrdenTrabajo orden = crearOrden(19L, EstadoOrden.FINALIZADA);
        CancelarOrdenRequest req = mock(CancelarOrdenRequest.class);
        when(req.motivoCancelacion()).thenReturn("Cliente desiste");
        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findByIdForUpdate(19L)).thenReturn(Optional.of(orden));
        when(ordenRepository.tienePagoRegistrado(19L)).thenReturn(true);

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> ordenTrabajoService.cancelar(19L, req)
        );

        assertTrue(ex.getMessage().contains("pago registrado"));
        verify(ordenRepository, never()).findById(any());
        verify(ordenRepository, never()).saveAndFlush(any());
    }

    @Test
    void avanzarEstado_cuandoOrdenNoExiste_noHaceFallbackAFindById() {
        when(ordenRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

        assertThrows(
                NoEncontradoException.class,
                () -> ordenTrabajoService.avanzarEstado(999L, null)
        );

        verify(ordenRepository, never()).findById(any());
    }

    @Test
    void listar_devuelveConteosRealesDePiezasYChecklistParaAdmin() {
        autenticar("admin");
        OrdenTrabajo conChecklist = crearOrden(13L, EstadoOrden.EN_PROCESO);
        OrdenTrabajo sinChecklist = crearOrden(19L, EstadoOrden.DIAGNOSTICO);

        when(usuarioRepository.findByCorreoOrUsername("admin")).thenReturn(Optional.of(admin));
        when(ordenRepository.findAllByOrderByCreadoAtDesc()).thenReturn(List.of(conChecklist, sinChecklist));
        when(ordenRepository.contarPiezasActivas(13L)).thenReturn(3);
        when(garantiaRepository.existsByOrdenId(13L)).thenReturn(true);
        when(ordenRepository.contarPiezasActivas(19L)).thenReturn(0);
        when(garantiaRepository.existsByOrdenId(19L)).thenReturn(false);

        List<OrdenTrabajoDto> lista = ordenTrabajoService.listar(null);

        assertEquals(2, lista.size());
        assertEquals(3, lista.get(0).cantidadPiezas());
        assertEquals(5, lista.get(0).checklistCompletados());
        assertEquals(0, lista.get(1).cantidadPiezas());
        assertEquals(0, lista.get(1).checklistCompletados());
    }

    private OrdenTrabajo crearOrden(Long id, EstadoOrden estado) {
        OrdenTrabajo o = new OrdenTrabajo();
        ReflectionTestUtils.setField(o, "id", id);
        o.setVehiculo(vehiculo);
        o.setMecanicoAsignado(mecanico);
        o.setEstado(estado);
        o.setViabilidadTecnica(Boolean.TRUE);
        o.setCostoManoObra(new BigDecimal("40000"));
        o.setTotalOrden(new BigDecimal("40000"));
        return o;
    }

    private void autenticar(String principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of())
        );
    }

    private Usuario crearUsuario(Long id, String nombre, String username, Rol rol, boolean activo) {
        Usuario u = BeanUtils.instantiateClass(Usuario.class);
        ReflectionTestUtils.setField(u, "id", id);
        ReflectionTestUtils.setField(u, "nombre", nombre);
        ReflectionTestUtils.setField(u, "username", username);
        ReflectionTestUtils.setField(u, "rol", rol);
        ReflectionTestUtils.setField(u, "activo", activo);
        return u;
    }
}