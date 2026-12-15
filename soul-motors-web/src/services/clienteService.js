import api from './api'

// Patrón de placa de moto colombiana aceptado por el backend (MotoRequest):
// 3 letras + 2 dígitos + 1 alfanumérico opcional, con espacio o guion opcional.
export const PLACA_REGEX = /^[A-Za-z]{3}[\s-]?[0-9]{2}[A-Za-z0-9]?$/

export function placaValida(placa) {
  return PLACA_REGEX.test(String(placa || '').trim())
}

function extraerError(err, porDefecto) {
  const status = err?.response?.status
  const data = err?.response?.data
  const detalleCampos =
    data?.campos && typeof data.campos === 'object'
      ? Object.entries(data.campos)
          .map(([k, v]) => `${k}: ${v}`)
          .join(' | ')
      : ''
  const msgBackend = data?.mensaje || data?.message || data?.error || err?.message
  if (status === 403) return 'No tienes permisos para realizar esta operación.'
  if (status === 409) return msgBackend || 'La placa ya está registrada.'
  if (detalleCampos) return `${msgBackend || 'Datos inválidos'}: ${detalleCampos}`
  return msgBackend || porDefecto
}

export function normalizarMoto(raw) {
  const marca = String(raw?.marca || '').trim()
  const modelo = String(raw?.modelo || raw?.nombre || '').trim()
  const placa = String(raw?.placa || raw?.patente || '').trim().toUpperCase()
  const label = [marca, modelo].filter(Boolean).join(' ').trim()
  return {
    id: raw?.id ?? placa ?? label,
    placa,
    marca,
    modelo,
    label: label || 'Moto',
    raw
  }
}

function extraerListaMotos(data) {
  const base = data?.data && typeof data.data === 'object' ? data.data : data
  if (Array.isArray(base)) return base
  if (Array.isArray(base?.motos)) return base.motos
  if (Array.isArray(base?.content)) return base.content
  if (Array.isArray(base?.contenido)) return base.contenido
  return []
}

/** GET /clientes/{id}/motos — motos registradas del cliente (relación 1:N). */
export async function listarMotosCliente(clienteId) {
  if (clienteId === null || clienteId === undefined || clienteId === '') return []
  try {
    const { data } = await api.get(`/clientes/${clienteId}/motos`)
    return extraerListaMotos(data).map(normalizarMoto)
  } catch {
    return []
  }
}

/**
 * Enriquece una lista de clientes con sus motos reales (relación 1:N) consultando
 * GET /clientes/{id}/motos por cada uno. Deja en cada cliente:
 *   - motos: arreglo normalizado (puede quedar vacío)
 *   - moto / placa: tomadas de la primera moto si el cliente no las traía del DTO
 *   - motosError: true si la consulta de motos falló (distinto de "sin motos").
 */
export async function enriquecerClientesConMotos(clientes) {
  if (!Array.isArray(clientes) || !clientes.length) return clientes || []
  return Promise.all(
    clientes.map(async (c) => {
      const id = c?.id
      if (id === null || id === undefined || id === '') {
        return { ...c, motos: [], motosError: false }
      }
      try {
        const { data } = await api.get(`/clientes/${id}/motos`)
        const motos = extraerListaMotos(data).map(normalizarMoto)
        if (!motos.length) return { ...c, motos: [], motosError: false }
        const principal = motos[0]
        return {
          ...c,
          motos,
          motosError: false,
          moto: c?.moto || principal.label,
          placa: c?.placa || principal.placa
        }
      } catch {
        // No se pudo consultar sus motos: se distingue de "sin motos".
        return { ...c, motos: [], motosError: true }
      }
    })
  )
}

/** POST /clientes/{id}/motos — registra una moto para el cliente. */
export async function agregarMotoCliente(clienteId, moto) {
  const payload = {
    placa: String(moto?.placa || '').trim().toUpperCase(),
    marca: String(moto?.marca || '').trim(),
    modelo: String(moto?.modelo || '').trim()
  }
  try {
    const { data } = await api.post(`/clientes/${clienteId}/motos`, payload)
    const raw = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarMoto(raw && typeof raw === 'object' ? raw : payload)
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo registrar la motocicleta.'))
  }
}
