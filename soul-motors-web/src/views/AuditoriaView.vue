<template>
  <AppShell
    :isDarkMode="isDarkMode"
    :navItems="navItems"
    activeKey="auditoria"
    title="Auditoría del Sistema"
    subtitle="Consulta de trazabilidad y cambios registrados en el sistema por usuario, tabla y fecha"
    @navigate="handleNavigate"
    @toggle-theme="$emit('toggle-theme')"
    @logout="$emit('change-view', 'login')"
  >
    <div class="au-page">
      <header class="au-header">
        <div>
          <p class="au-eyebrow"></p>
          <h2>Trazabilidad y Eventos</h2>
          <p class="au-subtitle">
            Revisa movimientos y cambios registrados por usuario, tabla, acción y rango de fechas.
          </p>
        </div>

        <div class="au-controls">
          <span class="au-badge" :class="{ online: conectadoApi }">
            {{ conectadoApi ? 'API Auditoría conectada' : 'Respaldo local' }}
          </span>
          <button type="button" class="btn-refrescar" :disabled="cargando" @click="buscar(0)">
            {{ cargando ? 'Cargando...' : 'Actualizar' }}
          </button>
        </div>
      </header>

      <section class="au-filtros">
        <div class="filtro-campo">
          <label for="au-usuario">ID Usuario</label>
          <input
            id="au-usuario"
            v-model="filtros.usuarioId"
            type="number"
            min="1"
            placeholder="Ej. 1"
            @keyup.enter="buscar(0)"
          />
        </div>

        <div class="filtro-campo">
          <label for="au-tabla">Tabla</label>
          <select id="au-tabla" v-model="filtros.tabla" @change="buscar(0)">
            <option value="">Todas las tablas</option>
            <option v-for="t in tablas" :key="t" :value="t">{{ t }}</option>
          </select>
        </div>

        <div class="filtro-campo">
          <label for="au-accion">Acción</label>
          <select id="au-accion" v-model="filtros.accion" @change="buscar(0)">
            <option value="">Todas</option>
            <option value="INSERT">Insertar</option>
            <option value="UPDATE">Actualizar</option>
            <option value="DELETE">Eliminar</option>
            <option value="REASIGNAR">Reasignar</option>
            <option value="TRANSFERIR">Transferir</option>
          </select>
        </div>

        <div class="filtro-campo">
          <label for="au-desde">Desde</label>
          <input id="au-desde" v-model="filtros.desde" type="date" @change="buscar(0)" />
        </div>

        <div class="filtro-campo">
          <label for="au-hasta">Hasta</label>
          <input id="au-hasta" v-model="filtros.hasta" type="date" @change="buscar(0)" />
        </div>

        <div class="filtros-botones">
          <button type="button" class="btn-primario" :disabled="cargando" @click="buscar(0)">
            Filtrar
          </button>
          <button type="button" class="btn-limpiar" :disabled="cargando" @click="limpiarFiltros">
            Limpiar
          </button>
        </div>
      </section>

      <p v-if="errorMsg" class="au-error" role="alert">{{ errorMsg }}</p>

      <section class="au-panel">
        <div class="au-meta">
          <span>Total de registros: <strong>{{ paginacion.totalElementos }}</strong></span>
          <span>Página {{ paginacion.pagina + 1 }} de {{ totalPaginasSeguro }}</span>
        </div>

        <div v-if="cargando && !registros.length" class="au-vacio">
          Consultando registros de auditoría...
        </div>

        <div v-else-if="!registros.length" class="au-vacio">
          No se encontraron registros de auditoría para los filtros seleccionados.
        </div>

        <div v-else class="tabla-wrapper">
          <table class="au-tabla">
            <thead>
              <tr>
                <th>ID</th>
                <th>Fecha y hora</th>
                <th>Usuario</th>
                <th>Tabla</th>
                <th>Acción</th>
                <th>Detalle</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="reg in registros" :key="reg.id">
                <td>#{{ reg.id }}</td>
                <td class="nowrap">{{ formatearFechaHora(reg.creadoAt) }}</td>
                <td>
                  <div class="usuario-nombre">{{ reg.usuarioNombre || 'Sistema / Trigger BD' }}</div>
                  <small v-if="reg.usuarioId" class="usuario-meta">
                    ID {{ reg.usuarioId }}<span v-if="reg.usuarioUsername"> · @{{ reg.usuarioUsername }}</span>
                  </small>
                </td>
                <td><code class="tabla-code">{{ reg.tablaAfectada }}</code></td>
                <td>
                  <span class="pill" :class="(reg.accion || '').toLowerCase()">
                    {{ reg.accion }}
                  </span>
                </td>
                <td>
                  <pre class="detalle-json">{{ formatearDetalle(reg.detalle) }}</pre>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div v-if="totalPaginasSeguro > 1" class="paginacion-bar">
          <button
            type="button"
            class="btn-limpiar"
            :disabled="paginacion.pagina <= 0 || cargando"
            @click="buscar(paginacion.pagina - 1)"
          >
            Anterior
          </button>
          <button
            type="button"
            class="btn-limpiar"
            :disabled="paginacion.pagina + 1 >= totalPaginasSeguro || cargando"
            @click="buscar(paginacion.pagina + 1)"
          >
            Siguiente
          </button>
        </div>
      </section>
    </div>
  </AppShell>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ClipboardList, DollarSign, LayoutDashboard, Package, Users } from 'lucide-vue-next'
