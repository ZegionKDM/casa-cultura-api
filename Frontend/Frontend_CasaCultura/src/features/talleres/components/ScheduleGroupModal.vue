<script setup>
import { reactive, watch, ref, computed } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import {
  X,
  Clock,
  CalendarDays,
  Trash2,
  Plus,
  Sparkles,
  Info,
  AlertCircle,
  UserCheck,
  Check,
  Pencil
} from 'lucide-vue-next'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  mode: {
    type: String,
    default: 'create' // 'create' | 'edit'
  },
  editingSchedule: {
    type: Object,
    default: null
  },
  isSaving: {
    type: Boolean,
    default: false
  },
  group: {
    type: Object,
    default: null
  },
  courseName: {
    type: String,
    default: ''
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
  grupos: {
    type: Array,
    default: () => []
  }
})

const emit = defineEmits(['close', 'save', 'update'])

const isEditMode = computed(() => props.mode === 'edit' && Boolean(props.editingSchedule?.id))

function isFormDirty() {
  return false
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => emit('close')
)

const form = reactive({
  grupoId: '',
  nombreGrupo: '',
  slots: [
    { dias: ['MONDAY', 'WEDNESDAY', 'FRIDAY'], horaInicio: '16:00', horaFin: '17:30' }
  ]
})

