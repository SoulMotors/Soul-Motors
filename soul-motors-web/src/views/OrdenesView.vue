<template>
  <AppShell
    :isDarkMode="isDarkMode"
    :navItems="navItems"
    activeKey="ordenes"
    title="Gestión de Órdenes de Servicio"
    @navigate="handleNavigate"
    @toggle-theme="$emit('toggle-theme')"
    @logout="handleLogout"
  >
    <section class="card">
      <div class="toolbar">
        <div class="toolbar-left">
          <h3>Órdenes Activas en Taller</h3>
          <span class="pill-count">{{ ordenesFiltradas.length }} órdenes</span>
        </div>

        <div class="toolbar-right">
          <button v-if="puedeCrearOrden" type="button" class="btn-nueva-orden" @click="showNuevaOrden = true">
            <Plus :size="15" /> Nueva orden de servicio
          </button>
          <div class="search-box">
            <Search :size="15" class="search-ico" />
            <input v-model="busqueda" type="text" placeholder="Buscar placa, cliente u orden..." />
          </div>

          <select v-model="filtroEstado" class="filter-select">
            <option value="">Todos los estados</option>
            <option value="Diagnostico">Diagnostico</option>
            <option value="Pendiente">Pendiente</option>
            <option value="En proceso">En proceso</option>
            <option value="Finalizada">Finalizada</option>
            <option value="Entregada">Entregada</option>
            <option value="Cancelada">Cancelada</option>
          </select>
        </div>
      </div>

      <div v-if="mensajeFeedback" class="feedback-banner" :class="tipoFeedback">
        {{ mensajeFeedback }}
      </div>

      <div class="table-container">
        <table class="orders-table">
          <thead>
            <tr>
              <th>N° Orden</th>
              <th>Cliente y Vehículo</th>
              <th>Servicio, Garantía y Total</th>
              <th>Mecánico Asignado</th>
              <th>Estado</th>
              <th style="text-align: right;">Gestión Técnica</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="orden in ordenesFiltradas" :key="String(orden.id)">
              <td>
                <strong class="order-id">{{ orden.codigoDisplay || orden.id }}</strong>
                <small class="sub-text">{{ orden.fechaIngreso }}</small>
                <small v-if="orden.ordenPadreGarantiaId" class="warranty-ref">
                  Reingreso Gar.: {{ orden.ordenPadreGarantiaId }}
                </small>
              </td>

              <td>
                <strong>{{ orden.cliente }}</strong>
                <small class="sub-text">{{ orden.vehiculo }} · <span class="plate">{{ orden.placa }}</span></small>
              </td>

              <td>
                <span class="service-text">{{ orden.servicio }}</span>
                <div class="mini-tags">
                  <span class="mini-tag" :class="{ certified: orden.garantia?.certificada || orden.garantia?.estadoGarantia === 'VIGENTE' || orden.garantia?.estadoGarantia === 'RECLAMADA' }">
                    <ShieldCheck :size="12" />
                    {{ etiquetaGarantia(orden) }}
                  </span>
                  <span class="mini-tag">
                    <Wrench :size="12" /> {{ orden.cantidadPiezas ?? (orden.solicitudesPiezas || []).length }} pieza(s)
                  </span>
                  <span v-if="orden.checklistCompletados" class="mini-tag">
                    <ClipboardCheck :size="12" /> {{ orden.checklistCompletados }} de checklist
                  </span>
                  <span class="mini-tag total-pill">
                    Total: {{ formatCOP(calcularTotalOrden(orden)) }}
                  </span>
                </div>
              </td>

              <td class="mech-cell" @click.stop>
                <div class="mech-dropdown">
                  <button
                    type="button"
                    class="mech-trigger"
                    :disabled="esEstadoTerminal(orden.estado)"
                    @click="toggleDropdown(orden.id)"
                  >
                    <div class="mech-info">
                      <strong>{{ getMecanico(orden.mecanicoId)?.nombre || orden.mecanicoNombre || 'Sin asignar' }}</strong>
                      <div class="load-bar">
                        <div
                          class="load-fill"
                          :style="{
                            width: getPorcentajeCarga(getMecanico(orden.mecanicoId)) + '%',
                            backgroundColor: getColorCarga(getMecanico(orden.mecanicoId))
                          }"
                        ></div>
                      </div>
                    </div>
                    <span class="load-ratio">
                      {{ getMecanico(orden.mecanicoId)?.ordenesActivas ?? 0 }}/{{ getMecanico(orden.mecanicoId)?.capacidadMaxima ?? 5 }}
                    </span>
                    <ChevronDown :size="15" />
                  </button>

                  <div v-if="dropdownAbierto === orden.id && !esEstadoTerminal(orden.estado)" class="mech-menu">
                    <div class="mech-menu-header">Seleccionar mecánico según carga</div>
                    <button
                      v-for="mec in mecanicos"
                      :key="String(mec.id)"
                      type="button"
                      class="mech-option"
                      :class="{ selected: String(mec.id) === String(orden.mecanicoId) }"
                      @click="asignarMecanico(orden, mec.id)"
                    >
                      <div class="opt-top">
                        <strong>{{ mec.nombre }}</strong>
                        <span class="opt-badge" :style="{ color: getColorCarga(mec) }">
                          {{ mec.ordenesActivas }}/{{ mec.capacidadMaxima }} órdenes ({{ getPorcentajeCarga(mec) }}%)
                        </span>
                      </div>
                      <small>{{ mec.especialidad }}</small>
                      <div class="load-bar full">
                        <div
                          class="load-fill"
                          :style="{ width: getPorcentajeCarga(mec) + '%', backgroundColor: getColorCarga(mec) }"
                        ></div>
                      </div>
                    </button>
                  </div>
                </div>
              </td>

              <td>
                <span class="status-badge" :class="slugEstado(orden.estado)">{{ orden.estado }}</span>
                <small v-if="orden.motivoCancelacion" class="sub-text">Motivo: {{ orden.motivoCancelacion }}</small>
              </td>

              <td class="actions-col">
                <button
                  type="button"
                  class="action-btn"
                  :class="{ active: ordenSeleccionada?.id === orden.id }"
                  :disabled="esEstadoTerminal(orden.estado)"
                  @click="seleccionarOrdenLiquidacion(orden)"
                  title="Mano de Obra, Cobertura de Garantía y Total"
                >
                  <Calculator :size="15" /> Liquidación
                </button>
                <button
                  type="button"
                  class="action-btn"
                  :disabled="esEstadoTerminal(orden.estado)"
                  @click="ordenGarantia = orden"
                  title="Checklist Técnico y Garantía"
                >
                  <ClipboardCheck :size="15" /> Garantía
                </button>
                <button
                  type="button"
                  class="action-btn orange"
                  @click="abrirPiezas(orden)"
                  title="Solicitar o Aprobar Piezas"
                >
                  <Cog :size="15" /> Piezas
                </button>
              </td>
            </tr>
            <tr v-if="ordenesFiltradas.length === 0">
              <td colspan="6" class="empty-row">
                No se encontraron órdenes que coincidan con el filtro aplicado.
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <section v-if="ordenLiquidacionActiva && !esMecanico" ref="liquidacionRef" class="card liquidation-card">
      <div class="liq-header">
        <div>
          <span class="section-tag">Liquidación de Orden</span>
          <h3>{{ ordenLiquidacionActiva.estado === 'EN_PROCESO' ? 'Resumen de Costos y Garantía' : 'Mano de Obra, Cobertura de Garantía y Total' }} — {{ ordenLiquidacionActiva.codigoDisplay || ordenLiquidacionActiva.id }}</h3>
          <small class="sub-text">
            {{ ordenLiquidacionActiva.cliente }} · {{ ordenLiquidacionActiva.vehiculo }} ({{ ordenLiquidacionActiva.placa }}) · Estado: <strong>{{ ordenLiquidacionActiva.estado }}</strong>
          </small>
        </div>
        <button type="button" class="btn-ghost" @click="ordenSeleccionadaId = null">Ocultar detalle</button>
      </div>

      <!-- BUG-09: estado de los datos de liquidación. Mientras cargan o si fallan, se bloquean
           las operaciones (mano de obra y pago) que dependen de datos actualizados. -->
      <p v-if="cargandoDetalles" class="liq-banner info">Cargando detalles y costos actualizados…</p>
      <div v-else-if="errorDetalles" class="liq-banner error" role="alert">
        <span>{{ errorDetalles }}</span>
        <button type="button" class="btn-ghost sm" @click="reintentarDetallesLiquidacion">Reintentar</button>
      </div>

      <div class="liq-grid">
        <div class="liq-box">
          <div class="liq-box-head">
            <Wrench :size="16" class="ico-amber" />
            <h4>Mano de Obra</h4>
          </div>
          <p class="liq-desc">Valor del servicio técnico asignado a la orden de trabajo.</p>

          <form class="labor-form" @submit.prevent="guardarManoObra">
            <label for="input-mano-obra">Costo de mano de obra (COP)</label>
            <div class="labor-row">
              <input
                id="input-mano-obra"
                type="number"
                min="0"
                step="1000"
                v-model.number="borradorManoObra"
                :disabled="esEstadoTerminal(ordenLiquidacionActiva.estado) || !esAdministrador || guardandoManoObra || !detallesListos"
                required
              />
              <button
                type="submit"
                class="btn-primary"
                :disabled="esEstadoTerminal(ordenLiquidacionActiva.estado) || !esAdministrador || guardandoManoObra || !detallesListos"
              >
                Guardar
              </button>
            </div>
            <small v-if="!esAdministrador" class="sub-text">
              Solo el rol ADMINISTRADOR puede editar la mano de obra.
            </small>
          </form>

          <div class="liq-line">
            <span>Mano de obra facturable</span>
            <strong>{{ formatCOP(manoObraFacturable(ordenLiquidacionActiva)) }}</strong>
          </div>
        </div>

        <div class="liq-box">
          <div class="liq-box-head">
            <ShieldCheck :size="16" class="ico-blue" />
            <h4>Cobertura de Garantía</h4>
          </div>
          <p class="liq-desc">Estado del certificado, vigencia y exención de ítems cubiertos.</p>

          <div class="cov-status-row">
            <span>Estado de garantía</span>
            <span class="cov-badge" :class="slugEstado(ordenLiquidacionActiva.garantia?.estadoGarantia || 'PENDIENTE')">
              {{ ordenLiquidacionActiva.garantia?.estadoGarantia || (ordenLiquidacionActiva.garantia?.certificada ? 'VIGENTE' : 'PENDIENTE') }}
            </span>
          </div>

          <div class="liq-line">
            <span>Vigencia configurada</span>
            <strong>
              {{ ordenLiquidacionActiva.garantia?.dias ?? 30 }} días / {{ ordenLiquidacionActiva.garantia?.kilometros ?? 1000 }} km
            </strong>
          </div>

          <div class="liq-line">
            <span>Piezas exentas por garantía</span>
            <strong class="text-green">{{ formatCOP(subtotalPiezasExentas(ordenLiquidacionActiva)) }}</strong>
          </div>

          <div class="liq-line">
            <span>Tipo de ingreso</span>
            <strong>{{ ordenLiquidacionActiva.ordenPadreGarantiaId ? `Reingreso (${ordenLiquidacionActiva.ordenPadreGarantiaId})` : 'Orden estándar' }}</strong>
          </div>
        </div>

        <div class="liq-box total-box">
          <div class="liq-box-head">
            <Calculator :size="16" class="ico-green" />
            <h4>Total de la Orden</h4>
          </div>
          <p class="liq-desc">Mano de obra + piezas aprobadas a precio histórico (excluyendo garantía).</p>

          <div class="liq-line">
            <span>Mano de obra</span>
            <span>{{ formatCOP(manoObraFacturable(ordenLiquidacionActiva)) }}</span>
          </div>

          <div class="liq-line">
            <span>Piezas aprobadas facturables</span>
            <span>{{ formatCOP(subtotalPiezasFacturables(ordenLiquidacionActiva)) }}</span>
          </div>

          <div class="liq-line">
            <span>Descuento por garantía</span>
            <span class="text-green">-{{ formatCOP(descuentoTotalGarantia(ordenLiquidacionActiva)) }}</span>
          </div>

          <div class="total-highlight">
            <span>Total a liquidar</span>
            <strong>{{ formatCOP(calcularTotalOrden(ordenLiquidacionActiva)) }}</strong>
          </div>

          <div
            v-if="!esEstadoTerminal(ordenLiquidacionActiva.estado)"
            class="payment-box"
            style="margin-top: 12px; display: flex; flex-wrap: wrap; gap: 10px; align-items: center;"
          >
            <select v-model="metodoPagoOrden" class="form-input" style="max-width: 210px;">
              <option value="EFECTIVO">Efectivo</option>
            </select>
            <button
              type="button"
              class="btn-primary"
              :disabled="registrandoPago || ordenLiquidacionActiva.estado !== 'FINALIZADA' || !detallesListos"
              @click="registrarPago"
            >
              {{ registrandoPago ? 'Registrando...' : 'Registrar pago y entregar' }}
            </button>
            <p v-if="ordenLiquidacionActiva.estado !== 'FINALIZADA'" style="width: 100%; margin: 4px 0 0; font-size: 12px; opacity: 0.8;">
              Solo puedes registrar el pago cuando la orden está FINALIZADA.
            </p>
            <p v-if="pagoError" role="alert" style="width: 100%; margin: 4px 0 0; font-size: 13px; color: #ef4444;">{{ pagoError }}</p>
          </div>

          <p
            v-if="ordenLiquidacionActiva.pago || pagoExitosoMsg"
            style="margin-top: 8px; font-size: 13px;"
          >
            {{
              pagoExitosoMsg ||
              `Pagado (${ordenLiquidacionActiva.pago.metodoPago}) por ${formatCOP(ordenLiquidacionActiva.pago.monto)}`
            }}
          </p>
        </div>
      </div>
    </section>

    <GarantiaChecklistModal
      v-if="ordenGarantia"
      :orden="ordenGarantia"
      @close="ordenGarantia = null"
      @save="actualizarGarantia"
    />

    <SolicitudPiezasModal
      v-if="ordenPiezas"
      :orden="ordenPiezas"
      @close="ordenPiezas = null"
      @update-parts="actualizarPiezas"
    />

    <NuevaOrdenModal
      v-if="showNuevaOrden"
      @close="showNuevaOrden = false"
      @created="onOrdenCreada"
    />
  </AppShell>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, watch, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import {
  DollarSign,
  LayoutDashboard,
  Package,
  Users,
  ClipboardList,
  Search,
  ChevronDown,
  ShieldCheck,
  Wrench,
  ClipboardCheck,
  Cog,
  Calculator,
  Plus
} from 'lucide-vue-next'
import AppShell from '../components/AppShell.vue'
import NuevaOrdenModal from '../components/NuevaOrdenModal.vue'
import GarantiaChecklistModal from '../components/GarantiaChecklistModal.vue'
import SolicitudPiezasModal from '../components/SolicitudPiezasModal.vue'
import { ordenesService, calcularTotalOrden } from '../services/ordenesService'
import { obtenerRolActual } from '../utils/authRol'
import { navItemsPorRol } from '../config/navItems'
import { extraerMensajeError } from '../utils/apiError'

