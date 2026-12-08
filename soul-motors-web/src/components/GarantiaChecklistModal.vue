<template>
  <div class="modal-backdrop" @click.self="cerrarSeguro">
    <div class="modal-box">
      <div class="modal-head">
        <div>
          <span class="modal-tag">Control de Calidad y Garantía</span>
          <h3>Orden {{ orden.id }} — {{ orden.vehiculo }} ({{ orden.placa }})</h3>
        </div>
        <button type="button" class="close-btn" @click="cerrarSeguro" aria-label="Cerrar">
          <X :size="18" />
        </button>
      </div>

      <div class="modal-body">
        <div v-if="errorValidacion" class="alert-error" role="alert">
          {{ errorValidacion }}
        </div>

        <div class="section-block">
          <h4>Checklist Técnico de Trabajos Realizados</h4>
          <p class="hint">Verifica los 5 puntos críticos antes de certificar la garantía de entrega.</p>

          <div class="checklist-grid">
            <label class="check-item" :class="{ checked: form.checklist.torque }">
              <input type="checkbox" v-model="form.checklist.torque" />
              <div>
                <strong>Torque y Ajuste Mecánico</strong>
                <span>Verificación de par de apriete en tornillería crítica</span>
              </div>
            </label>

            <label class="check-item" :class="{ checked: form.checklist.frenos }">
              <input type="checkbox" v-model="form.checklist.frenos" />
              <div>
                <strong>Sistema de Frenos</strong>
                <span>Pastillas, discos, nivel de líquido y purga</span>
              </div>
            </label>

            <label class="check-item" :class="{ checked: form.checklist.sistemaElectrico }">
              <input type="checkbox" v-model="form.checklist.sistemaElectrico" />
              <div>
                <strong>Sistema Eléctrico</strong>
                <span>Carga de batería, luces, tablero y sensores</span>
              </div>
            </label>

            <label class="check-item" :class="{ checked: form.checklist.pruebaRuta }">
              <input type="checkbox" v-model="form.checklist.pruebaRuta" />
              <div>
                <strong>Prueba de Ruta</strong>
                <span>Recorrido dinámico sin ruidos ni vibraciones</span>
              </div>
            </label>

            <label class="check-item check-item-full" :class="{ checked: form.checklist.estanqueidadEmpaques }">
              <input type="checkbox" v-model="form.checklist.estanqueidadEmpaques" />
              <div>
                <strong>Estanqueidad de Empaques</strong>
                <span>Ausencia de fugas en zonas intervenidas</span>
              </div>
            </label>
          </div>
        </div>

        <div class="section-block">
          <h4>Cobertura y Datos de Entrega</h4>
          <div class="coverage-row">
            <div class="field">
              <label for="garantia-dias">Cobertura en Días</label>
              <div class="input-unit">
                <input id="garantia-dias" type="number" min="0" v-model.number="form.dias" />
                <span>días</span>
              </div>
            </div>
            <div class="field">
              <label for="garantia-km">Cobertura en Kilómetros</label>
              <div class="input-unit">
                <input id="garantia-km" type="number" min="0" step="100" v-model.number="form.kilometros" />
                <span>km</span>
              </div>
            </div>
          </div>

          <div class="coverage-row" style="margin-top: 12px;">
            <div class="field">
              <label for="garantia-km-entrega">Kilometraje de Entrega</label>
              <div class="input-unit">
                <input
                  id="garantia-km-entrega"
                  type="number"
                  min="0"
                  v-model="form.kmEntrega"
                  placeholder="Ej. 45200"
                />
                <span>km</span>
              </div>
            </div>
            <div class="field">
              <label for="garantia-series">Series/Lotes de Piezas</label>
              <input
                id="garantia-series"
                type="text"
                class="text-input"
                v-model="form.seriesLotesPiezas"
                placeholder="Ej. LOTE-A12, SER-9981"
              />
            </div>
          </div>

          <div class="field" style="margin-top: 12px;">
            <label for="garantia-obs">Observaciones Técnicas</label>
            <textarea
              id="garantia-obs"
              v-model="form.observaciones"
              rows="2"
              placeholder="Notas del control de calidad..."
            ></textarea>
          </div>
        </div>
      </div>

      <div class="modal-foot">
        <span class="status-note" :class="todosMarcados ? 'ok' : 'warn'">
          {{ mensajeChecklist }}
        </span>
        <div class="foot-actions">
          <button type="button" class="btn-secondary" :disabled="guardando" @click="cerrarSeguro">
            Cancelar
          </button>
          <button
            type="button"
            class="btn-primary"
            :disabled="!todosMarcados || guardando"
            @click="guardar"
          >
            <ShieldCheck :size="16" />
            {{ guardando ? 'Certificando...' : 'Guardar y Certificar Garantía' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref, computed } from 'vue'
import { X, ShieldCheck } from 'lucide-vue-next'

const props = defineProps({ orden: { type: Object, required: true } })
const emit = defineEmits(['close', 'save'])

const garantiaActual = props.orden?.garantia ?? {}
const checklistActual = garantiaActual.checklist ?? {}

const errorValidacion = ref('')
const guardando = ref(false)

const form = reactive({
  checklist: {
    torque: Boolean(checklistActual.torque),
    frenos: Boolean(checklistActual.frenos),
    sistemaElectrico: Boolean(checklistActual.sistemaElectrico),
    pruebaRuta: Boolean(checklistActual.pruebaRuta),
    estanqueidadEmpaques: Boolean(checklistActual.estanqueidadEmpaques)
  },
  dias: garantiaActual.dias ?? 30,
  kilometros: garantiaActual.kilometros ?? 1000,
  kmEntrega: garantiaActual.kmEntrega ?? '',
  seriesLotesPiezas: garantiaActual.seriesLotesPiezas ?? '',
  observaciones: garantiaActual.observaciones ?? ''
})

const puntosMarcados = computed(() => {
  const values = Object.values(form.checklist)
  return values.filter(Boolean).length
})

const totalPuntos = 5
const todosMarcados = computed(() => puntosMarcados.value === totalPuntos)

const mensajeChecklist = computed(() => {
  if (todosMarcados.value) {
    return `Checklist completo (${puntosMarcados.value}/${totalPuntos})`
  }
  const faltantes = totalPuntos - puntosMarcados.value
  return `Faltan ${faltantes} punto(s) por verificar (${puntosMarcados.value}/${totalPuntos})`
})

const cerrarSeguro = () => {
  if (guardando.value) return
  emit('close')
}

const validarFormularioGarantia = () => {
  if (!props.orden?.id) {
    throw new Error('Excepción: No se encontró una orden válida para certificar la garantía.')
  }

  if (!todosMarcados.value) {
    throw new Error(
      `Excepción de checklist: Debes verificar los ${totalPuntos} puntos críticos (${puntosMarcados.value}/${totalPuntos} completos).`
    )
  }

  const diasNum = Number(form.dias)
  const kmNum = Number(form.kilometros)

  if (!Number.isFinite(diasNum) || !Number.isInteger(diasNum) || diasNum < 0) {
    throw new Error('Excepción de cobertura: Los días de cobertura deben ser un número entero mayor o igual a 0.')
  }

  if (diasNum > 730) {
    throw new Error('Excepción lógica de cobertura: La cobertura en días no puede superar los 730 días (máximo 2 años).')
  }

  if (!Number.isFinite(kmNum) || kmNum < 0) {
    throw new Error('Excepción de cobertura: La cobertura en kilómetros no puede ser negativa.')
  }

  if (kmNum > 100000) {
    throw new Error('Excepción lógica de cobertura: La cobertura en kilómetros no puede superar los 100,000 km.')
  }

  if (diasNum === 0 && kmNum === 0) {
    throw new Error('Excepción de cobertura: Debes ingresar cobertura en días (> 0) o en kilómetros (> 0).')
  }

  const rawKmEntrega = String(form.kmEntrega ?? '').trim()
  if (!rawKmEntrega) {
    throw new Error('Excepción de entrega: El kilometraje de entrega es obligatorio para emitir el certificado.')
  }

  const kmEnt = Number(rawKmEntrega)
  if (!Number.isFinite(kmEnt) || kmEnt <= 0) {
    throw new Error('Excepción lógica de entrega: El kilometraje de entrega debe ser un número mayor a 0 km.')
  }

  if (kmEnt > 300000) {
    throw new Error('Excepción lógica de entrega: El kilometraje de entrega (300,000 km máx.) es ilógico para el vehículo.')
  }

  const seriesLimpia = String(form.seriesLotesPiezas || '').trim()
  if (seriesLimpia.length > 120) {
    throw new Error('Excepción de datos: El campo Series/Lotes de Piezas no puede superar los 120 caracteres.')
  }

  const obsLimpia = String(form.observaciones || '').trim()
  if (obsLimpia.length > 500) {
    throw new Error('Excepción de datos: Las observaciones técnicas no pueden superar los 500 caracteres.')
  }

  return {
    dias: diasNum,
    kilometros: kmNum,
    kmEntrega: kmEnt
  }
}

const guardar = () => {
  errorValidacion.value = ''
  guardando.value = true

  try {
    const datosValidados = validarFormularioGarantia()
    const fechaEmision = new Date().toISOString().slice(0, 10)
    const codigoCertificado =
      props.orden?.garantia?.certificado?.codigo ||
      `CERT-${props.orden.id}-${fechaEmision.replaceAll('-', '')}`

    emit('save', {
      ordenId: props.orden.id,
      garantia: {
        checklist: { ...form.checklist },
        dias: datosValidados.dias,
        kilometros: datosValidados.kilometros,
        kmEntrega: datosValidados.kmEntrega,
        seriesLotesPiezas: String(form.seriesLotesPiezas || '').trim(),
        observaciones: String(form.observaciones || '').trim(),
        estadoGarantia: 'VIGENTE',
        certificada: true,
        certificado: {
          codigo: codigoCertificado,
          ordenId: props.orden.id,
          vehiculo: props.orden.vehiculo,
          placa: props.orden.placa,
          cliente: props.orden.cliente,
          fechaEmision,
          vigenciaDias: datosValidados.dias,
          vigenciaKm: datosValidados.kilometros,
          kmEntrega: datosValidados.kmEntrega,
          checklistVerificado: true
        }
      }
    })
  } catch (err) {
    errorValidacion.value = err?.message || 'Ocurrió una excepción al validar el certificado de garantía.'
  } finally {
    guardando.value = false
  }
}
</script>

<style scoped>
.modal-backdrop { position: fixed; inset: 0; background: rgba(0, 0, 0, 0.65); display: flex; align-items: center; justify-content: center; z-index: 50; padding: 20px; }
.modal-box { background: var(--bg-card); color: var(--text-primary); border: 1px solid var(--border-color); border-radius: 16px; width: 100%; max-width: 680px; max-height: 90vh; display: flex; flex-direction: column; overflow: hidden; box-shadow: 0 20px 40px rgba(0, 0, 0, 0.4); }
.modal-head { display: flex; justify-content: space-between; align-items: flex-start; padding: 20px 24px; border-bottom: 1px solid var(--border-color); }
.modal-tag { font-size: 11px; text-transform: uppercase; letter-spacing: 0.5px; color: #E67E22; font-weight: 700; }
.modal-head h3 { margin: 4px 0 0; font-size: 17px; }
.close-btn { background: transparent; border: none; color: var(--text-secondary); cursor: pointer; padding: 4px; }
.modal-body { padding: 20px 24px; display: flex; flex-direction: column; gap: 20px; overflow-y: auto; }
.alert-error { background: rgba(231, 76, 60, 0.14); border: 1px solid rgba(231, 76, 60, 0.45); color: #E74C3C; padding: 10px 14px; border-radius: 10px; font-size: 12px; font-weight: 600; }
.section-block h4 { margin: 0 0 4px; font-size: 14px; font-weight: 600; }
.hint { margin: 0 0 12px; font-size: 12px; color: var(--text-secondary); }
.checklist-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
.check-item { display: flex; align-items: flex-start; gap: 10px; padding: 12px; border-radius: 10px; border: 1px solid var(--border-color); background: var(--input-bg); cursor: pointer; transition: 0.2s; }
.check-item-full { grid-column: 1 / -1; }
.check-item.checked { border-color: #2ECC71; background: rgba(46, 204, 113, 0.08); }
.check-item input { accent-color: #2ECC71; width: 16px; height: 16px; margin-top: 2px; flex-shrink: 0; }
.check-item strong { display: block; font-size: 13px; }
.check-item span { font-size: 11px; color: var(--text-secondary); }
.coverage-row { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; margin-top: 10px; }
.field label { display: block; font-size: 12px; color: var(--text-secondary); margin-bottom: 6px; }
.input-unit { display: flex; align-items: center; background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 10px; padding-right: 12px; }
.input-unit input { flex: 1; background: transparent; border: none; color: var(--text-primary); padding: 9px 12px; font-size: 13px; outline: none; }
.input-unit span { font-size: 12px; color: var(--text-secondary); font-weight: 600; }
.text-input { width: 100%; box-sizing: border-box; background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 10px; padding: 9px 12px; color: var(--text-primary); font-size: 13px; outline: none; }
textarea { width: 100%; box-sizing: border-box; background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 10px; padding: 10px 12px; color: var(--text-primary); font-size: 13px; outline: none; resize: none; }
.modal-foot { display: flex; justify-content: space-between; align-items: center; padding: 16px 24px; border-top: 1px solid var(--border-color); gap: 12px; }
.status-note { font-size: 12px; font-weight: 600; }
.status-note.ok { color: #2ECC71; }
.status-note.warn { color: #E67E22; }
.foot-actions { display: flex; gap: 10px; }
.btn-secondary { background: transparent; border: 1px solid var(--border-color); color: var(--text-primary); padding: 8px 14px; border-radius: 10px; font-size: 12px; cursor: pointer; }
.btn-primary { background: #E67E22; border: none; color: #fff; padding: 8px 16px; border-radius: 10px; font-size: 12px; font-weight: 600; cursor: pointer; display: flex; align-items: center; gap: 6px; transition: opacity 0.2s; }
.btn-primary:disabled { opacity: 0.45; cursor: not-allowed; }
</style>