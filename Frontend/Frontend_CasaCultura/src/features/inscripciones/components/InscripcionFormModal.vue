<script setup>
import { reactive, ref, computed, watch } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import {
  X,
  Search,
  Check,
  AlertCircle,
  Users,
  Clock,
  ShieldCheck,
  UserCheck,
  CheckSquare,
  Square,
  BookOpen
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
  alumnos: {
    type: Array,
    default: () => []
  },
  grupos: {
    type: Array,
    default: () => []
  },
  ofertas: {
    type: Array,
    default: () => []
  },
  cursos: {
    type: Array,
    default: () => []
  },
  categorias: {
    type: Array,
    default: () => []
  },
  docentes: {
    type: Array,
    default: () => []
  },
  asignacionesDocentes: {
    type: Array,
    default: () => []
  },
  horarios: {
    type: Array,
    default: () => []
  },
  inscripciones: {
    type: Array,
    default: () => []
  }
})

const emit = defineEmits(['close', 'save'])

const studentSearch = ref('')
const selectedStudents = ref([])

const form = reactive({
  grupoId: ''
})

const errors = ref({})

function isFormDirty() {
  return Boolean(selectedStudents.value.length > 0 || form.grupoId)
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => emit('close')
)

const dayNamesMap = {
  MONDAY: 'Lunes',
  TUESDAY: 'Martes',
  WEDNESDAY: 'Miércoles',
  THURSDAY: 'Jueves',
  FRIDAY: 'Viernes',
  SATURDAY: 'Sábado',
  SUNDAY: 'Domingo',
  LUNES: 'Lunes',
  MARTES: 'Martes',
  MIERCOLES: 'Miércoles',
  JUEVES: 'Jueves',
  VIERNES: 'Viernes',
  SABADO: 'Sábado',
  DOMINGO: 'Domingo'
}

function formatDay(d) {
  return dayNamesMap[d] || d
}

function formatTime(t) {
  if (!t) return ''
  return String(t).substring(0, 5)
}

watch(
  () => props.show,
  (val) => {
    if (val) {
      selectedStudents.value = []
      studentSearch.value = ''
      form.grupoId = props.grupos[0]?.id || ''
      errors.value = {}
    }
  }
)

const filteredStudents = computed(() => {
  const q = studentSearch.value.trim().toLowerCase()
  const all = props.alumnos || []
  if (!q) return all.slice(0, 15)
  return all.filter(a => {
    const fullName = `${a.nombre} ${a.apellidoPaterno || ''} ${a.apellidoMaterno || ''}`.toLowerCase()
    const mat = (a.matricula || '').toLowerCase()
    const tel = (a.telefono || '').replace(/\D/g, '')
    const em = (a.correo || '').toLowerCase()
    return fullName.includes(q) || mat.includes(q) || tel.includes(q) || em.includes(q)
  }).slice(0, 30)
})

// Enriched groups with workshop / course names and categories
const enrichedGrupos = computed(() => {
  return (props.grupos || []).map(g => {
    let tallerNombre = g.nombre || g.nombreCurso || g.curso || ''
    if (!tallerNombre && g.ofertaId) {
      const ofr = (props.ofertas || []).find(o => o.id === g.ofertaId)
      if (ofr) {
        const crs = (props.cursos || []).find(c => c.id === ofr.cursoId)
        if (crs) tallerNombre = crs.nombre
      }
    }
    if (!tallerNombre && g.cursoId) {
      const crs = (props.cursos || []).find(c => c.id === g.cursoId)
      if (crs) tallerNombre = crs.nombre
    }
    const cat = (props.categorias || []).find(c => c.id === g.categoriaId)
    return {
      ...g,
      tallerNombre: tallerNombre || 'Taller Cultural',
      categoriaNombre: cat?.nombre || g.categoria || 'General'
    }
  })
})

const selectedGroupInfo = computed(() => {
  if (!form.grupoId) return null
  const g = enrichedGrupos.value.find(x => x.id === Number(form.grupoId))
  if (!g) return null
  const oferta = props.ofertas.find(o => o.id === g.ofertaId) || {}
  const curso = props.cursos.find(c => c.id === oferta.cursoId) || {}
  const cat = props.categorias.find(c => c.id === g.categoriaId) || {}

  let docenteName = 'Sin docente asignado'
  const asignacion = (props.asignacionesDocentes || []).find(a => a.grupoId === g.id)
  if (asignacion) {
    const d = props.docentes.find(doc => doc.id === asignacion.docenteId)
    if (d) docenteName = `${d.nombre} ${d.apellidoPaterno || ''}`
    else if (asignacion.docente) docenteName = asignacion.docente
  } else if (g.docente) {
    docenteName = g.docente
  }

  const groupSchedules = (props.horarios || []).filter(h => h.grupoId === g.id).map(h => ({
    diaTexto: formatDay(h.dia),
    rangoHorario: `${formatTime(h.horaInicio)} - ${formatTime(h.horaFin)}`
  }))

  const enrolledCount = (props.inscripciones || []).filter(i => i.grupoId === g.id && i.estado !== 'BAJA').length
  return {
    ...g,
    nombreCurso: curso.nombre || g.tallerNombre || g.curso || 'Taller Cultural',
    nombreCategoria: cat.nombre || g.categoriaNombre || 'General',
    docenteName,
    schedules: groupSchedules,
    enrolledCount
  }
})

