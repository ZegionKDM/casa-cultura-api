<script setup>
import { computed, ref, watch } from 'vue'
import {
  UserCheck,
  X,
  Camera,
  Upload,
  Trash2,
  User
} from 'lucide-vue-next'
import { uploadStudentPhoto } from '../../../services/archivoService.js'
import { convertToWebP } from '../../../utils/imageCompressor.js'
import { extractMediaUrl, resolveMediaUrl } from '../../../utils/mediaUrl.js'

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
  initialPhotoUrl: {
    type: [String, Object],
    default: ''
  }
})

const emit = defineEmits(['close', 'confirm', 'open-camera', 'photo-uploaded'])

const password = ref('Alumno123!')
const localPhotoUrl = ref('')
const localError = ref('')
const photoLoadError = ref(false)
const isUploadingPhoto = ref(false)
const directFileInputRef = ref(null)
const backdropPointerDown = ref(false)

const resolvedPhotoSrc = computed(() => resolveMediaUrl(localPhotoUrl.value))

function onBackdropMouseDown(event) {
  backdropPointerDown.value = event.target === event.currentTarget
}

function onBackdropMouseUp(event) {
  if (backdropPointerDown.value && event.target === event.currentTarget && !props.isSaving) {
    emit('close')
  }
  backdropPointerDown.value = false
}

watch(() => props.show, (newVal) => {
  if (newVal) {
    password.value = 'Alumno123!'
    localPhotoUrl.value = extractMediaUrl(props.initialPhotoUrl)
    photoLoadError.value = false
    localError.value = ''
  }
})

watch(() => props.initialPhotoUrl, (newVal) => {
  const normalized = extractMediaUrl(newVal)
  if (normalized) {
    localPhotoUrl.value = normalized
    photoLoadError.value = false
  }
})

function triggerDirectPhotoUpload() {
  directFileInputRef.value?.click()
}

async function onDirectPhotoSelected(event) {
  const file = event.target.files?.[0]
  if (!file) return
  if (!file.type.startsWith('image/')) {
    localError.value = 'Selecciona un archivo de imagen válido (JPG, PNG o WEBP).'
    event.target.value = ''
    return
  }

  isUploadingPhoto.value = true
  localError.value = ''
  try {
    const compressed = await convertToWebP(file, {
      targetSize: 600,
      quality: 0.85,
      fileName: 'foto_alumno'
    })
    const result = await uploadStudentPhoto(compressed.file)
    const uploadedUrl = extractMediaUrl(result)
    if (!uploadedUrl) {
      throw new Error('No se recibió una URL válida al subir la fotografía.')
    }
    localPhotoUrl.value = uploadedUrl
    photoLoadError.value = false
    emit('photo-uploaded', uploadedUrl)
  } catch (err) {
    localError.value = err?.message || 'No fue posible subir la fotografía desde el equipo.'
  } finally {
    isUploadingPhoto.value = false
    event.target.value = ''
  }
}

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
    password: val,
    fotoUrl: extractMediaUrl(localPhotoUrl.value) || null
  })
}
</script>

<template>
  <div v-if="show" class="modal-backdrop" @mousedown="onBackdropMouseDown" @mouseup="onBackdropMouseUp">
    <div class="modal-card">
      <div class="modal-header">
        <div class="header-title">
          <UserCheck :size="20" class="header-icon" />
          <h3>Crear Acceso de Alumno</h3>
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
            <span v-else>el alumno</span>
            en el portal de estudiantes con rol <strong>ALUMNO</strong>.
          </p>

          <!-- Predefined Matricula Username (Readonly) -->
          <div class="field">
            <label>Nombre de Usuario Predefinido (Matrícula)</label>
            <div class="readonly-badge-box">
              <span class="user-matricula-text">{{ defaultUsername || 'ALU-2026-0001' }}</span>
              <span class="badge-role-tag">Matrícula Oficial</span>
            </div>
            <span class="field-hint">El sistema asigna la matrícula oficial directamente como usuario de acceso.</span>
          </div>

          <!-- Student Profile Photo (Optional Update) -->
          <div class="field">
            <label>Foto de Perfil del Alumno</label>
            <div class="photo-preview-inline">
              <div class="photo-thumb-sm">
                <img
                  v-if="resolvedPhotoSrc && !photoLoadError"
                  :src="resolvedPhotoSrc"
                  alt="Foto perfil"
                  class="thumb-img"
                  @load="photoLoadError = false"
                  @error="photoLoadError = true"
                />
                <User v-else :size="20" class="thumb-placeholder" />
              </div>
              <div class="photo-actions-inline">
                <input
                  ref="directFileInputRef"
                  type="file"
                  accept="image/*"
                  style="display: none"
                  @change="onDirectPhotoSelected"
                />
                <button
                  type="button"
                  class="btn-change-photo-sm"
                  :disabled="isUploadingPhoto"
                  @click="emit('open-camera')"
                >
                  <Camera :size="13" />
                  <span>Usar cámara</span>
                </button>
                <button
                  type="button"
                  class="btn-change-photo-sm"
                  :disabled="isUploadingPhoto"
                  @click="triggerDirectPhotoUpload"
                >
                  <Upload :size="13" />
                  <span>{{ isUploadingPhoto ? 'Subiendo...' : 'Subir imagen' }}</span>
                </button>
                <button
                  v-if="localPhotoUrl"
                  type="button"
                  class="btn-remove-photo-sm"
                  title="Quitar foto"
                  @click="localPhotoUrl = ''; photoLoadError = false"
                >
                  <Trash2 :size="13" />
                </button>
              </div>
            </div>
          </div>

          <!-- Initial Password -->
          <div class="field">
            <label for="initial-student-pass">Contraseña Inicial * (Mínimo 8 caracteres)</label>
            <input
              id="initial-student-pass"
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
  z-index: 1100;
  padding: 16px;
  overscroll-behavior: contain;
}

