<template>
  <BigModal
    title="Nueva orden de servicio"
    subtitle="Registra una orden real: busca el vehículo por placa, asigna un mecánico y describe el ingreso."
    @close="$emit('close')"
  >
    <!-- Vehículo por placa -->
    <div class="no-group">
      <label>Placa del vehículo *</label>
      <div class="no-placa-row">
        <input
          v-model="placa"
          type="text"
          maxlength="7"
          placeholder="Ej: ABC-123"
          class="no-input"
          :disabled="creando"
          @input="onPlacaInput"
          @keyup.enter.prevent="buscarVehiculo"
        />
        <button
          type="button"
          class="no-btn no-btn-ghost"
          :disabled="buscando || creando"
          @click="buscarVehiculo"
        >
          {{ buscando ? 'Buscando…' : 'Buscar' }}
        </button>
      </div>
    </div>

    <p v-if="vehiculo" class="no-ok">
      ✓ Vehículo registrado:
      <strong>{{ marcaModelo || '—' }}</strong>
      · Cliente: <strong>{{ vehiculo.clienteNombre || '—' }}</strong>
    </p>
    <p v-else class="no-hint">
      Busca una placa registrada para vincular el vehículo y visualizar su cliente.
    </p>

    <!-- Mecánico asignado -->
    <div class="no-group">
      <label>Mecánico asignado *</label>
      <select v-model="mecanicoAsignadoId" class="no-input" :disabled="creando || cargandoMecanicos || !mecanicos.length">
        <option value="">{{ cargandoMecanicos ? 'Cargando mecánicos…' : 'Selecciona un mecánico activo…' }}</option>
        <option v-for="m in mecanicos" :key="m.id" :value="m.id">{{ m.nombre }}</option>
      </select>
      <p v-if="errorMecanicos" class="no-hint no-hint-error">
        {{ errorMecanicos }}
        <button type="button" class="no-link" :disabled="cargandoMecanicos" @click="cargarMecanicos">Reintentar</button>
      </p>
    </div>

    <!-- Descripción de ingreso -->
    <div class="no-group">
      <label>Descripción de ingreso *</label>
      <textarea
        v-model="descripcionIngreso"
        maxlength="400"
        rows="3"
        placeholder="Ej: Ruido metálico en el motor al acelerar"
        class="no-input"
        :disabled="creando"
      ></textarea>
    </div>

    <!-- Prioridad + kilometraje -->
    <div class="no-row">
      <div class="no-group grow">
        <label>Prioridad</label>
        <select v-model="prioridad" class="no-input" :disabled="creando">
          <option value="ALTA">Alta</option>
          <option value="MEDIA">Media</option>
          <option value="BAJA">Baja</option>
        </select>
      </div>
      <div class="no-group grow">
        <label>Kilometraje de ingreso (opcional)</label>
        <input
          v-model="kilometrajeIngreso"
          type="text"
          inputmode="numeric"
          maxlength="7"
          placeholder="Ej: 12500"
          class="no-input"
          :disabled="creando"
          @input="onKmInput"
        />
      </div>
    </div>

    <p v-if="error" class="no-error" role="alert">{{ error }}</p>

    <template #footer>
      <button type="button" class="no-btn no-btn-ghost" :disabled="creando" @click="$emit('close')">
        Cancelar
      </button>
      <button type="button" class="no-btn no-btn-primary" :disabled="creando || !puedeCrear" @click="crear">
        {{ creando ? 'Creando…' : 'Crear orden' }}
      </button>
    </template>
  </BigModal>
</template>

<script setup>
import { computed, ref, onMounted } from 'vue'
import BigModal from './BigModal.vue'
import { motosService } from '../services/motosService'
import { ordenesService } from '../services/ordenesService'
import { extraerMensajeError } from '../utils/apiError'

const emit = defineEmits(['close', 'created'])

const placa = ref('')
const buscando = ref(false)
const vehiculo = ref(null)
const mecanicoAsignadoId = ref('')
const descripcionIngreso = ref('')
const prioridad = ref('MEDIA')
const kilometrajeIngreso = ref('')
const creando = ref(false)
const error = ref('')

// #84: los mecánicos activos se consultan directamente desde el endpoint dedicado,
// sin depender de GET /trabajadores ni de datos simulados. Si la consulta falla, se
// muestra el error y se bloquea la creación hasta disponer de una lista válida.
const mecanicos = ref([])
const cargandoMecanicos = ref(false)
const errorMecanicos = ref('')

const cargarMecanicos = async () => {
  cargandoMecanicos.value = true
  errorMecanicos.value = ''
  try {
    mecanicos.value = await ordenesService.obtenerMecanicosActivos()
    if (!mecanicos.value.length) {
      errorMecanicos.value = 'No hay mecánicos activos disponibles para asignar.'
    }
  } catch (err) {
    mecanicos.value = []
    errorMecanicos.value = extraerMensajeError(err, 'No se pudo obtener la lista de mecánicos activos.')
  } finally {
    cargandoMecanicos.value = false
  }
}

onMounted(cargarMecanicos)

const marcaModelo = computed(() =>
  vehiculo.value ? [vehiculo.value.marca, vehiculo.value.modelo].filter(Boolean).join(' ').trim() : ''
)

const normalizarPlaca = (p) => String(p || '').toUpperCase().replace(/[^A-Z0-9]/g, '')

// El vehículo encontrado debe corresponder a la placa actualmente escrita para poder crear.
const placaCoincide = computed(() =>
  Boolean(vehiculo.value?.placa) && normalizarPlaca(vehiculo.value.placa) === normalizarPlaca(placa.value)
)

