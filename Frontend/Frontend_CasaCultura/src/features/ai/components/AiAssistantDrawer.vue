<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import {
  AlertCircle,
  ArrowUpRight,
  Bot,
  CheckCircle2,
  Compass,
  Database,
  FileDown,
  Loader2,
  RotateCcw,
  Send,
  ShieldCheck,
  Sparkles,
  Trash2,
  X,
} from 'lucide-vue-next'
import {
  buildSummaryFilename,
  clearAiMemory,
  downloadPdfBlob,
  exportAiSummaryPdf,
  sendAiChatMessage,
} from '../../../services/aiService.js'
import {
  getAiRoleLabel,
  getStoredAiUserRole,
  isAiRoleAllowed,
  normalizeAiRole,
  resolveAiViewContext,
} from '../aiSuggestions.js'
import { parseStructuredMarkdown } from '../aiMarkdownParser.js'

const props = defineProps({
  /** Permite a vistas sin subrutas (ej. SupervisorPortalView) informar el módulo activo. */
  vistaOverride: {
    type: String,
    default: '',
  },
  /** Etiqueta legible opcional para la vista actual. */
  vistaLabelOverride: {
    type: String,
    default: '',
  },
  /** Opcional para pruebas o escenarios controlados; por defecto lee el rol autenticado. */
  roleOverride: {
    type: String,
    default: '',
  },
})

let route = null
try {
  route = useRoute()
} catch {
  route = null
}

const sessionRole = ref(getStoredAiUserRole())

const activeRole = computed(() => {
  if (props.roleOverride) {
    return normalizeAiRole(props.roleOverride)
  }
  return normalizeAiRole(sessionRole.value)
})

const isAuthorizedRole = computed(() => isAiRoleAllowed(activeRole.value))
const roleLabel = computed(() => getAiRoleLabel(activeRole.value))

const viewContext = computed(() => resolveAiViewContext({
  role: activeRole.value,
  vistaOverride: props.vistaOverride,
  vistaLabelOverride: props.vistaLabelOverride,
  route,
}))

const isOpen = ref(false)
const inputMessage = ref('')
const messages = ref([])
const isLoading = ref(false)
const isClearing = ref(false)
const exportingMessageId = ref(null)
const errorState = ref(null)
const statusNotice = ref('')
const lastFailedPrompt = ref('')
const activeModel = ref('gemma4:e2b')

const messagesContainerRef = ref(null)
const inputRef = ref(null)

let noticeTimer = null

const latestAssistantMessage = computed(() => {
  for (let i = messages.value.length - 1; i >= 0; i -= 1) {
    if (messages.value[i].role === 'assistant' && messages.value[i].exportable) {
      return messages.value[i]
    }
  }
  return null
})

const isExportingPrimary = computed(
  () => exportingMessageId.value !== null
    && latestAssistantMessage.value
    && exportingMessageId.value === latestAssistantMessage.value.id
)

function showStatusNotice(text) {
  statusNotice.value = text
  if (noticeTimer) {
    clearTimeout(noticeTimer)
  }
  noticeTimer = setTimeout(() => {
    statusNotice.value = ''
  }, 3500)
}

function formatMessageTime(isoOrDate) {
  try {
    const date = isoOrDate ? new Date(isoOrDate) : new Date()
    if (Number.isNaN(date.getTime())) return ''
    return date.toLocaleTimeString('es-MX', {
      hour: '2-digit',
      minute: '2-digit',
    })
  } catch {
    return ''
  }
}

function parseStructuredContent(content) {
  return parseStructuredMarkdown(content)
}

async function scrollToBottom() {
  await nextTick()
  const el = messagesContainerRef.value
  if (el) {
    el.scrollTop = el.scrollHeight
  }
}

function openDrawer() {
  if (!isAuthorizedRole.value) return
  isOpen.value = true
  nextTick(() => {
    inputRef.value?.focus?.()
    scrollToBottom()
  })
}

function closeDrawer() {
  isOpen.value = false
}

function toggleDrawer() {
  if (isOpen.value) {
    closeDrawer()
  } else {
    openDrawer()
  }
}

