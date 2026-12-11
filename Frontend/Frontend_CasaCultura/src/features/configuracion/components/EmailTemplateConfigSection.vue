<script setup>
import { ref, computed, onMounted } from 'vue'
import {
  Mail,
  Check,
  Save,
  RotateCcw,
  Send,
  Loader2,
  CheckCircle2,
  AlertTriangle,
  Clock,
  Eye,
  Building2,
  Phone,
  FileText,
  Copyright,
  Info
} from 'lucide-vue-next'
import {
  getEmailTemplateConfig,
  updateEmailTemplateConfig,
  sendTestEmailTemplate
} from '../../../services/superAdminService.js'
import {
  DEFAULT_EMAIL_TEMPLATE_CONFIG,
  EMAIL_TEMPLATE_STYLES,
  EMAIL_TONE_BADGES,
  getStylePresetById,
  buildPreviewScenario
} from '../emailTemplatePresets.js'

const props = defineProps({
  userRole: {
    type: String,
    default: ''
  }
})

const emit = defineEmits(['notify'])

function resolveStoredRole() {
  if (props.userRole) {
    return String(props.userRole).replace(/^ROLE_/, '').toUpperCase()
  }
  if (typeof window === 'undefined') return ''
  try {
    const raw =
      window.localStorage?.getItem?.('casa-cultura-user') ||
      window.sessionStorage?.getItem?.('casa-cultura-user')
    if (!raw) return ''
    const parsed = JSON.parse(raw)
    return String(parsed?.rol || '').replace(/^ROLE_/, '').toUpperCase()
  } catch {
    return ''
  }
}

const isSuperAdmin = computed(() => resolveStoredRole() === 'SUPER_ADMIN')

const form = ref({ ...DEFAULT_EMAIL_TEMPLATE_CONFIG })
const savedSnapshot = ref({ ...DEFAULT_EMAIL_TEMPLATE_CONFIG })

const isLoading = ref(false)
const isSaving = ref(false)
const loadError = ref('')
const saveFeedback = ref({ type: '', message: '' })

const testEmail = ref('')
const isSendingTest = ref(false)
const testFeedback = ref({ type: '', message: '' })

const activePreviewType = ref('PAID')

const previewTabs = [
  { id: 'PAID', label: 'Pago Registrado (Confirmación)', shortLabel: 'Pago Registrado', icon: CheckCircle2 },
  { id: 'UPCOMING', label: 'Pago Próximo a Vencer', shortLabel: 'Próximo a Vencer', icon: Clock },
  { id: 'OVERDUE', label: 'Pago Pendiente / Vencido', shortLabel: 'Pendiente / Vencido', icon: AlertTriangle }
]

const activeStylePreset = computed(() => getStylePresetById(form.value.templateStyle))
const activePalette = computed(() => activeStylePreset.value.palette)

const activePreview = computed(() =>
  buildPreviewScenario(activePreviewType.value, form.value.institutionName)
)

const activeBadgeColors = computed(
  () => EMAIL_TONE_BADGES[activePreview.value.tone] || EMAIL_TONE_BADGES.INFO
)

const hasUnsavedChanges = computed(() => {
  const cur = form.value
  const snap = savedSnapshot.value
  return (
    cur.templateStyle !== snap.templateStyle ||
    cur.institutionName !== snap.institutionName ||
    cur.footerLegend !== snap.footerLegend ||
    cur.contactInfo !== snap.contactInfo ||
    cur.copyrightText !== snap.copyrightText
  )
})

const previewInstitutionName = computed(
  () => form.value.institutionName?.trim() || DEFAULT_EMAIL_TEMPLATE_CONFIG.institutionName
)

const previewFooterLegend = computed(
  () => form.value.footerLegend?.trim() || DEFAULT_EMAIL_TEMPLATE_CONFIG.footerLegend
)

const previewContactInfo = computed(
  () => form.value.contactInfo?.trim() || DEFAULT_EMAIL_TEMPLATE_CONFIG.contactInfo
)

const previewCopyrightText = computed(
  () => form.value.copyrightText?.trim() || DEFAULT_EMAIL_TEMPLATE_CONFIG.copyrightText
)

function notify(message, type = 'success') {
  emit('notify', message, type)
}

function normalizeConfig(data) {
  return {
    templateStyle: data?.templateStyle || DEFAULT_EMAIL_TEMPLATE_CONFIG.templateStyle,
    institutionName: data?.institutionName || DEFAULT_EMAIL_TEMPLATE_CONFIG.institutionName,
    footerLegend: data?.footerLegend || DEFAULT_EMAIL_TEMPLATE_CONFIG.footerLegend,
    contactInfo: data?.contactInfo || DEFAULT_EMAIL_TEMPLATE_CONFIG.contactInfo,
    copyrightText: data?.copyrightText || DEFAULT_EMAIL_TEMPLATE_CONFIG.copyrightText
  }
}

