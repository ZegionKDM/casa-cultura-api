<script setup>
import { ref, reactive, watch, computed } from 'vue'
import {
  Award,
  Printer,
  X,
  Upload,
  RotateCcw,
  Sparkles,
  CheckCircle2,
  AlertCircle,
  Loader2
} from 'lucide-vue-next'
import institutionalLogo from '../../../assets/logo-casa-cultura.png'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import { confirmAction } from '../../../composables/useConfirmDialog.js'
import { useToast } from '../../../composables/useToast.js'
import {
  useDocumentTemplates,
  hasStoredUserSession,
  isCurrentUserSuperAdmin
} from '../composables/useDocumentTemplates.js'
import {
  createFactoryDiplomaTemplateFields,
  getDefaultDiplomaCycle,
  getDefaultDiplomaLocationDate
} from '../constants/documentTemplateDefaults.js'
import { buildDiplomaPrintDocument, printIsolatedHtml } from '../../../utils/printDocument.js'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  alumnos: {
    type: Array,
    default: () => []
  },
  cursos: {
    type: Array,
    default: () => []
  },
  initialData: {
    type: Object,
    default: () => ({})
  },
  canManageDesign: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['close'])

const selectedAlumnoId = ref('')
const selectedCursoId = ref('')
const isPrinting = ref(false)
const templateFeedback = ref(null) // { type: 'success' | 'error', text: string }

const { showToast } = useToast()

const {
  diplomaTemplateUrl,
  isSavingTemplate,
  loadTemplates,
  uploadTemplate,
  resetTemplate
} = useDocumentTemplates()

const activeBgUrl = computed(() => diplomaTemplateUrl.value)
const isSuperAdminAllowed = computed(
  () => props.canManageDesign && (!hasStoredUserSession() || isCurrentUserSuperAdmin())
)

const form = reactive({
  ...createFactoryDiplomaTemplateFields(),
  nombreAlumno: '',
  nombreCurso: ''
})

const { handleBackdropMouseDown, handleBackdropMouseUp } = useUnsavedChangesModal(
  () => false,
  () => emit('close')
)

watch(
  () => props.show,
  (val) => {
    if (val) {
      templateFeedback.value = null
      if (props.initialData?.alumno) {
        form.nombreAlumno = props.initialData.alumno
      }
      if (props.initialData?.taller || props.initialData?.curso) {
        form.nombreCurso = props.initialData.taller || props.initialData.curso
      }
      const now = new Date()
      form.ciclo = getDefaultDiplomaCycle(now)
      form.lugarFecha = getDefaultDiplomaLocationDate(now)
      loadTemplates()
    }
  },
  { immediate: true }
)

function onStudentSelected() {
  if (!selectedAlumnoId.value) return
  const found = props.alumnos.find((a) => a.id === Number(selectedAlumnoId.value))
  if (found) {
    form.nombreAlumno = `${found.nombre} ${found.apellidoPaterno || ''} ${found.apellidoMaterno || ''}`.trim()
  }
}

function onCourseSelected() {
  if (!selectedCursoId.value) return
  const found = props.cursos.find((c) => c.id === Number(selectedCursoId.value))
  if (found) {
    form.nombreCurso = found.nombre
  }
}

