<script setup>
import { ref, computed, watch } from 'vue'
import QRCode from 'qrcode'
import {
  Printer,
  X,
  User,
  CheckSquare,
  Square,
  Upload,
  RotateCcw,
  Info,
  Calendar,
  Layers,
  Search,
  CheckCircle2,
  AlertCircle,
  Loader2
} from 'lucide-vue-next'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import { confirmAction } from '../../../composables/useConfirmDialog.js'
import { useToast } from '../../../composables/useToast.js'
import {
  useDocumentTemplates,
  hasStoredUserSession,
  isCurrentUserSuperAdmin
} from '../composables/useDocumentTemplates.js'
import {
  FACTORY_CREDENTIAL_TEMPLATE_DEFAULTS,
  createFactoryCredentialSettings,
  getDefaultVigencia
} from '../constants/documentTemplateDefaults.js'
import { buildCredentialsPrintDocument, printIsolatedHtml } from '../../../utils/printDocument.js'
import { resolveMediaUrl } from '../../../utils/mediaUrl.js'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  alumnos: {
    type: Array,
    default: () => []
  },
  canManageDesign: {
    type: Boolean,
    default: false
  },
  initialSelectedIds: {
    type: Array,
    default: null
  }
})

const emit = defineEmits(['close'])

const paperSize = ref(FACTORY_CREDENTIAL_TEMPLATE_DEFAULTS.paperSize) // 'letter' (8 por hoja) | 'legal' (10 por hoja)
const selectedVigencia = ref('')
const selectedAlumnoIds = ref([])
const qrMap = ref({})
const qrPayloadByStudentId = ref({})
const filterSearch = ref('')
const isPrinting = ref(false)
const templateFeedback = ref(null) // { type: 'success' | 'error', text: string }

const { showToast } = useToast()

const {
  credencialTemplateUrl,
  isSavingTemplate,
  loadTemplates,
  uploadTemplate,
  resetTemplate
} = useDocumentTemplates()

const activeBgUrl = computed(() => credencialTemplateUrl.value)
const isSuperAdminAllowed = computed(
  () => props.canManageDesign && (!hasStoredUserSession() || isCurrentUserSuperAdmin())
)

const { handleBackdropMouseDown, handleBackdropMouseUp } = useUnsavedChangesModal(
  () => false,
  () => emit('close')
)

function initializeSelection() {
  if (Array.isArray(props.initialSelectedIds) && props.initialSelectedIds.length > 0) {
    const validIds = new Set(props.alumnos.map((a) => a.id))
    const matched = props.initialSelectedIds.filter((id) => validIds.has(id))
    selectedAlumnoIds.value = matched.length > 0 ? [...matched] : [...props.initialSelectedIds]
  } else {
    selectedAlumnoIds.value = props.alumnos.map((a) => a.id)
  }
}

watch(
  () => props.show,
  (val) => {
    if (val) {
      templateFeedback.value = null
      filterSearch.value = ''
      selectedVigencia.value = getDefaultVigencia()
      initializeSelection()
      generateAllQrs()
      loadTemplates()
    }
  },
  { immediate: true }
)

watch(
  () => props.initialSelectedIds,
  () => {
    if (props.show) {
      initializeSelection()
    }
  }
)

watch(
  () => props.alumnos,
  () => {
    if (props.show) {
      generateAllQrs()
    }
  },
  { deep: true }
)

async function generateAllQrs() {
  const newQrMap = { ...qrMap.value }
  const nextPayloads = { ...qrPayloadByStudentId.value }
  for (const alumno of props.alumnos) {
    const payload = String(alumno.qrCredential || alumno.matricula || '').trim()
    if (!payload) {
      newQrMap[alumno.id] = ''
      nextPayloads[alumno.id] = ''
      continue
    }
    if (newQrMap[alumno.id] && nextPayloads[alumno.id] === payload) continue
    try {
      newQrMap[alumno.id] = await QRCode.toDataURL(payload, {
        width: 160,
        margin: 1,
        color: {
          dark: '#0f172a',
          light: '#ffffff'
        }
      })
      nextPayloads[alumno.id] = payload
    } catch (err) {
      console.error('Error generando QR para alumno', alumno.id, err)
      newQrMap[alumno.id] = ''
    }
  }
  qrMap.value = newQrMap
  qrPayloadByStudentId.value = nextPayloads
}

