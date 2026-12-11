<script setup>
import { computed, ref } from 'vue'
import { Plus, X, UserCheck, Users } from 'lucide-vue-next'

const props = defineProps({
  modelValue: {
    type: Array,
    default: () => []
  },
  docentes: {
    type: Array,
    default: () => []
  },
  label: {
    type: String,
    default: 'Docentes asignados al grupo'
  },
  helperText: {
    type: String,
    default: 'Puedes asignar múltiples docentes (3 o más) a este grupo sin duplicados.'
  },
  disabled: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['update:modelValue'])

const pendingTeacherId = ref('')
const duplicateHint = ref('')

const normalizedIds = computed(() => {
  const seen = new Set()
  const out = []
  for (const id of props.modelValue || []) {
    const num = Number(id)
    if (!Number.isNaN(num) && num > 0 && !seen.has(num)) {
      seen.add(num)
      out.push(num)
    }
  }
  return out
})

const selectedTeachers = computed(() => {
  return normalizedIds.value.map((id) => {
    const found = (props.docentes || []).find((d) => Number(d.id) === id)
    if (found) return found
    return { id, nombre: `Docente #${id}`, apellidoPaterno: '', especialidad: 'Docente' }
  })
})

const availableTeachers = computed(() => {
  const selectedSet = new Set(normalizedIds.value)
  return (props.docentes || []).filter((d) => !selectedSet.has(Number(d.id)))
})

function formatTeacherName(d) {
  return `${d.nombre || ''} ${d.apellidoPaterno || ''} ${d.apellidoMaterno || ''}`.trim() || `Docente #${d.id}`
}

function addTeacher() {
  duplicateHint.value = ''
  if (!pendingTeacherId.value) return
  const numId = Number(pendingTeacherId.value)
  if (normalizedIds.value.includes(numId)) {
    duplicateHint.value = 'Este docente ya está agregado al grupo.'
    return
  }
  emit('update:modelValue', [...normalizedIds.value, numId])
  pendingTeacherId.value = ''
}

function removeTeacher(id) {
  duplicateHint.value = ''
  emit('update:modelValue', normalizedIds.value.filter((item) => item !== Number(id)))
}
</script>

<template>
  <div class="multi-teacher-picker">
    <div class="picker-header-row">
      <label class="picker-label">
        <Users :size="14" />
        <span>{{ label }}</span>
        <span class="picker-count-badge">{{ selectedTeachers.length }}</span>
      </label>
    </div>

    <div class="picker-add-row">
      <select
        v-model="pendingTeacherId"
        class="picker-select"
        :disabled="disabled || availableTeachers.length === 0"
        aria-label="Seleccionar docente para agregar"
      >
        <option value="">
          {{ availableTeachers.length > 0 ? 'Selecciona un docente para agregar...' : 'Todos los docentes disponibles ya están agregados' }}
        </option>
        <option
          v-for="d in availableTeachers"
          :key="d.id"
          :value="d.id"
        >
          {{ formatTeacherName(d) }} ({{ d.especialidad || 'General' }})
        </option>
      </select>

      <button
        type="button"
        class="picker-add-btn"
        :disabled="disabled || !pendingTeacherId"
        @click="addTeacher"
      >
        <Plus :size="15" />
        <span>Agregar</span>
      </button>
    </div>

    <p v-if="duplicateHint" class="error-text">{{ duplicateHint }}</p>
    <p v-else-if="helperText" class="picker-helper">{{ helperText }}</p>

    <div v-if="selectedTeachers.length > 0" class="selected-teachers-list">
      <div
        v-for="doc in selectedTeachers"
        :key="doc.id"
        class="selected-teacher-chip"
      >
        <div class="chip-avatar">
          {{ (doc.nombre || 'D').charAt(0).toUpperCase() }}
        </div>
        <div class="chip-meta">
          <strong>{{ formatTeacherName(doc) }}</strong>
          <small>{{ doc.especialidad || 'Docente de Taller' }}</small>
        </div>
        <button
          type="button"
          class="chip-remove-btn"
          title="Quitar docente del grupo"
          :disabled="disabled"
          @click="removeTeacher(doc.id)"
        >
          <X :size="14" />
        </button>
      </div>
    </div>

    <div v-else class="picker-empty">
      <UserCheck :size="15" />
      <span>Sin docentes seleccionados todavía. Puedes agregar uno o varios docentes arriba.</span>
    </div>
  </div>
</template>

<style scoped>
.multi-teacher-picker {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px 14px;
  border-radius: 10px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-subtle, #f8fafc);
}

.picker-header-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.picker-label {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 700;
  color: var(--text-primary, #1e293b);
  margin: 0;
}

.picker-count-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #4051a3);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
}

.picker-add-row {
  display: flex;
  gap: 8px;
  align-items: stretch;
}

.picker-select {
  flex: 1;
  min-width: 0;
  height: 40px;
  padding: 0 12px;
  border: 1.5px solid var(--border-color, #cbd5e1);
  border-radius: 9px;
  background: var(--surface-bg, #ffffff);
  color: var(--text-primary, #0f172a);
  font-size: 13px;
  font-family: inherit;
  outline: none;
  transition: border-color 0.18s ease, box-shadow 0.18s ease;
}

.picker-select:focus {
  border-color: var(--accent-primary, #4051a3);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--accent-primary, #4051a3) 16%, transparent);
}

.picker-add-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  height: 40px;
  padding: 0 14px;
  border-radius: 9px;
  border: none;
  background: var(--accent-primary, #4051a3);
  color: #ffffff;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  transition: background-color 0.15s ease, opacity 0.15s ease;
}

.picker-add-btn:hover:not(:disabled) {
  background: var(--accent-primary-hover, #313f82);
}

.picker-add-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.picker-helper {
  margin: 0;
  font-size: 11.5px;
  color: var(--text-secondary, #64748b);
}

.selected-teachers-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 2px;
}

.selected-teacher-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 8px 6px 10px;
  border-radius: 9px;
  background: var(--surface-bg, #ffffff);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  max-width: 100%;
}

.chip-avatar {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #4051a3);
  font-size: 11.5px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.chip-meta {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.25;
}

.chip-meta strong {
  font-size: 12.5px;
  color: var(--text-primary, #0f172a);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.chip-meta small {
  font-size: 11px;
  color: var(--text-secondary, #64748b);
}

.chip-remove-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border-radius: 6px;
  border: none;
  background: transparent;
  color: var(--text-secondary, #64748b);
  cursor: pointer;
  flex-shrink: 0;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.chip-remove-btn:hover:not(:disabled) {
  background: rgba(239, 68, 68, 0.14);
  color: #dc2626;
}

.picker-empty {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-radius: 8px;
  border: 1px dashed var(--border-color, #cbd5e1);
  font-size: 12px;
  color: var(--text-secondary, #64748b);
  background: var(--surface-bg, #ffffff);
}

:global([data-theme="dark"]) .multi-teacher-picker {
  background: #1e293b;
  border-color: #334155;
}

:global([data-theme="dark"]) .picker-select,
:global([data-theme="dark"]) .selected-teacher-chip,
:global([data-theme="dark"]) .picker-empty {
  background: #0f172a;
  border-color: #334155;
  color: #f8fafc;
}

@media (max-width: 560px) {
  .picker-add-row {
    flex-direction: column;
  }

  .picker-add-btn {
    width: 100%;
  }
}
</style>
