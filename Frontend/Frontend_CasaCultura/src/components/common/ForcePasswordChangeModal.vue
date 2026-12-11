<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { AlertCircle, CheckCircle2, Eye, EyeOff, KeyRound, Lock, LogOut, ShieldCheck } from 'lucide-vue-next'
import { changePassword } from '../../services/authService'
import { clearStoredSession, getStoredToken } from '../../services/apiService'
import { isTokenValid, userMustChangePassword } from '../../utils/jwt'

const route = useRoute()
const router = useRouter()

const currentPassword = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const showCurrent = ref(false)
const showNew = ref(false)
const showConfirm = ref(false)
const isLoading = ref(false)
const errorMessage = ref('')
const activeUser = ref(null)

function readPendingUser() {
  if (route.path === '/' || route.path === '/login' || route.path === '/asistencia/escaner-qr') {
    return null
  }
  const token = getStoredToken()
  if (!token || !isTokenValid(token)) return null
  const raw = localStorage.getItem('casa-cultura-user') || sessionStorage.getItem('casa-cultura-user')
  if (!raw) return null
  try {
    const parsed = JSON.parse(raw)
    return userMustChangePassword(parsed) ? parsed : null
  } catch {
    return null
  }
}

watch(() => route.fullPath, () => {
  activeUser.value = readPendingUser()
}, { immediate: true })

const isVisible = computed(() => Boolean(activeUser.value))
const hasMinLength = computed(() => newPassword.value.length >= 8)
const isDifferent = computed(() => Boolean(newPassword.value && currentPassword.value && newPassword.value !== currentPassword.value))
const passwordsMatch = computed(() => Boolean(newPassword.value && newPassword.value === confirmPassword.value))
const canSubmit = computed(() => Boolean(currentPassword.value && hasMinLength.value && isDifferent.value && passwordsMatch.value && !isLoading.value))

async function handleSubmit() {
  errorMessage.value = ''
  if (!canSubmit.value) return
  const token = getStoredToken()
  if (!token || !isTokenValid(token)) {
    handleLogout()
    return
  }
  isLoading.value = true
  try {
    await changePassword(token, currentPassword.value, newPassword.value)
    const updatedUser = {
      ...activeUser.value,
      mustChangePassword: false,
      debeCambiarPassword: false,
    }
    const storage = localStorage.getItem('casa-cultura-token') ? localStorage : sessionStorage
    storage.setItem('casa-cultura-user', JSON.stringify(updatedUser))
    activeUser.value = null
    currentPassword.value = ''
    newPassword.value = ''
    confirmPassword.value = ''
  } catch (err) {
    errorMessage.value = err?.message || 'No fue posible actualizar la contraseña.'
  } finally {
    isLoading.value = false
  }
}

function handleLogout() {
  clearStoredSession()
  activeUser.value = null
  router.replace('/login')
}
</script>