const filteredAlumnos = computed(() => {
  const q = filterSearch.value.trim().toLowerCase()
  if (!q) return props.alumnos
  return props.alumnos.filter((a) => {
    const fullName = `${a.nombre} ${a.apellidoPaterno || ''} ${a.apellidoMaterno || ''}`.toLowerCase()
    const mat = (a.matricula || '').toLowerCase()
    return fullName.includes(q) || mat.includes(q)
  })
})

const selectedIdSet = computed(() => new Set(selectedAlumnoIds.value))

const selectedAlumnosList = computed(() => {
  return props.alumnos.filter((a) => selectedIdSet.value.has(a.id))
})

const allSelected = computed(
  () => props.alumnos.length > 0 && selectedAlumnosList.value.length === props.alumnos.length
)

const cardsPerPage = computed(() => (paperSize.value === 'letter' ? 8 : 10))

const pages = computed(() => {
  const list = selectedAlumnosList.value
  const size = cardsPerPage.value
  const result = []
  for (let i = 0; i < list.length; i += size) {
    result.push(list.slice(i, i + size))
  }
  return result
})

function isSelected(id) {
  return selectedIdSet.value.has(id)
}

function toggleSelectAll() {
  if (allSelected.value) {
    selectedAlumnoIds.value = []
  } else {
    selectedAlumnoIds.value = props.alumnos.map((a) => a.id)
  }
}

function deselectAll() {
  selectedAlumnoIds.value = []
}

function selectAll() {
  selectedAlumnoIds.value = props.alumnos.map((a) => a.id)
}

function toggleStudent(id) {
  const idx = selectedAlumnoIds.value.indexOf(id)
  if (idx > -1) {
    selectedAlumnoIds.value.splice(idx, 1)
  } else {
    selectedAlumnoIds.value.push(id)
  }
}

async function handleCustomBgUpload(event) {
  if (!isSuperAdminAllowed.value) return
  const input = event.target
  const file = input?.files?.[0]
  if (!file) return

  templateFeedback.value = null
  try {
    await uploadTemplate('credencial', file)
    const msg = 'Diseño de credencial guardado y aplicado para todos los usuarios.'
    templateFeedback.value = { type: 'success', text: msg }
    showToast(msg, 'success')
  } catch (err) {
    const msg = err?.message || 'No se pudo subir el diseño personalizado.'
    templateFeedback.value = { type: 'error', text: msg }
    showToast(msg, 'error')
  } finally {
    if (input) input.value = ''
  }
}

async function handleResetCredentialDesign() {
  if (!isSuperAdminAllowed.value || isSavingTemplate.value) return

  const confirmed = await confirmAction({
    title: 'Restaurar diseño original de Credencial',
    message:
      'Se perderán las modificaciones actuales de la plantilla de credencial (fondo personalizado, formato de hoja y vigencia) y se volverá al diseño oficial de fábrica. La plantilla de diploma no se verá afectada. ¿Deseas continuar?',
    confirmText: 'Sí, restaurar diseño',
    cancelText: 'Cancelar',
    variant: 'warning'
  })
  if (!confirmed) return

  templateFeedback.value = null
  try {
    await resetTemplate('credencial')
    const factoryDefaults = createFactoryCredentialSettings()
    paperSize.value = factoryDefaults.paperSize
    selectedVigencia.value = factoryDefaults.selectedVigencia

    const msg = 'Diseño original de credencial restaurado correctamente.'
    templateFeedback.value = { type: 'success', text: msg }
    showToast(msg, 'success')
  } catch (err) {
    const msg = err?.message || 'No se pudo restablecer el diseño original de credencial.'
    templateFeedback.value = { type: 'error', text: msg }
    showToast(msg, 'error')
  }
}

