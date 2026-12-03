<template>
  <div class="bi-page">
    <header class="bi-header">
      <div>
        <p class="bi-eyebrow">S3-T08 · Business Intelligence</p>
        <h1>Dashboard BI Operativo y Financiero</h1>
        <p class="bi-subtitle">
          Visualización consolidada de ingresos, egresos, balance neto, órdenes y alertas del taller.
        </p>
      </div>

      <div class="bi-controls">
        <span class="bi-badge" :class="{ online: conectadoApi }">
          {{ conectadoApi ? 'API BI conectada' : 'Respaldo local (S3-T07 pendiente)' }}
        </span>

        <label class="sr-only" for="selector-periodo">Periodo</label>
        <select id="selector-periodo" v-model="periodo" class="bi-select" @change="cargarDatos">
          <option value="7d">Últimos 7 días</option>
          <option value="30d">Últimos 30 días</option>
          <option value="mes">Mes en curso</option>
        </select>

        <button type="button" class="btn-refrescar" :disabled="cargando" @click="cargarDatos">
          {{ cargando ? 'Cargando...' : 'Actualizar' }}
        </button>
      </div>
    </header>

    <p v-if="errorMsg" class="bi-error">{{ errorMsg }}</p>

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
              type="button"
              class="met-btn"
              :class="{ activo: metricaGrafico === 'ingresos' }"
              @click="metricaGrafico = 'ingresos'"
            >
              Ingresos
            </button>
            <button
              type="button"
              class="met-btn"
              :class="{ activo: metricaGrafico === 'egresos' }"
              @click="metricaGrafico = 'egresos'"
            >
              Egresos
            </button>
            <button
              type="button"
              class="met-btn"
              :class="{ activo: metricaGrafico === 'ordenes' }"
              @click="metricaGrafico = 'ordenes'"
            >
              Órdenes
            </button>
          </div>
        </div>

        <div class="barras-chart">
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
          <ul class="lista-distribucion">
            <li v-for="row in datos.distribucionIngresos" :key="row.categoria" class="dist-item">
              <div class="dist-top">
                <span>{{ row.categoria }}</span>
                <strong>{{ row.porcentaje }}%</strong>
              </div>
              <div class="dist-bar">
                <i :style="{ width: row.porcentaje + '%' }"></i>
              </div>
              <small class="dist-monto">{{ formatoMoneda(row.monto) }}</small>
            </li>
          </ul>
        </div>

        <div class="bloque-seccion">
          <h2>Alertas y seguimiento</h2>
          <div class="alertas-lista">
            <div v-for="alerta in datos.alertasOperativas" :key="alerta.id" class="alerta-item" :class="alerta.tipo">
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
</template>

<script setup>
import { computed, onMounted, ref } from 'vue';
import { obtenerResumenDashboardBi } from '../services/dashboardBiService';

const periodo = ref('7d');
const metricaGrafico = ref('ingresos');
const conectadoApi = ref(false);
const cargando = ref(false);
const errorMsg = ref('');

const datos = ref({
  periodo: '7d',
  etiquetaPeriodo: 'Últimos 7 días',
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
});

const margenPorcentaje = computed(() => {
  const ing = Number(datos.value.kpis.ingresos || 0);
  if (!ing) return 0;
  return Math.round((Number(datos.value.kpis.balanceNeto || 0) / ing) * 100);
});

const maxMetrica = computed(() => {
  const vals = (datos.value.series || []).map((s) => Number(s[metricaGrafico.value] || 0));
  const max = Math.max(...vals, 0);
  return max > 0 ? max : 1;
});

function calcularAlturaPct(valor) {
  const num = Number(valor || 0);
  if (num <= 0) return 4;
  return Math.max(8, Math.min(100, Math.round((num / maxMetrica.value) * 100)));
}

function formatoMoneda(valor) {
  return new Intl.NumberFormat('es-CO', {
    style: 'currency',
    currency: 'COP',
    maximumFractionDigits: 0
  }).format(Number(valor || 0));
}

function formatoValorMetrica(valor) {
  if (metricaGrafico.value === 'ordenes') {
    return `${Number(valor || 0)} órd.`;
  }
  return formatoMoneda(valor);
}

async function cargarDatos() {
  cargando.value = true;
  errorMsg.value = '';
  try {
    const res = await obtenerResumenDashboardBi(periodo.value);
    datos.value = res.datos;
    conectadoApi.value = res.desdeApi;
  } catch (err) {
    errorMsg.value = err?.message || 'No fue posible cargar el Dashboard BI.';
  } finally {
    cargando.value = false;
  }
}

onMounted(() => {
  cargarDatos();
});
</script>

<style scoped>
.bi-page {
  max-width: 1320px;
  margin: 0 auto;
  padding: 28px 24px 48px;
  color: #f8fafc;
}

.bi-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 20px;
  margin-bottom: 24px;
}

