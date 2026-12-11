<template>
  <AppShell
    :isDarkMode="isDarkMode"
    :navItems="navItems"
    activeKey="dashboard-bi"
    title="Dashboard BI Operativo y Financiero"
    subtitle="Visualización consolidada de ingresos, egresos, balance neto, órdenes y alertas del taller"
    @navigate="handleNavigate"
    @toggle-theme="$emit('toggle-theme')"
    @logout="$emit('change-view', 'login')"
  >
    <div class="bi-page">
      <header class="bi-header">
        <div>
          <p class="bi-eyebrow"></p>
          <h2>Resumen Consolidado</h2>
          <p class="bi-subtitle">
            Seguimiento de flujo financiero, órdenes, inventario y cumplimiento de proveedores.
          </p>
        </div>

        <div class="bi-controls">
          <span class="bi-badge" :class="{ online: conectadoApi }">
            {{ conectadoApi ? 'API BI conectada' : 'Respaldo local (S3-T07 pendiente)' }}
          </span>

          <label class="sr-only" for="selector-periodo">Periodo</label>
          <select id="selector-periodo" v-model="periodo" class="bi-select" :disabled="cargando" @change="cargarDatos">
            <option value="7d">Últimos 7 días</option>
            <option value="30d">Últimos 30 días</option>
            <option value="mes">Mes en curso</option>
          </select>

          <button type="button" class="btn-refrescar" :disabled="cargando" @click="cargarDatos">
            {{ cargando ? 'Cargando...' : 'Actualizar' }}
          </button>
        </div>
      </header>

      <p v-if="errorMsg" class="bi-error" role="alert">{{ errorMsg }}</p>

      <section class="kpis-grid" aria-label="Indicadores clave de desempeño">
        <article class="kpi-card verde">
          <span class="kpi-label">Ingresos ({{ datos.etiquetaPeriodo }})</span>
          <strong class="kpi-val">{{ formatoMoneda(datos.kpis.ingresos) }}</strong>
          <span class="kpi-foot">Flujo de entrada registrado</span>
        </article>

        <article class="kpi-card rojo">
          <span class="kpi-label">Egresos / Pérdidas</span>
          <strong class="kpi-val">{{ formatoMoneda(datos.kpis.egresos) }}</strong>
          <span class="kpi-foot">Costos y salidas operativas</span>
        </article>

        <article class="kpi-card azul">
          <span class="kpi-label">Balance neto</span>
          <strong class="kpi-val">{{ formatoMoneda(datos.kpis.balanceNeto) }}</strong>
          <span class="kpi-foot">Margen {{ margenPorcentaje }}%</span>
        </article>

        <article class="kpi-card naranja">
          <span class="kpi-label">Órdenes atendidas</span>
          <strong class="kpi-val">{{ datos.kpis.ordenesAtendidas }}</strong>
          <span class="kpi-foot">{{ datos.kpis.ordenesEnProceso }} en seguimiento</span>
        </article>

        <article class="kpi-card">
          <span class="kpi-label">Stock crítico</span>
          <strong class="kpi-val">{{ datos.kpis.stockCritico }}</strong>
          <span class="kpi-foot">Ítems por revisar</span>
        </article>

        <article class="kpi-card">
          <span class="kpi-label">Proveedores incumplidos</span>
          <strong class="kpi-val">{{ datos.kpis.proveedoresIncumplidos }}</strong>
          <span class="kpi-foot">Cumplimiento {{ datos.kpis.cumplimientoEntrega }}%</span>
        </article>
      </section>

      <section class="contenido-grid">
        <article class="panel-card grafico-panel">
          <div class="panel-head">
            <div>
              <h2>Comportamiento por corte</h2>
              <p class="panel-sub">Comparativa visual en el periodo seleccionado</p>
            </div>
            <div class="met-tabs" role="tablist" aria-label="Métrica del gráfico">
              <button
                v-for="tab in metricTabs"
                :key="tab.key"
                type="button"
                class="met-btn"
                :class="{ activo: metricaGrafico === tab.key }"
                @click="metricaGrafico = tab.key"
              >
                {{ tab.label }}
              </button>
            </div>
          </div>

          <div v-if="!datos.series?.length && !cargando" class="panel-vacio">
            No hay datos de serie disponibles para este periodo.
          </div>

          <div v-else class="barras-chart">
            <div v-for="item in datos.series" :key="item.etiqueta" class="barra-columna">
              <span class="barra-valor">{{ formatoValorMetrica(item[metricaGrafico]) }}</span>
              <div class="barra-track">
                <div
                  class="barra-fill"
                  :class="metricaGrafico"
                  :style="{ height: calcularAlturaPct(item[metricaGrafico]) + '%' }"
                ></div>
              </div>
              <span class="barra-etiqueta">{{ item.etiqueta }}</span>
            </div>
          </div>
        </article>

        <aside class="panel-card lateral-panel">
          <div class="bloque-seccion">
            <h2>Distribución de ingresos</h2>
            <p v-if="!datos.distribucionIngresos?.length" class="panel-vacio-mini">
              Sin distribución registrada para el periodo.
            </p>
            <ul v-else class="lista-distribucion">
              <li v-for="row in datos.distribucionIngresos" :key="row.categoria" class="dist-item">
                <div class="dist-top">
                  <span>{{ row.categoria }}</span>
                  <strong>{{ row.porcentaje }}%</strong>
                </div>
                <div class="dist-bar">
                  <i :style="{ width: clampPct(row.porcentaje) + '%' }"></i>
                </div>
                <small class="dist-monto">{{ formatoMoneda(row.monto) }}</small>
              </li>
            </ul>
          </div>

          <div class="bloque-seccion">
            <h2>Alertas y seguimiento</h2>
            <p v-if="!datos.alertasOperativas?.length" class="panel-vacio-mini">
              Sin alertas operativas pendientes.
            </p>
            <div v-else class="alertas-lista">
              <div
                v-for="alerta in datos.alertasOperativas"
                :key="alerta.id"
                class="alerta-item"
                :class="alerta.tipo"
              >
                <strong>{{ alerta.titulo }}</strong>
                <p>{{ alerta.detalle }}</p>
              </div>
            </div>

            <div class="accesos-rapidos">
              <router-link to="/proveedores" class="enlace-rapido">Ir a Proveedores</router-link>
              <router-link to="/ordenes" class="enlace-rapido secundario">Ir a Órdenes</router-link>
            </div>
          </div>
        </aside>
      </section>
    </div>
  </AppShell>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ClipboardList, DollarSign, LayoutDashboard, Package, Users } from 'lucide-vue-next'
