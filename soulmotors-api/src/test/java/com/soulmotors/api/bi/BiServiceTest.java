package com.soulmotors.api.bi;

import com.soulmotors.api.bi.dto.*;
import com.soulmotors.api.bi.model.GranularidadBi;
import com.soulmotors.api.bi.repository.BiQueryRepository;
import com.soulmotors.api.bi.service.BiService;
import com.soulmotors.api.common.ConflictoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BiServiceTest {

    @Mock
    private BiQueryRepository biQueryRepository;

    @InjectMocks
    private BiService biService;

    @Test
    void obtenerResumenDashboard_consolidaTodasLasVistasConParametrosNormalizados() {
        LocalDate desde = LocalDate.of(2026, 1, 1);
        LocalDate hasta = LocalDate.of(2026, 12, 31);

        when(biQueryRepository.consultarIngresosPnl(GranularidadBi.MES, desde, hasta))
                .thenReturn(List.of(new IngresosPnlDto("MES", desde, 5L, 10L,
                        new BigDecimal("1500.00"), new BigDecimal("2500.00"),
                        new BigDecimal("4000.00"), new BigDecimal("1200.00"), new BigDecimal("2800.00"))));
        when(biQueryRepository.consultarArqueoCaja(GranularidadBi.MES, desde, hasta)).thenReturn(List.of());
        when(biQueryRepository.consultarVentasVendedor(GranularidadBi.MES, desde, hasta)).thenReturn(List.of());
        when(biQueryRepository.consultarTopPiezas(GranularidadBi.MES, desde, hasta, 10)).thenReturn(List.of());
        when(biQueryRepository.consultarRotacionPiezas(null)).thenReturn(List.of());
        when(biQueryRepository.consultarTasaGarantias(GranularidadBi.MES, desde, hasta)).thenReturn(List.of());
        when(biQueryRepository.consultarCumplimientoProveedores()).thenReturn(List.of());
        when(biQueryRepository.consultarConteoEstados()).thenReturn(List.of());
        when(biQueryRepository.consultarAlertasStock()).thenReturn(List.of());

        DashboardBiResumenDto resumen = biService.obtenerResumenDashboard("mes", desde, hasta, 0);

        assertEquals(GranularidadBi.MES, resumen.granularidad());
        assertEquals(desde, resumen.desde());
        assertEquals(hasta, resumen.hasta());
        assertEquals(1, resumen.ingresosPnl().size());
        verify(biQueryRepository).consultarTopPiezas(GranularidadBi.MES, desde, hasta, 10);
    }

    @Test
    void obtenerTopPiezas_limitaMaximoA50() {
        biService.obtenerTopPiezas("SEMANA", null, null, 200);

        verify(biQueryRepository).consultarTopPiezas(GranularidadBi.SEMANA, null, null, 50);
    }

    @Test
    void obtenerIngresosPnl_lanzaConflictoSiDesdeEsPosteriorAHasta() {
        LocalDate desde = LocalDate.of(2026, 6, 10);
        LocalDate hasta = LocalDate.of(2026, 6, 1);

        assertThrows(ConflictoException.class,
                () -> biService.obtenerIngresosPnl("DIA", desde, hasta));

        verifyNoInteractions(biQueryRepository);
    }

    @Test
    void obtenerIngresosPnl_lanzaConflictoSiGranularidadEsInvalida() {
        assertThrows(ConflictoException.class,
                () -> biService.obtenerIngresosPnl("TRIMESTRE", null, null));

        verifyNoInteractions(biQueryRepository);
    }

    @Test
    void consultarEndpointsSinPeriodo_delegaAlRepositorio() {
        when(biQueryRepository.consultarRotacionPiezas("ALTA")).thenReturn(List.of());
        when(biQueryRepository.consultarCumplimientoProveedores()).thenReturn(List.of());
        when(biQueryRepository.consultarConteoEstados()).thenReturn(List.of());
        when(biQueryRepository.consultarAlertasStock()).thenReturn(List.of());

        assertTrue(biService.obtenerRotacionPiezas("ALTA").isEmpty());
        assertTrue(biService.obtenerCumplimientoProveedores().isEmpty());
        assertTrue(biService.obtenerConteoEstados().isEmpty());
        assertTrue(biService.obtenerAlertasStock().isEmpty());
    }
}