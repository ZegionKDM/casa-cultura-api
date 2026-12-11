import './assets/main.css'
import './assets/styles/themes.css'

import { createApp } from 'vue'
import { createPinia } from 'pinia'

import App from './App.vue'
import router from './router'
import { useTheme } from './composables/useTheme'
import { initPwaListeners } from './composables/usePwa'

// Inicializar tema visual guardado (Predeterminado, Claro, Oscuro o Salmón)
useTheme().initTheme()

// Capturar eventos PWA (beforeinstallprompt, appinstalled, online/offline) desde el arranque
initPwaListeners()

const app = createApp(App)

app.use(createPinia())
app.use(router)

app.mount('#app')