import AppShell from '../components/AppShell.vue'
import { obtenerResumenDashboardBi } from '../services/dashboardBiService'
import { normalizarRol, obtenerRolActual } from '../utils/authRol'

defineProps({ isDarkMode: Boolean })
defineEmits(['change-view', 'toggle-theme'])

const router = useRouter()

const navItems = [
  { key: 'ordenes', label: 'Órdenes', icon: ClipboardList },
  { key: 'finanzas', label: 'Finanzas', icon: DollarSign },
  { key: 'inventario', label: 'Inventario', icon: Package },
  { key: 'trabajadores', label: 'Trabajadores', icon: Users },
  { key: 'auditoria', label: 'Auditoría', icon: LayoutDashboard },
  { key: 'dashboard-bi', label: 'Dashboard BI', icon: LayoutDashboard },
  { key: 'proveedores', label: 'Proveedores', icon: Package }
]

const handleNavigate = (key) => {
  const rol = normalizarRol(obtenerRolActual())
  const routesMap = {
    ordenes: '/ordenes',
    finanzas: rol === 'ADMINISTRADOR' ? '/admin?seccion=finanzas' : '/gerente',
    auditoria: '/auditoria',
    'dashboard-bi': '/dashboard-bi',
    proveedores: '/proveedores'
  }
  const target = routesMap[key]
  if (target) {
    if (router.currentRoute.value.path !== target.split('?')[0]) {
      router.push(target).catch(() => {})
    }
    return
  }
  if (key === 'inventario' || key === 'trabajadores') {
    router.push({ path: '/admin', query: { seccion: key } }).catch(() => {})
  }
}

const metricTabs = [
  { key: 'ingresos', label: 'Ingresos' },
  { key: 'egresos', label: 'Egresos' },
  { key: 'ordenes', label: 'Órdenes' }
]

const createEmptySummary = (periodoKey = '7d') => ({
  periodo: periodoKey,
  etiquetaPeriodo: periodoKey === '30d' ? 'Últimos 30 días' : periodoKey === 'mes' ? 'Mes en curso' : 'Últimos 7 días',
  kpis: {
    ingresos: 0,
    egresos: 0,
    balanceNeto: 0,
    ordenesAtendidas: 0,
    ordenesEnProceso: 0,
    stockCritico: 0,
    proveedoresIncumplidos: 0,
    cumplimientoEntrega: 0
  },
  series: [],
  distribucionIngresos: [],
  alertasOperativas: []
})

const periodo = ref('7d')
const metricaGrafico = ref('ingresos')
const conectadoApi = ref(false)
const cargando = ref(false)
const errorMsg = ref('')
const datos = ref(createEmptySummary('7d'))

