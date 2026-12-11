<script setup>
import { reactive, watch, ref } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import { X, BookOpen, Calendar, Users, Info, GraduationCap, Sun, Snowflake, Flower2, Leaf } from 'lucide-vue-next'
import WorkshopBillingSection from './WorkshopBillingSection.vue'
import {
  DEFAULT_COBRA_INSCRIPCION,
  DEFAULT_COSTO_INSCRIPCION,
  DEFAULT_COSTO_MENSUALIDAD
} from '../../../utils/workshopBilling.js'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  isSaving: {
    type: Boolean,
    default: false
  },
  course: {
    type: Object,
    default: null
  }
})

const emit = defineEmits(['close', 'save'])

function isFormDirty() {
  return false
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => emit('close')
)

const modalidad = ref('SEMESTRAL') // 'SEMESTRAL' | 'CURSO'
const cicloLetra = ref('A') // 'A' | 'B'
const cursoTemporada = ref('VERANO') // 'VERANO' | 'INVIERNO' | 'PRIMAVERA' | 'OTOÑO'
const cicloYear = ref(new Date().getFullYear())

const form = reactive({
  id: null,
  nombre: '',
  ofertaId: null,
  tipoOferta: '',
  fechaInicio: '',
  fechaFin: '',
  cobraInscripcion: DEFAULT_COBRA_INSCRIPCION,
  costoInscripcion: DEFAULT_COSTO_INSCRIPCION,
  costoMensualidad: DEFAULT_COSTO_MENSUALIDAD
})

const errors = ref({})

function syncTipoOferta() {
  if (modalidad.value === 'SEMESTRAL') {
    form.tipoOferta = `SEMESTRAL ${cicloYear.value}-${cicloLetra.value}`
  } else {
    form.tipoOferta = `CURSO DE ${cursoTemporada.value} ${cicloYear.value}`
  }
}

function handleFechaInicioChange(dateStr) {
  if (!dateStr) return
  const parts = dateStr.split('-')
  if (parts.length >= 2) {
    const y = parseInt(parts[0], 10)
    const m = parseInt(parts[1], 10)
    if (!isNaN(y)) cicloYear.value = y
    if (!isNaN(m)) {
      if (modalidad.value === 'SEMESTRAL') {
        cicloLetra.value = m <= 6 ? 'A' : 'B'
      } else {
        if (m >= 6 && m <= 8) cursoTemporada.value = 'VERANO'
        else if (m >= 9 && m <= 10) cursoTemporada.value = 'OTOÑO'
        else if (m === 11 || m === 12 || m === 1) cursoTemporada.value = 'INVIERNO'
        else cursoTemporada.value = 'PRIMAVERA'
      }
    }
    syncTipoOferta()
  }
}

function setModalidad(mod) {
  modalidad.value = mod
  handleFechaInicioChange(form.fechaInicio)
  syncTipoOferta()
}

function setCicloLetra(letra) {
  cicloLetra.value = letra
  syncTipoOferta()
}

function setCursoTemporada(temp) {
  cursoTemporada.value = temp
  syncTipoOferta()
}

function parseExistingTipoOferta(tipo, fechaInicio) {
  const t = (tipo || '').toUpperCase()
  const dateParts = (fechaInicio || '').split('-')
  let year = dateParts[0] ? parseInt(dateParts[0], 10) : new Date().getFullYear()

  const yMatch = t.match(/\b(20\d\d)\b/)
  if (yMatch) {
    year = parseInt(yMatch[1], 10)
  }
  cicloYear.value = year

  if (t.includes('VERANO')) {
    modalidad.value = 'CURSO'
    cursoTemporada.value = 'VERANO'
  } else if (t.includes('INVIERNO')) {
    modalidad.value = 'CURSO'
    cursoTemporada.value = 'INVIERNO'
  } else if (t.includes('PRIMAVERA')) {
    modalidad.value = 'CURSO'
    cursoTemporada.value = 'PRIMAVERA'
  } else if (t.includes('OTOÑO') || t.includes('OTONO')) {
    modalidad.value = 'CURSO'
    cursoTemporada.value = 'OTOÑO'
  } else if (t.includes('CURSO')) {
    modalidad.value = 'CURSO'
    cursoTemporada.value = 'VERANO'
  } else {
    modalidad.value = 'SEMESTRAL'
    if (t.includes('-B') || t.includes(' 2') || t.includes('-2')) {
      cicloLetra.value = 'B'
    } else {
      cicloLetra.value = 'A'
    }
  }
}

