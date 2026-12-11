<script setup>
import { reactive, watch, ref, computed } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import {
  X,
  CalendarDays,
  Trash2,
  Plus,
  Sparkles,
  Info,
  AlertCircle,
  UserCheck,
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
  grupos: {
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
  defaultGroupId: {
    type: [Number, String],
    default: ''
  },
  defaultDay: {
    type: String,
    default: 'MONDAY'
  }
})

const emit = defineEmits(['close', 'save'])

function isFormDirty() {
  return Boolean(form.grupoId)
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => emit('close')
)

const form = reactive({
  grupoId: '',
  slots: [
    { dias: ['MONDAY', 'WEDNESDAY', 'FRIDAY'], horaInicio: '16:00', horaFin: '18:00' }
  ]
})

const errors = ref({})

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

const activeTeacherForGroup = computed(() => {
  if (!form.grupoId) return null
  const asig = (props.asignacionesDocentes || []).find(a => a.grupoId === Number(form.grupoId))
  if (!asig) return null
  return (props.docentes || []).find(d => d.id === asig.docenteId) || null
})

const otherSchedulesForSameTeacher = computed(() => {
  if (!activeTeacherForGroup.value) return []
  const teacherId = activeTeacherForGroup.value.id
  const otherAsigs = (props.asignacionesDocentes || []).filter(
    a => a.docenteId === teacherId && a.grupoId !== Number(form.grupoId)
  )
  const otherGroupIds = new Set(otherAsigs.map(a => a.grupoId))
  return (props.horarios || []).filter(h => otherGroupIds.has(h.grupoId)).map(h => {
    const grp = (props.grupos || []).find(g => g.id === h.grupoId)
    return {
      ...h,
      nombreGrupo: grp ? (grp.nombreGrupo || grp.curso) : `Grupo #${h.grupoId}`
    }
  })
})

function checkTeacherSlotConflict(slot) {
  if (!otherSchedulesForSameTeacher.value.length || !slot.horaInicio || !slot.horaFin || !slot.dias?.length) {
    return null
  }
  const sStart = slot.horaInicio.length === 5 ? `${slot.horaInicio}:00` : slot.horaInicio
  const sEnd = slot.horaFin.length === 5 ? `${slot.horaFin}:00` : slot.horaFin

  for (const dia of slot.dias) {
    const conflict = otherSchedulesForSameTeacher.value.find(h => {
      if (h.dia !== dia) return false
      const hStart = String(h.horaInicio).substring(0, 5) + ':00'
      const hEnd = String(h.horaFin).substring(0, 5) + ':00'
      return sStart < hEnd && sEnd > hStart
    })
    if (conflict) {
      const dName = `${activeTeacherForGroup.value.nombre} ${activeTeacherForGroup.value.apellidoPaterno || ''}`.trim()
      const dLabel = weekDaysList.find(w => w.key === dia)?.label || dia
      return `Conflicto de horario: El docente ${dName} ya imparte clases el día ${dLabel} de ${String(conflict.horaInicio).substring(0, 5)} a ${String(conflict.horaFin).substring(0, 5)} en el grupo "${conflict.nombreGrupo}". Un mismo docente no puede dar clases en la misma hora.`
    }
  }
  return null
}

