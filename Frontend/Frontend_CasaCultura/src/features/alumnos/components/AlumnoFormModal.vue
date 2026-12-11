<script setup>
import { computed, reactive, watch, ref } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import { calculateNextMatricula } from '../../../utils/matriculaGenerator.js'
import { getNextStudentMatricula } from '../../../services/superAdminService.js'
import {
  X,
  User,
  Camera,
  Trash2,
  Sparkles
} from 'lucide-vue-next'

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
  mode: {
    type: String,
    default: '' // 'create' | 'edit' (opcional; editingId tiene prioridad)
  },
  initialData: {
    type: Object,
    default: () => ({})
  },
  photoUrl: {
    type: String,
    default: ''
  },
  alumnos: {
    type: Array,
    default: () => []
  }
})

const emit = defineEmits(['close', 'save', 'open-camera', 'clear-photo'])

const todayDate = new Date().toISOString().slice(0, 10)

const isEditing = computed(() => {
  if (props.editingId !== null && props.editingId !== undefined && props.editingId !== '') {
    return true
  }
  return props.mode === 'edit'
})

const form = reactive({
  nombre: '',
  apellidoPaterno: '',
  apellidoMaterno: '',
  matricula: '',
  fechaNacimiento: '',
  telefono: '',
  direccion: '',
  correo: '',
  fotoUrl: ''
})

const errors = ref({})

function applyCreateDefaults() {
  const init = props.initialData || {}
  Object.assign(form, {
    nombre: init.nombre || '',
    apellidoPaterno: init.apellidoPaterno || '',
    apellidoMaterno: init.apellidoMaterno || '',
    matricula: calculateNextMatricula(props.alumnos),
    fechaNacimiento: init.fechaNacimiento ? String(init.fechaNacimiento).slice(0, 10) : '',
    telefono: init.telefono || '',
    direccion: init.direccion || '',
    correo: init.correo || '',
    fotoUrl: props.photoUrl || init.fotoUrl || ''
  })
}

function applyEditData(val = {}) {
  Object.assign(form, {
    nombre: val.nombre || '',
    apellidoPaterno: val.apellidoPaterno || '',
    apellidoMaterno: val.apellidoMaterno || '',
    matricula: val.matricula || '',
    fechaNacimiento: val.fechaNacimiento ? String(val.fechaNacimiento).slice(0, 10) : '',
    telefono: val.telefono || '',
    direccion: val.direccion || '',
    correo: val.correo || '',
    fotoUrl: props.photoUrl || val.fotoUrl || ''
  })
}

async function syncNextMatriculaFromBackend() {
  if (!props.show || isEditing.value) return
  try {
    const res = await getNextStudentMatricula()
    const serverMatricula = res?.matricula || res?.data?.matricula
    if (props.show && !isEditing.value && typeof serverMatricula === 'string' && serverMatricula.trim()) {
      form.matricula = serverMatricula.trim().toUpperCase()
    }
  } catch {
    // Fallback silencioso al cálculo sincronizado desde props.alumnos
  }
}