const margenPorcentaje = computed(() => {
  const ing = Number(datos.value.kpis?.ingresos || 0)
  if (!ing) return 0
  const raw = Math.round((Number(datos.value.kpis?.balanceNeto || 0) / ing) * 100)
  return Math.max(-100, Math.min(100, raw))
})

const maxMetrica = computed(() => {
  const vals = (datos.value.series || []).map((s) => Number(s?.[metricaGrafico.value] || 0))
  const max = Math.max(...vals, 0)
  return max > 0 ? max : 1
})

const clampPct = (val) => Math.max(0, Math.min(100, Number(val || 0)))

function calcularAlturaPct(valor) {
  const num = Number(valor || 0)
  if (num <= 0) return 4
  return Math.max(8, Math.min(100, Math.round((num / maxMetrica.value) * 100)))
}

const monedaFormatter = new Intl.NumberFormat('es-CO', {
  style: 'currency',
  currency: 'COP',
  maximumFractionDigits: 0
})

function formatoMoneda(valor) {
  return monedaFormatter.format(Number(valor || 0))
}

function formatoValorMetrica(valor) {
  if (metricaGrafico.value === 'ordenes') {
    return `${Number(valor || 0)} órd.`
  }
  return formatoMoneda(valor)
}

async function cargarDatos() {
  if (cargando.value) return
  cargando.value = true
  errorMsg.value = ''

  try {
    const res = await obtenerResumenDashboardBi(periodo.value)
    const base = createEmptySummary(periodo.value)
    const entrante = res?.datos || {}
    datos.value = {
      ...base,
      ...entrante,
      kpis: { ...base.kpis, ...(entrante.kpis || {}) },
      series: Array.isArray(entrante.series) ? entrante.series : [],
      distribucionIngresos: Array.isArray(entrante.distribucionIngresos) ? entrante.distribucionIngresos : [],
      alertasOperativas: Array.isArray(entrante.alertasOperativas) ? entrante.alertasOperativas : []
    }
    conectadoApi.value = Boolean(res?.desdeApi)
  } catch (err) {
    errorMsg.value = err?.message || 'No fue posible cargar el Dashboard BI.'
  } finally {
    cargando.value = false
  }
}

onMounted(() => {
  cargarDatos()
})
</script>

<style scoped>
.bi-page {
  width: 100%;
  max-width: 1320px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 20px;
  color: var(--text-primary);
}

.bi-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  flex-wrap: wrap;
  gap: 16px;
}

.bi-eyebrow {
  margin: 0 0 6px;
  font-size: 11px;
  font-weight: 700;
  color: #E67E22;
  text-transform: uppercase;
  letter-spacing: 0.06em;
}

.bi-header h2 {
  margin: 0 0 4px;
  font-size: 20px;
  font-weight: 700;
  color: var(--text-primary);
}

.bi-subtitle {
  margin: 0;
  color: var(--text-secondary);
  font-size: 13px;
}

.bi-controls {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.bi-badge {
  font-size: 12px;
  font-weight: 600;
  padding: 7px 12px;
  border-radius: 999px;
  background: rgba(241, 196, 15, 0.14);
  color: #F1C40F;
  border: 1px solid rgba(241, 196, 15, 0.35);
  white-space: nowrap;
}

.bi-badge.online {
  background: rgba(46, 204, 113, 0.14);
  color: #2ECC71;
  border-color: rgba(46, 204, 113, 0.35);
}

.bi-select,
.btn-refrescar {
  border-radius: 10px;
  font-size: 13px;
  font-weight: 600;
  padding: 9px 14px;
  border: 1px solid var(--border-color);
  background: var(--input-bg);
  color: var(--text-primary);
  cursor: pointer;
  outline: none;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.bi-select:focus {
  border-color: #E67E22;
}

.btn-refrescar {
  background: #E67E22;
  border-color: #E67E22;
  color: #FFFFFF;
}

.btn-refrescar:hover:not(:disabled) {
  background: #D35400;
}

.bi-select:disabled,
.btn-refrescar:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.bi-error {
  margin: 0;
  background: rgba(231, 76, 60, 0.12);
  border: 1px solid rgba(231, 76, 60, 0.4);
  color: #E74C3C;
  padding: 11px 14px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 600;
}

.kpis-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.kpi-card {
  background: var(--bg-card);
  color: var(--text-primary);
  border: 1px solid var(--border-color);
  border-left: 4px solid var(--text-secondary);
  border-radius: 14px;
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.kpi-card.verde {
  border-left-color: #2ECC71;
}

.kpi-card.rojo {
  border-left-color: #E74C3C;
}

.kpi-card.azul {
  border-left-color: #3498DB;
}

.kpi-card.naranja {
  border-left-color: #E67E22;
}

.kpi-label {
  font-size: 12px;
  color: var(--text-secondary);
  font-weight: 600;
}

.kpi-val {
  font-size: 22px;
  font-weight: 700;
  color: var(--text-primary);
}

.kpi-foot {
  font-size: 12px;
  color: var(--text-secondary);
}

.contenido-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.6fr) minmax(0, 1fr);
  gap: 18px;
}

.panel-card {
  background: var(--bg-card);
  color: var(--text-primary);
  border: 1px solid var(--border-color);
  border-radius: 16px;
  padding: 20px;
}

.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 20px;
}