const puedeCrear = computed(() =>
  Boolean(vehiculo.value?.id) &&
  placaCoincide.value &&
  Boolean(mecanicoAsignadoId.value) &&
  mecanicos.value.length > 0 &&
  descripcionIngreso.value.trim().length > 0
)

const onPlacaInput = () => {
  placa.value = placa.value.toUpperCase().replace(/[^A-Z0-9-]/g, '').slice(0, 7)
  // Al modificar la placa se invalida cualquier búsqueda pendiente (su respuesta ya no
  // corresponde a lo escrito) y el vehículo encontrado si deja de coincidir.
  busquedaSeq++
  buscando.value = false
  if (vehiculo.value && normalizarPlaca(vehiculo.value.placa) !== normalizarPlaca(placa.value)) {
    vehiculo.value = null
  }
}

const onKmInput = () => {
  kilometrajeIngreso.value = kilometrajeIngreso.value.replace(/[^0-9]/g, '').slice(0, 7)
}

// Secuencia para descartar respuestas tardías de búsquedas de placa anteriores.
let busquedaSeq = 0
const buscarVehiculo = async () => {
  error.value = ''
  vehiculo.value = null
  // Acepta la placa con o sin guion; se normaliza a XXX-NNN para la consulta.
  const limpia = normalizarPlaca(placa.value)
  if (!/^[A-Z]{3}(\d{3}|\d{2}[A-Z])$/.test(limpia)) {
    error.value = 'Ingresa una placa válida (ej: ABC-123 o ABC123) para buscar el vehículo.'
    return
  }
  const canonica = `${limpia.slice(0, 3)}-${limpia.slice(3)}`
  const seq = ++busquedaSeq
  buscando.value = true
  try {
    const motos = await motosService.buscarPorPlaca(canonica)
    if (seq !== busquedaSeq) return // respuesta tardía: ya hay una búsqueda más reciente
    const exacta = (motos || []).find((m) => normalizarPlaca(m.placa) === limpia)
    if (!exacta) {
      error.value = `No hay un vehículo registrado con la placa ${canonica}. Debe registrarse antes de crear la orden.`
      return
    }
    vehiculo.value = exacta
  } catch (err) {
    if (seq !== busquedaSeq) return
    error.value = extraerMensajeError(err, 'No se pudo buscar el vehículo por placa.')
  } finally {
    if (seq === busquedaSeq) buscando.value = false
  }
}

const crear = async () => {
  if (!puedeCrear.value || creando.value) return
  error.value = ''
  // El mecánico elegido debe pertenecer a la lista de activos vigente.
  if (!mecanicos.value.some((m) => String(m.id) === String(mecanicoAsignadoId.value))) {
    error.value = 'El mecánico seleccionado no está en la lista de activos. Elige uno válido.'
    return
  }
  creando.value = true
  try {
    // Persistencia real vía POST /api/ordenes (CrearOrdenRequest). Sin fallback local.
    const creada = await ordenesService.crearOrdenTecnico({
      vehiculoId: vehiculo.value.id,
      mecanicoAsignadoId: mecanicoAsignadoId.value,
      descripcionIngreso: descripcionIngreso.value.trim(),
      prioridad: prioridad.value,
      kilometrajeIngreso: kilometrajeIngreso.value
    })
    // No se notifica éxito hasta confirmar un id y un estado reales del backend.
    const id = creada?.id ?? creada?.ordenId ?? null
    const estado = creada?.estado ?? creada?.estadoOrden ?? null
    if (id == null || !estado) {
      error.value = 'El servidor no confirmó el identificador o el estado de la orden. Verifica antes de continuar.'
      return
    }
    emit('created', { orden: creada, id, estado })
  } catch (err) {
    error.value = extraerMensajeError(err, 'No se pudo registrar la orden en el servidor.')
  } finally {
    creando.value = false
  }
}
</script>

<style scoped>
.no-group { display: flex; flex-direction: column; gap: 6px; }
.no-group.grow { flex: 1; min-width: 0; }
.no-row { display: flex; gap: 14px; flex-wrap: wrap; }
.no-group label { font-size: 13px; font-weight: 600; color: var(--text-secondary); }
.no-input {
  width: 100%; background: var(--input-bg); color: var(--text-primary);
  border: 1px solid var(--border-color); border-radius: 10px; padding: 10px 12px;
  font-size: 14px; font-family: inherit;
}
.no-input:focus { outline: none; border-color: #E67E22; }
.no-placa-row { display: flex; gap: 8px; }
.no-placa-row .no-input { flex: 1; }
.no-ok { font-size: 13px; color: var(--text-primary); margin: 0; }
.no-hint { font-size: 12px; color: var(--text-secondary); margin: 2px 0 0; }
.no-hint-error { color: #E74C3C; display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.no-link { background: transparent; border: none; color: #E67E22; font-weight: 600; font-size: 12px; cursor: pointer; padding: 0; text-decoration: underline; }
.no-link:disabled { opacity: 0.5; cursor: default; }
.no-error { font-size: 13px; color: #ef4444; margin: 0; font-weight: 600; }
.no-btn {
  border-radius: 10px; padding: 10px 18px; font-size: 14px; font-weight: 600;
  cursor: pointer; border: 1px solid var(--border-color);
}
.no-btn:disabled { opacity: 0.5; cursor: default; }
.no-btn-ghost { background: transparent; color: var(--text-secondary); }
.no-btn-ghost:hover:not(:disabled) { color: var(--text-primary); border-color: var(--text-secondary); }
.no-btn-primary { background: #E67E22; border-color: #E67E22; color: #fff; }
.no-btn-primary:hover:not(:disabled) { background: #d46e16; }
</style>
