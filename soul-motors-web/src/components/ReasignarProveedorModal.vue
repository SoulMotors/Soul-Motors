<template>
  <div
    v-if="visible && pedido"
    class="modal-backdrop"
    role="dialog"
    aria-modal="true"
    aria-labelledby="titulo-modal-reasignar"
  >
    <div class="modal-card">
      <div class="modal-header">
        <div>
          <p class="modal-eyebrow">S3-T06b · Reasignación de Proveedor</p>
          <h3 id="titulo-modal-reasignar">
            Pedido #{{ pedido.id }} — {{ pedido.proveedorNombre }}
          </h3>
        </div>
        <button type="button" class="btn-cerrar" @click="cerrar" aria-label="Cerrar modal">
          ✕
        </button>
      </div>

      <div class="resumen-pedido">
        <div>
          <span class="label">Estado actual</span>
          <strong class="valor">{{ pedido.estado }}</strong>
        </div>
        <div>
          <span class="label">Costo actual</span>
          <strong class="valor">{{ formatoMoneda(pedido.totalCosto) }}</strong>
        </div>
        <div>
          <span class="label">Entrega estimada</span>
          <strong class="valor">{{ pedido.fechaEntregaEstimada || 'Sin fecha' }}</strong>
        </div>
      </div>

      <p v-if="pedido.motivoIncumplimiento" class="alerta-incumplimiento">
        <strong>Motivo de incumplimiento:</strong> {{ pedido.motivoIncumplimiento }}
      </p>

      <div class="barra-criterios">
        <span class="criterio-label">Ordenar / comparar por:</span>
        <div class="criterio-botones">
          <button
            type="button"
            class="btn-criterio"
            :class="{ activo: criterioOrden === 'prioridad' }"
            @click="criterioOrden = 'prioridad'"
          >
            Prioridad
          </button>
          <button
            type="button"
            class="btn-criterio"
            :class="{ activo: criterioOrden === 'costo' }"
            @click="criterioOrden = 'costo'"
          >
            Costo
          </button>
          <button
            type="button"
            class="btn-criterio"
            :class="{ activo: criterioOrden === 'tiempo' }"
            @click="criterioOrden = 'tiempo'"
          >
            Tiempo de entrega
          </button>
        </div>
      </div>

      <div v-if="cargando" class="estado-info">
        Consultando proveedores alternativos...
      </div>

      <div v-else-if="alternativosOrdenados.length === 0" class="estado-vacio">
        No hay proveedores alternativos disponibles para este pedido.
      </div>

      <div v-else class="lista-alternativos">
        <label
          v-for="alt in alternativosOrdenados"
          :key="alt.proveedorId"
          class="tarjeta-alternativo"
          :class="{ seleccionado: Number(proveedorSeleccionadoId) === Number(alt.proveedorId) }"
        >
          <input
            type="radio"
            name="proveedorAlternativo"
            :value="alt.proveedorId"
            v-model="proveedorSeleccionadoId"
            class="radio-oculto"
          />

          <div class="alt-top">
            <div>
              <span class="badge-prioridad">Prioridad #{{ alt.prioridad }}</span>
              <h4 class="alt-nombre">{{ alt.nombre }}</h4>
              <span v-if="alt.nit" class="alt-nit">NIT: {{ alt.nit }}</span>
            </div>
            <div class="alt-costo">
              <strong>{{ formatoMoneda(alt.costoTotalEstimado) }}</strong>
              <span
                class="diferencia"
                :class="{
                  ahorro: Number(alt.diferenciaCosto) < 0,
                  sobrecosto: Number(alt.diferenciaCosto) > 0
                }"
              >
                {{ formatoDiferencia(alt.diferenciaCosto) }}
              </span>
            </div>
          </div>

          <div class="alt-meta">
            <span><strong>Entrega:</strong> {{ alt.tiempoEntregaDias }} día(s)</span>
            <span>
              <strong>Tarifa pactada:</strong>
              {{ alt.piezasConTarifaPactada }}/{{ alt.totalPiezasPedido }} piezas
            </span>
          </div>
        </label>
      </div>

      <div class="campo-motivo">
        <label for="motivo-reasignacion">Motivo de reasignación (obligatorio)</label>
        <textarea
          id="motivo-reasignacion"
          v-model="motivo"
          rows="2"
          placeholder="Ej: Proveedor principal incumplió fecha de entrega; se reasigna por mejor tiempo de respuesta."
        ></textarea>
      </div>

      <p v-if="errorValidacion" class="error-texto">{{ errorValidacion }}</p>
      <p v-if="errorBackend" class="error-texto" role="alert">{{ errorBackend }}</p>

      <div class="modal-footer">
        <button type="button" class="btn-secundario" :disabled="enviando" @click="cerrar">
          Cancelar
        </button>
        <button
          type="button"
          class="btn-primario"
          :disabled="enviando || cargando || alternativosOrdenados.length === 0"
          @click="confirmar"
        >
          {{ enviando ? 'Reasignando...' : 'Confirmar reasignación' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue';

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  pedido: {
    type: Object,
    default: null
  },
  alternativos: {
    type: Array,
    default: () => []
  },
  cargando: {
    type: Boolean,
    default: false
  },
  enviando: {
    type: Boolean,
    default: false
  },
  // Error del backend (catch del padre) para mostrarlo dentro del modal (BUG-15).
  errorBackend: {
    type: String,
    default: ''
  }
});

