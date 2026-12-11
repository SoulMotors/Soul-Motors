<template>
  <AppShell
    :isDarkMode="isDarkMode"
    :navItems="navItems"
    activeKey="trabajadores"
    title="Gestión de Trabajadores"
    subtitle="Control de personal, técnicos y personal de taller"
    @navigate="$emit('change-view', $event)"
    @toggle-theme="$emit('toggle-theme')"
    @logout="$emit('change-view', 'login')"
  >
    <section class="card display-section">
      <div class="card-header-flex">
        <div class="header-titles-group">
          <h3>Nómina y Equipo Activo</h3>
          <p>Listado de colaboradores registrados con opciones de consulta y modificación</p>
        </div>

        <div class="controls-right-group">
          <button
            v-if="esAdminTrabajadores"
            type="button"
            class="btn-hire-direct btn-green"
            @click="openHireModal"
          >
            <UserPlus :size="16" />
            <span>Contratar</span>
          </button>

          <button
            v-if="esAdminTrabajadores"
            type="button"
            class="btn-hire-direct btn-red"
            :disabled="!workersData.length"
            @click="openFireModal()"
          >
            <UserMinus :size="16" />
            <span>Despedir</span>
          </button>

          <div class="search-box-wrapper">
            <Search :size="16" class="search-icon-input" />
            <input v-model="searchQuery" type="text" placeholder="Buscar trabajador..." class="search-input" />
          </div>
        </div>
      </div>

      <p v-if="feedbackTrabajadores" class="alerta-ok" role="status">{{ feedbackTrabajadores }}</p>
      <p v-if="errorTrabajadores" class="alerta-error" role="alert">{{ errorTrabajadores }}</p>

      <div class="workers-metrics-wrap" v-if="hasWorkersMetrics">
        <WorkersMetrics :workers="workersData" @open-worker="openConsultModal" />
      </div>

      <p v-if="cargandoTrabajadores" class="empty-state">Cargando nómina desde el servidor...</p>
      <p v-else-if="!filteredWorkers.length" class="empty-state">No hay trabajadores que coincidan con la búsqueda.</p>

      <div class="workers-grid">
        <div v-for="worker in filteredWorkers" :key="String(worker.id)" class="worker-card">
          <div class="worker-card-header">
            <div class="worker-avatar-box"><Users :size="20" /></div>
            <div class="worker-main-titles">
              <h4>{{ worker.name }}</h4>
              <span class="worker-role-badge">{{ worker.role }}</span>
            </div>

            <div class="dropdown-wrapper">
              <button class="gear-btn" aria-label="Opciones" @click.stop="toggleMenu(worker.id)"><Settings :size="18" /></button>
              <div v-if="activeMenuId === worker.id" class="dropdown-menu" @click.stop>
                <button class="dropdown-item" @click="openConsultModal(worker)"><Eye :size="14" /><span>Consultar Trabajador</span></button>
                <button v-if="esAdminTrabajadores" class="dropdown-item" @click="openEditModal(worker)"><Edit3 :size="14" /><span>Modificar Trabajador</span></button>
              </div>
            </div>
          </div>

          <div class="worker-card-body">
            <div class="worker-info-row"><span>Cédula:</span><strong>{{ worker.cedula }}</strong></div>
            <div class="worker-info-row"><span>Horas Laborales:</span><strong>{{ worker.horas }} hrs / semana</strong></div>
            <div class="worker-info-row"><span>Teléfono:</span><strong>{{ worker.telefono }}</strong></div>
          </div>
        </div>
      </div>
    </section>

    <div v-if="showConsultModal" class="modal-overlay" @click.self="showConsultModal = false">
      <div class="modal-card">
        <div class="modal-header">
          <h3>Detalles del Trabajador</h3>
          <button class="close-btn" aria-label="Cerrar" @click="showConsultModal = false"><X :size="18" /></button>
        </div>
        <div v-if="selectedWorker" class="modal-body">
          <div class="detail-group"><span>Nombre Completo:</span><strong>{{ selectedWorker.name }}</strong></div>
          <div class="detail-group"><span>Cargo / Rol:</span><strong>{{ selectedWorker.role }}</strong></div>
          <div class="detail-group"><span>Número de Cédula:</span><strong>{{ selectedWorker.cedula }}</strong></div>
          <div class="detail-group"><span>Horas Laborales:</span><strong>{{ selectedWorker.horas }} horas semanales</strong></div>
          <div class="detail-group"><span>Teléfono de Contacto:</span><strong>{{ selectedWorker.telefono }}</strong></div>
          <div class="detail-group"><span>Fecha de Ingreso:</span><strong>{{ fmtDate(selectedWorker.ingreso) }}</strong></div>
          <div class="detail-group"><span>Órdenes Activas:</span><strong>{{ selectedWorker.ordenesActivas ?? 0 }}</strong></div>
          <div class="detail-group"><span>Estado Actual:</span><strong class="text-success">Activo en Taller</strong></div>
        </div>
      </div>
    </div>

    <div v-if="showEditModal" class="modal-overlay" @click.self="showEditModal = false">
      <div class="modal-card">
        <div class="modal-header">
          <h3>Modificar Datos del Trabajador</h3>
          <button class="close-btn" aria-label="Cerrar" @click="showEditModal = false"><X :size="18" /></button>
        </div>
        <div v-if="editForm" class="modal-body">
          <div class="form-group">
            <label>Nombre Completo</label>
            <input v-model.trim="editForm.name" type="text" class="form-input" @input="editError = ''" />
          </div>
          <div class="form-group">
            <label>Cargo / Rol</label>
            <input v-model.trim="editForm.role" type="text" class="form-input" @input="editError = ''" />
          </div>
          <div class="form-group">
            <label>Horas Laborales (Semanales)</label>
            <input v-model.number="editForm.horas" type="number" min="1" max="80" step="1" class="form-input" @input="editError = ''" />
          </div>
          <div class="form-group">
            <label>Teléfono</label>
            <input v-model.trim="editForm.telefono" type="text" class="form-input" @input="editError = ''" />
          </div>
          <p v-if="editError" class="form-error">{{ editError }}</p>
          <button class="btn-save" @click="saveChanges">Guardar Cambios</button>
        </div>
      </div>
    </div>

    <div v-if="showHireModal" class="modal-overlay" @click.self="showHireModal = false">
      <div class="modal-card">
        <div class="modal-header">
          <h3>Contratar Nuevo Trabajador</h3>
          <button class="close-btn" aria-label="Cerrar" @click="showHireModal = false"><X :size="18" /></button>
        </div>
        <div class="modal-body">
          <div class="form-group">
            <label>Nombre Completo</label>
            <input v-model.trim="hireForm.name" type="text" placeholder="Ej: Juan Pérez" class="form-input" @input="hireError = ''" />
          </div>
          <div class="form-group">
            <label>Cargo / Rol</label>
            <select v-model="hireForm.role" class="form-input" @change="hireError = ''">
              <option value="">Selecciona un cargo</option>
              <option value="Mecánico Líder">Mecánico Líder</option>
              <option value="Mecánico Especialista">Mecánico Especialista</option>
              <option value="Ayudante de Taller">Ayudante de Taller</option>
              <option value="Jefe de Bodega">Jefe de Bodega</option>
            </select>
          </div>
          <div class="form-group">
            <label>Número de Cédula</label>
            <input v-model.trim="hireForm.cedula" type="text" placeholder="Ej: 1090123456" class="form-input" @input="hireError = ''" />
          </div>
          <div class="form-group">
            <label>Horas Laborales (Semanales)</label>
            <input v-model.number="hireForm.horas" type="number" min="1" max="80" step="1" class="form-input" @input="hireError = ''" />
          </div>
          <div class="form-group">
            <label>Teléfono</label>
            <input v-model.trim="hireForm.telefono" type="text" placeholder="Ej: 3112223344" class="form-input" @input="hireError = ''" />
          </div>
          <p v-if="hireError" class="form-error">{{ hireError }}</p>
          <button class="btn-save btn-save-hire" @click="processHire">Confirmar Contratación</button>
        </div>
      </div>
    </div>

    <div v-if="showFireModal" class="modal-overlay" @click.self="showFireModal = false">
      <div class="modal-card">
        <div class="modal-header">
          <h3 class="text-danger">Desvincular Trabajador</h3>
          <button class="close-btn" aria-label="Cerrar" @click="showFireModal = false"><X :size="18" /></button>
        </div>
        <div class="modal-body">
          <div class="form-group">
            <label>Trabajador a Desvincular</label>
            <select v-model="fireWorkerId" class="form-input" @change="fireError = ''">
              <option v-for="w in workersData" :key="w.id" :value="w.id">
                {{ w.name }} — {{ w.role }} (CC: {{ w.cedula }})
              </option>
            </select>
          </div>
          <div class="form-group">
            <label>Motivo de Desvinculación</label>
            <input
              v-model.trim="fireReason"
              type="text"
              placeholder="Ej: Terminación de contrato o bajo rendimiento"
              class="form-input"
              @input="fireError = ''"
            />
          </div>
          <p v-if="fireWorker" class="warning-text">
            ¿Confirma la desvinculación de <strong>{{ fireWorker.name }}</strong> (CC: {{ fireWorker.cedula }})? Esta acción lo retirará del equipo activo.
          </p>
          <p v-if="fireError" class="form-error">{{ fireError }}</p>
          <button class="btn-save btn-save-fire" :disabled="!fireWorker" @click="processFire">Confirmar Despido</button>
        </div>
      </div>
    </div>
  </AppShell>