const editForm = reactive({
  id: null,
  dia: 'MONDAY',
  horaInicio: '16:00',
  horaFin: '17:30'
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

const dayOrderMap = {
  MONDAY: 1,
  TUESDAY: 2,
  WEDNESDAY: 3,
  THURSDAY: 4,
  FRIDAY: 5,
  SATURDAY: 6,
  SUNDAY: 7
}

const presetDaysMap = {
  MWF: ['MONDAY', 'WEDNESDAY', 'FRIDAY'],
  TTH: ['TUESDAY', 'THURSDAY'],
  WEEKDAYS: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'],
  WEEKEND: ['SATURDAY', 'SUNDAY'],
  SAT: ['SATURDAY']
}

function formatDayLabel(dayKey) {
  return weekDaysList.find(w => w.key === String(dayKey || '').toUpperCase())?.label || dayKey
}

function formatTimeHM(t) {
  if (!t) return ''
  return String(t).substring(0, 5)
}

function normalizeTimeSec(t) {
  if (!t) return ''
  const s = String(t).trim()
  return s.length === 5 ? `${s}:00` : s.substring(0, 8)
}

function formatTeacherName(doc) {
  if (!doc) return 'Docente'
  if (doc.nombreCompleto) return doc.nombreCompleto
  return `${doc.nombre || ''} ${doc.apellidoPaterno || ''} ${doc.apellidoMaterno || ''}`.trim() || 'Docente'
}

// Resolve ALL teachers assigned to a given groupId (from grupo_docentes + asignacionesDocentes)
function getTeacherIdsForGroup(groupId, groupObj = null) {
  const gId = Number(groupId)
  if (!gId) return []
  const ids = new Set()

  const candidate = groupObj || (props.grupos || []).find(g => Number(g.id) === gId)
  if (candidate) {
    ;(candidate.docenteIds || []).forEach(id => {
      if (id != null) ids.add(Number(id))
    })
    ;(candidate.docentes || []).forEach(d => {
      if (d?.id != null) ids.add(Number(d.id))
    })
    ;(candidate.docentesAsignados || []).forEach(d => {
      if (d?.id != null) ids.add(Number(d.id))
    })
  }

  ;(props.asignacionesDocentes || []).forEach(a => {
    if (Number(a.grupoId) === gId && a.activo !== false && a.docenteId != null) {
      ids.add(Number(a.docenteId))
    }
  })

  return Array.from(ids)
}

const activeTeachersForGroup = computed(() => {
  if (!form.grupoId) return []
  const ids = getTeacherIdsForGroup(form.grupoId, props.group)
  return ids.map(id => {
    const full = (props.docentes || []).find(d => Number(d.id) === id)
    if (full) return full
    const fromGroup = (props.group?.docentesAsignados || props.group?.docentes || []).find(d => Number(d.id) === id)
    if (fromGroup) return fromGroup
    const fromAsig = (props.asignacionesDocentes || []).find(a => Number(a.docenteId) === id)
    return {
      id,
      nombreCompleto: fromAsig?.docente || fromAsig?.nombreDocente || `Docente #${id}`
    }
  })
})

const existingGroupSchedules = computed(() => {
  const gId = Number(form.grupoId)
  if (!gId) return []
  const fromProp = (props.horarios || []).filter(h => Number(h.grupoId) === gId)
  const source = fromProp.length > 0 ? fromProp : (props.group?.horariosList || [])
  return [...source].sort((a, b) => {
    const da = dayOrderMap[String(a.dia || '').toUpperCase()] || 99
    const db = dayOrderMap[String(b.dia || '').toUpperCase()] || 99
    if (da !== db) return da - db
    return formatTimeHM(a.horaInicio).localeCompare(formatTimeHM(b.horaInicio))
  })
})

function checkSameGroupConflict(dia, horaInicio, horaFin, ignoreScheduleId = null) {
  if (!dia || !horaInicio || !horaFin) return null
  const sStart = normalizeTimeSec(horaInicio)
  const sEnd = normalizeTimeSec(horaFin)
  const conflict = existingGroupSchedules.value.find(h => {
    if (ignoreScheduleId != null && Number(h.id) === Number(ignoreScheduleId)) return false
    if (String(h.dia).toUpperCase() !== String(dia).toUpperCase()) return false
    const hStart = normalizeTimeSec(h.horaInicio)
    const hEnd = normalizeTimeSec(h.horaFin)
    return sStart < hEnd && sEnd > hStart
  })
  if (conflict) {
    return `El grupo "${form.nombreGrupo}" ya cuenta con un horario el ${formatDayLabel(dia)} de ${formatTimeHM(conflict.horaInicio)} a ${formatTimeHM(conflict.horaFin)} que se empalma con ${formatTimeHM(horaInicio)} - ${formatTimeHM(horaFin)}.`
  }
  return null
}

function checkTeacherConflictForSession(dia, horaInicio, horaFin, ignoreScheduleId = null) {
  if (!activeTeachersForGroup.value.length || !dia || !horaInicio || !horaFin) {
    return null
  }
  const currentGroupId = Number(form.grupoId)
  const sStart = normalizeTimeSec(horaInicio)
  const sEnd = normalizeTimeSec(horaFin)

  for (const teacher of activeTeachersForGroup.value) {
    const teacherId = Number(teacher.id)
    const otherGroupIds = new Set()

    ;(props.grupos || []).forEach(g => {
      if (Number(g.id) === currentGroupId) return
      const gTeacherIds = getTeacherIdsForGroup(g.id, g)
      if (gTeacherIds.includes(teacherId)) {
        otherGroupIds.add(Number(g.id))
      }
    })

    ;(props.asignacionesDocentes || []).forEach(a => {
      if (Number(a.docenteId) === teacherId && a.activo !== false && Number(a.grupoId) !== currentGroupId) {
        otherGroupIds.add(Number(a.grupoId))
      }
    })

    if (!otherGroupIds.size) continue

    const conflict = (props.horarios || []).find(h => {
      if (ignoreScheduleId != null && Number(h.id) === Number(ignoreScheduleId)) return false
      if (!otherGroupIds.has(Number(h.grupoId))) return false
      if (String(h.dia).toUpperCase() !== String(dia).toUpperCase()) return false
      const hStart = normalizeTimeSec(h.horaInicio)
      const hEnd = normalizeTimeSec(h.horaFin)
      return sStart < hEnd && sEnd > hStart
    })

    if (conflict) {
      const grp = (props.grupos || []).find(g => Number(g.id) === Number(conflict.grupoId))
      const grpName = grp ? (grp.nombreGrupo || grp.curso) : `Grupo #${conflict.grupoId}`
      return `Conflicto de horario: El docente ${formatTeacherName(teacher)} ya tiene clase el ${formatDayLabel(dia)} de ${formatTimeHM(conflict.horaInicio)} a ${formatTimeHM(conflict.horaFin)} en el grupo "${grpName}". Un mismo docente no puede impartir clases simultáneas en dos grupos.`
    }
  }
  return null
}

function checkSlotConflicts(slot, slotIndex) {
  if (!slot.horaInicio || !slot.horaFin || !slot.dias?.length) return null
  for (const dia of slot.dias) {
    const sameGroupError = checkSameGroupConflict(dia, slot.horaInicio, slot.horaFin, null)
    if (sameGroupError) return sameGroupError

    // Internal overlap across blocks in the same modal
    const sStart = normalizeTimeSec(slot.horaInicio)
    const sEnd = normalizeTimeSec(slot.horaFin)
    for (let i = 0; i < slotIndex; i++) {
      const prev = form.slots[i]
      if (!prev?.dias?.includes(dia) || !prev.horaInicio || !prev.horaFin) continue
      const pStart = normalizeTimeSec(prev.horaInicio)
      const pEnd = normalizeTimeSec(prev.horaFin)
      if (sStart < pEnd && sEnd > pStart) {
        return `Conflicto interno: se especificó más de un horario simultáneo para el ${formatDayLabel(dia)} (${formatTimeHM(slot.horaInicio)} - ${formatTimeHM(slot.horaFin)}).`
      }
    }

    const teacherError = checkTeacherConflictForSession(dia, slot.horaInicio, slot.horaFin, null)
    if (teacherError) return teacherError
  }
  return null
}

function syncModalState() {
  errors.value = {}
  if (props.group) {
    form.grupoId = props.group.id
    form.nombreGrupo = props.group.nombreGrupo || 'Grupo'
  }
  if (props.mode === 'edit' && props.editingSchedule) {
    editForm.id = props.editingSchedule.id
    editForm.dia = String(props.editingSchedule.dia || 'MONDAY').toUpperCase()
    editForm.horaInicio = formatTimeHM(props.editingSchedule.horaInicio) || '16:00'
    editForm.horaFin = formatTimeHM(props.editingSchedule.horaFin) || '17:30'
  } else {
    editForm.id = null
    form.slots = [
      { dias: ['MONDAY', 'WEDNESDAY', 'FRIDAY'], horaInicio: '16:00', horaFin: '17:30' }
    ]
  }
}

watch(
  [() => props.show, () => props.group, () => props.mode, () => props.editingSchedule],
  ([show]) => {
    if (show) {
      syncModalState()
    }
  },
  { immediate: true }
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

function validateEdit() {
  errors.value = {}
  if (!form.grupoId) errors.value.grupoId = 'El grupo es obligatorio.'
  if (!editForm.dia) errors.value.edit_dia = 'Selecciona un día.'
  if (!editForm.horaInicio) errors.value.edit_inicio = 'Hora de inicio requerida.'
  if (!editForm.horaFin) errors.value.edit_fin = 'Hora de fin requerida.'
  if (editForm.horaInicio && editForm.horaFin && editForm.horaFin <= editForm.horaInicio) {
    errors.value.edit_fin = 'La hora de fin debe ser posterior a la de inicio.'
  }

  if (!errors.value.edit_dia && !errors.value.edit_inicio && !errors.value.edit_fin) {
    const sameGroupError = checkSameGroupConflict(editForm.dia, editForm.horaInicio, editForm.horaFin, editForm.id)
    if (sameGroupError) {
      errors.value.edit_conflict = sameGroupError
    } else {
      const teacherError = checkTeacherConflictForSession(editForm.dia, editForm.horaInicio, editForm.horaFin, editForm.id)
      if (teacherError) {
        errors.value.edit_conflict = teacherError
      }
    }
  }
  return Object.keys(errors.value).length === 0
}

function validateCreate() {
  errors.value = {}
  if (!form.grupoId) errors.value.grupoId = 'El grupo es obligatorio.'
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

      if (!errors.value[`slot_${idx}_dias`] && !errors.value[`slot_${idx}_inicio`] && !errors.value[`slot_${idx}_fin`]) {
        const conflict = checkSlotConflicts(s, idx)
        if (conflict) {
          errors.value[`slot_${idx}_conflict`] = conflict
        }
      }
    })
  }
  return Object.keys(errors.value).length === 0
}

