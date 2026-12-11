import axios from 'axios'
import { cerrarSesionLocal } from '../utils/authRol'

const api = axios.create({
  baseURL:
    import.meta.env.VITE_API_BASE_URL ||
    import.meta.env.VITE_API_URL ||
    'http://localhost:8080/api',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json'
  }
})

api.interceptors.request.use(
  (config) => {
    const esLogin = typeof config.url === 'string' && config.url.includes('/auth/login')
    const token = localStorage.getItem('sm_token')
    if (token && !esLogin) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => Promise.reject(error)
)

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status
    const url = error?.config?.url || ''
    const esLogin = typeof url === 'string' && url.includes('/auth/login')

    if (status === 401 && !esLogin) {
      cerrarSesionLocal()
      if (window.location.pathname !== '/login') {
        window.location.assign('/login')
      }
    }
    return Promise.reject(error)
  }
)

export default api