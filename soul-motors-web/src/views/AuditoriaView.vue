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
            <option v-for="t in tablas" :key="t" :value="t">{{ formatearTabla(t) }}</option>
          </select>
        </div>

        <div class="filtro-campo">
          <label for="au-accion">Acción</label>
          <select id="au-accion" v-model="filtros.accion" @change="buscar(0)">
            <option value="">Todas</option>
            <option value="INSERT">Creación</option>
            <option value="UPDATE">Actualización</option>
            <option value="DELETE">Eliminación</option>
            <option value="REASIGNAR">Reasignación</option>
            <option value="TRANSFERIR">Transferencia</option>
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

      <div v-if="errorMsg" class="au-error" role="alert">
        <strong>Error al consultar auditoría:</strong> {{ errorMsg }}
      </div>

      <section class="au-panel">
        <div class="au-meta">
          <span>Total de registros: <strong>{{ paginacion.totalElementos }}</strong></span>
          <span>Página {{ paginacion.pagina + 1 }} de {{ totalPaginasSeguro }}</span>
        </div>

        <div v-if="cargando && !registros.length" class="au-vacio">
          Consultando registros de auditoría...
        </div>

        <div v-else-if="errorMsg && !registros.length" class="au-vacio">
          No se pudieron cargar los registros debido a un error del servidor.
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
                <th class="col-usuario">Usuario</th>
                <th>Tabla</th>
                <th>Acción</th>
                <th class="col-detalle">Detalle</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="reg in registros" :key="reg.id">
                <td class="nowrap col-id">#{{ reg.id }}</td>
                <td class="nowrap col-fecha">
                  <div class="fecha-principal">{{ separarFechaHora(reg.creadoAt).fecha }}</div>
                  <div v-if="separarFechaHora(reg.creadoAt).hora" class="hora-secundaria">
                    {{ separarFechaHora(reg.creadoAt).hora }}
                  </div>
                </td>
                <td class="col-usuario">
                  <div class="usuario-nombre">{{ formatearUsuario(reg) }}</div>
                  <small v-if="reg.usuarioId" class="usuario-meta">
                    ID {{ reg.usuarioId }}<span v-if="reg.usuarioUsername"> · @{{ reg.usuarioUsername }}</span>
                  </small>
                </td>
                <td class="col-tabla">
                  <span class="tabla-label">{{ formatearTabla(reg.tablaAfectada) }}</span>
                </td>
                <td class="nowrap">
                  <span class="pill" :class="claseAccion(reg.accion)">
                    {{ traducirAccion(reg.accion) }}
                  </span>
                </td>
                <td class="col-detalle">
                  <div class="detalle-celda">
                    <p class="detalle-resumen">{{ resumirDetalle(reg) }}</p>
                    <button type="button" class="btn-ver-detalle" @click="abrirModalDetalle(reg)">
                      Ver detalle
                    </button>
                  </div>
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

      <div v-if="registroSeleccionado" class="au-modal-backdrop" @click.self="cerrarModalDetalle">
        <div class="au-modal" role="dialog" aria-modal="true" aria-labelledby="au-modal-titulo">
          <div class="au-modal-header">
            <div>
              <h3 id="au-modal-titulo">Detalle del registro #{{ registroSeleccionado.id }}</h3>
              <p class="au-modal-sub">
                {{ formatearTabla(registroSeleccionado.tablaAfectada) }} · {{ traducirAccion(registroSeleccionado.accion) }} · {{ formatearFechaHora(registroSeleccionado.creadoAt) }}
              </p>
            </div>
            <button type="button" class="btn-limpiar" @click="cerrarModalDetalle">Cerrar</button>
          </div>
          <div class="au-detalle-tabla">
            <table v-if="detalleModal.filas.length">
              <thead>
                <tr>
                  <th>Campo</th>
                  <th v-if="detalleModal.hayAnterior">Anterior</th>
                  <th>{{ detalleModal.hayAnterior ? 'Nuevo' : 'Valor' }}</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(f, i) in detalleModal.filas" :key="i">
                  <td class="au-dt-campo">{{ f.campo }}</td>
                  <td v-if="detalleModal.hayAnterior" class="au-dt-ant">{{ f.anterior }}</td>
                  <td class="au-dt-nuevo">{{ f.nuevo }}</td>
                </tr>
              </tbody>
            </table>
            <p v-else class="au-modal-sub">Sin cambios con datos legibles para este registro.</p>
          </div>
        </div>
      </div>
    </div>
  </AppShell>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ClipboardList, DollarSign, LayoutDashboard, Package, Users } from 'lucide-vue-next'