defineProps({ isDarkMode: Boolean })
const emit = defineEmits(['change-view', 'toggle-theme'])

const route = useRoute()
const rolActual = ref(obtenerRolActual())
const refrescarRol = () => {
  rolActual.value = obtenerRolActual()
}
watch(() => route.fullPath, refrescarRol, { immediate: true })
const esMecanico = computed(() => rolActual.value === 'MECANICO')
const esAdministrador = computed(() => rolActual.value === 'ADMINISTRADOR')

const navItems = computed(() => navItemsPorRol(rolActual.value))

const handleNavigate = (key) => {
  dropdownAbierto.value = null
  emit('change-view', key)
}

const handleLogout = () => {
  dropdownAbierto.value = null
  emit('change-view', 'login')
}

const ordenes = ref([])
const mecanicos = ref([])
const busqueda = ref('')
const filtroEstado = ref('')
const dropdownAbierto = ref(null)
const ordenGarantia = ref(null)
const ordenPiezas = ref(null)
const ordenSeleccionadaId = ref(null)
const liquidacionRef = ref(null)
const borradorManoObra = ref(0)
const guardandoManoObra = ref(false)
// BUG-09: control de concurrencia y validez de datos de la liquidación.
// - liquidacionSeq descarta respuestas tardías de una orden que ya no es la seleccionada.
// - detallesListos indica que los detalles/costos reales se cargaron; mientras sea false
//   (carga en curso o fallo) se bloquean las operaciones de liquidación.
let liquidacionSeq = 0
const detallesListos = ref(false)
const cargandoDetalles = ref(false)
const errorDetalles = ref('')
const mensajeFeedback = ref('')
const tipoFeedback = ref('ok')
const metodoPagoOrden = ref('EFECTIVO')
const registrandoPago = ref(false)
const pagoExitosoMsg = ref('')

