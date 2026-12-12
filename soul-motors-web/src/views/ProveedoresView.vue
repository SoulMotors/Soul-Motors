<template>
  <AppShell
    :isDarkMode="isDarkMode"
    :navItems="navItems"
    activeKey="proveedores"
    title="Pedidos a Proveedores"
    subtitle="Controla el estado de pedidos, registra incumplimientos y reasigna proveedores alternativos"
    @navigate="handleNavigate"
    @toggle-theme="$emit('toggle-theme')"
    @logout="handleLogout"
  >
    <div class="proveedores-page">
      <header class="page-header">
        <div>
          <h2>Trazabilidad y Reasignación</h2>
          <p class="subtitle">
            Revisa estados de entrega, registra incumplimientos y reasigna proveedores alternativos
            por prioridad, costo o tiempo de entrega.
          </p>
        </div>
        <div class="header-actions">
          <span class="badge-fuente" :class="{ online: conectadoApi }">
            {{ conectadoApi ? 'API /pedidos-proveedor conectada' : 'Modo respaldo local' }}
          </span>
          <button type="button" class="btn-secundario" @click="cargarPedidos" :disabled="cargando">
            {{ cargando ? 'Actualizando...' : 'Actualizar' }}
          </button>
          <button
            v-if="!conectadoApi"
            type="button"
            class="btn-ghost"
            @click="resetearDatosRespaldo"
            :disabled="cargando"
          >
            Restablecer demo
          </button>
        </div>
      </header>

      <section class="kpis-grid" aria-label="Resumen de pedidos por estado">
        <div class="kpi-card">
          <span class="kpi-label">Total pedidos</span>
          <strong class="kpi-valor">{{ pedidos.length }}</strong>
        </div>
        <div class="kpi-card warn">
          <span class="kpi-label">Incumplidos</span>
          <strong class="kpi-valor">{{ conteoEstados.INCUMPLIDO }}</strong>
        </div>
        <div class="kpi-card info">
          <span class="kpi-label">Reasignados</span>
          <strong class="kpi-valor">{{ conteoEstados.REASIGNADO }}</strong>
        </div>
        <div class="kpi-card ok">
          <span class="kpi-label">Recibidos</span>
          <strong class="kpi-valor">{{ conteoEstados.RECIBIDO }}</strong>
        </div>
      </section>

      <section class="filtros-bar">
        <div class="filtro-grupo">
          <label for="filtro-estado">Estado:</label>
          <select id="filtro-estado" v-model="filtroEstado" :disabled="cargando" @change="onCambioFiltroEstado">
            <option value="">Todos los estados</option>
            <option v-for="estado in estadosDisponibles" :key="estado" :value="estado">
              {{ formatearEstado(estado) }}
            </option>
          </select>
        </div>

        <div class="filtro-grupo busqueda">
          <label for="filtro-texto">Buscar:</label>
          <input
            id="filtro-texto"
            v-model.trim="textoBusqueda"
            type="text"
            placeholder="ID, proveedor, NIT o repuesto..."
          />
        </div>
      </section>

      <p v-if="mensajeFeedback" class="alerta-ok" role="status">{{ mensajeFeedback }}</p>
      <p v-if="errorFeedback" class="alerta-error" role="alert">{{ errorFeedback }}</p>

      <div v-if="cargando && pedidos.length === 0" class="estado-box">
        Cargando pedidos a proveedores...
      </div>

      <div v-else-if="pedidosFiltrados.length === 0" class="estado-box">
        No hay pedidos a proveedores que coincidan con el filtro seleccionado.
      </div>

      <div v-else class="tabla-wrapper">
        <table class="tabla-pedidos">
          <thead>
            <tr>
              <th>Pedido</th>
              <th>Proveedor</th>
              <th class="col-detalle-prov">Repuestos / Detalle</th>
              <th>Entrega est.</th>
              <th>Costo total</th>
              <th>Estado</th>
              <th>Acciones</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="pedido in pedidosFiltrados" :key="pedido.id">
              <td>
                <strong>#{{ pedido.id }}</strong>
                <small v-if="pedido.pedidoOrigenId" class="sub-dato">
                  Reasignado de #{{ pedido.pedidoOrigenId }}
                </small>
              </td>
              <td>
                <div class="prov-nombre">{{ pedido.proveedorNombre }}</div>
                <small v-if="pedido.proveedorNit" class="sub-dato">NIT: {{ pedido.proveedorNit }}</small>
                <small v-if="pedido.motivoIncumplimiento" class="motivo-texto">
                  Motivo: {{ limpiarMotivo(pedido.motivoIncumplimiento) }}
                </small>
              </td>
              <td class="col-detalle-prov">
                <ul v-if="pedido.detalles && pedido.detalles.length" class="lista-detalles">
                  <li v-for="(det, i) in pedido.detalles" :key="i">
                    {{ formatearDetalleRepuesto(det) }} × {{ det.cantidad ?? 1 }}
                  </li>
                </ul>
                <span v-else class="sub-dato">Sin detalle de ítems</span>
              </td>
              <td class="nowrap">{{ pedido.fechaEntregaEstimada || '—' }}</td>
              <td class="nowrap"><strong>{{ formatoMoneda(pedido.totalCosto) }}</strong></td>
              <td>
                <span class="badge-estado" :class="claseEstado(pedido.estado)">
                  {{ pedido.estado }}
                </span>
              </td>
              <td>
                <div v-if="esAdmin" class="acciones-celda">
                  <button
                    v-if="pedido.estado === 'GENERADO'"
                    type="button"
                    class="btn-accion"
                    :disabled="procesandoId === pedido.id"
                    @click="onEnviar(pedido)"
                  >
                    Enviar
                  </button>

                  <button
                    v-if="pedido.estado === 'ENVIADO' || pedido.estado === 'INCUMPLIDO'"
                    type="button"
                    class="btn-accion verde"
                    :disabled="procesandoId === pedido.id"
                    @click="onRecibir(pedido)"
                  >
                    Recibir
                  </button>

                  <button
                    v-if="pedido.estado === 'ENVIADO' || pedido.estado === 'GENERADO'"
                    type="button"
                    class="btn-accion warn"
                    :disabled="procesandoId === pedido.id"
                    @click="abrirModalIncumplimiento(pedido)"
                  >
                    Incumplir
                  </button>

                  <button
                    v-if="pedido.estado === 'INCUMPLIDO' || pedido.estado === 'ENVIADO'"
                    type="button"
                    class="btn-accion primario"
                    :disabled="procesandoId === pedido.id"
                    @click="abrirModalReasignar(pedido)"
                  >
                    Reasignar
                  </button>
                </div>
                <span v-else class="sub-dato">Solo lectura</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div
        v-if="pedidoIncumplimiento"
        class="modal-backdrop"
        role="dialog"
        aria-modal="true"
      >
        <div class="modal-mini">
          <h3>Marcar incumplimiento — Pedido #{{ pedidoIncumplimiento.id }}</h3>
          <p class="sub-dato">Proveedor: {{ pedidoIncumplimiento.proveedorNombre }}</p>
          <label for="motivo-incumplimiento" class="label-campo">Motivo del incumplimiento</label>
          <textarea
            id="motivo-incumplimiento"
            v-model="motivoIncumplimiento"
            rows="3"
            placeholder="Describe el retraso o falla en la entrega..."
          ></textarea>
          <p v-if="errorIncumplimiento" class="alerta-error">{{ errorIncumplimiento }}</p>
          <div class="modal-acciones">
            <button type="button" class="btn-secundario" @click="cerrarModalIncumplimiento">
              Cancelar
            </button>
            <button
              type="button"
              class="btn-primario"
              :disabled="guardandoIncumplimiento"
              @click="confirmarIncumplimiento"
            >
              {{ guardandoIncumplimiento ? 'Guardando...' : 'Confirmar incumplimiento' }}
            </button>
          </div>
        </div>
      </div>

      <ReasignarProveedorModal
        :visible="modalReasignarVisible"
        :pedido="pedidoReasignar"
        :alternativos="alternativosDisponibles"
        :cargando="cargandoAlternativos"
        :enviando="enviandoReasignacion"
        @close="cerrarModalReasignar"
        @confirm="onConfirmarReasignacion"
      />
    </div>
  </AppShell>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ClipboardList, DollarSign, LayoutDashboard, Package, Users } from 'lucide-vue-next'
