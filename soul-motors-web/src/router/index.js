import { createRouter, createWebHistory } from 'vue-router'
import DashboardBiView from '../views/DashboardBiView.vue'
import MisTareasView from '../views/MisTareasView.vue'
import AuditoriaView from '../views/AuditoriaView.vue'
import ProveedoresView from '../views/ProveedoresView.vue'
import LoginView from '../views/LoginView.vue'
import AdminView from '../views/AdminView.vue'
import GerenteView from '../views/GerenteView.vue'
import InventarioView from '../views/InventarioView.vue'
import MecanicoView from '../views/MecanicoView.vue'
import TrabajadoresView from '../views/TrabajadoresView.vue'
import VendedorView from '../views/VendedorView.vue'
import OrdenesView from '../views/OrdenesView.vue'
import { normalizarRol, obtenerRolActual, obtenerRutaPorRol } from '../utils/authRol'

const routes = [
  { path: '/', redirect: '/login' },
  { path: '/login', component: LoginView, meta: { public: true } },
  { path: '/admin', component: AdminView, meta: { roles: ['ADMINISTRADOR'] } },
  { path: '/gerente', component: GerenteView, meta: { roles: ['GERENTE', 'ADMINISTRADOR'] } },
  {
    path: '/finanzas',
    redirect: (to) => {
      const rol = normalizarRol(obtenerRolActual())
      return rol === 'ADMINISTRADOR'
        ? { path: '/admin', query: { ...to.query, seccion: 'finanzas' } }
        : { path: '/gerente', query: to.query }
    },
    meta: { roles: ['ADMINISTRADOR', 'GERENTE'] }
  },
  { path: '/ordenes', component: OrdenesView, meta: { roles: ['ADMINISTRADOR', 'GERENTE'] } },
  { path: '/inventario', component: InventarioView, meta: { roles: ['ADMINISTRADOR', 'GERENTE'] } },
  { path: '/trabajadores', component: TrabajadoresView, meta: { roles: ['ADMINISTRADOR', 'GERENTE'] } },
  { path: '/auditoria', component: AuditoriaView, meta: { roles: ['ADMINISTRADOR', 'GERENTE'] } },
  { path: '/proveedores', component: ProveedoresView, meta: { roles: ['ADMINISTRADOR', 'GERENTE'] } },
  { path: '/dashboard-bi', component: DashboardBiView, meta: { roles: ['ADMINISTRADOR', 'GERENTE'] } },
  { path: '/mis-tareas', component: MisTareasView, meta: { roles: ['ADMINISTRADOR', 'MECANICO'] } },
  { path: '/vendedor', component: VendedorView, meta: { roles: ['VENDEDOR', 'ADMINISTRADOR'] } },
  { path: '/mecanico', component: MecanicoView, meta: { roles: ['MECANICO', 'ADMINISTRADOR'] } },
  {
    // Ruta desconocida: si hay sesión se envía al panel del rol (consistente con el
    // bloqueo de rutas restringidas); sin sesión, al login.
    path: '/:pathMatch(.*)*',
    redirect: () => {
      const rol = normalizarRol(obtenerRolActual())
      return rol ? (obtenerRutaPorRol(rol) || '/login') : '/login'
    }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach((to) => {
  if (to.meta?.public) return true

  const rolActual = normalizarRol(obtenerRolActual())
  const rolesPermitidos = to.meta?.roles

  if (!rolesPermitidos || rolesPermitidos.length === 0) return true
  if (!rolActual) {
    return to.path === '/login' ? true : '/login'
  }

  if (!rolesPermitidos.includes(rolActual)) {
    const destino = obtenerRutaPorRol(rolActual) || '/login'
    if (destino !== to.path) return destino
  }

  return true
})

export default router
