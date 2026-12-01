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
  localStorage.removeItem('sm_user')
  localStorage.removeItem('sm_role')
  localStorage.removeItem('sm_email')
}

export const guardarSesionLocal = (correo, rolExplicito = '') => {
  const rol = normalizarRol(rolExplicito, correo)
  const userObj = { correo, rol }
  localStorage.setItem('sm_user', JSON.stringify(userObj))
  localStorage.setItem('sm_role', rol)
  localStorage.setItem('sm_email', correo)
  return userObj
}

export const obtenerRolActual = () => {
  try {
    const rawUser = localStorage.getItem('sm_user')
    if (rawUser) {
      const parsed = JSON.parse(rawUser)
      const rol = normalizarRol(parsed?.rol || parsed?.role, parsed?.correo || parsed?.email)
      if (rol) return rol
    }
    const rolDirecto = localStorage.getItem('sm_role')
    const correoDirecto = localStorage.getItem('sm_email')
    return normalizarRol(rolDirecto, correoDirecto)
  } catch {
    return ''
  }
}