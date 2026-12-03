<template>
  <div class="proveedores-page">
    <header class="page-header">
      <div>
        <p class="eyebrow">S3-T06b · Gestión de Proveedores y Pedidos</p>
        <h1>Pedidos a Proveedores</h1>
        <p class="subtitle">
          Controla el estado de pedidos, registra incumplimientos y reasigna proveedores alternativos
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
        <strong class="kpi-valor">{{ contarPorEstado('INCUMPLIDO') }}</strong>
      </div>
      <div class="kpi-card info">
        <span class="kpi-label">Reasignados</span>
        <strong class="kpi-valor">{{ contarPorEstado('REASIGNADO') }}</strong>
      </div>
      <div class="kpi-card ok">
        <span class="kpi-label">Recibidos</span>
        <strong class="kpi-valor">{{ contarPorEstado('RECIBIDO') }}</strong>
      </div>
    </section>

    <section class="filtros-bar">
      <div class="filtro-grupo">
        <label for="filtro-estado">Estado:</label>
        <select id="filtro-estado" v-model="filtroEstado" @change="cargarPedidos">
          <option value="">Todos los estados</option>
          <option v-for="estado in estadosDisponibles" :key="estado" :value="estado">
            {{ estado }}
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

    <p v-if="mensajeFeedback" class="alerta-ok">{{ mensajeFeedback }}</p>
    <p v-if="errorFeedback" class="alerta-error">{{ errorFeedback }}</p>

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
            <th>Repuestos / Detalle</th>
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
                Motivo: {{ pedido.motivoIncumplimiento }}
              </small>
            </td>
            <td>
              <ul v-if="pedido.detalles && pedido.detalles.length" class="lista-detalles">
                <li v-for="(det, i) in pedido.detalles" :key="i">
                  {{ det.repuestoNombre || `Repuesto #${det.repuestoId}` }} × {{ det.cantidad }}
                </li>
              </ul>
              <span v-else class="sub-dato">Sin detalle de ítems</span>
            </td>
            <td>{{ pedido.fechaEntregaEstimada || '—' }}</td>
            <td><strong>{{ formatoMoneda(pedido.totalCosto) }}</strong></td>
            <td>
              <span class="badge-estado" :class="claseEstado(pedido.estado)">
                {{ pedido.estado }}
              </span>
            </td>
            <td>
              <div class="acciones-celda">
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
                  v-if="pedido.estado === 'ENVIADO' || pedido.estado === 'INCUMPLIDO' || pedido.estado === 'REASIGNADO'"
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
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- Modal simple para registrar motivo de incumplimiento -->
    <div
      v-if="pedidoIncumplimiento"
      class="modal-backdrop"
      role="dialog"
      aria-modal="true"
      @click.self="cerrarModalIncumplimiento"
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

    <!-- Modal interactivo de reasignación de proveedor (S3-T06b) -->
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
</template>

<script setup>
import { computed, onMounted, ref } from 'vue';
import ReasignarProveedorModal from '../components/ReasignarProveedorModal.vue';
import {
  ESTADOS_PEDIDO_PROVEEDOR,
  enviarPedidoProveedor,
  listarPedidosProveedor,
  marcarIncumplimientoPedidoProveedor,
  obtenerProveedoresAlternativos,
  reasignarPedidoProveedor,
  recibirPedidoProveedor,
  restablecerPedidosRespaldo
} from '../services/proveedoresService';

const estadosDisponibles = ESTADOS_PEDIDO_PROVEEDOR;

const pedidos = ref([]);
const conectadoApi = ref(false);
const cargando = ref(false);
const procesandoId = ref(null);

const filtroEstado = ref('');
const textoBusqueda = ref('');

const mensajeFeedback = ref('');
const errorFeedback = ref('');

// Estado modal incumplimiento
const pedidoIncumplimiento = ref(null);
const motivoIncumplimiento = ref('');
const errorIncumplimiento = ref('');
const guardandoIncumplimiento = ref(false);

// Estado modal reasignación
const modalReasignarVisible = ref(false);
const pedidoReasignar = ref(null);
const alternativosDisponibles = ref([]);
const cargandoAlternativos = ref(false);
const enviandoReasignacion = ref(false);

const pedidosFiltrados = computed(() => {
  const q = textoBusqueda.value.toLowerCase();
  return pedidos.value.filter((p) => {
    if (filtroEstado.value && p.estado !== filtroEstado.value) return false;
    if (!q) return true;
    const enDetalles = (p.detalles || []).some((d) =>
      (d.repuestoNombre || '').toLowerCase().includes(q)
    );
    return (
      String(p.id).toLowerCase().includes(q) ||
      (p.proveedorNombre || '').toLowerCase().includes(q) ||
      (p.proveedorNit || '').toLowerCase().includes(q) ||
      enDetalles
    );
  });
});

function contarPorEstado(estado) {
  return pedidos.value.filter((p) => p.estado === estado).length;
}

