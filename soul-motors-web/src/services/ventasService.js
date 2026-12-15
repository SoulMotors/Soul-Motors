import api from './api'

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

  if (status === 403) {
    return 'No tienes permisos para realizar esta operación de ventas.'
  }
  if (detalleCampos) {
    return `${msgBackend || 'Datos inválidos'}: ${detalleCampos}`
  }
  if (status === 500) {
    return msgBackend
      ? `Error interno del servidor (500): ${msgBackend}`
      : 'Error interno del servidor (500) en ventas.'
  }
  return msgBackend || porDefecto
}

function normalizarLista(data) {
  if (Array.isArray(data)) return data
  if (Array.isArray(data?.contenido)) return data.contenido
  if (Array.isArray(data?.content)) return data.content
  if (Array.isArray(data?.ventas)) return data.ventas
  if (Array.isArray(data?.clientes)) return data.clientes
  if (Array.isArray(data?.piezas)) return data.piezas
  if (Array.isArray(data?.data)) return data.data
  return []
}

function obtenerPrimerElementoLista(raw) {
  const listas = [raw?.motos, raw?.vehiculos, raw?.motocicletas, raw?.fichas]
  for (const lista of listas) {
    if (Array.isArray(lista) && lista.length > 0 && lista[0] && typeof lista[0] === 'object') {
      return lista[0]
    }
  }
  return null
}

function extraerMotoCliente(raw) {
  if (!raw || typeof raw !== 'object') return ''
  const primero = obtenerPrimerElementoLista(raw)
  const candidato =
    raw.moto ??
    raw.vehiculo ??
    raw.modeloMoto ??
    raw.modeloVehiculo ??
    raw.motocicleta ??
    primero?.moto ??
    primero?.modelo ??
    primero?.nombre ??
    primero?.marca ??
    ''

  if (typeof candidato === 'string') return candidato.trim()
  if (candidato && typeof candidato === 'object') {
    const marca = String(candidato.marca || '').trim()
    const modelo = String(candidato.modelo || candidato.nombre || '').trim()
    return [marca, modelo].filter(Boolean).join(' ').trim()
  }
  return ''
}

function extraerPlacaCliente(raw) {
  if (!raw || typeof raw !== 'object') return ''
  const primero = obtenerPrimerElementoLista(raw)
  const candidato =
    raw.placa ??
    raw.placaMoto ??
    raw.placaVehiculo ??
    raw.patente ??
    raw.vehiculo?.placa ??
    raw.moto?.placa ??
    primero?.placa ??
    primero?.patente ??
    ''

  return String(candidato || '').trim().toUpperCase()
}

export function normalizarClienteVenta(raw, index = 0) {
  const fuente = raw?.cliente && typeof raw.cliente === 'object' ? raw.cliente : raw
  const nombre = String(
    fuente?.nombre || fuente?.name || fuente?.nombreCompleto || `Cliente #${index + 1}`
  ).trim()
  const moto = extraerMotoCliente(fuente) || extraerMotoCliente(raw)
  const placa = extraerPlacaCliente(fuente) || extraerPlacaCliente(raw)

  return {
    id: fuente?.id ?? raw?.id ?? index + 1,
    name: nombre,
    nombre,
    documento: String(
      fuente?.documento || fuente?.cedula || fuente?.identificacion || raw?.documento || raw?.cedula || ''
    ).trim(),
    phone: String(
      fuente?.telefono || fuente?.phone || fuente?.celular || raw?.telefono || raw?.phone || ''
    ).trim(),
    moto,
    placa,
    raw
  }
}

export function normalizarPiezaVenta(raw, index = 0) {
  const stockBruto = Number(
    raw?.stock ?? raw?.stockActual ?? raw?.cantidad ?? raw?.existencias ?? raw?.disponible ?? 0
  )
  const precioBruto = Number(
    raw?.precio ?? raw?.precioUnitario ?? raw?.precioVenta ?? raw?.valor ?? 0
  )
  const vendidoBruto = Number(
    raw?.vendidos ?? raw?.unidadesVendidas ?? raw?.sold ?? 0
  )
  const id = raw?.id ?? `pieza-${index + 1}`
  const code = String(
    raw?.codigo || raw?.sku || raw?.referencia || `REP-${String(id).padStart(3, '0')}`
  )
  const name = String(
    raw?.nombre || raw?.name || raw?.titulo || `Repuesto #${index + 1}`
  )
  const stock = Number.isFinite(stockBruto) ? Math.max(0, stockBruto) : 0
  const maxStock = Math.max(stock, Number(raw?.stockMaximo ?? raw?.maxStock ?? 20))

  return {
    id,
    code,
    name,
    category: String(raw?.categoria || raw?.category || 'GENERAL').toUpperCase(),
    stock,
    maxStock,
    sold: Number.isFinite(vendidoBruto) ? Math.max(0, vendidoBruto) : 0,
    price: Number.isFinite(precioBruto) ? Math.max(0, precioBruto) : 0,
    raw
  }
}