import AppShell from '../components/AppShell.vue'
import { consultarAuditoria, listarTablasAuditadas } from '../services/auditoriaService'
import { normalizarRol, obtenerRolActual } from '../utils/authRol'
import { navItemsPorRol } from '../config/navItems'

// userEmail lo pasa App.vue a todas las vistas; se declara para que AppShell sea el
// único nodo raíz y la prop no quede como atributo suelto (evita los [Vue warn]).
defineProps({ isDarkMode: Boolean, userEmail: String })
const emit = defineEmits(['change-view', 'toggle-theme'])

const router = useRouter()

const navItems = computed(() => navItemsPorRol(normalizarRol(obtenerRolActual())))

const handleNavigate = (key) => {
  if (key === 'auditoria') return
  emit('change-view', key)

  const rol = normalizarRol(obtenerRolActual())
  const routesMap = {
    ordenes: '/ordenes',
    finanzas: rol === 'ADMINISTRADOR' ? '/admin?seccion=finanzas' : '/gerente',
    auditoria: '/auditoria',
    'dashboard-bi': '/dashboard-bi',
    proveedores: '/proveedores',
    inventario: '/inventario',
    trabajadores: '/trabajadores'
  }

  const target = routesMap[key]
  if (!target || !router?.currentRoute?.value) return
  if (router.currentRoute.value.path === target.split('?')[0]) return

  router.push(target).catch(() => {})
}

const registros = ref([])
const tablas = ref([])
const conectadoApi = ref(false)
const cargando = ref(false)
const errorMsg = ref('')
const registroSeleccionado = ref(null)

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

const TABLAS_MAP = {
  pedido_proveedor: 'Pedidos a Proveedores',
  orden_trabajo: 'Órdenes de Trabajo',
  tarea: 'Tareas',
  pieza: 'Inventario / Piezas',
  mov_caja: 'Movimientos de Caja',
  detalle_venta: 'Detalle de Venta'
}

const ACCIONES_MAP = {
  INSERT: 'CREACIÓN',
  UPDATE: 'ACTUALIZACIÓN',
  DELETE: 'ELIMINACIÓN',
  REASIGNAR: 'REASIGNACIÓN',
  TRANSFERIR: 'TRANSFERENCIA'
}

const CAMPOS_MAP = {
  id: 'ID',
  sku: 'Código',
  nombre: 'Nombre',
  concepto: 'Concepto',
  estado: 'Estado',
  stock_actual: 'Stock actual',
  stock_maximo: 'Stock máximo',
  stockAnterior: 'Stock anterior',
  stockNuevo: 'Stock nuevo',
  estadoAnterior: 'Estado anterior',
  estadoNuevo: 'Estado nuevo',
  monto: 'Monto',
  total_costo: 'Total costo',
  subtotal: 'Subtotal',
  cantidad: 'Cantidad',
  metodo_pago: 'Método de pago',
  tipo_movimiento: 'Tipo de movimiento',
  pedidoId: 'Pedido',
  proveedorAnteriorId: 'Proveedor anterior',
  proveedorNuevoId: 'Proveedor nuevo',
  motivo: 'Motivo',
  motivo_incumplimiento: 'Motivo incumplimiento',
  tareaId: 'Tarea',
  empleadoAusenteId: 'Empleado anterior',
  nuevoResponsableId: 'Nuevo responsable',
  ordenId: 'Orden',
  venta_id: 'Venta'
}

const CAMPOS_OCULTOS = new Set([
  'creado_at',
  'actualizado_at',
  'fecha_movimiento',
  'fecha_pago',
  'fecha_pedido',
  'fecha_entrega_real',
  'fecha_entrega_estimada',
  'imagen_url',
  'usuario_id',
  'proveedor_id',
  'pedido_origen_id',
  'orden_id',
  'pieza_id',
  'pago_id',
  'referencia_comprobante',
  'categoria',
  'sistema',
  'precio_venta'
])

function formatearUsuario(reg) {
  const raw = String(reg?.usuarioNombre || '').trim()
  if (!raw || /trigger/i.test(raw) || /^sistema\s*\/\s*trigger/i.test(raw)) {
    return 'Automático (Sistema)'
  }
  return raw
}