import AppShell from '../components/AppShell.vue'
import ReasignarProveedorModal from '../components/ReasignarProveedorModal.vue'
import { normalizarRol, obtenerRolActual } from '../utils/authRol'
import {
  ESTADOS_PEDIDO_PROVEEDOR,
  enviarPedidoProveedor,
  listarPedidosProveedor,
  marcarIncumplimientoPedidoProveedor,
  obtenerProveedoresAlternativos,
  reasignarPedidoProveedor,
  recibirPedidoProveedor,
  restablecerPedidosRespaldo
} from '../services/proveedoresService'

defineProps({ isDarkMode: Boolean })
const emit = defineEmits(['change-view', 'toggle-theme'])

const router = useRouter()
const rolActual = ref(normalizarRol(obtenerRolActual()))
const esAdmin = computed(() => rolActual.value === 'ADMINISTRADOR')

const navItems = [
  { key: 'ordenes', label: 'Órdenes', icon: ClipboardList },
  { key: 'finanzas', label: 'Finanzas', icon: DollarSign },
  { key: 'inventario', label: 'Inventario', icon: Package },
  { key: 'trabajadores', label: 'Trabajadores', icon: Users },
  { key: 'auditoria', label: 'Auditoría', icon: LayoutDashboard },
  { key: 'dashboard-bi', label: 'Dashboard BI', icon: LayoutDashboard },
  { key: 'proveedores', label: 'Proveedores', icon: Package }
]

