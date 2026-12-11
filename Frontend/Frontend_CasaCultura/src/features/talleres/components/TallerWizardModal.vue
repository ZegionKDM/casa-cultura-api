<script setup>
import { reactive, watch, ref } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import { formatAgeCategoryLabel } from '../../../utils/mediaUrl.js'
import MultiTeacherPicker from './MultiTeacherPicker.vue'
import WorkshopBillingSection from './WorkshopBillingSection.vue'
import {
  DEFAULT_COBRA_INSCRIPCION,
  DEFAULT_COSTO_INSCRIPCION,
  DEFAULT_COSTO_MENSUALIDAD
} from '../../../utils/workshopBilling.js'
import {
  X,
  Clock,
  CalendarDays,
  Trash2,
  Plus,
  Sparkles,
  GraduationCap,
  Sun,
  Snowflake,
  Flower2,
  Leaf,
  Check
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
  categorias: {
    type: Array,
    default: () => []
  },
  docentes: {
    type: Array,
    default: () => []
  }
})

const emit = defineEmits(['close', 'save'])

const modalidad = ref('SEMESTRAL') // 'SEMESTRAL' | 'CURSO'
const cicloLetra = ref('A') // 'A' | 'B'
const cursoTemporada = ref('VERANO') // 'VERANO' | 'INVIERNO' | 'PRIMAVERA' | 'OTOÑO'
const cicloYear = ref(new Date().getFullYear())

const form = reactive({
  nombreCurso: '',
  tipoOferta: `SEMESTRAL ${new Date().getFullYear()}-A`,
  fechaInicio: new Date().toISOString().slice(0, 10),
  fechaFin: new Date(new Date().setMonth(new Date().getMonth() + 5)).toISOString().slice(0, 10),
  cobraInscripcion: DEFAULT_COBRA_INSCRIPCION,
  costoInscripcion: DEFAULT_COSTO_INSCRIPCION,
  costoMensualidad: DEFAULT_COSTO_MENSUALIDAD,
  crearGrupoInicial: true,
  nombreGrupo: 'Grupo A - Niños',
  categoriaId: '',
  docenteIds: [],
  slots: [
    { dias: ['MONDAY', 'WEDNESDAY', 'FRIDAY'], horaInicio: '16:00', horaFin: '17:30' }
  ]
})

const errors = ref({})

function isFormDirty() {
  return Boolean(form.nombreCurso.trim() || form.categoriaId)
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => emit('close')
)
const weekDaysList = [
  { key: 'MONDAY', label: 'Lunes', short: 'Lun' },
  { key: 'TUESDAY', label: 'Martes', short: 'Mar' },
  { key: 'WEDNESDAY', label: 'Miércoles', short: 'Mié' },
  { key: 'THURSDAY', label: 'Jueves', short: 'Jue' },
  { key: 'FRIDAY', label: 'Viernes', short: 'Vie' },
  { key: 'SATURDAY', label: 'Sábado', short: 'Sáb' },
  { key: 'SUNDAY', label: 'Domingo', short: 'Dom' }
]

const presetDaysMap = {
  MWF: ['MONDAY', 'WEDNESDAY', 'FRIDAY'],
  TTH: ['TUESDAY', 'THURSDAY'],
  WEEKDAYS: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'],
  WEEKEND: ['SATURDAY', 'SUNDAY'],
  SAT: ['SATURDAY']
}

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

watch(
  () => form.fechaInicio,
  (newDate) => {
    handleFechaInicioChange(newDate)
  }
)