function formatearTabla(tabla) {
  if (!tabla) return 'General'
  const key = String(tabla).trim()
  if (TABLAS_MAP[key]) return TABLAS_MAP[key]
  return key
    .replace(/_/g, ' ')
    .replace(/\b\w/g, (c) => c.toUpperCase())
}

function traducirAccion(accion) {
  if (!accion) return 'SIN ACCIÓN'
  const key = String(accion).trim().toUpperCase()
  return ACCIONES_MAP[key] || key
}

function claseAccion(accion) {
  const key = String(accion || '').trim().toUpperCase()
  if (key === 'INSERT' || key === 'CREACIÓN') return 'insert'
  if (key === 'DELETE' || key === 'ELIMINACIÓN') return 'delete'
  if (key === 'REASIGNAR' || key === 'REASIGNACIÓN') return 'reasignar'
  if (key === 'TRANSFERIR' || key === 'TRANSFERENCIA') return 'transferir'
  return 'update'
}

function intentarParsearJson(texto) {
  if (typeof texto !== 'string') return null
  const limpio = texto.trim()
  if (!limpio) return null
  try {
    return JSON.parse(limpio)
  } catch {
    return null
  }
}

function extraerBloquesTexto(raw) {
  if (!raw) return null
  if (typeof raw === 'object') {
    return { nuevo: raw.nuevo ?? raw.Nuevo ?? null, anterior: raw.anterior ?? raw.Anterior ?? null, plano: raw }
  }
  const str = String(raw).trim()
  if (!str || str === '{}') return null

  const jsonDirecto = intentarParsearJson(str)
  if (jsonDirecto && typeof jsonDirecto === 'object') {
    if ('nuevo' in jsonDirecto || 'anterior' in jsonDirecto || 'Nuevo' in jsonDirecto || 'Anterior' in jsonDirecto) {
      return {
        nuevo: jsonDirecto.nuevo ?? jsonDirecto.Nuevo ?? null,
        anterior: jsonDirecto.anterior ?? jsonDirecto.Anterior ?? null,
        plano: null
      }
    }
    return { nuevo: jsonDirecto, anterior: null, plano: jsonDirecto }
  }

  const markerNuevo = 'Nuevo:'
  const markerAnterior = '· Anterior:'
  const markerRegistro = '· Registro id:'

  const idxNuevo = str.indexOf(markerNuevo)
  if (idxNuevo !== -1) {
    const idxAnt = str.indexOf(markerAnterior, idxNuevo)
    const idxReg = str.indexOf(markerRegistro, idxAnt !== -1 ? idxAnt : idxNuevo)

    const parteNuevo = idxAnt !== -1
      ? str.slice(idxNuevo + markerNuevo.length, idxAnt).trim()
      : (idxReg !== -1 ? str.slice(idxNuevo + markerNuevo.length, idxReg).trim() : str.slice(idxNuevo + markerNuevo.length).trim())

    const parteAnterior = idxAnt !== -1
      ? (idxReg !== -1 ? str.slice(idxAnt + markerAnterior.length, idxReg).trim() : str.slice(idxAnt + markerAnterior.length).trim())
      : ''

    const parteRegistro = idxReg !== -1
      ? str.slice(idxReg + markerRegistro.length).trim()
      : ''

    return {
      nuevo: intentarParsearJson(parteNuevo),
      anterior: intentarParsearJson(parteAnterior),
      registroId: parteRegistro
    }
  }

  return { plano: { Resumen: str } }
}

function formatearValorCampo(clave, valor) {
  if (valor === null || valor === undefined || valor === '') return ''
  if (typeof valor === 'boolean') return valor ? 'Sí' : 'No'
  if (typeof valor === 'object') return ''
  if ((clave === 'monto' || clave === 'total_costo' || clave === 'subtotal') && !Number.isNaN(Number(valor))) {
    return `$ ${Number(valor).toLocaleString('es-CO')}`
  }
  return String(valor)
}

