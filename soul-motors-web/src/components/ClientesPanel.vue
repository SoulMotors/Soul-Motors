<template>
  <section class="card cp-section">
    <div class="cp-header">
      <div class="cp-titles">
        <h3>Clientes y Motocicletas</h3>
        <p>Registra clientes y asocia sus motocicletas (relación 1:N)</p>
      </div>
      <div class="cp-actions">
        <div class="cp-search">
          <Search :size="16" />
          <input v-model="search" type="text" placeholder="Buscar nombre o cédula..." />
        </div>
        <button type="button" class="cp-btn-primary" @click="openCreate">
          <UserPlus :size="16" /><span>Nuevo cliente</span>
        </button>
      </div>
    </div>

    <p v-if="cargando" class="cp-empty">Cargando clientes…</p>
    <p v-else-if="error" class="cp-error">{{ error }}</p>
    <p v-else-if="!filtrados.length" class="cp-empty">No hay clientes que coincidan con la búsqueda.</p>

    <div v-else class="cp-grid">
      <button v-for="c in filtrados" :key="c.id" type="button" class="cp-card" @click="openDetail(c)">
        <div class="cp-avatar">{{ initials(c.name) }}</div>
        <h4>{{ c.name }}</h4>
        <span class="cp-sub">CC {{ c.documento || '—' }}</span>
        <span class="cp-sub">{{ c.phone || 'Sin teléfono' }}</span>
        <span class="cp-chip">{{ motoResumen(c) }}</span>
      </button>
    </div>

    <!-- Crear cliente -->
    <div v-if="showCreate" class="cp-overlay">
      <div class="cp-modal">
        <div class="cp-modal-head">
          <h3>Nuevo cliente</h3>
          <button type="button" class="cp-x" aria-label="Cerrar" @click="showCreate = false"><X :size="18" /></button>
        </div>
        <div class="cp-modal-body">
          <label class="cp-field"><span>Nombre completo *</span>
            <input v-model="form.name" type="text" maxlength="100" placeholder="Ej: Laura Ramírez" />
          </label>
          <label class="cp-field"><span>Cédula *</span>
            <input v-model="form.documento" type="text" inputmode="numeric" maxlength="12" placeholder="Ej: 1090456789" />
          </label>
          <label class="cp-field"><span>Teléfono *</span>
            <input v-model="form.phone" type="text" inputmode="numeric" maxlength="10" placeholder="Ej: 3001234567" />
          </label>
          <p class="cp-hint">Moto (opcional). Si registras una, completa marca, modelo y placa.</p>
          <div class="cp-row">
            <label class="cp-field"><span>Marca</span>
              <input v-model="form.marca" type="text" maxlength="50" placeholder="Ej: Yamaha" />
            </label>
            <label class="cp-field"><span>Modelo</span>
              <input v-model="form.modelo" type="text" maxlength="50" placeholder="Ej: FZ 25" />
            </label>
          </div>
          <label class="cp-field"><span>Placa</span>
            <input v-model="form.placa" type="text" maxlength="10" placeholder="Ej: ABC12D" />
          </label>
          <p v-if="createError" class="cp-error">{{ createError }}</p>
          <div class="cp-modal-actions">
            <button type="button" class="cp-btn-ghost" @click="showCreate = false">Cancelar</button>
            <button type="button" class="cp-btn-primary" :disabled="guardando" @click="guardarCliente">Guardar cliente</button>
          </div>
        </div>
      </div>
    </div>

    <!-- Detalle + motos 1:N -->
    <div v-if="detalle" class="cp-overlay">
      <div class="cp-modal">
        <div class="cp-modal-head">
          <h3>{{ detalle.name }}</h3>
          <button type="button" class="cp-x" aria-label="Cerrar" @click="detalle = null"><X :size="18" /></button>
        </div>
        <div class="cp-modal-body">
          <div class="cp-detail-grid">
            <div><span>Cédula</span><strong>{{ detalle.documento || '—' }}</strong></div>
            <div><span>Teléfono</span><strong>{{ detalle.phone || '—' }}</strong></div>
          </div>

          <h4 class="cp-section-title">Motocicletas registradas</h4>
          <div class="cp-motos">
            <div v-for="m in motos" :key="m.id" class="cp-moto-row">
              <strong>{{ m.label }}</strong><span>Placa: {{ m.placa }}</span>
            </div>
            <p v-if="cargandoMotos" class="cp-empty">Cargando motos…</p>
            <p v-else-if="!motos.length" class="cp-empty">Sin motocicletas registradas.</p>
          </div>

          <div class="cp-moto-add">
            <input v-model="motoForm.marca" type="text" maxlength="50" placeholder="Marca (ej: Yamaha)" />
            <input v-model="motoForm.modelo" type="text" maxlength="50" placeholder="Modelo (ej: FZ 25)" />
            <input v-model="motoForm.placa" type="text" maxlength="10" placeholder="Placa (ej: ABC12D)" />
            <button type="button" class="cp-btn-primary" :disabled="guardandoMoto" @click="agregarMoto">Agregar</button>
          </div>
          <p v-if="motoError" class="cp-error">{{ motoError }}</p>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { Search, UserPlus, X } from 'lucide-vue-next'