async function handleCustomBgUpload(event) {
  if (!isSuperAdminAllowed.value) return
  const input = event.target
  const file = input?.files?.[0]
  if (!file) return

  templateFeedback.value = null
  try {
    await uploadTemplate('diploma', file)
    const msg = 'Diseño de diploma guardado y aplicado para todos los usuarios.'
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

async function handleResetDiplomaDesign() {
  if (!isSuperAdminAllowed.value || isSavingTemplate.value) return

  const confirmed = await confirmAction({
    title: 'Restaurar diseño original de Diploma',
    message:
      'Se perderán las modificaciones actuales de la plantilla de diploma (tipo de documento, textos, firmas y fondo personalizado) y se volverá al diseño oficial de fábrica. La plantilla de credencial no se verá afectada. ¿Deseas continuar?',
    confirmText: 'Sí, restaurar diseño',
    cancelText: 'Cancelar',
    variant: 'warning'
  })
  if (!confirmed) return

  templateFeedback.value = null
  try {
    await resetTemplate('diploma')
    Object.assign(form, createFactoryDiplomaTemplateFields())

    const msg = 'Diseño original de diploma restaurado correctamente.'
    templateFeedback.value = { type: 'success', text: msg }
    showToast(msg, 'success')
  } catch (err) {
    const msg = err?.message || 'No se pudo restablecer el diseño original de diploma.'
    templateFeedback.value = { type: 'error', text: msg }
    showToast(msg, 'error')
  }
}

async function handlePrint() {
  if (!form.nombreAlumno.trim() || !form.nombreCurso.trim() || isPrinting.value) return
  isPrinting.value = true
  try {
    const doc = buildDiplomaPrintDocument({
      form,
      customBgUrl: activeBgUrl.value,
      logoUrl: institutionalLogo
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
    class="modal-backdrop diploma-backdrop"
    @mousedown="handleBackdropMouseDown"
    @mouseup="handleBackdropMouseUp"
  >
    <div class="modal-card diploma-modal-card">
      <!-- HEADER -->
      <div class="modal-header">
        <div class="header-title">
          <Award :size="24" class="header-icon" />
          <div>
            <h3>Emisión de Diplomas y Reconocimientos</h3>
            <span class="header-sub">
              Formato oficial tamaño Carta horizontal (11" × 8.5") listo para impresión exacta en 1 hoja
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

      <!-- WORKBENCH BODY: Editor Form (Left) & Live Preview (Right) -->
      <div class="diploma-workbench">
        <!-- FORM CONFIGURATION -->
        <aside class="diploma-form-aside">
          <div class="form-section-title">
            <Sparkles :size="15" />
            <span>Datos del Diploma</span>
          </div>

          <!-- Tipo de Documento -->
          <div class="field">
            <label>Tipo de Documento:</label>
            <div class="segmented-control">
              <button
                type="button"
                :class="{ active: form.tipoDocumento === 'DIPLOMA' }"
                @click="form.tipoDocumento = 'DIPLOMA'"
              >
                Diploma
              </button>
              <button
                type="button"
                :class="{ active: form.tipoDocumento === 'RECONOCIMIENTO' }"
                @click="form.tipoDocumento = 'RECONOCIMIENTO'"
              >
                Reconocimiento
              </button>
              <button
                type="button"
                :class="{ active: form.tipoDocumento === 'CONSTANCIA' }"
                @click="form.tipoDocumento = 'CONSTANCIA'"
              >
                Constancia
              </button>
            </div>
          </div>

          <!-- Quick Select Student -->
          <div class="field">
            <label>Seleccionar Alumno de la Lista:</label>
            <select v-model="selectedAlumnoId" class="input-select" @change="onStudentSelected">
              <option value="">-- Seleccionar o escribir manual --</option>
              <option v-for="a in alumnos" :key="a.id" :value="a.id">
                {{ a.nombre }} {{ a.apellidoPaterno }} ({{ a.matricula || 'Sin mat.' }})
              </option>
            </select>
          </div>

          <!-- Student Name (Editable) -->
          <div class="field">
            <label>Nombre del Alumno(a) en el Diploma *</label>
            <input
              v-model="form.nombreAlumno"
              type="text"
              class="input-text"
              placeholder="Nombre y Apellidos completos"
            />
          </div>

          <!-- Quick Select Workshop -->
          <div class="field">
            <label>Seleccionar Taller / Curso:</label>
            <select v-model="selectedCursoId" class="input-select" @change="onCourseSelected">
              <option value="">-- Seleccionar o escribir manual --</option>
              <option v-for="c in cursos" :key="c.id" :value="c.id">
                {{ c.nombre }}
              </option>
            </select>
          </div>

          <!-- Workshop Name (Editable) -->
          <div class="field">
            <label>Nombre del Taller / Curso Artístico *</label>
            <input
              v-model="form.nombreCurso"
              type="text"
              class="input-text"
              placeholder="ej. Danza Folklórica Tradicional"
            />
          </div>

          <!-- Horas e Información de Ciclo -->
          <div class="form-row-2">
            <div class="field">
              <label>Horas Acreditadas:</label>
              <input
                v-model="form.horasLectivas"
                type="text"
                class="input-text"
                placeholder="ej. 60 Horas"
              />
            </div>
            <div class="field">
              <label>Ciclo / Periodo:</label>
              <input
                v-model="form.ciclo"
                type="text"
                class="input-text"
                placeholder="ej. Ciclo 2026-A"
              />
            </div>
          </div>

          <!-- Lugar y Fecha -->
          <div class="field">
            <label>Lugar y Fecha de Emisión:</label>
            <input
              v-model="form.lugarFecha"
              type="text"
              class="input-text"
              placeholder="Ciudad, a DD de Mes de AAAA"
            />
          </div>

          <!-- Firmas Oficiales -->
          <div class="form-row-2">
            <div class="field">
              <label>Nombre Firmante 1 (Director):</label>
              <input v-model="form.firmante1Nombre" type="text" class="input-text" />
              <input
                v-model="form.firmante1Cargo"
                type="text"
                class="input-text sub-input"
                placeholder="Cargo"
              />
            </div>
            <div class="field">
              <label>Nombre Firmante 2 (Tallerista):</label>
              <input v-model="form.firmante2Nombre" type="text" class="input-text" />
              <input
                v-model="form.firmante2Cargo"
                type="text"
                class="input-text sub-input"
                placeholder="Cargo"
              />
            </div>
          </div>

          <!-- Custom Background Upload (EXCLUSIVO SUPER ADMIN) -->
          <div
            v-if="isSuperAdminAllowed"
            class="field template-upload-box"
            data-testid="diploma-design-controls"
          >
            <label>Plantilla y Diseño del Diploma:</label>
            <div class="upload-btn-row">
              <label
                class="btn-upload-template"
                :class="{ disabled: isSavingTemplate }"
              >
                <Loader2 v-if="isSavingTemplate" :size="14" class="spin-icon" />
                <Upload v-else :size="14" />
                <span>{{ activeBgUrl ? 'Cambiar Diseño' : 'Subir Diseño Propio (Carta)' }}</span>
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
                data-testid="reset-diploma-design-btn"
                title="Restaurar diseño original de fábrica del diploma"
                :disabled="isSavingTemplate"
                @click="handleResetDiplomaDesign"
              >
                <RotateCcw :size="14" />
                <span>Restaurar diseño original</span>
              </button>
            </div>
            <div
              v-if="templateFeedback"
              class="inline-template-feedback"
              :class="templateFeedback.type"
            >
              <CheckCircle2 v-if="templateFeedback.type === 'success'" :size="13" />
              <AlertCircle v-else :size="13" />
              <span>{{ templateFeedback.text }}</span>
            </div>
            <span class="field-hint">
              Recomendado: Imagen horizontal Carta (3300 × 2550 px a 300 DPI, relación 11:8.5, máx. 10 MB en PNG, JPG o WEBP).
            </span>
          </div>

          <!-- Print Action -->
          <div class="aside-footer-action">
            <button
              type="button"
              class="btn-print-diploma"
              :disabled="!form.nombreAlumno.trim() || !form.nombreCurso.trim() || isPrinting"
              @click="handlePrint"
            >
              <Loader2 v-if="isPrinting" :size="18" class="spin-icon" />
              <Printer v-else :size="18" />
              <span>{{ isPrinting ? 'Preparando impresión...' : 'Imprimir Diploma (Tamaño Carta)' }}</span>
            </button>
          </div>
        </aside>

        <!-- LIVE DIPLOMA PREVIEW (Desktop Scale) -->
        <main class="diploma-preview-pane">
          <div class="preview-scaler">
            <div
              class="diploma-sheet letter-landscape"
              :class="{ 'has-custom-bg': Boolean(activeBgUrl) }"
            >
              <!-- Custom background rendered as <img> for 1:1 preview & print parity -->
              <img
                v-if="activeBgUrl"
                :src="activeBgUrl"
                alt=""
                class="diploma-bg-img"
              />

              <!-- Institutional Outer Frame (when no custom background is active) -->
              <div v-if="!activeBgUrl" class="diploma-frame">
                <div class="diploma-inner-frame">
                  <div class="diploma-header">
                    <img
                      :src="institutionalLogo"
                      alt="Logo Casa de la Cultura"
                      class="diploma-logo-img"
                    />
                    <div class="diploma-inst-titles">
                      <h4 class="inst-main-title">CASA DE LA CULTURA</h4>
                      <span class="inst-sub-title">Heroica Ciudad de Tlaxiaco, Oaxaca</span>
                      <span class="inst-motto">"Cuna de Historia, Arte y Tradición Mixteca"</span>
                    </div>
                  </div>

                  <div class="diploma-doc-type">
                    <h2>{{ form.tipoDocumento }}</h2>
                    <div class="doc-type-accent-line"></div>
                  </div>

                  <div class="diploma-award-text">
                    <span>Otorga el presente reconocimiento a:</span>
                  </div>

                  <div class="diploma-student-name">
                    {{ form.nombreAlumno || 'Nombre del Estudiante' }}
                  </div>

                  <div class="diploma-statement">
                    <p>{{ form.textoReconocimiento }}</p>
                    <div class="diploma-course-name">
                      "{{ form.nombreCurso || 'Taller de Expresión Cultural' }}"
                    </div>
                    <p class="diploma-meta-line">
                      Con una duración de <strong>{{ form.horasLectivas }}</strong>, correspondiente al <strong>{{ form.ciclo }}</strong>.
                    </p>
                  </div>

                  <div class="diploma-location-date">
                    <span>{{ form.lugarFecha }}</span>
                  </div>

                  <div class="diploma-signatures-row">
                    <div class="signature-column">
                      <div class="signature-line"></div>
                      <strong class="sign-name">{{ form.firmante1Nombre }}</strong>
                      <span class="sign-role">{{ form.firmante1Cargo }}</span>
                    </div>

                    <div class="diploma-seal-center">
                      <div class="seal-circle">
                        <Award :size="24" class="seal-icon" />
                        <span class="seal-text">SELLO OFICIAL</span>
                      </div>
                    </div>

                    <div class="signature-column">
                      <div class="signature-line"></div>
                      <strong class="sign-name">{{ form.firmante2Nombre }}</strong>
                      <span class="sign-role">{{ form.firmante2Cargo }}</span>
                    </div>
                  </div>
                </div>
              </div>

              <!-- Content overlay when a custom background design is active -->
              <div v-else class="diploma-custom-overlay">
                <div class="custom-doc-type">{{ form.tipoDocumento }}</div>
                <div class="custom-student-name">{{ form.nombreAlumno || 'Nombre del Estudiante' }}</div>
                <div class="custom-course-name">{{ form.nombreCurso || 'Taller Artístico' }}</div>
                <div class="custom-meta-text">
                  {{ form.horasLectivas }} &bull; {{ form.ciclo }}
                </div>
                <div class="custom-date">{{ form.lugarFecha }}</div>
                <div class="custom-signatures">
                  <div class="custom-sign">
                    <span class="c-name">{{ form.firmante1Nombre }}</span>
                    <span class="c-cargo">{{ form.firmante1Cargo }}</span>
                  </div>
                  <div class="custom-sign">
                    <span class="c-name">{{ form.firmante2Nombre }}</span>
                    <span class="c-cargo">{{ form.firmante2Cargo }}</span>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </main>
      </div>
    </div>
  </div>
</template>

<style scoped>
.diploma-backdrop {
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

.diploma-modal-card {
  width: 96vw;
  max-width: 1320px;
  height: 94vh;
  background: #ffffff;
  border-radius: 14px;
  display: flex;
  flex-direction: column;
  box-shadow: 0 24px 50px rgba(0, 0, 0, 0.4);
  overflow: hidden;
}

.modal-header {
  padding: 14px 24px;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #f8fafc;
}

.header-title {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-icon {
  color: #b45309;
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
}

.close-btn:hover {
  background: #fee2e2;
  color: #dc2626;
}

/* Workbench layout */
.diploma-workbench {
  flex: 1;
  display: flex;
  min-height: 0;
  overflow: hidden;
}

.diploma-form-aside {
  width: 380px;
  background: #ffffff;
  border-right: 1px solid #e2e8f0;
  padding: 20px;
  overflow-y: auto;
  overscroll-behavior: contain;
  display: flex;
  flex-direction: column;
  gap: 12px;
  flex-shrink: 0;
}

.form-section-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 700;
  color: #4051a3;
  border-bottom: 1px solid #f1f5f9;
  padding-bottom: 8px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.field label {
  font-size: 11.5px;
  font-weight: 600;
  color: #334155;
}

.input-text,
.input-select {
  padding: 7px 10px;
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  font-size: 12.5px;
  color: #0f172a;
  background: #ffffff;
  outline: none;
  transition: border-color 0.15s;
}

.input-text:focus,
.input-select:focus {
  border-color: #4051a3;
  box-shadow: 0 0 0 3px rgba(64, 81, 163, 0.08);
}

.sub-input {
  margin-top: 4px;
  font-size: 11.5px;
  color: #64748b;
}

.form-row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.segmented-control {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  padding: 2px;
  background: #f1f5f9;
  gap: 2px;
}

.segmented-control button {
  border: none;
  background: transparent;
  padding: 5px;
  font-size: 11.5px;
  font-weight: 600;
  border-radius: 4px;
  color: #64748b;
  cursor: pointer;
}

.segmented-control button.active {
  background: #ffffff;
  color: #4051a3;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
}

.template-upload-box {
  padding: 10px;
  background: #f8fafc;
  border: 1px dashed #cbd5e1;
  border-radius: 8px;
}

.upload-btn-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 4px;
}

.btn-upload-template {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  background: #ffffff;
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  font-size: 11.5px;
  font-weight: 600;
  color: #475569;
  cursor: pointer;
}

.btn-upload-template:hover:not(.disabled) {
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
  padding: 6px 11px;
  border-radius: 6px;
  border: 1px solid #fecaca;
  background: #ffffff;
  color: #b91c1c;
  font-size: 11.5px;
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

.inline-template-feedback {
  margin-top: 6px;
  padding: 6px 8px;
  border-radius: 6px;
  font-size: 11.5px;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 6px;
}

.inline-template-feedback.success {
  background: #ecfdf5;
  color: #065f46;
  border: 1px solid #a7f3d0;
}

.inline-template-feedback.error {
  background: #fef2f2;
  color: #991b1b;
  border: 1px solid #fecaca;
}

.field-hint {
  font-size: 10.5px;
  color: #64748b;
  margin-top: 4px;
  line-height: 1.3;
}

.aside-footer-action {
  margin-top: auto;
  padding-top: 14px;
}

.btn-print-diploma {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 11px;
  background: #b45309;
  color: #ffffff;
  border: none;
  border-radius: 8px;
  font-size: 13.5px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(180, 83, 9, 0.25);
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.btn-print-diploma:hover:not(:disabled) {
  background: #92400e;
  transform: translateY(-1px);
}

.btn-print-diploma:disabled {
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

/* LIVE DIPLOMA PREVIEW PANE */
.diploma-preview-pane {
  flex: 1;
  background: #475569;
  padding: 30px;
  overflow: auto;
  display: flex;
  align-items: center;
  justify-content: center;
}

.preview-scaler {
  transform-origin: center center;
  transform: scale(0.72);
}

/* Diploma Canvas: Exactly 279.4mm x 215.9mm (Letter Landscape) */
.diploma-sheet {
  width: 279.4mm;
  height: 215.9mm;
  background: #fffdfa;
  box-sizing: border-box;
  box-shadow: 0 10px 35px rgba(0, 0, 0, 0.4);
  position: relative;
  overflow: hidden;
  padding: 12mm;
  display: flex;
  flex-direction: column;
}

.diploma-sheet.has-custom-bg {
  padding: 0;
}

.diploma-bg-img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  z-index: 0;
  pointer-events: none;
}

/* Formal Classical Certificate Frame */
.diploma-frame {
  flex: 1;
  border: 4px double #78350f;
  padding: 3mm;
  box-sizing: border-box;
  display: flex;
  position: relative;
  z-index: 1;
}

.diploma-inner-frame {
  flex: 1;
  border: 1px solid #d97706;
  padding: 6mm 10mm;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-between;
  text-align: center;
  position: relative;
  background: radial-gradient(circle at center, #ffffff 60%, #fffbf2 100%);
}

.diploma-header {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16px;
}

.diploma-logo-img {
  width: auto;
  max-width: 52mm;
  height: 15mm;
  object-fit: contain;
  object-position: center;
}

.diploma-inst-titles {
  display: flex;
  flex-direction: column;
  align-items: center;
}

.inst-main-title {
  font-family: 'Times New Roman', Times, serif;
  font-size: 16pt;
  font-weight: 900;
  letter-spacing: 0.12em;
  color: #78350f;
  margin: 0;
}

.inst-sub-title {
  font-family: 'Times New Roman', Times, serif;
  font-size: 10pt;
  font-weight: 700;
  letter-spacing: 0.05em;
  color: #1e293b;
}

.inst-motto {
  font-family: 'Georgia', serif;
  font-style: italic;
  font-size: 8pt;
  color: #64748b;
  margin-top: 1mm;
}

.diploma-doc-type h2 {
  font-family: 'Times New Roman', Times, serif;
  font-size: 26pt;
  font-weight: 900;
  letter-spacing: 0.22em;
  color: #92400e;
  margin: 2mm 0 1mm;
  text-transform: uppercase;
}

.doc-type-accent-line {
  width: 80mm;
  height: 2px;
  background: linear-gradient(90deg, transparent, #b45309, transparent);
  margin: 0 auto;
}

.diploma-award-text {
  font-family: 'Georgia', serif;
  font-size: 11pt;
  font-style: italic;
  color: #475569;
  margin-top: 2mm;
}

.diploma-student-name {
  font-family: 'Times New Roman', Times, serif;
  font-size: 24pt;
  font-weight: 800;
  color: #0f172a;
  border-bottom: 2px solid #b45309;
  padding: 0 10mm 2mm;
  margin: 2mm 0 3mm;
  display: inline-block;
  min-width: 120mm;
}

.diploma-statement p {
  font-family: 'Georgia', serif;
  font-size: 10pt;
  color: #334155;
  margin: 0;
  line-height: 1.4;
  max-width: 190mm;
}

.diploma-course-name {
  font-family: 'Times New Roman', Times, serif;
  font-size: 16pt;
  font-weight: 800;
  color: #78350f;
  margin: 2mm 0;
}

.diploma-meta-line {
  font-size: 9pt !important;
  color: #64748b !important;
}

.diploma-location-date {
  font-family: 'Georgia', serif;
  font-size: 9pt;
  font-style: italic;
  color: #475569;
  margin: 3mm 0 4mm;
}

.diploma-signatures-row {
  width: 100%;
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  padding: 0 12mm;
  box-sizing: border-box;
}

.signature-column {
  width: 55mm;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
}

.signature-line {
  width: 100%;
  border-bottom: 1px solid #1e293b;
  margin-bottom: 2mm;
}

.sign-name {
  font-family: 'Georgia', serif;
  font-size: 8.5pt;
  color: #0f172a;
}

.sign-role {
  font-size: 7.5pt;
  color: #64748b;
}

.diploma-seal-center {
  display: flex;
  align-items: center;
  justify-content: center;
}

.seal-circle {
  width: 22mm;
  height: 22mm;
  border: 2px dashed #b45309;
  border-radius: 50%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #b45309;
  background: rgba(254, 243, 199, 0.4);
}

.seal-text {
  font-size: 5pt;
  font-weight: 800;
  letter-spacing: 0.05em;
  margin-top: 1mm;
}

/* Custom Overlay */
.diploma-custom-overlay {
  position: relative;
  z-index: 1;
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-around;
  text-align: center;
  padding: 20mm;
  box-sizing: border-box;
}

.custom-doc-type {
  font-family: 'Times New Roman', Times, serif;
  font-size: 26pt;
  font-weight: 900;
  color: #92400e;
}

.custom-student-name {
  font-family: 'Times New Roman', Times, serif;
  font-size: 26pt;
  font-weight: 800;
  color: #0f172a;
}

.custom-course-name {
  font-family: 'Times New Roman', Times, serif;
  font-size: 18pt;
  font-weight: 800;
  color: #78350f;
}

.custom-meta-text {
  font-size: 11pt;
  color: #334155;
}

.custom-date {
  font-style: italic;
  font-size: 10pt;
  color: #475569;
}

.custom-signatures {
  width: 100%;
  display: flex;
  justify-content: space-around;
}

.custom-sign {
  display: flex;
  flex-direction: column;
  align-items: center;
  border-top: 1px solid #334155;
  padding-top: 2mm;
  width: 60mm;
}

.custom-sign .c-name {
  font-weight: 700;
  font-size: 9pt;
}

.custom-sign .c-cargo {
  font-size: 7.5pt;
  color: #64748b;
}

@media (max-width: 960px) {
  .diploma-workbench {
    flex-direction: column;
  }

  .diploma-form-aside {
    width: 100%;
    max-height: 45vh;
    border-right: none;
    border-bottom: 1px solid #e2e8f0;
  }
}
</style>
