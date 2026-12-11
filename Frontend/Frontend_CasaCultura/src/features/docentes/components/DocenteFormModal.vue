<script setup>
import { computed, reactive, watch, ref } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import { calculateNextDocenteCodigo } from '../../../utils/matriculaGenerator.js'
import { getNextTeacherCode } from '../../../services/superAdminService.js'
import { uploadTeacherPhoto } from '../../../services/archivoService.js'
import { convertToWebP } from '../../../utils/imageCompressor.js'
import { extractMediaUrl, resolveMediaUrl } from '../../../utils/mediaUrl.js'
import {
  X,
  User,
  Camera,
  Upload,
  Trash2,
  Sparkles
} from 'lucide-vue-next'
import { useEspecialidades, formatSpecialty } from '../composables/useEspecialidades.js'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  isSaving: {
    type: Boolean,
    default: false
  },
  editingId: {
    type: [Number, String, null],
    default: null
  },
  initialData: {
    type: Object,
    default: () => ({})
  },
  photoUrl: {
    type: [String, Object],
    default: ''
  },
  docentes: {
    type: Array,
    default: () => []
  }
})

const emit = defineEmits(['close', 'save', 'open-camera', 'clear-photo', 'photo-uploaded'])

const { especialidadesList } = useEspecialidades()
const todayDate = new Date().toISOString().slice(0, 10)
const directFileInputRef = ref(null)
const isUploadingPhoto = ref(false)
const photoUploadError = ref('')
const photoLoadError = ref(false)

const form = reactive({
  codigo: '',
  nombre: '',
  apellidoPaterno: '',
  apellidoMaterno: '',
  especialidad: '',
  fechaNacimiento: '',
  telefono: '',
  direccion: '',
  correo: '',
  fotoUrl: ''
})

const resolvedPhotoSrc = computed(() => resolveMediaUrl(form.fotoUrl))

const errors = ref({})

function isFormDirty() {
  if (props.editingId) {
    const init = props.initialData || {}
    return (
      form.nombre !== (init.nombre || '') ||
      form.apellidoPaterno !== (init.apellidoPaterno || '') ||
      form.apellidoMaterno !== (init.apellidoMaterno || '') ||
      form.especialidad !== (init.especialidad || '') ||
      form.fechaNacimiento !== (init.fechaNacimiento || '') ||
      form.telefono !== (init.telefono || '') ||
      form.direccion !== (init.direccion || '') ||
      form.correo !== (init.correo || '') ||
      Boolean(form.fotoUrl && form.fotoUrl !== extractMediaUrl(init.fotoUrl))
    )
  }
  return Boolean(
    form.nombre.trim() ||
    form.apellidoPaterno.trim() ||
    form.apellidoMaterno.trim() ||
    form.especialidad ||
    form.fechaNacimiento ||
    form.telefono.trim() ||
    form.direccion.trim() ||
    form.correo.trim() ||
    form.fotoUrl
  )
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => emit('close')
)

async function syncNextTeacherCode() {
  if (!props.show || props.editingId) return
  try {
    const res = await getNextTeacherCode()
    const serverCode = res?.codigo || res?.data?.codigo
    if (props.show && !props.editingId && typeof serverCode === 'string' && serverCode.trim()) {
      form.codigo = serverCode.trim().toUpperCase()
    }
  } catch {
    // Respaldo silencioso con cálculo local basado en props.docentes
  }
}

function initializeForm() {
  const val = props.initialData || {}
  photoLoadError.value = false
  photoUploadError.value = ''
  const resolvedInitialPhoto = extractMediaUrl(props.photoUrl) || extractMediaUrl(val.fotoUrl)
  if (props.editingId) {
    Object.assign(form, {
      codigo: val.codigo || `DOC-${String(props.editingId).padStart(3, '0')}`,
      nombre: val.nombre || '',
      apellidoPaterno: val.apellidoPaterno || '',
      apellidoMaterno: val.apellidoMaterno || '',
      especialidad: val.especialidad || '',
      fechaNacimiento: val.fechaNacimiento || '',
      telefono: val.telefono || '',
      direccion: val.direccion || '',
      correo: val.correo || '',
      fotoUrl: resolvedInitialPhoto
    })
  } else {
    const nextCode = calculateNextDocenteCodigo(props.docentes)
    Object.assign(form, {
      codigo: nextCode,
      nombre: val.nombre || '',
      apellidoPaterno: val.apellidoPaterno || '',
      apellidoMaterno: val.apellidoMaterno || '',
      especialidad: val.especialidad || '',
      fechaNacimiento: val.fechaNacimiento || '',
      telefono: val.telefono || '',
      direccion: val.direccion || '',
      correo: val.correo || '',
      fotoUrl: resolvedInitialPhoto
    })
    syncNextTeacherCode()
  }
  errors.value = {}
}

