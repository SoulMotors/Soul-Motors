import api from './api'

const extraerMensajeErrorApi = (err, fallback) => {
  const data = err?.response?.data
  return data?.mensaje || data?.message || data?.error || err?.message || fallback
}

export const motosService = {
  // GET /motos?placa=ABC — búsqueda parcial por placa. Devuelve el arreglo de motos
  // (el backend responde Pagina<MotoDto>: { contenido, pagina, ... }).
  async buscarPorPlaca(placa, { size = 10 } = {}) {
    try {
      const { data } = await api.get('/motos', { params: { placa, page: 0, size } })
      const payload = data?.data && typeof data.data === 'object' ? data.data : data
      if (Array.isArray(payload)) return payload
      return Array.isArray(payload?.contenido) ? payload.contenido : []
    } catch (err) {
      throw new Error(extraerMensajeErrorApi(err, 'No se pudo buscar la moto por placa.'))
    }
  }
}

export default motosService