function isFormDirty() {
  if (isEditing.value) {
    const init = props.initialData || {}
    return (
      form.nombre !== (init.nombre || '') ||
      form.apellidoPaterno !== (init.apellidoPaterno || '') ||
      form.apellidoMaterno !== (init.apellidoMaterno || '') ||
      form.fechaNacimiento !== (init.fechaNacimiento ? String(init.fechaNacimiento).slice(0, 10) : '') ||
      form.telefono !== (init.telefono || '') ||
      form.direccion !== (init.direccion || '') ||
      form.correo !== (init.correo || '') ||
      Boolean(form.fotoUrl && form.fotoUrl !== (init.fotoUrl || ''))
    )
  }
  return Boolean(
    form.nombre.trim() ||
    form.apellidoPaterno.trim() ||
    form.apellidoMaterno.trim() ||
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

watch(
  () => props.initialData,
  (val) => {
    if (isEditing.value) {
      if (val && Object.keys(val).length > 0) {
        applyEditData(val)
      }
    } else if (val && Object.keys(val).length > 0) {
      const hasAnyFilledField = Object.entries(val).some(
        ([k, v]) => k !== 'matricula' && v !== undefined && v !== null && String(v).trim() !== ''
      )
      if (!hasAnyFilledField) {
        applyCreateDefaults()
      } else {
        // Actualización parcial (por ejemplo, captura de fotografía) sin perder los campos capturados
        for (const [k, v] of Object.entries(val)) {
          if (k === 'matricula') continue
          if (v !== undefined && v !== null && v !== '') {
            form[k] = v
          }
        }
        form.matricula = calculateNextMatricula(props.alumnos)
      }
    } else {
      applyCreateDefaults()
    }
    errors.value = {}
  },
  { immediate: true, deep: true }
)

watch(
  () => props.show,
  (val) => {
    if (val) {
      errors.value = {}
      if (isEditing.value) {
        applyEditData(props.initialData || {})
      } else {
        applyCreateDefaults()
        syncNextMatriculaFromBackend()
      }
    }
  }
)

watch(
  () => [props.alumnos, props.alumnos.length],
  ([list]) => {
    if (props.show && !isEditing.value) {
      form.matricula = calculateNextMatricula(list)
    }
  }
)

watch(
  () => props.photoUrl,
  (url) => {
    if (url) {
      form.fotoUrl = url
    }
  }
)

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

  if (!isEditing.value && (!form.matricula || !form.matricula.trim())) {
    form.matricula = calculateNextMatricula(props.alumnos)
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

function handleSubmit() {
  if (!validate()) return
  emit('save', {
    ...form,
    nombre: form.nombre.trim(),
    apellidoPaterno: form.apellidoPaterno.trim(),
    apellidoMaterno: form.apellidoMaterno?.trim() || null,
    matricula: form.matricula.trim(),
    fechaNacimiento: form.fechaNacimiento || null,
    telefono: form.telefono ? form.telefono.replace(/[\s-]/g, '') : null,
    correo: form.correo?.trim() || null,
    direccion: form.direccion?.trim() || null,
    fotoUrl: form.fotoUrl?.trim() || null
  })
}

function handleRemovePhoto() {
  form.fotoUrl = ''
  emit('clear-photo')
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
        <h3>{{ isEditing ? 'Editar Alumno' : 'Nuevo Alumno' }}</h3>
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
            <!-- Columna Izquierda: Fotografía Oficial del Alumno -->
            <div class="student-photo-section">
              <div class="photo-avatar-box">
                <img
                  v-if="form.fotoUrl"
                  :src="form.fotoUrl"
                  alt="Foto del alumno"
                  class="photo-preview-img"
                />
                <div v-else class="photo-placeholder">
                  <User :size="32" />
                  <span>Sin foto</span>
                </div>
              </div>

              <div class="photo-info-box">
                <div class="photo-title">Fotografía Oficial</div>
                <p class="photo-desc">
                  Captura desde cámara o sube la imagen para perfil y credencial QR.
                </p>
                <div class="photo-action-buttons">
                  <button
                    type="button"
                    class="btn-photo-capture"
                    @click="emit('open-camera')"
                  >
                    <Camera :size="15" />
                    Tomar / Subir Foto
                  </button>
                  <button
                    v-if="form.fotoUrl"
                    type="button"
                    class="btn-photo-remove"
                    @click="handleRemovePhoto"
                  >
                    <Trash2 :size="14" />
                    Quitar
                  </button>
                </div>
              </div>
            </div>

            <!-- Columna Derecha: Datos del Alumno en cuadrícula -->
            <div class="modal-split-fields">
              <div class="form-grid-3">
                <div class="field">
                  <label>Nombre(s) *</label>
                  <input
                    :value="form.nombre"
                    type="text"
                    maxlength="80"
                    placeholder="Nombre(s)"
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
                    <label>Matrícula Oficial</label>
                    <span v-if="!isEditing" style="font-size: 11px; color: #4f46e5; font-weight: 600; display: inline-flex; align-items: center; gap: 3px;">
                      <Sparkles :size="12" /> Asignación automática
                    </span>
                    <span v-else style="font-size: 11px; color: #64748b; font-weight: 600;">
                      Clave inmutable
                    </span>
                  </div>
                  <input
                    :value="form.matricula || (!isEditing ? calculateNextMatricula(alumnos) : '')"
                    type="text"
                    disabled
                    readonly
                    maxlength="30"
                    placeholder="ALU-2026-0001"
                    class="input-readonly"
                  />
                  <span class="field-hint">
                    {{ isEditing ? 'La matrícula oficial del alumno es permanente.' : 'Asignación automática en orden ascendente.' }}
                  </span>
                </div>

                <div class="field">
                  <label>Fecha de Nacimiento *</label>
                  <input
                    v-model="form.fechaNacimiento"
                    type="date"
                    :max="todayDate"
                    :class="{ 'has-error': errors.fechaNacimiento }"
                    @change="delete errors.fechaNacimiento"
                  />
                  <span v-if="errors.fechaNacimiento" class="error-text">{{ errors.fechaNacimiento }}</span>
                </div>
              </div>

              <div class="form-grid-2">
                <div class="field">
                  <label>Correo Electrónico *</label>
                  <input
                    v-model="form.correo"
                    type="email"
                    maxlength="160"
                    placeholder="correo@ejemplo.com"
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
                    placeholder="10 dígitos numéricos"
                    :class="{ 'has-error': errors.telefono }"
                    @input="filterPhoneInput"
                  />
                  <span v-if="errors.telefono" class="error-text">{{ errors.telefono }}</span>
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
            {{ isSaving ? 'Guardando...' : (isEditing ? 'Actualizar Alumno' : 'Guardar Alumno') }}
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
  font-weight: 600 !important;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace !important;
}
</style>
