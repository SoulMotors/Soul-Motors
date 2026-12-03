import api from './api';

const STORAGE_KEY = 'sm_s3_t10_mis_tareas_fallback';

const DATOS_RESPALDO = {
  tareas: [
    {
      id: 101,
      asignadoAId: 10,
      asignadoANombre: 'Mecánico Turno',
      creadoPorId: 1,
      creadoPorNombre: 'Admin Taller',
      reasignadoDeId: null,
      reasignadoDeNombre: null,
      ordenId: 204,
      titulo: 'Revisión de frenos y calibración de guaya',
      descripcion: 'Inspección de pastillas delanteras, purga y prueba de frenado.',
      prioridad: 'ALTA',
      estado: 'PENDIENTE',
      fechaProgramada: new Date().toISOString().slice(0, 10),
      creadoAt: new Date().toISOString(),
      actualizadoAt: new Date().toISOString()
    },
    {
      id: 102,
      asignadoAId: 10,
      asignadoANombre: 'Mecánico Turno',
      creadoPorId: 1,
      creadoPorNombre: 'Admin Taller',
      reasignadoDeId: 12,
      reasignadoDeNombre: 'Carlos López',
      ordenId: 209,
      titulo: 'Cambio de kit de arrastre y lubricación',
      descripcion: 'Reasignada por inasistencia del titular en la mañana.',
      prioridad: 'MEDIA',
      estado: 'EN_PROCESO',
      fechaProgramada: new Date().toISOString().slice(0, 10),
      creadoAt: new Date().toISOString(),
      actualizadoAt: new Date().toISOString()
    },
    {
      id: 103,
      asignadoAId: 10,
      asignadoANombre: 'Mecánico Turno',
      creadoPorId: 1,
      creadoPorNombre: 'Admin Taller',
      reasignadoDeId: null,
      reasignadoDeNombre: null,
      ordenId: 198,
      titulo: 'Diagnóstico eléctrico de encendido',
      descripcion: 'Verificación de batería, bobina y regulador de voltaje.',
      prioridad: 'BAJA',
      estado: 'COMPLETADA',
      fechaProgramada: new Date().toISOString().slice(0, 10),
      creadoAt: new Date().toISOString(),
      actualizadoAt: new Date().toISOString()
    }
  ],
  cargas: [
    { usuarioId: 12, nombre: 'Carlos López', rol: 'MECANICO', tareasActivasDia: 4, ordenesActivas: 2, cargaTotal: 6 },
    { usuarioId: 14, nombre: 'Andrés Pérez', rol: 'MECANICO', tareasActivasDia: 1, ordenesActivas: 1, cargaTotal: 2 },
    { usuarioId: 15, nombre: 'Mateo Díaz', rol: 'MECANICO', tareasActivasDia: 2, ordenesActivas: 0, cargaTotal: 2 }
  ]
};

function clonar(v) {
  return JSON.parse(JSON.stringify(v));
}

function leerLocal() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      const base = clonar(DATOS_RESPALDO);
      localStorage.setItem(STORAGE_KEY, JSON.stringify(base));
      return base;
    }
    const parsed = JSON.parse(raw);
    return parsed && Array.isArray(parsed.tareas) ? parsed : clonar(DATOS_RESPALDO);
  } catch {
    return clonar(DATOS_RESPALDO);
  }
}

function guardarLocal(estado) {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(estado));
  } catch {
    // Ignorar si localStorage no está disponible
  }
}

export async function obtenerMisTareas({ estado, fecha } = {}) {
  const params = {};
  if (estado) params.estado = estado;
  if (fecha) params.fecha = fecha;

  try {
    const { data } = await api.get('/tareas/mis-tareas', { params });
    if (Array.isArray(data)) {
      return { tareas: data, desdeApi: true };
    }
  } catch {
    // Usar respaldo local si el backend no responde o el token no tiene rol compatible
  }

  const local = leerLocal();
  const filtradas = local.tareas.filter((t) => {
    const matchEstado = !estado || t.estado === estado;
    const matchFecha = !fecha || t.fechaProgramada === fecha;
    return matchEstado && matchFecha;
  });
  return { tareas: filtradas, desdeApi: false };
}

export async function obtenerCargaMecanicos({ fecha, excluirUsuarioId } = {}) {
  const params = {};
  if (fecha) params.fecha = fecha;
  if (excluirUsuarioId) params.excluirUsuarioId = excluirUsuarioId;

  try {
    const { data } = await api.get('/tareas/carga-mecanicos', { params });
    if (Array.isArray(data)) {
      return { cargas: data, desdeApi: true };
    }
  } catch {
    // Respaldo local
  }

  const local = leerLocal();
  const cargas = (local.cargas || []).filter(
    (c) => !excluirUsuarioId || Number(c.usuarioId) !== Number(excluirUsuarioId)
  );
  return { cargas, desdeApi: false };
}

