import api from './api'

const MESES_CORTOS = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic']

function extraerError(err, porDefecto) {
  const status = err?.response?.status
  const msgBackend =
    err?.response?.data?.mensaje ||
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
    const matchSoloFecha = str.match(/^(\d{4})-(\d{2})-(\d{2})$/)
    if (matchSoloFecha) {
      const anio = Number(matchSoloFecha[1])
      const mesIdx = Number(matchSoloFecha[2]) - 1
      const dia = Number(matchSoloFecha[3])
      const mesTexto = MESES_CORTOS[mesIdx] || matchSoloFecha[2]
      return horaLimpia
        ? `${dia} ${mesTexto} ${anio} · ${horaLimpia}`
        : `${dia} ${mesTexto} ${anio}`
    }

    const matchIsoConHora = str.match(/^(\d{4})-(\d{2})-(\d{2})[T\s](\d{2}:\d{2})/)
    if (matchIsoConHora) {
      const anio = Number(matchIsoConHora[1])
      const mesIdx = Number(matchIsoConHora[2]) - 1
      const dia = Number(matchIsoConHora[3])
      const horaIso = horaLimpia || matchIsoConHora[4] || ''
      const mesTexto = MESES_CORTOS[mesIdx] || matchIsoConHora[2]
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
  const numMonto = Number(montoBruto)
  const amount = Number.isFinite(numMonto) ? Math.abs(numMonto) : 0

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
    const movimientos = movimientosRaw.map((m, i) => normalizarMovimiento(m, i))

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

// BUG-11: resumen del turno de caja. GET /caja/resumen-turno. Lee los campos de forma
// defensiva (el contrato exacto se confirma con Backend) y cae a 0 si falta alguno.
export async function obtenerResumenTurno() {
  try {
    const { data } = await api.get('/caja/resumen-turno')
    const base = data?.data && typeof data.data === 'object' ? data.data : data
    // Distingue un campo AUSENTE (null) de un 0 real: solo se consideran candidatos
    // presentes (no undefined/null) y finitos; si ninguno aplica, devuelve null.
    const num = (...candidatos) => {
      for (const c of candidatos) {
        if (c === undefined || c === null || c === '') continue
        const n = Number(c)
        if (Number.isFinite(n)) return n
      }
      return null
    }
    const ingresos = num(base?.ingresos, base?.totalIngresos, base?.ingresosTurno)
    const egresos = num(base?.egresos, base?.totalEgresos, base?.egresosTurno)
    let balanceNeto = num(base?.balanceNeto, base?.balance, base?.neto)
    if (balanceNeto === null && ingresos !== null && egresos !== null) {
      balanceNeto = ingresos - egresos
    }
    return {
      raw: base,
      saldoTurno: num(base?.saldoTurno, base?.saldo, base?.saldoActual, base?.balanceCaja),
      ingresos,
      egresos,
      balanceNeto,
      totalMovimientos: num(base?.totalMovimientos, base?.cantidadMovimientos, base?.movimientos)
    }
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo consultar el resumen del turno de caja.'))
  }
}

export async function registrarMovimientoCaja({ title, category, type, amount }) {
  const conceptoLimpio = String(title || '').trim()
  if (!conceptoLimpio) {
    throw new Error('El concepto del movimiento es obligatorio.')
  }

  const montoNum = Number(amount)
  if (!Number.isFinite(montoNum) || montoNum <= 0) {
    throw new Error('El monto del movimiento debe ser mayor a cero.')
  }

  const esIngreso = type === 'income' || String(type).toUpperCase() === 'INGRESO'
  const now = new Date()
  const horaActual = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`

  const payload = {
    concepto: conceptoLimpio,
    categoria: String(category || 'CAJA').trim().toUpperCase() || 'CAJA',
    tipo: esIngreso ? 'INGRESO' : 'EGRESO',
    monto: montoNum,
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