function resumirObjeto(obj) {
  if (!obj || typeof obj !== 'object') return []
  const prioridades = ['sku', 'nombre', 'concepto', 'estado', 'stock_actual', 'stock_maximo', 'monto', 'total_costo', 'subtotal', 'cantidad', 'metodo_pago', 'tipo_movimiento', 'motivo_incumplimiento', 'id']
  const entradas = Object.entries(obj).filter(([k, v]) => {
    if (CAMPOS_OCULTOS.has(k)) return false
    const txt = formatearValorCampo(k, v)
    return Boolean(txt)
  })

  entradas.sort(([a], [b]) => {
    const ia = prioridades.indexOf(a)
    const ib = prioridades.indexOf(b)
    if (ia === -1 && ib === -1) return 0
    if (ia === -1) return 1
    if (ib === -1) return -1
    return ia - ib
  })

  return entradas.slice(0, 4).map(([k, v]) => {
    const etiqueta = CAMPOS_MAP[k] || k.replace(/_/g, ' ').replace(/^\w/, (c) => c.toUpperCase())
    return `${etiqueta}: ${formatearValorCampo(k, v)}`
  })
}

function resumirDetalle(reg) {
  const accionTexto = traducirAccion(reg?.accion).toLowerCase()
  const tablaTexto = formatearTabla(reg?.tablaAfectada)
  const bloques = extraerBloquesTexto(reg?.detalle)

  if (!bloques) {
    return `Registro ${accionTexto} en ${tablaTexto}.`
  }

  if (bloques.plano && bloques.plano.Resumen) {
    return bloques.plano.Resumen
  }

  const resumenNuevo = resumirObjeto(bloques.nuevo)
  const identificacion = resumenNuevo.length ? resumenNuevo.join(' · ') : (bloques.registroId ? `Ref. #${bloques.registroId}` : tablaTexto)

  return `Registro ${accionTexto} (${tablaTexto}): ${identificacion}`
}

function formatearJsonModal(reg) {
  const raw = reg?.detalle
  if (!raw) return '{}'
  if (typeof raw === 'object') {
    return JSON.stringify(raw, null, 2)
  }
  const str = String(raw).trim()
  const jsonDirecto = intentarParsearJson(str)
  if (jsonDirecto) {
    return JSON.stringify(jsonDirecto, null, 2)
  }

  const bloques = extraerBloquesTexto(str)
  if (bloques && (bloques.nuevo || bloques.anterior || bloques.registroId)) {
    const estructurado = {}
    if (bloques.registroId) estructurado.registroId = bloques.registroId
    if (bloques.nuevo) estructurado.nuevo = bloques.nuevo
    if (bloques.anterior) estructurado.anterior = bloques.anterior
    return JSON.stringify(estructurado, null, 2)
  }

  return str
}

function etiquetaCampo(k) {
  return CAMPOS_MAP[k] || String(k).replace(/_/g, ' ').replace(/^\w/, (c) => c.toUpperCase())
}

function esFechaISO(v) {
  return typeof v === 'string' && /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(v)
}

function formatearValorTabla(clave, valor) {
  if (valor === null || valor === undefined || valor === '') return 'Sin dato'
  if (typeof valor === 'boolean') return valor ? 'Sí' : 'No'
  if (typeof valor === 'object') {
    try { return JSON.stringify(valor) } catch { return '—' }
  }
  const k = String(clave).toLowerCase()
  if (esFechaISO(valor)) {
    const d = new Date(valor)
    if (!Number.isNaN(d.getTime())) {
      return new Intl.DateTimeFormat('es-CO', { dateStyle: 'short', timeStyle: 'short' }).format(d)
    }
  }
  if (/(monto|costo|subtotal|precio|total|valor)/.test(k) && !Number.isNaN(Number(valor))) {
    return `$ ${Number(valor).toLocaleString('es-CO')}`
  }
  return String(valor)
}

// Convierte el campo "detalle" en filas legibles (Campo | Anterior | Nuevo).
function construirFilasDetalle(reg) {
  const bloques = extraerBloquesTexto(reg?.detalle)
  if (!bloques) return { filas: [], hayAnterior: false }

  if (bloques.plano && bloques.plano.Resumen) {
    return { filas: [{ campo: 'Resumen', anterior: '', nuevo: bloques.plano.Resumen }], hayAnterior: false }
  }

  const nuevo = bloques.nuevo && typeof bloques.nuevo === 'object'
    ? bloques.nuevo
    : (bloques.plano && typeof bloques.plano === 'object' ? bloques.plano : {})
  const anterior = bloques.anterior && typeof bloques.anterior === 'object' ? bloques.anterior : {}
  const hayAnterior = Object.keys(anterior).length > 0

  const claves = Array.from(new Set([...Object.keys(anterior), ...Object.keys(nuevo)]))
    .filter((k) => !CAMPOS_OCULTOS.has(k))

  const filas = claves.map((k) => ({
    campo: etiquetaCampo(k),
    anterior: (k in anterior) ? formatearValorTabla(k, anterior[k]) : (hayAnterior ? 'Sin dato' : '—'),
    nuevo: (k in nuevo) ? formatearValorTabla(k, nuevo[k]) : 'Sin dato'
  }))

  if (bloques.registroId) {
    filas.unshift({ campo: 'ID de registro', anterior: hayAnterior ? '—' : '', nuevo: `#${bloques.registroId}` })
  }

  return { filas, hayAnterior }
}

