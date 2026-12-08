import api from './api'

function extraerMensajeError(err, mensajePorDefecto) {
  const status = err?.response?.status
  const mensajeBackend =
    err?.response?.data?.message ||
    err?.response?.data?.error ||
    err?.message

  if (status === 500) {
    return mensajeBackend
      ? `Error 500 en el servidor de auditoría: ${mensajeBackend}`
      : 'Error interno (500) al consultar el servicio de auditoría.'
  }

  return mensajeBackend || mensajePorDefecto
}

export async function consultarAuditoria({
  usuarioId,
  tabla,
  accion,
  desde,
  hasta,
  page = 0,
  size = 20
} = {}) {
  const params = { page, size }
  if (usuarioId !== '' && usuarioId !== null && usuarioId !== undefined) {
    params.usuarioId = Number(usuarioId)
  }
  if (tabla) params.tabla = tabla
  if (accion) params.accion = accion
  if (desde) params.desde = desde
  if (hasta) params.hasta = hasta

  try {
    const { data } = await api.get('/auditoria', { params })

    if (data && Array.isArray(data.contenido)) {
      return {
        pagina: data,
        desdeApi: true
      }
    }

    if (Array.isArray(data)) {
      return {
        pagina: {
          contenido: data,
          pagina: page,
          tamanio: size,
          totalElementos: data.length,
          totalPaginas: 1
        },
        desdeApi: true
      }
    }

    throw new Error('La respuesta del servidor de auditoría no tiene el formato esperado.')
  } catch (err) {
    throw new Error(extraerMensajeError(err, 'No se pudo consultar la auditoría.'))
  }
}

export async function listarTablasAuditadas() {
  try {
    const { data } = await api.get('/auditoria/tablas')
    return Array.isArray(data) ? data : []
  } catch (err) {
    throw new Error(extraerMensajeError(err, 'No se pudieron cargar las tablas auditadas.'))
  }
}