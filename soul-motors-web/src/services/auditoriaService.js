import api from './api';

const RESPALDO_AUDITORIA = [
  {
    id: 501,
    tablaAfectada: 'pedido_proveedor',
    accion: 'REASIGNAR',
    usuarioId: 1,
    usuarioNombre: 'Administrador Taller',
    usuarioUsername: 'admin',
    detalle: { pedidoId: 14, proveedorAnteriorId: 2, proveedorNuevoId: 5, motivo: 'Incumplimiento de entrega' },
    creadoAt: new Date(Date.now() - 1800 * 1000).toISOString()
  },
  {
    id: 500,
    tablaAfectada: 'tarea',
    accion: 'TRANSFERIR',
    usuarioId: 1,
    usuarioNombre: 'Administrador Taller',
    usuarioUsername: 'admin',
    detalle: { tareaId: 102, empleadoAusenteId: 12, nuevoResponsableId: 14 },
    creadoAt: new Date(Date.now() - 5400 * 1000).toISOString()
  },
  {
    id: 499,
    tablaAfectada: 'orden_trabajo',
    accion: 'UPDATE',
    usuarioId: 3,
    usuarioNombre: 'Vendedor Mostrador',
    usuarioUsername: 'vendedor1',
    detalle: { ordenId: 204, estadoAnterior: 'LISTA', estadoNuevo: 'ENTREGADA' },
    creadoAt: new Date(Date.now() - 10800 * 1000).toISOString()
  },
  {
    id: 498,
    tablaAfectada: 'pieza',
    accion: 'UPDATE',
    usuarioId: null,
    usuarioNombre: 'Sistema / Trigger BD',
    usuarioUsername: null,
    detalle: { sku: 'KIT-ARR-150', stockAnterior: 8, stockNuevo: 6 },
    creadoAt: new Date(Date.now() - 86400 * 1000).toISOString()
  }
];

export async function consultarAuditoria({
  usuarioId,
  tabla,
  accion,
  desde,
  hasta,
  page = 0,
  size = 20
} = {}) {
  const params = { page, size };
  if (usuarioId !== '' && usuarioId !== null && usuarioId !== undefined) {
    params.usuarioId = Number(usuarioId);
  }
  if (tabla) params.tabla = tabla;
  if (accion) params.accion = accion;
  if (desde) params.desde = desde;
  if (hasta) params.hasta = hasta;

  try {
    const { data } = await api.get('/auditoria', { params });
    if (data && Array.isArray(data.contenido)) {
      return {
        pagina: data,
        desdeApi: true
      };
    }
  } catch {
    // Respaldo local si el backend no está levantado
  }

  const filtrados = RESPALDO_AUDITORIA.filter((r) => {
    const matchUsuario =
      !params.usuarioId || Number(r.usuarioId) === Number(params.usuarioId);
    const matchTabla =
      !tabla || String(r.tablaAfectada).toLowerCase() === String(tabla).toLowerCase();
    const matchAccion =
      !accion || String(r.accion).toLowerCase() === String(accion).toLowerCase();
    const fechaRegistro = String(r.creadoAt || '').slice(0, 10);
    const matchDesde = !desde || fechaRegistro >= desde;
    const matchHasta = !hasta || fechaRegistro <= hasta;
    return matchUsuario && matchTabla && matchAccion && matchDesde && matchHasta;
  });

  const inicio = page * size;
  const contenido = filtrados.slice(inicio, inicio + size);
  return {
    pagina: {
      contenido,
      pagina: page,
      tamanio: size,
      totalElementos: filtrados.length,
      totalPaginas: Math.max(1, Math.ceil(filtrados.length / size))
    },
    desdeApi: false
  };
}

export async function listarTablasAuditadas() {
  try {
    const { data } = await api.get('/auditoria/tablas');
    if (Array.isArray(data)) {
      return data;
    }
  } catch {
    // Respaldo local
  }
  return [...new Set(RESPALDO_AUDITORIA.map((r) => r.tablaAfectada))].sort();
}
