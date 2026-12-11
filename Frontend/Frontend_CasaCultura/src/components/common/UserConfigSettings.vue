<script setup>
import { ref } from 'vue'
import {
  Settings,
  KeyRound,
  Eye,
  EyeOff,
  Save,
  CheckCircle2,
  AlertTriangle,
  Loader2,
  Palette,
  Check
} from 'lucide-vue-next'
import { useTheme } from '../../composables/useTheme.js'
import { changeUserPassword } from '../../services/apiService.js'
import PwaInstallButton from './PwaInstallButton.vue'

defineProps({
  roleTitle: {
    type: String,
    default: 'Configuración de Cuenta'
  },
  roleSubtitle: {
    type: String,
    default: 'Personalización de apariencia visual y seguridad de acceso a la plataforma'
  }
})

// --- THEME CUSTOMIZATION ---
const { themes, currentTheme, applyTheme } = useTheme()
const toastMessage = ref('')
const toastType = ref('success')
let toastTimer = null

function showNotification(msg, type = 'success') {
  if (toastTimer) clearTimeout(toastTimer)
  toastMessage.value = msg
  toastType.value = type
  toastTimer = setTimeout(() => {
    toastMessage.value = ''
  }, 4000)
}

function selectTheme(themeId) {
  applyTheme(themeId)
  const found = themes.find(t => t.id === themeId)
  showNotification(`Tema visual cambiado a: ${found ? found.name : themeId}`, 'success')
}

// --- PASSWORD CHANGE FORM ---
const passwordForm = ref({
  passwordActual: '',
  passwordNueva: '',
  passwordConfirmar: ''
})

const showPasswordActual = ref(false)
const showPasswordNueva = ref(false)
const showPasswordConfirmar = ref(false)
const isSavingPassword = ref(false)
const passwordErrorMessage = ref('')
const passwordSuccessMessage = ref('')

async function handleChangePassword() {
  passwordErrorMessage.value = ''
  passwordSuccessMessage.value = ''

  if (!passwordForm.value.passwordActual) {
    passwordErrorMessage.value = 'Debes ingresar tu contraseña original o actual.'
    return
  }
  if (!passwordForm.value.passwordNueva || passwordForm.value.passwordNueva.length < 8) {
    passwordErrorMessage.value = 'La nueva contraseña debe tener al menos 8 caracteres.'
    return
  }
  if (passwordForm.value.passwordNueva !== passwordForm.value.passwordConfirmar) {
    passwordErrorMessage.value = 'La nueva contraseña y su confirmación no coinciden.'
    return
  }
  if (passwordForm.value.passwordActual === passwordForm.value.passwordNueva) {
    passwordErrorMessage.value = 'La nueva contraseña debe ser diferente a la contraseña actual.'
    return
  }

  isSavingPassword.value = true
  try {
    await changeUserPassword(passwordForm.value.passwordActual, passwordForm.value.passwordNueva)
    passwordSuccessMessage.value = '¡Contraseña actualizada con éxito! Utiliza tu nueva clave en tu próximo inicio de sesión.'
    showNotification('Contraseña actualizada correctamente.', 'success')
    passwordForm.value = {
      passwordActual: '',
      passwordNueva: '',
      passwordConfirmar: ''
    }
  } catch (err) {
    const msg = err.message || 'Error al cambiar la contraseña'
    if (msg.toLowerCase().includes('actual') || msg.toLowerCase().includes('incorrecta')) {
      passwordErrorMessage.value = 'La contraseña original / actual ingresada es incorrecta.'
    } else {
      passwordErrorMessage.value = msg
    }
    showNotification(passwordErrorMessage.value, 'error')
  } finally {
    isSavingPassword.value = false
  }
}
</script>