function formatoMoneda(valor) {
  return new Intl.NumberFormat('es-CO', {
    style: 'currency',
    currency: 'COP',
    maximumFractionDigits: 0
  }).format(Number(valor || 0));
}

function claseEstado(estado) {
  switch (estado) {
    case 'RECIBIDO':
      return 'estado-recibido';
    case 'INCUMPLIDO':
      return 'estado-incumplido';
    case 'REASIGNADO':
      return 'estado-reasignado';
    case 'ENVIADO':
      return 'estado-enviado';
    default:
      return 'estado-generado';
  }
}

function limpiarAlertas() {
  mensajeFeedback.value = '';
  errorFeedback.value = '';
}

async function cargarPedidos() {
  cargando.value = true;
  limpiarAlertas();
  try {
    const res = await listarPedidosProveedor({
      estado: filtroEstado.value || undefined
    });
    pedidos.value = res.pedidos;
    conectadoApi.value = res.desdeApi;
  } catch (err) {
    errorFeedback.value = err?.message || 'No fue posible cargar los pedidos a proveedores.';
  } finally {
    cargando.value = false;
  }
}

function resetearDatosRespaldo() {
  restablecerPedidosRespaldo();
  cargarPedidos();
  mensajeFeedback.value = 'Datos de respaldo restablecidos.';
}

async function onEnviar(pedido) {
  procesandoId.value = pedido.id;
  limpiarAlertas();
  try {
    await enviarPedidoProveedor(pedido.id);
    await cargarPedidos();
    mensajeFeedback.value = `Pedido #${pedido.id} marcado como ENVIADO.`;
  } catch (err) {
    errorFeedback.value = err?.message || 'No se pudo enviar el pedido.';
  } finally {
    procesandoId.value = null;
  }
}

async function onRecibir(pedido) {
  procesandoId.value = pedido.id;
  limpiarAlertas();
  try {
    await recibirPedidoProveedor(pedido.id);
    await cargarPedidos();
    mensajeFeedback.value = `Pedido #${pedido.id} marcado como RECIBIDO.`;
  } catch (err) {
    errorFeedback.value = err?.message || 'No se pudo marcar el pedido como recibido.';
  } finally {
    procesandoId.value = null;
  }
}

function abrirModalIncumplimiento(pedido) {
  pedidoIncumplimiento.value = pedido;
  motivoIncumplimiento.value = pedido.motivoIncumplimiento || '';
  errorIncumplimiento.value = '';
}

function cerrarModalIncumplimiento() {
  if (guardandoIncumplimiento.value) return;
  pedidoIncumplimiento.value = null;
  motivoIncumplimiento.value = '';
  errorIncumplimiento.value = '';
}

async function confirmarIncumplimiento() {
  if (!pedidoIncumplimiento.value) return;
  if (!motivoIncumplimiento.value.trim()) {
    errorIncumplimiento.value = 'Ingresa un motivo de incumplimiento.';
    return;
  }

  guardandoIncumplimiento.value = true;
  errorIncumplimiento.value = '';
  try {
    await marcarIncumplimientoPedidoProveedor(
      pedidoIncumplimiento.value.id,
      motivoIncumplimiento.value.trim()
    );
    const idPedido = pedidoIncumplimiento.value.id;
    pedidoIncumplimiento.value = null;
    motivoIncumplimiento.value = '';
    await cargarPedidos();
    mensajeFeedback.value = `Pedido #${idPedido} marcado como INCUMPLIDO.`;
  } catch (err) {
    errorIncumplimiento.value = err?.message || 'Error al registrar incumplimiento.';
  } finally {
    guardandoIncumplimiento.value = false;
  }
}

async function abrirModalReasignar(pedido) {
  limpiarAlertas();
  pedidoReasignar.value = pedido;
  alternativosDisponibles.value = [];
  modalReasignarVisible.value = true;
  cargandoAlternativos.value = true;

  try {
    const res = await obtenerProveedoresAlternativos(pedido);
    alternativosDisponibles.value = res.alternativos;
  } catch (err) {
    errorFeedback.value = err?.message || 'No fue posible obtener proveedores alternativos.';
  } finally {
    cargandoAlternativos.value = false;
  }
}

function cerrarModalReasignar() {
  if (enviandoReasignacion.value) return;
  modalReasignarVisible.value = false;
  pedidoReasignar.value = null;
  alternativosDisponibles.value = [];
}

async function onConfirmarReasignacion(payload) {
  enviandoReasignacion.value = true;
  limpiarAlertas();
  try {
    const res = await reasignarPedidoProveedor(payload.pedidoId, {
      nuevoProveedorId: payload.nuevoProveedorId,
      motivo: payload.motivo,
      alternativoSeleccionado: payload.alternativoSeleccionado
    });
    modalReasignarVisible.value = false;
    pedidoReasignar.value = null;
    await cargarPedidos();
    const nuevoId = res?.nuevoPedido?.id;
    mensajeFeedback.value = nuevoId
      ? `Pedido #${payload.pedidoId} reasignado. Nuevo pedido #${nuevoId} generado.`
      : `Pedido #${payload.pedidoId} reasignado correctamente.`;
  } catch (err) {
    errorFeedback.value = err?.message || 'No fue posible reasignar el proveedor.';
  } finally {
    enviandoReasignacion.value = false;
  }
}