function handleSubmit() {
  if (isEditMode.value) {
    if (!validateEdit()) return
    emit('update', {
      id: editForm.id,
      grupoId: Number(form.grupoId),
      dia: editForm.dia,
      horaInicio: editForm.horaInicio,
      horaFin: editForm.horaFin
    })
    return
  }

  if (!validateCreate()) return
  emit('save', {
    grupoId: Number(form.grupoId),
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
        <h3 class="modal-title-flex">
          <Pencil v-if="isEditMode" :size="18" />
          <Clock v-else :size="18" />
          <span>{{ isEditMode ? `Editar Horario: ${form.nombreGrupo}` : `Programar Horarios: ${form.nombreGrupo}` }}</span>
        </h3>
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
              <strong>Regla de compatibilidad:</strong> Un mismo taller puede tener varios grupos en el mismo horario si los docentes asignados son distintos. Solo se bloquea que un mismo grupo o un mismo docente tenga dos sesiones empalmadas.
            </p>
          </div>

          <div class="context-banner">
            <Clock :size="18" />
            <span>
              {{ isEditMode ? 'Editando sesión de horario de:' : 'Agregando nuevos horarios para:' }}
              <strong>{{ form.nombreGrupo }}</strong>
            </span>
            <span v-if="courseName"> ({{ courseName }})</span>
          </div>

          <!-- Docentes info banner if assigned (supports multiple teachers) -->
          <div
            v-if="activeTeachersForGroup.length > 0"
            class="context-banner teacher-context-banner"
          >
            <UserCheck :size="16" />
            <span>
              {{ activeTeachersForGroup.length === 1 ? 'Docente a cargo:' : 'Docentes a cargo:' }}
              <strong>{{ activeTeachersForGroup.map(formatTeacherName).join(', ') }}</strong>
            </span>
          </div>

          <!-- Existing schedules reference box -->
          <div
            v-if="existingGroupSchedules.length > 0"
            class="existing-schedules-ref"
            data-testid="existing-schedules-reference"
          >
            <div class="existing-ref-header">
              <CalendarDays :size="14" />
              <span>Horarios actuales de este grupo ({{ existingGroupSchedules.length }}):</span>
            </div>
            <div class="existing-ref-chips">
              <span
                v-for="item in existingGroupSchedules"
                :key="item.id"
                class="existing-ref-chip"
                :class="{ 'is-editing': isEditMode && Number(item.id) === Number(editForm.id) }"
              >
                <strong>{{ formatDayLabel(item.dia) }}:</strong>
                {{ formatTimeHM(item.horaInicio) }} - {{ formatTimeHM(item.horaFin) }}
                <em v-if="isEditMode && Number(item.id) === Number(editForm.id)" class="editing-pill-tag">Editando</em>
              </span>
            </div>
          </div>

          <!-- MODE: EDIT SINGLE SCHEDULE -->
          <div v-if="isEditMode" class="schedule-slot-card" data-testid="edit-schedule-form">
            <div class="slot-card-header">
              <div class="slot-badge">
                <Pencil :size="14" />
                <span>Sesión #{{ editForm.id }}</span>
              </div>
            </div>

            <div class="slot-days-selector">
              <label>Día de la sesión *</label>
              <div class="days-pills-row">
                <button
                  v-for="d in weekDaysList"
                  :key="d.key"
                  type="button"
                  class="day-pill-btn"
                  :class="{
                    active: editForm.dia === d.key,
                    selected: editForm.dia === d.key
                  }"
                  @click="editForm.dia = d.key"
                >
                  <span class="pill-day-label">{{ d.short }}</span>
                  <span class="pill-day-full">{{ d.label }}</span>
                  <span v-if="editForm.dia === d.key" class="pill-check-indicator"><Check :size="11" :stroke-width="3" /></span>
                </button>
              </div>
              <span v-if="errors.edit_dia" class="error-text">{{ errors.edit_dia }}</span>
            </div>

            <div class="form-grid-2">
              <div class="field">
                <label>Hora de Inicio *</label>
                <input
                  v-model="editForm.horaInicio"
                  type="time"
                  data-testid="edit-hora-inicio"
                  :class="{ 'has-error': errors.edit_inicio }"
                />
                <span v-if="errors.edit_inicio" class="error-text">{{ errors.edit_inicio }}</span>
              </div>

              <div class="field">
                <label>Hora de Fin *</label>
                <input
                  v-model="editForm.horaFin"
                  type="time"
                  data-testid="edit-hora-fin"
                  :class="{ 'has-error': errors.edit_fin }"
                />
                <span v-if="errors.edit_fin" class="error-text">{{ errors.edit_fin }}</span>
              </div>
            </div>

            <div
              v-if="errors.edit_conflict"
              class="field"
              style="margin-top: 6px;"
            >
              <div class="schedule-conflict-alert" role="alert">
                <AlertCircle :size="16" style="flex-shrink: 0; margin-top: 1px;" />
                <span>{{ errors.edit_conflict }}</span>
              </div>
            </div>
          </div>

          <!-- MODE: CREATE BATCH SCHEDULES -->
          <div v-else class="schedule-batch-container" data-testid="create-schedule-form">
            <div
              v-for="(slot, idx) in form.slots"
              :key="idx"
              class="schedule-slot-card"
            >
              <div class="slot-card-header">
                <div class="slot-badge">
                  <CalendarDays :size="15" />
                  <span>Nuevo Bloque de Horario #{{ idx + 1 }}</span>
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
                <div class="schedule-conflict-alert" role="alert">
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
                  Se agregarán <strong>{{ countTotalSessions(form.slots) }} sesión(es)</strong> nueva(s) a este grupo.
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
            {{ isSaving ? 'Guardando...' : (isEditMode ? 'Guardar Cambios' : 'Agregar Horarios') }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>

<style scoped>
.modal-title-flex {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.teacher-context-banner {
  margin-top: 10px;
  margin-bottom: 12px;
  background: rgba(16, 185, 129, 0.1);
  border-color: rgba(16, 185, 129, 0.3);
  color: var(--text-primary, #166534);
}

.existing-schedules-ref {
  margin: 12px 0 14px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--surface-subtle, #f8fafc);
  border: 1px solid var(--border-color, #e2e8f0);
}

.existing-ref-header {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary, #475569);
  margin-bottom: 8px;
}

.existing-ref-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.existing-ref-chip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 9px;
  border-radius: 999px;
  background: var(--surface-bg, #ffffff);
  border: 1px solid var(--border-color, #cbd5e1);
  font-size: 11.5px;
  color: var(--text-primary, #1e293b);
}

.existing-ref-chip.is-editing {
  background: var(--accent-soft-bg, #eef2ff);
  border-color: var(--accent-primary, #4f46e5);
  color: var(--accent-soft-text, #3730a3);
}

.editing-pill-tag {
  font-style: normal;
  font-size: 10px;
  font-weight: 700;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--accent-primary, #4f46e5);
  color: #ffffff;
}

.schedule-conflict-alert {
  background: rgba(239, 68, 68, 0.1);
  border: 1px solid rgba(239, 68, 68, 0.35);
  color: #dc2626;
  padding: 8px 12px;
  border-radius: 8px;
  font-size: 12px;
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

:global([data-theme="dark"]) .schedule-conflict-alert {
  background: rgba(239, 68, 68, 0.16);
  border-color: rgba(248, 113, 113, 0.4);
  color: #fca5a5;
}
</style>
