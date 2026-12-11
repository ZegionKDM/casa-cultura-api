import { clearStoredSession, getStoredToken, redirectToLogin } from './apiService.js'

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || ''

function buildAuthHeaders(extraHeaders = {}) {
  const token = getStoredToken()
  return {
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...extraHeaders,
  }
}

function handleUnauthorized() {
  clearStoredSession()
  redirectToLogin(true)
  const error = new Error('Tu sesión ha expirado o no es válida. Por favor, inicia sesión nuevamente.')
  error.status = 401
  return error
}

function buildAiRequestError(response, payload, fallbackMessage) {
  const message = payload?.message || fallbackMessage
  const error = new Error(message)
  error.status = response?.status || 0
  error.isLlmOffline = response?.status === 503 || response?.status === 502 || response?.status === 504
  return error
}

async function aiJsonRequest(path, options = {}, fallbackMessage = 'No fue posible completar la solicitud al asistente.') {
  let response
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      ...options,
      headers: buildAuthHeaders({
        'Content-Type': 'application/json',
        ...(options.headers || {}),
      }),
    })
  } catch {
    const networkError = new Error(
      'No se pudo conectar con el servidor del asistente de IA. Verifica que el backend y el modelo local estén activos.'
    )
    networkError.status = 0
    networkError.isLlmOffline = true
    throw networkError
  }

  const payload = await response.json().catch(() => null)
  if (!response.ok || payload?.success === false) {
    if (response.status === 401) {
      throw handleUnauthorized()
    }
    throw buildAiRequestError(response, payload, fallbackMessage)
  }

  return payload?.data ?? payload
}

/**
 * Envía una consulta contextual al Asistente de IA local (Gemma 4 E2B).
 * @param {{ message: string, vistaActual?: string }} params
 */
export function sendAiChatMessage({ message, vistaActual }) {
  return aiJsonRequest(
    '/api/ai/chat',
    {
      method: 'POST',
      body: JSON.stringify({
        message,
        vistaActual: vistaActual || 'dashboard',
      }),
    },
    'El asistente de IA local no pudo responder en este momento.'
  )
}

/**
 * Limpia la memoria corta conversacional del usuario autenticado.
 */
export function clearAiMemory() {
  return aiJsonRequest(
    '/api/ai/memory',
    { method: 'DELETE' },
    'No fue posible limpiar la conversación del asistente.'
  )
}

/**
 * Obtiene el estado y metadatos del asistente para el usuario autenticado.
 */
export function getAiStatus() {
  return aiJsonRequest(
    '/api/ai/status',
    { method: 'GET' },
    'No fue posible consultar el estado del asistente de IA.'
  )
}

/**
 * Construye el nombre estándar del documento PDF exportado: resumen-sigec-YYYY-MM-DD.pdf
 * @param {Date} [date]
 */
export function buildSummaryFilename(date = new Date()) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `resumen-sigec-${year}-${month}-${day}.pdf`
}

function parseFilenameFromContentDisposition(headerValue) {
  if (!headerValue || typeof headerValue !== 'string') return null
  const utf8Match = headerValue.match(/filename\*=UTF-8''([^;\n]+)/i)
  if (utf8Match?.[1]) {
    try {
      return decodeURIComponent(utf8Match[1].trim())
    } catch {
      return utf8Match[1].trim()
    }
  }
  const simpleMatch = headerValue.match(/filename="?([^";\n]+)"?/i)
  return simpleMatch?.[1]?.trim() || null
}

/**
 * Genera y descarga el resumen PDF institucional desde POST /api/ai/export-summary.
 * @param {{ title?: string, content: string, vistaActual?: string, sources?: string[] }} params
 * @returns {Promise<{ blob: Blob, filename: string }>}
 */
export async function exportAiSummaryPdf({ title, content, vistaActual, sources = [] }) {
  let response
  try {
    response = await fetch(`${API_BASE_URL}/api/ai/export-summary`, {
      method: 'POST',
      headers: buildAuthHeaders({
        'Content-Type': 'application/json',
        Accept: 'application/pdf',
      }),
      body: JSON.stringify({
        title: title || 'Resumen Institucional del Asistente IA',
        content,
        vistaActual: vistaActual || 'dashboard',
        sources: Array.isArray(sources) ? sources : [],
      }),
    })
  } catch {
    const networkError = new Error('No se pudo conectar con el servidor para generar el documento PDF.')
    networkError.status = 0
    throw networkError
  }

  if (!response.ok) {
    if (response.status === 401) {
      throw handleUnauthorized()
    }
    const payload = await response.json().catch(() => null)
    throw buildAiRequestError(response, payload, 'No fue posible generar el resumen en PDF.')
  }

  const blob = await response.blob()
  const headerFilename = parseFilenameFromContentDisposition(
    response.headers?.get?.('content-disposition')
  )
  const filename = headerFilename || buildSummaryFilename()
  return { blob, filename }
}

/**
 * Dispara la descarga del Blob PDF en el navegador y libera el ObjectURL.
 * @param {Blob} blob
 * @param {string} [filename]
 */
export function downloadPdfBlob(blob, filename = buildSummaryFilename()) {
  if (typeof window === 'undefined' || typeof document === 'undefined') return
  const url = window.URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.style.display = 'none'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  window.setTimeout(() => {
    window.URL.revokeObjectURL(url)
  }, 1000)
}
