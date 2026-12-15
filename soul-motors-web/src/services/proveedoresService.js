import api from './api';

export const ESTADOS_PEDIDO_PROVEEDOR = [
  'GENERADO',
  'ENVIADO',
  'RECIBIDO',
  'INCUMPLIDO',
  'REASIGNADO'
];

const STORAGE_KEY = 'sm_s3_t06b_pedidos_proveedor_fallback';

const PEDIDOS_RESPALDO = [
  {
    id: 101,
    proveedorId: 1,
    proveedorNit: '900111222-1',
    proveedorNombre: 'Autopartes Andinas S.A.S.',
    usuarioId: 1,
    usuarioNombre: 'Admin Taller',
    pedidoOrigenId: null,
    fechaPedido: '2026-11-28T09:30:00',
    fechaEntregaEstimada: '2026-12-01',
    fechaEntregaReal: null,
    estado: 'INCUMPLIDO',
    totalCosto: 1520000,
    motivoIncumplimiento: 'Retraso logístico en despacho desde bodega central',
    creadoAt: '2026-11-28T09:30:00',
    actualizadoAt: '2026-12-01T16:10:00',
    detalles: [
      {
        repuestoId: 10,
        repuestoNombre: 'Kit de embrague y balinera',
        cantidad: 4,
        costoUnitario: 380000,
        subtotal: 1520000
      }
    ],
    alternativosLocales: [
      {
        proveedorId: 2,
        nit: '900333444-2',
        nombre: 'Repuestos & Motores del Norte',
        prioridad: 1,
        tiempoEntregaDias: 2,
        costoTotalEstimado: 1620000,
        diferenciaCosto: 100000,
        piezasConTarifaPactada: 1,
        totalPiezasPedido: 1
      },
      {
        proveedorId: 3,
        nit: '900555666-3',
        nombre: 'Importadora Torque Express',
        prioridad: 2,
        tiempoEntregaDias: 4,
        costoTotalEstimado: 1460000,
        diferenciaCosto: -60000,
        piezasConTarifaPactada: 1,
        totalPiezasPedido: 1
      }
    ]
  },
  {
    id: 102,
    proveedorId: 2,
    proveedorNit: '900333444-2',
    proveedorNombre: 'Repuestos & Motores del Norte',
    usuarioId: 1,
    usuarioNombre: 'Admin Taller',
    pedidoOrigenId: null,
    fechaPedido: '2026-11-30T11:00:00',
    fechaEntregaEstimada: '2026-12-04',
    fechaEntregaReal: null,
    estado: 'ENVIADO',
    totalCosto: 1160000,
    motivoIncumplimiento: null,
    creadoAt: '2026-11-30T11:00:00',
    actualizadoAt: '2026-11-30T11:15:00',
    detalles: [
      {
        repuestoId: 14,
        repuestoNombre: 'Pastillas de freno cerámicas delanteras',
        cantidad: 8,
        costoUnitario: 145000,
        subtotal: 1160000
      }
    ],
    alternativosLocales: [
      {
        proveedorId: 1,
        nit: '900111222-1',
        nombre: 'Autopartes Andinas S.A.S.',
        prioridad: 1,
        tiempoEntregaDias: 3,
        costoTotalEstimado: 1104000,
        diferenciaCosto: -56000,
        piezasConTarifaPactada: 1,
        totalPiezasPedido: 1
      },
      {
        proveedorId: 4,
        nit: '900777888-4',
        nombre: 'Frenos y Suspensiones del Oriente',
        prioridad: 2,
        tiempoEntregaDias: 1,
        costoTotalEstimado: 1216000,
        diferenciaCosto: 56000,
        piezasConTarifaPactada: 1,
        totalPiezasPedido: 1
      }
    ]
  },
  {
    id: 103,
    proveedorId: 3,
    proveedorNit: '900555666-3',
    proveedorNombre: 'Importadora Torque Express',
    usuarioId: 1,
    usuarioNombre: 'Admin Taller',
    pedidoOrigenId: null,
    fechaPedido: '2026-12-01T15:20:00',
    fechaEntregaEstimada: '2026-12-06',
    fechaEntregaReal: null,
    estado: 'GENERADO',
    totalCosto: 870000,
    motivoIncumplimiento: null,
    creadoAt: '2026-12-01T15:20:00',
    actualizadoAt: '2026-12-01T15:20:00',
    detalles: [
      {
        repuestoId: 21,
        repuestoNombre: 'Bomba de agua y termostato',
        cantidad: 3,
        costoUnitario: 290000,
        subtotal: 870000
      }
    ],
    alternativosLocales: [
      {
        proveedorId: 2,
        nit: '900333444-2',
        nombre: 'Repuestos & Motores del Norte',
        prioridad: 1,
        tiempoEntregaDias: 2,
        costoTotalEstimado: 915000,
        diferenciaCosto: 45000,
        piezasConTarifaPactada: 1,
        totalPiezasPedido: 1
      }
    ]
  }
];