async function sendMessage(rawPrompt = null) {
  if (!isAuthorizedRole.value || isLoading.value) return

  const text = (typeof rawPrompt === 'string' ? rawPrompt : inputMessage.value).trim()
  if (!text) return

  errorState.value = null
  lastFailedPrompt.value = ''

  if (typeof rawPrompt !== 'string') {
    inputMessage.value = ''
  }

  const currentVista = viewContext.value.vistaActual
  const currentVistaLabel = viewContext.value.vistaLabel

  messages.value.push({
    id: `user-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
    role: 'user',
    content: text,
    vistaActual: currentVista,
    vistaLabel: currentVistaLabel,
    timestamp: new Date().toISOString(),
  })

  isLoading.value = true
  await scrollToBottom()

  try {
    const response = await sendAiChatMessage({
      message: text,
      vistaActual: currentVista,
    })

    if (response?.model) {
      activeModel.value = response.model
    }

    const rawSources = Array.isArray(response?.sources) ? response.sources.slice(0, 2) : []
    const isExportable = typeof response?.exportable === 'boolean'
      ? response.exportable
      : rawSources.length > 0

    messages.value.push({
      id: `assistant-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      role: 'assistant',
      content: response?.reply || 'No se recibió contenido del asistente.',
      model: response?.model || activeModel.value,
      vistaActual: response?.vistaActual || currentVista,
      vistaLabel: currentVistaLabel,
      sources: isExportable ? rawSources : [],
      exportable: isExportable,
      timestamp: response?.timestamp || new Date().toISOString(),
    })
  } catch (err) {
    lastFailedPrompt.value = text
    errorState.value = {
      message: err?.message || 'El servicio local de IA no está disponible en este momento.',
      isLlmOffline: Boolean(err?.isLlmOffline),
    }
  } finally {
    isLoading.value = false
    await scrollToBottom()
  }
}

function handleSuggestionClick(suggestion) {
  if (!suggestion?.prompt || isLoading.value) return
  sendMessage(suggestion.prompt)
}

function handleRetryLastPrompt() {
  if (!lastFailedPrompt.value || isLoading.value) return
  sendMessage(lastFailedPrompt.value)
}

function handleInputKeydown(event) {
  if (event.key === 'Enter' && !event.shiftKey) {
    event.preventDefault()
    sendMessage()
  }
}

async function handleClearConversation() {
  if (!isAuthorizedRole.value || isClearing.value || isLoading.value) return

  isClearing.value = true
  errorState.value = null

  try {
    await clearAiMemory()
    messages.value = []
    lastFailedPrompt.value = ''
    showStatusNotice('Conversación y memoria corta reiniciadas.')
  } catch (err) {
    errorState.value = {
      message: err?.message || 'No fue posible limpiar la memoria del asistente.',
      isLlmOffline: Boolean(err?.isLlmOffline),
    }
  } finally {
    isClearing.value = false
  }
}

async function handleExportMessagePdf(messageItem) {
  if (!messageItem || messageItem.role !== 'assistant' || !messageItem.exportable || exportingMessageId.value) return

  exportingMessageId.value = messageItem.id
  errorState.value = null

  try {
    const title = `Resumen Institucional - ${messageItem.vistaLabel || viewContext.value.vistaLabel}`
    const { blob, filename } = await exportAiSummaryPdf({
      title,
      content: messageItem.content,
      vistaActual: messageItem.vistaActual || viewContext.value.vistaActual,
      sources: messageItem.sources || [],
    })

    downloadPdfBlob(blob, filename || buildSummaryFilename())
    showStatusNotice(`Documento descargado: ${filename || buildSummaryFilename()}`)
  } catch (err) {
    errorState.value = {
      message: err?.message || 'No fue posible generar el documento PDF del resumen.',
      isLlmOffline: false,
    }
  } finally {
    exportingMessageId.value = null
  }
}

function handleExportLatestSummary() {
  if (!latestAssistantMessage.value) return
  handleExportMessagePdf(latestAssistantMessage.value)
}

function handleGlobalKeydown(event) {
  if (event.key === 'Escape' && isOpen.value) {
    closeDrawer()
  }
}

function syncSessionRole() {
  sessionRole.value = getStoredAiUserRole()
}

watch(
  () => messages.value.length,
  () => {
    if (isOpen.value) {
      scrollToBottom()
    }
  }
)

onMounted(() => {
  syncSessionRole()
  if (typeof window !== 'undefined') {
    window.addEventListener('keydown', handleGlobalKeydown)
    window.addEventListener('storage', syncSessionRole)
  }
})

onBeforeUnmount(() => {
  if (noticeTimer) {
    clearTimeout(noticeTimer)
  }
  if (typeof window !== 'undefined') {
    window.removeEventListener('keydown', handleGlobalKeydown)
    window.removeEventListener('storage', syncSessionRole)
  }
})
</script>