.modal-card {
  width: 100%;
  max-width: 440px;
  background: white;
  border-radius: 14px;
  box-shadow: 0 20px 40px rgba(0, 0, 0, 0.2);
  overflow: hidden;
}

.modal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid #f1f5f9;
}

.header-title {
  display: flex;
  align-items: center;
  gap: 10px;
}

.header-icon {
  color: #4f46e5;
}

.header-title h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
  color: #1e293b;
}

.close-btn {
  background: transparent;
  border: none;
  color: #94a3b8;
  cursor: pointer;
  padding: 4px;
  border-radius: 6px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.close-btn:hover {
  background: #f1f5f9;
  color: #475569;
}

.modal-body {
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.modal-help-text {
  margin: 0;
  font-size: 13.5px;
  color: #64748b;
  line-height: 1.5;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.field label {
  font-size: 12.5px;
  font-weight: 600;
  color: #334155;
}

.readonly-badge-box {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
}

.user-matricula-text {
  font-size: 14px;
  font-weight: 700;
  color: #1e293b;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.badge-role-tag {
  font-size: 11px;
  font-weight: 600;
  color: #4338ca;
  background: #eef2ff;
  border: 1px solid #c7d2fe;
  padding: 2px 8px;
  border-radius: 6px;
}

.photo-preview-inline {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 12px;
  background: #fbfbfc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
}

.photo-thumb-sm {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  overflow: hidden;
  background: #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.thumb-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.thumb-placeholder {
  color: #94a3b8;
}

.photo-actions-inline {
  display: flex;
  align-items: center;
  gap: 8px;
}

.btn-change-photo-sm {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 10px;
  background: #eef2ff;
  border: 1px solid #c7d2fe;
  border-radius: 6px;
  color: #4338ca;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.btn-change-photo-sm:hover {
  background: #e0e7ff;
}

.btn-remove-photo-sm {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  border-radius: 6px;
  color: #dc2626;
  cursor: pointer;
}

.btn-remove-photo-sm:hover {
  background: #fee2e2;
}

.field input {
  padding: 10px 12px;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  font-size: 13.5px;
  outline: none;
  background: #ffffff;
  transition: border-color 0.2s, box-shadow 0.2s;
}

.field input:focus {
  border-color: #4f46e5;
  box-shadow: 0 0 0 3px rgba(79, 70, 229, 0.1);
}

.field input.has-error {
  border-color: #ef4444;
}

.field-hint {
  font-size: 11px;
  color: #64748b;
}

.error-text {
  font-size: 11.5px;
  color: #ef4444;
}

.modal-footer {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  padding: 16px 20px;
  background: #f8fafc;
  border-top: 1px solid #f1f5f9;
}

.cancel-button {
  padding: 9px 16px;
  background: white;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  color: #475569;
  cursor: pointer;
}

.cancel-button:hover:not(:disabled) {
  background: #f1f5f9;
}

.submit-button {
  padding: 9px 18px;
  background: #4f46e5;
  border: none;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  color: white;
  cursor: pointer;
}

.submit-button:hover:not(:disabled) {
  background: #4338ca;
}

.submit-button:disabled,
.cancel-button:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}
</style>