<template>
  <div class="user-config-container">
    <!-- Header de la sección -->
    <div class="config-page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <Settings :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>{{ roleTitle }}</h1>
          <p>{{ roleSubtitle }}</p>
        </div>
      </div>
    </div>

    <!-- Notification Toast Flotante -->
    <transition name="toast-fade">
      <div v-if="toastMessage" class="config-toast-badge" :class="toastType">
        <CheckCircle2 v-if="toastType === 'success'" :size="16" />
        <AlertTriangle v-else :size="16" />
        <span>{{ toastMessage }}</span>
      </div>
    </transition>

    <!-- Layout Grid: 1. Seguridad/Contraseña  2. Personalización de Temas -->
    <div class="config-layout-grid">
      <!-- PANEL: CAMBIO DE CONTRASEÑA -->
      <section class="config-card">
        <div class="card-head">
          <div class="head-left">
            <div class="icon-circle security-icon">
              <KeyRound :size="22" />
            </div>
            <div>
              <h2>Cambio de Contraseña</h2>
              <p>Actualiza la clave de acceso a tu cuenta personal</p>
            </div>
          </div>
        </div>

        <form class="password-form" @submit.prevent="handleChangePassword">
          <!-- Alerta de éxito -->
          <div v-if="passwordSuccessMessage" class="alert-box success-alert">
            <CheckCircle2 :size="18" />
            <span>{{ passwordSuccessMessage }}</span>
          </div>

          <!-- Alerta de error -->
          <div v-if="passwordErrorMessage" class="alert-box danger-alert">
            <AlertTriangle :size="18" />
            <span>{{ passwordErrorMessage }}</span>
          </div>

          <!-- Contraseña actual -->
          <div class="form-group">
            <label for="usr-pwd-actual">Contraseña actual / anterior:</label>
            <div class="input-password-wrapper">
              <input
                id="usr-pwd-actual"
                v-model="passwordForm.passwordActual"
                :type="showPasswordActual ? 'text' : 'password'"
                placeholder="Ingresa tu contraseña actual"
                required
                autocomplete="current-password"
                class="form-control"
              />
              <button
                type="button"
                class="toggle-eye-btn"
                tabindex="-1"
                aria-label="Mostrar u ocultar contraseña"
                @click="showPasswordActual = !showPasswordActual"
              >
                <EyeOff v-if="showPasswordActual" :size="18" />
                <Eye v-else :size="18" />
              </button>
            </div>
          </div>

          <!-- Nueva contraseña -->
          <div class="form-group">
            <label for="usr-pwd-nueva">Nueva contraseña (mínimo 8 caracteres):</label>
            <div class="input-password-wrapper">
              <input
                id="usr-pwd-nueva"
                v-model="passwordForm.passwordNueva"
                :type="showPasswordNueva ? 'text' : 'password'"
                placeholder="Escribe la nueva contraseña"
                required
                minlength="8"
                autocomplete="new-password"
                class="form-control"
              />
              <button
                type="button"
                class="toggle-eye-btn"
                tabindex="-1"
                aria-label="Mostrar u ocultar contraseña"
                @click="showPasswordNueva = !showPasswordNueva"
              >
                <EyeOff v-if="showPasswordNueva" :size="18" />
                <Eye v-else :size="18" />
              </button>
            </div>
            <small class="hint-text">Utiliza una combinación segura de letras, números o caracteres especiales.</small>
          </div>

          <!-- Confirmar nueva contraseña -->
          <div class="form-group">
            <label for="usr-pwd-confirmar">Confirmar nueva contraseña:</label>
            <div class="input-password-wrapper">
              <input
                id="usr-pwd-confirmar"
                v-model="passwordForm.passwordConfirmar"
                :type="showPasswordConfirmar ? 'text' : 'password'"
                placeholder="Vuelve a escribir la nueva contraseña"
                required
                autocomplete="new-password"
                class="form-control"
                :class="{
                  'input-match': passwordForm.passwordNueva && passwordForm.passwordConfirmar && passwordForm.passwordNueva === passwordForm.passwordConfirmar,
                  'input-mismatch': passwordForm.passwordConfirmar && passwordForm.passwordNueva !== passwordForm.passwordConfirmar
                }"
              />
              <button
                type="button"
                class="toggle-eye-btn"
                tabindex="-1"
                aria-label="Mostrar u ocultar contraseña"
                @click="showPasswordConfirmar = !showPasswordConfirmar"
              >
                <EyeOff v-if="showPasswordConfirmar" :size="18" />
                <Eye v-else :size="18" />
              </button>
            </div>

            <!-- Indicador en vivo de coincidencia -->
            <div v-if="passwordForm.passwordConfirmar" class="match-indicator">
              <span v-if="passwordForm.passwordNueva === passwordForm.passwordConfirmar" class="text-success">
                <CheckCircle2 :size="14" /> Las contraseñas coinciden correctamente
              </span>
              <span v-else class="text-danger">
                <AlertTriangle :size="14" /> Las contraseñas no coinciden
              </span>
            </div>
          </div>

          <!-- Botón de guardar contraseña -->
          <div class="form-actions-bar">
            <button
              type="submit"
              class="primary-btn-action"
              :disabled="isSavingPassword || !passwordForm.passwordActual || !passwordForm.passwordNueva || passwordForm.passwordNueva !== passwordForm.passwordConfirmar"
            >
              <Loader2 v-if="isSavingPassword" :size="17" class="spin" />
              <Save v-else :size="17" />
              <span>{{ isSavingPassword ? 'Actualizando...' : 'Actualizar Contraseña' }}</span>
            </button>
          </div>
        </form>
      </section>

      <!-- PANEL: PERSONALIZACIÓN Y APARIENCIA VISUAL -->
      <section class="config-card theme-section">
        <div class="card-head">
          <div class="head-left">
            <div class="icon-circle theme-icon">
              <Palette :size="22" />
            </div>
            <div>
              <h2>Personalización de Tema y Color</h2>
              <p>Elige tu estilo visual preferido (independiente a tu usuario)</p>
            </div>
          </div>
        </div>

        <div class="themes-grid">
          <div
            v-for="t in themes"
            :key="t.id"
            class="theme-card"
            :class="{ active: currentTheme === t.id }"
            role="button"
            tabindex="0"
            @click="selectTheme(t.id)"
            @keydown.enter="selectTheme(t.id)"
          >
            <div class="theme-preview-box" :style="{ background: t.bgPreview }">
              <div class="preview-sidebar" :style="{ background: t.sidebarBg }"></div>
              <div class="preview-content">
                <div class="preview-header" :style="{ background: t.headerBg }">
                  <span class="preview-dot" :style="{ background: t.primaryColor }"></span>
                </div>
                <div class="preview-body">
                  <div class="preview-bar" :style="{ background: t.primaryColor }"></div>
                  <div class="preview-line"></div>
                  <div class="preview-line short"></div>
                </div>
              </div>
            </div>

            <div class="theme-card-info">
              <div class="theme-card-title-row">
                <strong>{{ t.name }}</strong>
                <span v-if="currentTheme === t.id" class="active-pill">
                  <Check :size="12" /> Activo
                </span>
              </div>
              <p>{{ t.subtitle }}</p>
            </div>
          </div>
        </div>
      </section>
    </div>

    <!-- Instalación discreta de PWA (solo visible si el navegador la soporta y aún no está instalada) -->
    <PwaInstallButton variant="card" />
  </div>
