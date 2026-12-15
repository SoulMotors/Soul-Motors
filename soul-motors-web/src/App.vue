<template>
  <div class="app-wrapper">
    <router-view
      :isDarkMode="isDarkMode"
      :userEmail="email"
      @toggle-theme="toggleTheme"
      @change-view="changeView"
      @login="onLogin"
    />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { guardarSesionLocal } from './utils/authRol'

const router = useRouter()
const isDarkMode = ref(true)
const email = ref('')

const applyTheme = (dark) => {
  document.documentElement.classList.toggle('dark', dark)
  document.documentElement.classList.toggle('light', !dark)
  document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light')
  document.body.classList.toggle('dark-mode', dark)
  document.body.classList.toggle('light-mode', !dark)
}

const toggleTheme = () => {
  isDarkMode.value = !isDarkMode.value
  applyTheme(isDarkMode.value)
}

onMounted(() => {
  const savedEmail = localStorage.getItem('sm_email')
  if (savedEmail) {
    email.value = savedEmail
    guardarSesionLocal(savedEmail)
  }
  applyTheme(isDarkMode.value)
})

const changeView = (name) => {
  if (name === 'login') {
    localStorage.removeItem('sm_user')
    localStorage.removeItem('sm_role')
    localStorage.removeItem('sm_email')
    localStorage.removeItem('sm_token')
    email.value = ''
  }
  // Clientes/Credenciales viven como secciones del panel de administrador.
  if (name === 'clientes' || name === 'credenciales') {
    router.push({ path: '/admin', query: { seccion: name } })
    return
  }
  router.push('/' + name)
}

const onLogin = (mail) => {
  email.value = mail
  guardarSesionLocal(mail)
}
</script>

<style>
.app-wrapper {
  min-height: 100vh;
  background-color: var(--bg-canvas);
  color: var(--text-primary);
  transition: background-color 0.3s ease, color 0.3s ease;
}
</style>