<template>
  <AppShell
    :isDarkMode="isDarkMode"
    :navItems="navItems"
    activeKey="mis-tareas"
    title="Bandeja Personal · Mis Tareas"
    subtitle="Seguimiento de tareas asignadas, avance de estado y reasignación por inasistencia."
    @navigate="handleNavigate"
    @toggle-theme="$emit('toggle-theme')"
    @logout="$emit('change-view', 'login')"
  >
  <div class="mt-page">
    <header class="mt-header">
      <div class="mt-controls">

        <button
          v-if="esAdmin"
          type="button"
          class="btn-secundario"
          @click="abrirModalNuevaTarea"
        >
          + Nueva tarea
        </button>

        <button
          v-if="esAdmin"
          type="button"
          class="btn-primario"
          @click="abrirModalInasistencia"
        >
          Reasignar inasistencia
        </button>

        <button type="button" class="btn-refrescar" :disabled="cargando" @click="cargarBandeja">
          {{ cargando ? 'Cargando...' : 'Actualizar' }}
        </button>
      </div>
    </header>

    <section class="mt-filtros">
      <div class="filtro-campo">
        <label for="filtro-estado">Estado</label>
        <select id="filtro-estado" v-model="filtroEstado" @change="cargarBandeja">
          <option value="">Todos</option>
          <option value="PENDIENTE">Pendiente</option>
          <option value="EN_PROCESO">En proceso</option>
          <option value="COMPLETADA">Completada</option>
          <option value="CANCELADA">Cancelada</option>
        </select>
      </div>

      <div class="filtro-campo">
        <label for="filtro-fecha">Fecha programada</label>
        <input id="filtro-fecha" v-model="filtroFecha" type="date" @change="cargarBandeja" />
      </div>

      <button type="button" class="btn-limpiar" @click="limpiarFiltros">Limpiar filtros</button>
    </section>

    <p v-if="mensajeFeedback" class="mt-alerta ok">{{ mensajeFeedback }}</p>
    <p v-if="errorMsg" class="mt-alerta error">{{ errorMsg }}</p>

    <section class="mt-resumen">
      <article class="resumen-card">
        <span>Total en bandeja</span>
        <strong>{{ tareas.length }}</strong>
      </article>
      <article class="resumen-card">
        <span>Pendientes</span>
        <strong>{{ contarPorEstado('PENDIENTE') }}</strong>
      </article>
      <article class="resumen-card">
        <span>En proceso</span>
        <strong>{{ contarPorEstado('EN_PROCESO') }}</strong>
      </article>
      <article class="resumen-card">
        <span>Completadas</span>
        <strong>{{ contarPorEstado('COMPLETADA') }}</strong>
      </article>
    </section>

    <section class="mt-panel">
      <div v-if="!tareas.length && !cargando" class="mt-vacio">
        No hay tareas registradas con los filtros seleccionados.
      </div>

      <div v-else class="tabla-wrapper">
        <table class="mt-tabla">
          <thead>
            <tr>
              <th>ID</th>
              <th>Tarea / Orden</th>
              <th>Prioridad</th>
              <th>Estado</th>
              <th>Responsable</th>
              <th>Fecha</th>
              <th>Acciones</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="t in tareas" :key="t.id">
              <td>#{{ t.id }}</td>
              <td>
                <div class="tarea-titulo">{{ t.titulo }}</div>
                <small v-if="t.descripcion" class="tarea-desc">{{ t.descripcion }}</small>
                <div class="tarea-meta">
                  <span v-if="t.ordenId">OT #{{ t.ordenId }}</span>
                  <span v-if="t.reasignadoDeNombre">· Reasignada de {{ t.reasignadoDeNombre }}</span>
                </div>
              </td>
              <td>
                <span class="pill prio" :class="(t.prioridad || 'MEDIA').toLowerCase()">
                  {{ t.prioridad || 'MEDIA' }}
                </span>
              </td>
              <td>
                <span class="pill estado" :class="(t.estado || 'PENDIENTE').toLowerCase()">
                  {{ t.estado }}
                </span>
              </td>
              <td>{{ t.asignadoANombre || 'Sin asignar' }}</td>
              <td>{{ t.fechaProgramada || '-' }}</td>
              <td class="acciones-cell">
                <button
                  v-if="t.estado === 'PENDIENTE' || t.estado === 'EN_PROCESO'"
                  type="button"
                  class="btn-accion avanzar"
                  :disabled="procesandoAccion"
                  @click="onAvanzar(t.id)"
                >
                  {{ t.estado === 'PENDIENTE' ? 'Iniciar' : 'Completar' }}
                </button>
                <button
                  v-if="esAdmin && (t.estado === 'PENDIENTE' || t.estado === 'EN_PROCESO')"
                  type="button"
                  class="btn-accion transferir"
                  :disabled="procesandoAccion"
                  @click="onTransferirAuto(t.id)"
                >
                  Auto-reasignar
                </button>
                <button
                  v-if="esAdmin && t.estado !== 'COMPLETADA' && t.estado !== 'CANCELADA'"
                  type="button"
                  class="btn-accion cancelar"
                  :disabled="procesandoAccion"
                  @click="onCancelar(t.id)"
                >
                  Cancelar
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <div v-if="modalInasistenciaAbierto" class="modal-backdrop">
      <div class="modal-card">
        <div class="modal-head">
          <h2>Asignación / Reasignación por Inasistencia</h2>
          <button type="button" class="btn-cerrar" @click="cerrarModales">✕</button>
        </div>

        <form class="modal-body" @submit.prevent="confirmarInasistencia">
          <div class="filtro-campo">
            <label for="empleado-ausente">Empleado ausente</label>
            <select id="empleado-ausente" v-model.number="formInasistencia.empleadoAusenteId" required>
              <option value="" disabled>Seleccione un empleado</option>
              <option v-for="emp in cargasMecanicos" :key="emp.usuarioId" :value="emp.usuarioId">
                {{ emp.nombre }} ({{ emp.rol }}) — Carga actual: {{ emp.cargaTotal }}
              </option>
            </select>
          </div>

          <div class="filtro-campo">
            <label for="fecha-inasistencia">Fecha de inasistencia</label>
            <input id="fecha-inasistencia" v-model="formInasistencia.fecha" type="date" required />
          </div>

          <label class="checkbox-fila">
            <input v-model="formInasistencia.incluirOrdenesTrabajo" type="checkbox" />
            <span>Incluir órdenes de trabajo activas asociadas</span>
          </label>

          <div v-if="cargasMecanicos.length" class="carga-preview">
            <strong>Carga actual de mecánicos (menor carga recibe prioridad):</strong>
            <ul>
              <li v-for="c in cargasOrdenadas" :key="c.usuarioId">
                {{ c.nombre }} — {{ c.tareasActivasDia }} tarea(s), {{ c.ordenesActivas }} OT(s) (Total: {{ c.cargaTotal }})
              </li>
            </ul>
          </div>

          <div class="modal-footer">
            <button type="button" class="btn-limpiar" @click="cerrarModales">Cancelar</button>
            <button type="submit" class="btn-primario" :disabled="enviandoModal">
              {{ enviandoModal ? 'Procesando...' : 'Transferir tareas' }}
            </button>
          </div>
        </form>
      </div>
    </div>

    <div v-if="modalNuevaTareaAbierto" class="modal-backdrop">
      <div class="modal-card">
        <div class="modal-head">
          <h2>Asignar Nueva Tarea</h2>
          <button type="button" class="btn-cerrar" @click="cerrarModales">✕</button>
        </div>

        <form class="modal-body" @submit.prevent="confirmarNuevaTarea">
          <div class="filtro-campo">
            <label for="nueva-titulo">Título</label>
            <input id="nueva-titulo" v-model.trim="formTarea.titulo" type="text" maxlength="120" required />
          </div>

          <div class="filtro-campo">
            <label for="nueva-prioridad">Prioridad</label>
            <select id="nueva-prioridad" v-model="formTarea.prioridad">
              <option value="ALTA">ALTA</option>
              <option value="MEDIA">MEDIA</option>
              <option value="BAJA">BAJA</option>
            </select>
          </div>

          <div class="filtro-campo">
            <label for="nueva-asignado">Asignar a (opcional, vacío = menor carga)</label>
            <select id="nueva-asignado" v-model="formTarea.asignadoAId">
              <option value="">Automático (menor carga)</option>
              <option v-for="emp in cargasMecanicos" :key="emp.usuarioId" :value="emp.usuarioId">
                {{ emp.nombre }} (Carga: {{ emp.cargaTotal }})
              </option>
            </select>
          </div>

          <div class="filtro-campo">
            <label for="nueva-orden">ID Orden de Trabajo (opcional)</label>
            <input id="nueva-orden" v-model.number="formTarea.ordenId" type="number" min="1" />
          </div>

          <div class="filtro-campo">
            <label for="nueva-fecha">Fecha programada</label>
            <input id="nueva-fecha" v-model="formTarea.fechaProgramada" type="date" />
          </div>

          <div class="filtro-campo">
            <label for="nueva-desc">Descripción</label>
            <textarea id="nueva-desc" v-model.trim="formTarea.descripcion" rows="3"></textarea>
          </div>

          <div class="modal-footer">
            <button type="button" class="btn-limpiar" @click="cerrarModales">Cancelar</button>
            <button type="submit" class="btn-primario" :disabled="enviandoModal">
              {{ enviandoModal ? 'Guardando...' : 'Crear tarea' }}
            </button>
          </div>
        </form>
      </div>
    </div>
  </div>
  </AppShell>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ClipboardList, CheckSquare, Package, History } from 'lucide-vue-next';