</template>

<style scoped>
.user-config-container {
  display: flex;
  flex-direction: column;
  gap: 20px;
  width: 100%;
}

/* Encabezado estándar (.config-page-title, .title-with-icon, .title-icon, h1, p) heredado de main.css y themes.css */

/* Toast flotante */
.config-toast-badge {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 10px 18px;
  border-radius: 12px;
  font-size: 13px;
  font-weight: 600;
  width: fit-content;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.08);
}

.config-toast-badge.success {
  background: #dcfce7;
  color: #15803d;
  border: 1px solid #86efac;
}

.config-toast-badge.error {
  background: #fee2e2;
  color: #b91c1c;
  border: 1px solid #fca5a5;
}

.toast-fade-enter-active,
.toast-fade-leave-active {
  transition: all 0.25s ease;
}

.toast-fade-enter-from,
.toast-fade-leave-to {
  opacity: 0;
  transform: translateY(-8px);
}

/* GRID LAYOUT */
.config-layout-grid {
  display: grid;
  grid-template-columns: 1fr 1.1fr;
  gap: 24px;
  align-items: start;
}

@media (max-width: 1024px) {
  .config-layout-grid {
    grid-template-columns: 1fr;
  }
}

.config-card {
  background: #ffffff;
  border-radius: 16px;
  border: 1px solid #e2e8f0;
  box-shadow: 0 4px 12px rgba(15, 23, 42, 0.04);
  padding: 24px;
  display: flex;
  flex-direction: column;
}

