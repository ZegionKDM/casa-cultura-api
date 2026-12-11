<script setup>
import { ref, watch } from 'vue'
import {
  X,
  Upload,
  FileSpreadsheet,
  Download,
  CheckCircle2,
  AlertTriangle,
  Loader2,
  Trash2
} from 'lucide-vue-next'
import {
  downloadStudentsImportTemplate,
  importStudentsFile
} from '../../../services/superAdminService.js'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['close', 'imported'])

const REQUIRED_COLUMNS = [
  'nombres',
  'apellido_paterno',
  'apellido_materno',
  'fecha_nacimiento',
  'curp',
  'correo',
  'telefono',
  'direccion'
]

const fileInputRef = ref(null)
const selectedFile = ref(null)
const isDragging = ref(false)
const isUploading = ref(false)
const isDownloading = ref(false)
const errorMessage = ref('')
const result = ref(null)

watch(
  () => props.show,
  (val) => {
    if (val) {
      resetState()
    }
  }
)

function resetState() {
  selectedFile.value = null
  isDragging.value = false
  isUploading.value = false
  errorMessage.value = ''
  result.value = null
  if (fileInputRef.value) {
    fileInputRef.value.value = ''
  }
}

function validateAndSetFile(file) {
  errorMessage.value = ''
  result.value = null
  if (!file) return
  const lower = (file.name || '').toLowerCase()
  if (!lower.endsWith('.xlsx') && !lower.endsWith('.csv')) {
    errorMessage.value = 'Formato no válido. Selecciona un archivo Excel (.xlsx) o CSV (.csv).'
    return
  }
  selectedFile.value = file
}

function onFileChange(event) {
  const file = event.target?.files?.[0]
  validateAndSetFile(file)
}

function onDrop(event) {
  isDragging.value = false
  const file = event.dataTransfer?.files?.[0]
  validateAndSetFile(file)
}

