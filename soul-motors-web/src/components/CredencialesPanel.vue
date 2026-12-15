<template>
  <section class="card cr-section">
    <div class="cr-header">
      <div class="cr-titles">
        <h3>Credenciales y Usuarios</h3>
        <p>Modifica correo, contraseña e información personal de cualquier rol (solo ADMINISTRADOR)</p>
      </div>
      <div class="cr-search">
        <Search :size="16" />
        <input v-model="search" type="text" placeholder="Buscar nombre, correo o rol..." />
      </div>
    </div>

    <p v-if="cargando" class="cr-empty">Cargando usuarios…</p>
    <template v-else>
      <div v-if="errorCarga" class="cr-note cr-error-note">
        <p>{{ errorCarga }}</p>
        <button type="button" class="cr-retry" @click="cargar">Reintentar</button>
      </div>
      <p v-else-if="!usuarios.length" class="cr-empty">No hay usuarios registrados.</p>
      <p v-else-if="!filtrados.length" class="cr-empty">No hay usuarios que coincidan con la búsqueda.</p>

      <div v-else class="cr-grid">
        <button v-for="u in filtrados" :key="u.id" type="button" class="cr-card" @click="abrirEdicion(u)">
          <div class="cr-avatar">{{ initials(u.nombre || u.correo) }}</div>
          <h4>{{ u.nombre || 'Sin nombre' }}</h4>
          <span class="cr-sub">{{ u.correo || 'Sin correo' }}</span>
          <span v-if="u.rol" class="cr-chip">{{ u.rol }}</span>
        </button>
      </div>
    </template>

    <!-- Modal de edición -->
    <div v-if="editando" class="cr-overlay">
      <div class="cr-modal">
        <div class="cr-modal-head">
          <h3>Editar credenciales</h3>
          <button type="button" class="cr-x" aria-label="Cerrar" @click="cerrar"><X :size="18" /></button>
        </div>
        <div class="cr-modal-body">
          <label class="cr-field"><span>Nombre completo</span>
            <input v-model="form.nombre" type="text" maxlength="100" placeholder="Ej: Carlos Mendoza" />
          </label>
          <label class="cr-field"><span>Correo electrónico *</span>
            <input v-model="form.correo" type="email" maxlength="120" placeholder="Ej: carlos@soulmotors.com" />
          </label>
          <label class="cr-field"><span>Teléfono</span>
            <input v-model="form.telefono" type="text" inputmode="numeric" maxlength="10" placeholder="Ej: 3001234567" />
          </label>

          <p class="cr-hint">Contraseña (opcional). Déjala vacía para no cambiarla.</p>
          <label class="cr-field"><span>Nueva contraseña</span>
            <input v-model="form.password" type="password" maxlength="64" placeholder="Mínimo 8 caracteres" autocomplete="new-password" />
          </label>
          <label class="cr-field"><span>Confirmar contraseña</span>
            <input v-model="form.password2" type="password" maxlength="64" placeholder="Repite la contraseña" autocomplete="new-password" />
          </label>

          <p v-if="error" class="cr-error">{{ error }}</p>
          <p v-if="exito" class="cr-ok">{{ exito }}</p>
        </div>
        <div class="cr-modal-foot">
          <button type="button" class="cr-btn-cancel" @click="cerrar">Cancelar</button>
          <button type="button" class="cr-btn-primary" :disabled="guardando" @click="guardar">
            {{ guardando ? 'Guardando…' : 'Guardar cambios' }}
          </button>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { Search, X } from 'lucide-vue-next'
import { listarUsuarios, actualizarCredenciales } from '../services/usuariosService'

const usuarios = ref([])
const cargando = ref(false)
const search = ref('')

const initials = (n) => (n || '').split(/[\s@.]/).filter(Boolean).slice(0, 2).map(w => w[0].toUpperCase()).join('') || '?'

const filtrados = computed(() => {
  const q = search.value.trim().toLowerCase()
  if (!q) return usuarios.value
  return usuarios.value.filter(u =>
    String(u.nombre || '').toLowerCase().includes(q) ||
    String(u.correo || '').toLowerCase().includes(q) ||
    String(u.rol || '').toLowerCase().includes(q)
  )
})

const errorCarga = ref('')
const cargar = async () => {
  cargando.value = true
  errorCarga.value = ''
  try {
    usuarios.value = await listarUsuarios()
  } catch (err) {
    // No ocultar el error devolviendo una lista vacía: mostrarlo y permitir reintento.
    usuarios.value = []
    errorCarga.value = err?.message || 'No se pudo cargar la lista de usuarios.'
  } finally {
    cargando.value = false
  }
}
onMounted(cargar)

const editando = ref(null)
const guardando = ref(false)
const error = ref('')
const exito = ref('')
const form = ref({ nombre: '', correo: '', telefono: '', password: '', password2: '' })

const abrirEdicion = (u) => {
  editando.value = u
  error.value = ''
  exito.value = ''
  form.value = {
    nombre: u.nombre || '',
    correo: u.correo || '',
    telefono: u.telefono || '',
    password: '',
    password2: ''
  }
}

const cerrar = () => { editando.value = null }

const correoValido = (c) => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(String(c || '').trim())

const validar = () => {
  const f = form.value
  if (!correoValido(f.correo)) return 'Ingresa un correo electrónico válido.'
  if (f.telefono && !/^\d{7,10}$/.test(f.telefono.trim())) return 'El teléfono debe tener entre 7 y 10 dígitos.'
  if (f.password || f.password2) {
    if (f.password.length < 8) return 'La contraseña debe tener al menos 8 caracteres.'
    if (f.password !== f.password2) return 'Las contraseñas no coinciden.'
  }
  return ''
}

