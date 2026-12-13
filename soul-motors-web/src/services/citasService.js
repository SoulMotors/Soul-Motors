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
// backend. Si la API falla, el error se propaga para que la vista lo muestre.
export async function listarCitas() {
  const { data } = await api.get('/citas')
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

// Crea la cita contra el backend. No se simula éxito: si la API falla, el error
// se propaga y la vista lo informa (nada se guarda localmente como "creado").
export async function crearCita(payload) {
  // Datos enviados. No se genera ningún id ficticio: el id lo asigna el backend.
  const enviado = {
    date: payload?.date || hoyISO(),
    time24: payload?.time24 || '09:00',
    cliente: payload?.cliente || 'Cliente',
    moto: payload?.moto || '—',
    placa: payload?.placa || '—'
  }

  const { data } = await api.post('/citas', {
    clienteId: payload?.clientId ? Number(payload.clientId) || payload.clientId : null,
    cliente: enviado.cliente,
    fecha: enviado.date,
    hora: enviado.time24,
    moto: enviado.moto,
    placa: enviado.placa
  })

  const rawResp = data?.data && typeof data.data === 'object' ? data.data : data
  const creada = normalizarCita(rawResp && typeof rawResp === 'object' ? rawResp : {})
  // El backend debe devolver el id real de la cita creada.
  if (creada.id === null || creada.id === undefined) {
    throw new Error('El backend no devolvió el identificador de la cita creada.')
  }
  return {
    ...creada,
    date: creada.date || enviado.date,
    time24: creada.time24 || enviado.time24,
    cliente: creada.cliente || enviado.cliente,
    moto: creada.moto || enviado.moto,
    placa: creada.placa || enviado.placa
  }
}
