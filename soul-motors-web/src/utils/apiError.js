// Extracción común del mensaje de error del backend.
//
// El formato estándar ApiError del backend usa la propiedad `mensaje`. Se da prioridad
// a ese campo y se cae, en orden, a `message`/`error` del cuerpo de la respuesta, al
// mensaje del propio error (red/axios o un Error ya envuelto por un servicio) y, por
// último, a un texto por defecto.
export function extraerMensajeError(err, fallback = 'Ocurrió un error inesperado.') {
  const data = err?.response?.data
  return (
    data?.mensaje ||
    data?.message ||
    data?.error ||
    err?.message ||
    fallback
  )
}
