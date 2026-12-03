import DashboardBiView from '../views/DashboardBiView.vue'
import MisTareasView from '../views/MisTareasView.vue'
import AuditoriaView from '../views/AuditoriaView.vue'
import ProveedoresView from '../views/ProveedoresView.vue'
import { createRouter, createWebHistory } from 'vue-router'
import LoginView from '../views/LoginView.vue'
import AdminView from '../views/AdminView.vue'
import GerenteView from '../views/GerenteView.vue'
import InventarioView from '../views/InventarioView.vue'
import MecanicoView from '../views/MecanicoView.vue'
import TrabajadoresView from '../views/TrabajadoresView.vue'
import VendedorView from '../views/VendedorView.vue'
import OrdenesView from '../views/OrdenesView.vue'
import { obtenerRolActual } from '../utils/authRol'

const routes = [
  { path: '/dashboard-bi', component: DashboardBiView, meta: { roles: ['ADMINISTRADOR', 'GERENTE'] } },
  { path: '/mis-tareas', component: MisTareasView, meta: { roles: ['ADMINISTRADOR', 'MECANICO'] } },
  { path: '/proveedores', component: ProveedoresView, meta: { roles: ['ADMINISTRADOR', 'GERENTE'] } },
  { path: '/', redirect: '/login' },
  { path: '/login', component: LoginView, meta: { public: true } },
  { path: '/admin', component: AdminView, meta: { roles: ['ADMINISTRADOR'] } },
  { path: '/auditoria', component: AuditoriaView, meta: { roles: ['ADMINISTRADOR'] } },
  { path: '/finanzas', redirect: '/admin', meta: { roles: ['ADMINISTRADOR'] } },
  { path: '/gerente', component: GerenteView, meta: { roles: ['GERENTE'] } },
  { path: '/vendedor', component: VendedorView, meta: { roles: ['VENDEDOR', 'ADMINISTRADOR'] } },
  { path: '/mecanico', component: MecanicoView, meta: { roles: ['MECANICO', 'ADMINISTRADOR'] } },
  { path: '/ordenes', component: OrdenesView, meta: { roles: ['ADMINISTRADOR', 'GERENTE'] } },
  { path: '/inventario', component: InventarioView, meta: { roles: ['ADMINISTRADOR', 'GERENTE'] } },
  { path: '/trabajadores', component: TrabajadoresView, meta: { roles: ['ADMINISTRADOR', 'GERENTE'] } },
  { path: '/:pathMatch(.*)*', redirect: '/login' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

const rutaPorRol = {
  ADMINISTRADOR: '/admin',
  GERENTE: '/gerente',
  VENDEDOR: '/vendedor',
  MECANICO: '/mecanico'
}

router.beforeEach((to) => {
  if (to.meta?.public) return true

  const rolActual = obtenerRolActual()
  const rolesPermitidos = to.meta?.roles

  if (!rolesPermitidos || rolesPermitidos.length === 0) return true
  if (!rolActual) return '/login'
  if (!rolesPermitidos.includes(rolActual)) {
    const destino = rutaPorRol[rolActual] || '/login'
    return to.path === destino ? '/login' : destino
  }

  if (rolActual === 'ADMINISTRADOR' && (to.path === '/trabajadores' || to.path === '/inventario')) {
    const seccion = to.path.replace('/', '')
    return { path: '/admin', query: { seccion } }
  }
  return true
})

export default router