import AppShell from '../components/AppShell.vue';
import { obtenerRolActual } from '../utils/authRol';
import { navItemsPorRol } from '../config/navItems';
import {
  avanzarTareaEstado,
  cancelarTarea,
  crearTarea,
  obtenerCargaMecanicos,
  obtenerMisTareas,
  transferirPorInasistencia,
  transferirTareaAutomatica
} from '../services/tareasService';

const hoyIso = new Date().toISOString().slice(0, 10);

const tareas = ref([]);
const cargasMecanicos = ref([]);
const filtroEstado = ref('');
const filtroFecha = ref('');
const conectadoApi = ref(false);
const cargando = ref(false);
const enviandoModal = ref(false);
const procesandoAccion = ref(false);
const mensajeFeedback = ref('');
const errorMsg = ref('');

const modalInasistenciaAbierto = ref(false);
const modalNuevaTareaAbierto = ref(false);

const formInasistencia = ref({
  empleadoAusenteId: '',
  fecha: hoyIso,
  incluirOrdenesTrabajo: true
});

const formTarea = ref({
  titulo: '',
  prioridad: 'MEDIA',
  asignadoAId: '',
  ordenId: null,
  fechaProgramada: hoyIso,
  descripcion: ''
});

const rolActual = computed(() => String(obtenerRolActual() || '').toUpperCase());
const esAdmin = computed(() => rolActual.value === 'ADMINISTRADOR');
const esMecanico = computed(() => rolActual.value === 'MECANICO');
const router = useRouter();