watch(
  () => props.show,
  (val) => {
    if (val) {
      errors.value = {}
      const today = new Date()
      const startStr = today.toISOString().slice(0, 10)
      const endStr = new Date(new Date().setMonth(today.getMonth() + 5)).toISOString().slice(0, 10)
      modalidad.value = 'SEMESTRAL'
      cicloYear.value = today.getFullYear()
      cicloLetra.value = today.getMonth() + 1 <= 6 ? 'A' : 'B'
      cursoTemporada.value = 'VERANO'
      Object.assign(form, {
        nombreCurso: '',
        tipoOferta: `SEMESTRAL ${today.getFullYear()}-${today.getMonth() + 1 <= 6 ? 'A' : 'B'}`,
        fechaInicio: startStr,
        fechaFin: endStr,
        cobraInscripcion: DEFAULT_COBRA_INSCRIPCION,
        costoInscripcion: DEFAULT_COSTO_INSCRIPCION,
        costoMensualidad: DEFAULT_COSTO_MENSUALIDAD,
        crearGrupoInicial: true,
        nombreGrupo: 'Grupo A - Niños',
        categoriaId: props.categorias[0]?.id || '',
        docenteIds: [],
        slots: [
          { dias: ['MONDAY', 'WEDNESDAY', 'FRIDAY'], horaInicio: '16:00', horaFin: '17:30' }
        ]
      })
    }
  }
)

function toggleSlotDay(slot, dayKey) {
  if (!slot.dias) slot.dias = []
  const idx = slot.dias.indexOf(dayKey)
  if (idx >= 0) {
    if (slot.dias.length > 1) {
      slot.dias.splice(idx, 1)
    }
  } else {
    slot.dias.push(dayKey)
  }
}

function applySlotPreset(slot, preset) {
  const target = presetDaysMap[preset]
  if (target) {
    slot.dias = [...target]
  }
}

function isPresetActive(slot, preset) {
  const target = presetDaysMap[preset]
  if (!slot?.dias || !target) return false
  return target.length === slot.dias.length && target.every(d => slot.dias.includes(d))
}

function addSlot() {
  form.slots.push({
    dias: ['SATURDAY'],
    horaInicio: '10:00',
    horaFin: '12:00'
  })
}

function removeSlot(index) {
  if (form.slots.length > 1) {
    form.slots.splice(index, 1)
  }
}

function countTotalSessions(slots) {
  if (!slots || !slots.length) return 0
  return slots.reduce((acc, s) => acc + (s.dias ? s.dias.length : 0), 0)
}

function validate() {
  errors.value = {}
  if (!form.nombreCurso || !form.nombreCurso.trim()) {
    errors.value.nombreCurso = 'El nombre del taller o curso es obligatorio.'
  }
  if (!form.tipoOferta?.trim()) {
    errors.value.tipoOferta = 'El tipo de ciclo u oferta es obligatorio.'
  }
  if (!form.fechaInicio) errors.value.fechaInicio = 'Fecha de inicio obligatoria.'
  if (!form.fechaFin) errors.value.fechaFin = 'Fecha de fin obligatoria.'
  if (form.fechaInicio && form.fechaFin && form.fechaFin < form.fechaInicio) {
    errors.value.fechaFin = 'La fecha de fin debe ser posterior a la de inicio.'
  }
  if (form.cobraInscripcion) {
    if (form.costoInscripcion === '' || form.costoInscripcion === null || Number(form.costoInscripcion) < 0) {
      errors.value.costoInscripcion = 'Ingresa un costo de inscripción válido (mayor o igual a 0).'
    }
  }
  if (form.costoMensualidad === '' || form.costoMensualidad === null || Number(form.costoMensualidad) < 0) {
    errors.value.costoMensualidad = 'Ingresa un costo de mensualidad válido (mayor o igual a 0).'
  }
  if (form.crearGrupoInicial) {
    if (!form.nombreGrupo?.trim()) errors.value.nombreGrupo = 'El nombre del grupo es obligatorio.'
    if (!form.categoriaId) errors.value.categoriaId = 'Selecciona una categoría de edad.'
    
    if (!form.slots || !form.slots.length) {
      errors.value.slots = 'Agrega al menos un bloque de horario.'
    } else {
      form.slots.forEach((s, idx) => {
        if (!s.dias || !s.dias.length) {
          errors.value[`slot_${idx}_dias`] = 'Selecciona al menos un día.'
        }
        if (!s.horaInicio) {
          errors.value[`slot_${idx}_inicio`] = 'Hora de inicio requerida.'
        }
        if (!s.horaFin) {
          errors.value[`slot_${idx}_fin`] = 'Hora de fin requerida.'
        }
        if (s.horaInicio && s.horaFin && s.horaFin <= s.horaInicio) {
          errors.value[`slot_${idx}_fin`] = 'La hora de fin debe ser posterior a la de inicio.'
        }
      })
    }
  }
  return Object.keys(errors.value).length === 0
}