export function normalizarVenta(raw, index = 0) {
  const fechaRaw = String(
    raw?.fecha || raw?.fechaVenta || raw?.creadoEn || raw?.creadoAt || raw?.fechaCreacion || ''
  ).trim()

  let date = new Date().toISOString().slice(0, 10)
  let time = new Date().toTimeString().slice(0, 5)

  if (fechaRaw) {
    const parsedDate = new Date(fechaRaw)
    if (!Number.isNaN(parsedDate.getTime()) && fechaRaw.includes('T')) {
      const y = parsedDate.getFullYear()
      const m = String(parsedDate.getMonth() + 1).padStart(2, '0')
      const d = String(parsedDate.getDate()).padStart(2, '0')
      date = `${y}-${m}-${d}`
      time = `${String(parsedDate.getHours()).padStart(2, '0')}:${String(parsedDate.getMinutes()).padStart(2, '0')}`
    } else {
      date = fechaRaw.slice(0, 10)
      if (raw?.hora || raw?.time) {
        time = String(raw?.hora || raw?.time).slice(0, 5)
      }
    }
  }

  const clienteObj = raw?.cliente || raw?.client || null
  const clientName =
    clienteObj?.nombre ||
    clienteObj?.name ||
    raw?.nombreCliente ||
    raw?.clienteNombre ||
    (typeof raw?.client === 'string' ? raw.client : '') ||
    'Consumidor Final'

  const detallesRaw = Array.isArray(raw?.items)
    ? raw.items
    : Array.isArray(raw?.detalles)
      ? raw.detalles
      : Array.isArray(raw?.detalleVentas)
        ? raw.detalleVentas
        : []

  const items = detallesRaw.map((detalle) => {
    const prodObj = detalle?.pieza || detalle?.producto || detalle
    const nombreRepuesto =
      prodObj?.nombre ||
      prodObj?.name ||
      detalle?.nombre ||
      detalle?.piezaNombre ||
      detalle?.nombrePieza ||
      detalle?.productoNombre ||
      detalle?.codigo ||
      (detalle?.piezaId ? `Pieza #${detalle.piezaId}` : 'Repuesto')

    return {
      code: String(prodObj?.codigo || detalle?.codigo || prodObj?.id || detalle?.piezaId || ''),
      name: String(nombreRepuesto),
      qty: Number(detalle?.cantidad ?? detalle?.qty ?? 1),
      price: Number(detalle?.precioUnitario ?? detalle?.precio ?? prodObj?.precio ?? 0)
    }
  })

  const totalCalculado = items.reduce((acc, item) => acc + item.qty * item.price, 0)
  const totalBruto = Number(
    raw?.total ?? raw?.montoTotal ?? raw?.valorTotal ?? totalCalculado
  )

  return {
    id: raw?.id ?? index + 1,
    code: String(
      raw?.codigo ||
        raw?.numeroFactura ||
        `#VTA-${String(raw?.id ?? index + 1).padStart(3, '0')}`
    ),
    date,
    time,
    client: clienteObj || clientName,
    method: String(raw?.metodoPago || raw?.method || 'Efectivo'),
    items,
    total: Number.isFinite(totalBruto) ? totalBruto : totalCalculado,
    raw
  }
}

export async function listarVentas() {
  try {
    const { data } = await api.get('/ventas')
    const base = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarLista(base).map(normalizarVenta)
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudieron cargar las ventas desde /ventas.'))
  }
}

export async function crearVenta({ clienteId = null, metodoPago = 'EFECTIVO', items = [] }) {
  const clienteIdNum =
    clienteId === '' || clienteId === null || clienteId === undefined
      ? null
      : Number(clienteId)

  const itemsLimpios = items
    .map((l) => {
      const idBruto = l.id ?? l.raw?.id ?? l.raw?.piezaId ?? l.raw?.idPieza
      const piezaId = Number(idBruto)
      const cantidad = Number(l.qty)
      return {
        piezaId: Number.isFinite(piezaId) && piezaId > 0 ? piezaId : idBruto,
        cantidad
      }
    })
    .filter((item) => item.piezaId != null && Number.isFinite(item.cantidad) && item.cantidad > 0)

  if (!itemsLimpios.length) {
    throw new Error('No se pudo identificar el ID de la pieza en el carrito.')
  }

  try {
    const { data } = await api.post('/ventas', {
      clienteId: clienteIdNum,
      cliente_id: clienteIdNum,
      metodoPago,
      items: itemsLimpios
    })
    const item = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarVenta(item)
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo registrar la venta en el servidor.'))
  }
}

export async function listarClientes() {
  try {
    const { data } = await api.get('/clientes')
    const base = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarLista(base).map(normalizarClienteVenta)
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudieron cargar los clientes desde /clientes.'))
  }
}

export async function crearClienteVenta(cliente) {
  const motoLimpia = String(cliente.moto || '').trim()
  const placaLimpia = String(cliente.placa || '').trim().toUpperCase()
  const payload = {
    nombre: String(cliente.name || '').trim(),
    cedula: String(cliente.documento || '').trim(),
    documento: String(cliente.documento || '').trim(),
    telefono: String(cliente.phone || '').trim(),
    moto: motoLimpia,
    vehiculo: motoLimpia,
    placa: placaLimpia
  }

  try {
    const { data } = await api.post('/clientes', payload)
    const rawResp = data?.data && typeof data.data === 'object' ? data.data : data
    const normalizado = normalizarClienteVenta(rawResp && typeof rawResp === 'object' ? rawResp : payload)
    return {
      ...normalizado,
      moto: normalizado.moto || motoLimpia,
      placa: normalizado.placa || placaLimpia
    }
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo registrar el cliente en el servidor.'))
  }
}

export async function listarPiezasVenta() {
  try {
    const { data } = await api.get('/piezas')
    const base = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarLista(base).map(normalizarPiezaVenta)
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudieron cargar las piezas desde /piezas.'))
  }
}