async function handlePrint() {
  if (selectedAlumnosList.value.length === 0 || isPrinting.value) return
  isPrinting.value = true
  try {
    const missingQr = selectedAlumnosList.value.some((a) => !qrMap.value[a.id])
    if (missingQr) {
      await generateAllQrs()
    }
    const doc = buildCredentialsPrintDocument({
      pages: pages.value,
      paperSize: paperSize.value,
      selectedVigencia: selectedVigencia.value,
      customBgUrl: activeBgUrl.value,
      qrMap: qrMap.value
    })
    await printIsolatedHtml(doc)
  } finally {
    isPrinting.value = false
  }
}
</script>

<template>
  <div
    v-if="show"
    class="modal-backdrop batch-print-backdrop"
    @mousedown="handleBackdropMouseDown"
    @mouseup="handleBackdropMouseUp"
  >
    <div class="modal-card batch-modal-card">
      <!-- HEADER -->
      <div class="modal-header">
        <div class="header-title">
          <Layers :size="22" class="header-icon" />
          <div>
            <h3>Impresión de Credenciales QR en Plantilla</h3>
            <span class="header-sub">
              Selecciona 1 o varios alumnos e imprime a tamaño real CR80 (85.6 × 54 mm) en Hoja Carta u Oficio
            </span>
          </div>
        </div>
        <button
          class="close-btn"
          type="button"
          aria-label="Cerrar modal"
          @click="emit('close')"
        >
          <X :size="18" />
        </button>
      </div>

      <!-- CONTROLS BAR -->
      <div class="batch-controls-bar">
        <!-- Paper Size Choice -->
        <div class="control-group">
          <label>Formato de Hoja:</label>
          <div class="segmented-control">
            <button
              type="button"
              class="segment-btn"
              :class="{ active: paperSize === 'letter' }"
              @click="paperSize = 'letter'"
            >
              <strong>Tamaño Carta</strong>
              <span>8 por hoja (2 × 4)</span>
            </button>
            <button
              type="button"
              class="segment-btn"
              :class="{ active: paperSize === 'legal' }"
              @click="paperSize = 'legal'"
            >
              <strong>Tamaño Oficio</strong>
              <span>10 por hoja (2 × 5)</span>
            </button>
          </div>
        </div>

        <!-- Vigencia Selector -->
        <div class="control-group">
          <label>Vigencia Oficial:</label>
          <div class="vigencia-input-row">
            <Calendar :size="15" class="input-icon" />
            <select v-model="selectedVigencia" class="select-vigencia">
              <option value="Ciclo 2026-A">Ciclo 2026-A (Primer Semestre)</option>
              <option value="Ciclo 2026-B">Ciclo 2026-B (Segundo Semestre)</option>
              <option value="Ciclo 2027-A">Ciclo 2027-A</option>
              <option value="Ciclo 2027-B">Ciclo 2027-B</option>
            </select>
          </div>
        </div>

        <!-- Custom Background Template (ONLY SUPER ADMIN) -->
        <div v-if="isSuperAdminAllowed" class="control-group" data-testid="credential-design-controls">
          <label>Plantilla de Credencial:</label>
          <div class="custom-bg-actions">
            <label
              class="btn-upload-template"
              :class="{ disabled: isSavingTemplate }"
            >
              <Loader2 v-if="isSavingTemplate" :size="14" class="spin-icon" />
              <Upload v-else :size="14" />
              <span>{{ activeBgUrl ? 'Cambiar Diseño' : 'Subir Diseño Propio' }}</span>
              <input
                type="file"
                accept="image/png, image/jpeg, image/webp"
                class="hidden-file-input"
                :disabled="isSavingTemplate"
                @change="handleCustomBgUpload"
              />
            </label>
            <button
              type="button"
              class="btn-reset-template"
              data-testid="reset-credential-design-btn"
              title="Restaurar diseño original de fábrica de la credencial"
              :disabled="isSavingTemplate"
              @click="handleResetCredentialDesign"
            >
              <RotateCcw :size="14" />
              <span>Restaurar diseño original</span>
            </button>
          </div>
        </div>

        <!-- Print Action Button -->
        <div class="control-group action-group">
          <button
            type="button"
            class="print-action-btn"
            :disabled="selectedAlumnosList.length === 0 || isPrinting"
            @click="handlePrint"
          >
            <Loader2 v-if="isPrinting" :size="18" class="spin-icon" />
            <Printer v-else :size="18" />
            <span>
              {{ isPrinting ? 'Preparando impresión...' : `Imprimir (${selectedAlumnosList.length} ${selectedAlumnosList.length === 1 ? 'credencial' : 'credenciales'})` }}
            </span>
          </button>
        </div>
      </div>

      <!-- Inline Template Feedback -->
      <div
        v-if="templateFeedback"
        class="template-feedback-banner"
        :class="templateFeedback.type"
      >
        <CheckCircle2 v-if="templateFeedback.type === 'success'" :size="15" />
        <AlertCircle v-else :size="15" />
        <span>{{ templateFeedback.text }}</span>
      </div>

      <!-- WORKBENCH: LEFT SELECTOR PANE + RIGHT PREVIEW VIEWPORT -->
      <div class="batch-workbench">
        <!-- STUDENT SELECTION SIDEBAR -->
        <aside class="student-selector-pane">
          <div class="selector-header">
            <div class="selector-title-row">
              <strong>Selección de Alumnos</strong>
              <span class="selection-counter-pill" data-testid="selection-counter">
                {{ selectedAlumnosList.length }} de {{ alumnos.length }} alumnos seleccionados &bull; {{ pages.length }} {{ pages.length === 1 ? 'hoja' : 'hojas' }}
              </span>
            </div>

            <div class="selector-search-box">
              <Search :size="14" class="selector-search-icon" />
              <input
                v-model="filterSearch"
                type="text"
                placeholder="Buscar por nombre o matrícula..."
                class="input-search-mini"
              />
            </div>

            <div class="selector-quick-actions">
              <button
                type="button"
                class="btn-select-action"
                :disabled="allSelected"
                @click="selectAll"
              >
                <CheckSquare :size="14" />
                <span>Seleccionar todos</span>
              </button>
              <button
                type="button"
                class="btn-select-action secondary"
                :disabled="selectedAlumnosList.length === 0"
                @click="deselectAll"
              >
                <Square :size="14" />
                <span>Deseleccionar todos</span>
              </button>
            </div>
          </div>

          <div class="student-checklist">
            <label
              v-for="alumno in filteredAlumnos"
              :key="alumno.id"
              class="student-check-item"
              :class="{ selected: isSelected(alumno.id) }"
            >
              <input
                type="checkbox"
                class="student-checkbox"
                :checked="isSelected(alumno.id)"
                @change="toggleStudent(alumno.id)"
              />
              <div class="student-check-info">
                <span class="student-check-name">
                  {{ `${alumno.nombre} ${alumno.apellidoPaterno || ''} ${alumno.apellidoMaterno || ''}`.trim() }}
                </span>
                <span class="student-check-mat">{{ alumno.matricula || `ALU-${alumno.id}` }}</span>
              </div>
            </label>

            <div v-if="filteredAlumnos.length === 0" class="empty-selector-list">
              No se encontraron alumnos con ese criterio.
            </div>
          </div>
        </aside>

        <!-- MAIN PREVIEW CONTAINER -->
        <div class="batch-preview-viewport" :class="paperSize">
          <div
            v-for="(pageCards, pageIndex) in pages"
            :key="pageIndex"
            class="printable-sheet"
            :class="paperSize"
          >
            <!-- On-screen helper label (never included in isolated print document) -->
            <div class="sheet-page-label">
              <span>
                Hoja {{ pageIndex + 1 }} de {{ pages.length }} &bull;
                {{ paperSize === 'letter' ? 'Tamaño Carta (2 × 4, máx. 8 credenciales)' : 'Tamaño Oficio (2 × 5, máx. 10 credenciales)' }}
              </span>
            </div>

            <div class="cards-grid" :class="paperSize">
              <div
                v-for="alumno in pageCards"
                :key="alumno.id"
                class="id-card"
                :class="{ 'has-custom-bg': Boolean(activeBgUrl) }"
              >
                <!-- Custom background as real <img> for 1:1 preview & print consistency -->
                <img
                  v-if="activeBgUrl"
                  :src="activeBgUrl"
                  alt=""
                  class="card-bg-img"
                />

                <!-- On-screen quick deselect button (never printed) -->
                <button
                  type="button"
                  class="card-deselect-btn"
                  title="Quitar de esta impresión"
                  @click.stop="toggleStudent(alumno.id)"
                >
                  <X :size="11" />
                </button>

                <!-- Cut guide marks -->
                <div class="cut-corner top-left"></div>
                <div class="cut-corner top-right"></div>
                <div class="cut-corner bottom-left"></div>
                <div class="cut-corner bottom-right"></div>

                <div class="card-layer">
                  <!-- Card Header -->
                  <div class="card-brand-header">
                    <div class="brand-left">
                      <span class="institution-name">CASA DE LA CULTURA</span>
                      <span class="institution-sub">Heroica Ciudad de Tlaxiaco</span>
                    </div>
                    <div class="brand-badge-tag">CREDENCIAL OFICIAL</div>
                  </div>

                  <!-- Card Content Body -->
                  <div class="card-main-body">
                    <div class="card-photo-box">
                      <img
                        v-if="resolveMediaUrl(alumno.fotoUrl)"
                        :src="resolveMediaUrl(alumno.fotoUrl)"
                        alt="Foto del alumno"
                        class="card-photo-img"
                      />
                      <div v-else class="card-photo-placeholder">
                        <User :size="28" />
                      </div>
                    </div>

                    <div class="card-qr-box">
                      <img
                        v-if="qrMap[alumno.id]"
                        :src="qrMap[alumno.id]"
                        alt="QR Alumno"
                        class="card-qr-img"
                      />
                      <span class="qr-label">QR SEGURO</span>
                    </div>

                    <div class="card-details">
                      <div class="student-name">
                        {{ `${alumno.nombre} ${alumno.apellidoPaterno || ''} ${alumno.apellidoMaterno || ''}`.trim() }}
                      </div>
                      <div class="detail-row">
                        <span class="detail-label">Matrícula:</span>
                        <strong class="detail-val matricula-val">{{ alumno.matricula || 'ALU-2026' }}</strong>
                      </div>
                      <div class="detail-row">
                        <span class="detail-label">Vigencia:</span>
                        <span class="detail-val">{{ selectedVigencia }}</span>
                      </div>
                      <div class="detail-row">
                        <span class="detail-label">Estatus:</span>
                        <span
                          class="status-pill-print"
                          :class="{ inactive: ['INACTIVO', 'BAJA'].includes(alumno.estado) }"
                        >
                          {{ ['INACTIVO', 'BAJA'].includes(alumno.estado) ? 'INACTIVO / BAJA' : 'ESTUDIANTE ACTIVO' }}
                        </span>
                      </div>
                    </div>
                  </div>

                  <!-- Card Footer Strip -->
                  <div class="card-footer-strip">
                    <span>Válida para talleres formativos y actividades culturales oficiales</span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <div v-if="pages.length === 0" class="empty-preview-message">
            <Info :size="32" />
            <p>Selecciona al menos un alumno en el panel izquierdo para previsualizar e imprimir.</p>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.batch-print-backdrop {
  position: fixed;
  inset: 0;
  z-index: 9999;
  background-color: rgba(15, 23, 42, 0.62);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  overflow: hidden;
  overscroll-behavior: contain;
}