import AppShell from '../components/AppShell.vue'
import { consultarAuditoria, listarTablasAuditadas } from '../services/auditoriaService'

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
  const routesMap = {
    ordenes: '/ordenes',
    finanzas: '/gerente',
    auditoria: '/auditoria',
    'dashboard-bi': '/dashboard-bi',
    proveedores: '/proveedores',
    inventario: '/inventario',
    trabajadores: '/trabajadores'
  }

  const target = routesMap[key]
  if (!target || router.currentRoute.value.path === target) return

  router.push(target).catch(() => {
    window.location.assign(target)
  })
}

const registros = ref([])
const tablas = ref([])
const conectadoApi = ref(false)
const cargando = ref(false)
const errorMsg = ref('')

const filtros = ref({
  usuarioId: '',
  tabla: '',
  accion: '',
  desde: '',
  hasta: ''
})

const paginacion = ref({
  pagina: 0,
  tamanio: 20,
  totalElementos: 0,
  totalPaginas: 1
})

const totalPaginasSeguro = computed(() => Math.max(1, Number(paginacion.value.totalPaginas) || 1))

const fechaFormatter = new Intl.DateTimeFormat('es-CO', {
  dateStyle: 'short',
  timeStyle: 'medium'
})

function formatearFechaHora(valor) {
  if (!valor) return '-'
  const d = new Date(valor)
  if (Number.isNaN(d.getTime())) return String(valor)
  return fechaFormatter.format(d)
}

function formatearDetalle(detalle) {
  if (!detalle) return '{}'
  if (typeof detalle === 'string') return detalle
  try {
    return JSON.stringify(detalle, null, 2)
  } catch {
    return String(detalle)
  }
}

function limpiarFiltros() {
  filtros.value = {
    usuarioId: '',
    tabla: '',
    accion: '',
    desde: '',
    hasta: ''
  }
  buscar(0)
}

async function buscar(paginaObjetivo = 0) {
  if (cargando.value) return

  const { usuarioId, tabla, accion, desde, hasta } = filtros.value
  if (desde && hasta && desde > hasta) {
    errorMsg.value = 'La fecha "Desde" no puede ser mayor que "Hasta".'
    return
  }

  cargando.value = true
  errorMsg.value = ''

  try {
    const res = await consultarAuditoria({
      usuarioId: usuarioId !== '' && usuarioId !== null ? String(usuarioId).trim() : undefined,
      tabla: tabla || undefined,
      accion: accion || undefined,
      desde: desde || undefined,
      hasta: hasta || undefined,
      page: Math.max(0, Number(paginaObjetivo) || 0),
      size: paginacion.value.tamanio || 20
    })

    const paginaData = res?.pagina || {}
    registros.value = Array.isArray(paginaData.contenido) ? paginaData.contenido : []
    paginacion.value = {
      pagina: paginaData.pagina ?? paginaObjetivo,
      tamanio: paginaData.tamanio ?? 20,
      totalElementos: paginaData.totalElementos ?? registros.value.length,
      totalPaginas: paginaData.totalPaginas ?? 1
    }
    conectadoApi.value = Boolean(res?.desdeApi)
  } catch (err) {
    errorMsg.value =
      err?.response?.data?.message || err?.message || 'No se pudo consultar la auditoría.'
  } finally {
    cargando.value = false
  }
}

onMounted(async () => {
  try {
    const lista = await listarTablasAuditadas()
    tablas.value = Array.isArray(lista) ? lista : []
  } catch {
    tablas.value = []
  }
  await buscar(0)
})
</script>

<style scoped>
.au-page {
  width: 100%;
  max-width: 1280px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 18px;
  color: var(--text-primary);
}

.au-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  flex-wrap: wrap;
  gap: 16px;
}

.au-eyebrow {
  margin: 0 0 6px;
  font-size: 11px;
  font-weight: 700;
  color: #E67E22;
  text-transform: uppercase;
  letter-spacing: 0.06em;
}