const slugEstado = (estado) => String(estado || '').toLowerCase().replace(/[\s_]+/g, '-')

const pagoError = ref('')
const registrarPago = async () => {
  const orden = ordenLiquidacionActiva.value
  if (!orden || registrandoPago.value) return
  // BUG-09: no se cobra sobre datos sin confirmar del backend.
  if (!detallesListos.value) {
    pagoError.value = 'Esperando los datos actualizados de la orden. Recárgalos antes de registrar el pago.'
    return
  }
  // BUG-09: el cobro solo procede sobre una orden FINALIZADA (evita el 409 silencioso
  // al intentar cobrar en DIAGNOSTICO u otros estados).
  if (orden.estado !== 'FINALIZADA') {
    pagoError.value = 'Solo puedes registrar el pago cuando la orden está FINALIZADA.'
    return
  }
  registrandoPago.value = true
  pagoError.value = ''
  pagoExitosoMsg.value = ''
  try {
    const montoActual = calcularTotalOrden(orden)
    const actualizada = await ordenesService.registrarPagoOrden(orden.id, {
      metodoPago: metodoPagoOrden.value,
      monto: montoActual,
      marcarEntregada: true
    })
    const idx = ordenes.value.findIndex((o) => String(o.id) === String(orden.id))
    if (idx !== -1) {
      ordenes.value[idx] = { ...ordenes.value[idx], ...actualizada }
    }
    tipoFeedback.value = 'ok'
    pagoExitosoMsg.value = `Pago registrado (${metodoPagoOrden.value}) por ${formatCOP(montoActual)}.`
  } catch (err) {
    // Muestra el mensaje real del servidor (formato ApiError: `mensaje`, incluido 409
    // Conflict) en un banner visible.
    const msg = extraerMensajeError(err, 'No se pudo registrar el pago de la orden.')
    tipoFeedback.value = 'error'
    mensajeFeedback.value = msg
    pagoError.value = msg
  } finally {
    registrandoPago.value = false
  }
}

