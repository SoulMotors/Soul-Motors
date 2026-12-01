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
    <InventoryPanel :products="products" />
  </AppShell>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ClipboardList, LayoutDashboard, Package, Users } from 'lucide-vue-next'
import AppShell from '../components/AppShell.vue'
import InventoryPanel from '../components/InventoryPanel.vue'
import { getProducts } from '../data/productos'
import { obtenerRolActual } from '../utils/authRol'

defineProps({ isDarkMode: Boolean })
defineEmits(['change-view', 'toggle-theme'])

const products = ref(getProducts())
const route = useRoute()
const rolActual = ref(obtenerRolActual())
const refrescarRol = () => {
  rolActual.value = obtenerRolActual()
}
watch(() => route.fullPath, refrescarRol, { immediate: true })
const esAdmin = computed(() => rolActual.value === 'ADMINISTRADOR')

const navItems = computed(() => [
  { key: 'ordenes', label: 'Órdenes', icon: ClipboardList },
  esAdmin.value
    ? { key: 'admin', label: 'Finanzas', icon: LayoutDashboard }
    : { key: 'gerente', label: 'Gerencia', icon: LayoutDashboard },
  { key: 'inventario', label: 'Inventario', icon: Package },
  { key: 'trabajadores', label: 'Trabajadores', icon: Users }
])
</script>