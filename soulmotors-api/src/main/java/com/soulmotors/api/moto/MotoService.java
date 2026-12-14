package com.soulmotors.api.moto;

import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.soulmotors.api.auditoria.AuditoriaSesionBd;
import com.soulmotors.api.cliente.Cliente;
import com.soulmotors.api.cliente.ClienteRepository;
import com.soulmotors.api.common.ConflictoException;
import com.soulmotors.api.common.NoEncontradoException;
import com.soulmotors.api.common.Normalizar;
import com.soulmotors.api.common.Pagina;
import com.soulmotors.api.moto.dto.MotoDto;
import com.soulmotors.api.moto.dto.MotoRequest;

@Service
public class MotoService {

    private final VehiculoRepository vehiculos;
    private final ClienteRepository clientes;

    @Autowired(required = false)
    private AuditoriaSesionBd auditoriaSesionBd;

    public MotoService(VehiculoRepository vehiculos, ClienteRepository clientes) {
        this.vehiculos = vehiculos;
        this.clientes = clientes;
    }

    @Transactional(readOnly = true)
    public Pagina<MotoDto> listar(String placa, Pageable pageable) {
        if (placa == null || placa.isBlank()) {
            return Pagina.de(vehiculos.findAllBy(pageable), MotoDto::de);
        }
        String placaNorm = normalizarPlacaBusqueda(placa);
        return Pagina.de(vehiculos.buscarPorPlacaNormalizada(placaNorm, pageable), MotoDto::de);
    }

    @Transactional(readOnly = true)
    public MotoDto obtener(Long id) {
        return MotoDto.de(buscar(id));
    }

    @Transactional
    public MotoDto crear(Cliente cliente, MotoRequest req) {
        registrarActorAuditoria();
        String placa = Normalizar.placa(req.placa());
        if (vehiculos.existsByPlaca(placa)) {
            throw placaRepetida(placa);
        }
        Vehiculo moto = new Vehiculo(cliente, placa, Normalizar.texto(req.marca()), Normalizar.texto(req.modelo()));
        return MotoDto.de(vehiculos.saveAndFlush(moto));
    }

    @Transactional
    public MotoDto actualizar(Long id, MotoRequest req) {
        registrarActorAuditoria();
        Vehiculo moto = buscar(id);
        String placa = Normalizar.placa(req.placa());
        if (vehiculos.existsByPlacaAndIdNot(placa, id)) {
            throw placaRepetida(placa);
        }
        if (req.clienteId() != null && !req.clienteId().equals(moto.getCliente().getId())) {
            Cliente nuevo = clientes.findById(req.clienteId())
                    .orElseThrow(() -> new NoEncontradoException("No existe el cliente con id " + req.clienteId()));
            moto.asignarCliente(nuevo);
        }
        moto.actualizar(placa, Normalizar.texto(req.marca()), Normalizar.texto(req.modelo()));
        vehiculos.flush();
        return MotoDto.de(moto);
    }

    @Transactional
    public void eliminar(Long id) {
        registrarActorAuditoria();
        vehiculos.delete(buscar(id));
        vehiculos.flush();
    }

    private Vehiculo buscar(Long id) {
        return vehiculos.findWithClienteById(id)
                .orElseThrow(() -> new NoEncontradoException("No existe la motocicleta con id " + id));
    }

    private void registrarActorAuditoria() {
        if (auditoriaSesionBd != null) {
            auditoriaSesionBd.registrarActorActual();
        }
    }

    private static String normalizarPlacaBusqueda(String placa) {
        return placa.trim().toUpperCase(Locale.ROOT).replace("-", "").replace(" ", "");
    }

    private static ConflictoException placaRepetida(String placa) {
        return new ConflictoException("Ya existe una motocicleta con la placa " + placa,
                Map.of("placa", "Placa ya registrada"));
    }
}