</template>

<script setup>
import { ref, computed, watch, onMounted, onUnmounted } from 'vue'
import { useRoute } from 'vue-router'
import {
  LayoutDashboard,
  Package,
  Users,
  ClipboardList,
  Search,
  Settings,
  Eye,
  Edit3,
  UserPlus,
  UserMinus,
  X
} from 'lucide-vue-next'
import AppShell from '../components/AppShell.vue'
import WorkersMetrics from '../components/WorkersMetrics.vue'
import {
  listarTrabajadores,
  contratarTrabajador,
  actualizarTrabajador,
  desvincularTrabajador
} from '../services/trabajadoresService'
import { normalizarRol, obtenerRolActual } from '../utils/authRol'

defineProps({ isDarkMode: Boolean })
defineEmits(['change-view', 'toggle-theme'])

const route = useRoute()
const rolActualTrabajadores = ref(normalizarRol(obtenerRolActual()))
const refrescarRol = () => {
  rolActualTrabajadores.value = normalizarRol(obtenerRolActual())
}
watch(() => route.fullPath, refrescarRol, { immediate: true })

const esAdminTrabajadores = computed(() => rolActualTrabajadores.value === 'ADMINISTRADOR')
const esGerenteTrabajadores = computed(() => rolActualTrabajadores.value === 'GERENTE')