const navegarSeguro = (target) => {
  if (!target) return
  if (router.currentRoute.value.path !== target.split('?')[0]) {
    router.push(target).catch(() => {})
  }
}

const handleNavigate = (key) => {
  const routesMap = {
    ordenes: '/ordenes',
    finanzas: esAdmin.value ? '/admin?seccion=finanzas' : '/gerente',
    inventario: '/inventario',
    trabajadores: '/trabajadores',
    auditoria: '/auditoria',
    'dashboard-bi': '/dashboard-bi',
    proveedores: '/proveedores'
  }
  const target = routesMap[key]
  if (target) {
    navegarSeguro(target)
    return
  }
  emit('change-view', key)
}

const handleLogout = () => {
  navegarSeguro('/login')
  emit('change-view', 'login')
}

const estadosDisponibles = ESTADOS_PEDIDO_PROVEEDOR

const pedidos = ref([])
const conectadoApi = ref(false)
const cargando = ref(false)
const procesandoId = ref(null)

const filtroEstado = ref('')
const textoBusqueda = ref('')

const mensajeFeedback = ref('')
const errorFeedback = ref('')

const pedidoIncumplimiento = ref(null)
const motivoIncumplimiento = ref('')
const errorIncumplimiento = ref('')
const guardandoIncumplimiento = ref(false)

const modalReasignarVisible = ref(false)
const pedidoReasignar = ref(null)
const alternativosDisponibles = ref([])
const cargandoAlternativos = ref(false)
const enviandoReasignacion = ref(false)