.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-bottom: 18px;
  border-bottom: 1px solid #f1f5f9;
  margin-bottom: 20px;
}

.head-left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.icon-circle {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.icon-circle.security-icon,
.icon-circle.theme-icon {
  background: var(--module-icon-bg, #eef2ff);
  border: 1px solid var(--module-icon-border, #c7d2fe);
  color: var(--module-icon-color, #4051a3);
}

.card-head h2 {
  font-size: var(--card-title-size, 16px);
  font-weight: var(--card-title-weight, 700);
  color: var(--text-primary, #0f172a);
  margin: 0;
}

.card-head p {
  font-size: 13px;
  color: var(--text-secondary, #64748b);
  margin: 2px 0 0 0;
}

/* PASSWORD FORM */
.password-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.form-group {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.form-group label {
  font-size: 13px;
  font-weight: 600;
  color: #334155;
}

.input-password-wrapper {
  position: relative;
  display: flex;
  align-items: center;
}

.form-control {
  width: 100%;
  padding: 10px 14px;
  padding-right: 42px;
  font-size: 14px;
  border-radius: 10px;
  border: 1px solid #cbd5e1;
  background: #f8fafc;
  color: #0f172a;
  transition: all 0.2s ease;
}

.form-control:focus {
  outline: none;
  border-color: #6366f1;
  background: #ffffff;
  box-shadow: 0 0 0 3px rgba(99, 102, 241, 0.15);
}

.toggle-eye-btn {
  position: absolute;
  right: 10px;
  background: none;
  border: none;
  color: #64748b;
  cursor: pointer;
  display: flex;
  align-items: center;
  padding: 4px;
  transition: color 0.15s ease;
}

.toggle-eye-btn:hover {
  color: #1e293b;
}

.hint-text {
  font-size: 11px;
  color: #64748b;
}

.input-match {
  border-color: #10b981 !important;
  background: #f0fdf4 !important;
}

.input-mismatch {
  border-color: #ef4444 !important;
  background: #fef2f2 !important;
}

.match-indicator {
  font-size: 12px;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 6px;
}

.text-success {
  color: #16a34a;
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.text-danger {
  color: #dc2626;
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.alert-box {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 500;
}

.alert-box.success-alert {
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
  color: #065f46;
}

.alert-box.danger-alert {
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #991b1b;
}

.form-actions-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 8px;
}

.primary-btn-action {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 11px 22px;
  background: linear-gradient(135deg, #4f46e5 0%, #3b82f6 100%);
  color: #ffffff;
  border: none;
  border-radius: 10px;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
  box-shadow: 0 4px 12px rgba(79, 70, 229, 0.2);
}

.primary-btn-action:hover:not(:disabled) {
  opacity: 0.95;
  transform: translateY(-1px);
  box-shadow: 0 6px 16px rgba(79, 70, 229, 0.3);
}

.primary-btn-action:disabled {
  opacity: 0.6;
  cursor: not-allowed;
  transform: none;
  box-shadow: none;
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

/* THEMES GRID */
.themes-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
  gap: 16px;
}

.theme-card {
  border: 2px solid #e2e8f0;
  border-radius: 14px;
  overflow: hidden;
  cursor: pointer;
  background: #f8fafc;
  transition: all 0.2s ease;
  display: flex;
  flex-direction: column;
}

.theme-card:hover {
  transform: translateY(-2px);
  border-color: #cbd5e1;
  box-shadow: 0 8px 16px rgba(15, 23, 42, 0.08);
}

.theme-card.active {
  border-color: #4f46e5;
  background: #ffffff;
  box-shadow: 0 0 0 3px rgba(79, 70, 229, 0.15);
}

.theme-preview-box {
  height: 85px;
  display: flex;
  padding: 8px;
  gap: 6px;
  border-bottom: 1px solid #e2e8f0;
}

.preview-sidebar {
  width: 28px;
  height: 100%;
  border-radius: 6px;
  flex-shrink: 0;
}

.preview-content {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.preview-header {
  height: 18px;
  border-radius: 4px;
  display: flex;
  align-items: center;
  padding: 0 6px;
  border: 1px solid rgba(0, 0, 0, 0.05);
}

.preview-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.preview-body {
  flex: 1;
  background: rgba(255, 255, 255, 0.6);
  border-radius: 6px;
  padding: 6px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.preview-bar {
  height: 6px;
  width: 60%;
  border-radius: 3px;
}

.preview-line {
  height: 4px;
  background: rgba(100, 116, 139, 0.2);
  border-radius: 2px;
  width: 90%;
}

.preview-line.short {
  width: 45%;
}

.theme-card-info {
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.theme-card-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.theme-card-title-row strong {
  font-size: 14px;
  color: #0f172a;
}

.active-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  background: #dcfce7;
  color: #15803d;
  font-size: 11px;
  font-weight: 700;
  border-radius: 12px;
}

.theme-card-info p {
  margin: 0;
  font-size: 12px;
  color: #64748b;
  line-height: 1.4;
}

/* AUDITORÍA DE ACCESIBILIDAD Y CONTRASTE EN TARJETAS DE TEMA */
:global([data-theme="dark"]) .theme-card {
  background: #1e293b !important;
  border-color: #334155 !important;
}
:global([data-theme="dark"]) .theme-card:hover {
  border-color: #6366f1 !important;
  box-shadow: 0 8px 16px rgba(0, 0, 0, 0.3) !important;
}
:global([data-theme="dark"]) .theme-card.active {
  background: #1e293b !important;
  border-color: #6366f1 !important;
  box-shadow: 0 0 0 3px rgba(99, 102, 241, 0.25) !important;
}
:global([data-theme="dark"]) .theme-card-title-row strong {
  color: #f8fafc !important;
}
:global([data-theme="dark"]) .theme-card-info p {
  color: #94a3b8 !important;
}
:global([data-theme="dark"]) .active-pill {
  background: #064e3b !important;
  color: #6ee7b7 !important;
}

:global([data-theme="salmon"]) .theme-card {
  background: #fff5f7 !important;
  border-color: #fce7eb !important;
}
:global([data-theme="salmon"]) .theme-card:hover {
  border-color: #f9a8d4 !important;
}
:global([data-theme="salmon"]) .theme-card.active {
  background: #ffffff !important;
  border-color: #9e1232 !important;
  box-shadow: 0 0 0 3px rgba(158, 18, 50, 0.18) !important;
}
:global([data-theme="salmon"]) .theme-card-title-row strong {
  color: #800d28 !important;
}
:global([data-theme="salmon"]) .theme-card-info p {
  color: #701a2d !important;
}
:global([data-theme="salmon"]) .active-pill {
  background: #9e1232 !important;
  color: #ffffff !important;
}

:global([data-theme="light"]) .theme-card {
  background: #f8fafc !important;
  border-color: #e2e8f0 !important;
}
:global([data-theme="light"]) .theme-card:hover {
  border-color: #cbd5e1 !important;
}
:global([data-theme="light"]) .theme-card.active {
  background: #ffffff !important;
  border-color: #2563eb !important;
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.18) !important;
}
:global([data-theme="light"]) .theme-card-title-row strong {
  color: #0f172a !important;
}
:global([data-theme="light"]) .theme-card-info p {
  color: #475569 !important;
}
:global([data-theme="light"]) .active-pill {
  background: #dbeafe !important;
  color: #1e40af !important;
}

</style>