// BUG-05: Mis Tareas vive dentro de AppShell. El menú se adapta al ROL autenticado:
// el mecánico ve su bandeja (órdenes/repuestos/historial) y el administrador (que
// también accede a /mis-tareas) ve su menú estándar, sin perder Clientes/Credenciales.
defineProps({ isDarkMode: Boolean });
defineEmits(['change-view', 'toggle-theme']);
const navItemsMecanico = [
  { key: 'ordenes', label: 'Mis órdenes', icon: ClipboardList },
  { key: 'mis-tareas', label: 'Mis Tareas', icon: CheckSquare },
  { key: 'repuestos', label: 'Repuestos', icon: Package },
  { key: 'historial', label: 'Historial por placa', icon: History }
];
const navItems = computed(() =>
  esMecanico.value ? navItemsMecanico : navItemsPorRol(rolActual.value)
);

// BUG-05: Repuestos e Historial deben abrir su sección directamente en /mecanico
// (no solo redirigir a la vista). Se navega con ?tab= y MecanicoView lo interpreta.
// Sub-pestañas del mecánico que AppShell NO conoce en su routesByKey.
const TABS_MECANICO = { repuestos: '/mecanico?tab=repuestos', historial: '/mecanico?tab=historial' };
const SECCIONES_ADMIN = { clientes: true, credenciales: true };
// Obs #75: evitar la doble navegación. AppShell ya enruta las claves de su routesByKey
// (ordenes → /ordenes [el guard lo reencamina a /mecanico], mis-tareas, y las rutas del
// administrador), por lo que aquí NO se vuelve a empujar esas rutas. Solo se resuelven los
// destinos que AppShell no puede conocer: las sub-pestañas del mecánico y, para el
// administrador, las secciones de /admin (Clientes/Credenciales).
const handleNavigate = (key) => {
  if (key === 'mis-tareas' || key === 'ordenes') return;
  if (esMecanico.value) {
    const destino = TABS_MECANICO[key];
    if (destino) router.push(destino);
    return;
  }
  if (SECCIONES_ADMIN[key]) router.push({ path: '/admin', query: { seccion: key } });
};
const volverAlPanel = () => router.push(esAdmin.value ? '/admin' : '/mecanico');

