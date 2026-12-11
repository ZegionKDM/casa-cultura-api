const API_BASE_URL = (import.meta.env?.VITE_API_BASE_URL || '').replace(/\/+$/, '')

/**
 * Extrae una URL de imagen válida ya sea desde un string directo o desde un
 * payload de evento `{ url, preview }` emitido por CameraCaptureModal.
 * Evita que objetos `{ url }` terminen convertidos en `[object Object]`.
 *
 * @param {string|object|null|undefined} input
 * @returns {string}
 */
export function extractMediaUrl(input) {
  if (!input) return ''
  if (typeof input === 'string') {
    const trimmed = input.trim()
    if (!trimmed || trimmed === '[object Object]' || trimmed === 'null' || trimmed === 'undefined') {
      return ''
    }
    return trimmed
  }
  if (typeof input === 'object') {
    const candidate = input.url ?? input.fotoUrl ?? input.data?.url ?? ''
    return extractMediaUrl(candidate)
  }
  return ''
}

/**
 * Normaliza la URL de una fotografía o recurso subido para que funcione de forma
 * consistente en desarrollo (Vite proxy) y producción (Nginx/Docker en cualquier host/puerto).
 * - Elimina prefijos hardcodeados a localhost/127.0.0.1 para usar rutas relativas `/uploads/...`.
 * - Respeta `VITE_API_BASE_URL` si está configurado para despliegues con dominio separado.
 * - Conserva `data:`, `blob:` y URLs externas válidas (`https://...`).
 *
 * @param {string|object|null|undefined} rawInput
 * @returns {string}
 */
export function resolveMediaUrl(rawInput) {
  const raw = extractMediaUrl(rawInput)
  if (!raw) return ''

  if (raw.startsWith('data:') || raw.startsWith('blob:')) {
    return raw
  }

  // Reemplazar URLs legacy/hardcodeadas que apunten a localhost o 127.0.0.1 hacia /uploads/...
  const localhostUploadsMatch = raw.match(/^https?:\/\/(?:localhost|127\.0\.0\.1)(?::\d+)?(\/uploads\/.+)$/i)
  if (localhostUploadsMatch) {
    const relativePath = localhostUploadsMatch[1]
    return API_BASE_URL ? `${API_BASE_URL}${relativePath}` : relativePath
  }

  // URL absoluta externa (p. ej. CDN o dominio de producción explícito)
  if (/^https?:\/\//i.test(raw)) {
    return raw
  }

  // Normalizar rutas relativas de uploads (con o sin slash inicial)
  const normalized = raw.startsWith('/') ? raw : `/${raw}`
  if (normalized.startsWith('/uploads/')) {
    return API_BASE_URL ? `${API_BASE_URL}${normalized}` : normalized
  }

  return normalized
}

/**
 * Formatea el texto visible de una categoría de edad en selectores y chips.
 * Evita mostrar paréntesis vacíos como `Infantil ( - años)`.
 *
 * @param {{ nombre?: string, edadMinima?: number|null, edadMaxima?: number|null }|null|undefined} category
 * @returns {string}
 */
export function formatAgeCategoryLabel(category) {
  if (!category) return ''
  const nombre = String(category.nombre || '').trim()
  const hasMin = category.edadMinima !== null && category.edadMinima !== undefined && category.edadMinima !== ''
  const hasMax = category.edadMaxima !== null && category.edadMaxima !== undefined && category.edadMaxima !== ''

  if (hasMin && hasMax) {
    return `${nombre} (${category.edadMinima} - ${category.edadMaxima} años)`
  }
  if (hasMin) {
    return `${nombre} (${category.edadMinima}+ años)`
  }
  if (hasMax) {
    return `${nombre} (Hasta ${category.edadMaxima} años)`
  }
  return nombre
}