watch(
  () => props.show,
  (val) => {
    if (val) {
      initializeForm()
    }
  },
  { immediate: true }
)

watch(
  () => [props.editingId, props.initialData],
  () => {
    if (props.show) {
      initializeForm()
    }
  },
  { deep: true }
)

watch(
  () => [props.docentes, props.docentes.length],
  ([list]) => {
    if (props.show && !props.editingId) {
      form.codigo = calculateNextDocenteCodigo(list)
      syncNextTeacherCode()
    }
  }
)

watch(
  () => props.photoUrl,
  (url) => {
    const normalized = extractMediaUrl(url)
    if (normalized) {
      form.fotoUrl = normalized
      photoLoadError.value = false
      photoUploadError.value = ''
    }
  }
)

function triggerDirectPhotoUpload() {
  directFileInputRef.value?.click()
}

async function onDirectPhotoSelected(event) {
  const file = event.target.files?.[0]
  if (!file) return

  if (!file.type.startsWith('image/')) {
    photoUploadError.value = 'Selecciona un archivo de imagen válido (JPG, PNG o WEBP).'
    event.target.value = ''
    return
  }

  isUploadingPhoto.value = true
  photoUploadError.value = ''
  try {
    const compressed = await convertToWebP(file, {
      targetSize: 600,
      quality: 0.85,
      fileName: 'foto_docente'
    })
    const result = await uploadTeacherPhoto(compressed.file)
    const uploadedUrl = extractMediaUrl(result)
    if (!uploadedUrl) {
      throw new Error('El servidor no devolvió una URL válida para la imagen.')
    }
    form.fotoUrl = uploadedUrl
    photoLoadError.value = false
    emit('photo-uploaded', uploadedUrl)
  } catch (err) {
    photoUploadError.value = err?.message || 'No fue posible subir la imagen desde tu equipo.'
  } finally {
    isUploadingPhoto.value = false
    event.target.value = ''
  }
}