const cerrarDropdown = () => {
  dropdownAbierto.value = null
}

onMounted(async () => {
  document.addEventListener('click', cerrarDropdown)
  refrescarRol()
  const [listaOrdenes, listaMecanicos] = await Promise.all([
    ordenesService.obtenerOrdenes(),
    ordenesService.obtenerMecanicos()
  ])
  ordenes.value = Array.isArray(listaOrdenes) ? listaOrdenes : []
  mecanicos.value = Array.isArray(listaMecanicos) ? listaMecanicos : []
  if (ordenes.value.length > 0) {
    ordenSeleccionadaId.value = ordenes.value[0].id
    borradorManoObra.value = Number(ordenes.value[0].costoManoObra) || 0
  }
})

onUnmounted(() => {
  document.removeEventListener('click', cerrarDropdown)
})

// #69 (BUG-03): alta de órdenes para ADMINISTRADOR y VENDEDOR. El Gerente es solo lectura.
const puedeCrearOrden = computed(() => rolActual.value === 'ADMINISTRADOR' || rolActual.value === 'VENDEDOR')
const showNuevaOrden = ref(false)
const onOrdenCreada = async ({ id, estado }) => {
  showNuevaOrden.value = false
  const lista = await ordenesService.obtenerOrdenes()
  ordenes.value = Array.isArray(lista) ? lista : []
  if (id != null) {
    ordenSeleccionadaId.value = id
    const nueva = ordenes.value.find((o) => String(o.id) === String(id))
    if (nueva) borradorManoObra.value = Number(nueva.costoManoObra) || 0
  }
  tipoFeedback.value = 'ok'
  mensajeFeedback.value = `Orden ${id ?? ''} creada correctamente (estado: ${estado || 'DIAGNOSTICO'}).`
}

const ordenSeleccionada = computed(() =>
  ordenes.value.find((o) => String(o.id) === String(ordenSeleccionadaId.value)) || null
)

const ordenLiquidacionActiva = computed(() => ordenSeleccionada.value)

watch(
  ordenSeleccionada,
  (nuevaOrden) => {
    if (nuevaOrden) {
      borradorManoObra.value = Number(nuevaOrden.costoManoObra) || 0
      pagoExitosoMsg.value = ''
    }
  },
  { immediate: true }
)

const ordenesFiltradas = computed(() => {
  const q = String(busqueda.value || '').trim().toLowerCase()
  const estadoFiltroSlug = filtroEstado.value ? slugEstado(filtroEstado.value) : ''

  return (ordenes.value || []).filter((o) => {
    if (!o || typeof o !== 'object') return false
    const matchEstado = !estadoFiltroSlug || slugEstado(o.estado) === estadoFiltroSlug
    if (!matchEstado) return false
    if (!q) return true

    const camposBusqueda = [
      o.id,
      o.numeroOrden,
      o.codigoDisplay,
      o.cliente,
      o.clienteNombre,
      o.placa,
      o.vehiculoPlaca,
      o.vehiculo,
      o.modelo,
      o.servicio
    ]

    return camposBusqueda.some((campo) =>
      String(campo ?? '').toLowerCase().includes(q)
    )
  })
})