const conteoEstados = computed(() => {
  const counts = {
    INCUMPLIDO: 0,
    REASIGNADO: 0,
    RECIBIDO: 0
  }
  for (const p of pedidos.value || []) {
    if (p?.estado && p.estado in counts) {
      counts[p.estado] += 1
    }
  }
  return counts
})

function formatearEstado(estado) {
  if (!estado) return ''
  const limpio = String(estado).replaceAll('_', ' ').toLowerCase()
  return limpio.charAt(0).toUpperCase() + limpio.slice(1)
}

function formatearDetalleRepuesto(det) {
  const nombre = String(det?.repuestoNombre || det?.nombre || det?.piezaNombre || '').trim()
  if (nombre) return nombre
  const idItem = det?.repuestoId ?? det?.piezaId ?? det?.id
  if (idItem !== undefined && idItem !== null && String(idItem).trim() !== '') {
    return `Ítem #${idItem}`
  }
  return 'Repuesto registrado'
}

// Evita el doble prefijo "Motivo: Reasignación por: ..." quitando el prefijo redundante.
function limpiarMotivo(texto) {
  return String(texto || '')
    .replace(/^\s*reasignaci[oó]n\s+por\s*:?\s*/i, '')
    .trim()
}

const pedidosFiltrados = computed(() => {
  const q = textoBusqueda.value.toLowerCase()
  return (pedidos.value || []).filter((p) => {
    if (filtroEstado.value && p.estado !== filtroEstado.value) return false
    if (!q) return true
    const enDetalles = (p.detalles || []).some((d) =>
      formatearDetalleRepuesto(d).toLowerCase().includes(q)
    )
    return (
      String(p.id).toLowerCase().includes(q) ||
      (p.proveedorNombre || '').toLowerCase().includes(q) ||
      (p.proveedorNit || '').toLowerCase().includes(q) ||
      enDetalles
    )
  })
})

const monedaFormatter = new Intl.NumberFormat('es-CO', {
  style: 'currency',
  currency: 'COP',
  maximumFractionDigits: 0
})

function formatoMoneda(valor) {
  return monedaFormatter.format(Number(valor || 0))
}

function claseEstado(estado) {
  switch (estado) {
    case 'RECIBIDO':
      return 'estado-recibido'
    case 'INCUMPLIDO':
      return 'estado-incumplido'
    case 'REASIGNADO':
      return 'estado-reasignado'
    case 'ENVIADO':
      return 'estado-enviado'
    default:
      return 'estado-generado'
  }
}

function limpiarAlertas() {
  mensajeFeedback.value = ''
  errorFeedback.value = ''
}

async function cargarPedidos() {
  if (cargando.value) return
  cargando.value = true
  limpiarAlertas()
  try {
    const res = await listarPedidosProveedor({
      estado: filtroEstado.value || undefined
    })
    pedidos.value = Array.isArray(res?.pedidos) ? res.pedidos : []
    conectadoApi.value = Boolean(res?.desdeApi)
  } catch (err) {
    errorFeedback.value = err?.message || 'No fue posible cargar los pedidos a proveedores.'
  } finally {
    cargando.value = false
  }
}

async function onCambioFiltroEstado() {
  await cargarPedidos()
}

async function resetearDatosRespaldo() {
  restablecerPedidosRespaldo()
  await cargarPedidos()
  mensajeFeedback.value = 'Datos de respaldo restablecidos.'
}

async function onEnviar(pedido) {
  if (!esAdmin.value) return
  procesandoId.value = pedido.id
  limpiarAlertas()
  try {
    await enviarPedidoProveedor(pedido.id)
    await cargarPedidos()
    mensajeFeedback.value = `Pedido #${pedido.id} marcado como ENVIADO.`
  } catch (err) {
    errorFeedback.value = err?.message || 'No se pudo enviar el pedido.'
  } finally {
    procesandoId.value = null
  }
}