<template>
  <div
    v-if="isAuthorizedRole"
    class="ai-assistant-root no-print"
    data-testid="ai-assistant-root"
  >
    <!-- Botón flotante discreto en esquina inferior derecha -->
    <button
      type="button"
      class="ai-fab-btn"
      :class="{ 'is-open': isOpen }"
      :aria-expanded="isOpen"
      aria-controls="ai-assistant-drawer-panel"
      aria-label="Abrir Asistente Institucional de IA"
      data-testid="ai-fab-button"
      @click="toggleDrawer"
    >
      <span class="ai-fab-icon">
        <X v-if="isOpen" :size="20" />
        <Sparkles v-else :size="20" />
      </span>
      <span class="ai-fab-label">{{ isOpen ? 'Cerrar IA' : 'Asistente IA' }}</span>
    </button>

    <!-- Fondo semitransparente -->
    <transition name="ai-fade">
      <div
        v-if="isOpen"
        class="ai-drawer-backdrop"
        data-testid="ai-drawer-backdrop"
        @click="closeDrawer"
      />
    </transition>

    <!-- Panel lateral deslizable -->
    <transition name="ai-slide">
      <aside
        v-if="isOpen"
        id="ai-assistant-drawer-panel"
        class="ai-drawer-panel"
        role="dialog"
        aria-modal="true"
        aria-label="Asistente Institucional IA"
        data-testid="ai-drawer-panel"
      >
        <!-- Encabezado del Asistente -->
        <header class="ai-drawer-header">
          <div class="ai-header-top">
            <div class="ai-brand-block">
              <div class="ai-brand-icon" aria-hidden="true">
                <Bot :size="20" />
              </div>
              <div class="ai-brand-text">
                <h2 class="ai-drawer-title">Asistente Institucional IA</h2>
                <p class="ai-drawer-subtitle">Consultas de solo lectura y guía operativa</p>
              </div>
            </div>

            <div class="ai-header-actions">
              <button
                type="button"
                class="ai-icon-btn ai-clear-btn"
                title="Limpiar conversación"
                aria-label="Limpiar conversación"
                :disabled="isLoading || isClearing"
                data-testid="ai-clear-btn"
                @click="handleClearConversation"
              >
                <Loader2 v-if="isClearing" :size="16" class="ai-spin" />
                <Trash2 v-else :size="16" />
                <span class="ai-clear-text">Limpiar conversación</span>
              </button>

              <button
                type="button"
                class="ai-icon-btn"
                title="Cerrar panel"
                aria-label="Cerrar panel del asistente"
                data-testid="ai-close-btn"
                @click="closeDrawer"
              >
                <X :size="18" />
              </button>
            </div>
          </div>

          <!-- Contexto activo: Rol y Vista -->
          <div class="ai-context-bar">
            <span class="ai-context-badge ai-role-badge" data-testid="ai-role-badge">
              <ShieldCheck :size="13" />
              <span>{{ roleLabel }}</span>
            </span>

            <span class="ai-context-badge ai-view-badge" data-testid="ai-view-badge">
              <Compass :size="13" />
              <span>Vista: {{ viewContext.vistaLabel }}</span>
            </span>
          </div>
        </header>

        <!-- Barra de 3 sugerencias rápidas contextuales -->
        <section class="ai-suggestions-section" aria-label="Sugerencias rápidas">
          <div class="ai-suggestions-header">
            <Sparkles :size="13" />
            <span>Sugerencias rápidas para {{ viewContext.vistaLabel }}</span>
          </div>
          <div class="ai-suggestions-grid" data-testid="ai-suggestions-list">
            <button
              v-for="(suggestion, idx) in viewContext.suggestions"
              :key="`${viewContext.vistaActual}-${idx}`"
              type="button"
              class="ai-suggestion-chip"
              :disabled="isLoading"
              :data-testid="`ai-suggestion-${idx}`"
              @click="handleSuggestionClick(suggestion)"
            >
              <span class="ai-suggestion-label">{{ suggestion.label }}</span>
              <ArrowUpRight :size="14" class="ai-suggestion-arrow" />
            </button>
          </div>
        </section>

        <!-- Notificación discreta de acción completada -->
        <div
          v-if="statusNotice"
          class="ai-notice-banner"
          role="status"
          data-testid="ai-status-notice"
        >
          <CheckCircle2 :size="15" />
          <span>{{ statusNotice }}</span>
        </div>

        <!-- Alerta de error / servicio LLM offline -->
        <div
          v-if="errorState"
          class="ai-error-banner"
          role="alert"
          data-testid="ai-error-banner"
        >
          <div class="ai-error-body">
            <AlertCircle :size="16" class="ai-error-icon" />
            <div class="ai-error-copy">
              <strong v-if="errorState.isLlmOffline" class="ai-error-title">
                Servicio de IA local no disponible
              </strong>
              <p class="ai-error-text">{{ errorState.message }}</p>
            </div>
          </div>
          <div class="ai-error-actions">
            <button
              v-if="lastFailedPrompt"
              type="button"
              class="ai-error-retry-btn"
              :disabled="isLoading"
              data-testid="ai-retry-btn"
              @click="handleRetryLastPrompt"
            >
              <RotateCcw :size="13" />
              <span>Reintentar</span>
            </button>
            <button
              type="button"
              class="ai-error-dismiss-btn"
              aria-label="Ocultar aviso de error"
              @click="errorState = null"
            >
              <X :size="14" />
            </button>
          </div>
        </div>

        <!-- Historial de conversación -->
        <div
          ref="messagesContainerRef"
          class="ai-messages-area"
          data-testid="ai-messages-area"
        >
          <!-- Estado vacío inicial -->
          <div v-if="messages.length === 0 && !isLoading" class="ai-empty-state" data-testid="ai-empty-state">
            <div class="ai-empty-icon">
              <Bot :size="26" />
            </div>
            <h3 class="ai-empty-title">Listo para analizar {{ viewContext.vistaLabel }}</h3>
            <p class="ai-empty-description">
              Responde únicamente con información real registrada en SIGEC según tus permisos de
              <strong>{{ roleLabel }}</strong>. Selecciona una sugerencia rápida o escribe tu consulta.
            </p>
          </div>

          <!-- Mensajes -->
          <article
            v-for="msg in messages"
            :key="msg.id"
            class="ai-message-row"
            :class="msg.role === 'user' ? 'is-user' : 'is-assistant'"
            :data-testid="`ai-message-${msg.role}`"
          >
            <div class="ai-message-bubble">
              <div class="ai-message-meta-top">
                <span class="ai-message-author">
                  {{ msg.role === 'user' ? 'Tú' : 'Asistente IA' }}
                </span>
                <span v-if="msg.timestamp" class="ai-message-time">
                  {{ formatMessageTime(msg.timestamp) }}
                </span>
              </div>

              <!-- Contenido de usuario (texto plano) -->
              <p v-if="msg.role === 'user'" class="ai-message-plain">
                {{ msg.content }}
              </p>

              <!-- Contenido del asistente (bloques seguros) -->
              <div v-else class="ai-message-structured">
                <template v-for="(block, bIdx) in parseStructuredContent(msg.content)" :key="bIdx">
                  <h4 v-if="block.type === 'heading'" class="ai-reply-heading">
                    <template v-for="(seg, sIdx) in block.segments" :key="sIdx">
                      <strong v-if="seg.bold">{{ seg.text }}</strong>
                      <code v-else-if="seg.code" class="ai-inline-code">{{ seg.text }}</code>
                      <template v-else>{{ seg.text }}</template>
                    </template>
                  </h4>

                  <hr v-else-if="block.type === 'divider'" class="ai-reply-divider" />

                  <div v-else-if="block.type === 'table'" class="ai-table-wrapper">
                    <table class="ai-reply-table">
                      <thead>
                        <tr>
                          <th
                            v-for="(headerCell, hIdx) in block.headers"
                            :key="hIdx"
                            :style="{ textAlign: headerCell.align }"
                          >
                            <template v-for="(seg, sIdx) in headerCell.segments" :key="sIdx">
                              <strong v-if="seg.bold">{{ seg.text }}</strong>
                              <code v-else-if="seg.code" class="ai-inline-code">{{ seg.text }}</code>
                              <template v-else>{{ seg.text }}</template>
                            </template>
                          </th>
                        </tr>
                      </thead>
                      <tbody>
                        <tr v-for="(row, rIdx) in block.rows" :key="rIdx">
                          <td
                            v-for="(cell, cIdx) in row"
                            :key="cIdx"
                            :style="{ textAlign: cell.align }"
                          >
                            <template v-for="(seg, sIdx) in cell.segments" :key="sIdx">
                              <strong v-if="seg.bold">{{ seg.text }}</strong>
                              <code v-else-if="seg.code" class="ai-inline-code">{{ seg.text }}</code>
                              <template v-else>{{ seg.text }}</template>
                            </template>
                          </td>
                        </tr>
                      </tbody>
                    </table>
                  </div>

                  <ul v-else-if="block.type === 'list'" class="ai-reply-list">
                    <li v-for="(itemSegments, iIdx) in block.items" :key="iIdx">
                      <template v-for="(seg, sIdx) in itemSegments" :key="sIdx">
                        <strong v-if="seg.bold">{{ seg.text }}</strong>
                        <code v-else-if="seg.code" class="ai-inline-code">{{ seg.text }}</code>
                        <template v-else>{{ seg.text }}</template>
                      </template>
                    </li>
                  </ul>

                  <p v-else class="ai-reply-paragraph">
                    <template v-for="(seg, sIdx) in block.segments" :key="sIdx">
                      <strong v-if="seg.bold">{{ seg.text }}</strong>
                      <code v-else-if="seg.code" class="ai-inline-code">{{ seg.text }}</code>
                      <template v-else>{{ seg.text }}</template>
                    </template>
                  </p>
                </template>
              </div>

              <!-- Pie de mensaje del asistente: fuentes exactas (máx 2) + botón PDF solo si es exportable -->
              <div v-if="msg.role === 'assistant' && msg.exportable" class="ai-message-footer">
                <div v-if="msg.sources && msg.sources.length > 0" class="ai-sources-list">
                  <Database :size="12" class="ai-sources-icon" />
                  <span
                    v-for="source in msg.sources.slice(0, 2)"
                    :key="source"
                    class="ai-source-pill"
                  >
                    {{ source }}
                  </span>
                </div>

                <button
                  type="button"
                  class="ai-inline-export-btn"
                  :disabled="Boolean(exportingMessageId)"
                  data-testid="ai-message-export-btn"
                  @click="handleExportMessagePdf(msg)"
                >
                  <Loader2
                    v-if="exportingMessageId === msg.id"
                    :size="13"
                    class="ai-spin"
                  />
                  <FileDown v-else :size="13" />
                  <span>{{ exportingMessageId === msg.id ? 'Generando...' : 'PDF' }}</span>
                </button>
              </div>
            </div>
          </article>

          <!-- Indicador de carga mientras Gemma 4 E2B responde -->
          <div
            v-if="isLoading"
            class="ai-loading-card"
            role="status"
            aria-live="polite"
            data-testid="ai-loading-indicator"
          >
            <Loader2 :size="17" class="ai-spin ai-loading-icon" />
            <div class="ai-loading-copy">
              <span class="ai-loading-title">Analizando datos registrados...</span>
              <span class="ai-loading-sub">Consultando {{ viewContext.vistaLabel }} con {{ activeModel }}</span>
            </div>
          </div>
        </div>

        <!-- Pie del panel: acción de exportación PDF + formulario de entrada -->
        <footer class="ai-drawer-footer">
          <div class="ai-export-bar">
            <button
              type="button"
              class="ai-primary-export-btn"
              :disabled="!latestAssistantMessage || Boolean(exportingMessageId) || isLoading"
              data-testid="ai-export-summary-btn"
              @click="handleExportLatestSummary"
            >
              <Loader2 v-if="isExportingPrimary" :size="15" class="ai-spin" />
              <FileDown v-else :size="15" />
              <span>
                {{ isExportingPrimary ? 'Generando documento PDF...' : 'Generar resumen en documento' }}
              </span>
            </button>
          </div>

          <form class="ai-input-form" @submit.prevent="sendMessage()">
            <textarea
              ref="inputRef"
              v-model="inputMessage"
              rows="2"
              class="ai-textarea"
              :disabled="isLoading"
              :placeholder="`Pregunta sobre ${viewContext.vistaLabel.toLowerCase()}...`"
              aria-label="Escribe tu consulta para el asistente de IA"
              data-testid="ai-message-input"
              @keydown="handleInputKeydown"
            />
            <button
              type="submit"
              class="ai-send-btn"
              :disabled="isLoading || !inputMessage.trim()"
              aria-label="Enviar consulta"
              data-testid="ai-send-btn"
            >
              <Loader2 v-if="isLoading" :size="18" class="ai-spin" />
              <Send v-else :size="18" />
            </button>
          </form>
        </footer>
      </aside>
    </transition>
  </div>
