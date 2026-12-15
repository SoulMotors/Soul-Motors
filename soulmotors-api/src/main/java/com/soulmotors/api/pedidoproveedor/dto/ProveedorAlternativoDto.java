package com.soulmotors.api.pedidoproveedor.dto;

import java.math.BigDecimal;

public record ProveedorAlternativoDto(
        Long proveedorId,
        String nit,
        String nombre,
        Integer tiempoEntregaDias,
        BigDecimal costoTotalEstimado,
        BigDecimal diferenciaCosto,
        int piezasConTarifaPactada,
        int totalPiezasPedido
) {
}