const emit = defineEmits(['close', 'confirm']);

const criterioOrden = ref('prioridad');
const proveedorSeleccionadoId = ref(null);
const motivo = ref('');
const errorValidacion = ref('');

const alternativosOrdenados = computed(() => {
  const lista = [...(props.alternativos || [])];
  if (criterioOrden.value === 'costo') {
    lista.sort((a, b) => Number(a.costoTotalEstimado ?? 0) - Number(b.costoTotalEstimado ?? 0));
  } else if (criterioOrden.value === 'tiempo') {
    lista.sort((a, b) => Number(a.tiempoEntregaDias ?? 0) - Number(b.tiempoEntregaDias ?? 0));
  } else {
    lista.sort((a, b) => Number(a.prioridad ?? 999) - Number(b.prioridad ?? 999));
  }
  return lista;
});

watch(
  () => [props.visible, alternativosOrdenados.value],
  ([estaVisible, lista]) => {
    if (!estaVisible) return;
    errorValidacion.value = '';
    if (!motivo.value && props.pedido?.motivoIncumplimiento) {
      motivo.value = `Reasignación por: ${props.pedido.motivoIncumplimiento}`;
    }
    const existeSeleccion = lista.some(
      (item) => Number(item.proveedorId) === Number(proveedorSeleccionadoId.value)
    );
    if (!existeSeleccion) {
      proveedorSeleccionadoId.value = lista.length ? lista[0].proveedorId : null;
    }
  },
  { immediate: true }
);

watch(
  () => props.visible,
  (estaVisible) => {
    if (!estaVisible) {
      motivo.value = '';
      errorValidacion.value = '';
      proveedorSeleccionadoId.value = null;
      criterioOrden.value = 'prioridad';
    }
  }
);

function formatoMoneda(valor) {
  return new Intl.NumberFormat('es-CO', {
    style: 'currency',
    currency: 'COP',
    maximumFractionDigits: 0
  }).format(Number(valor || 0));
}

function formatoDiferencia(diff) {
  const num = Number(diff || 0);
  if (num === 0) return 'Igual costo';
  const prefijo = num > 0 ? '+' : '';
  return `${prefijo}${formatoMoneda(num)}`;
}

function cerrar() {
  if (props.enviando) return;
  emit('close');
}

function confirmar() {
  errorValidacion.value = '';
  if (!proveedorSeleccionadoId.value) {
    errorValidacion.value = 'Selecciona un proveedor alternativo.';
    return;
  }
  if (!motivo.value.trim()) {
    errorValidacion.value = 'El motivo de reasignación es obligatorio.';
    return;
  }

  const seleccionado =
    props.alternativos.find(
      (item) => Number(item.proveedorId) === Number(proveedorSeleccionadoId.value)
    ) || null;

  emit('confirm', {
    pedidoId: props.pedido.id,
    nuevoProveedorId: Number(proveedorSeleccionadoId.value),
    motivo: motivo.value.trim(),
    criterio: criterioOrden.value,
    alternativoSeleccionado: seleccionado
  });
}
</script>

<style scoped>
.modal-backdrop {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.65);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  z-index: 1000;
}

