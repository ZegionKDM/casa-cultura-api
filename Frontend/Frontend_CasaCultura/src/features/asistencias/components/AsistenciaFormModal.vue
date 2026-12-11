<script setup>
import { reactive, ref, computed, watch } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import {
  X,
  Search,
  Check,
  AlertCircle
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
  inscripciones: {
    type: Array,
    default: () => []
  },
  alumnos: {
    type: Array,
    default: () => []
  },
  grupos: {
    type: Array,
    default: () => []
  },
  horarios: {
    type: Array,
    default: () => []
  }
})

const emit = defineEmits(['close', 'save'])

function isFormDirty() {
  return Boolean(selectedEnrollment.value)
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => emit('close')
)

const searchStudent = ref('')
const selectedEnrollment = ref(null)

const form = reactive({
  inscripcionId: '',
  horarioId: '',
  fecha: new Date().toISOString().slice(0, 10),
  estado: 'PRESENTE'
})

const errors = ref({})

watch(
  () => props.show,
  (val) => {
    if (val) {
      selectedEnrollment.value = null
      searchStudent.value = ''
      form.inscripcionId = ''
      form.horarioId = ''
      form.fecha = new Date().toISOString().slice(0, 10)
      form.estado = 'PRESENTE'
      errors.value = {}
    }
  }
)

const filteredEnrollments = computed(() => {
  const q = searchStudent.value.trim().toLowerCase()
  const list = props.inscripciones.filter(i => i.estado === 'ACTIVA' || !i.estado)
  const mapped = list.map(i => {
    const al = props.alumnos.find(a => a.id === i.alumnoId)
    const per = al?.persona
    const alumnoEstado = al?.estado || i.alumnoEstado || 'ACTIVO'
    const isAlumnoInactive = ['INACTIVO', 'BAJA'].includes(alumnoEstado)
    return {
      ...i,
      fotoUrl: al?.fotoUrl || i.fotoUrl || '',
      alumno: i.alumno || (al ? `${al.nombre} ${al.apellidoPaterno} ${al.apellidoMaterno || ''}`.trim() : 'Alumno'),
      matricula: i.matricula || al?.matricula || '',
      alumnoEstado,
      isAlumnoInactive,
      _searchStr: `${al?.nombre || ''} ${al?.apellidoPaterno || ''} ${al?.apellidoMaterno || ''} ${per?.nombre || ''} ${i.alumno || ''} ${i.matricula || al?.matricula || ''} ${i.grupo || ''} ${(al?.telefono || per?.telefono || '').replace(/\D/g, '')} ${al?.correo || per?.correo || ''}`.toLowerCase()
    }
  })
  if (!q) return mapped.slice(0, 10)
  return mapped.filter(i => i._searchStr.includes(q)).slice(0, 20)
})

const availableSchedules = computed(() => {
  if (!selectedEnrollment.value) return []
  const gId = selectedEnrollment.value.grupoId
  if (!gId) return []
  return (props.horarios || []).filter(h => Number(h.grupoId) === Number(gId))
})

const dayNamesEs = {
  MONDAY: 'Lunes',
  TUESDAY: 'Martes',
  WEDNESDAY: 'Miércoles',
  THURSDAY: 'Jueves',
  FRIDAY: 'Viernes',
  SATURDAY: 'Sábado',
  SUNDAY: 'Domingo'
}

const isSelectedStudentInactive = computed(() => Boolean(selectedEnrollment.value?.isAlumnoInactive))

function selectEnrollment(item) {
  selectedEnrollment.value = item
  form.inscripcionId = item.id
  const matchingSchedules = (props.horarios || []).filter(h => Number(h.grupoId) === Number(item.grupoId))
  form.horarioId = matchingSchedules.length > 0 ? matchingSchedules[0].id : ''
  if (item.isAlumnoInactive) {
    errors.value = {
      ...errors.value,
      inscripcionId: `Asistencia bloqueada: el alumno ${item.alumno} se encuentra dado de baja (${item.alumnoEstado}).`
    }
  } else if (errors.value.inscripcionId) {
    delete errors.value.inscripcionId
  }
}

function clearEnrollment() {
  selectedEnrollment.value = null
  form.inscripcionId = ''
  form.horarioId = ''
  searchStudent.value = ''
  if (errors.value.inscripcionId) delete errors.value.inscripcionId
}

function validate() {
  errors.value = {}
  if (!form.inscripcionId) {
    errors.value.inscripcionId = 'Debes buscar y seleccionar un alumno inscrito de la lista.'
  } else if (selectedEnrollment.value?.isAlumnoInactive) {
    errors.value.inscripcionId = `Asistencia bloqueada: el alumno ${selectedEnrollment.value.alumno} se encuentra dado de baja (${selectedEnrollment.value.alumnoEstado}).`
  }
  if (availableSchedules.value.length > 0 && !form.horarioId) {
    errors.value.horarioId = 'Debes seleccionar un horario del grupo.'
  }
  if (!form.fecha) errors.value.fecha = 'La fecha es obligatoria.'
  return Object.keys(errors.value).length === 0
}