function formatBytes(bytes) {
  if (!bytes) return '0 B'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

async function handleDownloadTemplate(formato) {
  isDownloading.value = true
  errorMessage.value = ''
  try {
    const { blob, filename } = await downloadStudentsImportTemplate(formato)
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = filename || `plantilla_alumnos_sigec.${formato}`
    document.body.appendChild(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(url)
  } catch (err) {
    errorMessage.value = err?.message || 'No fue posible descargar la plantilla.'
  } finally {
    isDownloading.value = false
  }
}

async function handleImport() {
  if (!selectedFile.value || isUploading.value) return
  isUploading.value = true
  errorMessage.value = ''
  try {
    const data = await importStudentsFile(selectedFile.value)
    result.value = data
    if (data?.importados > 0) {
      emit('imported', data)
    }
  } catch (err) {
    errorMessage.value = err?.message || 'No se pudo procesar el archivo de importación.'
  } finally {
    isUploading.value = false
  }
}
</script>

<template>
  <Teleport to="body">
    <div
      v-if="show"
      class="modal-backdrop import-backdrop"
      @click.self="emit('close')"
    >
      <div class="modal-card modal-card-import">
        <!-- Header -->
        <div class="modal-header">
          <div class="import-header-title">
            <div class="import-header-icon">
              <FileSpreadsheet :size="20" />
            </div>
            <div>
              <h3>Importar Alumnos (Excel / CSV)</h3>
              <p class="import-subtitle">Carga masiva con generación automática de Matrícula Oficial y estado ACTIVO</p>
            </div>
          </div>
          <button
            type="button"
            class="modal-close"
            aria-label="Cerrar modal de importación"
            @click="emit('close')"
          >
            <X :size="20" />
          </button>
        </div>

        <div class="modal-body import-body">
          <!-- Step 1: Template Download -->
          <div class="import-step-card">
            <div class="step-title-row">
              <span class="step-badge">1</span>
              <div>
                <h4>Descarga la plantilla oficial</h4>
                <p>Conserva exactamente las columnas requeridas para evitar errores de formato.</p>
              </div>
            </div>

            <div class="columns-chips">
              <code v-for="col in REQUIRED_COLUMNS" :key="col" class="col-chip">{{ col }}</code>
            </div>

            <div class="template-actions-row">
              <button
                type="button"
                class="template-btn"
                :disabled="isDownloading"
                @click="handleDownloadTemplate('xlsx')"
              >
                <Download :size="15" />
                <span>Plantilla Excel (.xlsx)</span>
              </button>
              <button
                type="button"
                class="template-btn template-btn-secondary"
                :disabled="isDownloading"
                @click="handleDownloadTemplate('csv')"
              >
                <Download :size="15" />
                <span>Plantilla CSV (.csv)</span>
              </button>
            </div>
          </div>

          <!-- Step 2: File Upload -->
          <div class="import-step-card">
            <div class="step-title-row">
              <span class="step-badge">2</span>
              <div>
                <h4>Sube tu archivo completado</h4>
                <p>Formatos permitidos: <strong>.xlsx</strong> (Excel) y <strong>.csv</strong> (UTF-8). Se validan duplicados por CURP o correo.</p>
              </div>
            </div>

            <div
              class="dropzone-box"
              :class="{ 'is-dragging': isDragging, 'has-file': Boolean(selectedFile) }"
              @dragover.prevent="isDragging = true"
              @dragleave.prevent="isDragging = false"
              @drop.prevent="onDrop"
              @click="fileInputRef?.click()"
            >
              <input
                ref="fileInputRef"
                type="file"
                accept=".xlsx,.csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,text/csv"
                class="hidden-file-input"
                @change="onFileChange"
              />

              <template v-if="!selectedFile">
                <Upload :size="26" class="dropzone-icon" />
                <strong>Haz clic para seleccionar o arrastra tu archivo aquí</strong>
                <small>Excel (.xlsx) o CSV (.csv)</small>
              </template>

              <template v-else>
                <div class="selected-file-row" @click.stop>
                  <FileSpreadsheet :size="22" class="file-ok-icon" />
                  <div class="file-meta">
                    <strong>{{ selectedFile.name }}</strong>
                    <small>{{ formatBytes(selectedFile.size) }}</small>
                  </div>
                  <button
                    type="button"
                    class="clear-file-btn"
                    title="Quitar archivo"
                    :disabled="isUploading"
                    @click="resetState"
                  >
                    <Trash2 :size="15" />
                  </button>
                </div>
              </template>
            </div>

            <div v-if="errorMessage" class="import-error-alert">
              <AlertTriangle :size="16" />
              <span>{{ errorMessage }}</span>
            </div>
          </div>

          <!-- Step 3: Results Summary -->
          <div v-if="result" class="import-results-card">
            <div class="results-kpis">
              <div class="kpi-box">
                <span class="kpi-label">Filas evaluadas</span>
                <strong>{{ result.totalFilas }}</strong>
              </div>
              <div class="kpi-box kpi-success">
                <span class="kpi-label">Importados con éxito</span>
                <strong>{{ result.importados }}</strong>
              </div>
              <div class="kpi-box kpi-error">
                <span class="kpi-label">Filas con error</span>
                <strong>{{ result.erroresCount }}</strong>
              </div>
            </div>

            <!-- Successfully imported preview -->
            <div v-if="result.alumnosCreados && result.alumnosCreados.length > 0" class="result-table-section">
              <div class="result-section-title success-title">
                <CheckCircle2 :size="15" />
                <span>Alumnos registrados ({{ result.alumnosCreados.length }})</span>
              </div>
              <div class="result-table-wrap">
                <table class="result-table">
                  <thead>
                    <tr>
                      <th>Fila</th>
                      <th>Matrícula</th>
                      <th>Alumno</th>
                      <th>Estado</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="al in result.alumnosCreados" :key="al.id || al.fila">
                      <td>#{{ al.fila }}</td>
                      <td class="mono-cell">{{ al.matricula }}</td>
                      <td>{{ al.nombreCompleto }}</td>
                      <td><span class="badge-activo">{{ al.estado || 'ACTIVO' }}</span></td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>

            <!-- Errors breakdown -->
            <div v-if="result.errores && result.errores.length > 0" class="result-table-section">
              <div class="result-section-title error-title">
                <AlertTriangle :size="15" />
                <span>Filas omitidas por validación ({{ result.errores.length }})</span>
              </div>
              <div class="result-table-wrap">
                <table class="result-table">
                  <thead>
                    <tr>
                      <th>Fila</th>
                      <th>Referencia</th>
                      <th>Motivo</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="err in result.errores" :key="`${err.fila}-${err.motivo}`">
                      <td>#{{ err.fila }}</td>
                      <td>{{ err.nombreReferencia || '—' }}</td>
                      <td class="error-reason-cell">{{ err.motivo }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        </div>

        <div class="modal-footer">
          <button type="button" class="btn-cancel" @click="emit('close')">
            {{ result ? 'Cerrar' : 'Cancelar' }}
          </button>
          <button
            type="button"
            class="btn-primary"
            :disabled="!selectedFile || isUploading"
            @click="handleImport"
          >
            <Loader2 v-if="isUploading" :size="16" class="spin-icon" />
            <Upload v-else :size="16" />
            <span>{{ isUploading ? 'Importando alumnos...' : 'Importar Alumnos' }}</span>
          </button>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.import-backdrop {
  z-index: 10050;
}

.modal-card-import {
  max-width: 760px;
  width: 94vw;
}

.import-header-title {
  display: flex;
  align-items: center;
  gap: 12px;
}

.import-header-icon {
  width: 42px;
  height: 42px;
  border-radius: 10px;
  background: var(--accent-soft-bg, #eef2ff);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  color: var(--accent-soft-text, #4051a3);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.import-subtitle {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--text-secondary, #64748b);
}

.import-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
  max-height: 72vh;
  overflow-y: auto;
}

.import-step-card {
  padding: 16px;
  border-radius: 12px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-subtle, #f8fafc);
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.step-title-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.step-badge {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: var(--accent-primary, #4051a3);
  color: #ffffff;
  font-size: 12px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  margin-top: 1px;
}

.step-title-row h4 {
  margin: 0;
  font-size: 13.5px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.step-title-row p {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--text-secondary, #64748b);
}

.columns-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.col-chip {
  font-size: 11.5px;
  padding: 3px 8px;
  border-radius: 6px;
  background: var(--surface-bg, #ffffff);
  border: 1px solid var(--border-color, #cbd5e1);
  color: var(--text-primary, #1e293b);
}

.template-actions-row {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.template-btn {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 8px 14px;
  border-radius: 9px;
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #4051a3);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: filter 0.15s ease;
}

.template-btn:hover:not(:disabled) {
  filter: brightness(0.96);
}

.template-btn-secondary {
  background: var(--surface-bg, #ffffff);
  border-color: var(--border-color, #cbd5e1);
  color: var(--text-primary, #334155);
}

.dropzone-box {
  border: 2px dashed var(--border-color, #cbd5e1);
  border-radius: 12px;
  padding: 24px 18px;
  text-align: center;
  background: var(--surface-bg, #ffffff);
  cursor: pointer;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  transition: border-color 0.18s ease, background-color 0.18s ease;
}

.dropzone-box:hover,
.dropzone-box.is-dragging {
  border-color: var(--accent-primary, #4051a3);
  background: var(--accent-soft-bg, #eef2ff);
}

.dropzone-box.has-file {
  padding: 14px 16px;
  border-style: solid;
  border-color: var(--accent-primary, #4051a3);
}

.hidden-file-input {
  display: none;
}

.dropzone-icon {
  color: var(--accent-primary, #4051a3);
}

.dropzone-box strong {
  font-size: 13px;
  color: var(--text-primary, #0f172a);
}

.dropzone-box small {
  font-size: 12px;
  color: var(--text-secondary, #64748b);
}

.selected-file-row {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  text-align: left;
}

.file-ok-icon {
  color: #16a34a;
  flex-shrink: 0;
}

.file-meta {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.file-meta strong {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.clear-file-btn {
  border: none;
  background: rgba(239, 68, 68, 0.12);
  color: #dc2626;
  width: 32px;
  height: 32px;
  border-radius: 8px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.import-error-alert {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-radius: 8px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #991b1b;
  font-size: 12.5px;
}

.import-results-card {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 16px;
  border-radius: 12px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-bg, #ffffff);
}

.results-kpis {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.kpi-box {
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-subtle, #f8fafc);
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.kpi-box .kpi-label {
  font-size: 11.5px;
  color: var(--text-secondary, #64748b);
  font-weight: 600;
}

.kpi-box strong {
  font-size: 20px;
  color: var(--text-primary, #0f172a);
}

.kpi-box.kpi-success {
  background: #ecfdf5;
  border-color: #a7f3d0;
}

.kpi-box.kpi-success strong,
.kpi-box.kpi-success .kpi-label {
  color: #047857;
}

.kpi-box.kpi-error {
  background: #fef2f2;
  border-color: #fecaca;
}

.kpi-box.kpi-error strong,
.kpi-box.kpi-error .kpi-label {
  color: #b91c1c;
}

.result-table-section {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.result-section-title {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 700;
}

.success-title {
  color: #15803d;
}

.error-title {
  color: #b91c1c;
}

.result-table-wrap {
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 9px;
  overflow: hidden;
  max-height: 200px;
  overflow-y: auto;
}

.result-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}

.result-table thead th {
  text-align: left;
  padding: 8px 10px;
  background: var(--surface-subtle, #f8fafc);
  color: var(--text-secondary, #475569);
  border-bottom: 1px solid var(--border-color, #e2e8f0);
  position: sticky;
  top: 0;
}

.result-table tbody td {
  padding: 8px 10px;
  border-bottom: 1px solid var(--border-color, #f1f5f9);
  color: var(--text-primary, #1e293b);
}

.mono-cell {
  font-family: monospace;
  font-weight: 700;
}

.badge-activo {
  display: inline-flex;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  background: #dcfce7;
  color: #166534;
}

.error-reason-cell {
  color: #b91c1c;
  font-weight: 500;
}

.spin-icon {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

:global([data-theme="dark"]) .import-step-card {
  background: #1e293b;
  border-color: #334155;
}

:global([data-theme="dark"]) .dropzone-box,
:global([data-theme="dark"]) .col-chip,
:global([data-theme="dark"]) .import-results-card,
:global([data-theme="dark"]) .result-table-wrap {
  background: #0f172a;
  border-color: #334155;
}

:global([data-theme="dark"]) .result-table thead th {
  background: #1e293b;
  border-color: #334155;
}

@media (max-width: 600px) {
  .results-kpis {
    grid-template-columns: 1fr;
  }
}
</style>