const cargasOrdenadas = computed(() =>
  (cargasMecanicos.value || []).slice().sort((a, b) => Number(a.cargaTotal) - Number(b.cargaTotal))
);

function contarPorEstado(estado) {
  return tareas.value.filter((t) => t.estado === estado).length;
}

function limpiarMensajes() {
  mensajeFeedback.value = '';
  errorMsg.value = '';
}

function limpiarFiltros() {
  filtroEstado.value = '';
  filtroFecha.value = '';
  cargarBandeja();
}

async function cargarBandeja() {
  cargando.value = true;
  errorMsg.value = '';
  try {
    const res = await obtenerMisTareas({
      estado: filtroEstado.value || undefined,
      fecha: filtroFecha.value || undefined
    });
    tareas.value = res.tareas;
    conectadoApi.value = res.desdeApi;
  } catch (err) {
    errorMsg.value = err?.message || 'No se pudo cargar la bandeja de tareas.';
  } finally {
    cargando.value = false;
  }
}

async function cargarCargas() {
  try {
    const res = await obtenerCargaMecanicos({ fecha: formInasistencia.value.fecha || hoyIso });
    cargasMecanicos.value = res.cargas || [];
  } catch (err) {
    errorMsg.value = err?.message || 'No se pudo consultar la carga de mecánicos.';
  }
}

async function abrirModalInasistencia() {
  limpiarMensajes();
  await cargarCargas();
  if (!formInasistencia.value.empleadoAusenteId && cargasMecanicos.value.length) {
    formInasistencia.value.empleadoAusenteId = cargasMecanicos.value[0].usuarioId;
  }
  modalInasistenciaAbierto.value = true;
}

async function abrirModalNuevaTarea() {
  limpiarMensajes();
  await cargarCargas();
  formTarea.value = {
    titulo: '',
    prioridad: 'MEDIA',
    asignadoAId: '',
    ordenId: null,
    fechaProgramada: filtroFecha.value || hoyIso,
    descripcion: ''
  };
  modalNuevaTareaAbierto.value = true;
}

function cerrarModales() {
  modalInasistenciaAbierto.value = false;
  modalNuevaTareaAbierto.value = false;
}

async function onAvanzar(id) {
  if (procesandoAccion.value) return;
  procesandoAccion.value = true;
  limpiarMensajes();
  try {
    await avanzarTareaEstado(id);
    mensajeFeedback.value = `Estado de la tarea #${id} actualizado.`;
    await cargarBandeja();
  } catch (err) {
    errorMsg.value = err?.message || `No se pudo avanzar el estado de la tarea #${id}.`;
  } finally {
    procesandoAccion.value = false;
  }
}

