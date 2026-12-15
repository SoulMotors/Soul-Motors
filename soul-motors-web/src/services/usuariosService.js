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
  if (status === 403) return 'No tienes permisos para realizar esta operación.'
  if (status === 409) return msgBackend || 'El correo ya está registrado.'
  if (detalleCampos) return `${msgBackend || 'Datos inválidos'}: ${detalleCampos}`
  return msgBackend || porDefecto
}

function extraerLista(data) {
  const base = data?.data && typeof data.data === 'object' ? data.data : data
  if (Array.isArray(base)) return base
  if (Array.isArray(base?.content)) return base.content
  if (Array.isArray(base?.contenido)) return base.contenido
  if (Array.isArray(base?.usuarios)) return base.usuarios
  return []
}

export function normalizarUsuario(raw) {
  const f = raw || {}
  return {
    id: f.id ?? f.usuarioId ?? f.idUsuario ?? null,
    nombre: String(f.nombre || f.name || f.nombreCompleto || '').trim(),
    correo: String(f.correo || f.email || f.username || '').trim(),
    telefono: String(f.telefono || f.phone || f.celular || '').trim(),
    rol: String(f.rol || f.role || f.tipoUsuario || f.cargo || '').trim().toUpperCase(),
    raw: f
  }
}

/**
 * Lista usuarios del sistema vía GET /usuarios. Propaga el error si falla
 * (el panel debe mostrarlo y permitir reintentar, no una lista vacía engañosa).
 * Descarta registros sin id real: editar credenciales usa el id, y un id
 * artificial o de otra tabla (/trabajadores) podría modificar a otro usuario.
 */
export async function listarUsuarios() {
  const { data } = await api.get('/usuarios')
  return extraerLista(data).map(normalizarUsuario).filter((u) => u.id != null)
}

/**
 * Actualiza credenciales e información personal de un usuario (solo ADMINISTRADOR).
 * Endpoint esperado en backend: PUT /usuarios/{id}/credenciales
 * La contraseña solo se envía si se proporciona una nueva (se re-hashea con BCrypt en backend).
 */
export async function actualizarCredenciales(id, payload) {
  const body = {
    correo: String(payload?.correo || '').trim(),
    nombre: String(payload?.nombre || '').trim(),
    telefono: String(payload?.telefono || '').trim()
  }
  if (payload?.password) body.password = payload.password
  try {
    const { data } = await api.put(`/usuarios/${id}/credenciales`, body)
    return data
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudieron actualizar las credenciales.'))
  }
}