function handleSubmit() {
  if (!validate()) return
  emit('save', {
    inscripcionId: Number(form.inscripcionId),
    horarioId: form.horarioId ? Number(form.horarioId) : null,
    fecha: form.fecha,
    estado: form.estado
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
    <div class="modal-card">
      <div class="modal-header">
        <h3>Registrar Asistencia Manual</h3>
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
          <div class="field">
            <label>Alumno y Taller Inscrito *</label>

            <!-- Selected Student Preview Card -->
            <div
              v-if="selectedEnrollment"
              class="selected-person-card"
              :class="{ 'is-inactive-card': selectedEnrollment.isAlumnoInactive }"
            >
              <div class="person-avatar">
                <img
                  v-if="selectedEnrollment.fotoUrl"
                  :src="selectedEnrollment.fotoUrl"
                  alt="Foto del alumno"
                  class="avatar-img-table"
                />
                <span v-else>{{ selectedEnrollment.alumno ? selectedEnrollment.alumno.charAt(0).toUpperCase() : 'A' }}</span>
              </div>
              <div class="person-details">
                <div class="name-row">
                  <strong>{{ selectedEnrollment.alumno }}</strong>
                  <span v-if="selectedEnrollment.matricula" class="tag-badge tag-student">{{ selectedEnrollment.matricula }}</span>
                  <span v-if="selectedEnrollment.isAlumnoInactive" class="inactive-status-pill">INACTIVO / BAJA</span>
                </div>
                <span>{{ selectedEnrollment.grupo }}</span>
              </div>
              <button
                type="button"
                class="clear-person-btn"
                @click="clearEnrollment"
              >
                <X :size="14" /> Cambiar Alumno
              </button>
            </div>

            <!-- Searchable Student Picker -->
            <div
              v-else
              class="searchable-picker-container"
            >
              <div class="picker-search-bar">
                <div class="picker-search-input">
                  <Search :size="15" />
                  <input
                    v-model="searchStudent"
                    type="text"
                    placeholder="Buscar por nombre, matrícula o taller cultural..."
                  />
                  <button
                    v-if="searchStudent"
                    type="button"
                    class="input-clear"
                    @click="searchStudent = ''"
                  >
                    <X :size="13" />
                  </button>
                </div>
              </div>

              <div class="picker-results-list">
                <div
                  v-for="item in filteredEnrollments"
                  :key="item.id"
                  class="picker-item"
                  :class="{ 'picker-item-inactive': item.isAlumnoInactive }"
                  @click="selectEnrollment(item)"
                >
                  <div class="person-avatar small">
                    <img
                      v-if="item.fotoUrl"
                      :src="item.fotoUrl"
                      alt="Foto"
                      class="avatar-img-table"
                    />
                    <span v-else>{{ item.alumno ? item.alumno.charAt(0).toUpperCase() : 'A' }}</span>
                  </div>
                  <div class="picker-item-info">
                    <div class="name-row">
                      <strong>{{ item.alumno }}</strong>
                      <span v-if="item.matricula" class="tag-badge tag-student">{{ item.matricula }}</span>
                      <span v-if="item.isAlumnoInactive" class="inactive-status-pill">INACTIVO / BAJA</span>
                    </div>
                    <small>{{ item.grupo }}</small>
                  </div>
                  <Check :size="16" class="picker-select-icon" />
                </div>

                <div
                  v-if="filteredEnrollments.length === 0"
                  class="picker-no-results"
                >
                  <span>No se encontraron inscripciones que coincidan con la búsqueda.</span>
                </div>
              </div>
            </div>

            <div v-if="isSelectedStudentInactive" class="blocked-student-banner">
              <AlertCircle :size="16" />
              <span>
                <strong>Asistencia bloqueada:</strong> el alumno {{ selectedEnrollment.alumno }} se encuentra dado de baja (INACTIVO). Reactívalo en el módulo de Alumnos para permitir su registro.
              </span>
            </div>

            <span v-else-if="errors.inscripcionId" class="error-text">{{ errors.inscripcionId }}</span>
          </div>

          <div v-if="availableSchedules.length > 0" class="field">
            <label>Horario / Sesión del Grupo *</label>
            <select v-model="form.horarioId" :class="{ 'has-error': errors.horarioId }">
              <option value="" disabled>Selecciona un horario</option>
              <option v-for="h in availableSchedules" :key="h.id" :value="h.id">
                {{ dayNamesEs[h.dia] || h.dia }} · {{ (h.horaInicio || '').slice(0, 5) }} - {{ (h.horaFin || '').slice(0, 5) }}
              </option>
            </select>
            <span v-if="errors.horarioId" class="error-text">{{ errors.horarioId }}</span>
          </div>

          <div class="form-grid-2">
            <div class="field">
              <label>Fecha de la Clase *</label>
              <input
                v-model="form.fecha"
                type="date"
                :class="{ 'has-error': errors.fecha }"
              />
              <span v-if="errors.fecha" class="error-text">{{ errors.fecha }}</span>
            </div>
            <div class="field">
              <label>Estado de Asistencia *</label>
              <select v-model="form.estado">
                <option value="PRESENTE">PRESENTE</option>
                <option value="RETARDO">RETARDO</option>
                <option value="FALTA">FALTA</option>
                <option value="JUSTIFICADA">JUSTIFICADA</option>
              </select>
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
            :disabled="isSaving || isSelectedStudentInactive"
          >
            {{ isSaving ? 'Guardando...' : 'Guardar Asistencia' }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>

<style scoped>
.inactive-status-pill {
  display: inline-flex;
  align-items: center;
  padding: 2px 7px;
  border-radius: 999px;
  font-size: 10px;
  font-weight: 800;
  background: #fee2e2;
  color: #b91c1c;
  border: 1px solid #fca5a5;
  letter-spacing: 0.03em;
}

.selected-person-card.is-inactive-card {
  border-color: #fca5a5;
  background: #fef2f2;
}

.picker-item-inactive {
  background: #fff5f5;
}

.blocked-student-banner {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin-top: 8px;
  padding: 10px 12px;
  border-radius: 8px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #991b1b;
  font-size: 12.5px;
  line-height: 1.4;
}

.blocked-student-banner svg {
  flex-shrink: 0;
  margin-top: 2px;
  color: #dc2626;
}
</style>
