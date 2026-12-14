<template>
  <div :class="['dashboard-layout', isDarkMode ? 'dark-theme' : 'light-theme']">
    <aside :class="['sidebar', { collapsed }]">
      <div class="sidebar-top">
        <div class="sidebar-logo">
          <BrandLogo :isDarkMode="isDarkMode" :height="collapsed ? 40 : 88" />
        </div>
        <nav class="sidebar-nav">
          <button
            v-for="item in resolvedNavItems"
            :key="item.key"
            type="button"
            :class="[
              'nav-item',
              {
                active: item.key === activeKey,
                'finanzas-alt': item.key === 'finanzas' && finanzasAlterno
              }
            ]"
            :title="item.label"
            @click="onNavClick(item.key)"
          >
            <component :is="item.icon" :size="18" class="nav-icon" />
            <span v-if="!collapsed" class="nav-text">{{ item.label }}</span>
          </button>
        </nav>
      </div>

      <div class="sidebar-footer">
        <button type="button" class="btn-signout" title="Salir" @click="onLogoutClick">
          <LogOut :size="16" />
          <span v-if="!collapsed">Salir</span>
        </button>
      </div>
    </aside>

    <main class="main-content">
      <header class="top-header">
        <div class="header-left-group">
          <button type="button" class="btn-toggle-sidebar" @click="toggle" aria-label="Alternar menú lateral">
            <Menu :size="18" />
          </button>
          <div class="header-title">
            <h1>{{ title }}</h1>
            <p>{{ subtitle }}</p>
          </div>
        </div>

        <div class="header-actions-right">
          <slot name="header-extra" />
          <div class="top-widget-bar">
            <div class="time-box">
              <Clock :size="16" />
              <span class="current-time">{{ currentTime }}</span>
            </div>
          </div>
          <button type="button" class="theme-toggle-btn" @click="$emit('toggle-theme')">
            <Sun v-if="isDarkMode" :size="16" />
            <Moon v-else :size="16" />
            <span>{{ isDarkMode ? 'Claro' : 'Oscuro' }}</span>
          </button>
        </div>
      </header>

      <slot />
    </main>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import {
  Menu,
  Clock,
  LogOut,
  Sun,
  Moon,
  ClipboardList,
  DollarSign,
  Package,
  Users,
  LayoutDashboard
} from 'lucide-vue-next'
import BrandLogo from './BrandLogo.vue'
import { normalizarRol, obtenerRolActual } from '../utils/authRol'

const props = defineProps({
  isDarkMode: Boolean,
  navItems: { type: Array, default: () => [] },
  activeKey: { type: String, default: '' },
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  finanzasAlterno: { type: Boolean, default: false }
})
const emit = defineEmits(['navigate', 'toggle-theme', 'logout', 'toggle-finanzas'])

const router = useRouter()

const defaultNavItems = [
  { key: 'ordenes', label: 'Órdenes', icon: ClipboardList },
  { key: 'finanzas', label: 'Finanzas', icon: DollarSign },
  { key: 'inventario', label: 'Inventario', icon: Package },
  { key: 'trabajadores', label: 'Trabajadores', icon: Users },
  { key: 'auditoria', label: 'Auditoría', icon: LayoutDashboard },
  { key: 'dashboard-bi', label: 'Dashboard BI', icon: LayoutDashboard },
  { key: 'proveedores', label: 'Proveedores', icon: Package }
]

const resolvedNavItems = computed(() => {
  const rol = normalizarRol(obtenerRolActual())
  const baseItems =
    Array.isArray(props.navItems) && props.navItems.length
      ? props.navItems.filter((item) => item && item.key)
      : defaultNavItems

  if (rol === 'VENDEDOR') {
    return baseItems.filter((item) => item.key !== 'ordenes')
  }
  return baseItems
})

const routesByKey = {
  ordenes: '/ordenes',
  finanzas: '/gerente',
  gerente: '/gerente',
  admin: '/admin',
  auditoria: '/auditoria',
  'dashboard-bi': '/dashboard-bi',
  proveedores: '/proveedores',
  inventario: '/inventario',
  trabajadores: '/trabajadores',
  // BUG-10: Clientes y Credenciales viven como secciones de /admin. Al mapearlas aquí,
  // el sidebar del Administrador las abre desde CUALQUIER módulo y la sección queda
  // reflejada en la URL (?seccion=), de modo que persiste tras recargar con F5.
  clientes: '/admin?seccion=clientes',
  credenciales: '/admin?seccion=credenciales',
  'mis-tareas': '/mis-tareas',
  vendedor: '/vendedor',
  mecanico: '/mecanico'
}

const onNavClick = (key) => {
  const rol = normalizarRol(obtenerRolActual())
  if (key === 'finanzas' && rol === 'ADMINISTRADOR') {
    emit('navigate', key)
    emit('toggle-finanzas')
    if (router && router.currentRoute.value.path !== '/admin') {
      router.push({ path: '/admin', query: { seccion: 'finanzas' } }).catch(() => {})
    }
    return
  }
  emit('navigate', key)
  const target = routesByKey[key]
  if (target && router && router.currentRoute.value.fullPath !== target) {
    router.push(target).catch(() => {})
  }
}