</template>

<style scoped>
.ai-assistant-root {
  font-family: inherit;
}

/* Botón flotante */
.ai-fab-btn {
  position: fixed;
  right: max(24px, env(safe-area-inset-right, 0px));
  bottom: calc(24px + env(safe-area-inset-bottom, 0px));
  z-index: 1080;
  display: inline-flex;
  align-items: center;
  gap: 9px;
  height: 46px;
  padding: 0 18px 0 14px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.18);
  background: var(--accent-gradient, linear-gradient(135deg, #4051a3 0%, #5b6cd9 100%));
  color: #ffffff;
  font-size: 13.5px;
  font-weight: 600;
  letter-spacing: -0.01em;
  cursor: pointer;
  box-shadow: var(--accent-shadow, 0 8px 24px rgba(64, 81, 163, 0.3));
  transition: transform 0.2s ease, box-shadow 0.2s ease, background 0.2s ease;
}

.ai-fab-btn:hover {
  background: var(--accent-gradient-hover, linear-gradient(135deg, #313f82 0%, #4051a3 100%));
  transform: translateY(-2px);
  box-shadow: 0 10px 28px rgba(15, 23, 42, 0.22);
}

.ai-fab-btn:focus-visible {
  outline: 2px solid var(--accent-primary, #4051a3);
  outline-offset: 3px;
}

.ai-fab-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.ai-fab-label {
  white-space: nowrap;
}

/* Backdrop */
.ai-drawer-backdrop {
  position: fixed;
  inset: 0;
  z-index: 1090;
  background-color: rgba(15, 23, 42, 0.52);
}

/* Panel lateral deslizable */
.ai-drawer-panel {
  position: fixed;
  top: 0;
  right: 0;
  bottom: 0;
  z-index: 1100;
  width: min(450px, 100vw);
  display: flex;
  flex-direction: column;
  background: var(--surface-bg, #ffffff);
  color: var(--text-primary, #0f172a);
  border-left: 1px solid var(--border-color, #e2e8f0);
  box-shadow: -12px 0 36px rgba(15, 23, 42, 0.16);
}

/* Encabezado */
.ai-drawer-header {
  padding: calc(16px + env(safe-area-inset-top, 0px)) 18px 14px;
  border-bottom: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-bg, #ffffff);
  display: flex;
  flex-direction: column;
  gap: 12px;
  flex-shrink: 0;
}

.ai-header-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.ai-brand-block {
  display: flex;
  align-items: center;
  gap: 11px;
  min-width: 0;
}

.ai-brand-icon {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--accent-soft-bg, #eef2ff);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  color: var(--accent-soft-text, #4051a3);
  flex-shrink: 0;
}

.ai-brand-text {
  min-width: 0;
}

.ai-drawer-title {
  margin: 0;
  font-size: 15.5px;
  font-weight: 700;
  line-height: 1.25;
  letter-spacing: -0.015em;
  color: var(--text-primary, #0f172a);
}

.ai-drawer-subtitle {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--text-secondary, #64748b);
  line-height: 1.3;
}

.ai-header-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.ai-icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  height: 32px;
  padding: 0 9px;
  border-radius: 8px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-subtle, #f8fafc);
  color: var(--text-secondary, #475569);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.ai-icon-btn:hover:not(:disabled) {
  background: var(--accent-soft-bg, #eef2ff);
  border-color: var(--accent-soft-border, #c7d2fe);
  color: var(--accent-soft-text, #4051a3);
}

.ai-icon-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.ai-clear-text {
  font-size: 11.5px;
  white-space: nowrap;
}

.ai-context-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.ai-context-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 600;
  line-height: 1.2;
}

.ai-role-badge {
  background: var(--accent-soft-bg, #eef2ff);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  color: var(--accent-soft-text, #4051a3);
}

.ai-view-badge {
  background: var(--surface-subtle, #f8fafc);
  border: 1px solid var(--border-color, #e2e8f0);
  color: var(--text-secondary, #475569);
}

/* Sugerencias rápidas */
.ai-suggestions-section {
  padding: 12px 18px;
  background: var(--surface-subtle, #f8fafc);
  border-bottom: 1px solid var(--border-color, #e2e8f0);
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex-shrink: 0;
}

.ai-suggestions-header {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--text-secondary, #64748b);
  text-transform: uppercase;
  letter-spacing: 0.03em;
}

.ai-suggestions-grid {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.ai-suggestion-chip {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 11px;
  border-radius: 9px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-bg, #ffffff);
  color: var(--text-primary, #0f172a);
  font-size: 12.5px;
  font-weight: 500;
  text-align: left;
  cursor: pointer;
  transition: border-color 0.16s ease, background 0.16s ease, color 0.16s ease, transform 0.14s ease;
}

.ai-suggestion-chip:hover:not(:disabled) {
  border-color: var(--accent-soft-border, #c7d2fe);
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #4051a3);
  transform: translateX(2px);
}

.ai-suggestion-chip:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.ai-suggestion-arrow {
  flex-shrink: 0;
  opacity: 0.7;
}

/* Banners de estado / error */
.ai-notice-banner {
  margin: 10px 18px 0;
  padding: 9px 12px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12.5px;
  font-weight: 500;
  background: var(--accent-soft-bg, #eef2ff);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  color: var(--accent-soft-text, #4051a3);
  flex-shrink: 0;
}

.ai-error-banner {
  margin: 10px 18px 0;
  padding: 10px 12px;
  border-radius: 10px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #991b1b;
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex-shrink: 0;
}

:global([data-theme='dark']) .ai-error-banner {
  background: rgba(127, 29, 29, 0.34);
  border-color: rgba(248, 113, 113, 0.4);
  color: #fecaca;
}

.ai-error-body {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.ai-error-icon {
  flex-shrink: 0;
  margin-top: 1px;
}

.ai-error-copy {
  min-width: 0;
}

.ai-error-title {
  display: block;
  font-size: 12.5px;
  font-weight: 700;
  margin-bottom: 2px;
}

.ai-error-text {
  margin: 0;
  font-size: 12px;
  line-height: 1.4;
}

.ai-error-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 6px;
}

.ai-error-retry-btn,
.ai-error-dismiss-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 9px;
  border-radius: 7px;
  border: 1px solid currentColor;
  background: transparent;
  color: inherit;
  font-size: 11.5px;
  font-weight: 600;
  cursor: pointer;
}

.ai-error-dismiss-btn {
  border-color: transparent;
  padding: 4px;
}

/* Área de mensajes */
.ai-messages-area {
  flex: 1;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 14px;
  background: var(--app-bg, #f5f6fa);
}

.ai-empty-state {
  margin: auto 0;
  padding: 24px 18px;
  border-radius: 14px;
  border: 1px dashed var(--border-color, #e2e8f0);
  background: var(--surface-bg, #ffffff);
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}

.ai-empty-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--accent-soft-bg, #eef2ff);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  color: var(--accent-soft-text, #4051a3);
}

.ai-empty-title {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.ai-empty-description {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.5;
  color: var(--text-secondary, #64748b);
  max-width: 340px;
}

/* Burbujas */
.ai-message-row {
  display: flex;
  width: 100%;
}

.ai-message-row.is-user {
  justify-content: flex-end;
}

.ai-message-row.is-assistant {
  justify-content: flex-start;
}

.ai-message-bubble {
  max-width: 92%;
  padding: 11px 14px;
  border-radius: 14px;
  display: flex;
  flex-direction: column;
  gap: 7px;
  word-break: break-word;
}

.ai-message-row.is-user .ai-message-bubble {
  background: var(--accent-primary, #4051a3);
  color: #ffffff;
  border-bottom-right-radius: 4px;
}

.ai-message-row.is-assistant .ai-message-bubble {
  width: 100%;
  max-width: 100%;
  background: var(--surface-bg, #ffffff);
  color: var(--text-primary, #0f172a);
  border: 1px solid var(--border-color, #e2e8f0);
  border-bottom-left-radius: 4px;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.04);
}

.ai-message-meta-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 11px;
  font-weight: 600;
}

.ai-message-row.is-user .ai-message-meta-top {
  color: rgba(255, 255, 255, 0.82);
}

.ai-message-row.is-assistant .ai-message-meta-top {
  color: var(--text-muted, #94a3b8);
}

.ai-message-plain {
  margin: 0;
  font-size: 13.5px;
  line-height: 1.48;
  white-space: pre-wrap;
}

.ai-message-structured {
  display: flex;
  flex-direction: column;
  gap: 7px;
  font-size: 13.5px;
  line-height: 1.52;
  color: var(--text-primary, #0f172a);
}

.ai-reply-heading {
  margin: 4px 0 0;
  font-size: 13.5px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.ai-reply-paragraph {
  margin: 0;
}

.ai-reply-list {
  margin: 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.ai-reply-divider {
  border: none;
  border-top: 1px solid var(--border-color, #e2e8f0);
  margin: 4px 0;
}

.ai-inline-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
  padding: 1px 5px;
  border-radius: 5px;
  background: var(--surface-subtle, #f1f5f9);
  border: 1px solid var(--border-color, #e2e8f0);
  color: var(--text-primary, #0f172a);
}

.ai-table-wrapper {
  width: 100%;
  max-width: 100%;
  overflow-x: auto;
  overscroll-behavior-x: contain;
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 10px;
  background: var(--surface-bg, #ffffff);
  margin: 4px 0;
}

.ai-reply-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
  line-height: 1.4;
  font-variant-numeric: tabular-nums;
}

.ai-reply-table thead th {
  padding: 8px 10px;
  background: var(--surface-subtle, #f8fafc);
  color: var(--text-secondary, #475569);
  font-weight: 700;
  font-size: 11.5px;
  letter-spacing: 0.02em;
  border-bottom: 1px solid var(--border-color, #e2e8f0);
  white-space: nowrap;
}

.ai-reply-table tbody td {
  padding: 7px 10px;
  color: var(--text-primary, #0f172a);
  border-bottom: 1px solid var(--border-color, #e2e8f0);
  vertical-align: top;
}

.ai-reply-table tbody tr:last-child td {
  border-bottom: none;
}

.ai-reply-table tbody tr:nth-child(even) td {
  background: var(--surface-subtle, rgba(248, 250, 252, 0.55));
}

.ai-message-footer {
  margin-top: 4px;
  padding-top: 8px;
  border-top: 1px solid var(--border-color, #e2e8f0);
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
}

.ai-sources-list {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
  color: var(--text-secondary, #64748b);
}

.ai-sources-icon {
  flex-shrink: 0;
}

.ai-source-pill {
  padding: 2px 7px;
  border-radius: 999px;
  background: var(--surface-subtle, #f8fafc);
  border: 1px solid var(--border-color, #e2e8f0);
  font-size: 11px;
  font-weight: 600;
  color: var(--text-secondary, #475569);
}

.ai-inline-export-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 9px;
  border-radius: 7px;
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #4051a3);
  font-size: 11.5px;
  font-weight: 600;
  cursor: pointer;
  margin-left: auto;
  transition: opacity 0.16s ease, background 0.16s ease;
}

.ai-inline-export-btn:hover:not(:disabled) {
  background: var(--accent-primary, #4051a3);
  border-color: var(--accent-primary, #4051a3);
  color: #ffffff;
}

.ai-inline-export-btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

/* Indicador de carga */
.ai-loading-card {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 12px 14px;
  border-radius: 12px;
  background: var(--surface-bg, #ffffff);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  color: var(--text-primary, #0f172a);
}

.ai-loading-icon {
  color: var(--accent-primary, #4051a3);
  flex-shrink: 0;
}

.ai-loading-copy {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.ai-loading-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, #0f172a);
}

.ai-loading-sub {
  font-size: 11.5px;
  color: var(--text-secondary, #64748b);
}

/* Footer y formulario */
.ai-drawer-footer {
  padding: 12px 18px calc(16px + env(safe-area-inset-bottom, 0px));
  border-top: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-bg, #ffffff);
  display: flex;
  flex-direction: column;
  gap: 10px;
  flex-shrink: 0;
}

.ai-export-bar {
  display: flex;
}

.ai-primary-export-btn {
  width: 100%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  height: 36px;
  padding: 0 14px;
  border-radius: 9px;
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #4051a3);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.ai-primary-export-btn:hover:not(:disabled) {
  background: var(--accent-primary, #4051a3);
  border-color: var(--accent-primary, #4051a3);
  color: #ffffff;
}

.ai-primary-export-btn:disabled {
  opacity: 0.48;
  cursor: not-allowed;
}

.ai-input-form {
  display: flex;
  align-items: flex-end;
  gap: 8px;
}

.ai-textarea {
  flex: 1;
  min-height: 44px;
  max-height: 110px;
  resize: none;
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-subtle, #f8fafc);
  color: var(--text-primary, #0f172a);
  font-size: 13.5px;
  line-height: 1.4;
  transition: border-color 0.16s ease, background 0.16s ease;
}

.ai-textarea::placeholder {
  color: var(--text-muted, #94a3b8);
}

.ai-textarea:focus {
  outline: none;
  border-color: var(--accent-primary, #4051a3);
  background: var(--surface-bg, #ffffff);
}

.ai-send-btn {
  width: 44px;
  height: 44px;
  border-radius: 10px;
  border: none;
  background: var(--accent-gradient, linear-gradient(135deg, #4051a3 0%, #5b6cd9 100%));
  color: #ffffff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
  transition: background 0.16s ease, transform 0.14s ease, opacity 0.16s ease;
}

.ai-send-btn:hover:not(:disabled) {
  background: var(--accent-gradient-hover, linear-gradient(135deg, #313f82 0%, #4051a3 100%));
  transform: translateY(-1px);
}

.ai-send-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

/* Animaciones */
.ai-spin {
  animation: ai-rotate 0.95s linear infinite;
}

@keyframes ai-rotate {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}

.ai-fade-enter-active,
.ai-fade-leave-active {
  transition: opacity 150ms ease-out;
}

.ai-fade-enter-from,
.ai-fade-leave-to {
  opacity: 0;
}

.ai-slide-enter-active,
.ai-slide-leave-active {
  transition: transform 150ms ease-out;
}

.ai-slide-enter-from,
.ai-slide-leave-to {
  transform: translateX(100%);
}

@media (max-width: 640px) {
  .ai-fab-btn {
    right: max(16px, env(safe-area-inset-right, 0px));
    bottom: calc(16px + env(safe-area-inset-bottom, 0px));
    padding: 0 14px;
  }

  .ai-clear-text {
    display: none;
  }
}

@media print {
  .ai-assistant-root,
  .ai-fab-btn,
  .ai-drawer-backdrop,
  .ai-drawer-panel {
    display: none !important;
  }
}
</style>