.modal-card {
  width: 100%;
  max-width: 680px;
  max-height: 90vh;
  overflow-y: auto;
  background: var(--bg-card, #ffffff);
  color: var(--text-primary, #1e293b);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 12px;
  padding: 20px 24px;
  box-shadow: 0 20px 45px rgba(0, 0, 0, 0.35);
}

.modal-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}

.modal-eyebrow {
  margin: 0 0 2px;
  font-size: 12px;
  font-weight: 700;
  color: #ea580c;
  text-transform: uppercase;
}

.modal-header h3 {
  margin: 0;
  font-size: 18px;
  color: var(--text-primary, #1e293b);
}

.btn-cerrar {
  border: 1px solid var(--border-color, #cbd5e1);
  background: var(--input-bg, #f1f5f9);
  color: var(--text-primary, #334155);
  border-radius: 8px;
  width: 32px;
  height: 32px;
  cursor: pointer;
}

.resumen-pedido {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 10px;
  background: var(--input-bg, #f8fafc);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 8px;
  padding: 12px;
  margin-bottom: 12px;
}

.resumen-pedido .label {
  display: block;
  font-size: 12px;
  color: var(--text-secondary, #64748b);
}

.resumen-pedido .valor {
  font-size: 14px;
  color: var(--text-primary, #1e293b);
}

.alerta-incumplimiento {
  background: rgba(220, 38, 38, 0.12);
  border-left: 4px solid #dc2626;
  color: var(--text-primary, #991b1b);
  padding: 10px 12px;
  border-radius: 6px;
  font-size: 13px;
  margin: 0 0 14px;
}

.barra-criterios {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 12px;
}

.criterio-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary, #475569);
}

.criterio-botones {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.btn-criterio {
  border: 1px solid var(--border-color, #cbd5e1);
  background: var(--input-bg, #ffffff);
  color: var(--text-primary, #334155);
  padding: 6px 12px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.btn-criterio.activo {
  background: #ea580c;
  border-color: #ea580c;
  color: #ffffff;
}

.lista-alternativos {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 14px;
}

.tarjeta-alternativo {
  display: block;
  border: 1.5px solid var(--border-color, #cbd5e1);
  background: var(--input-bg, transparent);
  border-radius: 10px;
  padding: 12px 14px;
  cursor: pointer;
  transition: border-color 0.15s, background-color 0.15s;
}

.tarjeta-alternativo.seleccionado {
  border-color: #ea580c;
  background: rgba(234, 88, 12, 0.12);
}

.radio-oculto {
  display: none;
}

.alt-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 8px;
}

.badge-prioridad {
  display: inline-block;
  font-size: 11px;
  font-weight: 700;
  background: var(--bg-card, #e2e8f0);
  border: 1px solid var(--border-color, #cbd5e1);
  color: var(--text-primary, #1e293b);
  padding: 2px 8px;
  border-radius: 999px;
  margin-bottom: 4px;
}

.alt-nombre {
  margin: 0;
  font-size: 15px;
  color: var(--text-primary, #1e293b);
}

.alt-nit {
  font-size: 12px;
  color: var(--text-secondary, #64748b);
}

.alt-costo {
  text-align: right;
}

.alt-costo strong {
  display: block;
  font-size: 15px;
  color: var(--text-primary, #1e293b);
}

.diferencia {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary, #475569);
}

.diferencia.ahorro {
  color: #2ecc71;
}

.diferencia.sobrecosto {
  color: #e67e22;
}

.alt-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  font-size: 13px;
  color: var(--text-secondary, #334155);
}

.campo-motivo {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: 10px;
}

.campo-motivo label {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, #1e293b);
}

.campo-motivo textarea {
  border: 1px solid var(--border-color, #cbd5e1);
  background: var(--input-bg, #ffffff);
  color: var(--text-primary, #1e293b);
  border-radius: 8px;
  padding: 8px 10px;
  font-family: inherit;
  font-size: 13px;
}

.error-texto {
  color: #e74c3c;
  font-size: 13px;
  font-weight: 600;
  margin: 4px 0 8px;
}

.estado-info,
.estado-vacio {
  padding: 16px;
  text-align: center;
  background: var(--input-bg, #f8fafc);
  color: var(--text-secondary, #475569);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 8px;
  font-size: 13px;
  margin-bottom: 12px;
}

.modal-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 12px;
}

.btn-secundario,
.btn-primario {
  border: none;
  border-radius: 8px;
  padding: 9px 16px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.btn-secundario {
  background: var(--input-bg, #e2e8f0);
  color: var(--text-primary, #1e293b);
  border: 1px solid var(--border-color, #cbd5e1);
}

.btn-primario {
  background: #ea580c;
  color: #ffffff;
}

.btn-primario:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
</style>