import { listarClientes, crearClienteVenta } from '../services/ventasService'
import { listarMotosCliente, agregarMotoCliente, placaValida, enriquecerClientesConMotos } from '../services/clienteService'

const clientes = ref([])
const cargando = ref(false)
const error = ref('')
const search = ref('')

const initials = (n) => (n || '').split(' ').filter(Boolean).slice(0, 2).map(w => w[0].toUpperCase()).join('') || '?'

const motoResumen = (c) => {
  if (c?.motosError) return 'Error al cargar motos'
  const motos = Array.isArray(c?.motos) ? c.motos : []
  if (!motos.length) return 'Sin moto'
  const base = motos[0].label || motos[0].placa || 'Moto'
  return motos.length > 1 ? `${base} · +${motos.length - 1} más` : base
}

const filtrados = computed(() => {
  const q = search.value.trim().toLowerCase()
  if (!q) return clientes.value
  return clientes.value.filter(c =>
    String(c.name || '').toLowerCase().includes(q) ||
    String(c.documento || '').toLowerCase().includes(q)
  )
})

const cargarClientes = async () => {
  cargando.value = true
  error.value = ''
  try {
    clientes.value = await listarClientes()
    clientes.value = await enriquecerClientesConMotos(clientes.value)
  } catch (err) {
    error.value = err?.message || 'No se pudieron cargar los clientes.'
  } finally {
    cargando.value = false
  }
}
onMounted(cargarClientes)

// --- Crear cliente ---
const showCreate = ref(false)
const guardando = ref(false)
const createError = ref('')
const form = ref({ name: '', documento: '', phone: '', marca: '', modelo: '', placa: '' })

const openCreate = () => {
  form.value = { name: '', documento: '', phone: '', marca: '', modelo: '', placa: '' }
  createError.value = ''
  showCreate.value = true
}

const validar = () => {
  const name = form.value.name.trim()
  const documento = form.value.documento.trim()
  const phone = form.value.phone.trim()
  const marca = form.value.marca.trim()
  const modelo = form.value.modelo.trim()
  const placa = form.value.placa.trim()
  if (!/^[a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\s]{3,100}$/.test(name)) { createError.value = 'El nombre solo debe contener letras (mínimo 3).'; return false }
  if (!/^\d{6,12}$/.test(documento)) { createError.value = 'La cédula debe tener entre 6 y 12 dígitos.'; return false }
  if (!/^\d{7,10}$/.test(phone)) { createError.value = 'El teléfono debe tener entre 7 y 10 dígitos.'; return false }
  if (marca || modelo || placa) {
    if (!marca || !modelo || !placa) { createError.value = 'Para registrar la moto completa marca, modelo y placa.'; return false }
    if (!placaValida(placa)) { createError.value = 'Placa inválida (ej: ABC12D o ABC123).'; return false }
  }
  if (clientes.value.some(c => String(c.documento || '').trim() === documento)) { createError.value = 'Ya existe un cliente con esa cédula.'; return false }
  return true
}

