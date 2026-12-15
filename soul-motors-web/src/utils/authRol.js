export const normalizarRol = (valorRol, correo = '') => {
  const r = String(valorRol || '').trim().toUpperCase()
  const mail = String(correo || '').trim().toLowerCase()

  if (r === 'ADMIN' || r === 'ADMINISTRADOR' || r === 'ROLE_ADMIN') {
    return 'ADMINISTRADOR'
  }
  if (r === 'GERENTE' || r === 'ROLE_GERENTE') {
    return 'GERENTE'
  }
  if (r === 'VENDEDOR' || r === 'ROLE_VENDEDOR') {
    return 'VENDEDOR'
  }
  if (r === 'MECANICO' || r === 'MECÁNICO' || r === 'ROLE_MECANICO') {
    return 'MECANICO'
  }

  if (!r && mail) {
    if (mail.includes('admin')) return 'ADMINISTRADOR'
    if (mail.includes('finanzas') || mail.includes('gerente')) return 'GERENTE'
    if (mail.includes('vendedor')) return 'VENDEDOR'
    if (mail.includes('mecanico')) return 'MECANICO'
  }

  return r
}

export const cerrarSesionLocal = () => {
  localStorage.removeItem('sm_token')
  localStorage.removeItem('sm_user')
  localStorage.removeItem('sm_role')
  localStorage.removeItem('sm_email')
}

export const guardarSesionAuth = (loginResponse = {}, fallbackCorreo = '') => {
  const payload = loginResponse?.data && typeof loginResponse.data === 'object'
    ? { ...loginResponse, ...loginResponse.data }
    : loginResponse
  const usuario = payload?.usuario || {}
  const correo = usuario.correo || usuario.username || payload?.correo || payload?.username || fallbackCorreo || ''
  const rol = normalizarRol(
    usuario.rol || usuario.role || payload?.rol || payload?.role,
    correo
  )
  const userObj = {
    id: usuario.id ?? payload?.id ?? null,
    nombre: usuario.nombre || payload?.nombre || '',
    correo,
    username: usuario.username || correo,
    rol,
    cargo: usuario.cargo || '',
    especialidad: usuario.especialidad || '',
    expiraEn: payload?.expiraEn || null
  }

  const token = payload?.token || payload?.accessToken || ''
  if (token) {
    localStorage.setItem('sm_token', token)
  } else {
    localStorage.removeItem('sm_token')
  }
  localStorage.setItem('sm_user', JSON.stringify(userObj))
  localStorage.setItem('sm_role', rol)
  localStorage.setItem('sm_email', correo)
  return userObj
}

export const guardarSesionLocal = (correo, rolExplicito = '') => {
  const existente = obtenerUsuarioActual()
  const rol = normalizarRol(rolExplicito || existente?.rol, correo)
  const userObj = {
    ...(existente || {}),
    correo,
    rol
  }
  localStorage.setItem('sm_user', JSON.stringify(userObj))
  localStorage.setItem('sm_role', rol)
  localStorage.setItem('sm_email', correo)
  return userObj
}

export const obtenerUsuarioActual = () => {
  try {
    const rawUser = localStorage.getItem('sm_user')
    if (rawUser) {
      const parsed = JSON.parse(rawUser)
      if (parsed && typeof parsed === 'object') {
        const rol = normalizarRol(parsed?.rol || parsed?.role, parsed?.correo || parsed?.email)
        return { ...parsed, rol }
      }
    }
  } catch {
    localStorage.removeItem('sm_user')
  }
  return null
}

export const obtenerRolActual = () => {
  try {
    const user = obtenerUsuarioActual()
    if (user?.rol) return user.rol
    const rolDirecto = localStorage.getItem('sm_role')
    const correoDirecto = localStorage.getItem('sm_email')
    return normalizarRol(rolDirecto, correoDirecto)
  } catch {
    return ''
  }
}

export const obtenerRutaPorRol = (rol) => {
  switch (normalizarRol(rol)) {
    case 'ADMINISTRADOR':
      return '/admin'
    case 'GERENTE':
      return '/gerente'
    case 'VENDEDOR':
      return '/vendedor'
    case 'MECANICO':
      return '/mecanico'
    default:
      return '/gerente'
  }
}