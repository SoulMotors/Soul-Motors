package com.soulmotors.api.garantia;

import com.soulmotors.api.auditoria.AuditoriaSesionBd;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.orden.EstadoOrden;
import com.soulmotors.api.orden.OrdenTrabajo;
import com.soulmotors.api.orden.OrdenTrabajoRepository;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GarantiaOrdenServiceTest {

    @Mock
    private GarantiaOrdenRepository garantiaRepository;

    @Mock
    private OrdenTrabajoRepository ordenRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private AuditoriaSesionBd auditoriaSesionBd;

    @InjectMocks
    private GarantiaOrdenService garantiaOrdenService;

    private Usuario mecanicoAsignado;
    private Usuario otroMecanico;
    private OrdenTrabajo orden;

    @BeforeEach
    void setUp() {
        mecanicoAsignado = crearUsuario(2L, "Mec\u00e1nico Juan", "empleado1", "juan@soulmotors.com", Rol.MECANICO);
        otroMecanico = crearUsuario(3L, "Mec\u00e1nico Pedro", "empleado2", "pedro@soulmotors.com", Rol.MECANICO);

        orden = new OrdenTrabajo();
        ReflectionTestUtils.setField(orden, "id", 13L);
        orden.setMecanicoAsignado(mecanicoAsignado);
        orden.setEstado(EstadoOrden.EN_PROCESO);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void obtenerPorOrden_cuandoUsuarioNoExisteEnBd_lanzaAccessDeniedYNoOmiteValidacion() {
        autenticar("desconocido@soulmotors.com");
        when(ordenRepository.findById(13L)).thenReturn(Optional.of(orden));
        when(usuarioRepository.findByCorreoOrUsername("desconocido@soulmotors.com")).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> garantiaOrdenService.obtenerPorOrden(13L));
        verify(garantiaRepository, never()).findByOrdenId(any());
    }

    @Test
    void obtenerPorOrden_sinAutenticacion_lanzaAccessDenied() {
        SecurityContextHolder.clearContext();
        when(ordenRepository.findById(13L)).thenReturn(Optional.of(orden));

        assertThrows(AccessDeniedException.class, () -> garantiaOrdenService.obtenerPorOrden(13L));
        verify(garantiaRepository, never()).findByOrdenId(any());
    }

    @Test
    void obtenerPorOrden_mecanicoAutenticadoPorCorreoEnOrdenAjena_lanzaAccessDenied() {
        autenticar("pedro@soulmotors.com");
        when(ordenRepository.findById(13L)).thenReturn(Optional.of(orden));
        when(usuarioRepository.findByCorreoOrUsername("pedro@soulmotors.com")).thenReturn(Optional.of(otroMecanico));

        assertThrows(AccessDeniedException.class, () -> garantiaOrdenService.obtenerPorOrden(13L));
        verify(garantiaRepository, never()).findByOrdenId(any());
    }

    @Test
    void registrarChecklistYGarantia_cuandoUsuarioNoExisteEnBd_lanzaAccessDenied() {
        autenticar("desconocido");
        EmitirGarantiaRequest req = mock(EmitirGarantiaRequest.class);
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(orden));
        when(usuarioRepository.findByCorreoOrUsername("desconocido")).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class, () -> garantiaOrdenService.registrarChecklistYGarantia(13L, req));
        verify(garantiaRepository, never()).saveAndFlush(any());
    }

    @Test
    void registrarChecklistYGarantia_cuandoYaExisteGarantia_impideRecertificacionConLock() {
        autenticar("juan@soulmotors.com");
        EmitirGarantiaRequest req = mock(EmitirGarantiaRequest.class);
        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(orden));
        when(usuarioRepository.findByCorreoOrUsername("juan@soulmotors.com")).thenReturn(Optional.of(mecanicoAsignado));
        when(garantiaRepository.existsByOrdenId(13L)).thenReturn(true);

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> garantiaOrdenService.registrarChecklistYGarantia(13L, req)
        );

        assertTrue(ex.getMessage().contains("no puede recertificarse"));
        verify(auditoriaSesionBd).registrarActor(mecanicoAsignado);
        verify(ordenRepository).findByIdForUpdate(13L);
        verify(ordenRepository, never()).findById(any());
        verify(garantiaRepository, never()).saveAndFlush(any());
    }

    @Test
    void registrarChecklistYGarantia_enColisionConcurrente_lanzaConflicto() {
        autenticar("juan@soulmotors.com");
        EmitirGarantiaRequest req = mockRequestValido();

        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(orden));
        when(usuarioRepository.findByCorreoOrUsername("juan@soulmotors.com")).thenReturn(Optional.of(mecanicoAsignado));
        when(garantiaRepository.existsByOrdenId(13L)).thenReturn(false);
        when(garantiaRepository.saveAndFlush(any(GarantiaOrden.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        ConflictoException ex = assertThrows(
                ConflictoException.class,
                () -> garantiaOrdenService.registrarChecklistYGarantia(13L, req)
        );

        assertTrue(ex.getMessage().contains("no puede recertificarse"));
    }

    @Test
    void registrarChecklistYGarantia_mecanicoAutenticadoPorCorreoEnOrdenPropia_guardaGarantia() {
        autenticar("juan@soulmotors.com");
        EmitirGarantiaRequest req = mockRequestValido();

        when(ordenRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(orden));
        when(usuarioRepository.findByCorreoOrUsername("juan@soulmotors.com")).thenReturn(Optional.of(mecanicoAsignado));
        when(garantiaRepository.existsByOrdenId(13L)).thenReturn(false);
        when(garantiaRepository.saveAndFlush(any(GarantiaOrden.class))).thenAnswer(inv -> inv.getArgument(0));

        GarantiaDto resultado = garantiaOrdenService.registrarChecklistYGarantia(13L, req);

        assertEquals(EstadoGarantia.VIGENTE, resultado.estadoGarantia());
        verify(auditoriaSesionBd).registrarActor(mecanicoAsignado);
        verify(ordenRepository).findByIdForUpdate(13L);
        verify(garantiaRepository).saveAndFlush(any(GarantiaOrden.class));
    }

    @Test
    void validarChecklistYGarantiaCompletos_reutilizableParaCobroYEntrega_validaTodosLosRequisitos() {
        GarantiaOrden valida = new GarantiaOrden();
        valida.setOrden(orden);
        valida.setKmEntrega(15000);
        valida.setDiasCobertura(30);
        valida.setKmLimiteCobertura(17000);
        valida.setFechaVencimiento(LocalDate.now().plusDays(30));
        valida.setChkTorqueSeguridad(true);
        valida.setChkFrenosTransmision(true);
        valida.setChkSistemaElectrico(true);
        valida.setChkEstanqueidadEmpaques(true);
        valida.setChkPruebaRutaAprobada(true);

        when(garantiaRepository.findByOrdenId(13L)).thenReturn(Optional.of(valida));
        assertDoesNotThrow(() -> garantiaOrdenService.validarChecklistYGarantiaCompletos(13L, "entregar"));

        valida.setChkSistemaElectrico(false);
        assertThrows(ConflictoException.class,
                () -> garantiaOrdenService.validarChecklistYGarantiaCompletos(13L, "entregar"));

        when(garantiaRepository.findByOrdenId(99L)).thenReturn(Optional.empty());
        assertThrows(ConflictoException.class,
                () -> garantiaOrdenService.validarChecklistYGarantiaCompletos(99L, "entregar"));
    }

    private EmitirGarantiaRequest mockRequestValido() {
        EmitirGarantiaRequest req = mock(EmitirGarantiaRequest.class);
        when(req.chkTorqueSeguridad()).thenReturn(true);
        when(req.chkFrenosTransmision()).thenReturn(true);
        when(req.chkSistemaElectrico()).thenReturn(true);
        when(req.chkEstanqueidadEmpaques()).thenReturn(true);
        when(req.chkPruebaRutaAprobada()).thenReturn(true);
        when(req.kmEntrega()).thenReturn(15000);
        when(req.kmLimiteCobertura()).thenReturn(17000);
        when(req.diasCobertura()).thenReturn(30);
        return req;
    }

    private void autenticar(String principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of())
        );
    }

    private Usuario crearUsuario(Long id, String nombre, String username, String correo, Rol rol) {
        Usuario u = BeanUtils.instantiateClass(Usuario.class);
        ReflectionTestUtils.setField(u, "id", id);
        ReflectionTestUtils.setField(u, "nombre", nombre);
        ReflectionTestUtils.setField(u, "username", username);
        ReflectionTestUtils.setField(u, "correo", correo);
        ReflectionTestUtils.setField(u, "rol", rol);
        ReflectionTestUtils.setField(u, "activo", true);
        return u;
    }
}
