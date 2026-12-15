package com.soulmotors.api.bi.dto;
import java.math.BigDecimal;
public record CumplimientoProveedorDto(Long proveedorId, String nit, String proveedorNombre, Integer tiempoPactadoDias, boolean activo, long totalPedidos, long pedidosRecibidos, long recibidosATiempo, long recibidosConRetraso, long pedidosIncumplidosOReasignados, BigDecimal tasaCumplimientoPorcentaje, BigDecimal promedioDiasEntregaReal) {}