const detalleModal = computed(() => construirFilasDetalle(registroSeleccionado.value))

function abrirModalDetalle(reg) {
  registroSeleccionado.value = reg
}

function cerrarModalDetalle() {
  registroSeleccionado.value = null
}

function manejarTeclaEscape(e) {
  if (e.key === 'Escape' && registroSeleccionado.value) {
    cerrarModalDetalle()
  }
}

const fechaCortaFormatter = new Intl.DateTimeFormat('es-CO', {
  dateStyle: 'short'
})

const horaCortaFormatter = new Intl.DateTimeFormat('es-CO', {
  hour: 'numeric',
  minute: '2-digit',
  hour12: true
})

const fechaFormatter = new Intl.DateTimeFormat('es-CO', {
  dateStyle: 'short',
  timeStyle: 'medium'
})

function separarFechaHora(valor) {
  if (!valor) return { fecha: '-', hora: '' }
  const d = new Date(valor)
  if (Number.isNaN(d.getTime())) {
    const partes = String(valor).split(',')
    return {
      fecha: partes[0]?.trim() || String(valor),
      hora: partes.slice(1).join(',').trim()
    }
  }
  return {
    fecha: fechaCortaFormatter.format(d),
    hora: horaCortaFormatter.format(d)
  }
}

function formatearFechaHora(valor) {
  if (!valor) return '-'
  const d = new Date(valor)
  if (Number.isNaN(d.getTime())) return String(valor)
  return fechaFormatter.format(d)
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
    conectadoApi.value = false
    registros.value = []
    paginacion.value = {
      pagina: 0,
      tamanio: paginacion.value.tamanio || 20,
      totalElementos: 0,
      totalPaginas: 1
    }
    errorMsg.value = err?.message || 'No se pudo consultar la auditoría.'
  } finally {
    cargando.value = false
  }
}

onMounted(async () => {
  window.addEventListener('keydown', manejarTeclaEscape)
  try {
    const lista = await listarTablasAuditadas()
    tablas.value = Array.isArray(lista) ? lista : []
  } catch (err) {
    tablas.value = []
    if (!errorMsg.value) {
      errorMsg.value = err?.message || 'No se pudieron cargar las tablas de auditoría.'
    }
  }
  await buscar(0)
})