const onLogoutClick = () => {
  emit('logout')
  if (router && router.currentRoute.value.path !== '/login') {
    router.push('/login').catch(() => {})
  }
}

const collapsed = ref(localStorage.getItem('soul_sidebar_collapsed') === 'true')
const toggle = () => {
  collapsed.value = !collapsed.value
  localStorage.setItem('soul_sidebar_collapsed', collapsed.value)
}

const currentTime = ref('')
let timer = null
const tick = () => {
  currentTime.value = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
}
onMounted(() => {
  tick()
  timer = setInterval(tick, 1000)
})
onUnmounted(() => clearInterval(timer))
</script>

<style scoped>
.dashboard-layout {
  display: flex;
  height: 100vh;
  overflow: hidden;
  background-color: var(--bg-canvas);
  color: var(--text-primary);
  font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif;
}

.sidebar {
  position: relative;
  z-index: 10;
  width: 240px;
  height: 100%;
  flex-shrink: 0;
  background-color: var(--bg-sidebar);
  border-right: 1px solid var(--border-color);
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding-bottom: 20px;
  overflow-y: auto;
  transition: width 0.2s ease;
}

.sidebar.collapsed {
  width: 76px;
}

.sidebar-logo {
  padding: 22px 12px;
  display: flex;
  justify-content: center;
  align-items: center;
  border-bottom: 1px solid var(--border-color);
  flex-shrink: 0;
}

.sidebar-nav {
  padding: 16px 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.nav-item {
  position: relative;
  z-index: 2;
  background: transparent;
  border: 1px solid transparent;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  color: var(--text-secondary);
  border-radius: 12px;
  font-size: 14px;
  line-height: 1.2;
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease, border-color 0.15s ease;
  width: 100%;
  text-align: left;
  white-space: nowrap;
  overflow: hidden;
  flex-shrink: 0;
  user-select: none;
}

.nav-item:hover,
.nav-item.active {
  background-color: rgba(230, 126, 34, 0.16);
  color: #E67E22;
  border-color: rgba(230, 126, 34, 0.45);
}

.nav-item.finanzas-alt,
.nav-item.finanzas-alt.active {
  background-color: rgba(46, 204, 113, 0.18);
  color: #2ECC71;
  border-color: rgba(46, 204, 113, 0.5);
}

.nav-item svg {
  flex-shrink: 0;
}

.sidebar-footer {
  padding: 0 12px;
  flex-shrink: 0;
}

.btn-signout {
  position: relative;
  z-index: 2;
  width: 100%;
  background-color: rgba(231, 76, 60, 0.1);
  color: #E74C3C;
  border: 1px solid #E74C3C;
  padding: 10px;
  border-radius: 12px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  white-space: nowrap;
  overflow: hidden;
  transition: background-color 0.15s ease;
}

.btn-signout:hover {
  background-color: rgba(231, 76, 60, 0.2);
}

.main-content {
  position: relative;
  z-index: 1;
  flex: 1;
  min-width: 0;
  height: 100%;
  padding: 30px;
  display: flex;
  flex-direction: column;
  gap: 24px;
  overflow-y: auto;
}

.top-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background-color: var(--bg-card);
  padding: 16px 24px;
  border-radius: 16px;
  border: 1px solid var(--border-color);
  gap: 16px;
  flex-shrink: 0;
}

.header-left-group {
  display: flex;
  align-items: center;
  gap: 16px;
}

.btn-toggle-sidebar {
  background: var(--bg-input, var(--input-bg));
  border: 1px solid var(--border-color);
  color: var(--text-primary);
  width: 38px;
  height: 38px;
  border-radius: 10px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  transition: border-color 0.15s ease, color 0.15s ease;
}

.btn-toggle-sidebar:hover {
  border-color: #E67E22;
  color: #E67E22;
}

.header-title h1 {
  font-size: 18px;
  font-weight: 600;
  margin: 0;
}

.header-title p {
  font-size: 12px;
  color: var(--text-secondary);
  margin: 2px 0 0 0;
}

.header-actions-right {
  display: flex;
  align-items: center;
  gap: 15px;
}

.top-widget-bar {
  display: flex;
  align-items: center;
  background-color: var(--bg-input, var(--input-bg));
  border: 1px solid var(--border-color);
  padding: 6px 16px;
  border-radius: 12px;
}

.time-box {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  font-weight: 700;
  color: #E67E22;
}

.theme-toggle-btn {
  background-color: rgba(230, 126, 34, 0.1);
  color: #E67E22;
  border: 1px solid #E67E22;
  padding: 8px 14px;
  border-radius: 12px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 8px;
  white-space: nowrap;
  transition: background-color 0.15s ease;
}

.theme-toggle-btn:hover {
  background-color: rgba(230, 126, 34, 0.2);
}
</style>