function clonar(valor) {
  return JSON.parse(JSON.stringify(valor));
}

function extraerPayloadApi(data) {
  if (data && typeof data === 'object' && !Array.isArray(data)) {
    if (data.data && typeof data.data === 'object') return data.data;
    if (data.pedido && typeof data.pedido === 'object') return data.pedido;
  }
  return data;
}

function extraerListaApi(data) {
  const base = extraerPayloadApi(data);
  if (Array.isArray(base)) return base;
  if (Array.isArray(base?.content)) return base.content;
  if (Array.isArray(base?.contenido)) return base.contenido;
  if (Array.isArray(base?.pedidos)) return base.pedidos;
  if (Array.isArray(base?.items)) return base.items;
  return [];
}

function extraerErrorApi(err, fallback) {
  const status = err?.response?.status;
  const msg =
    err?.response?.data?.mensaje ||
    err?.response?.data?.message ||
    err?.response?.data?.error ||
    err?.message;
  if (status === 403) return 'No tienes permisos para ejecutar esta acción en proveedores.';
  return msg || fallback;
}

function leerRespaldoLocal() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      const base = clonar(PEDIDOS_RESPALDO);
      localStorage.setItem(STORAGE_KEY, JSON.stringify(base));
      return base;
    }
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) && parsed.length ? parsed : clonar(PEDIDOS_RESPALDO);
  } catch {
    return clonar(PEDIDOS_RESPALDO);
  }
}

function guardarRespaldoLocal(pedidos) {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(pedidos));
  } catch {}
}

function normalizarDetallePedido(det, index = 0) {
  const objRepuesto =
    (det?.repuesto && typeof det.repuesto === 'object' ? det.repuesto : null) ||
    (det?.pieza && typeof det.pieza === 'object' ? det.pieza : null) ||
    (det?.producto && typeof det.producto === 'object' ? det.producto : null);

  const rawId =
    det?.repuestoId ??
    det?.piezaId ??
    det?.itemId ??
    objRepuesto?.id ??
    null;

  const repuestoId =
    rawId !== undefined && rawId !== null && String(rawId).trim() !== '' && String(rawId) !== 'undefined'
      ? rawId
      : null;

  const codigo =
    det?.repuestoCodigo ??
    det?.codigoRepuesto ??
    det?.codigo ??
    det?.sku ??
    objRepuesto?.codigo ??
    objRepuesto?.sku ??
    '';

  const nombre =
    det?.repuestoNombre ??
    det?.nombreRepuesto ??
    det?.piezaNombre ??
    det?.nombrePieza ??
    det?.nombre ??
    det?.descripcion ??
    objRepuesto?.nombre ??
    objRepuesto?.name ??
    '';

  const cantidadNum = Number(det?.cantidad ?? det?.unidades ?? 1);
  const cantidad = Number.isFinite(cantidadNum) && cantidadNum > 0 ? cantidadNum : 1;
  const costoUnitarioNum = Number(det?.costoUnitario ?? det?.precioUnitario ?? det?.costo ?? 0);
  const costoUnitario = Number.isFinite(costoUnitarioNum) ? costoUnitarioNum : 0;
  const subtotalNum = Number(det?.subtotal ?? cantidad * costoUnitario);
  const subtotal = Number.isFinite(subtotalNum) ? subtotalNum : cantidad * costoUnitario;

  const etiqueta =
    String(nombre || '').trim() ||
    (String(codigo || '').trim() ? String(codigo).trim() : '') ||
    (repuestoId !== null ? `Repuesto #${repuestoId}` : `Ítem #${index + 1}`);

  return {
    ...det,
    id: det?.id ?? null,
    repuestoId,
    repuestoNombre: etiqueta,
    cantidad,
    costoUnitario,
    subtotal
  };
}