async function onRecibir(pedido) {
  if (!esAdmin.value) return
  procesandoId.value = pedido.id
  limpiarAlertas()
  try {
    await recibirPedidoProveedor(pedido.id)
    await cargarPedidos()
    mensajeFeedback.value = `Pedido #${pedido.id} marcado como RECIBIDO.`
  } catch (err) {
    errorFeedback.value = err?.message || 'No se pudo marcar el pedido como recibido.'
  } finally {
    procesandoId.value = null
  }
}

function abrirModalIncumplimiento(pedido) {
  if (!esAdmin.value) return
  pedidoIncumplimiento.value = pedido
  motivoIncumplimiento.value = pedido.motivoIncumplimiento || ''
  errorIncumplimiento.value = ''
}

function cerrarModalIncumplimiento() {
  if (guardandoIncumplimiento.value) return
  pedidoIncumplimiento.value = null
  motivoIncumplimiento.value = ''
  errorIncumplimiento.value = ''
}

async function confirmarIncumplimiento() {
  if (!esAdmin.value || !pedidoIncumplimiento.value) return
  if (!motivoIncumplimiento.value.trim()) {
    errorIncumplimiento.value = 'Ingresa un motivo de incumplimiento.'
    return
  }

  guardandoIncumplimiento.value = true
  errorIncumplimiento.value = ''
  try {
    await marcarIncumplimientoPedidoProveedor(
      pedidoIncumplimiento.value.id,
      motivoIncumplimiento.value.trim()
    )
    const idPedido = pedidoIncumplimiento.value.id
    pedidoIncumplimiento.value = null
    motivoIncumplimiento.value = ''
    await cargarPedidos()
    mensajeFeedback.value = `Pedido #${idPedido} marcado como INCUMPLIDO.`
  } catch (err) {
    errorIncumplimiento.value = err?.message || 'Error al registrar incumplimiento.'
  } finally {
    guardandoIncumplimiento.value = false
  }
}

async function abrirModalReasignar(pedido) {
  if (!esAdmin.value) return
  limpiarAlertas()
  pedidoReasignar.value = pedido
  alternativosDisponibles.value = []
  modalReasignarVisible.value = true
  cargandoAlternativos.value = true

  try {
    const res = await obtenerProveedoresAlternativos(pedido)
    alternativosDisponibles.value = Array.isArray(res?.alternativos) ? res.alternativos : []
  } catch (err) {
    errorFeedback.value = err?.message || 'No fue posible obtener proveedores alternativos.'
  } finally {
    cargandoAlternativos.value = false
  }
}

function cerrarModalReasignar() {
  if (enviandoReasignacion.value) return
  modalReasignarVisible.value = false
  pedidoReasignar.value = null
  alternativosDisponibles.value = []
}

async function onConfirmarReasignacion(payload) {
  if (!esAdmin.value) return
  enviandoReasignacion.value = true
  limpiarAlertas()
  try {
    const res = await reasignarPedidoProveedor(payload.pedidoId, {
      nuevoProveedorId: payload.nuevoProveedorId,
      motivo: payload.motivo,
      alternativoSeleccionado: payload.alternativoSeleccionado
    })
    modalReasignarVisible.value = false
    pedidoReasignar.value = null
    await cargarPedidos()
    const nuevoId = res?.nuevoPedido?.id
    mensajeFeedback.value = nuevoId
      ? `Pedido #${payload.pedidoId} reasignado. Nuevo pedido #${nuevoId} generado.`
      : `Pedido #${payload.pedidoId} reasignado correctamente.`
  } catch (err) {
    errorFeedback.value = err?.message || 'No fue posible reasignar el proveedor.'
  } finally {
    enviandoReasignacion.value = false
  }
}

onMounted(() => {
  cargarPedidos()
})
</script>

<style scoped>
.proveedores-page {
  width: 100%;
  max-width: 1280px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 18px;
  color: var(--text-primary);
  font-family: 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
  -webkit-font-smoothing: antialiased;
}

.page-header {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
}

