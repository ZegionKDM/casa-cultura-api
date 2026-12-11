<script setup>
import { reactive, watch, ref } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import { confirmAction } from '../../../composables/useConfirmDialog.js'
import { formatAgeCategoryLabel } from '../../../utils/mediaUrl.js'
import {
  X,
  Tag,
  Plus,
  PencilLine,
  Trash2,
  Check,
  RotateCcw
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
  }
})

const emit = defineEmits(['close', 'save', 'create', 'update', 'delete'])

const editingId = ref(null)
const form = reactive({
  nombre: '',
  edadMinima: '',
  edadMaxima: ''
})

const errors = ref({})

function resetForm() {
  editingId.value = null
  form.nombre = ''
  form.edadMinima = ''
  form.edadMaxima = ''
  errors.value = {}
}

function isFormDirty() {
  return Boolean(
    form.nombre.trim() ||
    String(form.edadMinima).trim() !== '' ||
    String(form.edadMaxima).trim() !== ''
  )
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => {
    resetForm()
    emit('close')
  }
)

watch(
  () => props.show,
  (val) => {
    if (val) {
      resetForm()
    }
  }
)

function startEdit(cat) {
  editingId.value = cat.id
  form.nombre = cat.nombre || ''
  form.edadMinima = cat.edadMinima !== null && cat.edadMinima !== undefined ? String(cat.edadMinima) : ''
  form.edadMaxima = cat.edadMaxima !== null && cat.edadMaxima !== undefined ? String(cat.edadMaxima) : ''
  errors.value = {}
}

function cancelEdit() {
  resetForm()
}

function parseAge(value) {
  if (value === '' || value === null || value === undefined) return null
  const num = Number(value)
  return Number.isInteger(num) ? num : NaN
}

function validate() {
  errors.value = {}
  const trimmedName = (form.nombre || '').trim()
  if (!trimmedName) {
    errors.value.nombre = 'El nombre de la categoría es obligatorio.'
  } else {
    const duplicate = (props.categorias || []).some(
      (cat) => cat.id !== editingId.value && String(cat.nombre || '').trim().toLowerCase() === trimmedName.toLowerCase()
    )
    if (duplicate) {
      errors.value.nombre = `Ya existe una categoría llamada "${trimmedName}".`
    }
  }

  const minAge = parseAge(form.edadMinima)
  const maxAge = parseAge(form.edadMaxima)

  if (minAge === null) {
    errors.value.edadMinima = 'Ingresa la edad mínima.'
  } else if (Number.isNaN(minAge) || minAge < 0 || minAge > 120) {
    errors.value.edadMinima = 'Debe ser un número entero entre 0 y 120.'
  }

  if (maxAge === null) {
    errors.value.edadMaxima = 'Ingresa la edad máxima.'
  } else if (Number.isNaN(maxAge) || maxAge < 0 || maxAge > 120) {
    errors.value.edadMaxima = 'Debe ser un número entero entre 0 y 120.'
  }

  if (
    minAge !== null &&
    maxAge !== null &&
    !Number.isNaN(minAge) &&
    !Number.isNaN(maxAge) &&
    minAge > maxAge
  ) {
    errors.value.edadMaxima = 'La edad máxima debe ser mayor o igual a la edad mínima.'
  }

  return Object.keys(errors.value).length === 0
}

function handleSubmit() {
  if (!validate()) return
  const payload = {
    nombre: form.nombre.trim(),
    edadMinima: Number(form.edadMinima),
    edadMaxima: Number(form.edadMaxima)
  }

  if (editingId.value !== null) {
    emit('update', { id: editingId.value, ...payload })
  } else {
    emit('create', payload)
    emit('save', payload)
  }
  resetForm()
}

async function handleDelete(cat) {
  const confirmed = await confirmAction({
    title: 'Eliminar Categoría de Edad',
    message: `¿Deseas eliminar la categoría "${formatAgeCategoryLabel(cat)}"?\n\nSi la categoría está asignada a grupos activos, el sistema impedirá su eliminación.`,
    confirmText: 'Eliminar',
    cancelText: 'Cancelar',
    variant: 'danger'
  })
  if (!confirmed) return
  if (editingId.value === cat.id) {
    resetForm()
  }
  emit('delete', cat)
}
</script>

