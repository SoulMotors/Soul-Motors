<template>
  <AppShell
    :isDarkMode="isDarkMode"
    :navItems="navItems"
    activeKey="inventario"
    title="Control de Inventario"
    subtitle="Monitoreo de repuestos, stock crítico y métricas de bodega"
    @navigate="$emit('change-view', $event)"
    @toggle-theme="$emit('toggle-theme')"
    @logout="$emit('change-view', 'login')"
  >
    <p v-if="cargandoInventario" class="estado-api">Cargando inventario desde el servidor...</p>
    <p v-else-if="errorInventario" class="estado-api estado-error">{{ errorInventario }}</p>
    <InventoryPanel :products="products" />
  </AppShell>
</template>

<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ClipboardList, LayoutDashboard, Package, Users } from 'lucide-vue-next'
import AppShell from '../components/AppShell.vue'
import InventoryPanel from '../components/InventoryPanel.vue'
import { listarInventario } from '../services/inventarioService'
import { normalizarRol, obtenerRolActual } from '../utils/authRol'

defineProps({ isDarkMode: Boolean })
defineEmits(['change-view', 'toggle-theme'])

const products = ref([])
const cargandoInventario = ref(false)
const errorInventario = ref('')

const cargarInventario = async () => {
  cargandoInventario.value = true
  errorInventario.value = ''
  try {
    products.value = await listarInventario()
  } catch (err) {
    products.value = []
    errorInventario.value = err?.message || 'No se pudo consultar el inventario.'
  } finally {
    cargandoInventario.value = false
  }
}

onMounted(cargarInventario)

const route = useRoute()
const rolActual = ref(normalizarRol(obtenerRolActual()))
const refrescarRol = () => {
  rolActual.value = normalizarRol(obtenerRolActual())
}
watch(() => route.fullPath, refrescarRol, { immediate: true })
const esAdmin = computed(() => rolActual.value === 'ADMINISTRADOR')
const esGerente = computed(() => rolActual.value === 'GERENTE')

const navItems = computed(() => {
  const base = [
    { key: 'ordenes', label: 'Órdenes', icon: ClipboardList },
    esAdmin.value
      ? { key: 'finanzas', label: 'Finanzas', icon: LayoutDashboard }
      : { key: 'gerente', label: 'Gerencia', icon: LayoutDashboard },
    { key: 'inventario', label: 'Inventario', icon: Package },
    { key: 'trabajadores', label: 'Trabajadores', icon: Users }
  ]

  if (esAdmin.value || esGerente.value) {
    base.push(
      { key: 'auditoria', label: 'Auditoría', icon: LayoutDashboard },
      { key: 'dashboard-bi', label: 'Dashboard BI', icon: LayoutDashboard },
      { key: 'proveedores', label: 'Proveedores', icon: Package }
    )
  }

  return base
})
</script>

<style scoped>
.estado-api {
  margin: 0 0 14px 0;
  font-size: 13px;
  color: var(--text-secondary);
}
.estado-error {
  color: #E74C3C;
}
</style>