async function onTransferirAuto(id) {
  if (procesandoAccion.value) return;
  procesandoAccion.value = true;
  limpiarMensajes();
  try {
    const res = await transferirTareaAutomatica(id);
    const destino = res.tarea?.asignadoANombre || 'otro mecánico';
    mensajeFeedback.value = `Tarea #${id} reasignada automáticamente a ${destino}.`;
    await cargarBandeja();
  } catch (err) {
    errorMsg.value = err?.message || `No se pudo reasignar la tarea #${id}.`;
  } finally {
    procesandoAccion.value = false;
  }
}

async function onCancelar(id) {
  if (procesandoAccion.value) return;
  procesandoAccion.value = true;
  limpiarMensajes();
  try {
    await cancelarTarea(id);
    mensajeFeedback.value = `Tarea #${id} cancelada.`;
    await cargarBandeja();
  } catch (err) {
    errorMsg.value = err?.message || `No se pudo cancelar la tarea #${id}.`;
  } finally {
    procesandoAccion.value = false;
  }
}

async function confirmarInasistencia() {
  if (!formInasistencia.value.empleadoAusenteId || enviandoModal.value) return;
  enviandoModal.value = true;
  limpiarMensajes();
  try {
    const res = await transferirPorInasistencia({
      empleadoAusenteId: Number(formInasistencia.value.empleadoAusenteId),
      fecha: formInasistencia.value.fecha,
      incluirOrdenesTrabajo: Boolean(formInasistencia.value.incluirOrdenesTrabajo)
    });
    const cant = res.resultado?.tareasTransferidas ?? 0;
    mensajeFeedback.value = `Inasistencia procesada (${cant} tarea(s) transferida(s)).`;
    cerrarModales();
    await cargarBandeja();
  } catch (err) {
    errorMsg.value = err?.message || 'No se pudo procesar la reasignación por inasistencia.';
  } finally {
    enviandoModal.value = false;
  }
}

async function confirmarNuevaTarea() {
  if (!formTarea.value.titulo || enviandoModal.value) return;
  enviandoModal.value = true;
  limpiarMensajes();
  try {
    await crearTarea({
      titulo: formTarea.value.titulo,
      prioridad: formTarea.value.prioridad,
      asignadoAId: formTarea.value.asignadoAId ? Number(formTarea.value.asignadoAId) : null,
      ordenId: formTarea.value.ordenId ? Number(formTarea.value.ordenId) : null,
      fechaProgramada: formTarea.value.fechaProgramada || hoyIso,
      descripcion: formTarea.value.descripcion || null
    });
    mensajeFeedback.value = 'Tarea creada y asignada correctamente.';
    cerrarModales();
    await cargarBandeja();
  } catch (err) {
    errorMsg.value = err?.message || 'No fue posible crear la tarea.';
  } finally {
    enviandoModal.value = false;
  }
}

onMounted(() => {
  cargarBandeja();
});
</script>

<style scoped>
.mt-page {
  max-width: 1280px;
  margin: 0 auto;
  padding: 28px 24px 48px;
  color: var(--text-primary);
}

.mt-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 18px;
  margin-bottom: 20px;
}

.mt-volver {
  margin: 0 0 10px;
  padding: 6px 12px;
  font-size: 13px;
  font-weight: 600;
  background: transparent;
  border: 1px solid var(--border-color);
  border-radius: 8px;
  color: var(--text-primary);
  cursor: pointer;
}
.mt-volver:hover {
  border-color: #E67E22;
  color: #E67E22;
}

.mt-header h1 {
  margin: 0 0 6px;
  font-size: 28px;
  font-weight: 800;
}

.mt-subtitle {
  margin: 0;
  color: var(--text-secondary);
  font-size: 14px;
}