<template>
  <div
    v-if="show"
    class="modal-backdrop"
    @mousedown="handleBackdropMouseDown"
    @mouseup="handleBackdropMouseUp"
  >
    <div class="modal-card modal-card-category">
      <div class="modal-header">
        <div class="modal-header-with-icon">
          <div class="header-icon-box">
            <Tag :size="20" />
          </div>
          <div>
            <h3>Categorías de Edad</h3>
            <p class="modal-subtitle">Administra rangos de edad para clasificar los grupos de talleres</p>
          </div>
        </div>
        <button
          class="modal-close"
          type="button"
          aria-label="Cerrar modal"
          @click="handleCloseAttempt"
        >
          <X :size="20" />
        </button>
      </div>

      <div class="modal-body">
        <!-- Create / Edit Form Card -->
        <form class="add-category-card" @submit.prevent="handleSubmit">
          <div class="card-section-header">
            <label>{{ editingId !== null ? 'Editando Categoría de Edad' : 'Nueva Categoría de Edad' }}</label>
            <button
              v-if="editingId !== null"
              type="button"
              class="btn-cancel-inline"
              :disabled="isSaving"
              @click="cancelEdit"
            >
              <RotateCcw :size="13" />
              Cancelar edición
            </button>
          </div>

          <div class="category-form-grid">
            <div class="field-compact field-name">
              <label for="cat-nombre">Nombre *</label>
              <input
                id="cat-nombre"
                v-model="form.nombre"
                type="text"
                maxlength="100"
                placeholder="Ej. Infantil, Juvenil, Adultos"
                :class="{ 'has-error': errors.nombre }"
                @input="delete errors.nombre"
              />
              <span v-if="errors.nombre" class="error-text">{{ errors.nombre }}</span>
            </div>

            <div class="field-compact">
              <label for="cat-min">Edad mín. *</label>
              <input
                id="cat-min"
                v-model="form.edadMinima"
                type="number"
                min="0"
                max="120"
                step="1"
                placeholder="6"
                :class="{ 'has-error': errors.edadMinima }"
                @input="delete errors.edadMinima"
              />
              <span v-if="errors.edadMinima" class="error-text">{{ errors.edadMinima }}</span>
            </div>

            <div class="field-compact">
              <label for="cat-max">Edad máx. *</label>
              <input
                id="cat-max"
                v-model="form.edadMaxima"
                type="number"
                min="0"
                max="120"
                step="1"
                placeholder="12"
                :class="{ 'has-error': errors.edadMaxima }"
                @input="delete errors.edadMaxima"
              />
              <span v-if="errors.edadMaxima" class="error-text">{{ errors.edadMaxima }}</span>
            </div>
          </div>

          <div class="category-form-footer">
            <span class="input-hint">
              Se mostrará en selectores de talleres como:
              <strong>{{ form.nombre.trim() ? formatAgeCategoryLabel({ nombre: form.nombre.trim(), edadMinima: form.edadMinima === '' ? null : Number(form.edadMinima), edadMaxima: form.edadMaxima === '' ? null : Number(form.edadMaxima) }) : 'Infantil (6 - 12 años)' }}</strong>
            </span>
            <button
              type="submit"
              class="primary-button btn-category-submit"
              :disabled="isSaving"
            >
              <Check v-if="editingId !== null" :size="15" />
              <Plus v-else :size="15" />
              {{ isSaving ? 'Guardando...' : (editingId !== null ? 'Guardar cambios' : 'Agregar') }}
            </button>
          </div>
        </form>

        <!-- Available Categories List -->
        <div class="categories-list-header">
          <span>Categorías Disponibles ({{ categorias.length }})</span>
        </div>

        <div v-if="categorias.length > 0" class="categories-chips-wrap">
          <div
            v-for="cat in categorias"
            :key="cat.id"
            class="category-chip-item"
            :class="{ 'is-editing': editingId === cat.id }"
          >
            <Tag :size="13" class="chip-icon" />
            <span class="chip-text">{{ formatAgeCategoryLabel(cat) }}</span>
            <div class="chip-actions">
              <button
                type="button"
                class="chip-action-btn chip-edit-btn"
                title="Editar categoría"
                :disabled="isSaving"
                @click="startEdit(cat)"
              >
                <PencilLine :size="13" />
              </button>
              <button
                type="button"
                class="chip-action-btn chip-delete-btn"
                title="Eliminar categoría"
                :disabled="isSaving"
                @click="handleDelete(cat)"
              >
                <Trash2 :size="13" />
              </button>
            </div>
          </div>
        </div>
        <div v-else class="categories-empty-state">
          Aún no hay categorías de edad registradas. Agrega la primera arriba.
        </div>
      </div>

      <div class="modal-footer">
        <button
          type="button"
          class="btn-primary"
          @click="handleCloseAttempt"
        >
          <Check :size="16" />
          Listo
        </button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.modal-card-category {
  max-width: 650px;
}

