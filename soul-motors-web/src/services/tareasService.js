import api from './api';

// Las tareas se consultan y operan EXCLUSIVAMENTE contra el backend.
// No hay respaldo en localStorage ni simulaciones: si la API falla (incluidos
// los errores de permisos), el error se propaga para que la vista lo muestre
// en lugar de aparentar que la operación tuvo éxito.

export async function obtenerMisTareas({ estado, fecha } = {}) {
  const params = {};
  if (estado) params.estado = estado;
  if (fecha) params.fecha = fecha;
  const { data } = await api.get('/tareas/mis-tareas', { params });
  return { tareas: Array.isArray(data) ? data : [], desdeApi: true };
}

export async function obtenerCargaMecanicos({ fecha, excluirUsuarioId } = {}) {
  const params = {};
  if (fecha) params.fecha = fecha;
  if (excluirUsuarioId) params.excluirUsuarioId = excluirUsuarioId;
  const { data } = await api.get('/tareas/carga-mecanicos', { params });
  return { cargas: Array.isArray(data) ? data : [], desdeApi: true };
}

export async function crearTarea(payload) {
  const { data } = await api.post('/tareas', payload);
  return { tarea: data, desdeApi: true };
}

export async function avanzarTareaEstado(id) {
  const { data } = await api.patch(`/tareas/${id}/avanzar`);
  return { tarea: data, desdeApi: true };
}

export async function transferirTareaAutomatica(id) {
  const { data } = await api.patch(`/tareas/${id}/transferir-automatico`);
  return { tarea: data, desdeApi: true };
}

export async function transferirPorInasistencia(payload) {
  const { data } = await api.post('/tareas/transferir-inasistencia', payload);
  return { resultado: data, desdeApi: true };
}

export async function cancelarTarea(id) {
  const { data } = await api.patch(`/tareas/${id}/cancelar`);
  return { tarea: data, desdeApi: true };
}
