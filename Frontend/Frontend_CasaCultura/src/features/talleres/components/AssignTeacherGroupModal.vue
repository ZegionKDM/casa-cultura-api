<script setup>
import { reactive, watch, ref } from 'vue'
import { X, Users } from 'lucide-vue-next'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import MultiTeacherPicker from './MultiTeacherPicker.vue'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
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
  }
})

const emit = defineEmits(['close', 'save'])

const form = reactive({
  grupoId: '',
  nombreGrupo: '',
  docenteIds: [],
  fechaInicio: new Date().toISOString().slice(0, 10),
  fechaFin: ''
})

const initialTeacherIds = ref([])
const errors = ref({})

function isFormDirty() {
  const current = [...(form.docenteIds || [])].sort().join(',')
  const initial = [...(initialTeacherIds.value || [])].sort().join(',')
  return current !== initial
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => emit('close')
)

function extractTeacherIds(g) {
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
  () => [props.show, props.group],
  ([show, g]) => {
    if (show && g) {
      const ids = extractTeacherIds(g)
      form.grupoId = g.id
      form.nombreGrupo = `${props.courseName ? props.courseName + ' - ' : ''}${g.nombreGrupo || ''}`
      form.docenteIds = [...ids]
      initialTeacherIds.value = [...ids]
      form.fechaInicio = g.asignacionActual?.fechaInicio || new Date().toISOString().slice(0, 10)
      form.fechaFin = g.asignacionActual?.fechaFin || ''
      errors.value = {}
    }
  },
  { immediate: true }
)

function validate() {
  errors.value = {}
  if (!form.grupoId) errors.value.grupoId = 'El grupo es obligatorio.'
  if (!form.fechaInicio) errors.value.fechaInicio = 'La fecha de inicio es requerida.'
  if (form.fechaInicio && form.fechaFin && form.fechaFin < form.fechaInicio) {
    errors.value.fechaFin = 'La fecha de fin debe ser posterior a la de inicio.'
  }
  return Object.keys(errors.value).length === 0
}

function handleSubmit() {
  if (!validate()) return
  emit('save', {
    grupoId: Number(form.grupoId),
    docenteIds: [...form.docenteIds],
    fechaInicio: form.fechaInicio,
    fechaFin: form.fechaFin || null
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
        <h3>Docentes a Cargo: {{ form.nombreGrupo }}</h3>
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
            <Users :size="18" />
            <span>Gestionando equipo docente de: <strong>{{ form.nombreGrupo }}</strong></span>
          </div>

          <div class="field">
            <MultiTeacherPicker
              v-model="form.docenteIds"
              :docentes="docentes"
              label="Docentes asignados al grupo (puedes asignar 3 o más)"
              helper-text="Agrega o quita docentes dinámicamente. No se permiten duplicados en el mismo grupo."
              :disabled="isSaving"
            />
          </div>

          <div class="form-grid-2" style="margin-top: 14px;">
            <div class="field">
              <label>Fecha de Inicio de Asignación *</label>
              <input
                v-model="form.fechaInicio"
                type="date"
                :class="{ 'has-error': errors.fechaInicio }"
              />
              <span v-if="errors.fechaInicio" class="error-text">{{ errors.fechaInicio }}</span>
            </div>
            <div class="field">
              <label>Fecha de Fin (Opcional)</label>
              <input
                v-model="form.fechaFin"
                type="date"
                :class="{ 'has-error': errors.fechaFin }"
              />
              <span v-if="errors.fechaFin" class="error-text">{{ errors.fechaFin }}</span>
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
            {{ isSaving ? 'Guardando...' : 'Guardar Docentes del Grupo' }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>
