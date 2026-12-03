package com.soulmotors.api.bi.dto;
import java.math.BigDecimal;
public record AlertaStockDto(Long piezaId, String sku, String piezaNombre, String categoria, int stockActual, int stockMinimo, int unidadesFaltantes, String nivelAlerta, Long proveedorPrincipalId, String proveedorPrincipalNombre, BigDecimal costoReposicionUnitario, Integer tiempoEntregaDias) {}