let isInitializingCourse = false

watch(
  () => [props.show, props.course],
  ([visible, c]) => {
    if (visible && c) {
      isInitializingCourse = true
      form.id = c.id
      form.nombre = c.nombre || ''
      const ofr = c.ofertaActual || (c.ofertas && c.ofertas[0]) || null
      form.ofertaId = ofr?.id || null
      form.fechaInicio = ofr?.fechaInicio ? String(ofr.fechaInicio).slice(0, 10) : new Date().toISOString().slice(0, 10)
      form.fechaFin = ofr?.fechaFin
        ? String(ofr.fechaFin).slice(0, 10)
        : new Date(new Date().setMonth(new Date().getMonth() + 5)).toISOString().slice(0, 10)

      form.cobraInscripcion =
        ofr?.cobraInscripcion !== undefined && ofr?.cobraInscripcion !== null
          ? Boolean(ofr.cobraInscripcion)
          : DEFAULT_COBRA_INSCRIPCION
      form.costoInscripcion =
        ofr?.costoInscripcion !== undefined && ofr?.costoInscripcion !== null
          ? Number(ofr.costoInscripcion)
          : DEFAULT_COSTO_INSCRIPCION
      form.costoMensualidad =
        ofr?.costoMensualidad !== undefined && ofr?.costoMensualidad !== null
          ? Number(ofr.costoMensualidad)
          : DEFAULT_COSTO_MENSUALIDAD

      const tipoExistente = ofr?.tipo || ''
      if (tipoExistente) {
        parseExistingTipoOferta(tipoExistente, form.fechaInicio)
        form.tipoOferta = tipoExistente
      } else {
        parseExistingTipoOferta('', form.fechaInicio)
        syncTipoOferta()
      }
      errors.value = {}
      isInitializingCourse = false
    }
  },
  { immediate: true }
)

watch(
  () => form.fechaInicio,
  (newDate, oldDate) => {
    if (isInitializingCourse || !oldDate || newDate === oldDate) return
    handleFechaInicioChange(newDate)
  }
)

function validate() {
  errors.value = {}
  if (!form.nombre || !form.nombre.trim()) {
    errors.value.nombre = 'El nombre del curso/taller es obligatorio.'
  }
  if (!form.tipoOferta || !form.tipoOferta.trim()) {
    errors.value.tipoOferta = 'El periodo o tipo de oferta es obligatorio.'
  }
  if (!form.fechaInicio) {
    errors.value.fechaInicio = 'La fecha de inicio es obligatoria.'
  }
  if (!form.fechaFin) {
    errors.value.fechaFin = 'La fecha de fin es obligatoria.'
  }
  if (form.fechaInicio && form.fechaFin && form.fechaInicio >= form.fechaFin) {
    errors.value.fechaFin = 'La fecha de fin debe ser posterior a la fecha de inicio.'
  }
  if (form.cobraInscripcion) {
    if (form.costoInscripcion === '' || form.costoInscripcion === null || Number(form.costoInscripcion) < 0) {
      errors.value.costoInscripcion = 'Ingresa un costo de inscripción válido (mayor o igual a 0).'
    }
  }
  if (form.costoMensualidad === '' || form.costoMensualidad === null || Number(form.costoMensualidad) < 0) {
    errors.value.costoMensualidad = 'Ingresa un costo de mensualidad válido (mayor o igual a 0).'
  }
  return Object.keys(errors.value).length === 0
}

function handleSubmit() {
  if (!validate()) return
  emit('save', {
    id: form.id,
    nombre: form.nombre.trim(),
    ofertaId: form.ofertaId,
    tipoOferta: form.tipoOferta.trim(),
    fechaInicio: form.fechaInicio,
    fechaFin: form.fechaFin,
    cobraInscripcion: Boolean(form.cobraInscripcion),
    costoInscripcion: form.cobraInscripcion ? Number(form.costoInscripcion) : 0,
    costoMensualidad: Number(form.costoMensualidad)
  })
}
</script>

