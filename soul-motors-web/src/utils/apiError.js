export function extraerMensajeError(err, fallback = 'Ocurrió un error inesperado.') {
  const data = err?.response?.data
  return ( data?.mensaje || data?.message || data?.error || err?.message || fallback )
}