<template>
  <div v-if="isVisible" class="force-pwd-overlay" role="dialog" aria-modal="true" aria-labelledby="force-pwd-title">
    <div class="force-pwd-card">
      <div class="force-pwd-header">
        <div class="force-pwd-icon">
          <ShieldCheck :size="22" />
        </div>
        <div>
          <h2 id="force-pwd-title">Cambio Obligatorio de Contraseña</h2>
          <p>Por seguridad, debes establecer una contraseña personal antes de continuar.</p>
        </div>
      </div>

      <form class="force-pwd-form" @submit.prevent="handleSubmit" novalidate>
        <div class="force-pwd-field">
          <label for="modal-current-pwd">Contraseña actual</label>
          <div class="force-pwd-input-wrap">
            <Lock :size="16" class="field-icon" />
            <input
              id="modal-current-pwd"
              v-model="currentPassword"
              :type="showCurrent ? 'text' : 'password'"
              autocomplete="current-password"
              placeholder="Ingresa tu contraseña actual"
            />
            <button type="button" class="toggle-btn" @click="showCurrent = !showCurrent">
              <EyeOff v-if="showCurrent" :size="15" />
              <Eye v-else :size="15" />
            </button>
          </div>
        </div>

        <div class="force-pwd-field">
          <label for="modal-new-pwd">Nueva contraseña</label>
          <div class="force-pwd-input-wrap">
            <KeyRound :size="16" class="field-icon" />
            <input
              id="modal-new-pwd"
              v-model="newPassword"
              :type="showNew ? 'text' : 'password'"
              autocomplete="new-password"
              placeholder="Mínimo 8 caracteres"
            />
            <button type="button" class="toggle-btn" @click="showNew = !showNew">
              <EyeOff v-if="showNew" :size="15" />
              <Eye v-else :size="15" />
            </button>
          </div>
        </div>

        <div class="force-pwd-field">
          <label for="modal-confirm-pwd">Confirmar nueva contraseña</label>
          <div class="force-pwd-input-wrap">
            <Lock :size="16" class="field-icon" />
            <input
              id="modal-confirm-pwd"
              v-model="confirmPassword"
              :type="showConfirm ? 'text' : 'password'"
              autocomplete="new-password"
              placeholder="Repite tu nueva contraseña"
            />
            <button type="button" class="toggle-btn" @click="showConfirm = !showConfirm">
              <EyeOff v-if="showConfirm" :size="15" />
              <Eye v-else :size="15" />
            </button>
          </div>
        </div>

        <div class="force-pwd-checks">
          <span :class="{ ok: hasMinLength }"><CheckCircle2 :size="13" /> Al menos 8 caracteres</span>
          <span :class="{ ok: isDifferent }"><CheckCircle2 :size="13" /> Diferente a la actual</span>
          <span :class="{ ok: passwordsMatch }"><CheckCircle2 :size="13" /> Contraseñas coinciden</span>
        </div>

        <p v-if="errorMessage" class="force-pwd-error" role="alert">
          <AlertCircle :size="15" /> {{ errorMessage }}
        </p>

        <div class="force-pwd-actions">
          <button type="submit" class="btn-save" :disabled="!canSubmit">
            {{ isLoading ? 'Actualizando...' : 'Guardar nueva contraseña' }}
          </button>
          <button type="button" class="btn-logout" @click="handleLogout">
            <LogOut :size="14" /> Cerrar sesión
          </button>
        </div>
      </form>
    </div>
  </div>
</template>

<style scoped>
.force-pwd-overlay {
  position: fixed;
  inset: 0;
  z-index: 9999;
  background: rgba(15, 23, 42, 0.72);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
}
.force-pwd-card {
  width: 100%;
  max-width: 440px;
  background: #ffffff;
  border-radius: 16px;
  padding: 24px;
  box-shadow: 0 20px 50px rgba(15, 23, 42, 0.3);
  color: #0f172a;
}
.force-pwd-header {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 18px;
}
.force-pwd-icon {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  background: #eef2ff;
  color: #3730a3;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.force-pwd-header h2 {
  margin: 0 0 4px;
  font-size: 1.08rem;
  font-weight: 700;
}
.force-pwd-header p {
  margin: 0;
  font-size: 0.85rem;
  color: #475569;
}
.force-pwd-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.force-pwd-field label {
  display: block;
  font-size: 0.82rem;
  font-weight: 600;
  margin-bottom: 6px;
  color: #334155;
}
.force-pwd-input-wrap {
  position: relative;
  display: flex;
  align-items: center;
}
.force-pwd-input-wrap .field-icon {
  position: absolute;
  left: 12px;
  color: #64748b;
}
.force-pwd-input-wrap input {
  width: 100%;
  padding: 10px 38px 10px 36px;
  border: 1px solid #cbd5e1;
  border-radius: 10px;
  font-size: 0.9rem;
}
.force-pwd-input-wrap .toggle-btn {
  position: absolute;
  right: 10px;
  background: transparent;
  border: none;
  color: #64748b;
  cursor: pointer;
}
.force-pwd-checks {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 0.8rem;
  color: #64748b;
}
.force-pwd-checks span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.force-pwd-checks span.ok {
  color: #15803d;
  font-weight: 600;
}
.force-pwd-error {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-radius: 10px;
  background: #fef2f2;
  color: #b91c1c;
  font-size: 0.84rem;
  margin: 0;
}
.force-pwd-actions {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 4px;
}
.btn-save {
  width: 100%;
  padding: 11px 16px;
  border: none;
  border-radius: 10px;
  background: #30467c;
  color: #ffffff;
  font-weight: 600;
  cursor: pointer;
}
.btn-save:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
.btn-logout {
  width: 100%;
  padding: 9px 14px;
  border: 1px solid #cbd5e1;
  border-radius: 10px;
  background: #ffffff;
  color: #475569;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  cursor: pointer;
}
</style>