<template>
  <div
    v-if="show"
    class="modal-backdrop"
    @mousedown="handleBackdropMouseDown" @mouseup="handleBackdropMouseUp"
  >
    <div class="modal-card modal-card-wide">
      <div class="modal-header">
        <div class="modal-header-with-badge">
          <h3>Modificar Características del Taller</h3>
          <span class="header-sub-badge">ID Taller: #{{ form.id }}</span>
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
          <!-- Course Summary Banner -->
          <div v-if="course" class="modal-item-summary">
            <div class="summary-icon-box">
              <BookOpen :size="24" />
            </div>
            <div class="summary-info">
              <h4>{{ course.nombre }}</h4>
              <p>
                <strong>{{ course.totalGrupos || 0 }}</strong> grupos habilitados &bull;
                <strong>{{ course.totalAlumnos || 0 }}</strong> alumnos inscritos en este taller
              </p>
            </div>
          </div>

          <!-- Nombre del Taller -->
          <div class="field">
            <label>Nombre del Taller Cultural *</label>
            <input
              v-model="form.nombre"
              type="text"
              maxlength="120"
              placeholder="Ej: Danza Folklórica, Guitarra Clásica, Informática Básica..."
              :class="{ 'has-error': errors.nombre }"
            />
            <span v-if="errors.nombre" class="error-text">{{ errors.nombre }}</span>
          </div>

          <!-- Selector de Modalidad -->
          <div class="field">
            <label>Tipo de Oferta / Modalidad *</label>
            <div class="modality-toggle-group">
              <button
                type="button"
                class="modality-btn"
                :class="{ active: modalidad === 'SEMESTRAL' }"
                @click="setModalidad('SEMESTRAL')"
              >
                <span class="modality-icon" aria-hidden="true"><GraduationCap :size="20" /></span>
                <div class="modality-text">
                  <strong>Ciclo Semestral</strong>
                  <small>Ciclo Escolar regular tipo A o B</small>
                </div>
              </button>

              <button
                type="button"
                class="modality-btn"
                :class="{ active: modalidad === 'CURSO' }"
                @click="setModalidad('CURSO')"
              >
                <span class="modality-icon" aria-hidden="true"><Sun :size="20" /></span>
                <div class="modality-text">
                  <strong>Curso Estacional</strong>
                  <small>Cursos de Verano, Invierno, Primavera u Otoño</small>
                </div>
              </button>
            </div>
          </div>

          <!-- Sub-apartado Si es Semestral: Ciclo A vs Ciclo B -->
          <div v-if="modalidad === 'SEMESTRAL'" class="field-sub-group">
            <label class="sub-label">Periodo del Ciclo Escolar (detectado automáticamente según fecha de inicio):</label>
            <div class="cycle-selector-row">
              <button
                type="button"
                class="cycle-btn"
                :class="{ active: cicloLetra === 'A' }"
                @click="setCicloLetra('A')"
              >
                <span class="cycle-badge">Ciclo {{ cicloYear }}-A</span>
                <span class="cycle-desc">Periodo inicial (Inicio de año / Ene - Jun)</span>
              </button>
              <button
                type="button"
                class="cycle-btn"
                :class="{ active: cicloLetra === 'B' }"
                @click="setCicloLetra('B')"
              >
                <span class="cycle-badge">Ciclo {{ cicloYear }}-B</span>
                <span class="cycle-desc">Periodo complementario (Medio año / Jul - Dic)</span>
              </button>
            </div>
          </div>

          <!-- Sub-apartado Si es Curso: Temporadas -->
          <div v-else class="field-sub-group">
            <label class="sub-label">Temporada del Curso (sugerida automáticamente según fecha de inicio):</label>
            <div class="seasons-grid">
              <button
                type="button"
                class="season-btn"
                :class="{ active: cursoTemporada === 'VERANO' }"
                @click="setCursoTemporada('VERANO')"
              >
                <span class="season-icon" aria-hidden="true"><Sun :size="18" /></span>
                <div class="season-info">
                  <strong>Verano</strong>
                  <small>Jun - Ago</small>
                </div>
              </button>
              <button
                type="button"
                class="season-btn"
                :class="{ active: cursoTemporada === 'INVIERNO' }"
                @click="setCursoTemporada('INVIERNO')"
              >
                <span class="season-icon" aria-hidden="true"><Snowflake :size="18" /></span>
                <div class="season-info">
                  <strong>Invierno</strong>
                  <small>Nov - Ene</small>
                </div>
              </button>
              <button
                type="button"
                class="season-btn"
                :class="{ active: cursoTemporada === 'PRIMAVERA' }"
                @click="setCursoTemporada('PRIMAVERA')"
              >
                <span class="season-icon" aria-hidden="true"><Flower2 :size="18" /></span>
                <div class="season-info">
                  <strong>Primavera</strong>
                  <small>Feb - May</small>
                </div>
              </button>
              <button
                type="button"
                class="season-btn"
                :class="{ active: cursoTemporada === 'OTOÑO' }"
                @click="setCursoTemporada('OTOÑO')"
              >
                <span class="season-icon" aria-hidden="true"><Leaf :size="18" /></span>
                <div class="season-info">
                  <strong>Otoño</strong>
                  <small>Sep - Oct</small>
                </div>
              </button>
            </div>
          </div>

          <!-- Fechas e Identificador del Periodo en 3 columnas en Desktop -->
          <div class="form-grid-3">
            <div class="field">
              <label>Fecha de Inicio del Ciclo *</label>
              <div class="input-icon-wrap">
                <Calendar :size="16" class="input-icon" />
                <input
                  v-model="form.fechaInicio"
                  type="date"
                  :class="{ 'has-error': errors.fechaInicio }"
                />
              </div>
              <span v-if="errors.fechaInicio" class="error-text">{{ errors.fechaInicio }}</span>
            </div>

            <div class="field">
              <label>Fecha de Fin del Ciclo *</label>
              <div class="input-icon-wrap">
                <Calendar :size="16" class="input-icon" />
                <input
                  v-model="form.fechaFin"
                  type="date"
                  :class="{ 'has-error': errors.fechaFin }"
                />
              </div>
              <span v-if="errors.fechaFin" class="error-text">{{ errors.fechaFin }}</span>
            </div>

            <div class="field">
              <label>Identificador del Periodo / Ciclo *</label>
              <input
                v-model="form.tipoOferta"
                type="text"
                maxlength="80"
                placeholder="Ej: SEMESTRAL 2026-A..."
                :class="{ 'has-error': errors.tipoOferta }"
              />
              <span v-if="errors.tipoOferta" class="error-text">{{ errors.tipoOferta }}</span>
            </div>
          </div>

          <!-- Configuración de Costos / Cuotas -->
          <WorkshopBillingSection
            v-model:cobra-inscripcion="form.cobraInscripcion"
            v-model:costo-inscripcion="form.costoInscripcion"
            v-model:costo-mensualidad="form.costoMensualidad"
            :fecha-inicio="form.fechaInicio"
            :fecha-fin="form.fechaFin"
            :errors="errors"
          />

          <!-- Informational notice -->
          <div class="info-notice-card">
            <Info :size="18" class="notice-icon" />
            <p>
              <strong>Impacto en Pagos y Calendario:</strong> Las fechas del ciclo y la configuración de inscripción y mensualidad rigen de forma automática el cálculo de cuotas, vencimientos y adeudos en el módulo de Control de Pagos.
            </p>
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
            {{ isSaving ? 'Guardando cambios...' : 'Guardar Características' }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>

<style scoped>
.modal-header-with-badge {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-sub-badge {
  font-size: 11px;
  background: #e2e8f0;
  color: #475569;
  padding: 3px 8px;
  border-radius: 6px;
  font-weight: 600;
}

.modal-item-summary {
  display: flex;
  align-items: center;
  gap: 14px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 12px 16px;
  margin-bottom: 20px;
}

.summary-icon-box {
  width: 44px;
  height: 44px;
  border-radius: 10px;
  background: #e0e7ff;
  color: #4338ca;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.summary-info h4 {
  margin: 0;
  font-size: 15px;
  color: #0f172a;
}

.summary-info p {
  margin: 2px 0 0;
  font-size: 12px;
  color: #64748b;
}

.field-grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.input-icon-wrap {
  position: relative;
  display: flex;
  align-items: center;
}

.input-icon {
  position: absolute;
  left: 12px;
  color: #94a3b8;
  pointer-events: none;
}

.input-icon-wrap input {
  padding-left: 36px;
}

.info-notice-card {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  background: #eff6ff;
  border: 1px solid #bfdbfe;
  border-radius: 9px;
  padding: 12px 14px;
  margin-top: 14px;
}

.notice-icon {
  color: #2563eb;
  flex-shrink: 0;
  margin-top: 1px;
}

.info-notice-card p {
  margin: 0;
  font-size: 12px;
  color: #1e40af;
  line-height: 1.45;
}

@media (max-width: 600px) {
  .field-grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
