<script setup>
import { ref, watch } from 'vue'
import { UserCheck, X } from 'lucide-vue-next'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  isSaving: {
    type: Boolean,
    default: false
  },
  errorMessage: {
    type: String,
    default: ''
  },
  defaultUsername: {
    type: String,
    default: ''
  },
  targetName: {
    type: String,
    default: ''
  },
  targetCode: {
    type: String,
    default: ''
  }
})

const emit = defineEmits(['close', 'confirm'])

const password = ref('Docente123!')
const localError = ref('')

watch(() => props.show, (newVal) => {
  if (newVal) {
    password.value = 'Docente123!'
    localError.value = ''
  }
})

function handleSubmit() {
  const val = password.value.trim()
  if (!val) {
    localError.value = 'La contraseña inicial es obligatoria'
    return
  }
  if (val.length < 8) {
    localError.value = 'La contraseña debe contener al menos 8 caracteres'
    return
  }
  localError.value = ''
  emit('confirm', {
    nombreUsuario: (props.defaultUsername || '').trim(),
    password: val
  })
}
</script>

<template>
  <div v-if="show" class="modal-backdrop" @click.self="emit('close')">
    <div class="modal-card">
      <div class="modal-header">
        <div class="header-title">
          <UserCheck :size="20" class="header-icon" />
          <h3>Crear Acceso de Docente</h3>
        </div>
        <button
          class="close-btn"
          type="button"
          aria-label="Cerrar modal"
          @click="emit('close')"
        >
          <X :size="18" />
        </button>
      </div>

      <form @submit.prevent="handleSubmit">
        <div class="modal-body">
          <p class="modal-help-text">
            Genera las credenciales de acceso para
            <strong v-if="targetName">{{ targetName }}</strong>
            <span v-else>el docente</span>
            <span v-if="targetCode"> (<strong style="color: #4f46e5;">{{ targetCode }}</strong>)</span>
            en el portal de profesores con rol <strong>DOCENTE</strong>.
          </p>

          <div class="field">
            <label>Nombre de Usuario Predefinido</label>
            <div class="readonly-badge-box">
              <span class="user-matricula-text">{{ defaultUsername }}</span>
              <span class="badge-role-tag">{{ targetCode || 'Docente Oficial' }}</span>
            </div>
            <span class="field-hint">El sistema asigna automáticamente este identificador como nombre de usuario.</span>
          </div>

          <div class="field">
            <label for="initial-docente-pass">Contraseña Inicial * (Mínimo 8 caracteres)</label>
            <input
              id="initial-docente-pass"
              v-model="password"
              type="text"
              placeholder="••••••••"
              autocomplete="new-password"
              :class="{ 'has-error': localError || errorMessage }"
            />
            <span v-if="localError || errorMessage" class="error-text">
              {{ localError || errorMessage }}
            </span>
          </div>
        </div>

        <div class="modal-footer">
          <button
            type="button"
            class="cancel-button"
            :disabled="isSaving"
            @click="emit('close')"
          >
            Cancelar
          </button>
          <button
            type="submit"
            class="submit-button"
            :disabled="isSaving"
          >
            {{ isSaving ? 'Creando acceso...' : 'Crear Acceso' }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>

<style scoped>
.modal-backdrop {
  position: fixed;
  inset: 0;
  background-color: rgba(15, 23, 42, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1200;
  padding: 20px;
  overscroll-behavior: contain;
}

.modal-card {
  width: 100%;
  max-width: 480px;
  background: white;
  border-radius: 16px;
  box-shadow: 0 25px 50px -12px rgba(0, 0, 0, 0.25);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  animation: modalEnter 0.2s cubic-bezier(0.16, 1, 0.3, 1);
}

@keyframes modalEnter {
  from {
    opacity: 0;
    transform: scale(0.95);
  }
  to {
    opacity: 1;
    transform: scale(1);
  }
}

.modal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 20px 24px;
  border-bottom: 1px solid #f1f5f9;
}

.header-title {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-icon {
  color: #4051a3;
}

.header-title h3 {
  margin: 0;
  font-size: 17px;
  font-weight: 700;
  color: #1e293b;
}

.close-btn {
  background: none;
  border: none;
  color: #94a3b8;
  cursor: pointer;
  padding: 6px;
  border-radius: 6px;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.close-btn:hover {
  background: #f1f5f9;
  color: #475569;
}

.modal-body {
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.modal-help-text {
  margin: 0;
  font-size: 13.5px;
  color: #475569;
  line-height: 1.5;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.field label {
  font-size: 13px;
  font-weight: 600;
  color: #334155;
}

.readonly-badge-box {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px 14px;
}

.user-matricula-text {
  font-family: monospace;
  font-size: 14px;
  font-weight: 700;
  color: #0f172a;
}

.badge-role-tag {
  font-size: 11px;
  font-weight: 700;
  background: #eef2ff;
  color: #4051a3;
  padding: 2px 8px;
  border-radius: 12px;
  text-transform: uppercase;
}

.field-hint {
  font-size: 12px;
  color: #64748b;
  margin-top: 2px;
}

.field input {
  padding: 10px 12px;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  font-size: 14px;
  outline: none;
  transition: border-color 0.2s, box-shadow 0.2s;
}

.field input:focus {
  border-color: #4051a3;
  box-shadow: 0 0 0 3px rgba(64, 81, 163, 0.15);
}

.field input.has-error {
  border-color: #ef4444;
}

.error-text {
  font-size: 12px;
  color: #ef4444;
  margin-top: 2px;
}

.modal-footer {
  padding: 16px 24px;
  background: #f8fafc;
  border-top: 1px solid #f1f5f9;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
}

.cancel-button {
  padding: 9px 18px;
  background: white;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  font-size: 13.5px;
  font-weight: 600;
  color: #475569;
  cursor: pointer;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.cancel-button:hover:not(:disabled) {
  background: #f1f5f9;
}

.submit-button {
  padding: 9px 20px;
  background: #4051a3;
  border: none;
  border-radius: 8px;
  font-size: 13.5px;
  font-weight: 600;
  color: white;
  cursor: pointer;
  transition: background 0.2s;
}

.submit-button:hover:not(:disabled) {
  background: #334182;
}

.submit-button:disabled,
.cancel-button:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}
</style>
