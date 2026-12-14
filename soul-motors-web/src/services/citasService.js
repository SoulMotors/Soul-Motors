import api from './api'

const hoyISO = () => {
  const ahora = new Date()
  const y = ahora.getFullYear()
  const m = String(ahora.getMonth() + 1).padStart(2, '0')
  const d = String(ahora.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

const normalizarHora = (valor) => {
  const txt = String(valor || '09:00').trim()
  const match = txt.match(/(\d{1,2}):(\d{2})/)
  if (!match) return '09:00'
  const h = String(Math.min(23, Math.max(0, Number(match[1])))).padStart(2, '0')
  const m = String(Math.min(59, Math.max(0, Number(match[2])))).padStart(2, '0')
  return `${h}:${m}`
}

const normalizarFecha = (valor) => {
  const txt = String(valor || '').trim()
  if (!txt) return hoyISO()
  if (/^\d{4}-\d{2}-\d{2}/.test(txt)) return txt.slice(0, 10)
  const parsed = new Date(txt)
  if (!Number.isNaN(parsed.getTime())) {
    const y = parsed.getFullYear()
    const m = String(parsed.getMonth() + 1).padStart(2, '0')
    const d = String(parsed.getDate()).padStart(2, '0')
    return `${y}-${m}-${d}`
  }
  return hoyISO()
}

// Estados de cita definidos por el backend (EstadoCita del PR #65).
export const ESTADOS_CITA = ['PROGRAMADA', 'CONFIRMADA', 'EN_ATENCION', 'COMPLETADA', 'CANCELADA']

const normalizarEstadoCita = (valor) => {
  const e = String(valor || '').trim().toUpperCase()
  return ESTADOS_CITA.includes(e) ? e : 'PROGRAMADA'
}

const idNumericoONull = (valor) => {
  if (valor === null || valor === undefined || valor === '') return null
  const n = Number(valor)
  return Number.isInteger(n) ? n : null
}

// Traduce un error HTTP del backend a un mensaje claro. Nunca se simula éxito:
// el mensaje refleja el status real (400/403/404/409) y, si viene, el del backend.
const extraerErrorCita = (err, fallback) => {
  const resp = err?.response
  const data = resp?.data
  const msgBackend = data?.mensaje || data?.message || data?.error || (typeof data === 'string' ? data : '')
  switch (resp?.status) {
    case 400:
      return msgBackend || 'Datos inválidos: revisa los campos obligatorios de la cita.'
    case 403:
      return msgBackend || 'No tienes permiso para realizar esta acción sobre las citas.'
    case 404:
      return msgBackend || 'La cita solicitada no existe o fue eliminada.'
    case 409:
      return msgBackend || 'Conflicto: la operación no es válida para el estado actual de la cita.'
    default:
      return msgBackend || err?.message || fallback
  }
}

export function normalizarCita(raw, index = 0) {
  const fuente = raw?.cita && typeof raw.cita === 'object' ? raw.cita : raw || {}
  const clienteObj = fuente?.cliente && typeof fuente.cliente === 'object' ? fuente.cliente : null
  const fechaCruda = fuente?.date || fuente?.fecha || fuente?.fechaCita || fuente?.fechaHora || ''
  const horaCruda =
    fuente?.time24 ||
    fuente?.hora ||
    fuente?.time ||
    (String(fechaCruda).includes('T') ? String(fechaCruda).split('T')[1] : '09:00')

  return {
    id: fuente?.id ?? raw?.id ?? null,
    clienteId: idNumericoONull(fuente?.clienteId ?? clienteObj?.id),
    vehiculoId: idNumericoONull(fuente?.vehiculoId),
    date: normalizarFecha(fechaCruda),
    time24: normalizarHora(horaCruda),
    cliente: String(
      clienteObj?.nombre ||
        clienteObj?.name ||
        fuente?.clienteNombre ||
        fuente?.nombreCliente ||
        (typeof fuente?.cliente === 'string' ? fuente.cliente : '') ||
        'Cliente'
    ).trim(),
    moto: String(fuente?.moto || fuente?.vehiculo || fuente?.modeloMoto || '—').trim(),
    placa: String(fuente?.placa || fuente?.placaMoto || '—').trim().toUpperCase(),
    estado: normalizarEstadoCita(fuente?.estado),
    observaciones: String(fuente?.observaciones || '').trim(),
    raw: fuente
  }
}

function extraerListaCitas(data) {
  const base = data?.data && typeof data.data === 'object' ? data.data : data
  if (Array.isArray(base)) return base
  if (Array.isArray(base?.citas)) return base.citas
  if (Array.isArray(base?.contenido)) return base.contenido
  if (Array.isArray(base?.content)) return base.content
  if (Array.isArray(base?.data)) return base.data
  return null
}

// Sin respaldo en localStorage ni citas de demostración: las citas se leen del
// backend. Si la API falla, el error se propaga (con mensaje según el status).
export async function listarCitas() {
  let data
  try {
    ({ data } = await api.get('/citas'))
  } catch (err) {
    throw new Error(extraerErrorCita(err, 'No se pudo cargar la agenda de citas.'))
  }
  const listaApi = extraerListaCitas(data)
  // Respuesta con formato inesperado: es un error, no una agenda vacía.
  if (!Array.isArray(listaApi)) {
    throw new Error('La respuesta de citas no tiene el formato esperado.')
  }
  const citas = listaApi.map((item, idx) => normalizarCita(item, idx))
  // Validamos el id real del backend; si falta, la respuesta está incompleta.
  if (citas.some((c) => c.id === null || c.id === undefined)) {
    throw new Error('El backend devolvió citas sin identificador válido.')
  }
  return citas
}

// Crea la cita contra el backend (POST /citas). No se simula éxito: si la API falla,
// el error se propaga con un mensaje acorde al status. El contrato del backend exige
// clienteId; vehiculoId es opcional (se envía cuando la moto está registrada).
export async function crearCita(payload) {
  const clienteId = idNumericoONull(payload?.clientId ?? payload?.clienteId)
  if (clienteId === null) {
    throw new Error('Selecciona un cliente registrado: el backend requiere su identificador.')
  }
  const vehiculoId = idNumericoONull(payload?.vehiculoId)
  const cuerpo = {
    clienteId,
    cliente: payload?.cliente || 'Cliente',
    fecha: payload?.date || hoyISO(),
    hora: payload?.time24 || '09:00'
  }
  if (vehiculoId !== null) {
    // Moto registrada: el backend resuelve moto y placa desde vehiculoId; no se
    // envían de forma redundante (validación condicional del contrato de /citas).
    cuerpo.vehiculoId = vehiculoId
  } else {
    // Registro manual: moto y placa son obligatorias.
    cuerpo.moto = payload?.moto || '—'
    cuerpo.placa = payload?.placa || '—'
  }
  if (payload?.observaciones) cuerpo.observaciones = payload.observaciones

  let data
  try {
    ({ data } = await api.post('/citas', cuerpo))
  } catch (err) {
    throw new Error(extraerErrorCita(err, 'No se pudo agendar la cita.'))
  }

  const rawResp = data?.data && typeof data.data === 'object' ? data.data : data
  const creada = normalizarCita(rawResp && typeof rawResp === 'object' ? rawResp : {})
  // El backend debe devolver el id real de la cita creada.
  if (creada.id === null || creada.id === undefined) {
    throw new Error('El backend no devolvió el identificador de la cita creada.')
  }
  return {
    ...creada,
    date: creada.date || cuerpo.fecha,
    time24: creada.time24 || cuerpo.hora,
    cliente: creada.cliente || cuerpo.cliente,
    moto: creada.moto || payload?.moto || '—',
    placa: creada.placa || payload?.placa || '—',
    vehiculoId: creada.vehiculoId ?? vehiculoId
  }
}

// Cambia el estado de la cita (PATCH /citas/{id}/estado). Permitido por el backend a
// ADMINISTRADOR, VENDEDOR y MECANICO. Devuelve la cita normalizada del backend.
export async function cambiarEstadoCita(id, estado, observaciones = '') {
  const citaId = idNumericoONull(id)
  if (citaId === null) throw new Error('No se pudo identificar la cita a actualizar.')
  const nuevoEstado = normalizarEstadoCita(estado)
  const cuerpo = { estado: nuevoEstado }
  if (observaciones) cuerpo.observaciones = observaciones

  let data
  try {
    ({ data } = await api.patch(`/citas/${citaId}/estado`, cuerpo))
  } catch (err) {
    throw new Error(extraerErrorCita(err, 'No se pudo actualizar el estado de la cita.'))
  }
  const rawResp = data?.data && typeof data.data === 'object' ? data.data : data
  return normalizarCita(rawResp && typeof rawResp === 'object' ? rawResp : {})
}