const guardarCliente = async () => {
  if (guardando.value) return
  if (!validar()) return
  guardando.value = true
  createError.value = ''
  try {
    const creado = await crearClienteVenta(form.value)
    const marca = form.value.marca.trim()
    const modelo = form.value.modelo.trim()
    const placa = form.value.placa.trim()
    if (marca && modelo && placa && creado?.id != null) {
      try {
        const moto = await agregarMotoCliente(creado.id, { marca, modelo, placa })
        creado.moto = moto.label
        creado.placa = moto.placa
      } catch { /* cliente creado; la moto se puede añadir desde el detalle */ }
    }
    clientes.value.unshift(creado)
    showCreate.value = false
  } catch (err) {
    createError.value = err?.message || 'No se pudo registrar el cliente.'
  } finally {
    guardando.value = false
  }
}

// --- Detalle + motos ---
const detalle = ref(null)
const motos = ref([])
const cargandoMotos = ref(false)
const motoForm = ref({ marca: '', modelo: '', placa: '' })
const motoError = ref('')
const guardandoMoto = ref(false)

const openDetail = async (c) => {
  detalle.value = c
  motos.value = []
  motoForm.value = { marca: '', modelo: '', placa: '' }
  motoError.value = ''
  cargandoMotos.value = true
  try {
    motos.value = await listarMotosCliente(c.id)
  } finally {
    cargandoMotos.value = false
  }
}

const agregarMoto = async () => {
  if (guardandoMoto.value || !detalle.value) return
  const marca = motoForm.value.marca.trim()
  const modelo = motoForm.value.modelo.trim()
  const placa = motoForm.value.placa.trim()
  if (!marca || !modelo || !placa) { motoError.value = 'Completa marca, modelo y placa.'; return }
  if (!placaValida(placa)) { motoError.value = 'Placa inválida (ej: ABC12D o ABC123).'; return }
  guardandoMoto.value = true
  motoError.value = ''
  try {
    const nueva = await agregarMotoCliente(detalle.value.id, { marca, modelo, placa })
    motos.value.push(nueva)
    motoForm.value = { marca: '', modelo: '', placa: '' }
    const ref0 = clientes.value.find(c => String(c.id) === String(detalle.value.id))
    if (ref0) { ref0.moto = nueva.label; ref0.placa = nueva.placa }
  } catch (err) {
    motoError.value = err?.message || 'No se pudo registrar la moto.'
  } finally {
    guardandoMoto.value = false
  }
}
</script>

<style scoped>
.cp-section { display: flex; flex-direction: column; gap: 16px; }
.cp-header { display: flex; justify-content: space-between; align-items: flex-end; gap: 16px; flex-wrap: wrap; }
.cp-titles h3 { margin: 0; font-size: 18px; color: var(--text-primary); }
.cp-titles p { margin: 2px 0 0; font-size: 13px; color: var(--text-secondary); }
.cp-actions { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; }
.cp-search { display: flex; align-items: center; gap: 6px; background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 10px; padding: 8px 12px; color: var(--text-secondary); }
.cp-search input { border: none; background: transparent; outline: none; color: var(--text-primary); font-size: 14px; }