function handleSubmit() {
  if (!validate()) return
  emit('save', {
    ...form,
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
    <div class="modal-card modal-card-xl">
      <div class="modal-header">
        <h3>Nuevo Taller Cultural Integral</h3>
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
          <!-- Pasos 1 y 2 lado a lado en Desktop -->
          <div class="wizard-top-grid">
            <!-- Panel Izquierdo: Paso 1 + Vigencia y Periodo -->
            <div class="wizard-section-pane">
              <div class="form-step-banner">
                <span class="step-num">1</span>
                <div>
                  <strong>Datos de la Disciplina / Taller Cultural</strong>
                  <p>Define el nombre del taller y su vigencia oficial.</p>
                </div>
              </div>

              <div class="field">
                <label>Nombre del Taller / Curso *</label>
                <input
                  v-model="form.nombreCurso"
                  type="text"
                  maxlength="120"
                  placeholder="Ej. Guitarra Clásica y Cuerdas"
                  :class="{ 'has-error': errors.nombreCurso }"
                />
                <span v-if="errors.nombreCurso" class="error-text">{{ errors.nombreCurso }}</span>
              </div>

              <div class="form-grid-2">
                <div class="field">
                  <label>Fecha de Inicio *</label>
                  <input
                    v-model="form.fechaInicio"
                    type="date"
                    :class="{ 'has-error': errors.fechaInicio }"
                  />
                  <span v-if="errors.fechaInicio" class="error-text">{{ errors.fechaInicio }}</span>
                </div>
                <div class="field">
                  <label>Fecha de Fin *</label>
                  <input
                    v-model="form.fechaFin"
                    type="date"
                    :class="{ 'has-error': errors.fechaFin }"
                  />
                  <span v-if="errors.fechaFin" class="error-text">{{ errors.fechaFin }}</span>
                </div>
              </div>

              <div class="field" style="margin-bottom: 0;">
                <label>Identificador del Periodo / Ciclo *</label>
                <input
                  v-model="form.tipoOferta"
                  type="text"
                  maxlength="80"
                  placeholder="Ej. SEMESTRAL 2026-A, CURSO DE VERANO 2026..."
                  :class="{ 'has-error': errors.tipoOferta }"
                />
                <span class="help-text">Se actualiza según la modalidad y fechas seleccionadas.</span>
                <span v-if="errors.tipoOferta" class="error-text">{{ errors.tipoOferta }}</span>
              </div>
            </div>

            <!-- Panel Derecho: Paso 2 Modalidad y Ciclo/Temporada -->
            <div class="wizard-section-pane">
              <div class="form-step-banner">
                <span class="step-num">2</span>
                <div>
                  <strong>Ciclo Escolar / Modalidad (Oferta)</strong>
                  <p>Elige si es un ciclo semestral regular (A/B) o un curso estacional.</p>
                </div>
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
                      <small>Verano, Invierno, Primavera u Otoño</small>
                    </div>
                  </button>
                </div>
              </div>

              <!-- Sub-apartado Si es Semestral: Ciclo A vs Ciclo B -->
              <div v-if="modalidad === 'SEMESTRAL'" class="field-sub-group" style="margin-bottom: 0;">
                <label class="sub-label">Periodo del Ciclo Escolar (detectado según fecha de inicio):</label>
                <div class="cycle-selector-row">
                  <button
                    type="button"
                    class="cycle-btn"
                    :class="{ active: cicloLetra === 'A' }"
                    @click="setCicloLetra('A')"
                  >
                    <span class="cycle-badge">Ciclo {{ cicloYear }}-A</span>
                    <span class="cycle-desc">Periodo inicial (Ene - Jun)</span>
                  </button>
                  <button
                    type="button"
                    class="cycle-btn"
                    :class="{ active: cicloLetra === 'B' }"
                    @click="setCicloLetra('B')"
                  >
                    <span class="cycle-badge">Ciclo {{ cicloYear }}-B</span>
                    <span class="cycle-desc">Periodo complementario (Jul - Dic)</span>
                  </button>
                </div>
              </div>

              <!-- Sub-apartado Si es Curso: Temporadas -->
              <div v-else class="field-sub-group" style="margin-bottom: 0;">
                <label class="sub-label">Temporada del Curso (sugerida según fecha de inicio):</label>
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
            </div>
          </div>

          <WorkshopBillingSection
            v-model:cobra-inscripcion="form.cobraInscripcion"
            v-model:costo-inscripcion="form.costoInscripcion"
            v-model:costo-mensualidad="form.costoMensualidad"
            :fecha-inicio="form.fechaInicio"
            :fecha-fin="form.fechaFin"
            :errors="errors"
          />

          <div class="form-step-banner">
            <span class="step-num">3</span>
            <div>
              <strong>Primer Grupo y Horarios (Opcional pero recomendado)</strong>
              <p>Puedes crear el primer grupo y programar múltiples días y horarios en bloque de una sola vez.</p>
            </div>
          </div>

          <div class="checkbox-field-box">
            <label class="custom-checkbox">
              <input
                v-model="form.crearGrupoInicial"
                type="checkbox"
              />
              <span>Habilitar y configurar primer grupo para este taller</span>
            </label>
          </div>

          <template v-if="form.crearGrupoInicial">
            <div class="form-grid-2">
              <div class="field">
                <label>Nombre del Grupo *</label>
                <input
                  v-model="form.nombreGrupo"
                  type="text"
                  maxlength="50"
                  placeholder="Ej. Grupo A - Niños"
                  :class="{ 'has-error': errors.nombreGrupo }"
                />
                <span v-if="errors.nombreGrupo" class="error-text">{{ errors.nombreGrupo }}</span>
              </div>

              <div class="field">
                <label>Categoría / Rango de Edad *</label>
                <select
                  v-model="form.categoriaId"
                  :class="{ 'has-error': errors.categoriaId }"
                >
                  <option value="" disabled>Selecciona una categoría...</option>
                  <option v-for="c in categorias" :key="c.id" :value="c.id">
                    {{ formatAgeCategoryLabel(c) }}
                  </option>
                </select>
                <span v-if="errors.categoriaId" class="error-text">{{ errors.categoriaId }}</span>
              </div>
            </div>

            <div class="field">
              <MultiTeacherPicker
                v-model="form.docenteIds"
                :docentes="docentes"
                label="Docentes Instructores Responsables (Opcional — soporta 3 o más)"
                :disabled="isSaving"
              />
            </div>

            <!-- BATCH SCHEDULE BUILDER -->
            <div class="field">
              <div class="label-with-hint">
                <label>Programación de Horarios del Grupo</label>
                <span class="hint-text">Define los bloques y turnos semanales para las clases</span>
              </div>

              <div class="schedule-batch-container">
                <div
                  v-for="(slot, idx) in form.slots"
                  :key="idx"
                  class="schedule-slot-card"
                >
                  <div class="slot-card-header">
                    <span class="slot-badge">
                      <Clock :size="14" />
                      Bloque #{{ idx + 1 }}
                    </span>
                    <button
                      v-if="form.slots.length > 1"
                      type="button"
                      class="btn-remove-slot"
                      title="Eliminar este bloque"
                      @click="removeSlot(idx)"
                    >
                      <Trash2 :size="14" />
                      <span>Quitar bloque</span>
                    </button>
                  </div>

                  <!-- Quick Presets -->
                  <div class="slot-presets">
                    <span class="preset-label">Atajos:</span>
                    <button
                      type="button"
                      class="preset-chip"
                      :class="{ active: isPresetActive(slot, 'MWF') }"
                      @click="applySlotPreset(slot, 'MWF')"
                    >
                      Lun / Mié / Vie
                    </button>
                    <button
                      type="button"
                      class="preset-chip"
                      :class="{ active: isPresetActive(slot, 'TTH') }"
                      @click="applySlotPreset(slot, 'TTH')"
                    >
                      Mar / Jue
                    </button>
                    <button
                      type="button"
                      class="preset-chip"
                      :class="{ active: isPresetActive(slot, 'WEEKDAYS') }"
                      @click="applySlotPreset(slot, 'WEEKDAYS')"
                    >
                      Lun a Vie
                    </button>
                    <button
                      type="button"
                      class="preset-chip"
                      :class="{ active: isPresetActive(slot, 'WEEKEND') }"
                      @click="applySlotPreset(slot, 'WEEKEND')"
                    >
                      Sáb y Dom
                    </button>
                    <button
                      type="button"
                      class="preset-chip"
                      :class="{ active: isPresetActive(slot, 'SAT') }"
                      @click="applySlotPreset(slot, 'SAT')"
                    >
                      Solo Sábados
                    </button>
                  </div>

                  <!-- Day Pills Selector -->
                  <div class="slot-days-selector">
                    <label>Días de este bloque (haz clic para marcar/desmarcar):</label>
                    <div class="days-pills-row">
                      <button
                        v-for="d in weekDaysList"
                        :key="d.key"
                        type="button"
                        class="day-pill-btn"
                        :class="{
                          active: slot.dias && slot.dias.includes(d.key),
                          selected: slot.dias && slot.dias.includes(d.key)
                        }"
                        :title="slot.dias && slot.dias.includes(d.key) ? `Día ${d.label} seleccionado (haz clic para desmarcar)` : `Día ${d.label} (haz clic para marcar)`"
                        @click="toggleSlotDay(slot, d.key)"
                      >
                        <span class="pill-day-label">{{ d.short || d.label.slice(0, 3) }}</span>
                        <span class="pill-day-full">{{ d.label }}</span>
                        <span v-if="slot.dias && slot.dias.includes(d.key)" class="pill-check-indicator"><Check :size="11" :stroke-width="3" /></span>
                      </button>
                    </div>
                    <span
                      v-if="errors[`slot_${idx}_dias`]"
                      class="error-text"
                    >{{ errors[`slot_${idx}_dias`] }}</span>
                  </div>

                  <!-- Time Inputs -->
                  <div class="form-grid-2">
                    <div class="field">
                      <label>Hora de Inicio *</label>
                      <input
                        v-model="slot.horaInicio"
                        type="time"
                        :class="{ 'has-error': errors[`slot_${idx}_inicio`] }"
                      />
                      <span
                        v-if="errors[`slot_${idx}_inicio`]"
                        class="error-text"
                      >{{ errors[`slot_${idx}_inicio`] }}</span>
                    </div>

                    <div class="field">
                      <label>Hora de Fin *</label>
                      <input
                        v-model="slot.horaFin"
                        type="time"
                        :class="{ 'has-error': errors[`slot_${idx}_fin`] }"
                      />
                      <span
                        v-if="errors[`slot_${idx}_fin`]"
                        class="error-text"
                      >{{ errors[`slot_${idx}_fin`] }}</span>
                    </div>
                  </div>
                </div>

                <!-- Add another slot button & summary -->
                <div class="schedule-batch-footer">
                  <button
                    type="button"
                    class="btn-add-slot"
                    @click="addSlot"
                  >
                    <Plus :size="16" />
                    <span>Agregar otro bloque de horario (ej. fines de semana u otro turno)</span>
                  </button>

                  <div class="batch-summary-info">
                    <Sparkles :size="16" />
                    <span>
                      Se programarán <strong>{{ countTotalSessions(form.slots) }} sesión(es)</strong> en la base de datos para este taller.
                    </span>
                  </div>
                </div>
              </div>
            </div>
          </template>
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
            {{ isSaving ? 'Guardando...' : 'Crear Taller Completo' }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>