const navItems = computed(() => {
  const base = [
    { key: 'ordenes', label: 'Órdenes', icon: ClipboardList },
    esAdminTrabajadores.value
      ? { key: 'admin', label: 'Finanzas', icon: LayoutDashboard }
      : { key: 'gerente', label: 'Gerencia', icon: LayoutDashboard },
    { key: 'inventario', label: 'Inventario', icon: Package },
    { key: 'trabajadores', label: 'Trabajadores', icon: Users }
  ]

  if (esAdminTrabajadores.value || esGerenteTrabajadores.value) {
    base.push(
      { key: 'auditoria', label: 'Auditoría', icon: LayoutDashboard },
      { key: 'dashboard-bi', label: 'Dashboard BI', icon: LayoutDashboard },
      { key: 'proveedores', label: 'Proveedores', icon: Package }
    )
  }

  return base
})

const searchQuery = ref('')
const activeMenuId = ref(null)
const showConsultModal = ref(false)
const showEditModal = ref(false)
const showHireModal = ref(false)
const showFireModal = ref(false)
const hireError = ref('')
const fireWorkerId = ref(null)
const fireReason = ref('')
const fireError = ref('')
const selectedWorker = ref(null)
const editForm = ref(null)
const editError = ref('')
const cargandoTrabajadores = ref(false)
const errorTrabajadores = ref('')
const feedbackTrabajadores = ref('')

const defaultHire = () => ({
  name: '',
  role: 'Mecánico Especialista',
  cedula: '',
  horas: 48,
  telefono: ''
})

const hireForm = ref(defaultHire())
const hasWorkersMetrics = ref(false)

const workersData = ref([])

const cargarTrabajadores = async () => {
  cargandoTrabajadores.value = true
  errorTrabajadores.value = ''
  try {
    const lista = await listarTrabajadores()
    workersData.value = Array.isArray(lista) ? lista.filter((w) => w.activo !== false) : []
  } catch (err) {
    workersData.value = []
    errorTrabajadores.value = err?.message || 'No se pudo consultar la nómina.'
  } finally {
    cargandoTrabajadores.value = false
  }
}
const closeMenus = () => {
  activeMenuId.value = null
}