.cp-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(190px, 1fr)); gap: 12px; }
.cp-card { display: flex; flex-direction: column; align-items: center; gap: 4px; text-align: center; background: var(--bg-card); border: 1px solid var(--border-color); border-radius: 14px; padding: 18px 14px; cursor: pointer; transition: border-color .15s, transform .15s; }
.cp-card:hover { border-color: var(--accent-primary); transform: translateY(-2px); }
.cp-card h4 { margin: 6px 0 0; font-size: 15px; color: var(--text-primary); overflow-wrap: anywhere; }
.cp-sub { font-size: 12px; color: var(--text-secondary); overflow-wrap: anywhere; }
.cp-chip { margin-top: 6px; font-size: 12px; font-weight: 600; color: var(--text-primary); background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 999px; padding: 3px 10px; overflow-wrap: anywhere; }
.cp-avatar { width: 48px; height: 48px; border-radius: 50%; background: var(--accent-primary); color: #fff; display: flex; align-items: center; justify-content: center; font-weight: 700; }

.cp-empty { color: var(--text-secondary); font-size: 14px; padding: 8px 0; }
.cp-error { color: #e74c3c; font-size: 13px; margin: 4px 0 0; }
.cp-hint { font-size: 12px; color: var(--text-secondary); margin: 2px 0 0; }

.cp-overlay { position: fixed; inset: 0; background: rgba(0,0,0,0.6); backdrop-filter: blur(4px); display: flex; align-items: center; justify-content: center; z-index: 130; padding: 16px; }
.cp-modal { background: var(--bg-card); border: 1px solid var(--border-color); border-radius: 16px; width: 460px; max-width: 100%; max-height: 90vh; overflow-y: auto; padding: 22px; display: flex; flex-direction: column; gap: 14px; }
.cp-modal-head { display: flex; justify-content: space-between; align-items: center; border-bottom: 1px solid var(--border-color); padding-bottom: 10px; }
.cp-modal-head h3 { margin: 0; font-size: 16px; color: var(--text-primary); }
.cp-x { background: transparent; border: none; color: var(--text-secondary); cursor: pointer; display: flex; }
.cp-x:hover { color: var(--text-primary); }
.cp-modal-body { display: flex; flex-direction: column; gap: 10px; }

.cp-field { display: flex; flex-direction: column; gap: 4px; }
.cp-field > span { font-size: 11px; font-weight: 700; color: var(--text-secondary); }
.cp-row { display: flex; gap: 10px; }
.cp-row .cp-field { flex: 1; min-width: 0; }
.cp-modal-body input { background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 8px; padding: 10px 12px; color: var(--text-primary); font-size: 14px; outline: none; }
.cp-modal-body input:focus { border-color: var(--accent-primary); }

.cp-modal-actions { display: flex; gap: 10px; margin-top: 4px; }
.cp-btn-primary { display: inline-flex; align-items: center; justify-content: center; gap: 6px; flex: 1; background: var(--accent-primary); color: #fff; border: none; border-radius: 10px; padding: 11px 16px; font-weight: 600; cursor: pointer; }
.cp-btn-primary:hover { background: var(--accent-primary-hover); }
.cp-btn-primary:disabled { opacity: .6; cursor: default; }
.cp-btn-ghost { padding: 11px 16px; border-radius: 10px; border: 1px solid var(--border-color); background: transparent; color: var(--text-secondary); font-weight: 600; cursor: pointer; }
.cp-btn-ghost:hover { color: var(--text-primary); background: var(--input-bg); }

.cp-detail-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
.cp-detail-grid span { font-size: 11px; font-weight: 700; color: var(--text-secondary); display: block; }
.cp-detail-grid strong { font-size: 15px; color: var(--text-primary); }
.cp-section-title { margin: 6px 0 0; font-size: 13px; color: var(--text-primary); }
.cp-motos { display: flex; flex-direction: column; gap: 6px; }
.cp-moto-row { display: flex; justify-content: space-between; gap: 8px; background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 8px; padding: 8px 12px; }
.cp-moto-row strong { color: var(--text-primary); font-size: 14px; overflow-wrap: anywhere; }
.cp-moto-row span { color: var(--text-secondary); font-size: 13px; white-space: nowrap; }
.cp-moto-add { display: grid; grid-template-columns: 1fr 1fr 1fr auto; gap: 8px; align-items: center; }
.cp-moto-add input { background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 8px; padding: 9px 10px; color: var(--text-primary); font-size: 13px; outline: none; min-width: 0; }
.cp-moto-add .cp-btn-primary { flex: none; white-space: nowrap; }
</style>