async function loadConfig() {
  if (!isSuperAdmin.value) return
  isLoading.value = true
  loadError.value = ''
  try {
    const res = await getEmailTemplateConfig()
    const normalized = normalizeConfig(res?.data || res)
    form.value = { ...normalized }
    savedSnapshot.value = { ...normalized }
  } catch (err) {
    loadError.value =
      err?.message || 'No fue posible cargar la configuración de correos electrónicos.'
  } finally {
    isLoading.value = false
  }
}

function selectTemplateStyle(styleId) {
  form.value.templateStyle = styleId
  saveFeedback.value = { type: '', message: '' }
}

function handleResetDefaults() {
  form.value = { ...DEFAULT_EMAIL_TEMPLATE_CONFIG }
  saveFeedback.value = {
    type: 'info',
    message: 'Valores predeterminados cargados en el formulario. Guarda los cambios para aplicarlos.'
  }
  notify('Valores predeterminados restablecidos en la vista previa.', 'info')
}

async function handleSave() {
  saveFeedback.value = { type: '', message: '' }

  const payload = {
    templateStyle: form.value.templateStyle,
    institutionName: (form.value.institutionName || '').trim(),
    footerLegend: (form.value.footerLegend || '').trim(),
    contactInfo: (form.value.contactInfo || '').trim(),
    copyrightText: (form.value.copyrightText || '').trim()
  }

  if (
    !payload.institutionName ||
    !payload.footerLegend ||
    !payload.contactInfo ||
    !payload.copyrightText
  ) {
    saveFeedback.value = {
      type: 'error',
      message: 'Todos los campos del encabezado y pie de página son obligatorios.'
    }
    notify(saveFeedback.value.message, 'warning')
    return
  }

  isSaving.value = true
  try {
    const res = await updateEmailTemplateConfig(payload)
    const normalized = normalizeConfig(res?.data || res || payload)
    form.value = { ...normalized }
    savedSnapshot.value = { ...normalized }
    saveFeedback.value = {
      type: 'success',
      message: 'Plantilla y configuración de correos electrónicos guardadas correctamente.'
    }
    notify('Plantilla de correos actualizada exitosamente.', 'success')
  } catch (err) {
    const msg = err?.message || 'Error al guardar la configuración de correos.'
    saveFeedback.value = { type: 'error', message: msg }
    notify(msg, 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleSendTestEmail() {
  testFeedback.value = { type: '', message: '' }
  const target = (testEmail.value || '').trim()
  const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

  if (!target || !emailRegex.test(target)) {
    testFeedback.value = {
      type: 'error',
      message: 'Ingresa una dirección de correo electrónico válida para enviar la prueba.'
    }
    return
  }

  isSendingTest.value = true
  try {
    await sendTestEmailTemplate(target)
    testFeedback.value = {
      type: 'success',
      message: `Correo de prueba enviado correctamente a ${target}.`
    }
    notify(`Correo de prueba enviado a ${target}.`, 'success')
  } catch (err) {
    const msg = err?.message || 'No fue posible enviar el correo de prueba.'
    testFeedback.value = { type: 'error', message: msg }
    notify(msg, 'error')
  } finally {
    isSendingTest.value = false
  }
}

onMounted(() => {
  loadConfig()
})
</script>

<template>
  <section
    v-if="isSuperAdmin"
    class="config-card email-config-section"
    data-testid="email-template-config-section"
  >
    <div class="card-head">
      <div class="head-left">
        <div class="icon-circle email-icon-box">
          <Mail :size="22" />
        </div>
        <div>
          <h2>Personalización de Correos Electrónicos</h2>
          <p>
            Define el estilo visual, el encabezado institucional y la información del pie de página para los correos salientes de pagos y avisos
          </p>
        </div>
      </div>

      <span v-if="hasUnsavedChanges" class="unsaved-pill">
        Cambios sin guardar
      </span>
    </div>

    <div v-if="isLoading" class="loading-state">
      <Loader2 :size="22" class="spin" />
      <span>Cargando configuración de plantillas de correo...</span>
    </div>

    <div v-else class="email-config-body">
      <div v-if="loadError" class="alert-box error">
        <AlertTriangle :size="18" />
        <span>{{ loadError }}</span>
      </div>

      <!-- 1. SELECTOR DE ESTILO VISUAL DE PLANTILLA -->
      <div class="subsection-block">
        <div class="subsection-header">
          <h3>Estilo Visual de Plantilla</h3>
          <p>Selecciona la paleta de colores y estructura que aplicará a todos los correos enviados por la plataforma</p>
        </div>

        <div class="email-styles-grid">
          <div
            v-for="styleItem in EMAIL_TEMPLATE_STYLES"
            :key="styleItem.id"
            class="style-card"
            :class="{ active: form.templateStyle === styleItem.id }"
            role="button"
            tabindex="0"
            :aria-pressed="form.templateStyle === styleItem.id"
            :data-testid="`email-style-card-${styleItem.id}`"
            @click="selectTemplateStyle(styleItem.id)"
            @keydown.enter.prevent="selectTemplateStyle(styleItem.id)"
            @keydown.space.prevent="selectTemplateStyle(styleItem.id)"
          >
            <!-- Miniatura visual del correo -->
            <div
              class="style-thumb-canvas"
              :style="{ backgroundColor: styleItem.palette.outerBg }"
            >
              <div
                class="style-thumb-card"
                :style="{ borderColor: styleItem.palette.cardBorder }"
              >
                <div
                  class="thumb-accent-bar"
                  :style="{ backgroundColor: styleItem.palette.accentBar }"
                ></div>
                <div
                  class="thumb-header"
                  :style="{
                    backgroundColor: styleItem.palette.headerBg,
                    borderBottomColor: styleItem.palette.headerBottomBorder
                  }"
                >
                  <span
                    class="thumb-eyebrow"
                    :style="{ backgroundColor: styleItem.palette.headerEyebrow }"
                  ></span>
                  <span
                    class="thumb-title"
                    :style="{ backgroundColor: styleItem.palette.headerTitle }"
                  ></span>
                </div>
                <div class="thumb-body">
                  <div
                    class="thumb-highlight"
                    :style="{
                      backgroundColor: styleItem.palette.highlightBg,
                      borderColor: styleItem.palette.summaryBorder
                    }"
                  >
                    <span
                      class="thumb-amount"
                      :style="{ backgroundColor: styleItem.palette.highlightValue }"
                    ></span>
                  </div>
                  <div class="thumb-lines">
                    <span class="thumb-line"></span>
                    <span class="thumb-line short"></span>
                  </div>
                </div>
                <div
                  class="thumb-footer"
                  :style="{
                    backgroundColor: styleItem.palette.footerBg,
                    borderTopColor: styleItem.palette.footerDivider
                  }"
                >
                  <span class="thumb-footer-line"></span>
                </div>
              </div>
            </div>

            <div class="style-card-info">
              <div class="style-card-title-row">
                <strong>{{ styleItem.name }}</strong>
                <span
                  v-if="form.templateStyle === styleItem.id"
                  class="active-pill"
                >
                  <Check :size="12" /> Activo
                </span>
              </div>
              <p>{{ styleItem.subtitle }}</p>
            </div>
          </div>
        </div>
      </div>

      <!-- 2. WORKSPACE HORIZONTAL EN DESKTOP: FORMULARIO + VISTA PREVIA EN TIEMPO REAL -->
      <div class="email-workspace-grid">
        <!-- COLUMNA IZQUIERDA: FORMULARIO + ENVÍO DE PRUEBA -->
        <div class="editor-column">
          <form class="email-editor-form" @submit.prevent="handleSave">
            <div class="subsection-header">
              <h3>Encabezado y Pie de Página (Footer)</h3>
              <p>Los textos editados se reflejan en tiempo real en la vista previa y se aplican a todos los avisos</p>
            </div>

            <div
              v-if="saveFeedback.message"
              class="alert-box"
              :class="saveFeedback.type"
              data-testid="email-save-feedback"
            >
              <CheckCircle2 v-if="saveFeedback.type === 'success'" :size="18" />
              <Info v-else-if="saveFeedback.type === 'info'" :size="18" />
              <AlertTriangle v-else :size="18" />
              <span>{{ saveFeedback.message }}</span>
            </div>

            <div class="editor-grid-2">
              <div class="form-group">
                <label for="email-institution-name">
                  <Building2 :size="14" />
                  <span>Nombre de la institución en el encabezado</span>
                </label>
                <input
                  id="email-institution-name"
                  v-model="form.institutionName"
                  type="text"
                  maxlength="200"
                  required
                  class="form-control"
                  placeholder="Ej. Casa de la Cultura de Tlaxiaco"
                />
              </div>

              <div class="form-group">
                <label for="email-copyright-text">
                  <Copyright :size="14" />
                  <span>Texto de pie de página / copyright</span>
                </label>
                <input
                  id="email-copyright-text"
                  v-model="form.copyrightText"
                  type="text"
                  maxlength="300"
                  required
                  class="form-control"
                  placeholder="Ej. © 2026 Casa de la Cultura • Heroica Ciudad de Tlaxiaco, Oaxaca"
                />
              </div>
            </div>

            <div class="form-group">
              <div class="label-row">
                <label for="email-contact-info">
                  <Phone :size="14" />
                  <span>Datos de contacto (dirección, teléfono/WhatsApp, horario o correo)</span>
                </label>
                <span class="char-counter">{{ (form.contactInfo || '').length }}/600</span>
              </div>
              <textarea
                id="email-contact-info"
                v-model="form.contactInfo"
                rows="2"
                maxlength="600"
                required
                class="form-control textarea-control"
                placeholder="Dirección, teléfono/WhatsApp, horario de atención y correo oficial"
              ></textarea>
            </div>

            <div class="form-group">
              <div class="label-row">
                <label for="email-footer-legend">
                  <FileText :size="14" />
                  <span>Leyenda inferior / aviso legal</span>
                </label>
                <span class="char-counter">{{ (form.footerLegend || '').length }}/600</span>
              </div>
              <textarea
                id="email-footer-legend"
                v-model="form.footerLegend"
                rows="3"
                maxlength="600"
                required
                class="form-control textarea-control"
                placeholder="Ej. Este correo fue generado automáticamente. Por favor no respondas a esta dirección..."
              ></textarea>
            </div>

            <div class="editor-actions-bar">
              <button
                type="button"
                class="secondary-btn-action"
                :disabled="isSaving"
                data-testid="btn-reset-email-defaults"
                @click="handleResetDefaults"
              >
                <RotateCcw :size="16" />
                <span>Restablecer valores predeterminados</span>
              </button>

              <button
                type="submit"
                class="primary-btn-action"
                :disabled="isSaving"
                data-testid="btn-save-email-config"
              >
                <Loader2 v-if="isSaving" :size="16" class="spin" />
                <Save v-else :size="16" />
                <span>{{ isSaving ? 'Guardando...' : 'Guardar cambios' }}</span>
              </button>
            </div>
          </form>

          <!-- SUB-PANEL: ENVIAR CORREO DE PRUEBA -->
          <div class="test-email-box">
            <div class="test-email-head">
              <div class="test-email-title">
                <Send :size="16" />
                <h4>Enviar correo de prueba</h4>
              </div>
              <p>
                Comprueba cómo llega la plantilla HTML guardada a un buzón real (Gmail, Outlook o móvil).
              </p>
            </div>

            <div v-if="hasUnsavedChanges" class="test-hint-banner">
              <Info :size="15" />
              <span>
                Tienes cambios pendientes en el formulario. Guarda tus cambios antes de enviar la prueba para reflejar la edición actual.
              </span>
            </div>

            <form class="test-email-row" @submit.prevent="handleSendTestEmail">
              <div class="test-email-input-wrap">
                <Mail :size="16" class="input-prefix-icon" />
                <input
                  id="email-test-recipient"
                  v-model="testEmail"
                  type="email"
                  required
                  class="form-control with-prefix"
                  placeholder="correo.destino@ejemplo.com"
                  data-testid="input-test-email"
                />
              </div>

              <button
                type="submit"
                class="test-send-btn"
                :disabled="isSendingTest"
                data-testid="btn-send-test-email"
              >
                <Loader2 v-if="isSendingTest" :size="16" class="spin" />
                <Send v-else :size="16" />
                <span>{{ isSendingTest ? 'Enviando...' : 'Enviar correo de prueba' }}</span>
              </button>
            </form>

            <div
              v-if="testFeedback.message"
              class="alert-box"
              :class="testFeedback.type"
              data-testid="email-test-feedback"
            >
              <CheckCircle2 v-if="testFeedback.type === 'success'" :size="17" />
              <AlertTriangle v-else :size="17" />
              <span>{{ testFeedback.message }}</span>
            </div>
          </div>
        </div>

        <!-- COLUMNA DERECHA: VISTA PREVIA EN TIEMPO REAL (LIVE PREVIEW) -->
        <div class="preview-column" data-testid="email-live-preview">
          <div class="preview-toolbar">
            <div class="preview-toolbar-title">
              <Eye :size="16" />
              <h3>Vista previa en tiempo real</h3>
            </div>

            <div class="preview-tabs" role="tablist" aria-label="Tipo de correo en vista previa">
              <button
                v-for="tab in previewTabs"
                :key="tab.id"
                type="button"
                role="tab"
                class="preview-tab-btn"
                :class="{ active: activePreviewType === tab.id }"
                :aria-selected="activePreviewType === tab.id"
                :data-testid="`preview-tab-${tab.id}`"
                @click="activePreviewType = tab.id"
              >
                <component :is="tab.icon" :size="14" />
                <span>{{ tab.label }}</span>
              </button>
            </div>
          </div>

          <!-- Cabecera simulada del cliente de correo -->
          <div class="email-client-meta">
            <div class="meta-line">
              <span class="meta-label">Asunto:</span>
              <strong class="meta-value">{{ activePreview.subject }}</strong>
            </div>
            <div class="meta-line">
              <span class="meta-label">Para:</span>
              <span class="meta-value">{{ activePreview.recipientName }} &lt;{{ activePreview.recipientEmail }}&gt;</span>
            </div>
          </div>

          <!-- Lienzo aislado del correo HTML (mantiene colores reales del correo en todos los temas) -->
          <div
            class="email-canvas-outer"
            :style="{ backgroundColor: activePalette.outerBg }"
          >
            <div
              class="email-doc-card"
              :style="{ borderColor: activePalette.cardBorder }"
            >
              <div
                class="email-doc-accent"
                :style="{ backgroundColor: activePalette.accentBar }"
              ></div>

              <!-- Banner / Header -->
              <div
                class="email-doc-header"
                :style="{
                  backgroundColor: activePalette.headerBg,
                  borderBottomColor: activePalette.headerBottomBorder
                }"
              >
                <p
                  class="email-doc-eyebrow"
                  :style="{ color: activePalette.headerEyebrow }"
                >
                  {{ previewInstitutionName }}
                </p>
                <h4
                  class="email-doc-title"
                  :style="{ color: activePalette.headerTitle }"
                >
                  {{ activePreview.bannerTitle }}
                </h4>
                <span
                  class="email-doc-badge"
                  :style="{
                    backgroundColor: activeBadgeColors.bg,
                    color: activeBadgeColors.text,
                    borderColor: activeBadgeColors.border
                  }"
                >
                  {{ activePreview.statusBadge }}
                </span>
              </div>

              <!-- Body -->
              <div class="email-doc-body">
                <p class="email-doc-greeting">
                  Hola {{ activePreview.recipientName }},
                </p>
                <p class="email-doc-intro">
                  {{ activePreview.introMessage }}
                </p>

                <!-- Bloque de resumen destacado -->
                <div
                  class="email-doc-summary"
                  :style="{
                    backgroundColor: activePalette.summaryBg,
                    borderColor: activePalette.summaryBorder
                  }"
                >
                  <div
                    class="email-doc-highlight"
                    :style="{
                      backgroundColor: activePalette.highlightBg,
                      borderBottomColor: activePalette.summaryBorder
                    }"
                  >
                    <span
                      class="email-doc-highlight-label"
                      :style="{ color: activePalette.highlightLabel }"
                    >
                      {{ activePreview.highlightLabel }}
                    </span>
                    <strong
                      class="email-doc-highlight-value"
                      :style="{ color: activePalette.highlightValue }"
                    >
                      {{ activePreview.highlightValue }}
                    </strong>
                  </div>

                  <div class="email-doc-rows">
                    <div
                      v-for="(row, idx) in activePreview.detailRows"
                      :key="row.label"
                      class="email-doc-row"
                      :style="{
                        borderBottomColor:
                          idx < activePreview.detailRows.length - 1
                            ? activePalette.rowDivider
                            : 'transparent'
                      }"
                    >
                      <span class="email-doc-row-label">{{ row.label }}</span>
                      <span class="email-doc-row-value">{{ row.value }}</span>
                    </div>
                  </div>
                </div>

                <!-- Nota aclaratoria -->
                <div
                  class="email-doc-note"
                  :style="{ borderLeftColor: activePalette.accentBar }"
                >
                  {{ activePreview.closingNote }}
                </div>
              </div>

              <!-- Footer dinámico -->
              <div
                class="email-doc-footer"
                :style="{
                  backgroundColor: activePalette.footerBg,
                  borderTopColor: activePalette.footerDivider
                }"
              >
                <p class="email-doc-footer-legend">{{ previewFooterLegend }}</p>
                <p class="email-doc-footer-contact">{{ previewContactInfo }}</p>
                <p class="email-doc-footer-copy">{{ previewCopyrightText }}</p>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.email-config-section {
  margin-top: 24px;
  background: var(--surface-bg, #ffffff);
  border-radius: 16px;
  border: 1px solid var(--border-color, #e2e8f0);
  box-shadow: 0 4px 12px rgba(15, 23, 42, 0.04);
  padding: 24px;
  display: flex;
  flex-direction: column;
}

.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
  padding-bottom: 18px;
  border-bottom: 1px solid var(--border-color, #f1f5f9);
  margin-bottom: 22px;
}

.head-left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.icon-circle.email-icon-box {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: var(--module-icon-bg, #eef2ff);
  border: 1px solid var(--module-icon-border, #c7d2fe);
  color: var(--module-icon-color, #4051a3);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.card-head h2 {
  font-size: var(--card-title-size, 17px);
  font-weight: var(--card-title-weight, 700);
  color: var(--text-primary, #0f172a);
  margin: 0;
}

.card-head p {
  font-size: 13px;
  color: var(--text-secondary, #64748b);
  margin: 2px 0 0 0;
}

.unsaved-pill {
  display: inline-flex;
  align-items: center;
  padding: 4px 12px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
  background: #fffbeb;
  color: #b45309;
  border: 1px solid #fde68a;
}

.loading-state {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 40px;
  color: var(--text-secondary, #64748b);
  font-size: 14px;
}

.email-config-body {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.subsection-block {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.subsection-header h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.subsection-header p {
  margin: 3px 0 0 0;
  font-size: 12.5px;
  color: var(--text-secondary, #64748b);
}

/* 4 TARJETAS DE ESTILO */
.email-styles-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

@media (max-width: 1120px) {
  .email-styles-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .email-styles-grid {
    grid-template-columns: 1fr;
  }
}

.style-card {
  border: 2px solid var(--border-color, #e2e8f0);
  border-radius: 14px;
  overflow: hidden;
  cursor: pointer;
  background: var(--surface-subtle, #f8fafc);
  transition: all 0.2s ease;
  display: flex;
  flex-direction: column;
}

.style-card:hover {
  transform: translateY(-2px);
  border-color: var(--accent-soft-border, #cbd5e1);
  box-shadow: 0 8px 18px rgba(15, 23, 42, 0.08);
}

.style-card.active {
  border-color: var(--accent-primary, #4051a3);
  background: var(--surface-bg, #ffffff);
  box-shadow: 0 0 0 3px var(--accent-soft-bg, rgba(64, 81, 163, 0.16));
}

.style-thumb-canvas {
  padding: 10px 12px;
  border-bottom: 1px solid var(--border-color, #e2e8f0);
}

.style-thumb-card {
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.thumb-accent-bar {
  height: 3px;
  width: 100%;
}

.thumb-header {
  padding: 8px 10px;
  border-bottom: 1px solid transparent;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.thumb-eyebrow {
  height: 3px;
  width: 48%;
  border-radius: 2px;
  opacity: 0.9;
}

.thumb-title {
  height: 5px;
  width: 72%;
  border-radius: 2px;
}

.thumb-body {
  padding: 8px 10px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  background: #ffffff;
}

.thumb-highlight {
  padding: 5px 7px;
  border-radius: 4px;
  border: 1px solid transparent;
}

.thumb-amount {
  display: block;
  height: 5px;
  width: 44%;
  border-radius: 2px;
}

.thumb-lines {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.thumb-line {
  height: 3px;
  width: 92%;
  border-radius: 2px;
  background: #cbd5e1;
}

.thumb-line.short {
  width: 58%;
}

.thumb-footer {
  padding: 5px 10px;
  border-top: 1px solid transparent;
}

.thumb-footer-line {
  display: block;
  height: 3px;
  width: 68%;
  border-radius: 2px;
  background: #94a3b8;
  opacity: 0.55;
}

.style-card-info {
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.style-card-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.style-card-title-row strong {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.active-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  background: #dcfce7;
  color: #15803d;
  font-size: 11px;
  font-weight: 700;
  border-radius: 12px;
}

.style-card-info p {
  margin: 0;
  font-size: 12px;
  color: var(--text-secondary, #64748b);
  line-height: 1.4;
}

/* WORKSPACE HORIZONTAL EN DESKTOP */
.email-workspace-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.02fr) minmax(0, 0.98fr);
  gap: 24px;
  align-items: start;
}

@media (max-width: 1180px) {
  .email-workspace-grid {
    grid-template-columns: 1fr;
  }
}

.editor-column {
  display: flex;
  flex-direction: column;
  gap: 20px;
  min-width: 0;
}

.email-editor-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 20px;
  border-radius: 14px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-subtle, #f8fafc);
}

.editor-grid-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

@media (max-width: 720px) {
  .editor-grid-2 {
    grid-template-columns: 1fr;
  }
}

.form-group {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.label-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.form-group label {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-primary, #334155);
}

.char-counter {
  font-size: 11px;
  font-weight: 600;
  color: var(--text-muted, #94a3b8);
}

.form-control {
  width: 100%;
  box-sizing: border-box;
  padding: 10px 13px;
  font-size: 13.5px;
  font-family: inherit;
  border-radius: 10px;
  border: 1px solid var(--border-color, #cbd5e1);
  background: var(--surface-bg, #ffffff);
  color: var(--text-primary, #0f172a);
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}

.form-control:focus {
  outline: none;
  border-color: var(--accent-primary, #4051a3);
  box-shadow: 0 0 0 3px var(--accent-soft-bg, rgba(64, 81, 163, 0.16));
}

.textarea-control {
  resize: vertical;
  min-height: 68px;
  line-height: 1.5;
}

.editor-actions-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding-top: 6px;
}

.secondary-btn-action {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 9px 14px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary, #475569);
  background: var(--surface-bg, #ffffff);
  border: 1px solid var(--border-color, #cbd5e1);
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.secondary-btn-action:hover:not(:disabled) {
  color: var(--text-primary, #0f172a);
  border-color: var(--accent-soft-border, #94a3b8);
}

.primary-btn-action {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 10px 18px;
  font-size: 13.5px;
  font-weight: 600;
  color: #ffffff;
  background: var(--accent-gradient, linear-gradient(135deg, #4051a3 0%, #5b6cd9 100%));
  border: none;
  border-radius: 10px;
  cursor: pointer;
  box-shadow: var(--accent-shadow, 0 4px 12px rgba(64, 81, 163, 0.22));
  transition: all 0.2s ease;
}

.primary-btn-action:hover:not(:disabled) {
  background: var(--accent-gradient-hover, linear-gradient(135deg, #313f82 0%, #4051a3 100%));
  transform: translateY(-1px);
}

.primary-btn-action:disabled,
.secondary-btn-action:disabled,
.test-send-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
  transform: none;
}

/* SUB-PANEL CORREO DE PRUEBA */
.test-email-box {
  padding: 18px 20px;
  border-radius: 14px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-subtle, #f8fafc);
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.test-email-head .test-email-title {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--text-primary, #0f172a);
}

.test-email-head h4 {
  margin: 0;
  font-size: 14.5px;
  font-weight: 700;
}

.test-email-head p {
  margin: 4px 0 0 0;
  font-size: 12.5px;
  color: var(--text-secondary, #64748b);
}

.test-hint-banner {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 10px 12px;
  border-radius: 10px;
  background: #fffbeb;
  border: 1px solid #fde68a;
  color: #92400e;
  font-size: 12px;
  line-height: 1.45;
}

.test-email-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.test-email-input-wrap {
  position: relative;
  flex: 1 1 240px;
  min-width: 0;
}

.input-prefix-icon {
  position: absolute;
  left: 12px;
  top: 50%;
  transform: translateY(-50%);
  color: var(--text-muted, #94a3b8);
  pointer-events: none;
}

.form-control.with-prefix {
  padding-left: 36px;
}

.test-send-btn {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 10px 16px;
  font-size: 13px;
  font-weight: 600;
  color: var(--accent-soft-text, #4051a3);
  background: var(--accent-soft-bg, #eef2ff);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  border-radius: 10px;
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.2s ease;
}

.test-send-btn:hover:not(:disabled) {
  background: var(--accent-primary, #4051a3);
  border-color: var(--accent-primary, #4051a3);
  color: #ffffff;
}

/* ALERTAS */
.alert-box {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 14px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 500;
}

.alert-box.success {
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
  color: #065f46;
}

.alert-box.error {
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #b91c1c;
}

.alert-box.info {
  background: #eff6ff;
  border: 1px solid #bfdbfe;
  color: #1e40af;
}

/* COLUMNA DERECHA: LIVE PREVIEW */
.preview-column {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 14px;
  overflow: hidden;
  background: var(--surface-bg, #ffffff);
  min-width: 0;
}

.preview-toolbar {
  padding: 14px 16px;
  border-bottom: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-subtle, #f8fafc);
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.preview-toolbar-title {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--text-primary, #0f172a);
}

.preview-toolbar-title h3 {
  margin: 0;
  font-size: 14.5px;
  font-weight: 700;
}

.preview-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.preview-tab-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 11px;
  font-size: 12px;
  font-weight: 600;
  border-radius: 9px;
  border: 1px solid var(--border-color, #cbd5e1);
  background: var(--surface-bg, #ffffff);
  color: var(--text-secondary, #475569);
  cursor: pointer;
  transition: all 0.18s ease;
}

.preview-tab-btn:hover {
  color: var(--text-primary, #0f172a);
  border-color: var(--accent-soft-border, #94a3b8);
}

.preview-tab-btn.active {
  background: var(--accent-soft-bg, #eef2ff);
  border-color: var(--accent-primary, #4051a3);
  color: var(--accent-soft-text, #4051a3);
}

.email-client-meta {
  padding: 12px 16px;
  border-bottom: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-bg, #ffffff);
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
}

.meta-line {
  display: flex;
  align-items: baseline;
  gap: 6px;
  flex-wrap: wrap;
}

.meta-label {
  color: var(--text-muted, #64748b);
  font-weight: 600;
}

.meta-value {
  color: var(--text-primary, #0f172a);
  word-break: break-word;
}

/* LIENZO DEL CORREO (Aislado para fidelidad cromática) */
.email-canvas-outer {
  padding: 18px 14px;
  transition: background-color 0.2s ease;
}

.email-doc-card {
  max-width: 560px;
  margin: 0 auto;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  overflow: hidden;
  color: #1f2937;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.06);
}

.email-doc-accent {
  height: 5px;
  width: 100%;
}

.email-doc-header {
  padding: 20px 22px;
  border-bottom: 1px solid transparent;
}

.email-doc-eyebrow {
  margin: 0 0 6px 0;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 1px;
  text-transform: uppercase;
}

.email-doc-title {
  margin: 0;
  font-size: 18px;
  line-height: 1.3;
  font-weight: 700;
}

.email-doc-badge {
  display: inline-block;
  margin-top: 12px;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 10.5px;
  font-weight: 700;
  letter-spacing: 0.5px;
  text-transform: uppercase;
  border: 1px solid transparent;
}

.email-doc-body {
  padding: 20px 22px 18px 22px;
  background: #ffffff;
}

.email-doc-greeting {
  margin: 0 0 10px 0;
  font-size: 14.5px;
  font-weight: 600;
  color: #111827;
}

.email-doc-intro {
  margin: 0 0 16px 0;
  font-size: 12.5px;
  line-height: 1.6;
  color: #374151;
}

.email-doc-summary {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  overflow: hidden;
  margin-bottom: 16px;
}

.email-doc-highlight {
  padding: 14px 16px;
  border-bottom: 1px solid transparent;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.email-doc-highlight-label {
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.7px;
  text-transform: uppercase;
}

.email-doc-highlight-value {
  font-size: 21px;
  line-height: 1.2;
  font-weight: 800;
}

.email-doc-rows {
  padding: 6px 16px 10px 16px;
}

.email-doc-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  padding: 8px 0;
  border-bottom: 1px solid transparent;
  font-size: 12px;
}

.email-doc-row-label {
  color: #4b5563;
  font-weight: 600;
}

.email-doc-row-value {
  color: #111827;
  font-weight: 600;
  text-align: right;
}

.email-doc-note {
  padding: 11px 13px;
  border-radius: 4px;
  background: #f9fafb;
  border-left: 4px solid #4051a3;
  font-size: 12px;
  line-height: 1.55;
  color: #374151;
}

.email-doc-footer {
  padding: 16px 22px 18px 22px;
  border-top: 1px solid transparent;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.email-doc-footer-legend {
  margin: 0;
  font-size: 11px;
  line-height: 1.55;
  color: #4b5563;
  white-space: pre-line;
}

.email-doc-footer-contact {
  margin: 0;
  font-size: 11px;
  line-height: 1.55;
  font-weight: 500;
  color: #374151;
  white-space: pre-line;
}

.email-doc-footer-copy {
  margin: 0;
  font-size: 10.5px;
  line-height: 1.4;
  color: #6b7280;
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}

/* ADAPTACIÓN EXPLÍCITA PARA MODO OSCURO Y SALMÓN */
:global([data-theme="dark"]) .email-config-section .active-pill {
  background: #064e3b;
  color: #6ee7b7;
}

:global([data-theme="dark"]) .email-config-section .unsaved-pill,
:global([data-theme="dark"]) .email-config-section .test-hint-banner {
  background: rgba(245, 158, 11, 0.14);
  border-color: rgba(245, 158, 11, 0.35);
  color: #fcd34d;
}

:global([data-theme="dark"]) .email-config-section .alert-box.success {
  background: rgba(16, 185, 129, 0.14);
  border-color: rgba(16, 185, 129, 0.35);
  color: #6ee7b7;
}

:global([data-theme="dark"]) .email-config-section .alert-box.error {
  background: rgba(239, 68, 68, 0.14);
  border-color: rgba(239, 68, 68, 0.35);
  color: #fca5a5;
}

:global([data-theme="dark"]) .email-config-section .alert-box.info {
  background: rgba(59, 130, 246, 0.14);
  border-color: rgba(59, 130, 246, 0.35);
  color: #93c5fd;
}

:global([data-theme="salmon"]) .email-config-section .active-pill {
  background: #9e1232;
  color: #ffffff;
}
</style>