const esEstadoTerminal = (estado) => {
  const s = slugEstado(estado)
  return s === 'entregada' || s === 'cancelada'
}

const getMecanico = (id) => mecanicos.value.find((m) => String(m.id) === String(id))
const getPorcentajeCarga = (mec) => {
  if (!mec || !mec.capacidadMaxima) return 0
  return Math.round((Number(mec.ordenesActivas || 0) / Number(mec.capacidadMaxima)) * 100)
}
const getColorCarga = (mec) => {
  const pct = getPorcentajeCarga(mec)
  if (pct >= 80) return '#E74C3C'
  if (pct >= 50) return '#F39C12'
  return '#2ECC71'
}

const toggleDropdown = (ordenId) => {
  const orden = ordenes.value.find((o) => String(o.id) === String(ordenId))
  if (orden && esEstadoTerminal(orden.estado)) return
  dropdownAbierto.value = String(dropdownAbierto.value) === String(ordenId) ? null : ordenId
}

const asignarMecanico = (orden, nuevoMecanicoId) => {
  if (esEstadoTerminal(orden.estado)) return
  if (String(orden.mecanicoId) !== String(nuevoMecanicoId)) {
    const anterior = getMecanico(orden.mecanicoId)
    const nuevo = getMecanico(nuevoMecanicoId)
    if (nuevo && Number(nuevo.ordenesActivas || 0) >= Number(nuevo.capacidadMaxima || 0)) {
      tipoFeedback.value = 'error'
      mensajeFeedback.value = `${nuevo.nombre} alcanzó su capacidad máxima de órdenes.`
      dropdownAbierto.value = null
      return
    }
    if (anterior && Number(anterior.ordenesActivas || 0) > 0) anterior.ordenesActivas--
    if (nuevo) nuevo.ordenesActivas = Number(nuevo.ordenesActivas || 0) + 1
    orden.mecanicoId = nuevoMecanicoId
    mensajeFeedback.value = ''
  }
  dropdownAbierto.value = null
}

const seleccionarOrdenLiquidacion = async (orden) => {
  const seq = ++liquidacionSeq
  ordenSeleccionadaId.value = orden.id
  borradorManoObra.value = Number(orden.costoManoObra) || 0
  mensajeFeedback.value = ''
  pagoExitosoMsg.value = ''
  // Hasta recibir detalles/costos válidos, la liquidación queda bloqueada.
  detallesListos.value = false
  cargandoDetalles.value = true
  errorDetalles.value = ''
  // Trae el apartado de Liquidación a la vista (deja de quedar "escondido" abajo).
  nextTick(() => {
    liquidacionRef.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  })
  // BUG-09: al abrir el modal se consulta el estado actualizado (GET /ordenes/{id}) y los
  // repuestos reales (GET /ordenes/{id}/detalles), evitando el estado contradictorio.
  try {
    const [fresca, detalles] = await Promise.all([
      ordenesService.obtenerOrden(orden.id),
      ordenesService.obtenerDetallesOrden(orden.id)
    ])
    // Respuesta tardía: el usuario ya cambió a otra orden. Se descarta para no sobrescribir
    // el borrador de la orden ahora seleccionada.
    if (seq !== liquidacionSeq) return
    const idx = ordenes.value.findIndex((o) => String(o.id) === String(orden.id))
    if (idx !== -1) {
      const base = { ...ordenes.value[idx], ...(fresca || {}) }
      if (detalles) {
        base.solicitudesPiezas = detalles.solicitudesPiezas
        base.totalOrden = detalles.totalOrden
      }
      ordenes.value[idx] = base
      borradorManoObra.value = Number(base.costoManoObra) || 0
    }
    // Solo se habilita la liquidación si los detalles provienen realmente del backend.
    // Si desdeApi es false (datos locales/sin sesión de API), queda bloqueada.
    if (detalles && detalles.desdeApi) {
      detallesListos.value = true
    } else {
      detallesListos.value = false
      errorDetalles.value = 'Los datos de la orden no se confirmaron con el servidor; la liquidación queda bloqueada hasta obtener datos reales.'
    }
  } catch (err) {
    if (seq !== liquidacionSeq) return
    detallesListos.value = false
    errorDetalles.value = extraerMensajeError(err, 'No se pudieron obtener los datos actualizados de la orden.')
    tipoFeedback.value = 'error'
    mensajeFeedback.value = errorDetalles.value
  } finally {
    if (seq === liquidacionSeq) cargandoDetalles.value = false
  }
}

// Reintenta la carga de detalles/costos de la orden seleccionada (tras un fallo).
const reintentarDetallesLiquidacion = () => {
  const orden = ordenLiquidacionActiva.value
  if (orden) seleccionarOrdenLiquidacion(orden)
}