.modal-header-with-icon {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-icon-box {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  background: var(--accent-soft-bg, #eef2ff);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  color: var(--accent-soft-text, #4051a3);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.modal-subtitle {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--text-secondary, #64748b);
}

.add-category-card {
  background: var(--surface-subtle, #f8fafc);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 12px;
  padding: 18px;
  margin-bottom: 18px;
}

.card-section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 14px;
}

.card-section-header > label {
  font-size: 13px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
  margin: 0;
}

.btn-cancel-inline {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  background: var(--surface-bg, #ffffff);
  border: 1px solid var(--border-color, #cbd5e1);
  color: var(--text-secondary, #475569);
  border-radius: 8px;
  padding: 5px 10px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 150ms ease, color 150ms ease, border-color 150ms ease;
}

.btn-cancel-inline:hover:not(:disabled) {
  background: var(--accent-soft-bg, #eef2ff);
  border-color: var(--accent-soft-border, #c7d2fe);
  color: var(--accent-soft-text, #4051a3);
}

.category-form-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.85fr) minmax(0, 0.95fr) minmax(0, 0.95fr);
  gap: 14px;
  align-items: start;
}

.field-compact {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.field-compact label {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-primary, #334155);
  line-height: 1.25;
}

.field-compact input {
  width: 100%;
  height: 42px;
  padding: 0 12px;
  box-sizing: border-box;
  border: 1.5px solid var(--border-color, #cbd5e1);
  border-radius: 10px;
  background: var(--surface-bg, #ffffff);
  color: var(--text-primary, #0f172a);
  font-size: 13.5px;
  font-family: inherit;
  outline: none;
  appearance: none;
  -webkit-appearance: none;
  transition: border-color 0.18s ease, box-shadow 0.18s ease, background-color 0.18s ease;
}

.field-compact input::placeholder {
  color: var(--text-muted, #94a3b8);
}

.field-compact input:hover:not(:focus):not(.has-error) {
  border-color: var(--accent-soft-border, #94a3b8);
}

.field-compact input:focus {
  border-color: var(--accent-primary, #4051a3);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--accent-primary, #4051a3) 18%, transparent);
}

.field-compact input.has-error {
  border-color: #ef4444;
  box-shadow: 0 0 0 3px rgba(239, 68, 68, 0.12);
}

.category-form-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid var(--border-color, #e2e8f0);
  flex-wrap: wrap;
}

.input-hint {
  font-size: 12px;
  color: var(--text-secondary, #64748b);
  flex: 1;
  min-width: 220px;
  line-height: 1.45;
}

.input-hint strong {
  color: var(--text-primary, #0f172a);
  font-weight: 700;
}

.btn-category-submit {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 40px;
  padding: 0 18px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
  flex-shrink: 0;
}

.categories-list-header {
  font-size: 12.5px;
  font-weight: 700;
  color: var(--text-secondary, #475569);
  margin-bottom: 10px;
}

.categories-chips-wrap {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  max-height: 240px;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 12px;
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 10px;
  background: var(--surface-bg, #ffffff);
}

.category-chip-item {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 6px 10px;
  background: var(--surface-subtle, #f1f5f9);
  border: 1px solid var(--border-color, #cbd5e1);
  border-radius: 8px;
  font-size: 12.5px;
  color: var(--text-primary, #1e293b);
  font-weight: 500;
  transition: border-color 150ms ease, background-color 150ms ease;
}

.category-chip-item.is-editing {
  background: var(--accent-soft-bg, #eef2ff);
  border-color: var(--accent-primary, #4051a3);
  color: var(--accent-soft-text, #312e81);
}

.chip-icon {
  color: var(--accent-primary, #4051a3);
  flex-shrink: 0;
}

.chip-actions {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  margin-left: 2px;
}

.chip-action-btn {
  background: transparent;
  border: none;
  cursor: pointer;
  color: var(--text-secondary, #64748b);
  display: flex;
  align-items: center;
  padding: 4px;
  border-radius: 6px;
  transition: background-color 150ms ease, color 150ms ease;
}

.chip-edit-btn:hover:not(:disabled) {
  color: var(--accent-primary, #4338ca);
  background: var(--accent-soft-bg, #e0e7ff);
}

.chip-delete-btn:hover:not(:disabled) {
  color: #ef4444;
  background: rgba(239, 68, 68, 0.14);
}

.categories-empty-state {
  padding: 18px;
  border: 1px dashed var(--border-color, #cbd5e1);
  border-radius: 10px;
  text-align: center;
  font-size: 12.5px;
  color: var(--text-secondary, #64748b);
  background: var(--surface-subtle, #f8fafc);
}

/* Ajustes dedicados para tema Oscuro y Salmón */
:global([data-theme="dark"]) .field-compact input {
  background: #0f172a;
  border-color: #334155;
  color: #f8fafc;
}

:global([data-theme="dark"]) .field-compact input:focus {
  border-color: #6366f1;
  box-shadow: 0 0 0 3px rgba(99, 102, 241, 0.25);
}

:global([data-theme="dark"]) .add-category-card {
  background: #1e293b;
  border-color: #334155;
}

:global([data-theme="dark"]) .categories-chips-wrap {
  background: #0f172a;
  border-color: #334155;
}

:global([data-theme="dark"]) .category-chip-item {
  background: #1e293b;
  border-color: #334155;
  color: #e2e8f0;
}

:global([data-theme="salmon"]) .field-compact input {
  background: #ffffff;
  border-color: #e5b8c3;
  color: #4a0616;
}

:global([data-theme="salmon"]) .field-compact input:focus {
  border-color: #9e1232;
  box-shadow: 0 0 0 3px rgba(158, 18, 50, 0.15);
}

@media (max-width: 640px) {
  .add-category-card {
    padding: 14px;
  }

  .category-form-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 12px;
  }

  .field-name {
    grid-column: 1 / -1;
  }

  .category-form-footer {
    flex-direction: column;
    align-items: stretch;
  }

  .btn-category-submit {
    width: 100%;
  }
}
</style>
