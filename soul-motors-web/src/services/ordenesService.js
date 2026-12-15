import api from './api'
import { ordenesInicialesMock, mecanicosMock, repuestosDisponiblesMock } from '../data/ordenesMock'

const clonar = (data) => JSON.parse(JSON.stringify(data))

export const ESTADOS_ORDEN_VALIDOS = [
  'DIAGNOSTICO',
  'PENDIENTE',
  'EN_PROCESO',
  'FINALIZADA',
  'ENTREGADA',
  'CANCELADA'
]

export const ESTADOS_ORDEN_TERMINALES = ['ENTREGADA', 'CANCELADA']

export const ESTADOS_ORDEN_BLOQUEADOS_PIEZAS = [
  'FINALIZADA',
  'ENTREGADA',
  'CANCELADA'
]

let ordenesDB = clonar(ordenesInicialesMock)
let catalogoDB = clonar(repuestosDisponiblesMock)

const tieneSesionApi = () => Boolean(localStorage.getItem('sm_token'))
const esIdNumerico = (id) => typeof id === 'number' || /^\d+$/.test(String(id || ''))
const esEstadoTerminalOrden = (estado) => ESTADOS_ORDEN_TERMINALES.includes(String(estado || '').toUpperCase())

const extraerLista = (data) => {
  if (Array.isArray(data)) return data
  if (Array.isArray(data?.content)) return data.content
  if (Array.isArray(data?.contenido)) return data.contenido
  if (Array.isArray(data?.ordenes)) return data.ordenes
  if (Array.isArray(data?.trabajadores)) return data.trabajadores
  if (Array.isArray(data?.data)) return data.data
  return []
}

const extraerMensajeErrorApi = (err, fallback) =>
  err?.response?.data?.mensaje ||
  err?.response?.data?.message ||
  err?.response?.data?.error ||
  err?.message ||
  fallback

export const calcularTotalOrden = (orden) => {
  if (!orden) return 0

  const estadoGarantia = orden.garantia?.estadoGarantia || 'PENDIENTE'
  const ordenCubiertaCompleta =
    Boolean(orden.ordenPadreGarantiaId) && estadoGarantia === 'RECLAMADA'

  const manoObra = ordenCubiertaCompleta
    ? 0
    : Math.max(0, Number(orden.costoManoObra) || 0)

  const piezasFacturables = (orden.solicitudesPiezas || []).reduce((acumulado, item) => {
    const estaAprobada = item.estado === 'APROBADA'
    const exentaGarantia = Boolean(item.cubiertoPorGarantia) || ordenCubiertaCompleta
    if (!estaAprobada || exentaGarantia) return acumulado

    const precioUnitario = Number(
      item.precioUnitarioHistorico ?? item.precioVenta ?? item.precio ?? 0
    )
    const cantidad = Math.max(0, Number(item.cantidad) || 0)
    return acumulado + (Math.max(0, precioUnitario) * cantidad)
  }, 0)

  return manoObra + piezasFacturables
}

const mapearDetalleDto = (dto) => {
  const repuestoLocal = catalogoDB.find((r) => String(r.id) === String(dto.piezaId))
  return {
    id: dto.id,
    piezaId: dto.piezaId,
    sku: dto.piezaSku || repuestoLocal?.sku || `REP-${dto.piezaId}`,
    repuesto: dto.piezaNombre || repuestoLocal?.nombre || `Pieza #${dto.piezaId}`,
    cantidad: Number(dto.cantidad) || 1,
    precioUnitarioHistorico: Number(dto.precioUnitarioHistorico ?? repuestoLocal?.precioVenta ?? 0),
    subtotal: Number(dto.subtotal ?? 0),
    cubiertoPorGarantia: Boolean(dto.cubiertoPorGarantia),
    estado: dto.estadoSolicitud || dto.estado || 'SOLICITADA',
    aprobadoPorId: dto.aprobadoPorId ?? null,
    aprobadoPorNombre: dto.aprobadoPorNombre ?? null,
    stockActual: repuestoLocal?.stock ?? 0
  }
}

const formatearPlaca = (valor) => {
  const limpia = String(valor || '').toUpperCase().replace(/[^A-Z0-9]/g, '')
  if (/^[A-Z]{3}(\d{3}|\d{2}[A-Z])$/.test(limpia)) {
    return `${limpia.slice(0, 3)}-${limpia.slice(3)}`
  }
  return limpia || '—'
}

const normalizarEstadoOrden = (estadoRaw) => {
  const s = String(estadoRaw || 'PENDIENTE').toUpperCase().trim()
  if (s === 'DIAGNÓSTICO' || s === 'DIAGNOSTICO') return 'DIAGNOSTICO'
  return s || 'PENDIENTE'
}