onUnmounted(() => {
  window.removeEventListener('keydown', manejarTeclaEscape)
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
  font-weight: 700;
  padding: 7px 12px;
  border-radius: 999px;
  background: rgba(231, 76, 60, 0.16);
  color: #f87171;
  border: 1px solid rgba(248, 113, 113, 0.35);
}

.au-badge.online {
  background: rgba(46, 204, 113, 0.16);
  color: #4ade80;
  border-color: rgba(74, 222, 128, 0.35);
}

.btn-primario,
.btn-refrescar,
.btn-limpiar,
.btn-ver-detalle {
  border-radius: 10px;
  font-size: 13px;
  font-weight: 700;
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
  color: #fb923c;
}

.btn-ver-detalle {
  padding: 6px 12px;
  font-size: 12px;
  font-weight: 700;
  background: rgba(230, 126, 34, 0.12);
  color: #fb923c;
  border-color: rgba(230, 126, 34, 0.5);
  white-space: nowrap;
  flex-shrink: 0;
}

.btn-ver-detalle:hover {
  background: rgba(230, 126, 34, 0.22);
  border-color: #fb923c;
  color: #fed7aa;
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
  font-weight: 500;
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
  background: rgba(231, 76, 60, 0.14);
  border: 1px solid rgba(248, 113, 113, 0.45);
  color: #fca5a5;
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
  font-weight: 600;
  color: var(--text-secondary);
  margin-bottom: 14px;
}

.au-meta strong {
  color: var(--text-primary);
  font-weight: 700;
}

.au-vacio {
  padding: 32px 16px;
  text-align: center;
  color: var(--text-secondary);
  font-size: 13px;
  font-weight: 500;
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
  padding: 13px 12px;
  border-bottom: 1px solid var(--border-color);
  text-align: left;
  vertical-align: middle;
}

.au-tabla th {
  font-size: 11px;
  color: var(--text-secondary);
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.05em;
}

.col-id {
  color: #ef4444;
  font-weight: 700;
  font-size: 13px;
}

.col-fecha {
  min-width: 115px;
}

.fecha-principal {
  color: var(--text-primary);
  font-weight: 700;
  font-size: 13px;
  line-height: 1.3;
}

.hora-secundaria {
  color: var(--text-secondary);
  font-weight: 600;
  font-size: 12px;
  line-height: 1.3;
  margin-top: 2px;
}

.col-usuario {
  min-width: 185px;
}

.col-detalle {
  min-width: 320px;
  max-width: 560px;
}

.nowrap {
  white-space: nowrap;
}

.usuario-nombre {
  font-weight: 700;
  color: var(--text-primary);
  font-size: 13px;
  line-height: 1.3;
}

.usuario-meta {
  display: inline-block;
  color: var(--text-secondary);
  font-weight: 600;
  font-size: 12px;
  margin-top: 2px;
}

.col-tabla .tabla-label {
  display: inline-block;
  background: transparent;
  border: none;
  padding: 0;
  color: var(--text-primary);
  font-size: 13px;
  font-weight: 700;
  white-space: nowrap;
}

.pill {
  display: inline-block;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.02em;
  background: var(--input-bg);
  color: var(--text-primary);
  border: 1px solid var(--border-color);
}

.pill.insert {
  background: rgba(34, 197, 94, 0.16);
  color: #4ade80;
  border-color: rgba(74, 222, 128, 0.35);
}

.pill.update,
.pill.reasignar,
.pill.transferir {
  background: rgba(59, 130, 246, 0.18);
  color: #60a5fa;
  border-color: rgba(96, 165, 250, 0.35);
}

.pill.delete {
  background: rgba(239, 68, 68, 0.18);
  color: #f87171;
  border-color: rgba(248, 113, 113, 0.38);
}

.detalle-celda {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.detalle-resumen {
  margin: 0;
  flex: 1;
  min-width: 0;
  line-height: 1.45;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  overflow-wrap: anywhere;
  word-break: break-word;
}

.paginacion-bar {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 14px;
}

.au-modal-backdrop {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.65);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  z-index: 1000;
}

.au-modal {
  width: 100%;
  max-width: 720px;
  max-height: 85vh;
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: 16px;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 14px;
  box-shadow: 0 20px 50px rgba(0, 0, 0, 0.35);
}

.au-modal-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.au-modal-header h3 {
  margin: 0 0 4px;
  font-size: 16px;
  font-weight: 700;
  color: var(--text-primary);
}

.au-modal-sub {
  margin: 0;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
}

.au-detalle-tabla {
  overflow: auto;
  max-height: 60vh;
  border: 1px solid var(--border-color);
  border-radius: 12px;
}
.au-detalle-tabla table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.au-detalle-tabla thead th {
  position: sticky;
  top: 0;
  background: var(--input-bg);
  text-align: left;
  padding: 10px 12px;
  font-size: 12px;
  font-weight: 700;
  color: var(--text-secondary);
  border-bottom: 1px solid var(--border-color);
}
.au-detalle-tabla td {
  padding: 9px 12px;
  border-bottom: 1px solid var(--border-color);
  color: var(--text-primary);
  vertical-align: top;
  overflow-wrap: anywhere;
}
.au-dt-campo { font-weight: 700; color: var(--text-primary); width: 32%; }
.au-dt-ant { color: var(--text-secondary); }
.au-dt-nuevo { color: #4ade80; font-weight: 600; }
.light .au-dt-nuevo { color: #15803d; }

/* Legibilidad en tema claro: oscurecer los acentos usados como texto sobre tintes claros. */
.light .au-badge { color: #b91c1c; }
.light .au-badge.online { color: #15803d; }
.light .pill.insert { color: #15803d; }
.light .pill.update,
.light .pill.reasignar,
.light .pill.transferir { color: #1d4ed8; }
.light .col-id { color: #dc2626; }
</style>