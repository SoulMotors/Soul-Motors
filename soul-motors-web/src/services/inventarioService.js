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

export async function crearPiezaInventario(payload) {
  const codigo = String(payload?.codigo || payload?.code || payload?.sku || '').trim()
  const nombre = String(payload?.nombre || payload?.name || '').trim()
  const categoria = String(payload?.categoria || payload?.category || 'GENERAL').trim().toUpperCase()
  const stock = Math.max(0, Number(payload?.stock ?? payload?.stockActual ?? payload?.stockInicial ?? 0) || 0)
  const stockMinimo = Math.max(0, Number(payload?.stockMinimo ?? payload?.minStock ?? 3) || 0)
  const stockMaximo = Math.max(stock, stockMinimo, Number(payload?.stockMaximo ?? payload?.maxStock ?? 0) || 0)
  const precio = Math.max(0, Number(payload?.precio ?? payload?.price ?? 0) || 0)
  const sistema = String(payload?.sistema || '').trim().toUpperCase()
  // BUG-12 imágenes: se incluye imagenUrl solo si viene en el payload (puede ser null para
  // crear sin imagen). Si no viene, no se toca el campo.
  const incluyeImagen = Object.prototype.hasOwnProperty.call(payload || {}, 'imagenUrl')
  const imagenUrl = incluyeImagen ? (payload.imagenUrl || null) : undefined

  try {
    // Contrato PiezaRequest: categoria, stockInicial, sistema, stockMaximo. Se mantienen los
    // alias previos (stock/stockActual/precioVenta) por compatibilidad.
    const { data } = await api.post('/piezas', {
      codigo,
      sku: codigo,
      nombre,
      categoria,
      sistema,
      stock,
      stockActual: stock,
      stockInicial: stock,
      stockMinimo,
      stockMaximo,
      precio,
      precioVenta: precio,
      ...(incluyeImagen ? { imagenUrl } : {})
    })
    const item = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarProductoInventario(item && typeof item === 'object' ? item : {
      codigo,
      nombre,
      categoria,
      stock,
      stockMinimo,
      precio
    })
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo crear la pieza en el servidor.'))
  }
}

export async function actualizarPiezaInventario(id, payload) {
  const codigo = String(payload?.codigo || payload?.code || payload?.sku || '').trim()
  const nombre = String(payload?.nombre || payload?.name || '').trim()
  const categoria = String(payload?.categoria || payload?.category || 'GENERAL').trim().toUpperCase()
  const stock = Math.max(0, Number(payload?.stock ?? payload?.stockActual ?? 0) || 0)
  const stockMinimo = Math.max(0, Number(payload?.stockMinimo ?? payload?.minStock ?? 3) || 0)
  const stockMaximo = Math.max(stock, stockMinimo, Number(payload?.stockMaximo ?? payload?.maxStock ?? 0) || 0)
  const precio = Math.max(0, Number(payload?.precio ?? payload?.price ?? 0) || 0)
  // Se conserva 'sistema' en edición: solo se envía si viene en el payload (la vista lo
  // rellena con el valor existente de la pieza).
  const incluyeSistema = Object.prototype.hasOwnProperty.call(payload || {}, 'sistema')
  const sistema = incluyeSistema ? String(payload.sistema || '').trim().toUpperCase() : undefined
  // BUG-12 imágenes: en edición se envía imagenUrl solo si viene en el payload. La vista
  // conserva la URL existente cuando no se cambia la imagen y envía null al retirarla.
  const incluyeImagen = Object.prototype.hasOwnProperty.call(payload || {}, 'imagenUrl')
  const imagenUrl = incluyeImagen ? (payload.imagenUrl || null) : undefined

  try {
    const { data } = await api.put(`/piezas/${id}`, {
      codigo,
      sku: codigo,
      nombre,
      categoria,
      stock,
      stockActual: stock,
      stockMinimo,
      stockMaximo,
      precio,
      precioVenta: precio,
      ...(incluyeSistema ? { sistema } : {}),
      ...(incluyeImagen ? { imagenUrl } : {})
    })
    const item = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarProductoInventario(item && typeof item === 'object' ? item : {
      id,
      codigo,
      nombre,
      categoria,
      stock,
      stockMinimo,
      precio
    })
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo actualizar la pieza en el servidor.'))
  }
}

// BUG-12: entrada de stock de una pieza. POST /piezas/{id}/entradas. El stock se ajusta
// por entradas, no editando la pieza directamente.
export async function registrarEntradaStock(id, { cantidad, motivo = '' } = {}) {
  const cant = Math.trunc(Number(cantidad))
  if (!Number.isFinite(cant) || cant <= 0) {
    throw new Error('La cantidad de la entrada debe ser un entero mayor a cero.')
  }
  try {
    const { data } = await api.post(`/piezas/${id}/entradas`, {
      cantidad: cant,
      motivo: String(motivo || '').trim()
    })
    const item = data?.data && typeof data.data === 'object' ? data.data : data
    return item && typeof item === 'object' ? normalizarProductoInventario(item) : null
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo registrar la entrada de stock.'))
  }
}

// BUG-12: salida de stock de una pieza. POST /piezas/{id}/salidas (disponible tras el #89).
export async function registrarSalidaStock(id, { cantidad, motivo = '' } = {}) {
  const cant = Math.trunc(Number(cantidad))
  if (!Number.isFinite(cant) || cant <= 0) {
    throw new Error('La cantidad de la salida debe ser un entero mayor a cero.')
  }
  try {
    const { data } = await api.post(`/piezas/${id}/salidas`, {
      cantidad: cant,
      motivo: String(motivo || '').trim()
    })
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