function normalizarPedidoDto(raw, respaldoPrevio = null) {
  const base = respaldoPrevio || {};
  const fuente = extraerPayloadApi(raw) || {};
  const detallesRaw = Array.isArray(fuente?.detalles)
    ? fuente.detalles
    : Array.isArray(fuente?.items)
      ? fuente.items
      : Array.isArray(fuente?.lineas)
        ? fuente.lineas
        : base.detalles || [];

  return {
    id: fuente.id ?? base.id,
    proveedorId: fuente.proveedorId ?? base.proveedorId,
    proveedorNit: fuente.proveedorNit ?? base.proveedorNit ?? '',
    proveedorNombre: fuente.proveedorNombre ?? base.proveedorNombre ?? 'Proveedor',
    usuarioId: fuente.usuarioId ?? base.usuarioId ?? null,
    usuarioNombre: fuente.usuarioNombre ?? base.usuarioNombre ?? '',
    pedidoOrigenId: fuente.pedidoOrigenId ?? base.pedidoOrigenId ?? null,
    fechaPedido: fuente.fechaPedido ?? base.fechaPedido ?? null,
    fechaEntregaEstimada: fuente.fechaEntregaEstimada ?? base.fechaEntregaEstimada ?? null,
    fechaEntregaReal: fuente.fechaEntregaReal ?? base.fechaEntregaReal ?? null,
    estado: fuente.estado ?? base.estado ?? 'GENERADO',
    totalCosto: Number(fuente.totalCosto ?? base.totalCosto ?? 0),
    motivoIncumplimiento:
      fuente.motivoIncumplimiento ?? fuente.motivo ?? base.motivoIncumplimiento ?? '',
    creadoAt: fuente.creadoAt ?? base.creadoAt ?? null,
    actualizadoAt: fuente.actualizadoAt ?? base.actualizadoAt ?? null,
    detalles: detallesRaw.map(normalizarDetallePedido),
    alternativosLocales: base.alternativosLocales || []
  };
}

function normalizarAlternativoDto(raw, index, costoActualPedido = 0) {
  const costoTotalEstimado = Number(raw.costoTotalEstimado ?? 0);
  const diferenciaCosto =
    raw.diferenciaCosto !== undefined && raw.diferenciaCosto !== null
      ? Number(raw.diferenciaCosto)
      : costoTotalEstimado - Number(costoActualPedido || 0);

  return {
    proveedorId: raw.proveedorId,
    nit: raw.nit ?? '',
    nombre: raw.nombre ?? `Proveedor #${raw.proveedorId}`,
    prioridad: Number(raw.prioridad ?? index + 1),
    tiempoEntregaDias: Number(raw.tiempoEntregaDias ?? 0),
    costoTotalEstimado,
    diferenciaCosto,
    piezasConTarifaPactada: Number(raw.piezasConTarifaPactada ?? 0),
    totalPiezasPedido: Number(raw.totalPiezasPedido ?? 0)
  };
}

export async function listarPedidosProveedor(filtros = {}) {
  const params = {};
  if (filtros.estado) params.estado = filtros.estado;
  if (filtros.proveedorId) params.proveedorId = filtros.proveedorId;

  const local = leerRespaldoLocal();

  try {
    const { data } = await api.get('/pedidos-proveedor', { params });
    const lista = extraerListaApi(data);
    const normalizados = lista.map((item) => {
      const match = local.find((p) => Number(p.id) === Number(item?.id));
      return normalizarPedidoDto(item, match);
    });
    if (!filtros.estado && !filtros.proveedorId) {
      guardarRespaldoLocal(normalizados);
    }
    return { pedidos: normalizados, desdeApi: true };
  } catch {
    const filtrados = local.filter((p) => {
      if (filtros.estado && p.estado !== filtros.estado) return false;
      if (filtros.proveedorId && Number(p.proveedorId) !== Number(filtros.proveedorId)) {
        return false;
      }
      return true;
    });
    return { pedidos: filtrados, desdeApi: false };
  }
}

