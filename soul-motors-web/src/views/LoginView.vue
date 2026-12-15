<template>
  <div :class="['login-container', isDarkMode ? 'dark-theme' : 'light-theme']">
    <div class="login-card">
      <div class="login-logo">
        <BrandLogo :isDarkMode="isDarkMode" :height="72" />
      </div>

      <form class="login-form" @submit.prevent="handleLogin">
        <div class="form-group">
          <label>Correo Electrónico o Usuario</label>
          <input
            type="text"
            v-model="email"
            placeholder="ejemplo@soulmotors.com"
            autocomplete="username"
            required
          />
        </div>

        <div class="form-group">
          <label>Contraseña</label>
          <input
            type="password"
            v-model="password"
            placeholder="••••••••"
            autocomplete="current-password"
            required
          />
        </div>

        <p v-if="errorMsg" class="error-text">{{ errorMsg }}</p>

        <button type="submit" :disabled="cargando" class="btn-submit">
          {{ cargando ? 'Ingresando...' : 'Ingresar al Sistema' }}
        </button>
      </form>

      <div class="login-footer">
        <button type="button" class="theme-toggle-btn" @click="toggleTheme">
          <Sun v-if="isDarkMode" :size="16" />
          <Moon v-else :size="16" />
          <span>{{ isDarkMode ? 'Modo Claro' : 'Modo Oscuro' }}</span>
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { Sun, Moon } from 'lucide-vue-next'
import BrandLogo from '../components/BrandLogo.vue'
import api from '../services/api'
import { guardarSesionAuth, obtenerRutaPorRol } from '../utils/authRol'

const router = useRouter()
defineProps({ isDarkMode: Boolean })
const emit = defineEmits(['toggle-theme', 'login'])

const email = ref('')
const password = ref('')
const cargando = ref(false)
const errorMsg = ref('')

const toggleTheme = () => emit('toggle-theme')

const resolverMensajeError = (err) => {
  const status = err?.response?.status
  const msgBackend = err?.response?.data?.message || err?.response?.data?.error

  if (!err?.response) {
    if (err?.code === 'ECONNABORTED') {
      return 'La conexión tardó demasiado (el servidor puede estar iniciando). Intenta de nuevo en unos segundos.'
    }
    return 'No hubo respuesta del servidor. Revisa tu conexión e intenta de nuevo.'
  }
  if (status >= 500) {
    return 'El servidor presentó un inconveniente temporal (error interno). Intenta de nuevo en unos segundos.'
  }
  if (status === 401) {
    return typeof msgBackend === 'string' && msgBackend.trim()
      ? msgBackend.trim()
      : 'No fue posible iniciar sesión. Verifica tu correo/usuario y contraseña.'
  }
  if (typeof msgBackend === 'string' && msgBackend.trim()) {
    return msgBackend.trim()
  }
  return 'No fue posible iniciar sesión. Verifica tus credenciales.'
}

const handleLogin = async () => {
  if (cargando.value) return
  errorMsg.value = ''

  const identificador = email.value.trim()
  if (!identificador || !password.value) {
    errorMsg.value = 'Ingresa tu correo/usuario y contraseña.'
    return
  }

  cargando.value = true
  try {
    const { data } = await api.post('/auth/login', {
      correo: identificador,
      username: identificador,
      password: password.value
    })

    const sesion = guardarSesionAuth(data, identificador)
    emit('login', sesion.correo || identificador)
    await router.push(obtenerRutaPorRol(sesion.rol))
  } catch (err) {
    errorMsg.value = resolverMensajeError(err)
  } finally {
    cargando.value = false
  }
}
</script>

<style scoped>
.login-container {
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 100vh;
  background-color: var(--bg-main, #1E1F22);
  color: var(--text-primary, #F2F2F2);
  font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif;
  transition: background-color 0.3s ease;
}

.login-container.dark-theme {
  background-color: #1E1F22;
  --bg-card: #2B2D30;
  --border-color: #3C3F41;
  --text-primary: #F2F2F2;
  --text-secondary: #9DA5B4;
  --input-bg: #232428;
}

.login-container.light-theme {
  background-color: #F4F6F8;
  --bg-card: #FFFFFF;
  --border-color: #D1D5DB;
  --text-primary: #1F2937;
  --text-secondary: #6B7280;
  --input-bg: #F9FAFB;
}

.login-card {
  background-color: var(--bg-card, #2B2D30);
  border: 1px solid var(--border-color, #3C3F41);
  padding: 40px;
  border-radius: 20px;
  width: 100%;
  max-width: 420px;
  display: flex;
  flex-direction: column;
  align-items: center;
  box-shadow: 0 10px 30px rgba(0, 0, 0, 0.15);
  transition: background-color 0.3s ease, border-color 0.3s ease;
}

.login-logo {
  margin-bottom: 24px;
  display: flex;
  justify-content: center;
}

.login-form {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.form-group {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.form-group label {
  font-size: 13px;
  color: var(--text-secondary, #9DA5B4);
  font-weight: 500;
}

.form-group input {
  background-color: var(--input-bg, #232428);
  border: 1px solid var(--border-color, #3C3F41);
  color: var(--text-primary, #F2F2F2);
  padding: 12px 16px;
  border-radius: 12px;
  font-size: 14px;
  outline: none;
  transition: border-color 0.2s, background-color 0.3s ease, color 0.3s ease;
}

.form-group input::placeholder {
  color: var(--text-secondary, #9DA5B4);
  opacity: 0.7;
}

.form-group input:focus {
  border-color: #E67E22;
}

/* El autofill de Chrome/Edge pinta fondo claro; lo forzamos al color del tema activo. */
.login-container.dark-theme .form-group input:-webkit-autofill,
.login-container.dark-theme .form-group input:-webkit-autofill:hover,
.login-container.dark-theme .form-group input:-webkit-autofill:focus {
  -webkit-box-shadow: 0 0 0 1000px #232428 inset;
  -webkit-text-fill-color: #F2F2F2;
  caret-color: #F2F2F2;
  transition: background-color 5000s ease-in-out 0s;
}

.login-container.light-theme .form-group input:-webkit-autofill,
.login-container.light-theme .form-group input:-webkit-autofill:hover,
.login-container.light-theme .form-group input:-webkit-autofill:focus {
  -webkit-box-shadow: 0 0 0 1000px #FFFFFF inset;
  -webkit-text-fill-color: #1E293B;
  caret-color: #1E293B;
  transition: background-color 5000s ease-in-out 0s;
}

.error-text {
  margin: 0;
  color: #ef4444;
  font-size: 13px;
}

.btn-submit {
  background-color: #E67E22;
  color: #FFFFFF;
  border: none;
  padding: 12px;
  border-radius: 12px;
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
  margin-top: 6px;
  transition: background-color 0.2s;
}

.btn-submit:hover:not(:disabled) {
  background-color: #D35400;
}

.btn-submit:disabled {
  opacity: 0.65;
  cursor: not-allowed;
}

.login-footer {
  margin-top: 24px;
  display: flex;
  justify-content: center;
}

.theme-toggle-btn {
  background-color: rgba(230, 126, 34, 0.1);
  color: #E67E22;
  border: 1px solid #E67E22;
  padding: 8px 16px;
  border-radius: 12px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 8px;
  transition: background-color 0.2s;
}

.theme-toggle-btn:hover {
  background-color: rgba(230, 126, 34, 0.2);
}
</style>
