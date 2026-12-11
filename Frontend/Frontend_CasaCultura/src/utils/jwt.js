/**
 * Utilidades de decodificación y validación local de tokens JWT.
 * No reemplaza la validación de firma en el backend; sirve para bloquear
 * rutas privadas en el navegador cuando falta el token, está corrupto o expiró.
 */

function decodeBase64Url(segment) {
  const normalized = segment.replace(/-/g, '+').replace(/_/g, '/')
  const padLength = (4 - (normalized.length % 4)) % 4
  const padded = normalized + '='.repeat(padLength)

  if (typeof atob === 'function') {
    const binary = atob(padded)
    const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0))
    if (typeof TextDecoder === 'function') {
      return new TextDecoder().decode(bytes)
    }
    return binary
  }
  if (typeof Buffer !== 'undefined') {
    return Buffer.from(padded, 'base64').toString('utf8')
  }
  throw new Error('Base64 decoder unavailable')
}

export function decodeJwtPayload(token) {
  if (typeof token !== 'string' || !token.trim()) return null
  const parts = token.trim().split('.')
  if (parts.length !== 3 || !parts[1]) return null
  try {
    const json = decodeBase64Url(parts[1])
    const payload = JSON.parse(json)
    return payload && typeof payload === 'object' ? payload : null
  } catch {
    return null
  }
}

export function isTokenValid(token, nowMs = Date.now()) {
  return getTokenRemainingMs(token, nowMs) > 0
}

export function getTokenRemainingMs(token, nowMs = Date.now()) {
  const payload = decodeJwtPayload(token)
  if (!payload) return 0
  if (typeof payload.exp !== 'number' || !Number.isFinite(payload.exp)) {
    return 0
  }
  return Math.max(0, payload.exp * 1000 - nowMs)
}

export function extractRoleFromToken(token) {
  const payload = decodeJwtPayload(token)
  if (!payload?.role) return null
  return String(payload.role).trim().toUpperCase().replace(/^ROLE_/, '')
}

export function userMustChangePassword(user) {
  return Boolean(user?.mustChangePassword || user?.debeCambiarPassword)
}