.bi-eyebrow {
  margin: 0 0 6px;
  font-size: 12px;
  font-weight: 700;
  color: #fb923c;
  text-transform: uppercase;
  letter-spacing: 0.05em;
}

.bi-header h1 {
  margin: 0 0 6px;
  font-size: 28px;
  font-weight: 800;
  color: #f8fafc;
}

.bi-subtitle {
  margin: 0;
  color: #cbd5e1;
  font-size: 14px;
}

.bi-controls {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.bi-badge {
  font-size: 12px;
  font-weight: 600;
  padding: 7px 12px;
  border-radius: 999px;
  background: #fef3c7;
  color: #92400e;
  white-space: nowrap;
}

.bi-badge.online {
  background: #dcfce7;
  color: #166534;
}

.bi-select,
.btn-refrescar {
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  padding: 8px 14px;
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #0f172a;
  cursor: pointer;
}

.btn-refrescar {
  background: #ea580c;
  border-color: #ea580c;
  color: #ffffff;
}

.bi-error {
  background: #fef2f2;
  color: #b91c1c;
  padding: 10px 14px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 16px;
}

.kpis-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 24px;
}

.kpi-card {
  background: #ffffff;
  color: #0f172a;
  border: 1px solid #e2e8f0;
  border-left: 5px solid #64748b;
  border-radius: 12px;
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.14);
}

.kpi-card.verde {
  border-left-color: #16a34a;
}

.kpi-card.rojo {
  border-left-color: #dc2626;
}

.kpi-card.azul {
  border-left-color: #2563eb;
}

.kpi-card.naranja {
  border-left-color: #ea580c;
}

.kpi-label {
  font-size: 12px;
  color: #64748b;
  font-weight: 600;
}

.kpi-val {
  font-size: 22px;
  font-weight: 800;
  color: #0f172a;
}

.kpi-foot {
  font-size: 12px;
  color: #475569;
}

.contenido-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.6fr) minmax(0, 1fr);
  gap: 18px;
}

.panel-card {
  background: #ffffff;
  color: #0f172a;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.14);
}

.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 20px;
}

.panel-head h2,
.bloque-seccion h2 {
  margin: 0;
  font-size: 17px;
  color: #0f172a;
}

.panel-sub {
  margin: 4px 0 0;
  font-size: 12px;
  color: #64748b;
}

.met-tabs {
  display: flex;
  gap: 6px;
}

.met-btn {
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #334155;
  border-radius: 7px;
  padding: 6px 12px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.met-btn.activo {
  background: #ea580c;
  border-color: #ea580c;
  color: #ffffff;
}

.barras-chart {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  min-height: 250px;
  padding-top: 14px;
}

.barra-columna {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}

.barra-valor {
  font-size: 11px;
  font-weight: 700;
  color: #334155;
  text-align: center;
  white-space: nowrap;
}

.barra-track {
  width: 100%;
  max-width: 52px;
  height: 185px;
  background: #f1f5f9;
  border-radius: 8px 8px 4px 4px;
  display: flex;
  align-items: flex-end;
  overflow: hidden;
}

.barra-fill {
  width: 100%;
  border-radius: 6px 6px 0 0;
  transition: height 0.25s ease;
}

.barra-fill.ingresos {
  background: #16a34a;
}

.barra-fill.egresos {
  background: #dc2626;
}

.barra-fill.ordenes {
  background: #ea580c;
}

.barra-etiqueta {
  font-size: 12px;
  font-weight: 600;
  color: #475569;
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
  color: #0f172a;
}

.dist-bar {
  height: 7px;
  background: #e2e8f0;
  border-radius: 999px;
  overflow: hidden;
  margin: 5px 0 3px;
}

.dist-bar i {
  display: block;
  height: 100%;
  background: #2563eb;
}

.dist-monto {
  color: #64748b;
  font-size: 12px;
}

.alertas-lista {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 12px;
}

.alerta-item {
  border-radius: 8px;
  padding: 10px 12px;
  background: #f8fafc;
  border-left: 3px solid #64748b;
  font-size: 12px;
  color: #0f172a;
}

.alerta-item.warn {
  background: #fef2f2;
  border-left-color: #dc2626;
}

.alerta-item.info {
  background: #eff6ff;
  border-left-color: #2563eb;
}

.alerta-item.ok {
  background: #f0fdf4;
  border-left-color: #16a34a;
}

.alerta-item strong {
  display: block;
  margin-bottom: 2px;
}

.alerta-item p {
  margin: 0;
  color: #475569;
}

.accesos-rapidos {
  display: flex;
  gap: 10px;
  margin-top: 14px;
}

.enlace-rapido {
  text-decoration: none;
  font-size: 12px;
  font-weight: 700;
  padding: 8px 14px;
  border-radius: 8px;
  background: #ea580c;
  color: #ffffff;
}

.enlace-rapido.secundario {
  background: #e2e8f0;
  color: #0f172a;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
}
</style>
