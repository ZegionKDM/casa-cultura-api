<script setup>
import { ref } from 'vue'
import {
  X,
  Sparkles,
  Plus,
  Trash2,
  Check,
  BookOpen
} from 'lucide-vue-next'
import { useEspecialidades, formatSpecialty } from '../composables/useEspecialidades.js'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['close', 'specialty-added'])

const { especialidadesList, addEspecialidad, removeEspecialidad } = useEspecialidades()

const newSpecialtyInput = ref('')
const error = ref('')
const successMsg = ref('')

function handleFormatInput() {
  if (newSpecialtyInput.value) {
    newSpecialtyInput.value = formatSpecialty(newSpecialtyInput.value)
  }
}

function handleAdd() {
  error.value = ''
  successMsg.value = ''

  const raw = newSpecialtyInput.value.trim()
  if (!raw) {
    error.value = 'Escribe el nombre de la especialidad.'
    return
  }

  const formatted = formatSpecialty(raw)
  const alreadyExists = especialidadesList.value.some(
    e => e.toLowerCase() === formatted.toLowerCase()
  )

  if (alreadyExists) {
    error.value = `La especialidad "${formatted}" ya está en la lista.`
    return
  }

  addEspecialidad(formatted)
  emit('specialty-added', formatted)
  successMsg.value = `Especialidad "${formatted}" agregada exitosamente.`
  newSpecialtyInput.value = ''

  setTimeout(() => {
    successMsg.value = ''
  }, 3000)
}

async function handleRemove(item) {
  const confirmed = await confirmAction({
    title: 'Eliminar Especialidad',
    message: `¿Eliminar la especialidad "${item}" del catálogo rápido?`,
    confirmText: 'Eliminar',
    cancelText: 'Cancelar',
    variant: 'danger'
  })
  if (!confirmed) return
  removeEspecialidad(item)
}
</script>

<template>
  <div
    v-if="show"
    class="modal-backdrop"
    @click.self="emit('close')"
  >
    <div class="modal-card">
      <div class="modal-header">
        <div class="modal-header-with-icon">
          <div class="header-icon-box">
            <Sparkles :size="20" />
          </div>
          <div>
            <h3>Especialidades Culturales</h3>
            <p class="modal-subtitle">Gestiona las disciplinas artísticas y técnicas para los docentes</p>
          </div>
        </div>
        <button
          class="modal-close"
          @click="emit('close')"
        >
          <X :size="20" />
        </button>
      </div>

      <div class="modal-body">
        <!-- Add Specialty Form -->
        <div class="add-specialty-card">
          <label>Nueva Especialidad Cultural</label>
          <div class="input-with-button-row">
            <input
              v-model="newSpecialtyInput"
              type="text"
              maxlength="100"
              placeholder="Ej. Artes plásticas, Danza folclórica..."
              @blur="handleFormatInput"
              @keyup.enter="handleAdd"
            />
            <button
              type="button"
              class="primary-button"
              @click="handleAdd"
            >
              <Plus :size="16" />
              Agregar
            </button>
          </div>
          <span class="input-hint">El formato se ajusta automáticamente respetando la primera letra mayúscula.</span>
          <span v-if="error" class="error-text">{{ error }}</span>
          <span v-if="successMsg" class="success-text">{{ successMsg }}</span>
        </div>

        <!-- Available Specialties List -->
        <div class="specialties-list-header">
          <span>Especialidades Disponibles ({{ especialidadesList.length }})</span>
        </div>

        <div class="specialties-chips-wrap">
          <div
            v-for="esp in especialidadesList"
            :key="esp"
            class="specialty-chip-item"
          >
            <BookOpen :size="14" class="chip-icon" />
            <span class="chip-text">{{ esp }}</span>
            <button
              type="button"
              class="chip-delete-btn"
              title="Quitar especialidad"
              @click="handleRemove(esp)"
            >
              <Trash2 :size="13" />
            </button>
          </div>
        </div>
      </div>

      <div class="modal-footer">
        <button
          type="button"
          class="btn-primary"
          @click="emit('close')"
        >
          <Check :size="16" />
          Listo
        </button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.modal-header-with-icon {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-icon-box {
  width: 38px;
  height: 38px;
  border-radius: 8px;
  background: #ede9fe;
  color: #6d28d9;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.modal-subtitle {
  margin: 2px 0 0;
  font-size: 11.5px;
  color: #64748b;
}

.add-specialty-card {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 14px;
  margin-bottom: 16px;
}

.add-specialty-card label {
  font-size: 12px;
  font-weight: 700;
  color: #1e293b;
  margin-bottom: 6px;
  display: block;
}

.input-with-button-row {
  display: flex;
  gap: 8px;
}

.input-with-button-row input {
  flex: 1;
}

.input-hint {
  font-size: 11px;
  color: #64748b;
  display: block;
  margin-top: 5px;
}

.success-text {
  font-size: 11.5px;
  color: #15803d;
  font-weight: 600;
  display: block;
  margin-top: 5px;
}

.specialties-list-header {
  font-size: 12px;
  font-weight: 700;
  color: #475569;
  margin-bottom: 8px;
}

.specialties-chips-wrap {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  max-height: 240px;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 4px;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  background: #ffffff;
}

.specialty-chip-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 10px;
  background: #f1f5f9;
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  font-size: 12px;
  color: #1e293b;
  font-weight: 500;
}

.chip-icon {
  color: #4051a3;
}

.chip-delete-btn {
  background: transparent;
  border: none;
  cursor: pointer;
  color: #94a3b8;
  display: flex;
  align-items: center;
  padding: 2px;
  border-radius: 4px;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.chip-delete-btn:hover {
  color: #ef4444;
  background: #fee2e2;
}
</style>
