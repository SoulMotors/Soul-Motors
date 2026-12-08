import api from './api'

const MESES_CORTOS = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic']

function extraerError(err, porDefecto) {
  const status = err?.response?.status
  const msgBackend =
    err?.response?.data?.message ||
    err?.response?.data?.error ||
    err?.message

  if (status === 403) {
    return 'No tienes permisos para realizar esta acción financiera.'
  }
  if (status === 500) {
    return msgBackend
      ? `Error interno del servidor (500): ${msgBackend}`
      : 'Error interno del servidor (500) al consultar caja.'
  }
  return msgBackend || porDefecto
}

function normalizarLista(data) {
  if (Array.isArray(data)) return data
  if (Array.isArray(data?.contenido)) return data.contenido
  if (Array.isArray(data?.content)) return data.content
  if (Array.isArray(data?.movimientos)) return data.movimientos
  if (Array.isArray(data?.items)) return data.items
  if (Array.isArray(data?.data)) return data.data
  return []
}

function normalizarTipoMovimiento(rawType) {
  const t = String(rawType || '').trim().toLowerCase()
  if (['income', 'ingreso', 'entrada', 'abono', 'credito', 'crédito'].includes(t)) {
    return 'income'
  }
  return 'expense'
}

function formatearFechaMovimiento(rawFecha, rawHora) {
  const horaLimpia = rawHora ? String(rawHora).slice(0, 5) : ''

  if (rawFecha) {
    const str = String(rawFecha).trim()
    const matchIso = str.match(/^(\d{4})-(\d{2})-(\d{2})(?:[T\s](\d{2}:\d{2}))?/)
    if (matchIso) {
      const anio = Number(matchIso[1])
      const mesIdx = Number(matchIso[2]) - 1
      const dia = Number(matchIso[3])
      const horaIso = horaLimpia || matchIso[4] || ''
      const mesTexto = MESES_CORTOS[mesIdx] || matchIso[2]
      return horaIso
        ? `${dia} ${mesTexto} ${anio} · ${horaIso}`
        : `${dia} ${mesTexto} ${anio}`
    }

    const parsed = new Date(str)
    if (!Number.isNaN(parsed.getTime())) {
      const dia = parsed.getDate()
      const mesTexto = MESES_CORTOS[parsed.getMonth()]
      const anio = parsed.getFullYear()
      const horaCalc =
        horaLimpia ||
        `${String(parsed.getHours()).padStart(2, '0')}:${String(parsed.getMinutes()).padStart(2, '0')}`
      return `${dia} ${mesTexto} ${anio} · ${horaCalc}`
    }

    return horaLimpia ? `${str} · ${horaLimpia}` : str
  }

  return horaLimpia ? `Hoy, ${horaLimpia}` : 'Reciente'
}

export function normalizarMovimiento(raw, index = 0) {
  const montoBruto =
    raw?.amount ?? raw?.monto ?? raw?.valor ?? raw?.total ?? raw?.importe ?? 0
  const amount = Math.abs(Number(montoBruto) || 0)

  const tipoRaw = raw?.type ?? raw?.tipo ?? raw?.naturaleza ?? raw?.movimientoTipo
  const type = normalizarTipoMovimiento(tipoRaw)

  const title =
    raw?.concepto ||
    raw?.title ||
    raw?.titulo ||
    raw?.descripcion ||
    raw?.descripción ||
    raw?.motivo ||
    `Movimiento #${raw?.id ?? index + 1}`

  const category = String(
    raw?.categoria || raw?.categoría || raw?.category || raw?.origen || 'CAJA'
  ).toUpperCase()

  const fechaRaw =
    raw?.fecha ||
    raw?.date ||
    raw?.creadoAt ||
    raw?.createdAt ||
    raw?.fechaCreacion ||
    ''

  const date = formatearFechaMovimiento(fechaRaw, raw?.hora)

  return {
    id: raw?.id ?? `mov-${index + 1}-${Date.now()}`,
    title,
    category,
    type,
    amount,
    date,
    usuario: raw?.usuario || '',
    ref: raw?.ref || raw?.referencia || (raw?.id ? `#${raw.id}` : ''),
    raw
  }
}

export async function obtenerEstadoCaja() {
  try {
    const { data } = await api.get('/caja')
    const base = data?.data && typeof data.data === 'object' ? data.data : data
    const movimientosRaw = normalizarLista(base)
    const movimientos = movimientosRaw.map(normalizarMovimiento)

    const saldoBruto = !Array.isArray(base)
      ? Number(
          base?.saldoActual ??
            base?.saldo ??
            base?.balance ??
            base?.montoActual ??
            base?.efectivo ??
            NaN
        )
      : NaN

    const saldoCalculado = movimientos.reduce(
      (acc, m) => acc + (m.type === 'income' ? m.amount : -m.amount),
      0
    )

    return {
      raw: base,
      saldoActual: Number.isFinite(saldoBruto) ? saldoBruto : saldoCalculado,
      movimientos
    }
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo consultar la caja.'))
  }
}

export async function registrarMovimientoCaja({ title, category, type, amount }) {
  const esIngreso = type === 'income' || String(type).toUpperCase() === 'INGRESO'
  const now = new Date()
  const horaActual = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`

  const payload = {
    concepto: title.trim(),
    categoria: (category || 'CAJA').trim().toUpperCase(),
    tipo: esIngreso ? 'INGRESO' : 'EGRESO',
    monto: Number(amount),
    hora: horaActual
  }

  try {
    const { data } = await api.post('/caja', payload)
    const item = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarMovimiento(item || payload)
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo registrar el movimiento en caja.'))
  }
}