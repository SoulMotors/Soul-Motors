import api from './api'

const RUTAS_PIEZAS = ['/piezas']

function extraerError(err, porDefecto) {
  const status = err?.response?.status
  const msgBackend =
    err?.response?.data?.mensaje ||
    err?.response?.data?.message ||
    err?.response?.data?.error ||
    err?.message

  if (status === 403) {
    return 'No tienes permisos para consultar o modificar el inventario.'
  }
  if (status === 500) {
    return msgBackend
      ? `Error interno del servidor (500): ${msgBackend}`
      : 'Error interno del servidor (500) al consultar el catálogo de piezas.'
  }
  return msgBackend || porDefecto
}

function normalizarLista(data) {
  if (Array.isArray(data)) return data
  if (Array.isArray(data?.contenido)) return data.contenido
  if (Array.isArray(data?.content)) return data.content
  if (Array.isArray(data?.piezas)) return data.piezas
  if (Array.isArray(data?.items)) return data.items
  if (Array.isArray(data?.productos)) return data.productos
  if (Array.isArray(data?.repuestos)) return data.repuestos
  if (Array.isArray(data?.data)) return data.data
  return []
}

export function normalizarProductoInventario(raw, index = 0) {
  const stockBruto = Number(
    raw?.stock ?? raw?.stockActual ?? raw?.cantidad ?? raw?.existencias ?? raw?.disponible ?? 0
  )
  const stockMinBruto = Number(
    raw?.stockMinimo ?? raw?.stock_minimo ?? raw?.minStock ?? raw?.minimo ?? 3
  )
  const precioBruto = Number(
    raw?.precio ?? raw?.precioUnitario ?? raw?.precioVenta ?? raw?.valor ?? raw?.costo ?? 0
  )

  const id = raw?.id ?? `pieza-${index + 1}`
  const code = String(
    raw?.codigo || raw?.sku || raw?.referencia || `PZA-${String(id).padStart(3, '0')}`
  )
  const name = String(
    raw?.nombre || raw?.name || raw?.titulo || raw?.descripcion || `Pieza #${index + 1}`
  )
  const category = String(
    raw?.categoria || raw?.categoría || raw?.category || 'GENERAL'
  ).toUpperCase()
  const stock = Number.isFinite(stockBruto) ? Math.max(0, stockBruto) : 0
  const stockMinimo = Number.isFinite(stockMinBruto) ? Math.max(1, stockMinBruto) : 3
  const price = Number.isFinite(precioBruto) ? Math.max(0, precioBruto) : 0

  return {
    id,
    code,
    name,
    category,
    stock,
    stockMinimo,
    price,
    // Alias en español por si otra vista los usa
    codigo: code,
    nombre: name,
    categoria: category,
    precio: price,
    imagen: raw?.imagen || raw?.image || raw?.foto || raw?.urlImagen || '',
    raw
  }
}

export async function listarInventario() {
  let ultimoError = null

  for (const ruta of RUTAS_PIEZAS) {
    try {
      const { data } = await api.get(ruta)
      const base = data?.data && typeof data.data === 'object' ? data.data : data
      return normalizarLista(base).map(normalizarProductoInventario)
    } catch (err) {
      ultimoError = err
      if (err?.response?.status && err.response.status !== 404) {
        throw new Error(extraerError(err, 'No se pudo cargar el inventario desde /piezas.'))
      }
    }
  }

  throw new Error(
    extraerError(ultimoError, 'No se encontró el endpoint /piezas en el servidor.')
  )
}