function filterNameInput(event, key) {
  const clean = event.target.value.replace(/[^a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\s.'-]/g, '')
  form[key] = clean
  if (errors.value[key]) delete errors.value[key]
}

function filterPhoneInput(event) {
  const clean = event.target.value.replace(/\D/g, '').slice(0, 10)
  form.telefono = clean
  if (errors.value.telefono) delete errors.value.telefono
}

function validateName(val) {
  if (!val || !val.trim()) return 'Este campo es obligatorio.'
  if (val.trim().length < 2) return 'Debe tener al menos 2 caracteres.'
  if (val.trim().length > 80) return 'No puede exceder los 80 caracteres.'
  if (!/^[a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\s.'-]+$/.test(val.trim())) return 'Solo se permiten letras y espacios.'
  return null
}

function validateEmail(val) {
  if (!val || !val.trim()) return 'El correo es obligatorio.'
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(val.trim())) return 'Ingresa un correo electrónico válido.'
  if (val.trim().length > 160) return 'El correo no puede exceder 160 caracteres.'
  return null
}

function validatePhone(val) {
  if (!val || !val.trim()) return 'El teléfono es obligatorio.'
  const clean = val.replace(/[\s-]/g, '')
  if (!/^\d{10}$/.test(clean)) return 'El teléfono debe contener exactamente 10 dígitos numéricos.'
  return null
}

function validate() {
  errors.value = {}

  const nErr = validateName(form.nombre)
  if (nErr) errors.value.nombre = nErr

  const apErr = validateName(form.apellidoPaterno)
  if (apErr) errors.value.apellidoPaterno = apErr

  if (form.apellidoMaterno?.trim()) {
    const amErr = validateName(form.apellidoMaterno)
    if (amErr) errors.value.apellidoMaterno = amErr
  }

  if (!form.especialidad || !form.especialidad.trim()) {
    errors.value.especialidad = 'La especialidad cultural es obligatoria.'
  }

  const emErr = validateEmail(form.correo)
  if (emErr) errors.value.correo = emErr

  const phErr = validatePhone(form.telefono)
  if (phErr) errors.value.telefono = phErr

  if (!form.fechaNacimiento) {
    errors.value.fechaNacimiento = 'La fecha de nacimiento es obligatoria.'
  } else {
    const d = new Date(form.fechaNacimiento)
    if (d > new Date()) errors.value.fechaNacimiento = 'La fecha de nacimiento no puede ser futura.'
  }

  if (!form.direccion || !form.direccion.trim()) {
    errors.value.direccion = 'La dirección es obligatoria.'
  } else if (form.direccion.trim().length < 5) {
    errors.value.direccion = 'Ingresa una dirección válida (mínimo 5 caracteres).'
  }

  return Object.keys(errors.value).length === 0
}

function handleRemovePhoto() {
  form.fotoUrl = ''
  photoLoadError.value = false
  photoUploadError.value = ''
  emit('clear-photo')
}

function handleSubmit() {
  if (!validate()) return
  emit('save', {
    ...form,
    codigo: form.codigo ? form.codigo.trim().toUpperCase() : null,
    nombre: form.nombre.trim(),
    apellidoPaterno: form.apellidoPaterno.trim(),
    apellidoMaterno: form.apellidoMaterno?.trim() || null,
    especialidad: formatSpecialty(form.especialidad.trim()),
    fechaNacimiento: form.fechaNacimiento || null,
    telefono: form.telefono ? form.telefono.replace(/[\s-]/g, '') : null,
    correo: form.correo?.trim() || null,
    direccion: form.direccion?.trim() || null,
    fotoUrl: extractMediaUrl(form.fotoUrl) || null
  })
}
</script>

<template>
  <div
    v-if="show"
    class="modal-backdrop"
    @mousedown="handleBackdropMouseDown"
    @mouseup="handleBackdropMouseUp"
  >
    <div class="modal-card modal-card-wide">
      <div class="modal-header">
        <h3>{{ editingId ? 'Editar Docente' : 'Nuevo Docente' }}</h3>
        <button
          class="modal-close"
          type="button"
          @click="handleCloseAttempt"
        >
          <X :size="20" />
        </button>
      </div>

      <form @submit.prevent="handleSubmit">
        <div class="modal-body">
          <div class="modal-split-layout">
            <!-- Columna Izquierda: Fotografía Oficial del Docente -->
            <div class="student-photo-section">
              <div class="photo-avatar-box">
                <img
                  v-if="resolvedPhotoSrc && !photoLoadError"
                  :src="resolvedPhotoSrc"
                  alt="Foto del docente"
                  class="photo-preview-img"
                  @load="photoLoadError = false"
                  @error="photoLoadError = true"
                />
                <div v-else class="photo-placeholder">
                  <User :size="32" />
                  <span>{{ photoLoadError ? 'Imagen no disponible' : 'Sin foto' }}</span>
                </div>
              </div>

              <div class="photo-info-box">
                <div class="photo-title">Fotografía Oficial</div>
                <p class="photo-desc">
                  Usa la cámara del equipo o sube una imagen directa para el perfil institucional.
                </p>
                <input
                  ref="directFileInputRef"
                  type="file"
                  accept="image/*"
                  style="display: none"
                  @change="onDirectPhotoSelected"
                />
                <div class="photo-action-buttons">
                  <button
                    type="button"
                    class="btn-photo-capture"
                    :disabled="isUploadingPhoto"
                    @click="emit('open-camera')"
                  >
                    <Camera :size="15" />
                    Usar cámara
                  </button>
                  <button
                    type="button"
                    class="btn-photo-upload"
                    :disabled="isUploadingPhoto"
                    @click="triggerDirectPhotoUpload"
                  >
                    <Upload :size="15" />
                    {{ isUploadingPhoto ? 'Subiendo...' : 'Subir imagen' }}
                  </button>
                  <button
                    v-if="form.fotoUrl"
                    type="button"
                    class="btn-photo-remove"
                    :disabled="isUploadingPhoto"
                    @click="handleRemovePhoto"
                  >
                    <Trash2 :size="14" />
                    Quitar
                  </button>
                </div>
                <span v-if="photoUploadError" class="error-text" style="margin-top: 6px; display: block;">
                  {{ photoUploadError }}
                </span>
              </div>
            </div>

            <!-- Columna Derecha: Campos del Docente en cuadrícula responsiva -->
            <div class="modal-split-fields">
              <div class="form-grid-3">
                <div class="field">
                  <label>Nombre(s) *</label>
                  <input
                    :value="form.nombre"
                    type="text"
                    maxlength="80"
                    placeholder="Nombre de pila"
                    :class="{ 'has-error': errors.nombre }"
                    @input="filterNameInput($event, 'nombre')"
                  />
                  <span v-if="errors.nombre" class="error-text">{{ errors.nombre }}</span>
                </div>
                <div class="field">
                  <label>Apellido Paterno *</label>
                  <input
                    :value="form.apellidoPaterno"
                    type="text"
                    maxlength="80"
                    placeholder="Primer apellido"
                    :class="{ 'has-error': errors.apellidoPaterno }"
                    @input="filterNameInput($event, 'apellidoPaterno')"
                  />
                  <span v-if="errors.apellidoPaterno" class="error-text">{{ errors.apellidoPaterno }}</span>
                </div>
                <div class="field">
                  <label>Apellido Materno</label>
                  <input
                    :value="form.apellidoMaterno"
                    type="text"
                    maxlength="80"
                    placeholder="Segundo apellido (opcional)"
                    :class="{ 'has-error': errors.apellidoMaterno }"
                    @input="filterNameInput($event, 'apellidoMaterno')"
                  />
                </div>
              </div>

              <div class="form-grid-2">
                <div class="field">
                  <div style="display: flex; justify-content: space-between; align-items: center; gap: 6px; flex-wrap: wrap;">
                    <label>Identificación Docente</label>
                    <span v-if="!editingId" style="font-size: 11px; color: #4f46e5; font-weight: 600; display: inline-flex; align-items: center; gap: 3px;">
                      <Sparkles :size="12" /> Asignación automática
                    </span>
                    <span v-else style="font-size: 11px; color: #64748b; font-weight: 600;">
                      Clave inmutable
                    </span>
                  </div>
                  <input
                    type="text"
                    disabled
                    readonly
                    :value="editingId ? (form.codigo || ('DOC-' + String(editingId).padStart(3, '0'))) : (form.codigo || calculateNextDocenteCodigo(docentes))"
                    class="input-readonly"
                  />
                  <span class="field-hint">
                    {{ editingId ? 'La clave del docente es permanente y no puede ser modificada.' : 'Clave consecutiva libre sincronizada automáticamente con el padrón docente.' }}
                  </span>
                </div>

                <div class="field">
                  <label>Especialidad Cultural *</label>
                  <select
                    v-model="form.especialidad"
                    :class="{ 'has-error': errors.especialidad }"
                    @change="delete errors.especialidad"
                  >
                    <option value="" disabled>-- Seleccionar Especialidad Cultural --</option>
                    <option
                      v-if="form.especialidad && !especialidadesList.includes(form.especialidad)"
                      :value="form.especialidad"
                    >
                      {{ form.especialidad }}
                    </option>
                    <option
                      v-for="esp in especialidadesList"
                      :key="esp"
                      :value="esp"
                    >
                      {{ esp }}
                    </option>
                  </select>
                  <span v-if="errors.especialidad" class="error-text">{{ errors.especialidad }}</span>
                </div>
              </div>

              <div class="form-grid-3">
                <div class="field">
                  <label>Correo Electrónico *</label>
                  <input
                    v-model="form.correo"
                    type="email"
                    maxlength="160"
                    placeholder="docente@ejemplo.com"
                    :class="{ 'has-error': errors.correo }"
                    @input="delete errors.correo"
                  />
                  <span v-if="errors.correo" class="error-text">{{ errors.correo }}</span>
                </div>
                <div class="field">
                  <label>Teléfono (10 dígitos) *</label>
                  <input
                    :value="form.telefono"
                    type="tel"
                    maxlength="10"
                    placeholder="9531234567"
                    :class="{ 'has-error': errors.telefono }"
                    @input="filterPhoneInput"
                  />
                  <span v-if="errors.telefono" class="error-text">{{ errors.telefono }}</span>
                </div>
                <div class="field">
                  <label>Fecha de Nacimiento *</label>
                  <input
                    v-model="form.fechaNacimiento"
                    type="date"
                    :max="todayDate"
                    min="1920-01-01"
                    :class="{ 'has-error': errors.fechaNacimiento }"
                    @change="delete errors.fechaNacimiento"
                  />
                  <span v-if="errors.fechaNacimiento" class="error-text">{{ errors.fechaNacimiento }}</span>
                </div>
              </div>

              <div class="field" style="margin-bottom: 0;">
                <label>Dirección *</label>
                <input
                  v-model="form.direccion"
                  type="text"
                  maxlength="255"
                  placeholder="Calle, Número, Colonia, Municipio"
                  :class="{ 'has-error': errors.direccion }"
                  @input="delete errors.direccion"
                />
                <span v-if="errors.direccion" class="error-text">{{ errors.direccion }}</span>
              </div>
            </div>
          </div>
        </div>

        <div class="modal-footer">
          <button
            type="button"
            class="btn-cancel"
            @click="handleCloseAttempt"
          >
            Cancelar
          </button>
          <button
            type="submit"
            class="btn-primary"
            :disabled="isSaving"
          >
            {{ isSaving ? 'Guardando...' : (editingId ? 'Actualizar Docente' : 'Guardar Docente') }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>

<style scoped>
.input-readonly {
  background-color: #f8fafc !important;
  color: #475569 !important;
  cursor: not-allowed !important;
  border-color: #cbd5e1 !important;
  font-weight: 600;
  font-family: monospace;
}

.field-hint {
  display: block;
  font-size: 11px;
  color: #64748b;
  margin-top: 4px;
}
</style>
