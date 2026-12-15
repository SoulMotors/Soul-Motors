package com.soulmotors.api.auditoria;

import com.soulmotors.api.common.NoEncontradoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.mockito.ArgumentMatchers;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditoriaServiceTest {

    @Mock
    private RegistroAuditoriaRepository auditoriaRepository;

    @InjectMocks
    private AuditoriaService auditoriaService;

    @Test
    @SuppressWarnings("unchecked")
    void consultarPaginado_devuelveResultadosOrdenadosYNormalizaFiltros() {
        RegistroAuditoria reg = crearRegistro(10L, "orden_trabajo", "UPDATE", Map.of("estado", "EN_PROCESO"));
        Page<RegistroAuditoria> page = new PageImpl<>(List.of(reg));

        when(auditoriaRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(page);

        PaginaAuditoriaDto resultado = auditoriaService.consultarPaginado(
                1L,
                "  orden_trabajo  ",
                " UPDATE ",
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 2),
                0,
                20
        );

        assertEquals(1, resultado.totalElementos());
        assertEquals("orden_trabajo", resultado.contenido().get(0).tablaAfectada());
        assertEquals("Sistema / Trigger BD", resultado.contenido().get(0).usuarioNombre());
        verify(auditoriaRepository).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void consultarPaginado_lanzaExcepcionSiDesdeEsPosteriorAHasta() {
        LocalDate desde = LocalDate.of(2026, 12, 10);
        LocalDate hasta = LocalDate.of(2026, 12, 1);

        assertThrows(IllegalArgumentException.class, () ->
                auditoriaService.consultarPaginado(null, null, null, desde, hasta, 0, 20)
        );
        verifyNoInteractions(auditoriaRepository);
    }

    @Test
    @SuppressWarnings("unchecked")
    void consultarPaginado_limitaTamanioMaximoDePagina() {
        when(auditoriaRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        auditoriaService.consultarPaginado(null, "   ", "", null, null, -2, 500);

        verify(auditoriaRepository).findAll(
             ArgumentMatchers.<Specification<RegistroAuditoria>>any(),
             argThat((Pageable p) -> p.getPageNumber() == 0 && p.getPageSize() == 100)
     );
    }

    @Test
    void obtenerPorId_lanzaNoEncontradoSiNoExiste() {
        when(auditoriaRepository.findConUsuarioById(99L)).thenReturn(Optional.empty());

        assertThrows(NoEncontradoException.class, () -> auditoriaService.obtenerPorId(99L));
    }

    @Test
    void listarTablasAuditadas_retornaListaDelRepositorio() {
        when(auditoriaRepository.listarTablasAuditadas())
                .thenReturn(List.of("orden_trabajo", "pedido_proveedor", "pieza"));

        List<String> tablas = auditoriaService.listarTablasAuditadas();

        assertEquals(3, tablas.size());
        assertTrue(tablas.contains("orden_trabajo"));
    }

    private RegistroAuditoria crearRegistro(Long id, String tabla, String accion, Map<String, Object> detalle) {
        RegistroAuditoria r = new RegistroAuditoria();
        ReflectionTestUtils.setField(r, "id", id);
        ReflectionTestUtils.setField(r, "tablaAfectada", tabla);
        ReflectionTestUtils.setField(r, "accion", accion);
        ReflectionTestUtils.setField(r, "detalle", detalle);
        ReflectionTestUtils.setField(r, "creadoAt", LocalDateTime.now());
        return r;
    }
}