<template>
  <div class="au-page">
    <header class="au-header">
      <div>
        <p class="au-eyebrow">S3-T12 · CAM-02</p>
        <h1>Auditoría del Sistema</h1>
        <p class="au-subtitle">
          Consulta de trazabilidad y cambios registrados en el sistema por usuario, tabla y fecha.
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
          <option value="INSERT">INSERT</option>
          <option value="UPDATE">UPDATE</option>
          <option value="DELETE">DELETE</option>
          <option value="REASIGNAR">REASIGNAR</option>
          <option value="TRANSFERIR">TRANSFERIR</option>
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
        <button type="button" class="btn-primario" @click="buscar(0)">Filtrar</button>
        <button type="button" class="btn-limpiar" @click="limpiarFiltros">Limpiar</button>
      </div>
    </section>

    <p v-if="errorMsg" class="au-error">{{ errorMsg }}</p>

    <section class="au-panel">
      <div class="au-meta">
        <span>Total de registros: <strong>{{ paginacion.totalElementos }}</strong></span>
        <span>Página {{ paginacion.pagina + 1 }} de {{ Math.max(1, paginacion.totalPaginas) }}</span>
      </div>

      <div v-if="!registros.length && !cargando" class="au-vacio">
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

      <div v-if="paginacion.totalPaginas > 1" class="paginacion-bar">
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
          :disabled="paginacion.pagina + 1 >= paginacion.totalPaginas || cargando"
          @click="buscar(paginacion.pagina + 1)"
        >
          Siguiente
        </button>
      </div>
    </section>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue';
import { consultarAuditoria, listarTablasAuditadas } from '../services/auditoriaService';

const registros = ref([]);
const tablas = ref([]);
const conectadoApi = ref(false);
const cargando = ref(false);
const errorMsg = ref('');

const filtros = ref({
  usuarioId: '',
  tabla: '',
  accion: '',
  desde: '',
  hasta: ''
});

const paginacion = ref({
  pagina: 0,
  tamanio: 20,
  totalElementos: 0,
  totalPaginas: 1
});

function formatearFechaHora(valor) {
  if (!valor) return '-';
  const d = new Date(valor);
  if (Number.isNaN(d.getTime())) return String(valor);
  return new Intl.DateTimeFormat('es-CO', {
    dateStyle: 'short',
    timeStyle: 'medium'
  }).format(d);
}

function formatearDetalle(detalle) {
  if (!detalle) return '{}';
  if (typeof detalle === 'string') return detalle;
  try {
    return JSON.stringify(detalle, null, 2);
  } catch {
    return String(detalle);
  }
}

function limpiarFiltros() {
  filtros.value = {
    usuarioId: '',
    tabla: '',
    accion: '',
    desde: '',
    hasta: ''
  };
  buscar(0);
}

async function buscar(paginaObjetivo = 0) {
  cargando.value = true;
  errorMsg.value = '';
  try {
    const res = await consultarAuditoria({
      usuarioId: filtros.value.usuarioId,
      tabla: filtros.value.tabla,
      accion: filtros.value.accion,
      desde: filtros.value.desde,
      hasta: filtros.value.hasta,
      page: paginaObjetivo,
      size: paginacion.value.tamanio
    });
    registros.value = res.pagina.contenido || [];
    paginacion.value = {
      pagina: res.pagina.pagina ?? paginaObjetivo,
      tamanio: res.pagina.tamanio ?? 20,
      totalElementos: res.pagina.totalElementos ?? registros.value.length,
      totalPaginas: res.pagina.totalPaginas ?? 1
    };
    conectadoApi.value = res.desdeApi;
  } catch (err) {
    errorMsg.value =
      err?.response?.data?.message || err?.message || 'No se pudo consultar la auditoría.';
  } finally {
    cargando.value = false;
  }
}

onMounted(async () => {
  tablas.value = await listarTablasAuditadas();
  await buscar(0);
});
</script>

<style scoped>
.au-page {
  max-width: 1280px;
  margin: 0 auto;
  padding: 28px 24px 48px;
  color: #f8fafc;
}

.au-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 18px;
  margin-bottom: 20px;
}

.au-eyebrow {
  margin: 0 0 6px;
  font-size: 12px;
  font-weight: 700;
  color: #fb923c;
  text-transform: uppercase;
  letter-spacing: 0.05em;
}

.au-header h1 {
  margin: 0 0 6px;
  font-size: 28px;
  font-weight: 800;
}

.au-subtitle {
  margin: 0;
  color: #cbd5e1;
  font-size: 14px;
}

.au-controls {
  display: flex;
  align-items: center;
  gap: 10px;
}

.au-badge {
  font-size: 12px;
  font-weight: 600;
  padding: 7px 12px;
  border-radius: 999px;
  background: #fef3c7;
  color: #92400e;
}

.au-badge.online {
  background: #dcfce7;
  color: #166534;
}

.btn-primario,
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

.btn-limpiar {
  background: #e2e8f0;
  color: #0f172a;
}

.btn-limpiar:disabled,
.btn-refrescar:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.au-filtros {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px;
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
  min-width: 150px;
}

.filtro-campo label {
  font-size: 12px;
  font-weight: 700;
  color: #334155;
}

.filtro-campo input,
.filtro-campo select {
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  padding: 8px 10px;
  font-size: 13px;
  color: #0f172a;
  background: #ffffff;
}

.filtros-botones {
  display: flex;
  gap: 8px;
}

.au-error {
  background: #fef2f2;
  color: #b91c1c;
  padding: 10px 14px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 16px;
}

.au-panel {
  background: #ffffff;
  color: #0f172a;
  border-radius: 12px;
  padding: 18px;
}

.au-meta {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: #475569;
  margin-bottom: 12px;
}

.au-vacio {
  padding: 28px;
  text-align: center;
  color: #64748b;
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
  padding: 10px;
  border-bottom: 1px solid #e2e8f0;
  text-align: left;
  vertical-align: top;
}

.au-tabla th {
  font-size: 12px;
  color: #475569;
  font-weight: 700;
}

.nowrap {
  white-space: nowrap;
}

.usuario-nombre {
  font-weight: 700;
}

.usuario-meta {
  color: #64748b;
  font-size: 11px;
}

.tabla-code {
  background: #f1f5f9;
  padding: 2px 6px;
  border-radius: 4px;
  font-size: 12px;
}

.pill {
  display: inline-block;
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  background: #e2e8f0;
  color: #334155;
}

.pill.insert {
  background: #dcfce7;
  color: #166534;
}

.pill.update,
.pill.reasignar,
.pill.transferir {
  background: #dbeafe;
  color: #1d4ed8;
}

.pill.delete {
  background: #fee2e2;
  color: #991b1b;
}

.detalle-json {
  margin: 0;
  max-width: 380px;
  max-height: 96px;
  overflow: auto;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 6px 8px;
  font-size: 11px;
  color: #1e293b;
}

.paginacion-bar {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 14px;
}
</style>