.au-header h2 {
  margin: 0 0 4px;
  font-size: 20px;
  font-weight: 700;
  color: var(--text-primary);
}

.au-subtitle {
  margin: 0;
  color: var(--text-secondary);
  font-size: 13px;
}

.au-controls {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.au-badge {
  font-size: 12px;
  font-weight: 600;
  padding: 7px 12px;
  border-radius: 999px;
  background: rgba(241, 196, 15, 0.14);
  color: #F1C40F;
  border: 1px solid rgba(241, 196, 15, 0.35);
}

.au-badge.online {
  background: rgba(46, 204, 113, 0.14);
  color: #2ECC71;
  border-color: rgba(46, 204, 113, 0.35);
}

.btn-primario,
.btn-refrescar,
.btn-limpiar {
  border-radius: 10px;
  font-size: 13px;
  font-weight: 600;
  padding: 9px 15px;
  border: 1px solid transparent;
  cursor: pointer;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.btn-primario,
.btn-refrescar {
  background: #E67E22;
  color: #FFFFFF;
}

.btn-primario:hover:not(:disabled),
.btn-refrescar:hover:not(:disabled) {
  background: #D35400;
}

.btn-limpiar {
  background: var(--input-bg);
  color: var(--text-primary);
  border-color: var(--border-color);
}

.btn-limpiar:hover:not(:disabled) {
  border-color: #E67E22;
  color: #E67E22;
}

.btn-primario:disabled,
.btn-limpiar:disabled,
.btn-refrescar:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.au-filtros {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 14px;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  color: var(--text-primary);
  padding: 18px 20px;
  border-radius: 16px;
}

.filtro-campo {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 150px;
  flex: 1 1 150px;
}

.filtro-campo label {
  font-size: 11px;
  font-weight: 700;
  color: var(--text-secondary);
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.filtro-campo input,
.filtro-campo select {
  border: 1px solid var(--border-color);
  border-radius: 10px;
  padding: 9px 12px;
  font-size: 13px;
  color: var(--text-primary);
  background: var(--input-bg);
  outline: none;
}

.filtro-campo input:focus,
.filtro-campo select:focus {
  border-color: #E67E22;
}

.filtros-botones {
  display: flex;
  gap: 8px;
}

.au-error {
  margin: 0;
  background: rgba(231, 76, 60, 0.12);
  border: 1px solid rgba(231, 76, 60, 0.4);
  color: #E74C3C;
  padding: 11px 14px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 600;
}

.au-panel {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  color: var(--text-primary);
  border-radius: 16px;
  padding: 20px;
}

.au-meta {
  display: flex;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 12px;
  color: var(--text-secondary);
  margin-bottom: 14px;
}

.au-meta strong {
  color: var(--text-primary);
}

.au-vacio {
  padding: 32px 16px;
  text-align: center;
  color: var(--text-secondary);
  font-size: 13px;
}

.tabla-wrapper {
  overflow-x: auto;
}

.au-tabla {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.au-tabla th,
.au-tabla td {
  padding: 11px 12px;
  border-bottom: 1px solid var(--border-color);
  text-align: left;
  vertical-align: top;
}

.au-tabla th {
  font-size: 11px;
  color: var(--text-secondary);
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.nowrap {
  white-space: nowrap;
}

.usuario-nombre {
  font-weight: 700;
  color: var(--text-primary);
}

.usuario-meta {
  color: var(--text-secondary);
  font-size: 11px;
}

.tabla-code {
  background: var(--input-bg);
  border: 1px solid var(--border-color);
  color: var(--text-primary);
  padding: 2px 7px;
  border-radius: 6px;
  font-size: 12px;
}

.pill {
  display: inline-block;
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  background: var(--input-bg);
  color: var(--text-secondary);
  border: 1px solid var(--border-color);
}

.pill.insert {
  background: rgba(46, 204, 113, 0.14);
  color: #2ECC71;
  border-color: rgba(46, 204, 113, 0.35);
}

.pill.update,
.pill.reasignar,
.pill.transferir {
  background: rgba(52, 152, 219, 0.14);
  color: #3498DB;
  border-color: rgba(52, 152, 219, 0.35);
}

.pill.delete {
  background: rgba(231, 76, 60, 0.14);
  color: #E74C3C;
  border-color: rgba(231, 76, 60, 0.35);
}

.detalle-json {
  margin: 0;
  max-width: 380px;
  max-height: 96px;
  overflow: auto;
  background: var(--input-bg);
  border: 1px solid var(--border-color);
  border-radius: 8px;
  padding: 7px 9px;
  font-size: 11px;
  color: var(--text-primary);
}

.paginacion-bar {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 14px;
}
</style>