export async function obtenerProveedoresAlternativos(pedido) {
  const pedidoId = typeof pedido === 'object' ? pedido.id : pedido;
  const local = leerRespaldoLocal();
  const pedidoLocal = local.find((p) => Number(p.id) === Number(pedidoId));
  const costoActual =
    (typeof pedido === 'object' ? pedido.totalCosto : null) ?? pedidoLocal?.totalCosto ?? 0;

  try {
    const { data } = await api.get(`/pedidos-proveedor/${pedidoId}/alternativos`);
    const lista = extraerListaApi(data);
    return {
      alternativos: lista.map((item, idx) =>
        normalizarAlternativoDto(item, idx, costoActual)
      ),
      desdeApi: true
    };
  } catch {
    const fallback = (pedidoLocal?.alternativosLocales || []).map((item, idx) =>
      normalizarAlternativoDto(item, idx, costoActual)
    );
    return { alternativos: fallback, desdeApi: false };
  }
}

export async function enviarPedidoProveedor(pedidoId) {
  const local = leerRespaldoLocal();
  const idx = local.findIndex((p) => Number(p.id) === Number(pedidoId));

  try {
    const { data } = await api.patch(`/pedidos-proveedor/${pedidoId}/enviar`);
    const actualizado = normalizarPedidoDto(data, idx !== -1 ? local[idx] : null);
    if (!actualizado.estado || actualizado.estado === 'GENERADO') {
      actualizado.estado = 'ENVIADO';
    }
    if (idx !== -1) {
      local[idx] = actualizado;
      guardarRespaldoLocal(local);
    }
    return { pedido: actualizado, desdeApi: true };
  } catch (err) {
    if (err?.response?.status) {
      throw new Error(extraerErrorApi(err, 'No se pudo enviar el pedido.'));
    }
    if (idx === -1) throw new Error('Pedido no encontrado.');
    const actualizado = {
      ...local[idx],
      estado: 'ENVIADO',
      actualizadoAt: new Date().toISOString()
    };
    local[idx] = actualizado;
    guardarRespaldoLocal(local);
    return { pedido: actualizado, desdeApi: false };
  }
}

export async function recibirPedidoProveedor(pedidoId) {
  const local = leerRespaldoLocal();
  const idx = local.findIndex((p) => Number(p.id) === Number(pedidoId));

  try {
    const { data } = await api.patch(`/pedidos-proveedor/${pedidoId}/recibir`);
    const actualizado = normalizarPedidoDto(data, idx !== -1 ? local[idx] : null);
    if (!actualizado.estado || actualizado.estado !== 'RECIBIDO') {
      actualizado.estado = 'RECIBIDO';
    }
    if (idx !== -1) {
      local[idx] = actualizado;
      guardarRespaldoLocal(local);
    }
    return { pedido: actualizado, desdeApi: true };
  } catch (err) {
    if (err?.response?.status) {
      throw new Error(extraerErrorApi(err, 'No se pudo marcar el pedido como recibido.'));
    }
    if (idx === -1) throw new Error('Pedido no encontrado.');
    const ahora = new Date().toISOString();
    const actualizado = {
      ...local[idx],
      estado: 'RECIBIDO',
      fechaEntregaReal: ahora,
      actualizadoAt: ahora
    };
    local[idx] = actualizado;
    guardarRespaldoLocal(local);
    return { pedido: actualizado, desdeApi: false };
  }
}

export async function marcarIncumplimientoPedidoProveedor(pedidoId, motivo) {
  const motivoLimpio = (motivo || '').trim();
  if (!motivoLimpio) {
    throw new Error('Debes indicar el motivo del incumplimiento.');
  }

  const local = leerRespaldoLocal();
  const idx = local.findIndex((p) => Number(p.id) === Number(pedidoId));

  try {
    const { data } = await api.patch(`/pedidos-proveedor/${pedidoId}/incumplir`, {
      motivo: motivoLimpio,
      motivoIncumplimiento: motivoLimpio
    });
    const basePrev =
      idx !== -1
        ? { ...local[idx], estado: 'INCUMPLIDO', motivoIncumplimiento: motivoLimpio }
        : { estado: 'INCUMPLIDO', motivoIncumplimiento: motivoLimpio };
    const actualizado = normalizarPedidoDto(data, basePrev);
    actualizado.estado = 'INCUMPLIDO';
    actualizado.motivoIncumplimiento = actualizado.motivoIncumplimiento || motivoLimpio;
    if (idx !== -1) {
      local[idx] = actualizado;
      guardarRespaldoLocal(local);
    }
    return { pedido: actualizado, desdeApi: true };
  } catch (err) {
    if (err?.response?.status) {
      throw new Error(extraerErrorApi(err, 'Error al registrar incumplimiento en el servidor.'));
    }
    if (idx === -1) throw new Error('Pedido no encontrado.');
    const actualizado = {
      ...local[idx],
      estado: 'INCUMPLIDO',
      motivoIncumplimiento: motivoLimpio,
      actualizadoAt: new Date().toISOString()
    };
    local[idx] = actualizado;
    guardarRespaldoLocal(local);
    return { pedido: actualizado, desdeApi: false };
  }
}