const guardarManoObra = async () => {
  if (!ordenLiquidacionActiva.value) return
  if (!esAdministrador.value) {
    tipoFeedback.value = 'error'
    mensajeFeedback.value = 'Solo el rol ADMINISTRADOR puede editar la mano de obra.'
    return
  }
  // BUG-09: no se liquida sobre datos sin confirmar del backend.
  if (!detallesListos.value) {
    tipoFeedback.value = 'error'
    mensajeFeedback.value = 'Esperando los datos actualizados de la orden. Recárgalos antes de editar la mano de obra.'
    return
  }

  guardandoManoObra.value = true
  mensajeFeedback.value = ''
  try {
    const res = await ordenesService.actualizarManoObraOrden(
      ordenLiquidacionActiva.value.id,
      borradorManoObra.value
    )
    const target = ordenes.value.find((o) => String(o.id) === String(ordenLiquidacionActiva.value.id))
    if (target) {
      target.costoManoObra = res.costoManoObra
      target.totalOrden = res.totalOrden
    }
    tipoFeedback.value = 'ok'
    mensajeFeedback.value = `Mano de obra actualizada para ${res.ordenId}. Total: ${formatCOP(res.totalOrden)}.`
  } catch (err) {
    tipoFeedback.value = 'error'
    mensajeFeedback.value = err?.message || 'No se pudo actualizar la mano de obra.'
  } finally {
    guardandoManoObra.value = false
  }
}

const actualizarGarantia = async ({ ordenId, garantia }) => {
  mensajeFeedback.value = ''
  try {
    if (!ordenId || !garantia?.certificada) {
      throw new Error('Excepción: La garantía debe estar certificada antes de guardarse.')
    }
    const resultado = await ordenesService.actualizarGarantiaOrden(ordenId, garantia, garantia.certificada)
    const target = ordenes.value.find((o) => String(o.id) === String(ordenId))
    if (target) {
      target.garantia = resultado.garantia
      if (resultado.nuevoEstado) {
        target.estado = resultado.nuevoEstado
      }
      target.totalOrden = calcularTotalOrden(target)
    }
    ordenGarantia.value = null
    tipoFeedback.value = 'ok'
    const codigoCert = resultado.garantia?.certificado?.codigo || `CERT-${ordenId}`
    mensajeFeedback.value = `Certificado de garantía ${codigoCert} emitido para la orden ${ordenId}.`
  } catch (err) {
    tipoFeedback.value = 'error'
    mensajeFeedback.value = err?.message || 'Excepción al guardar el certificado de garantía.'
  }
}

// BUG-09: al abrir el modal de piezas se consulta el estado actualizado de la orden
// (GET /ordenes/{id}) y sus detalles/costos reales (GET /ordenes/{id}/detalles + /costos),
// de forma independiente de haber abierto antes la liquidación. El modal se abre de
// inmediato y se actualiza con los datos frescos cuando llegan.
const abrirPiezas = async (orden) => {
  ordenPiezas.value = orden
  try {
    const [fresca, detalles] = await Promise.all([
      ordenesService.obtenerOrden(orden.id),
      ordenesService.obtenerDetallesOrden(orden.id)
    ])
    const idx = ordenes.value.findIndex((o) => String(o.id) === String(orden.id))
    const base = { ...(idx !== -1 ? ordenes.value[idx] : orden), ...(fresca || {}) }
    if (detalles) {
      base.solicitudesPiezas = detalles.solicitudesPiezas
      base.totalOrden = detalles.totalOrden
    }
    if (idx !== -1) ordenes.value[idx] = base
    // Si el modal sigue abierto sobre la misma orden, se le pasan los datos frescos.
    if (ordenPiezas.value && String(ordenPiezas.value.id) === String(orden.id)) {
      ordenPiezas.value = base
    }
  } catch (err) {
    tipoFeedback.value = 'error'
    mensajeFeedback.value = extraerMensajeError(err, 'No se pudieron obtener los datos actualizados de la orden.')
  }
}

const actualizarPiezas = async ({ ordenId, solicitudes, totalOrden }) => {
  const target = ordenes.value.find((o) => String(o.id) === String(ordenId))
  if (target) {
    target.solicitudesPiezas = solicitudes
    target.totalOrden = typeof totalOrden === 'number' ? totalOrden : calcularTotalOrden(target)
  }
  try {
    mecanicos.value = await ordenesService.obtenerMecanicos()
  } catch {}
}

const ordenCubiertaCompleta = (orden) =>
  Boolean(orden?.ordenPadreGarantiaId) && orden?.garantia?.estadoGarantia === 'RECLAMADA'

const manoObraFacturable = (orden) => {
  if (!orden) return 0
  if (ordenCubiertaCompleta(orden)) return 0
  return Math.max(0, Number(orden.costoManoObra) || 0)
}

const subtotalPiezasFacturables = (orden) =>
  (orden?.solicitudesPiezas || []).reduce((acc, item) => {
    const cubierta = Boolean(item.cubiertoPorGarantia) || ordenCubiertaCompleta(orden)
    if (item.estado !== 'APROBADA' || cubierta) return acc
    const precio = Number(item.precioUnitarioHistorico ?? item.precioVenta ?? 0)
    return acc + precio * (Number(item.cantidad) || 0)
  }, 0)

const subtotalPiezasExentas = (orden) =>
  (orden?.solicitudesPiezas || []).reduce((acc, item) => {
    const cubierta = Boolean(item.cubiertoPorGarantia) || ordenCubiertaCompleta(orden)
    if (item.estado !== 'APROBADA' || !cubierta) return acc
    const precio = Number(item.precioUnitarioHistorico ?? item.precioVenta ?? 0)
    return acc + precio * (Number(item.cantidad) || 0)
  }, 0)