.panel-head h2,
.bloque-seccion h2 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}

.panel-sub {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--text-secondary);
}

.panel-vacio {
  padding: 36px 16px;
  text-align: center;
  font-size: 13px;
  color: var(--text-secondary);
}

.panel-vacio-mini {
  margin: 10px 0 0;
  font-size: 12px;
  color: var(--text-secondary);
}

.met-tabs {
  display: flex;
  background: var(--input-bg);
  border: 1px solid var(--border-color);
  border-radius: 10px;
  padding: 4px;
  gap: 4px;
}

.met-btn {
  border: none;
  background: transparent;
  color: var(--text-secondary);
  border-radius: 6px;
  padding: 6px 12px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.met-btn:hover {
  color: #E67E22;
}

.met-btn.activo {
  background: #E67E22;
  color: #FFFFFF;
}

.barras-chart {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 10px;
  min-height: 250px;
  padding-top: 14px;
  overflow-x: auto;
}

.barra-columna {
  flex: 1;
  min-width: 64px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}

.barra-valor {
  font-size: 10px;
  font-weight: 700;
  color: var(--text-primary);
  text-align: center;
  white-space: nowrap;
}

.barra-track {
  width: 100%;
  max-width: 52px;
  height: 185px;
  background: var(--input-bg);
  border: 1px solid var(--border-color);
  border-radius: 8px 8px 4px 4px;
  display: flex;
  align-items: flex-end;
  overflow: hidden;
}

.barra-fill {
  width: 100%;
  border-radius: 6px 6px 0 0;
  transition: height 0.2s ease;
}

.barra-fill.ingresos {
  background: #2ECC71;
}

.barra-fill.egresos {
  background: #E74C3C;
}

.barra-fill.ordenes {
  background: #E67E22;
}

.barra-etiqueta {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
}

.lateral-panel {
  display: flex;
  flex-direction: column;
  gap: 22px;
}

.lista-distribucion {
  list-style: none;
  padding: 0;
  margin: 12px 0 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.dist-top {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  gap: 8px;
  color: var(--text-primary);
}

.dist-bar {
  height: 7px;
  background: var(--input-bg);
  border-radius: 999px;
  overflow: hidden;
  margin: 6px 0 4px;
}

.dist-bar i {
  display: block;
  height: 100%;
  background: #3498DB;
}

.dist-monto {
  color: var(--text-secondary);
  font-size: 12px;
}

.alertas-lista {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 12px;
}

.alerta-item {
  border-radius: 10px;
  padding: 10px 12px;
  background: var(--input-bg);
  border: 1px solid var(--border-color);
  border-left: 3px solid var(--text-secondary);
  font-size: 12px;
  color: var(--text-primary);
}

.alerta-item.warn {
  background: rgba(231, 76, 60, 0.1);
  border-left-color: #E74C3C;
}

.alerta-item.info {
  background: rgba(52, 152, 219, 0.1);
  border-left-color: #3498DB;
}

.alerta-item.ok {
  background: rgba(46, 204, 113, 0.1);
  border-left-color: #2ECC71;
}

.alerta-item strong {
  display: block;
  margin-bottom: 2px;
}

.alerta-item p {
  margin: 0;
  color: var(--text-secondary);
}

.accesos-rapidos {
  display: flex;
  gap: 10px;
  margin-top: 14px;
  flex-wrap: wrap;
}

.enlace-rapido {
  text-decoration: none;
  font-size: 12px;
  font-weight: 700;
  padding: 8px 14px;
  border-radius: 8px;
  background: #E67E22;
  color: #FFFFFF;
}

.enlace-rapido:hover {
  background: #D35400;
}

.enlace-rapido.secundario {
  background: var(--input-bg);
  color: var(--text-primary);
  border: 1px solid var(--border-color);
}

.enlace-rapido.secundario:hover {
  border-color: #E67E22;
  color: #E67E22;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
}

@media (max-width: 960px) {
  .kpis-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .contenido-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 600px) {
  .kpis-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>