onMounted(() => {
  document.addEventListener('click', closeMenus)
  cargarTrabajadores()
})

onUnmounted(() => {
  document.removeEventListener('click', closeMenus)
})

const fmtDate = (iso) =>
  iso
    ? new Date(String(iso).slice(0, 10) + 'T00:00:00').toLocaleDateString('es-CO', {
        day: '2-digit',
        month: 'short',
        year: 'numeric'
      })
    : '—'

const todayISO = () => new Date().toISOString().slice(0, 10)

const filteredWorkers = computed(() => {
  const q = String(searchQuery.value || '').trim().toLowerCase()
  if (!q) return workersData.value
  return workersData.value.filter(
    (w) =>
      String(w.name ?? '').toLowerCase().includes(q) ||
      String(w.role ?? '').toLowerCase().includes(q) ||
      String(w.cedula ?? '').toLowerCase().includes(q) ||
      String(w.id ?? '').toLowerCase().includes(q)
  )
})

const fireWorker = computed(
  () => workersData.value.find((w) => String(w.id) === String(fireWorkerId.value)) || null
)

const validarDatosTrabajador = ({ name, role, horas, telefono }) => {
  const nombre = String(name || '').trim()
  const cargo = String(role || '').trim()
  const horasNum = Number(horas)
  const telLimpio = String(telefono || '').replace(/[\s-]/g, '').trim()

  if (!nombre || nombre.length < 3) {
    return 'El nombre completo debe tener al menos 3 caracteres.'
  }
  if (!/^[A-Za-zÁÉÍÓÚáéíóúÑñüÜ\s'.-]+$/.test(nombre)) {
    return 'El nombre solo puede contener letras y espacios.'
  }
  if (!cargo || cargo.length < 3) {
    return 'Debes indicar un cargo o rol válido.'
  }
  if (!Number.isInteger(horasNum) || horasNum < 1 || horasNum > 80) {
    return 'Las horas semanales deben ser un número entero entre 1 y 80.'
  }
  if (!telLimpio || !/^[0-9]{7,15}$/.test(telLimpio)) {
    return 'El teléfono debe tener entre 7 y 15 dígitos numéricos.'
  }
  return ''
}

const toggleMenu = (id) => {
  activeMenuId.value = activeMenuId.value === id ? null : id
}

const openConsultModal = (worker) => {
  selectedWorker.value = worker
  showConsultModal.value = true
  activeMenuId.value = null
}

const openEditModal = (worker) => {
  if (!esAdminTrabajadores.value) return
  editForm.value = { ...worker }
  editError.value = ''
  showEditModal.value = true
  activeMenuId.value = null
}

const saveChanges = async () => {
  if (!esAdminTrabajadores.value || !editForm.value) return
  const err = validarDatosTrabajador(editForm.value)
  if (err) {
    editError.value = err
    return
  }

  try {
    const actualizado = await actualizarTrabajador(editForm.value.id, {
      ...editForm.value,
      name: editForm.value.name.trim(),
      role: editForm.value.role.trim(),
      horas: Number(editForm.value.horas),
      telefono: String(editForm.value.telefono || '').replace(/[\s-]/g, '').trim()
    })

    const index = workersData.value.findIndex((w) => String(w.id) === String(editForm.value.id))
    if (index !== -1) {
      workersData.value[index] = {
        ...workersData.value[index],
        ...actualizado
      }
    }
    showEditModal.value = false
    feedbackTrabajadores.value = 'Datos del trabajador actualizados con éxito.'
  } catch (apiErr) {
    editError.value = apiErr?.message || 'No se pudieron guardar los cambios.'
  }
}

const openHireModal = () => {
  if (!esAdminTrabajadores.value) return
  hireForm.value = defaultHire()
  hireError.value = ''
  showHireModal.value = true
  activeMenuId.value = null
}

const processHire = async () => {
  if (!esAdminTrabajadores.value) return
  const f = hireForm.value
  const cedulaLimpia = String(f.cedula || '').trim()
  const err = validarDatosTrabajador(f)
  if (err) {
    hireError.value = err
    return
  }
  if (!cedulaLimpia || !/^[0-9]{6,15}$/.test(cedulaLimpia)) {
    hireError.value = 'La cédula debe contener entre 6 y 15 dígitos numéricos.'
    return
  }
  if (workersData.value.some((w) => String(w.cedula).trim() === cedulaLimpia)) {
    hireError.value = 'Ya existe un trabajador registrado con esa cédula.'
    return
  }

  try {
    const nuevo = await contratarTrabajador({
      name: f.name.trim(),
      role: f.role.trim(),
      cedula: cedulaLimpia,
      horas: Number(f.horas),
      telefono: String(f.telefono || '').replace(/[\s-]/g, '').trim(),
      ingreso: todayISO(),
      ordenesActivas: 0
    })
    workersData.value.push(nuevo)
    showHireModal.value = false
    feedbackTrabajadores.value = 'Trabajador contratado con éxito.'
  } catch (apiErr) {
    hireError.value = apiErr?.message || 'No se pudo registrar la contratación.'
  }
}

const openFireModal = (worker = null) => {
  if (!esAdminTrabajadores.value || !workersData.value.length) return
  fireWorkerId.value = worker ? worker.id : workersData.value[0].id
  fireReason.value = ''
  fireError.value = ''
  showFireModal.value = true
  activeMenuId.value = null
}

const processFire = async () => {
  if (!esAdminTrabajadores.value || !fireWorker.value) {
    fireError.value = 'Selecciona un trabajador para desvincular.'
    return
  }
  if (Number(fireWorker.value.ordenesActivas || 0) > 0) {
    fireError.value = 'No se puede desvincular a un trabajador con órdenes activas asignadas.'
    return
  }
  const motivo = String(fireReason.value || '').trim()
  if (!motivo || motivo.length < 5) {
    fireError.value = 'Ingresa un motivo de desvinculación de al menos 5 caracteres.'
    return
  }

  try {
    await desvincularTrabajador(fireWorker.value.id, motivo, fireWorker.value)
    const nombreDesvinculado = fireWorker.value.name
    workersData.value = workersData.value.filter((w) => String(w.id) !== String(fireWorkerId.value))
    showFireModal.value = false
    fireReason.value = ''
    fireError.value = ''
    feedbackTrabajadores.value = `${nombreDesvinculado} fue desvinculado del equipo.`
  } catch (apiErr) {
    fireError.value = apiErr?.message || 'No se pudo desvincular al trabajador.'
  }
}
</script>

<style scoped>
.card { background-color: var(--bg-card); border: 1px solid var(--border-color); border-radius: 16px; padding: 24px; }
.text-success { color: #2ECC71; }
.text-danger { color: #E74C3C; }
.display-section { display: flex; flex-direction: column; gap: 20px; }
.card-header-flex { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 16px; }
.header-titles-group h3 { font-size: 18px; font-weight: 600; margin: 0 0 4px 0; }
.header-titles-group p { font-size: 13px; color: var(--text-secondary); margin: 0; }
.controls-right-group { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.search-box-wrapper { position: relative; display: flex; align-items: center; }
.search-icon-input { position: absolute; left: 12px; color: var(--text-secondary); }
.search-input { background-color: var(--input-bg); border: 1px solid var(--border-color); border-radius: 10px; padding: 8px 14px 8px 36px; color: var(--text-primary); font-size: 13px; outline: none; width: 220px; height: 40px; box-sizing: border-box; }
.search-input:focus { border-color: #E67E22; }
.alerta-ok { margin: 0; background: rgba(46, 204, 113, 0.14); border: 1px solid rgba(46, 204, 113, 0.35); color: #2ECC71; padding: 10px 14px; border-radius: 10px; font-size: 13px; font-weight: 600; }
.alerta-error { margin: 0; background: rgba(231, 76, 60, 0.12); border: 1px solid rgba(231, 76, 60, 0.4); color: #E74C3C; padding: 10px 14px; border-radius: 10px; font-size: 13px; font-weight: 600; }
.empty-state { font-size: 13px; color: var(--text-secondary); margin: 0; }
.workers-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 16px; }
.worker-card { background-color: var(--input-bg); border: 1px solid var(--border-color); border-radius: 14px; padding: 16px; display: flex; flex-direction: column; gap: 12px; position: relative; }
.worker-card-header { display: flex; align-items: center; gap: 12px; position: relative; }
.worker-avatar-box { background: rgba(230, 126, 34, 0.1); color: #E67E22; width: 40px; height: 40px; border-radius: 10px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.worker-main-titles { flex: 1; }
.worker-main-titles h4 { font-size: 14px; font-weight: 700; margin: 0 0 4px; }
.worker-role-badge { font-size: 10px; color: #E67E22; font-weight: 600; background: rgba(230, 126, 34, 0.1); padding: 2px 6px; border-radius: 4px; }
.gear-btn { background: transparent; border: none; color: var(--text-secondary); cursor: pointer; padding: 4px; border-radius: 6px; display: flex; align-items: center; justify-content: center; }
.gear-btn:hover { color: #E67E22; background: rgba(230, 126, 34, 0.1); }
.dropdown-wrapper { position: relative; }
.dropdown-menu { position: absolute; right: 0; top: 28px; background: var(--bg-card); border: 1px solid var(--border-color); border-radius: 10px; box-shadow: 0 4px 12px rgba(0,0,0,0.2); z-index: 10; width: 195px; display: flex; flex-direction: column; padding: 4px; }
.dropdown-item { background: transparent; border: none; color: var(--text-primary); padding: 8px 12px; font-size: 12px; display: flex; align-items: center; gap: 8px; cursor: pointer; text-align: left; border-radius: 6px; }
.dropdown-item:hover { background: rgba(230, 126, 34, 0.15); color: #E67E22; }
.worker-card-body { border-top: 1px solid var(--border-color); padding-top: 10px; display: flex; flex-direction: column; gap: 6px; }
.worker-info-row { display: flex; justify-content: space-between; font-size: 12px; color: var(--text-secondary); }
.worker-info-row strong { color: var(--text-primary); }
.modal-overlay { position: fixed; inset: 0; background: rgba(0,0,0,0.6); backdrop-filter: blur(4px); display: flex; align-items: center; justify-content: center; z-index: 100; padding: 16px; }
.modal-card { background: var(--bg-card); border: 1px solid var(--border-color); border-radius: 16px; width: 420px; max-width: 100%; max-height: 90vh; overflow-y: auto; padding: 24px; display: flex; flex-direction: column; gap: 16px; }
.modal-header { display: flex; justify-content: space-between; align-items: center; border-bottom: 1px solid var(--border-color); padding-bottom: 12px; }
.modal-header h3 { font-size: 16px; margin: 0; font-weight: 600; }
.close-btn { background: transparent; border: none; color: var(--text-secondary); cursor: pointer; display: flex; }
.close-btn:hover { color: var(--text-primary); }
.modal-body { display: flex; flex-direction: column; gap: 12px; }
.detail-group { display: flex; justify-content: space-between; font-size: 13px; border-bottom: 1px solid var(--border-color); padding-bottom: 8px; color: var(--text-secondary); }
.detail-group strong { color: var(--text-primary); }
.form-group { display: flex; flex-direction: column; gap: 4px; }
.form-group label { font-size: 11px; font-weight: 700; color: var(--text-secondary); }
.form-input { background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 8px; padding: 8px 12px; color: var(--text-primary); font-size: 13px; outline: none; }
.form-input:focus { border-color: #E67E22; }
.form-error { font-size: 12px; color: #E74C3C; margin: 0; }
.btn-save { background: #E67E22; color: #FFF; border: none; border-radius: 8px; padding: 10px; font-weight: 600; cursor: pointer; margin-top: 8px; transition: background-color 0.2s, opacity 0.2s; }
.btn-save:hover:not(:disabled) { background: #D35400; }
.btn-save:disabled { opacity: 0.45; cursor: not-allowed; }
.btn-hire-direct { background: #E67E22; color: #FFF; border: none; padding: 8px 14px; border-radius: 10px; font-size: 12px; font-weight: 600; cursor: pointer; display: inline-flex; align-items: center; gap: 6px; height: 40px; transition: background-color 0.2s, opacity 0.2s; }
.btn-hire-direct:hover { background: #D35400; }
.btn-hire-direct.btn-green { background: #2ECC71; }
.btn-hire-direct.btn-green:hover { background: #27AE60; }
.btn-hire-direct.btn-red { background: #E74C3C; }
.btn-hire-direct.btn-red:hover { background: #C0392B; }
.btn-hire-direct:disabled { opacity: 0.45; cursor: not-allowed; }
.btn-save.btn-save-hire { background: #2ECC71; }
.btn-save.btn-save-hire:hover:not(:disabled) { background: #27AE60; }
.btn-save.btn-save-fire { background: #E74C3C; }
.btn-save.btn-save-fire:hover:not(:disabled) { background: #C0392B; }
.warning-text { font-size: 13px; color: var(--text-secondary); margin: 0; line-height: 1.4; }
</style>