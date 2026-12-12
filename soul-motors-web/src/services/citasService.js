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
    id: fuente?.id ?? raw?.id ?? Date.now() + index,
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
  if (!Array.isArray(listaApi)) return []
  return listaApi.map((item, idx) => normalizarCita(item, idx))
}

// Crea la cita contra el backend. No se simula éxito: si la API falla, el error
// se propaga y la vista lo informa (nada se guarda localmente como "creado").
export async function crearCita(payload) {
  const citaBase = normalizarCita({
    id: Date.now(),
    date: payload?.date || hoyISO(),
    time24: payload?.time24 || '09:00',
    cliente: payload?.cliente || 'Cliente',
    moto: payload?.moto || '—',
    placa: payload?.placa || '—'
  })

  const { data } = await api.post('/citas', {
    clienteId: payload?.clientId ? Number(payload.clientId) || payload.clientId : null,
    cliente: citaBase.cliente,
    fecha: citaBase.date,
    hora: citaBase.time24,
    moto: citaBase.moto,
    placa: citaBase.placa
  })

  const rawResp = data?.data && typeof data.data === 'object' ? data.data : data
  const creada = normalizarCita(rawResp && typeof rawResp === 'object' ? rawResp : citaBase)
  return {
    ...creada,
    date: creada.date || citaBase.date,
    time24: creada.time24 || citaBase.time24,
    cliente: creada.cliente || citaBase.cliente,
    moto: creada.moto || citaBase.moto,
    placa: creada.placa || citaBase.placa
  }
}