export async function reasignarPedidoProveedor(pedidoId, { nuevoProveedorId, motivo, alternativoSeleccionado }) {
  const motivoLimpio = (motivo || '').trim();
  if (!nuevoProveedorId) {
    throw new Error('Debes seleccionar un proveedor alternativo.');
  }
  if (!motivoLimpio) {
    throw new Error('El motivo de reasignación es obligatorio.');
  }

  const local = leerRespaldoLocal();
  const idx = local.findIndex((p) => Number(p.id) === Number(pedidoId));

  try {
    const { data } = await api.post(`/pedidos-proveedor/${pedidoId}/reasignar`, {
      nuevoProveedorId: Number(nuevoProveedorId),
      motivo: motivoLimpio
    });
    const cuerpo = extraerPayloadApi(data) || {};
    const origRaw = cuerpo?.pedidoOriginal ?? data?.pedidoOriginal;
    const nuevoRaw = cuerpo?.nuevoPedido ?? data?.nuevoPedido;
    const origNorm = origRaw
      ? normalizarPedidoDto(origRaw, idx !== -1 ? local[idx] : null)
      : null;
    const nuevoNorm = nuevoRaw ? normalizarPedidoDto(nuevoRaw) : null;

    if (idx !== -1 && origNorm) {
      local[idx] = origNorm;
    }
    if (nuevoNorm) {
      local.unshift(nuevoNorm);
    }
    if (origNorm || nuevoNorm) {
      guardarRespaldoLocal(local);
    }

    return {
      respuesta: data,
      pedidoOriginalActualizado: origNorm,
      nuevoPedido: nuevoNorm,
      desdeApi: true
    };
  } catch (err) {
    if (err?.response?.status) {
      throw new Error(extraerErrorApi(err, 'No fue posible reasignar el proveedor.'));
    }
    if (idx === -1) throw new Error('Pedido no encontrado.');
    const original = local[idx];
    const ahora = new Date().toISOString();

    const originalReasignado = {
      ...original,
      estado: 'REASIGNADO',
      actualizadoAt: ahora
    };

    const alt = alternativoSeleccionado || {
      proveedorId: Number(nuevoProveedorId),
      nit: '',
      nombre: `Proveedor #${nuevoProveedorId}`,
      tiempoEntregaDias: 2,
      costoTotalEstimado: original.totalCosto
    };

    const fechaBase = new Date();
    fechaBase.setDate(fechaBase.getDate() + Number(alt.tiempoEntregaDias || 2));
    const fechaEstimada = fechaBase.toISOString().slice(0, 10);

    const nuevoPedido = {
      id: Date.now(),
      proveedorId: Number(alt.proveedorId),
      proveedorNit: alt.nit || '',
      proveedorNombre: alt.nombre,
      usuarioId: original.usuarioId,
      usuarioNombre: original.usuarioNombre,
      pedidoOrigenId: original.id,
      fechaPedido: ahora,
      fechaEntregaEstimada: fechaEstimada,
      fechaEntregaReal: null,
      estado: 'ENVIADO',
      totalCosto: Number(alt.costoTotalEstimado ?? original.totalCosto),
      motivoIncumplimiento: null,
      creadoAt: ahora,
      actualizadoAt: ahora,
      detalles: clonar(original.detalles || []),
      alternativosLocales: []
    };

    local[idx] = originalReasignado;
    local.unshift(nuevoPedido);
    guardarRespaldoLocal(local);

    return {
      respuesta: {
        pedidoOriginal: originalReasignado,
        nuevoPedido
      },
      pedidoOriginalActualizado: originalReasignado,
      nuevoPedido,
      desdeApi: false
    };
  }
}

export function restablecerPedidosRespaldo() {
  const base = clonar(PEDIDOS_RESPALDO);
  guardarRespaldoLocal(base);
  return base;
}