const guardar = async () => {
  error.value = ''
  exito.value = ''
  const msg = validar()
  if (msg) { error.value = msg; return }
  guardando.value = true
  try {
    await actualizarCredenciales(editando.value.id, {
      nombre: form.value.nombre,
      correo: form.value.correo,
      telefono: form.value.telefono,
      password: form.value.password || undefined
    })
    // Refleja los cambios en la tarjeta localmente.
    editando.value.nombre = form.value.nombre
    editando.value.correo = form.value.correo
    editando.value.telefono = form.value.telefono
    exito.value = 'Credenciales actualizadas correctamente.'
  } catch (err) {
    error.value = err?.message || 'No se pudieron actualizar las credenciales.'
  } finally {
    guardando.value = false
  }
}
</script>

<style scoped>
.cr-section { display: flex; flex-direction: column; gap: 16px; }
.cr-header { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; flex-wrap: wrap; }
.cr-titles h3 { margin: 0 0 4px; font-size: 18px; color: var(--text-primary); }
.cr-titles p { margin: 0; font-size: 13px; color: var(--text-secondary); }
.cr-search { display: flex; align-items: center; gap: 8px; background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 10px; padding: 8px 12px; color: var(--text-secondary); min-width: 240px; }
.cr-search input { border: none; background: transparent; color: var(--text-primary); outline: none; width: 100%; font-size: 13px; }

.cr-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(190px, 1fr)); gap: 14px; }
.cr-card { display: flex; flex-direction: column; align-items: center; gap: 4px; text-align: center; background: var(--bg-card); border: 1px solid var(--border-color); border-radius: 14px; padding: 18px 14px; cursor: pointer; transition: border-color .15s, transform .15s; }
.cr-card:hover { border-color: var(--accent-primary); transform: translateY(-2px); }
.cr-card h4 { margin: 6px 0 0; font-size: 15px; color: var(--text-primary); overflow-wrap: anywhere; }
.cr-sub { font-size: 12px; color: var(--text-secondary); overflow-wrap: anywhere; }
.cr-chip { margin-top: 6px; font-size: 11px; font-weight: 700; letter-spacing: .03em; color: var(--text-primary); background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 999px; padding: 3px 10px; }
.cr-avatar { width: 48px; height: 48px; border-radius: 50%; background: var(--accent-primary); color: #fff; display: flex; align-items: center; justify-content: center; font-weight: 700; }

.cr-empty { color: var(--text-secondary); font-size: 14px; padding: 8px 0; }
.cr-note { color: var(--text-secondary); font-size: 13px; background: var(--input-bg); border: 1px dashed var(--border-color); border-radius: 10px; padding: 12px 14px; }
.cr-note code { color: var(--accent-primary); font-size: 12px; }
.cr-error-note { display: flex; flex-direction: column; align-items: flex-start; gap: 10px; color: #e74c3c; border-color: rgba(231, 76, 60, 0.4); }
.cr-retry { background: transparent; border: 1px solid var(--border-color); color: var(--text-primary); padding: 7px 14px; border-radius: 8px; font-size: 12px; font-weight: 600; cursor: pointer; }
.cr-retry:hover { border-color: var(--accent-primary); color: var(--accent-primary); }
.cr-error { color: #e74c3c; font-size: 13px; margin: 2px 0 0; }
.cr-ok { color: #2ecc71; font-size: 13px; margin: 2px 0 0; }
.cr-hint { font-size: 12px; color: var(--text-secondary); margin: 4px 0 0; }

.cr-overlay { position: fixed; inset: 0; background: rgba(0,0,0,0.6); backdrop-filter: blur(4px); display: flex; align-items: center; justify-content: center; z-index: 130; padding: 16px; }
.cr-modal { background: var(--bg-card); border: 1px solid var(--border-color); border-radius: 16px; width: 460px; max-width: 100%; max-height: 90vh; overflow-y: auto; display: flex; flex-direction: column; }
.cr-modal-head { display: flex; justify-content: space-between; align-items: center; padding: 18px 20px; border-bottom: 1px solid var(--border-color); }
.cr-modal-head h3 { margin: 0; font-size: 16px; color: var(--text-primary); }
.cr-x { background: transparent; border: none; color: var(--text-secondary); cursor: pointer; display: flex; }
.cr-x:hover { color: var(--text-primary); }
.cr-modal-body { padding: 18px 20px; display: flex; flex-direction: column; gap: 12px; }
.cr-field { display: flex; flex-direction: column; gap: 4px; font-size: 12px; color: var(--text-secondary); }
.cr-field input { height: 38px; padding: 0 12px; background: var(--input-bg); border: 1px solid var(--border-color); border-radius: 8px; color: var(--text-primary); font-size: 13px; outline: none; }
.cr-field input:focus { border-color: var(--accent-primary); }
.cr-modal-foot { display: flex; justify-content: flex-end; gap: 10px; padding: 16px 20px; border-top: 1px solid var(--border-color); }
.cr-btn-cancel { height: 38px; padding: 0 16px; background: transparent; border: 1px solid var(--border-color); border-radius: 8px; color: var(--text-primary); font-weight: 600; cursor: pointer; }
.cr-btn-cancel:hover { background: var(--input-bg); }
.cr-btn-primary { height: 38px; padding: 0 18px; background: var(--accent-primary); border: none; border-radius: 8px; color: #fff; font-weight: 700; cursor: pointer; }
.cr-btn-primary:hover:not(:disabled) { background: var(--accent-primary-hover); }
.cr-btn-primary:disabled { opacity: .6; cursor: default; }
</style>