const descuentoTotalGarantia = (orden) => {
  const manoObraBruta = Math.max(0, Number(orden?.costoManoObra) || 0)
  const descManoObra = ordenCubiertaCompleta(orden) ? manoObraBruta : 0
  return descManoObra + subtotalPiezasExentas(orden)
}

const etiquetaGarantia = (orden) => {
  const estado = orden?.garantia?.estadoGarantia
  if (estado === 'RECLAMADA') return 'Garantía reclamada'
  if (estado === 'VIGENTE' || orden?.garantia?.certificada) {
    return `Garantía ${orden.garantia?.dias ?? 30}d / ${orden.garantia?.kilometros ?? 1000}km`
  }
  return 'Garantía pendiente'
}

const formatCOP = (valor) =>
  new Intl.NumberFormat('es-CO', {
    style: 'currency',
    currency: 'COP',
    maximumFractionDigits: 0
  }).format(Number(valor) || 0)
</script>

<style scoped>
.filter-select,
.filter-select option {
  text-transform: lowercase;
}
.card { background-color: var(--bg-card); border: 1px solid var(--border-color); border-radius: 16px; padding: 24px; display: flex; flex-direction: column; gap: 20px; }
.toolbar { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px; }
.toolbar-left { display: flex; align-items: center; gap: 10px; }
.toolbar-left h3 { margin: 0; font-size: 17px; font-weight: 600; }
.pill-count { background: rgba(230, 126, 34, 0.15); color: #E67E22; font-size: 12px; font-weight: 600; padding: 3px 10px; border-radius: 999px; }
.toolbar-right { display: flex; gap: 10px; align-items: center; }
.btn-nueva-orden { display: inline-flex; align-items: center; gap: 6px; background: #E67E22; color: #fff; border: none; border-radius: 10px; padding: 9px 14px; font-size: 13px; font-weight: 600; cursor: pointer; }
.btn-nueva-orden:hover { background: #d46e16; }
.search-box { position: relative; display: flex; align-items: center; }
.search-ico { position: absolute; left: 12px; color: var(--text-secondary); }
.search-box input { background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 10px; padding: 8px 14px 8px 34px; color: var(--text-primary); font-size: 12px; width: 240px; height: 38px; box-sizing: border-box; outline: none; }
.filter-select { background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 10px; padding: 0 12px; color: var(--text-primary); font-size: 12px; height: 38px; outline: none; }

.feedback-banner { padding: 10px 14px; border-radius: 10px; font-size: 12px; font-weight: 600; }
.feedback-banner.ok { background: rgba(46, 204, 113, 0.14); border: 1px solid rgba(46, 204, 113, 0.4); color: #2ECC71; }
.feedback-banner.error { background: rgba(231, 76, 60, 0.14); border: 1px solid rgba(231, 76, 60, 0.4); color: #E74C3C; }

.table-container { overflow-x: auto; }
.orders-table { width: 100%; border-collapse: collapse; font-size: 13px; }
.orders-table th { text-align: left; padding: 12px 14px; color: var(--text-secondary); font-size: 12px; font-weight: 600; border-bottom: 1px solid var(--border-color); }
.orders-table td { padding: 14px; border-bottom: 1px solid var(--border-color); vertical-align: middle; }
.empty-row { text-align: center; color: var(--text-secondary); padding: 24px 14px; }
.order-id { color: #E67E22; font-size: 13px; display: block; }
.sub-text { display: block; font-size: 11px; color: var(--text-secondary); margin-top: 2px; }
.warranty-ref { display: inline-block; margin-top: 4px; font-size: 10px; font-weight: 600; color: #3498DB; }
.plate { white-space: nowrap; font-weight: 700; color: var(--text-primary); }
.service-text { display: block; font-size: 13px; margin-bottom: 6px; }
.mini-tags { display: flex; gap: 6px; flex-wrap: wrap; }
.mini-tag { display: inline-flex; align-items: center; gap: 4px; font-size: 11px; padding: 2px 8px; border-radius: 6px; background: var(--input-bg); color: var(--text-secondary); }
.mini-tag.certified { background: rgba(46, 204, 113, 0.14); color: #2ECC71; }
.mini-tag.total-pill { background: rgba(230, 126, 34, 0.14); color: #E67E22; font-weight: 700; }

.mech-cell { position: relative; min-width: 220px; }
.mech-dropdown { position: relative; }
.mech-trigger { width: 100%; display: flex; align-items: center; justify-content: space-between; gap: 10px; background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 10px; padding: 8px 10px; color: var(--text-primary); cursor: pointer; text-align: left; }
.mech-trigger:hover:not(:disabled) { border-color: #E67E22; }
.mech-trigger:disabled { opacity: 0.55; cursor: default; }
.mech-info { flex: 1; }
.mech-info strong { display: block; font-size: 12px; margin-bottom: 4px; }
.load-ratio { font-size: 11px; font-weight: 700; color: var(--text-secondary); }
.load-bar { width: 100%; height: 5px; background: rgba(255, 255, 255, 0.1); border-radius: 999px; overflow: hidden; }
.load-bar.full { margin-top: 6px; height: 6px; }
.load-fill { height: 100%; border-radius: 999px; transition: width 0.25s ease; }

.mech-menu { position: absolute; top: calc(100% + 6px); left: 0; width: 270px; background: var(--bg-card); border: 1px solid var(--border-color); border-radius: 12px; padding: 8px; z-index: 30; box-shadow: 0 14px 28px rgba(0, 0, 0, 0.45); display: flex; flex-direction: column; gap: 6px; }
.mech-menu-header { font-size: 11px; font-weight: 600; color: var(--text-secondary); padding: 4px 6px; }
.mech-option { background: var(--input-bg); border: 1px solid transparent; border-radius: 8px; padding: 8px 10px; text-align: left; color: var(--text-primary); cursor: pointer; }
.mech-option:hover, .mech-option.selected { border-color: #E67E22; }
.opt-top { display: flex; justify-content: space-between; align-items: center; font-size: 12px; }
.opt-badge { font-size: 11px; font-weight: 600; }
.mech-option small { display: block; font-size: 11px; color: var(--text-secondary); margin-top: 2px; }

.status-badge { padding: 4px 10px; border-radius: 999px; font-size: 11px; font-weight: 600; white-space: nowrap; }
.status-badge.diagnostico { background: rgba(155, 89, 182, 0.15); color: #9B59B6; }
.status-badge.pendiente { background: rgba(241, 196, 15, 0.15); color: #F1C40F; }
.status-badge.en-proceso { background: rgba(52, 152, 219, 0.15); color: #3498DB; }
.status-badge.finalizada, .status-badge.entregada { background: rgba(46, 204, 113, 0.15); color: #2ECC71; }
.status-badge.cancelada { background: rgba(231, 76, 60, 0.15); color: #E74C3C; }

.actions-col { text-align: right; white-space: nowrap; }
.action-btn { background: var(--input-bg); border: 1px solid var(--border-color); color: var(--text-primary); padding: 7px 10px; border-radius: 8px; font-size: 12px; cursor: pointer; display: inline-flex; align-items: center; gap: 5px; margin-left: 6px; transition: 0.2s; }
.action-btn:hover:not(:disabled), .action-btn.active { border-color: #E67E22; color: #E67E22; }
.action-btn:disabled { opacity: 0.45; cursor: default; }
.action-btn.orange { background: rgba(230, 126, 34, 0.14); border-color: rgba(230, 126, 34, 0.4); color: #E67E22; font-weight: 600; }

.liquidation-card { gap: 18px; }
.liq-header { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; flex-wrap: wrap; }
.section-tag { font-size: 11px; text-transform: uppercase; letter-spacing: 0.5px; color: #E67E22; font-weight: 700; }
.liq-header h3 { margin: 4px 0 0; font-size: 16px; }
.btn-ghost { background: transparent; border: 1px solid var(--border-color); color: var(--text-secondary); padding: 7px 12px; border-radius: 8px; font-size: 12px; cursor: pointer; }
.btn-ghost:hover { color: var(--text-primary); border-color: #E67E22; }

.liq-banner { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin: 0; padding: 10px 14px; border-radius: 10px; font-size: 13px; }
.liq-banner.info { background: rgba(59, 130, 246, 0.12); color: #2563eb; }
.liq-banner.error { background: rgba(239, 68, 68, 0.12); color: #ef4444; }
.btn-ghost.sm { padding: 4px 10px; font-size: 12px; }
.liq-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 16px; }
.liq-box { background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 12px; padding: 16px; display: flex; flex-direction: column; gap: 10px; }
.total-box { border-color: rgba(230, 126, 34, 0.45); }
.liq-box-head { display: flex; align-items: center; gap: 8px; }
.liq-box-head h4 { margin: 0; font-size: 14px; font-weight: 600; }
.ico-amber { color: #E67E22; }
.ico-blue { color: #3498DB; }
.ico-green { color: #2ECC71; }
.liq-desc { margin: 0; font-size: 12px; color: var(--text-secondary); }

.labor-form { display: flex; flex-direction: column; gap: 6px; margin-bottom: 4px; }
.labor-form label { font-size: 11px; color: var(--text-secondary); font-weight: 600; }
.labor-row { display: flex; gap: 8px; }
.labor-row input { flex: 1; background: var(--bg-card); border: 1px solid var(--border-color); border-radius: 8px; padding: 8px 10px; color: var(--text-primary); font-size: 13px; height: 36px; box-sizing: border-box; outline: none; }
.labor-row input:focus { border-color: #E67E22; }
.btn-primary { background: #E67E22; border: none; color: #fff; padding: 0 14px; height: 36px; border-radius: 8px; font-size: 12px; font-weight: 600; cursor: pointer; }
.btn-primary:disabled { opacity: 0.45; cursor: default; }

.cov-status-row { display: flex; justify-content: space-between; align-items: center; font-size: 12px; color: var(--text-secondary); }
.cov-badge { padding: 3px 9px; border-radius: 999px; font-size: 11px; font-weight: 700; background: var(--bg-card); color: var(--text-primary); }
.cov-badge.vigente, .cov-badge.reclamada { background: rgba(46, 204, 113, 0.16); color: #2ECC71; }
.cov-badge.vencida, .cov-badge.anulada-por-manipulacion, .cov-badge.anulada { background: rgba(231, 76, 60, 0.16); color: #E74C3C; }

.liq-line { display: flex; justify-content: space-between; align-items: center; font-size: 12px; color: var(--text-secondary); padding-top: 6px; border-top: 1px solid var(--border-color); }
.liq-line strong { color: var(--text-primary); }
.text-green { color: #2ECC71 !important; font-weight: 600; }

.total-highlight { margin-top: auto; padding-top: 10px; border-top: 1px solid var(--border-color); display: flex; justify-content: space-between; align-items: center; }
.total-highlight span { font-size: 13px; font-weight: 600; }
.total-highlight strong { font-size: 18px; color: #E67E22; }

@media (max-width: 960px) {
  .liq-grid { grid-template-columns: 1fr; }
}
</style>