watch(
  () => props.show,
  (val) => {
    if (val) {
      errors.value = {}
      form.grupoId = props.defaultGroupId || props.grupos[0]?.id || ''
      const initDay = props.defaultDay || 'MONDAY'
      form.slots = [
        { dias: [initDay], horaInicio: '16:00', horaFin: '18:00' }
      ]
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
  if (!form.grupoId) errors.value.grupoId = 'Selecciona un grupo.'
  if (!form.slots || !form.slots.length) {
    errors.value.slots = 'Agrega al menos un bloque de horario.'
  } else {
    form.slots.forEach((s, idx) => {
      if (!s.dias || !s.dias.length) errors.value[`slot_${idx}_dias`] = 'Selecciona al menos un día.'
      if (!s.horaInicio) errors.value[`slot_${idx}_inicio`] = 'Hora de inicio requerida.'
      if (!s.horaFin) errors.value[`slot_${idx}_fin`] = 'Hora de fin requerida.'
      if (s.horaInicio && s.horaFin && s.horaFin <= s.horaInicio) {
        errors.value[`slot_${idx}_fin`] = 'La hora de fin debe ser posterior a la de inicio.'
      }

      // Check conflict with other groups taught by the same teacher
      const teacherConflict = checkTeacherSlotConflict(s)
      if (teacherConflict) {
        errors.value[`slot_${idx}_conflict`] = teacherConflict
      }
    })
  }
  return Object.keys(errors.value).length === 0
}

function handleSubmit() {
  if (!validate()) return
  emit('save', {
    grupoId: form.grupoId,
    slots: form.slots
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
        <h3>Programar Horarios de Clases</h3>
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
          <!-- Information notice on schedule compatibility -->
          <div class="info-notice-card" style="margin-bottom: 14px;">
            <Info :size="18" class="notice-icon" />
            <p>
              <strong>Regla de compatibilidad:</strong> Distintos docentes pueden dar clases a la misma hora (incluso en diferentes grupos de la misma disciplina). Lo único no permitido es que un mismo docente tenga clases simultáneas en más de un grupo.
            </p>
          </div>

          <div class="field">
            <label>Grupo / Taller Cultural *</label>
            <select
              v-model="form.grupoId"
              :class="{ 'has-error': errors.grupoId }"
            >
              <option value="">Selecciona un grupo</option>
              <option
                v-for="g in grupos"
                :key="g.id"
                :value="g.id"
              >
                {{ g.curso || g.nombreCurso || 'Taller' }} - {{ g.nombreGrupo }} ({{ g.categoria || 'General' }})
              </option>
            </select>
            <span v-if="errors.grupoId" class="error-text">{{ errors.grupoId }}</span>
          </div>

          <!-- Docente info banner if assigned -->
          <div v-if="activeTeacherForGroup" class="context-banner" style="margin-bottom: 14px;">
            <UserCheck :size="16" />
            <span>
              Docente instructor del grupo: <strong>{{ activeTeacherForGroup.nombre }} {{ activeTeacherForGroup.apellidoPaterno || '' }}</strong>
              <template v-if="activeTeacherForGroup.especialidad"> &bull; {{ activeTeacherForGroup.especialidad }}</template>
            </span>
          </div>

          <div class="schedule-batch-container">
            <div
              v-for="(slot, idx) in form.slots"
              :key="idx"
              class="schedule-slot-card"
            >
              <div class="slot-card-header">
                <div class="slot-badge">
                  <CalendarDays :size="15" />
                  <span>Bloque de Horario #{{ idx + 1 }}</span>
                </div>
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

              <!-- Presets chips -->
              <div class="slot-presets">
                <span class="preset-label">Atajos rápidos:</span>
                <button
                  type="button"
                  class="preset-chip"
                  :class="{ active: isPresetActive(slot, 'MWF'), selected: isPresetActive(slot, 'MWF') }"
                  @click="applySlotPreset(slot, 'MWF')"
                >
                  Lun, Mié, Vie
                </button>
                <button
                  type="button"
                  class="preset-chip"
                  :class="{ active: isPresetActive(slot, 'TTH'), selected: isPresetActive(slot, 'TTH') }"
                  @click="applySlotPreset(slot, 'TTH')"
                >
                  Mar, Jue
                </button>
                <button
                  type="button"
                  class="preset-chip"
                  :class="{ active: isPresetActive(slot, 'WEEKDAYS'), selected: isPresetActive(slot, 'WEEKDAYS') }"
                  @click="applySlotPreset(slot, 'WEEKDAYS')"
                >
                  Lun a Vie
                </button>
                <button
                  type="button"
                  class="preset-chip"
                  :class="{ active: isPresetActive(slot, 'WEEKEND'), selected: isPresetActive(slot, 'WEEKEND') }"
                  @click="applySlotPreset(slot, 'WEEKEND')"
                >
                  Sáb y Dom
                </button>
                <button
                  type="button"
                  class="preset-chip"
                  :class="{ active: isPresetActive(slot, 'SAT'), selected: isPresetActive(slot, 'SAT') }"
                  @click="applySlotPreset(slot, 'SAT')"
                >
                  Sábados
                </button>
              </div>

              <!-- Day selector pills -->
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

              <!-- Conflict error indicator -->
              <div
                v-if="errors[`slot_${idx}_conflict`]"
                class="field"
                style="margin-top: 6px;"
              >
                <div style="background: #fef2f2; border: 1px solid #fca5a5; color: #b91c1c; padding: 8px 12px; border-radius: 6px; font-size: 12px; display: flex; align-items: flex-start; gap: 8px;">
                  <AlertCircle :size="16" style="flex-shrink: 0; margin-top: 1px;" />
                  <span>{{ errors[`slot_${idx}_conflict`] }}</span>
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
                  Se programarán <strong>{{ countTotalSessions(form.slots) }} sesión(es)</strong> en la base de datos en una sola operación.
                </span>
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
            {{ isSaving ? 'Guardando...' : 'Guardar Todos los Horarios' }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>
