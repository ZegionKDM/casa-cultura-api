<script setup>
import { reactive, watch, ref } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import { formatAgeCategoryLabel } from '../../../utils/mediaUrl.js'
import MultiTeacherPicker from './MultiTeacherPicker.vue'
import {
  X,
  BookOpen,
  Clock,
  CalendarDays,
  Trash2,
  Plus,
  Sparkles,
  Info,
  Check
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
  isSaving: {
    type: Boolean,
    default: false
  },
  course: {
    type: Object,
    default: null
  },
  group: {
    type: Object,
    default: null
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

function isFormDirty() {
  return Boolean(form.nombreGrupo.trim() || (form.docenteIds && form.docenteIds.length > 0))
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => emit('close')
)

const form = reactive({
  grupoId: null,
  cursoId: '',
  ofertaId: '',
  nombreCurso: '',
  nombreGrupo: '',
  categoriaId: '',
  docenteIds: [],
  agregarHorarioInicial: true,
  slots: [
    { dias: ['MONDAY', 'WEDNESDAY', 'FRIDAY'], horaInicio: '16:00', horaFin: '17:30' }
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

function extractGroupTeacherIds(g) {
  if (!g) return []
  const ids = new Set()
  if (Array.isArray(g.docentesAsignados)) {
    g.docentesAsignados.forEach((d) => {
      if (d?.id) ids.add(Number(d.id))
    })
  }
  if (Array.isArray(g.docenteIds)) {
    g.docenteIds.forEach((id) => {
      if (id) ids.add(Number(id))
    })
  }
  if (Array.isArray(g.docentes)) {
    g.docentes.forEach((d) => {
      if (d?.id) ids.add(Number(d.id))
    })
  }
  if (g.docenteAsignado?.id) {
    ids.add(Number(g.docenteAsignado.id))
  }
  return Array.from(ids)
}

watch(
  () => [props.show, props.course, props.group, props.mode],
  ([show, c, g, mode]) => {
    if (!show) return
    if (mode === 'edit' && g) {
      Object.assign(form, {
        grupoId: g.id,
        cursoId: c?.id || g.cursoId || '',
        ofertaId: g.ofertaId || c?.ofertaActual?.id || c?.ofertas?.[0]?.id || '',
        nombreCurso: c?.nombre || g.nombreCurso || g.curso || '',
        nombreGrupo: g.nombreGrupo || '',
        categoriaId: g.categoriaId || props.categorias[0]?.id || '',
        docenteIds: extractGroupTeacherIds(g),
        agregarHorarioInicial: false,
        slots: []
      })
      errors.value = {}
      return
    }

    if (c) {
      let ofertaId = c.ofertaActual?.id || ''
      if (!ofertaId && c.ofertas?.length > 0) {
        ofertaId = c.ofertas[0].id
      }

      Object.assign(form, {
        grupoId: null,
        cursoId: c.id,
        ofertaId: ofertaId,
        nombreCurso: c.nombre,
        nombreGrupo: `Grupo ${String.fromCharCode(65 + (c.grupos?.length || 0))}`,
        categoriaId: props.categorias[0]?.id || '',
        docenteIds: [],
        agregarHorarioInicial: true,
        slots: [
          { dias: ['MONDAY', 'WEDNESDAY', 'FRIDAY'], horaInicio: '16:00', horaFin: '17:30' }
        ]
      })
      errors.value = {}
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

function validate() {
  errors.value = {}
  if (!form.nombreGrupo?.trim()) errors.value.nombreGrupo = 'El nombre del grupo es obligatorio.'
  if (!form.categoriaId) errors.value.categoriaId = 'Selecciona una categoría de edad.'
  if (props.mode === 'create' && form.agregarHorarioInicial) {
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
    mode: props.mode,
    docenteIds: [...(form.docenteIds || [])]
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
        <h3>
          {{ mode === 'edit' ? `Editar Grupo: ${form.nombreGrupo || form.nombreCurso}` : `Agregar Grupo a Taller: ${form.nombreCurso}` }}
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
          <div class="context-banner">
            <BookOpen :size="18" />
            <span>
              {{ mode === 'edit' ? 'Editando grupo del taller:' : 'Agregando grupo para el taller:' }}
              <strong>{{ form.nombreCurso }}</strong>
            </span>
          </div>

          <div class="form-grid-2">
            <div class="field">
              <label>Nombre del Grupo *</label>
              <input
                v-model="form.nombreGrupo"
                type="text"
                maxlength="100"
                placeholder="Ej. Grupo B - Jóvenes y Adultos"
                :class="{ 'has-error': errors.nombreGrupo }"
              />
              <span v-if="errors.nombreGrupo" class="error-text">{{ errors.nombreGrupo }}</span>
            </div>

            <div class="field">
              <label>Categoría de Edad *</label>
              <select
                v-model="form.categoriaId"
                :class="{ 'has-error': errors.categoriaId }"
              >
                <option value="">Selecciona una categoría</option>
                <option
                  v-for="cat in categorias"
                  :key="cat.id"
                  :value="cat.id"
                >
                  {{ formatAgeCategoryLabel(cat) }}
                </option>
              </select>
              <span v-if="errors.categoriaId" class="error-text">{{ errors.categoriaId }}</span>
            </div>
          </div>

          <div class="field" style="margin-top: 10px;">
            <MultiTeacherPicker
              v-model="form.docenteIds"
              :docentes="docentes"
              label="Docentes / Instructores a cargo (Opcional — soporta 3 o más)"
              :disabled="isSaving"
            />
          </div>

          <div v-if="mode === 'create'" class="checkbox-field-box">
            <label class="custom-checkbox">
              <input
                v-model="form.agregarHorarioInicial"
                type="checkbox"
              />
              <span class="checkmark"></span>
              <span class="checkbox-label-text">
                <strong>Programar horarios para este grupo</strong> (Permite múltiples días y bloques)
              </span>
            </label>
          </div>

                    <template v-if="mode === 'create' && form.agregarHorarioInicial">
            <div class="info-notice-card" style="margin-bottom: 12px;">
              <Info :size="16" class="notice-icon" />
              <p>
                <strong>Regla de compatibilidad:</strong> Distintos docentes pueden dar clases a la misma hora (incluso en diferentes grupos de la misma disciplina). Lo único no permitido es que un mismo docente tenga clases simultáneas.
              </p>
            </div>
            <div class="schedule-batch-container">
              <div class="batch-title-row">
                <span class="subform-title"><Clock :size="15" /> Horarios de Clase del Nuevo Grupo</span>
              </div>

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
                    :class="{ active: isPresetActive(slot, 'SAT'), selected: isPresetActive(slot, 'SAT') }"
                    @click="applySlotPreset(slot, 'SAT')"
                  >
                    Sábados
                  </button>
                  <button
                    type="button"
                    class="preset-chip"
                    :class="{ active: isPresetActive(slot, 'WEEKEND'), selected: isPresetActive(slot, 'WEEKEND') }"
                    @click="applySlotPreset(slot, 'WEEKEND')"
                  >
                    Fin de Semana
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
              </div>

              <!-- Add another slot button & summary -->
              <div class="schedule-batch-footer">
                <button
                  type="button"
                  class="btn-add-slot"
                  @click="addSlot"
                >
                  <Plus :size="16" />
                  <span>Agregar otro bloque de horario</span>
                </button>

                <div class="batch-summary-info">
                  <Sparkles :size="16" />
                  <span>
                    Se programarán <strong>{{ countTotalSessions(form.slots) }} sesión(es)</strong> en la base de datos para este grupo.
                  </span>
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
            {{ isSaving ? 'Guardando...' : (mode === 'edit' ? 'Guardar Cambios' : 'Crear Grupo') }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>
