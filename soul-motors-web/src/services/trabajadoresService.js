import api from './api'

const RUTAS_TRABAJADORES = ['/trabajadores']

function inferirRolEnum(cargoORol) {
  const texto = String(cargoORol || '').toUpperCase()
  if (texto.includes('ADMIN')) return 'ADMINISTRADOR'
  if (texto.includes('GEREN')) return 'GERENTE'
  if (texto.includes('VEND') || texto.includes('ASESOR') || texto.includes('CAJA')) {
    return 'VENDEDOR'
  }
  return 'MECANICO'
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

  if (status === 403) {
    return 'No tienes permisos para consultar o gestionar trabajadores.'
  }
  if (detalleCampos) {
    return `${msgBackend || 'Datos inválidos'}: ${detalleCampos}`
  }
  if (status === 500) {
    return msgBackend
      ? `Error interno del servidor (500): ${msgBackend}`
      : 'Error interno del servidor (500) al procesar trabajadores.'
  }
  return msgBackend || porDefecto
}

function normalizarLista(data) {
  if (Array.isArray(data)) return data
  if (Array.isArray(data?.contenido)) return data.contenido
  if (Array.isArray(data?.content)) return data.content
  if (Array.isArray(data?.trabajadores)) return data.trabajadores
  if (Array.isArray(data?.data)) return data.data
  return []
}

export function normalizarTrabajador(raw, index = 0) {
  const activo = typeof raw?.activo === 'boolean' ? raw.activo : true
  const horasRaw = Number(raw?.horasLaboralesSem ?? raw?.horas ?? 48)

  return {
    id: raw?.id ?? `trab-${index + 1}`,
    name: raw?.nombre || raw?.username || `Trabajador #${index + 1}`,
    role: raw?.cargo || raw?.rol || 'MECANICO',
    rolEnum: raw?.rol || 'MECANICO',
    correo: raw?.correo || '',
    username: raw?.username || '',
    especialidad: raw?.especialidad || raw?.cargo || 'Taller General',
    cedula: String(raw?.cedula || ''),
    horas: Number.isFinite(horasRaw) && horasRaw > 0 ? horasRaw : 48,
    telefono: String(raw?.telefono || ''),
    ingreso: raw?.creadoAt || raw?.fechaIngreso || '',
    ordenesActivas: 0,
    activo,
    estado: activo ? 'ACTIVO' : 'INACTIVO',
    raw
  }
}

export async function listarTrabajadores() {
  try {
    const { data } = await api.get('/trabajadores')
    const base = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarLista(base).map(normalizarTrabajador)
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo cargar la nómina de trabajadores.'))
  }
}

export async function contratarTrabajador(worker) {
  const nombreLimpio = String(worker.name || '').trim()
  const cedulaLimpia = String(worker.cedula || '').trim()
  const cargoLimpio = String(worker.role || '').trim()
  const rolEnum = inferirRolEnum(worker.rolEnum || worker.role)
  const slugBase =
    nombreLimpio
      .toLowerCase()
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/[^a-z0-9]+/g, '.')
      .replace(/^\.|\.$/g, '') || 'trabajador'

  const payload = {
    nombre: nombreLimpio,
    correo: worker.correo?.trim() || `${slugBase}.${cedulaLimpia.slice(-4)}@soulmotors.co`,
    username: worker.username?.trim() || `${slugBase.replace(/\./g, '_')}_${cedulaLimpia.slice(-4)}`,
    password: worker.password?.trim() || `Sm@${cedulaLimpia.slice(-6) || '2026'}!`,
    rol: rolEnum,
    cedula: cedulaLimpia,
    telefono: String(worker.telefono || '').trim(),
    horasLaboralesSem: Number(worker.horas),
    cargo: cargoLimpio,
    especialidad: worker.especialidad?.trim() || cargoLimpio,
    activo: true
  }

  try {
    const { data } = await api.post('/trabajadores', payload)
    const item = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarTrabajador(item || payload)
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo registrar el trabajador en el servidor.'))
  }
}

export async function actualizarTrabajador(id, worker) {
  const nombreLimpio = String(worker.name || '').trim()
  const cargoLimpio = String(worker.role || '').trim()
  const rolEnum = inferirRolEnum(worker.rolEnum || worker.role)
  const cedulaLimpia = String(
    worker.cedula ?? worker.raw?.cedula ?? ''
  ).trim()
  const correoLimpio = String(
    worker.correo ?? worker.raw?.correo ?? ''
  ).trim()

  const payload = {
    nombre: nombreLimpio,
    correo: correoLimpio,
    cedula: cedulaLimpia,
    rol: rolEnum,
    telefono: String(worker.telefono || '').trim(),
    horasLaboralesSem: Number(worker.horas),
    cargo: cargoLimpio,
    especialidad: worker.especialidad?.trim() || cargoLimpio,
    activo: worker.activo ?? true
  }

  try {
    const { data } = await api.put(`/trabajadores/${id}`, payload)
    const item = data?.data && typeof data.data === 'object' ? data.data : data
    return normalizarTrabajador(item || { ...worker, ...payload, id })
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo actualizar el trabajador en el servidor.'))
  }
}

export async function desvincularTrabajador(id, motivo = '') {
  try {
    await api.patch(`/trabajadores/${id}/desvincular`, { motivo })
    return true
  } catch (err) {
    throw new Error(extraerError(err, 'No se pudo desvincular el trabajador en el servidor.'))
  }
}