.mt-controls {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.mt-badge {
  font-size: 12px;
  font-weight: 600;
  padding: 7px 12px;
  border-radius: 999px;
  background: #fef3c7;
  color: #92400e;
}

.mt-badge.online {
  background: #dcfce7;
  color: #166534;
}

.btn-primario,
.btn-secundario,
.btn-refrescar,
.btn-limpiar {
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  padding: 8px 14px;
  border: 1px solid transparent;
  cursor: pointer;
}

.btn-primario,
.btn-refrescar {
  background: #ea580c;
  color: #ffffff;
}

.btn-secundario {
  background: #1e293b;
  border-color: #475569;
  color: #f8fafc;
}

.btn-limpiar {
  background: #e2e8f0;
  color: #0f172a;
}

.mt-filtros {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 14px;
  background: #ffffff;
  color: #0f172a;
  padding: 14px 18px;
  border-radius: 12px;
  margin-bottom: 18px;
}

.filtro-campo {
  display: flex;
  flex-direction: column;
  gap: 5px;
  min-width: 180px;
}

.filtro-campo label {
  font-size: 12px;
  font-weight: 700;
  color: #334155;
}

.filtro-campo select,
.filtro-campo input,
.filtro-campo textarea {
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  padding: 8px 10px;
  font-size: 13px;
  color: #0f172a;
  background: #ffffff;
}

.mt-alerta {
  padding: 10px 14px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 16px;
}

.mt-alerta.ok {
  background: #f0fdf4;
  color: #166534;
}

.mt-alerta.error {
  background: #fef2f2;
  color: #b91c1c;
}

.mt-resumen {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 18px;
}

.resumen-card {
  background: #ffffff;
  color: #0f172a;
  border-radius: 12px;
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.resumen-card span {
  font-size: 12px;
  color: #64748b;
  font-weight: 600;
}

.resumen-card strong {
  font-size: 22px;
  font-weight: 800;
}

.mt-panel {
  background: #ffffff;
  color: #0f172a;
  border-radius: 12px;
  padding: 18px;
}

.mt-vacio {
  padding: 28px;
  text-align: center;
  color: #64748b;
}

.tabla-wrapper {
  overflow-x: auto;
}

.mt-tabla {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.mt-tabla th,
.mt-tabla td {
  padding: 12px 10px;
  border-bottom: 1px solid #e2e8f0;
  text-align: left;
  vertical-align: top;
}

.mt-tabla th {
  font-size: 12px;
  color: #475569;
  font-weight: 700;
}

.tarea-titulo {
  font-weight: 700;
  color: #0f172a;
}

.tarea-desc {
  display: block;
  color: #64748b;
  margin-top: 2px;
}

.tarea-meta {
  font-size: 11px;
  color: #475569;
  margin-top: 4px;
}

.pill {
  display: inline-block;
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
}

.pill.alta {
  background: #fee2e2;
  color: #991b1b;
}

.pill.media {
  background: #fef3c7;
  color: #92400e;
}

.pill.baja {
  background: #e0f2fe;
  color: #075985;
}

.pill.pendiente {
  background: #f1f5f9;
  color: #334155;
}

.pill.en_proceso {
  background: #dbeafe;
  color: #1d4ed8;
}

.pill.completada {
  background: #dcfce7;
  color: #166534;
}

.pill.cancelada {
  background: #fee2e2;
  color: #991b1b;
}

.acciones-cell {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.btn-accion {
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #0f172a;
  border-radius: 6px;
  padding: 5px 9px;
  font-size: 11px;
  font-weight: 700;
  cursor: pointer;
}

.btn-accion:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.btn-accion.avanzar {
  background: #16a34a;
  border-color: #16a34a;
  color: #ffffff;
}

.btn-accion.transferir {
  background: #2563eb;
  border-color: #2563eb;
  color: #ffffff;
}

.btn-accion.cancelar {
  background: #dc2626;
  border-color: #dc2626;
  color: #ffffff;
}

.modal-backdrop {
  position: fixed;
  inset: 0;
  background: rgba(15, 23, 42, 0.65);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  z-index: 50;
}

.modal-card {
  width: 100%;
  max-width: 520px;
  background: #ffffff;
  color: #0f172a;
  border-radius: 14px;
  padding: 20px;
}

.modal-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 14px;
}

.modal-head h2 {
  margin: 0;
  font-size: 18px;
}

.btn-cerrar {
  border: none;
  background: transparent;
  font-size: 16px;
  cursor: pointer;
}

.modal-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.checkbox-fila {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 600;
}

.carga-preview {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px 12px;
  font-size: 12px;
}

.carga-preview ul {
  margin: 6px 0 0;
  padding-left: 18px;
}

.modal-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 8px;
}
</style>