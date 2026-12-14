package com.soulmotors.api.cliente;

import com.soulmotors.api.auditoria.AuditoriaSesionBd;
import com.soulmotors.api.cliente.dto.ClienteDto;
import com.soulmotors.api.common.Pagina;
import com.soulmotors.api.moto.MotoService;
import com.soulmotors.api.moto.Vehiculo;
import com.soulmotors.api.moto.VehiculoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClienteVehiculosBatchTest {

    @Mock
    private ClienteRepository clienteRepository;

    @Mock
    private VehiculoRepository vehiculoRepository;

    @Mock
    private MotoService motoService;

    @Mock
    private AuditoriaSesionBd auditoriaSesionBd;

    @InjectMocks
    private ClienteService clienteService;

    @Test
    void listar_incluyeVehiculosEnLoteSinConsultasNMasUno() {
        Cliente c1 = new Cliente("1001", "Ana G\u00f3mez", "3001112233");
        ReflectionTestUtils.setField(c1, "id", 1L);
        Cliente c2 = new Cliente("1002", "Luis D\u00edaz", "3004445566");
        ReflectionTestUtils.setField(c2, "id", 2L);

        Vehiculo m1 = new Vehiculo(c1, "AAA111", "Yamaha", "FZ 2.0");
        ReflectionTestUtils.setField(m1, "id", 10L);
        Vehiculo m2 = new Vehiculo(c1, "BBB222", "Honda", "CB190R");
        ReflectionTestUtils.setField(m2, "id", 11L);

        PageRequest pageable = PageRequest.of(0, 20);
        when(clienteRepository.findAll(pageable)).thenReturn(new PageImpl<>(List.of(c1, c2), pageable, 2));
        when(vehiculoRepository.findByClienteIdInOrderByPlacaAsc(List.of(1L, 2L))).thenReturn(List.of(m1, m2));

        Pagina<ClienteDto> resultado = clienteService.listar(null, pageable);

        assertEquals(2, resultado.contenido().size());
        assertEquals(2, resultado.contenido().get(0).vehiculos().size());
        assertEquals("AAA111", resultado.contenido().get(0).vehiculos().get(0).placa());
        assertEquals("BBB222", resultado.contenido().get(0).vehiculos().get(1).placa());
        assertTrue(resultado.contenido().get(1).vehiculos().isEmpty());

        verify(vehiculoRepository, times(1)).findByClienteIdInOrderByPlacaAsc(List.of(1L, 2L));
        verify(vehiculoRepository, never()).findByClienteIdOrderByPlaca(any());
    }
}