const normalizarOrden = (orden, idx = 0) => {
  const copia = clonar(orden || {})
  const clienteObj = copia.cliente && typeof copia.cliente === 'object' ? copia.cliente : null
  const vehiculoObj = copia.vehiculo && typeof copia.vehiculo === 'object' ? copia.vehiculo : null
  const motoObj = copia.moto && typeof copia.moto === 'object' ? copia.moto : null
  const autoObj = vehiculoObj || motoObj

  copia.id = copia.id ?? copia.ordenId ?? `ORD-${String(idx + 1).padStart(3, '0')}`
  copia.codigoDisplay = String(copia.codigo || copia.numeroOrden || copia.id)

  copia.cliente =
    clienteObj?.nombre ||
    clienteObj?.name ||
    copia.clienteNombre ||
    copia.nombreCliente ||
    (typeof copia.cliente === 'string' && copia.cliente.trim()) ||
    'Cliente de taller'

  const marcaModelo = autoObj
    ? `${autoObj.marca || ''} ${autoObj.modelo || autoObj.nombre || ''}`.trim()
    : ''
  copia.vehiculo =
    marcaModelo ||
    (typeof copia.vehiculo === 'string' && copia.vehiculo.trim()) ||
    (typeof copia.moto === 'string' && copia.moto.trim()) ||
    copia.modeloMoto ||
    copia.vehiculoDescripcion ||
    'Motocicleta'

  copia.placa = formatearPlaca(
    copia.placa ||
    copia.placaMoto ||
    copia.placaVehiculo ||
    autoObj?.placa
  )

  copia.servicio = String(
    copia.servicio ||
    copia.descripcionIngreso ||
    copia.descripcion ||
    copia.motivo ||
    copia.motivoIngreso ||
    copia.tipoServicio ||
    copia.observaciones ||
    'Servicio de taller'
  )

  copia.estado = normalizarEstadoOrden(copia.estado || copia.estadoOrden)
  // BUG-09: campos confirmados del DTO de /ordenes (mecánico asignado y su nombre).
  copia.mecanicoId = copia.mecanicoId ?? copia.mecanicoAsignadoId ?? copia.mecanico?.id ?? copia.empleadoId ?? null
  copia.mecanicoNombre = copia.mecanicoNombre || copia.mecanico?.nombre || copia.mecanico?.name || ''

  const fechaCruda = String(
    copia.fechaIngreso || copia.fechaCreacion || copia.creadoAt || copia.fecha || ''
  ).trim()
  copia.fechaIngreso = fechaCruda
    ? fechaCruda.slice(0, 10)
    : new Date().toISOString().slice(0, 10)

  copia.costoManoObra = Math.max(
    0,
    Number(copia.costoManoObra ?? copia.manoObra ?? copia.valorManoObra ?? 0) || 0
  )

  copia.solicitudesPiezas = Array.isArray(copia.solicitudesPiezas)
    ? copia.solicitudesPiezas
    : Array.isArray(copia.detalles)
      ? copia.detalles.map(mapearDetalleDto)
      : []

  // BUG-09: contadores que el backend ya entrega en el DTO (útiles para el listado sin
  // cargar los detalles de cada orden). Si no vienen, se derivan de los datos locales.
  copia.cantidadPiezas = Number.isFinite(Number(copia.cantidadPiezas))
    ? Number(copia.cantidadPiezas)
    : copia.solicitudesPiezas.length
  copia.checklistCompletados = Number(copia.checklistCompletados) || 0

  copia.garantia = copia.garantia || {
    estadoGarantia: 'PENDIENTE',
    checklist: {
      torque: false,
      frenos: false,
      sistemaElectrico: false,
      pruebaRuta: false,
      estanqueidadEmpaques: false
    },
    observaciones: '',
    dias: 30,
    kilometros: 1000,
    kmEntrega: null,
    seriesLotesPiezas: '',
    certificada: false
  }

  if (!copia.garantia.estadoGarantia) {
    copia.garantia.estadoGarantia = copia.garantia.certificada ? 'VIGENTE' : 'PENDIENTE'
  }

  const totalBackend = Number(copia.totalOrden ?? copia.total ?? copia.montoTotal)
  copia.totalOrden =
    Number.isFinite(totalBackend) && totalBackend >= 0 && copia.solicitudesPiezas.length === 0 && copia.costoManoObra === 0 && totalBackend > 0
      ? totalBackend
      : calcularTotalOrden(copia)

  return copia
}

ordenesDB = ordenesDB.map((o, i) => normalizarOrden(o, i))