onMounted(() => {
  cargarPedidos();
});
</script>

<style scoped>
.proveedores-page {
  max-width: 1200px;
  margin: 0 auto;
  padding: 24px 20px 48px;
  color: #0f172a;
}

.page-header {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 20px;
}

.eyebrow {
  margin: 0 0 4px;
  font-size: 12px;
  font-weight: 700;
  color: #ea580c;
  text-transform: uppercase;
}

.page-header h1 {
  margin: 0 0 6px;
  font-size: 26px;
}

.subtitle {
  margin: 0;
  color: #475569;
  font-size: 14px;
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
  font-weight: 600;
  padding: 6px 10px;
  border-radius: 999px;
  background: #fef3c7;
  color: #92400e;
}

.badge-fuente.online {
  background: #dcfce7;
  color: #166534;
}

.kpis-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 12px;
  margin-bottom: 18px;
}

.kpi-card {
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 14px 16px;
}

.kpi-card.warn {
  border-left: 4px solid #dc2626;
}

.kpi-card.info {
  border-left: 4px solid #2563eb;
}

.kpi-card.ok {
  border-left: 4px solid #16a34a;
}

.kpi-label {
  display: block;
  font-size: 12px;
  color: #64748b;
  margin-bottom: 4px;
}

.kpi-valor {
  font-size: 22px;
}

.filtros-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 12px 16px;
  margin-bottom: 16px;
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
  font-size: 13px;
  font-weight: 600;
}

.filtro-grupo select,
.filtro-grupo input {
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  padding: 7px 10px;
  font-size: 13px;
  background: #ffffff;
}

.filtro-grupo input {
  width: 100%;
}

.alerta-ok {
  background: #dcfce7;
  color: #166534;
  padding: 10px 14px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 14px;
}

.alerta-error {
  background: #fef2f2;
  color: #b91c1c;
  padding: 10px 14px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 14px;
}

.estado-box {
  background: #f8fafc;
  border: 1px dashed #cbd5e1;
  border-radius: 10px;
  padding: 28px;
  text-align: center;
  color: #475569;
}

.tabla-wrapper {
  overflow-x: auto;
  background: #ffffff;
  border: 1px solid #e2e8f0;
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
  border-bottom: 1px solid #e2e8f0;
  vertical-align: top;
}

.tabla-pedidos th {
  background: #f8fafc;
  font-weight: 700;
  color: #334155;
}

.prov-nombre {
  font-weight: 600;
}

.sub-dato {
  display: block;
  font-size: 12px;
  color: #64748b;
}

.motivo-texto {
  display: block;
  font-size: 12px;
  color: #b91c1c;
  margin-top: 3px;
}

.lista-detalles {
  margin: 0;
  padding-left: 16px;
}

.badge-estado {
  display: inline-block;
  padding: 4px 9px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
}

.estado-generado {
  background: #e2e8f0;
  color: #334155;
}

.estado-enviado {
  background: #dbeafe;
  color: #1d4ed8;
}

.estado-recibido {
  background: #dcfce7;
  color: #15803d;
}

.estado-incumplido {
  background: #fee2e2;
  color: #b91c1c;
}

.estado-reasignado {
  background: #ffedd5;
  color: #c2410c;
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
  border-radius: 7px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.btn-accion {
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #1e293b;
  padding: 5px 9px;
}

.btn-accion.verde {
  border-color: #86efac;
  background: #f0fdf4;
  color: #15803d;
}

.btn-accion.warn {
  border-color: #fca5a5;
  background: #fef2f2;
  color: #b91c1c;
}

.btn-accion.primario {
  border-color: #ea580c;
  background: #ea580c;
  color: #ffffff;
}

.btn-secundario {
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #1e293b;
  padding: 8px 14px;
}

.btn-primario {
  border: none;
  background: #ea580c;
  color: #ffffff;
  padding: 8px 14px;
}

.btn-ghost {
  border: 1px dashed #cbd5e1;
  background: transparent;
  color: #475569;
  padding: 8px 12px;
}

.modal-backdrop {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 42, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  z-index: 950;
}

.modal-mini {
  width: 100%;
  max-width: 460px;
  background: #ffffff;
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 18px 40px rgba(0, 0, 0, 0.22);
}

.modal-mini h3 {
  margin: 0 0 4px;
  font-size: 17px;
}

.label-campo {
  display: block;
  font-size: 13px;
  font-weight: 600;
  margin: 12px 0 6px;
}

.modal-mini textarea {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  padding: 8px 10px;
  font-family: inherit;
  font-size: 13px;
}

.modal-acciones {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 14px;
}
</style>