export async function crearTarea(payload) {
  try {
    const { data } = await api.post('/tareas', payload);
    if (data && typeof data === 'object') {
      return { tarea: data, desdeApi: true };
    }
  } catch {
    // Respaldo local
  }

  const local = leerLocal();
  const nueva = {
    id: Date.now(),
    asignadoAId: payload.asignadoAId || 10,
    asignadoANombre: payload.asignadoANombre || 'Mecánico asignado',
    creadoPorId: 1,
    creadoPorNombre: 'Administrador',
    reasignadoDeId: null,
    reasignadoDeNombre: null,
    ordenId: payload.ordenId || null,
    titulo: payload.titulo,
    descripcion: payload.descripcion || '',
    prioridad: payload.prioridad || 'MEDIA',
    estado: 'PENDIENTE',
    fechaProgramada: payload.fechaProgramada || new Date().toISOString().slice(0, 10),
    creadoAt: new Date().toISOString(),
    actualizadoAt: new Date().toISOString()
  };
  local.tareas.unshift(nueva);
  guardarLocal(local);
  return { tarea: nueva, desdeApi: false };
}

export async function avanzarTareaEstado(id) {
  try {
    const { data } = await api.patch(`/tareas/${id}/avanzar`);
    if (data && typeof data === 'object') {
      return { tarea: data, desdeApi: true };
    }
  } catch {
    // Respaldo local
  }

  const local = leerLocal();
  const ordenEstados = ['PENDIENTE', 'EN_PROCESO', 'COMPLETADA'];
  let actualizada = null;
  local.tareas = local.tareas.map((t) => {
    if (Number(t.id) !== Number(id)) return t;
    const idx = ordenEstados.indexOf(t.estado);
    const siguiente = idx >= 0 && idx < ordenEstados.length - 1 ? ordenEstados[idx + 1] : 'COMPLETADA';
    actualizada = { ...t, estado: siguiente, actualizadoAt: new Date().toISOString() };
    return actualizada;
  });
  guardarLocal(local);
  return { tarea: actualizada, desdeApi: false };
}

export async function transferirTareaAutomatica(id) {
  try {
    const { data } = await api.patch(`/tareas/${id}/transferir-automatico`);
    if (data && typeof data === 'object') {
      return { tarea: data, desdeApi: true };
    }
  } catch {
    // Respaldo local
  }

  const local = leerLocal();
  const candidato = (local.cargas || []).slice().sort((a, b) => a.cargaTotal - b.cargaTotal)[0];
  let actualizada = null;
  local.tareas = local.tareas.map((t) => {
    if (Number(t.id) !== Number(id)) return t;
    actualizada = {
      ...t,
      reasignadoDeId: t.asignadoAId,
      reasignadoDeNombre: t.asignadoANombre,
      asignadoAId: candidato?.usuarioId || 14,
      asignadoANombre: candidato?.nombre || 'Mecánico con menor carga',
      actualizadoAt: new Date().toISOString()
    };
    return actualizada;
  });
  guardarLocal(local);
  return { tarea: actualizada, desdeApi: false };
}

export async function transferirPorInasistencia(payload) {
  try {
    const { data } = await api.post('/tareas/transferir-inasistencia', payload);
    if (data && typeof data === 'object') {
      return { resultado: data, desdeApi: true };
    }
  } catch {
    // Respaldo local
  }

  const local = leerLocal();
  const candidato =
    (local.cargas || [])
      .filter((c) => Number(c.usuarioId) !== Number(payload.empleadoAusenteId))
      .sort((a, b) => a.cargaTotal - b.cargaTotal)[0] || { usuarioId: 14, nombre: 'Andrés Pérez' };

  let transferidas = 0;
  local.tareas = local.tareas.map((t) => {
    if (
      Number(t.asignadoAId) === Number(payload.empleadoAusenteId) &&
      t.estado !== 'COMPLETADA' &&
      t.estado !== 'CANCELADA'
    ) {
      transferidas += 1;
      return {
        ...t,
        reasignadoDeId: t.asignadoAId,
        reasignadoDeNombre: t.asignadoANombre,
        asignadoAId: candidato.usuarioId,
        asignadoANombre: candidato.nombre,
        actualizadoAt: new Date().toISOString()
      };
    }
    return t;
  });
  guardarLocal(local);
  return {
    resultado: {
      tareasTransferidas: transferidas,
      destinoNombre: candidato.nombre,
      incluirOrdenesTrabajo: Boolean(payload.incluirOrdenesTrabajo)
    },
    desdeApi: false
  };
}

export async function cancelarTarea(id) {
  try {
    const { data } = await api.patch(`/tareas/${id}/cancelar`);
    if (data && typeof data === 'object') {
      return { tarea: data, desdeApi: true };
    }
  } catch {
    // Respaldo local
  }

  const local = leerLocal();
  let actualizada = null;
  local.tareas = local.tareas.map((t) => {
    if (Number(t.id) !== Number(id)) return t;
    actualizada = { ...t, estado: 'CANCELADA', actualizadoAt: new Date().toISOString() };
    return actualizada;
  });
  guardarLocal(local);
  return { tarea: actualizada, desdeApi: false };
}