export const ordenesService = {
  async obtenerOrdenes() {
    try {
      const { data } = await api.get('/ordenes', { params: { size: 100 } })
      const base = data?.data && typeof data.data === 'object' ? data.data : data
      const lista = extraerLista(base)
      if (Array.isArray(lista)) {
        ordenesDB = lista.map((item, i) => normalizarOrden(item, i))
      }
    } catch {}
    return ordenesDB.map((o, i) => normalizarOrden(o, i))
  },

  // BUG-03/#84: fuente única de mecánicos ACTIVOS para el alta de órdenes.
  // GET /trabajadores/mecanicos-activos (solo ADMIN/VENDEDOR). Devuelve [{ id, nombre }].
  // Sin fallback: si falla, se propaga el error para bloquear la creación.
  async obtenerMecanicosActivos() {
    const { data } = await api.get('/trabajadores/mecanicos-activos')
    const base = data?.data && typeof data.data === 'object' ? data.data : data
    const lista = extraerLista(base)
    return (Array.isArray(lista) ? lista : [])
      .map((t) => ({
        id: t?.id ?? t?.mecanicoId ?? t?.trabajadorId ?? null,
        nombre: t?.nombre || t?.name || t?.nombreCompleto || (t?.id != null ? `Mecánico #${t.id}` : 'Mecánico')
      }))
      .filter((m) => m.id != null)
  },

  async obtenerMecanicos() {
    try {
      const { data } = await api.get('/trabajadores')
      const base = data?.data && typeof data.data === 'object' ? data.data : data
      const lista = extraerLista(base)
      if (Array.isArray(lista) && lista.length > 0) {
        return lista
          .filter((t) => t?.activo !== false && String(t?.estado || 'ACTIVO').toUpperCase() !== 'DESVINCULADO')
          .map((t, idx) => ({
            id: t?.id ?? idx + 1,
            nombre: t?.nombre || t?.name || `Trabajador #${idx + 1}`,
            especialidad: t?.cargo || t?.rol || t?.especialidad || 'Mecánico',
            ordenesActivas: Math.max(0, Number(t?.ordenesActivas ?? 0)),
            capacidadMaxima: Math.max(1, Number(t?.capacidadMaxima ?? 5))
          }))
      }
    } catch {}
    return clonar(mecanicosMock)
  },

  async obtenerRepuestos() {
    try {
      const { data } = await api.get('/piezas', { params: { size: 50 } })
      const base = data?.data && typeof data.data === 'object' ? data.data : data
      const contenido = extraerLista(base)
      if (Array.isArray(contenido) && contenido.length > 0) {
        catalogoDB = contenido.map((p) => ({
          id: p.id,
          sku: p.sku || p.codigo || `REP-${p.id}`,
          nombre: p.nombre || p.name,
          stock: Math.max(0, Number(p.stockActual ?? p.stock ?? 0)),
          precioVenta: Math.max(0, Number(p.precioVenta ?? p.precio ?? 0))
        }))
      }
    } catch {}
    return clonar(catalogoDB)
  },

  // BUG-09: estado actualizado de la orden al abrir el modal de piezas. GET /ordenes/{id}
  // es la fuente del estado/garantía/costos; los repuestos se traen aparte con /detalles.
  async obtenerOrden(ordenId) {
    const local = ordenesDB.find((o) => String(o.id) === String(ordenId))
    if (tieneSesionApi() && esIdNumerico(ordenId)) {
      try {
        const { data } = await api.get(`/ordenes/${ordenId}`)
        const base = data?.data && typeof data.data === 'object' ? data.data : data
        const normal = normalizarOrden(base)
        if (local) Object.assign(local, normal)
        return clonar(normal)
      } catch (err) {
        throw new Error(extraerMensajeErrorApi(err, 'No se pudo obtener la orden.'))
      }
    }
    return local ? normalizarOrden(local) : null
  },

  async obtenerDetallesOrden(ordenId) {
    const orden = ordenesDB.find((o) => String(o.id) === String(ordenId))
    if (tieneSesionApi() && esIdNumerico(ordenId)) {
      try {
        const [{ data: detallesData }, { data: costosData }] = await Promise.all([
          api.get(`/ordenes/${ordenId}/detalles`),
          api.get(`/ordenes/${ordenId}/costos`)
        ])
        const listaDetalles = extraerLista(detallesData)
        const mapeados = listaDetalles.map(mapearDetalleDto)
        if (orden) {
          orden.solicitudesPiezas = mapeados
          if (costosData?.costoManoObra != null) {
            orden.costoManoObra = Math.max(0, Number(costosData.costoManoObra) || 0)
          }
          orden.totalOrden =
            costosData?.totalOrden != null
              ? Number(costosData.totalOrden)
              : calcularTotalOrden(orden)
        }
        return {
          solicitudesPiezas: clonar(mapeados),
          totalOrden: orden ? orden.totalOrden : Number(costosData?.totalOrden ?? 0),
          desdeApi: true
        }
      } catch (err) {
        // BUG-09: no se devuelven datos locales de forma silenciosa cuando falla el backend.
        // La liquidación necesita detalles y costos reales, así que el error se propaga para
        // que la vista lo muestre y bloquee las operaciones que dependen de datos actualizados.
        throw new Error(extraerMensajeErrorApi(err, 'No se pudieron obtener los detalles y costos de la orden.'))
      }
    }
    // Sin sesión de API (modo local/mock): se devuelven los datos disponibles.
    return {
      solicitudesPiezas: clonar(orden?.solicitudesPiezas || []),
      totalOrden: orden ? calcularTotalOrden(orden) : 0,
      desdeApi: false
    }
  },

  // Refresco de detalles tras una mutación (solicitud/aprobación de pieza) que YA se aplicó.
  // Aquí el refresco no es crítico: si la lectura de detalles/costos falla, se devuelve el
  // estado local sincronizado para no enmascarar una mutación exitosa como error.
  async sincronizarDetallesTrasMutacion(ordenId) {
    try {
      return await this.obtenerDetallesOrden(ordenId)
    } catch {
      const ordenLocal = ordenesDB.find((o) => String(o.id) === String(ordenId))
      return {
        solicitudesPiezas: clonar(ordenLocal?.solicitudesPiezas || []),
        totalOrden: ordenLocal ? calcularTotalOrden(ordenLocal) : 0,
        desdeApi: false
      }
    }
  },

  // --- Flujo del MECÁNICO (BUG-12): sin /costos, que no permite rol MECANICO ---
  async obtenerMisOrdenesTecnico() {
    const { data } = await api.get('/ordenes/mis-ordenes')
    const base = data?.data && typeof data.data === 'object' ? data.data : data
    return extraerLista(base)
  },

  async obtenerDetallesTecnico(ordenId) {
    const { data } = await api.get(`/ordenes/${ordenId}/detalles`)
    return extraerLista(data).map(mapearDetalleDto)
  },

  async solicitarPiezaTecnico(ordenId, { piezaId, cantidad, cubiertoPorGarantia = false }) {
    // 1) Operación crítica: crear la solicitud. Si esto falla, se informa el error.
    try {
      await api.post(`/ordenes/${ordenId}/detalles`, {
        piezaId: Number(piezaId),
        cantidad: Number(cantidad),
        cubiertoPorGarantia: Boolean(cubiertoPorGarantia)
      })
    } catch (err) {
      throw new Error(extraerMensajeErrorApi(err, 'No se pudo enviar la solicitud de pieza.'))
    }
    // 2) Refresco de detalles: NO es crítico. Si falla, la solicitud YA quedó enviada,
    //    así que no se reporta como error (evita reintentos y solicitudes duplicadas).
    try {
      return { detalles: await this.obtenerDetallesTecnico(ordenId) }
    } catch {
      return { detalles: null }
    }
  },

  // Avanza la orden al siguiente estado desde el panel del mecánico. El backend
  // (/avanzar, autorizado para MECANICO) calcula el estado destino y lo devuelve.
  async avanzarOrdenTecnico(ordenId) {
    try {
      const { data } = await api.patch(`/ordenes/${ordenId}/avanzar`)
      return data?.data && typeof data.data === 'object' ? data.data : data
    } catch (err) {
      throw new Error(extraerMensajeErrorApi(err, 'No se pudo actualizar el estado de la orden.'))
    }
  },

  // Controla el cronómetro de la orden (accion: 'INICIAR' | 'PAUSAR'). Solo el
  // mecánico asignado puede operarlo; el backend acumula tiempoTrabajadoMin y lo
  // devuelve en el OrdenTecnicoDto.
  async cronometroOrdenTecnico(ordenId, accion) {
    try {
      const { data } = await api.patch(`/ordenes/${ordenId}/cronometro`, { accion })
      return data?.data && typeof data.data === 'object' ? data.data : data
    } catch (err) {
      throw new Error(extraerMensajeErrorApi(err, 'No se pudo actualizar el cronómetro.'))
    }
  },

  // Persiste el checklist técnico (chk*) junto con la garantía de la orden.
  // POST /ordenes/{id}/garantia (autorizado para el mecánico asignado). El backend
  // exige los 5 chk en true y kmLimiteCobertura >= kmEntrega; diasCobertura por
  // defecto 30 si se omite.
  async emitirGarantiaTecnico(ordenId, payload = {}) {
    try {
      const { data } = await api.post(`/ordenes/${ordenId}/garantia`, {
        kmEntrega: payload.kmEntrega,
        diasCobertura: payload.diasCobertura ?? null,
        kmLimiteCobertura: payload.kmLimiteCobertura,
        chkTorqueSeguridad: Boolean(payload.chkTorqueSeguridad),
        chkFrenosTransmision: Boolean(payload.chkFrenosTransmision),
        chkSistemaElectrico: Boolean(payload.chkSistemaElectrico),
        chkEstanqueidadEmpaques: Boolean(payload.chkEstanqueidadEmpaques),
        chkPruebaRutaAprobada: Boolean(payload.chkPruebaRutaAprobada),
        seriesLotesPiezas: payload.seriesLotesPiezas ?? null,
        observacionesTecnicas: payload.observacionesTecnicas ?? null
      })
      return data?.data && typeof data.data === 'object' ? data.data : data
    } catch (err) {
      throw new Error(extraerMensajeErrorApi(err, 'No se pudo certificar la garantía.'))
    }
  },

  // Crea una orden real desde el panel del mecánico (BUG-06). POST /ordenes está
  // autorizado para MECANICO y usa el contrato real CrearOrdenRequest:
  // vehiculoId + mecanicoAsignadoId + descripcionIngreso (+ costoManoObra opcional).
  // Recupera el certificado de garantía + checklist de la orden. GET /garantia.
  // Devuelve null si la orden aún no tiene certificado (404), para tratarlo como
  // checklist vacío sin romper la carga.
  async obtenerGarantiaTecnico(ordenId) {
    try {
      const { data } = await api.get(`/ordenes/${ordenId}/garantia`)
      return data?.data && typeof data.data === 'object' ? data.data : data
    } catch (err) {
      if (err?.response?.status === 404) return null
      throw new Error(extraerMensajeErrorApi(err, 'No se pudo obtener la garantía de la orden.'))
    }
  },

  async crearOrdenTecnico({ vehiculoId, mecanicoAsignadoId, descripcionIngreso, costoManoObra = 0, prioridad, kilometrajeIngreso }) {
    try {
      const payload = {
        vehiculoId,
        mecanicoAsignadoId,
        descripcionIngreso,
        costoManoObra: Math.max(0, Number(costoManoObra) || 0)
      }
      // #69: campos opcionales del alta de Administrador/Vendedor. Solo se envían si
      // vienen informados, para no alterar el contrato mínimo usado por otros flujos.
      if (prioridad) payload.prioridad = String(prioridad).toUpperCase()
      const km = Number(kilometrajeIngreso)
      if (String(kilometrajeIngreso ?? '').trim() !== '' && Number.isFinite(km) && km >= 0) {
        payload.kilometrajeIngreso = Math.trunc(km)
      }
      const { data } = await api.post('/ordenes', payload)
      return data?.data && typeof data.data === 'object' ? data.data : data
    } catch (err) {
      throw new Error(extraerMensajeErrorApi(err, 'No se pudo registrar la orden.'))
    }
  },

  async crearOrden(payload) {
    const estadoNormalizado = normalizarEstadoOrden(payload.estado)
    const estadoFinal = ESTADOS_ORDEN_VALIDOS.includes(estadoNormalizado) ? estadoNormalizado : 'PENDIENTE'
    const fechaIngresoFinal = payload.fechaIngreso ?? new Date().toISOString().slice(0, 10)
    const manoObraFinal = Math.max(0, Number(payload.costoManoObra ?? 0) || 0)

    if (tieneSesionApi()) {
      try {
        const { data } = await api.post('/ordenes', {
          cliente: payload.cliente,
          clienteNombre: typeof payload.cliente === 'string' ? payload.cliente : payload.cliente?.nombre || payload.cliente?.name || '',
          vehiculo: payload.vehiculo,
          moto: payload.vehiculo,
          placa: formatearPlaca(payload.placa),
          servicio: payload.servicio,
          mecanicoId: payload.mecanicoId ?? null,
          ordenPadreGarantiaId: payload.ordenPadreGarantiaId ?? null,
          estado: estadoFinal,
          fechaIngreso: fechaIngresoFinal,
          costoManoObra: manoObraFinal
        })
        const rawOrden = data?.data && typeof data.data === 'object' ? data.data : data
        const creadaApi = normalizarOrden({
          ...rawOrden,
          cliente: rawOrden?.cliente ?? payload.cliente,
          vehiculo: rawOrden?.vehiculo ?? payload.vehiculo,
          placa: rawOrden?.placa ?? payload.placa,
          servicio: rawOrden?.servicio ?? payload.servicio,
          mecanicoId: rawOrden?.mecanicoId ?? payload.mecanicoId ?? null,
          estado: rawOrden?.estado ?? estadoFinal,
          fechaIngreso: rawOrden?.fechaIngreso ?? fechaIngresoFinal,
          costoManoObra: rawOrden?.costoManoObra ?? manoObraFinal
        })
        ordenesDB.unshift(creadaApi)
        return normalizarOrden(creadaApi)
      } catch (err) {
        throw new Error(extraerMensajeErrorApi(err, 'No se pudo registrar la orden en el servidor.'))
      }
    }

    const nuevaOrden = normalizarOrden({
      id: payload.id ?? `ORD-${String(ordenesDB.length + 1).padStart(3, '0')}`,
      cliente: payload.cliente,
      vehiculo: payload.vehiculo,
      placa: payload.placa,
      servicio: payload.servicio,
      mecanicoId: payload.mecanicoId ?? null,
      ordenPadreGarantiaId: payload.ordenPadreGarantiaId ?? null,
      estado: estadoFinal,
      motivoCancelacion: null,
      fechaIngreso: fechaIngresoFinal,
      costoManoObra: manoObraFinal,
      garantia: payload.garantia ?? {
        estadoGarantia: 'PENDIENTE',
        checklist: {
          torque: false,
          frenos: false,
          sistemaElectrico: false,
          pruebaRuta: false,
          estanqueidadEmpaques: false
        },
        observaciones: '',
        dias: 30,
        kilometros: 1000,
        kmEntrega: null,
        seriesLotesPiezas: '',
        certificada: false
      },
      solicitudesPiezas: payload.solicitudesPiezas ?? []
    })

    ordenesDB.unshift(nuevaOrden)
    return normalizarOrden(nuevaOrden)
  },

  async actualizarEstadoOrden(ordenId, nuevoEstadoRaw, motivoCancelacion = null) {
    const nuevoEstado = normalizarEstadoOrden(nuevoEstadoRaw)
    if (!ESTADOS_ORDEN_VALIDOS.includes(nuevoEstado)) {
      throw new Error(`Estado de orden no válido: ${nuevoEstadoRaw}`)
    }

    const orden = ordenesDB.find((o) => String(o.id) === String(ordenId))
    if (!orden) {
      throw new Error(`No se encontró la orden ${ordenId}.`)
    }

    if (esEstadoTerminalOrden(orden.estado)) {
      throw new Error(`La orden está en estado terminal ${orden.estado} y no puede cambiar de estado.`)
    }

    if (nuevoEstado === 'CANCELADA' && !String(motivoCancelacion || '').trim()) {
      throw new Error('Debes indicar el motivo de cancelación.')
    }

    // Estado que finalmente se aplica. Con la API conectada lo tomamos de la
    // respuesta del backend; solo si no viene, usamos el solicitado.
    let estadoFinal = nuevoEstado

    if (tieneSesionApi() && esIdNumerico(ordenId)) {
      // El backend NO expone PATCH /ordenes/{id}/estado. Cancelar tiene su propio
      // endpoint; el resto solo admite moverse al estado CONTIGUO con /avanzar o
      // /retroceder (cada uno calcula el destino). No encadenamos varios pasos:
      // una petición intermedia fallida dejaría la orden en un estado inconsistente.
      try {
        let respuesta = null
        if (nuevoEstado === 'CANCELADA') {
          respuesta = await api.patch(`/ordenes/${ordenId}/cancelar`, {
            motivoCancelacion: String(motivoCancelacion).trim()
          })
        } else {
          const SECUENCIA = ['DIAGNOSTICO', 'PENDIENTE', 'EN_PROCESO', 'FINALIZADA', 'ENTREGADA']
          const desde = SECUENCIA.indexOf(normalizarEstadoOrden(orden.estado))
          const hasta = SECUENCIA.indexOf(nuevoEstado)
          if (desde === -1 || hasta === -1) {
            throw new Error(`No se puede transicionar de ${orden.estado} a ${nuevoEstado}.`)
          }
          if (Math.abs(hasta - desde) !== 1) {
            const contiguo = SECUENCIA[hasta > desde ? desde + 1 : desde - 1]
            throw new Error(
              `Solo se puede cambiar al estado contiguo. Desde ${orden.estado} mueve la orden paso a paso (siguiente: ${contiguo}).`
            )
          }
          const endpoint = hasta > desde ? 'avanzar' : 'retroceder'
          respuesta = await api.patch(`/ordenes/${ordenId}/${endpoint}`)
        }
        // Sincroniza con lo confirmado por el backend en lugar de asumir el destino.
        const estadoBackend = respuesta?.data?.estado
        if (estadoBackend) {
          estadoFinal = normalizarEstadoOrden(estadoBackend)
        }
      } catch (err) {
        throw new Error(extraerMensajeErrorApi(err, 'No se pudo actualizar el estado de la orden.'))
      }
    }

    orden.estado = estadoFinal
    orden.motivoCancelacion =
      estadoFinal === 'CANCELADA' ? String(motivoCancelacion).trim() : null
    orden.totalOrden = calcularTotalOrden(orden)

    return normalizarOrden(orden)
  },

  async actualizarGarantiaOrden(ordenId, garantiaPayload, marcarFinalizada = false) {
    const orden = ordenesDB.find((o) => String(o.id) === String(ordenId))
    const nuevoEstado = marcarFinalizada ? 'FINALIZADA' : null
    const garantiaClonada = clonar(garantiaPayload)

    if (!garantiaClonada.estadoGarantia) {
      garantiaClonada.estadoGarantia = garantiaClonada.certificada ? 'VIGENTE' : 'PENDIENTE'
    }

    if (orden) {
      orden.garantia = garantiaClonada
      if (nuevoEstado && ESTADOS_ORDEN_VALIDOS.includes(nuevoEstado)) {
        orden.estado = nuevoEstado
      }
      orden.totalOrden = calcularTotalOrden(orden)
    }

    return {
      ordenId,
      garantia: garantiaClonada,
      nuevoEstado,
      totalOrden: orden ? orden.totalOrden : 0
    }
  },

  async solicitarPiezaOrden(ordenId, { piezaId, cantidad, nota = '', cubiertoPorGarantia = false }) {
    const orden = ordenesDB.find((o) => String(o.id) === String(ordenId))
    if (!orden) {
      throw new Error(`No se encontró la orden ${ordenId}.`)
    }

    if (ESTADOS_ORDEN_BLOQUEADOS_PIEZAS.includes(orden.estado)) {
      throw new Error(
        `La orden está en estado ${orden.estado}; no se admiten nuevas solicitudes de piezas.`
      )
    }

    const cant = Number(cantidad)
    if (!Number.isInteger(cant) || cant < 1) {
      throw new Error('La cantidad debe ser un número entero mayor a 0.')
    }

    const repuesto = catalogoDB.find((r) => String(r.id) === String(piezaId))
    if (!repuesto) {
      throw new Error('Selecciona un repuesto válido del inventario.')
    }

    if (tieneSesionApi() && esIdNumerico(ordenId)) {
      try {
        await api.post(`/ordenes/${ordenId}/detalles`, {
          piezaId: Number(repuesto.id),
          cantidad: cant,
          cubiertoPorGarantia: Boolean(cubiertoPorGarantia)
        })
        await this.obtenerRepuestos()
        const sincronizado = await this.sincronizarDetallesTrasMutacion(ordenId)
        return {
          solicitudesPiezas: sincronizado.solicitudesPiezas,
          repuestos: clonar(catalogoDB),
          totalOrden: sincronizado.totalOrden
        }
      } catch (err) {
        throw new Error(extraerMensajeErrorApi(err, 'No se pudo solicitar la pieza.'))
      }
    }

    const nuevaSolicitud = {
      id: `SOL-${Date.now()}`,
      piezaId: repuesto.id,
      sku: repuesto.sku,
      repuesto: repuesto.nombre,
      cantidad: cant,
      precioUnitarioHistorico: Number(repuesto.precioVenta) || 0,
      nota: (nota || '').trim(),
      cubiertoPorGarantia: Boolean(cubiertoPorGarantia),
      estado: 'SOLICITADA',
      stockActual: repuesto.stock
    }

    orden.solicitudesPiezas = orden.solicitudesPiezas || []
    orden.solicitudesPiezas.push(nuevaSolicitud)
    orden.totalOrden = calcularTotalOrden(orden)

    return {
      solicitudesPiezas: clonar(orden.solicitudesPiezas),
      repuestos: clonar(catalogoDB),
      totalOrden: orden.totalOrden
    }
  },

  async gestionarSolicitudPieza(ordenId, solicitudId, { estado, cubiertoPorGarantia }) {
    const orden = ordenesDB.find((o) => String(o.id) === String(ordenId))
    if (!orden) {
      throw new Error(`No se encontró la orden ${ordenId}.`)
    }

    if (ESTADOS_ORDEN_BLOQUEADOS_PIEZAS.includes(orden.estado)) {
      throw new Error(
        `La orden está en estado ${orden.estado}; no se pueden aprobar ni rechazar piezas.`
      )
    }

    const solicitud = (orden.solicitudesPiezas || []).find((s) => String(s.id) === String(solicitudId))
    if (!solicitud) {
      throw new Error('No se encontró la solicitud de pieza indicada.')
    }

    if (solicitud.estado === 'REVERTIDA') {
      throw new Error('Una solicitud revertida no puede modificarse.')
    }

    if (estado === 'RECHAZADA' && solicitud.estado === 'APROBADA') {
      throw new Error('No se puede rechazar una pieza que ya fue aprobada.')
    }

    if (tieneSesionApi() && esIdNumerico(ordenId) && esIdNumerico(solicitudId)) {
      try {
        if (estado === 'APROBADA') {
          await api.patch(`/ordenes/${ordenId}/detalles/${solicitudId}/aprobar`)
        } else if (estado === 'RECHAZADA') {
          await api.patch(`/ordenes/${ordenId}/detalles/${solicitudId}/rechazar`)
        }
        await this.obtenerRepuestos()
        const sincronizado = await this.sincronizarDetallesTrasMutacion(ordenId)
        return {
          solicitudesPiezas: sincronizado.solicitudesPiezas,
          repuestos: clonar(catalogoDB),
          totalOrden: sincronizado.totalOrden
        }
      } catch (err) {
        throw new Error(extraerMensajeErrorApi(err, 'No se pudo actualizar la solicitud de pieza.'))
      }
    }

    const repuesto = catalogoDB.find((r) => String(r.id) === String(solicitud.piezaId))
    const cantidad = Number(solicitud.cantidad) || 0

    if (typeof cubiertoPorGarantia === 'boolean') {
      solicitud.cubiertoPorGarantia = cubiertoPorGarantia
    }

    if (estado === 'APROBADA' && solicitud.estado !== 'APROBADA') {
      if (repuesto) {
        if (repuesto.stock < cantidad) {
          throw new Error(
            `Stock insuficiente para "${repuesto.nombre}". Disponible: ${repuesto.stock} u., solicitado: ${cantidad} u.`
          )
        }
        repuesto.stock -= cantidad
      }
      solicitud.precioUnitarioHistorico = Number(
        solicitud.precioUnitarioHistorico ?? repuesto?.precioVenta ?? 0
      )
      solicitud.estado = 'APROBADA'
    } else if (estado === 'RECHAZADA' && solicitud.estado !== 'RECHAZADA') {
      solicitud.estado = 'RECHAZADA'
    }

    solicitud.stockActual = repuesto ? repuesto.stock : (solicitud.stockActual ?? 0)
    orden.totalOrden = calcularTotalOrden(orden)

    return {
      solicitudesPiezas: clonar(orden.solicitudesPiezas),
      repuestos: clonar(catalogoDB),
      totalOrden: orden.totalOrden
    }
  },

  async actualizarManoObraOrden(ordenId, costoManoObra) {
    const orden = ordenesDB.find((o) => String(o.id) === String(ordenId))
    if (!orden) {
      throw new Error(`No se encontró la orden ${ordenId}.`)
    }

    if (esEstadoTerminalOrden(orden.estado)) {
      throw new Error(`La orden está en estado terminal ${orden.estado}; no se puede modificar la mano de obra.`)
    }

    const valorManoObra = Number(costoManoObra)
    if (!Number.isFinite(valorManoObra) || valorManoObra < 0) {
      throw new Error('El costo de mano de obra debe ser un número válido mayor o igual a cero.')
    }

    if (tieneSesionApi() && esIdNumerico(ordenId)) {
      try {
        const { data } = await api.patch(`/ordenes/${ordenId}/mano-obra`, {
          costoManoObra: valorManoObra
        })
        orden.costoManoObra = Number(data?.costoManoObra ?? valorManoObra)
        orden.totalOrden =
          data?.totalOrden != null ? Number(data.totalOrden) : calcularTotalOrden(orden)
        return {
          ordenId,
          costoManoObra: orden.costoManoObra,
          totalOrden: orden.totalOrden
        }
      } catch (err) {
        throw new Error(extraerMensajeErrorApi(err, 'No se pudo actualizar la mano de obra.'))
      }
    }

    orden.costoManoObra = valorManoObra
    orden.totalOrden = calcularTotalOrden(orden)

    return {
      ordenId,
      costoManoObra: orden.costoManoObra,
      totalOrden: orden.totalOrden
    }
  },

  async registrarPagoOrden(ordenId, { metodoPago = 'EFECTIVO', monto, marcarEntregada = true } = {}) {
    const orden = ordenesDB.find((o) => String(o.id) === String(ordenId))
    if (!orden) {
      throw new Error(`No se encontró la orden ${ordenId}.`)
    }

    const totalCalculado = calcularTotalOrden(orden)
    const montoCobrado = Number(monto ?? totalCalculado)
    if (!Number.isFinite(montoCobrado) || montoCobrado < 0) {
      throw new Error('El monto del pago no es válido.')
    }

    const metodoNormalizado = String(metodoPago || 'EFECTIVO').trim().toUpperCase() || 'EFECTIVO'
    const registroPago = {
      id: `PAG-${Date.now()}`,
      metodoPago: metodoNormalizado,
      monto: montoCobrado,
      fecha: new Date().toISOString(),
      estado: 'PAGADO'
    }

    if (tieneSesionApi() && esIdNumerico(ordenId)) {
      try {
        const { data } = await api.post(`/ordenes/${ordenId}/pagos`, {
          metodoPago: metodoNormalizado,
          monto: montoCobrado,
          marcarEntregada
        })
        orden.pago = data?.pago || registroPago
        orden.estadoPago = data?.estadoPago || 'PAGADO'
        if (data?.estado || marcarEntregada) {
          orden.estado = normalizarEstadoOrden(data?.estado || 'ENTREGADA')
        }
        orden.totalOrden = typeof data?.totalOrden === 'number' ? data.totalOrden : totalCalculado
        return normalizarOrden(orden)
      } catch (err) {
        throw new Error(extraerMensajeErrorApi(err, 'No se pudo registrar el pago de la orden.'))
      }
    }

    orden.pago = registroPago
    orden.estadoPago = 'PAGADO'
    if (marcarEntregada) {
      orden.estado = 'ENTREGADA'
    }
    orden.totalOrden = totalCalculado
    return normalizarOrden(orden)
  }
}