function isStudentSelected(alumnoId) {
  return selectedStudents.value.some(s => s.id === alumnoId)
}

function toggleStudent(alumno) {
  const index = selectedStudents.value.findIndex(s => s.id === alumno.id)
  if (index >= 0) {
    selectedStudents.value.splice(index, 1)
  } else {
    selectedStudents.value.push(alumno)
    if (errors.value.alumnos) delete errors.value.alumnos
  }
}

function removeStudent(alumnoId) {
  selectedStudents.value = selectedStudents.value.filter(s => s.id !== alumnoId)
}

function selectAllFiltered() {
  filteredStudents.value.forEach(a => {
    if (!isStudentSelected(a.id)) {
      selectedStudents.value.push(a)
    }
  })
  if (errors.value.alumnos) delete errors.value.alumnos
}

function clearAllSelected() {
  selectedStudents.value = []
}

function validate() {
  errors.value = {}
  if (!selectedStudents.value || selectedStudents.value.length === 0) {
    errors.value.alumnos = 'Debes seleccionar al menos un alumno para inscribir en el grupo.'
  }
  if (!form.grupoId) {
    errors.value.grupoId = 'Selecciona el grupo o taller al que se inscribirán.'
  }
  return Object.keys(errors.value).length === 0
}

function handleSubmit() {
  if (!validate()) return
  emit('save', {
    alumnoIds: selectedStudents.value.map(s => Number(s.id)),
    alumnoId: Number(selectedStudents.value[0].id),
    grupoId: Number(form.grupoId)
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
        <div class="modal-title-with-icon">
          <UserCheck :size="22" class="modal-header-icon" />
          <div>
            <h3>Inscripción de Alumnos a Taller Cultural</h3>
            <p class="modal-header-sub">Selecciona uno o varios alumnos e intégralos al grupo correspondiente</p>
          </div>
        </div>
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
          <div class="inscripcion-split-grid">
            <div class="inscripcion-split-col">
          <!-- Target Group / Workshop Selector First so context is crystal clear -->
          <div class="field">
            <label class="field-label-prominent">
              <BookOpen :size="15" />
              Grupo y Tipo de Taller Destino *
            </label>
            <select
              v-model="form.grupoId"
              :class="{ 'has-error': errors.grupoId }"
              @change="delete errors.grupoId"
              class="group-select-large"
            >
              <option value="">-- Selecciona el grupo cultural y taller existente --</option>
              <option
                v-for="g in enrichedGrupos"
                :key="g.id"
                :value="g.id"
              >
                [Taller: {{ g.tallerNombre }}] — {{ g.nombreGrupo }} ({{ g.categoriaNombre }})
              </option>
            </select>
            <span v-if="errors.grupoId" class="error-text">{{ errors.grupoId }}</span>
          </div>

          <!-- Selected Group Preview Card -->
          <div
            v-if="selectedGroupInfo"
            class="enrollment-group-preview"
          >
            <div class="preview-header">
              <div>
                <div class="preview-taller-tag">
                  <BookOpen :size="12" />
                  <strong>TALLER: {{ selectedGroupInfo.nombreCurso.toUpperCase() }}</strong>
                </div>
                <h4 class="preview-title">{{ selectedGroupInfo.nombreGrupo }}</h4>
                <span class="preview-cat">Categoría: <strong>{{ selectedGroupInfo.nombreCategoria }}</strong> &bull; Instructor: <strong>{{ selectedGroupInfo.docenteName }}</strong></span>
              </div>
              <span class="preview-capacity-badge">
                <Users :size="13" /> {{ selectedGroupInfo.enrolledCount }} alumnos actualmente
              </span>
            </div>

            <!-- Schedules Preview -->
            <div class="preview-schedules">
              <span class="sched-label"><Clock :size="13" /> Horarios semanales de clase:</span>
              <div v-if="selectedGroupInfo.schedules.length" class="sched-badges">
                <span
                  v-for="(s, sIdx) in selectedGroupInfo.schedules"
                  :key="sIdx"
                  class="sched-pill"
                >
                  <strong>{{ s.diaTexto }}</strong>: {{ s.rangoHorario }}
                </span>
              </div>
              <span v-else class="text-muted-small">Este grupo no tiene horarios semanales programados aún.</span>
            </div>

            <!-- Collision Warning Notification -->
            <div class="conflict-check-note">
              <ShieldCheck :size="15" />
              <span>Validación automática: El sistema valida automáticamente que ningún alumno seleccionado tenga cruce de horarios con otro taller.</span>
            </div>
          </div>

            </div>
            <div class="inscripcion-split-col">
          <!-- Multi-Student Selection Header & Badge Container -->
          <div class="field">
            <div class="multi-select-header-row">
              <label class="field-label-prominent">
                <Users :size="15" />
                Alumnos a Inscribir *
                <span class="selected-counter-badge" :class="{ 'has-selected': selectedStudents.length > 0 }">
                  {{ selectedStudents.length }} {{ selectedStudents.length === 1 ? 'alumno seleccionado' : 'alumnos seleccionados' }}
                </span>
              </label>

              <div class="selection-actions-quick" v-if="selectedStudents.length > 0">
                <button
                  type="button"
                  class="text-link-danger"
                  @click="clearAllSelected"
                >
                  Vaciar selección
                </button>
              </div>
            </div>

            <!-- Selected Students Chips Area -->
            <div v-if="selectedStudents.length > 0" class="selected-chips-grid">
              <div
                v-for="s in selectedStudents"
                :key="s.id"
                class="student-chip-item"
              >
                <div class="chip-avatar">
                  <img
                    v-if="s.fotoUrl"
                    :src="s.fotoUrl"
                    alt="Foto"
                    class="avatar-img-table"
                  />
                  <span v-else>{{ s.nombre.charAt(0).toUpperCase() }}</span>
                </div>
                <div class="chip-info">
                  <span class="chip-name">{{ s.nombre }} {{ s.apellidoPaterno }}</span>
                  <span class="chip-mat">{{ s.matricula }}</span>
                </div>
                <button
                  type="button"
                  class="chip-remove-btn"
                  title="Quitar alumno de la selección"
                  @click.stop="removeStudent(s.id)"
                >
                  <X :size="13" />
                </button>
              </div>
            </div>

            <!-- Searchable Student Picker -->
            <div class="searchable-picker-container">
              <div class="picker-search-bar">
                <div class="picker-search-input">
                  <Search :size="15" />
                  <input
                    v-model="studentSearch"
                    type="text"
                    placeholder="Buscar alumno por nombre, apellidos, matrícula o teléfono..."
                  />
                  <button
                    v-if="studentSearch"
                    type="button"
                    class="input-clear"
                    @click="studentSearch = ''"
                  >
                    <X :size="13" />
                  </button>
                </div>

                <button
                  v-if="filteredStudents.length > 1"
                  type="button"
                  class="select-all-filtered-btn"
                  @click="selectAllFiltered"
                >
                  <CheckSquare :size="14" />
                  Seleccionar mostrados ({{ filteredStudents.length }})
                </button>
              </div>

              <div class="picker-results-list">
                <div
                  v-for="a in filteredStudents"
                  :key="a.id"
                  class="picker-item multi-picker-item"
                  :class="{ 'is-item-checked': isStudentSelected(a.id) }"
                  @click="toggleStudent(a)"
                >
                  <!-- Checkbox indicator -->
                  <div class="checkbox-indicator">
                    <CheckSquare v-if="isStudentSelected(a.id)" :size="18" class="check-icon-active" />
                    <Square v-else :size="18" class="check-icon-inactive" />
                  </div>

                  <div class="person-avatar small">
                    <img
                      v-if="a.fotoUrl"
                      :src="a.fotoUrl"
                      alt="Foto"
                      class="avatar-img-table"
                    />
                    <span v-else>{{ a.nombre.charAt(0).toUpperCase() }}</span>
                  </div>

                  <div class="picker-item-info">
                    <div class="name-row">
                      <strong>{{ a.nombre }} {{ a.apellidoPaterno }} {{ a.apellidoMaterno || '' }}</strong>
                      <span class="tag-badge tag-student">{{ a.matricula }}</span>
                    </div>
                    <small>
                      {{ a.correo || 'Sin correo registrado' }}
                      <template v-if="a.telefono">&bull; Tel: {{ a.telefono }}</template>
                    </small>
                  </div>

                  <span
                    class="status-selection-tag"
                    :class="{ 'selected': isStudentSelected(a.id) }"
                  >
                    {{ isStudentSelected(a.id) ? 'Seleccionado' : '+ Agregar' }}
                  </span>
                </div>

                <div
                  v-if="filteredStudents.length === 0"
                  class="picker-no-results"
                >
                  <AlertCircle :size="16" /> No se encontraron alumnos con ese criterio de búsqueda.
                </div>
              </div>
            </div>
            <span v-if="errors.alumnos" class="error-text">{{ errors.alumnos }}</span>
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
            :disabled="isSaving || selectedStudents.length === 0"
          >
            {{ isSaving ? 'Inscribiendo...' : (selectedStudents.length > 1 ? `Inscribir ${selectedStudents.length} Alumnos` : (selectedStudents.length === 1 ? 'Inscribir Alumno' : 'Selecciona Alumnos')) }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>

<style scoped>
.inscripcion-split-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.15fr);
  gap: 20px;
  align-items: start;
}

.inscripcion-split-col {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

@media (max-width: 860px) {
  .inscripcion-split-grid {
    grid-template-columns: 1fr;
    gap: 16px;
  }
}

.modal-title-with-icon {
  display: flex;
  align-items: center;
  gap: 12px;
}

.modal-header-icon {
  color: #4051a3;
}

.modal-header-sub {
  margin: 2px 0 0;
  font-size: 12px;
  color: #64748b;
}

.field-label-prominent {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 700;
  font-size: 13.5px;
  color: #1e293b;
  margin-bottom: 8px;
}

.group-select-large {
  font-weight: 600;
  color: #1e293b;
  background-color: #f8fafc;
  border: 1.5px solid #cbd5e1;
  padding: 10px 14px;
  border-radius: 9px;
  font-size: 13.5px;
}

.preview-taller-tag {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: #e0e7ff;
  color: #4338ca;
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 6px;
  margin-bottom: 4px;
}

.multi-select-header-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
}

.selected-counter-badge {
  font-size: 11.5px;
  font-weight: 600;
  background: #e2e8f0;
  color: #64748b;
  padding: 2px 8px;
  border-radius: 12px;
  margin-left: 8px;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.selected-counter-badge.has-selected {
  background: #dbeafe;
  color: #1d4ed8;
}

.text-link-danger {
  background: transparent;
  border: none;
  color: #dc2626;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  text-decoration: underline;
}

.selected-chips-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 9px;
  padding: 10px;
  margin-bottom: 12px;
  max-height: 120px;
  overflow-y: auto;
  overscroll-behavior: contain;
}

.student-chip-item {
  display: flex;
  align-items: center;
  gap: 8px;
  background: #ffffff;
  border: 1px solid #cbd5e1;
  border-radius: 20px;
  padding: 3px 10px 3px 4px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);
}

.chip-avatar {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: #4051a3;
  color: #ffffff;
  font-size: 11px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.chip-info {
  display: flex;
  flex-direction: column;
  line-height: 1.1;
}

.chip-name {
  font-size: 11.5px;
  font-weight: 600;
  color: #1e293b;
}

.chip-mat {
  font-size: 9.5px;
  color: #64748b;
}

.chip-remove-btn {
  background: transparent;
  border: none;
  color: #94a3b8;
  cursor: pointer;
  display: flex;
  align-items: center;
  padding: 2px;
  border-radius: 50%;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.chip-remove-btn:hover {
  background: #fee2e2;
  color: #dc2626;
}

.select-all-filtered-btn {
  background: #eff6ff;
  border: 1px solid #bfdbfe;
  color: #1d4ed8;
  border-radius: 7px;
  padding: 6px 10px;
  font-size: 12px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  cursor: pointer;
  white-space: nowrap;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.select-all-filtered-btn:hover {
  background: #dbeafe;
}

.multi-picker-item {
  display: flex;
  align-items: center;
  gap: 12px;
  cursor: pointer;
  transition: background 0.15s;
}

.multi-picker-item:hover {
  background: #f1f5f9;
}

.multi-picker-item.is-item-checked {
  background: #eff6ff;
  border-left: 3px solid #2563eb;
}

.checkbox-indicator {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.check-icon-active {
  color: #2563eb;
}

.check-icon-inactive {
  color: #cbd5e1;
}

.status-selection-tag {
  font-size: 11px;
  font-weight: 600;
  padding: 3px 8px;
  border-radius: 6px;
  background: #f1f5f9;
  color: #64748b;
  flex-shrink: 0;
}

.status-selection-tag.selected {
  background: #dbeafe;
  color: #1d4ed8;
}
</style>
