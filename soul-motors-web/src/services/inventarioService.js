import api from './api'

const RUTAS_PIEZAS = ['/piezas']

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
    return 'No tienes permisos para consultar o modificar el inventario.'
  }
  if (detalleCampos) {
    return `${msgBackend || 'Datos inválidos'}: ${detalleCampos}`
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

function leerNumeroOpcional(raw, claves, fallback) {
  for (const clave of claves) {
    const val = raw?.[clave]
    if (val !== undefined && val !== null && String(val).trim() !== '') {
      const num = Number(val)
      if (Number.isFinite(num)) return num
    }
  }
  return fallback
}

export function normalizarProductoInventario(raw, index = 0) {
  const fuente = raw?.pieza && typeof raw.pieza === 'object' ? raw.pieza : raw || {}
  const stockBruto = leerNumeroOpcional(
    fuente,
    ['stock', 'stockActual', 'cantidad', 'existencias', 'disponible'],
    0
  )
  const stockMinBruto = leerNumeroOpcional(
    fuente,
    ['stockMinimo', 'stock_minimo', 'minStock', 'minimo'],
    3
  )
  const precioBruto = leerNumeroOpcional(
    fuente,
    ['precio', 'precioUnitario', 'precioVenta', 'valor', 'costo'],
    0
  )
  const stockMaxBruto = leerNumeroOpcional(
    fuente,
    ['maxStock', 'stockMaximo', 'stock_maximo', 'capacidadMaxima', 'maximo'],
    0
  )

  const id = fuente?.id ?? raw?.id ?? `pieza-${index + 1}`
  const code = String(
    fuente?.codigo || fuente?.sku || fuente?.referencia || `PZA-${String(id).padStart(3, '0')}`
  ).trim()
  const name = String(
    fuente?.nombre || fuente?.name || fuente?.titulo || fuente?.descripcion || `Pieza #${index + 1}`
  ).trim()
  const category = String(
    fuente?.categoria || fuente?.categoría || fuente?.category || 'GENERAL'
  )
    .trim()
    .toUpperCase()
  const stock = Math.max(0, stockBruto)
  const stockMinimo = Math.max(0, stockMinBruto)
  const maxStock =
    stockMaxBruto > 0
      ? stockMaxBruto
      : Math.max(stock, stockMinimo * 3, 10)
  const price = Math.max(0, precioBruto)
  const sistema = String(fuente?.sistema || fuente?.system || '').trim()

  return {
    id,
    code,
    name,
    category,
    sistema,
    stock,
    stockMinimo,
    maxStock,
    stockMaximo: maxStock,
    price,
    codigo: code,
    nombre: name,
    categoria: category,
    precio: price,
    imagen: fuente?.imagenUrl || fuente?.imagen || fuente?.image || fuente?.foto || fuente?.urlImagen || '',
    imagenUrl: fuente?.imagenUrl || fuente?.imagen || fuente?.image || fuente?.foto || fuente?.urlImagen || '',
    raw: fuente
  }
}

export async function listarInventario() {
  let ultimoError = null

  for (const ruta of RUTAS_PIEZAS) {
    try {
      const { data } = await api.get(ruta, { params: { size: 100 } })
      const base = data?.data && typeof data.data === 'object' ? data.data : data
      return normalizarLista(base).map((item, idx) => normalizarProductoInventario(item, idx))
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

/**
 * Inventario para el rol Mecánico: GET /piezas/consulta-taller.
 * Mismo inventario que el resto, pero sin precios (limitación del rol).
 */
export async function listarPiezasTaller() {
  try {
    const { data } = await api.get('/piezas/consulta-taller')
    const base = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarLista(base).map((item, idx) => normalizarProductoInventario(item, idx))
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo cargar el inventario del taller.'))
  }
}

// TipoPieza del contrato admite exclusivamente 'Repuesto' y 'Accesorio'. No se fuerza a
// mayúsculas ni se usa un valor por defecto: la categoría la elige el selector del formulario.
const CATEGORIAS_PIEZA = ['Repuesto', 'Accesorio']
function categoriaValida(valor) {
  return CATEGORIAS_PIEZA.includes(String(valor || '').trim())
}
// stockMaximo: entero positivo o null.
function enteroPositivoONull(valor) {
  const n = Number(valor)
  return Number.isInteger(n) && n > 0 ? n : null
}
// cantidad de movimientos: entero > 0; se rechazan decimales (no se truncan).
function cantidadEntera(valor) {
  const n = Number(valor)
  if (!Number.isInteger(n) || n <= 0) {
    throw new Error('La cantidad debe ser un número entero mayor a cero.')
  }
  return n
}

export async function crearPiezaInventario(payload) {
  const codigo = String(payload?.codigo || payload?.code || '').trim()
  const nombre = String(payload?.nombre || payload?.name || '').trim()
  const categoria = String(payload?.categoria || payload?.category || '').trim()
  const sistema = String(payload?.sistema || '').trim()
  const stockInicial = Math.max(0, Number(payload?.stockInicial ?? payload?.stock ?? 0) || 0)
  const stockMinimo = Math.max(0, Number(payload?.stockMinimo ?? 0) || 0)
  const stockMaximo = enteroPositivoONull(payload?.stockMaximo)
  const precio = Math.max(0, Number(payload?.precio ?? 0) || 0)
  if (!categoriaValida(categoria)) {
    throw new Error('La categoría debe ser "Repuesto" o "Accesorio".')
  }
  // BUG-12 imágenes: se incluye imagenUrl solo si viene en el payload (puede ser null para
  // crear sin imagen). Si no viene, no se toca el campo.
  const incluyeImagen = Object.prototype.hasOwnProperty.call(payload || {}, 'imagenUrl')
  const imagenUrl = incluyeImagen ? (payload.imagenUrl || null) : undefined

  try {
    // Campos exactos de PiezaRequest: sku y precioVenta (no codigo/precio), sin alias.
    const { data } = await api.post('/piezas', {
      sku: codigo,
      nombre,
      categoria,
      sistema,
      stockInicial,
      stockMinimo,
      stockMaximo,
      precioVenta: precio,
      ...(incluyeImagen ? { imagenUrl } : {})
    })
    const item = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarProductoInventario(item && typeof item === 'object' ? item : {
      codigo,
      nombre,
      categoria,
      sistema,
      stock: stockInicial,
      stockMinimo,
      precio
    })
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo crear la pieza en el servidor.'))
  }
}

export async function actualizarPiezaInventario(id, payload) {
  const codigo = String(payload?.codigo || payload?.code || '').trim()
  const nombre = String(payload?.nombre || payload?.name || '').trim()
  const categoria = String(payload?.categoria || payload?.category || '').trim()
  // El stock no se edita directamente (se ajusta con entradas/salidas): se conserva el actual.
  const stockInicial = Math.max(0, Number(payload?.stockInicial ?? payload?.stock ?? 0) || 0)
  const stockMinimo = Math.max(0, Number(payload?.stockMinimo ?? 0) || 0)
  const stockMaximo = enteroPositivoONull(payload?.stockMaximo)
  const precio = Math.max(0, Number(payload?.precio ?? 0) || 0)
  const sistema = String(payload?.sistema || '').trim()
  if (!categoriaValida(categoria)) {
    throw new Error('La categoría debe ser "Repuesto" o "Accesorio".')
  }
  // BUG-12 imágenes: en edición se envía imagenUrl solo si viene en el payload. La vista
  // conserva la URL existente cuando no se cambia la imagen y envía null al retirarla.
  const incluyeImagen = Object.prototype.hasOwnProperty.call(payload || {}, 'imagenUrl')
  const imagenUrl = incluyeImagen ? (payload.imagenUrl || null) : undefined

  try {
    // Campos exactos de PiezaRequest: sku y precioVenta (no codigo/precio), sin alias.
    // Se conservan 'sistema' e 'imagenUrl'.
    const { data } = await api.put(`/piezas/${id}`, {
      sku: codigo,
      nombre,
      categoria,
      sistema,
      stockInicial,
      stockMinimo,
      stockMaximo,
      precioVenta: precio,
      ...(incluyeImagen ? { imagenUrl } : {})
    })
    const item = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarProductoInventario(item && typeof item === 'object' ? item : {
      id,
      codigo,
      nombre,
      categoria,
      sistema,
      stock: stockInicial,
      stockMinimo,
      precio
    })
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo actualizar la pieza en el servidor.'))
  }
}

// BUG-12: entrada de stock de una pieza. POST /piezas/{id}/entradas. El contrato recibe
// únicamente { cantidad } (el motivo aún no se persiste en Backend).
export async function registrarEntradaStock(id, { cantidad } = {}) {
  const cant = cantidadEntera(cantidad)
  try {
    const { data } = await api.post(`/piezas/${id}/entradas`, { cantidad: cant })
    const item = data?.data && typeof data.data === 'object' ? data.data : data
    return item && typeof item === 'object' ? normalizarProductoInventario(item) : null
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo registrar la entrada de stock.'))
  }
}

// BUG-12: salida de stock de una pieza. POST /piezas/{id}/salidas (integrado en develop vía #89).
// El contrato recibe únicamente { cantidad }.
export async function registrarSalidaStock(id, { cantidad } = {}) {
  const cant = cantidadEntera(cantidad)
  try {
    const { data } = await api.post(`/piezas/${id}/salidas`, { cantidad: cant })
    const item = data?.data && typeof data.data === 'object' ? data.data : data
    return item && typeof item === 'object' ? normalizarProductoInventario(item) : null
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo registrar la salida de stock.'))
  }
}

export async function eliminarPiezaInventario(id) {
  try {
    await api.delete(`/piezas/${id}`)
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo eliminar la pieza en el servidor.'))
  }
}