.page-header h2 {
  margin: 0 0 4px;
  font-size: 20px;
  font-weight: 600;
  letter-spacing: -0.015em;
  color: var(--text-primary);
}

.subtitle {
  margin: 0;
  color: var(--text-secondary);
  font-size: 13px;
  line-height: 1.45;
  max-width: 680px;
}

.header-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.badge-fuente {
  font-size: 12px;
  font-weight: 500;
  padding: 6px 12px;
  border-radius: 999px;
  background: rgba(241, 196, 15, 0.14);
  color: #F1C40F;
  border: 1px solid rgba(241, 196, 15, 0.35);
}

.badge-fuente.online {
  background: rgba(46, 204, 113, 0.14);
  color: #2ECC71;
  border-color: rgba(46, 204, 113, 0.35);
}

.kpis-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.kpi-card {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-left: 3px solid var(--text-secondary);
  border-radius: 12px;
  padding: 15px 18px;
  min-width: 0;
}

.kpi-card.warn {
  border-left-color: #E74C3C;
}

.kpi-card.info {
  border-left-color: #3498DB;
}

.kpi-card.ok {
  border-left-color: #2ECC71;
}

.kpi-label {
  display: block;
  font-size: 12px;
  font-weight: 500;
  color: var(--text-secondary);
  margin-bottom: 6px;
}

.kpi-valor {
  font-size: 21px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}

.filtros-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  padding: 14px 18px;
}

