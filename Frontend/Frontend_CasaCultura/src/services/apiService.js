import { isTokenValid } from '../utils/jwt.js'

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || ''
const PUBLIC_API_PATHS = ['/api/v1/auth/login', '/api/auth/login', '/api/v1/asistencias/qr']
export const LAST_ACTIVITY_STORAGE_KEY = 'casa-cultura-last-activity'

function isPublicApiPath(path) {
  return PUBLIC_API_PATHS.some((publicPath) => path === publicPath || path.startsWith(`${publicPath}?`))
}

export function redirectToLogin(expired = false) {
  if (typeof window === 'undefined') return
  const currentPath = window.location?.pathname || ''
  if (currentPath !== '/' && currentPath !== '/login') {
    window.location.href = expired ? '/login?expired=true' : '/login'
  }
}

export function getStoredToken() {
  if (typeof window === 'undefined') return null
  return window.localStorage?.getItem?.('casa-cultura-token')
    || window.sessionStorage?.getItem?.('casa-cultura-token')
    || null
}

export function updateStoredToken(newToken, userPatch = null) {
  if (typeof window === 'undefined' || !newToken) return
  const inLocal = Boolean(window.localStorage?.getItem?.('casa-cultura-token'))
  const inSession = Boolean(window.sessionStorage?.getItem?.('casa-cultura-token'))
  const targetStorage = inLocal || !inSession ? window.localStorage : window.sessionStorage
  targetStorage?.setItem?.('casa-cultura-token', newToken)

  if (userPatch && typeof userPatch === 'object') {
    const rawUser = targetStorage?.getItem?.('casa-cultura-user')
    if (rawUser) {
      try {
        const parsed = JSON.parse(rawUser)
        targetStorage.setItem('casa-cultura-user', JSON.stringify({ ...parsed, ...userPatch }))
      } catch {
        // Ignorar si el perfil almacenado está corrupto
      }
    }
  }
  if (typeof window.dispatchEvent === 'function' && typeof CustomEvent === 'function') {
    window.dispatchEvent(new CustomEvent('sigec:token-updated'))
  }
}

export function clearStoredSession() {
  if (typeof window === 'undefined') return
  window.localStorage?.removeItem?.('casa-cultura-token')
  window.localStorage?.removeItem?.('casa-cultura-user')
  window.localStorage?.removeItem?.('casa-cultura-username')
  window.localStorage?.removeItem?.(LAST_ACTIVITY_STORAGE_KEY)
  window.sessionStorage?.removeItem?.('casa-cultura-token')
  window.sessionStorage?.removeItem?.('casa-cultura-user')
  window.sessionStorage?.removeItem?.('casa-cultura-login-reminder-seen')
  window.sessionStorage?.removeItem?.('casa-cultura-login-payment-reminder-seen')
  if (typeof window.dispatchEvent === 'function' && typeof CustomEvent === 'function') {
    window.dispatchEvent(new CustomEvent('sigec:session-cleared'))
  }
}

export async function apiRequest(path, options = {}) {
  const token = getStoredToken()
  if (token && !isPublicApiPath(path) && !isTokenValid(token)) {
    clearStoredSession()
    redirectToLogin(true)
    throw new Error('Tu sesión ha expirado o no es válida. Por favor, inicia sesión nuevamente.')
  }
  const response = await fetch(`${API_BASE_URL}${path}`, {
    cache: 'no-store',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(options.headers || {}),
    },
    ...options,
  })

  const payload = await response.json().catch(() => null)
  if (!response.ok || payload?.success === false) {
    if (response.status === 401) {
      clearStoredSession()
      redirectToLogin(true)
      throw new Error('Tu sesión ha expirado o no es válida. Por favor, inicia sesión nuevamente.')
    }
    throw new Error(payload?.message || 'No fue posible completar la solicitud.')
  }

  return payload?.data ?? payload
}

export async function apiUpload(path, formData, options = {}) {
  const token = getStoredToken()
  if (token && !isPublicApiPath(path) && !isTokenValid(token)) {
    clearStoredSession()
    redirectToLogin(true)
    throw new Error('Tu sesión ha expirado o no es válida. Por favor, inicia sesión nuevamente.')
  }
  const response = await fetch(`${API_BASE_URL}${path}`, {
    method: 'POST',
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(options.headers || {}),
    },
    body: formData,
    ...options,
  })

  const payload = await response.json().catch(() => null)
  if (!response.ok || payload?.success === false) {
    if (response.status === 401) {
      clearStoredSession()
      redirectToLogin(true)
      throw new Error('Tu sesión ha expirado o no es válida. Por favor, inicia sesión nuevamente.')
    }
    throw new Error(payload?.message || 'No fue posible subir el archivo.')
  }

  return payload?.data ?? payload
}

export async function apiDownload(path, options = {}) {
  const token = getStoredToken()
  if (token && !isPublicApiPath(path) && !isTokenValid(token)) {
    clearStoredSession()
    redirectToLogin(true)
    throw new Error('Tu sesión ha expirado o no es válida. Por favor, inicia sesión nuevamente.')
  }
  const response = await fetch(`${API_BASE_URL}${path}`, {
    method: 'GET',
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(options.headers || {}),
    },
    ...options,
  })

  if (!response.ok) {
    const payload = await response.json().catch(() => null)
    if (response.status === 401) {
      clearStoredSession()
      redirectToLogin(true)
      throw new Error('Tu sesión ha expirado o no es válida. Por favor, inicia sesión nuevamente.')
    }
    throw new Error(payload?.message || 'No fue posible descargar el archivo.')
  }

  const blob = await response.blob()
  const disposition = response.headers.get('content-disposition') || ''
  const match = disposition.match(/filename="?([^"]+)"?/i)
  return {
    blob,
    filename: match ? match[1] : null
  }
}

export function changeUserPassword(passwordActual, passwordNueva) {
  return apiRequest('/api/auth/change-password', {
    method: 'POST',
    body: JSON.stringify({ passwordActual, passwordNueva })
  })
}