.batch-modal-card {
  width: 96vw;
  max-width: 1360px;
  height: 94vh;
  background: #ffffff;
  border-radius: 14px;
  display: flex;
  flex-direction: column;
  box-shadow: 0 20px 45px rgba(0, 0, 0, 0.35);
  overflow: hidden;
}

.modal-header {
  padding: 14px 24px;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #f8fafc;
  flex-shrink: 0;
}

.header-title {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-icon {
  color: #4051a3;
}

.header-title h3 {
  font-size: 17px;
  font-weight: 700;
  color: #0f172a;
  margin: 0;
}

.header-sub {
  font-size: 12px;
  color: #64748b;
}

.close-btn {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
  background: #ffffff;
  color: #64748b;
  display: grid;
  place-items: center;
  cursor: pointer;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.close-btn:hover {
  background: #fee2e2;
  color: #dc2626;
  border-color: #fca5a5;
}

/* Controls Bar */
.batch-controls-bar {
  display: flex;
  align-items: flex-end;
  gap: 18px;
  padding: 12px 24px;
  background: #ffffff;
  border-bottom: 1px solid #e2e8f0;
  flex-wrap: wrap;
  flex-shrink: 0;
}

.control-group {
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.control-group > label {
  font-size: 11px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.05em;
  color: #475569;
}

.segmented-control {
  display: inline-flex;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  background: #f1f5f9;
  padding: 2px;
  gap: 2px;
}

.segment-btn {
  padding: 5px 12px;
  border: none;
  background: transparent;
  border-radius: 6px;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  align-items: center;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
  color: #64748b;
}

.segment-btn strong {
  font-size: 12px;
  font-weight: 700;
}

.segment-btn span {
  font-size: 10px;
}

.segment-btn.active {
  background: #ffffff;
  color: #4051a3;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.1);
}

.vigencia-input-row {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 7px 12px;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  background: #f8fafc;
}

.select-vigencia {
  border: none;
  background: transparent;
  font-size: 13px;
  font-weight: 600;
  color: #1e293b;
  outline: none;
  cursor: pointer;
}

.custom-bg-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.btn-upload-template {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 12px;
  background: #f8fafc;
  border: 1px dashed #94a3b8;
  border-radius: 8px;
  font-size: 12px;
  font-weight: 600;
  color: #475569;
  cursor: pointer;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.btn-upload-template:hover:not(.disabled) {
  background: #f1f5f9;
  border-color: #4051a3;
  color: #4051a3;
}

.btn-upload-template.disabled {
  opacity: 0.6;
  cursor: wait;
}

.hidden-file-input {
  display: none;
}

.btn-reset-template {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 12px;
  border-radius: 8px;
  border: 1px solid #fecaca;
  background: #ffffff;
  color: #b91c1c;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
  transition: opacity 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.btn-reset-template:hover:not(:disabled) {
  background: #fef2f2;
  border-color: #f87171;
  color: #991b1b;
}

.btn-reset-template:disabled {
  opacity: 0.55;
  cursor: wait;
}

.action-group {
  margin-left: auto;
}

.print-action-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 10px 20px;
  background: #4051a3;
  color: #ffffff;
  border: none;
  border-radius: 8px;
  font-size: 13.5px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(64, 81, 163, 0.25);
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.print-action-btn:hover:not(:disabled) {
  background: #334182;
  transform: translateY(-1px);
}

.print-action-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.spin-icon {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

.template-feedback-banner {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 24px;
  font-size: 12.5px;
  font-weight: 600;
  flex-shrink: 0;
}

.template-feedback-banner.success {
  background: #ecfdf5;
  color: #065f46;
  border-bottom: 1px solid #a7f3d0;
}

.template-feedback-banner.error {
  background: #fef2f2;
  color: #991b1b;
  border-bottom: 1px solid #fecaca;
}

/* Workbench: Selector Sidebar + Preview */
.batch-workbench {
  flex: 1;
  min-height: 0;
  display: flex;
  overflow: hidden;
}

.student-selector-pane {
  width: 310px;
  flex-shrink: 0;
  background: #f8fafc;
  border-right: 1px solid #e2e8f0;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.selector-header {
  padding: 14px 16px;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  background: #ffffff;
}

.selector-title-row {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.selector-title-row strong {
  font-size: 13px;
  color: #0f172a;
}

.selection-counter-pill {
  font-size: 11.5px;
  font-weight: 700;
  color: #3730a3;
  background: #eef2ff;
  border: 1px solid #c7d2fe;
  border-radius: 6px;
  padding: 4px 8px;
}

.selector-search-box {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 10px;
  background: #f8fafc;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
}

.selector-search-icon {
  color: #94a3b8;
  flex-shrink: 0;
}

.input-search-mini {
  border: none;
  background: transparent;
  width: 100%;
  font-size: 12.5px;
  color: #0f172a;
  outline: none;
}

.selector-quick-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px;
}

.btn-select-action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  padding: 6px 8px;
  font-size: 11px;
  font-weight: 700;
  border-radius: 6px;
  border: 1px solid #c7d2fe;
  background: #eef2ff;
  color: #3730a3;
  cursor: pointer;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.btn-select-action.secondary {
  border-color: #cbd5e1;
  background: #f8fafc;
  color: #475569;
}

.btn-select-action:hover:not(:disabled) {
  filter: brightness(0.96);
}

.btn-select-action:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.student-checklist {
  flex: 1;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 10px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.student-check-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
  background: #ffffff;
  cursor: pointer;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.student-check-item:hover {
  border-color: #94a3b8;
}

.student-check-item.selected {
  border-color: #818cf8;
  background: #eef2ff;
}

.student-checkbox {
  width: 16px;
  height: 16px;
  accent-color: #4051a3;
  cursor: pointer;
  flex-shrink: 0;
}

.student-check-info {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.student-check-name {
  font-size: 12.5px;
  font-weight: 600;
  color: #0f172a;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.student-check-mat {
  font-family: monospace;
  font-size: 11px;
  color: #64748b;
}

.empty-selector-list {
  text-align: center;
  padding: 24px 12px;
  font-size: 12px;
  color: #64748b;
}

/* Batch Preview Viewport */
.batch-preview-viewport {
  flex: 1;
  overflow: auto;
  padding: 24px;
  background: #64748b;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 28px;
}

/* Printable Sheet on-screen representation */
.printable-sheet {
  background: #ffffff;
  box-shadow: 0 8px 28px rgba(0, 0, 0, 0.28);
  border-radius: 4px;
  padding: 12mm 14mm;
  box-sizing: border-box;
  width: 215.9mm;
  flex-shrink: 0;
}

.printable-sheet.letter {
  min-height: 279.4mm;
}

.printable-sheet.legal {
  min-height: 340mm;
}

.sheet-page-label {
  font-size: 11px;
  font-weight: 700;
  color: #64748b;
  margin-bottom: 6mm;
  text-align: center;
  border-bottom: 1px dashed #cbd5e1;
  padding-bottom: 4px;
}

/* Grid of Cards: Exact CR80 2x4 (Carta) / 2x5 (Oficio) */
.cards-grid {
  display: grid;
  grid-template-columns: repeat(2, 85.6mm);
  justify-content: center;
  align-content: start;
  column-gap: 10mm;
}

.cards-grid.letter {
  grid-template-rows: repeat(4, 54mm);
  row-gap: 7mm;
}

.cards-grid.legal {
  grid-template-rows: repeat(5, 54mm);
  row-gap: 6.5mm;
}

/* Individual ID Card: Standard CR80 Dimensions (85.6mm x 54mm) */
.id-card {
  width: 85.6mm;
  height: 54mm;
  min-width: 85.6mm;
  max-width: 85.6mm;
  min-height: 54mm;
  max-height: 54mm;
  border-radius: 3.18mm;
  box-sizing: border-box;
  background: linear-gradient(135deg, #ffffff 0%, #f8fafc 100%);
  border: 1px solid #0f172a;
  position: relative;
  overflow: hidden;
  padding: 3mm 4mm;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.08);
}

.card-bg-img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  z-index: 0;
  pointer-events: none;
}

.card-layer {
  position: relative;
  z-index: 1;
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
}

.card-deselect-btn {
  position: absolute;
  top: 4px;
  right: 4px;
  z-index: 4;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  border: 1px solid #cbd5e1;
  background: rgba(255, 255, 255, 0.92);
  color: #64748b;
  display: grid;
  place-items: center;
  cursor: pointer;
  opacity: 0;
  transition: opacity 0.15s ease, background 0.15s ease, color 0.15s ease;
}

.id-card:hover .card-deselect-btn,
.card-deselect-btn:focus {
  opacity: 1;
}

.card-deselect-btn:hover {
  background: #fee2e2;
  color: #dc2626;
  border-color: #fca5a5;
}

/* Cut marks */
.cut-corner {
  position: absolute;
  width: 3mm;
  height: 3mm;
  pointer-events: none;
  z-index: 2;
}
.cut-corner.top-left {
  top: 0;
  left: 0;
  border-top: 1px solid #94a3b8;
  border-left: 1px solid #94a3b8;
}
.cut-corner.top-right {
  top: 0;
  right: 0;
  border-top: 1px solid #94a3b8;
  border-right: 1px solid #94a3b8;
}
.cut-corner.bottom-left {
  bottom: 0;
  left: 0;
  border-bottom: 1px solid #94a3b8;
  border-left: 1px solid #94a3b8;
}
.cut-corner.bottom-right {
  bottom: 0;
  right: 0;
  border-bottom: 1px solid #94a3b8;
  border-right: 1px solid #94a3b8;
}

.card-brand-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid #1e293b;
  padding-bottom: 1.5mm;
  margin-bottom: 2mm;
}

.institution-name {
  font-size: 8pt;
  font-weight: 800;
  color: #0f172a;
  display: block;
  letter-spacing: -0.01em;
}

.institution-sub {
  font-size: 5.5pt;
  font-weight: 600;
  color: #475569;
  display: block;
}

.brand-badge-tag {
  background: #172033;
  color: #ffffff;
  font-size: 5pt;
  font-weight: 700;
  padding: 1mm 2mm;
  border-radius: 2mm;
  letter-spacing: 0.04em;
}

.card-main-body {
  display: flex;
  gap: 2.5mm;
  flex: 1;
  align-items: center;
}

.card-photo-box {
  width: 20mm;
  height: 25mm;
  border: 1px solid #cbd5e1;
  border-radius: 2mm;
  overflow: hidden;
  background: #e2e8f0;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

.card-photo-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.card-photo-placeholder {
  color: #94a3b8;
  display: grid;
  place-items: center;
}

.card-qr-box {
  width: 19mm;
  height: 25mm;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  background: rgba(255, 255, 255, 0.92);
  border-radius: 1.5mm;
  padding: 0.6mm;
}

.card-qr-img {
  width: 18mm;
  height: 18mm;
  object-fit: contain;
}

.qr-label {
  font-size: 4pt;
  font-weight: 700;
  color: #64748b;
  margin-top: 0.5mm;
}

.card-details {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 1mm;
}

.student-name {
  font-size: 7.5pt;
  font-weight: 800;
  color: #0f172a;
  line-height: 1.15;
  white-space: normal;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.detail-row {
  display: flex;
  align-items: center;
  gap: 1.5mm;
  font-size: 6pt;
}

.detail-label {
  font-weight: 600;
  color: #64748b;
}

.detail-val {
  font-weight: 700;
  color: #0f172a;
}

.matricula-val {
  color: #4051a3;
  letter-spacing: 0.02em;
}

.status-pill-print {
  background: #dcfce7;
  color: #15803d;
  font-size: 5pt;
  font-weight: 800;
  padding: 0.5mm 1.5mm;
  border-radius: 1mm;
  border: 0.5px solid #86efac;
}

.status-pill-print.inactive {
  background: #fee2e2;
  color: #b91c1c;
  border-color: #fca5a5;
}

.card-footer-strip {
  margin-top: auto;
  border-top: 0.5px solid #e2e8f0;
  padding-top: 1mm;
  font-size: 4.5pt;
  color: #64748b;
  text-align: center;
}

.empty-preview-message {
  color: #ffffff;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  margin-top: 60px;
  text-align: center;
}

@media (max-width: 960px) {
  .batch-workbench {
    flex-direction: column;
  }

  .student-selector-pane {
    width: 100%;
    max-height: 240px;
    border-right: none;
    border-bottom: 1px solid #e2e8f0;
  }
}
</style>