.filtro-grupo {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filtro-grupo.busqueda {
  flex: 1;
  min-width: 220px;
}

.filtro-grupo label {
  font-size: 12px;
  font-weight: 500;
  color: var(--text-secondary);
  white-space: nowrap;
}

.filtro-grupo select,
.filtro-grupo input {
  border: 1px solid var(--border-color);
  border-radius: 8px;
  padding: 8px 12px;
  font-size: 13px;
  background: var(--input-bg);
  color: var(--text-primary);
  outline: none;
}

.filtro-grupo select:focus,
.filtro-grupo input:focus {
  border-color: #E67E22;
}

.filtro-grupo input {
  width: 100%;
}

.alerta-ok {
  margin: 0;
  background: rgba(46, 204, 113, 0.14);
  border: 1px solid rgba(46, 204, 113, 0.35);
  color: #2ECC71;
  padding: 10px 14px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 500;
}

.alerta-error {
  margin: 0;
  background: rgba(231, 76, 60, 0.12);
  border: 1px solid rgba(231, 76, 60, 0.4);
  color: #E74C3C;
  padding: 10px 14px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 500;
}

.estado-box {
  background: var(--bg-card);
  border: 1px dashed var(--border-color);
  border-radius: 12px;
  padding: 32px 18px;
  text-align: center;
  color: var(--text-secondary);
  font-size: 13px;
}

.tabla-wrapper {
  overflow-x: auto;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: 12px;
}

.tabla-pedidos {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.tabla-pedidos th,
.tabla-pedidos td {
  padding: 12px 14px;
  text-align: left;
  border-bottom: 1px solid var(--border-color);
  vertical-align: top;
  line-height: 1.45;
}

.tabla-pedidos th {
  background: var(--input-bg);
  font-size: 11px;
  font-weight: 600;
  color: var(--text-secondary);
  letter-spacing: 0.03em;
}

.tabla-pedidos tbody tr:hover {
  background: rgba(230, 126, 34, 0.04);
}

.nowrap {
  white-space: nowrap;
}

.prov-nombre {
  font-weight: 600;
  color: var(--text-primary);
}

.sub-dato {
  display: block;
  font-size: 12px;
  color: var(--text-secondary);
  margin-top: 2px;
}

.motivo-texto {
  display: block;
  font-size: 12px;
  color: #B45309;
  margin-top: 4px;
  line-height: 1.35;
}

.col-detalle-prov {
  min-width: 260px;
}

.lista-detalles {
  margin: 0;
  padding-left: 16px;
  color: var(--text-primary);
}

.lista-detalles li {
  margin-bottom: 2px;
}

.badge-estado {
  display: inline-block;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
}

.estado-generado {
  background: var(--input-bg);
  color: var(--text-secondary);
  border: 1px solid var(--border-color);
}

.estado-enviado {
  background: rgba(52, 152, 219, 0.14);
  color: #3498DB;
  border: 1px solid rgba(52, 152, 219, 0.35);
}

.estado-recibido {
  background: rgba(46, 204, 113, 0.14);
  color: #2ECC71;
  border: 1px solid rgba(46, 204, 113, 0.35);
}

.estado-incumplido {
  background: rgba(231, 76, 60, 0.14);
  color: #E74C3C;
  border: 1px solid rgba(231, 76, 60, 0.35);
}

.estado-reasignado {
  background: rgba(230, 126, 34, 0.16);
  color: #E67E22;
  border: 1px solid rgba(230, 126, 34, 0.4);
}

.acciones-celda {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.btn-accion,
.btn-secundario,
.btn-primario,
.btn-ghost {
  border-radius: 8px;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s;
}

.btn-accion {
  border: 1px solid var(--border-color);
  background: var(--input-bg);
  color: var(--text-primary);
  padding: 6px 10px;
}

.btn-accion:hover:not(:disabled) {
  border-color: #E67E22;
  color: #E67E22;
}

.btn-accion.verde {
  border-color: rgba(46, 204, 113, 0.4);
  background: rgba(46, 204, 113, 0.14);
  color: #2ECC71;
}

.btn-accion.warn {
  border-color: rgba(231, 76, 60, 0.4);
  background: rgba(231, 76, 60, 0.14);
  color: #E74C3C;
}

.btn-accion.primario {
  border-color: #E67E22;
  background: #E67E22;
  color: #FFFFFF;
}

.btn-accion.primario:hover:not(:disabled) {
  background: #D35400;
}

.btn-secundario {
  border: 1px solid var(--border-color);
  background: var(--input-bg);
  color: var(--text-primary);
  padding: 8px 14px;
}

.btn-secundario:hover:not(:disabled) {
  border-color: #E67E22;
  color: #E67E22;
}

.btn-primario {
  border: none;
  background: #E67E22;
  color: #FFFFFF;
  padding: 8px 14px;
}

.btn-primario:hover:not(:disabled) {
  background: #D35400;
}

.btn-ghost {
  border: 1px dashed var(--border-color);
  background: transparent;
  color: var(--text-secondary);
  padding: 8px 12px;
}

.btn-ghost:hover:not(:disabled) {
  border-color: #E67E22;
  color: #E67E22;
}

.btn-accion:disabled,
.btn-secundario:disabled,
.btn-primario:disabled,
.btn-ghost:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.modal-backdrop {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.65);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  z-index: 950;
}

.modal-mini {
  width: 100%;
  max-width: 460px;
  background: var(--bg-card);
  color: var(--text-primary);
  border: 1px solid var(--border-color);
  border-radius: 14px;
  padding: 20px;
  box-shadow: 0 18px 40px rgba(0, 0, 0, 0.35);
}

.modal-mini h3 {
  margin: 0 0 4px;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}

.label-campo {
  display: block;
  font-size: 12px;
  font-weight: 500;
  color: var(--text-secondary);
  margin: 12px 0 6px;
}

.modal-mini textarea {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid var(--border-color);
  border-radius: 8px;
  padding: 9px 12px;
  font-family: inherit;
  font-size: 13px;
  background: var(--input-bg);
  color: var(--text-primary);
  outline: none;
}

.modal-mini textarea:focus {
  border-color: #E67E22;
}

.modal-acciones {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 14px;
}

@media (max-width: 960px) {
  .kpis-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 560px) {
  .kpis-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
