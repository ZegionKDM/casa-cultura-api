import { clearStoredSession, redirectToLogin } from './apiService.js'

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || ''

async function request(path, options = {}, { handleUnauthorized = false } = {}) {
  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(options.headers || {}),
    },
  })
  const payload = await response.json().catch(() => null)
  if (!response.ok || payload?.success === false) {
    if (handleUnauthorized && response.status === 401) {
      clearStoredSession()
      redirectToLogin(true)
      throw new Error('Tu sesión ha expirado o no es válida. Por favor, inicia sesión nuevamente.')
    }
    throw new Error(payload?.message || 'No fue posible completar la solicitud.')
  }
  return payload?.data ?? payload
}

async function login(credentials) {
  return request('/api/v1/auth/login', {
    method: 'POST',
    body: JSON.stringify(credentials),
  })
}

export async function getCurrentUser(token) {
  return request('/api/v1/auth/me', {
    headers: { Authorization: `Bearer ${token}` },
  }, { handleUnauthorized: true })
}

export async function changePassword(token, passwordActual, passwordNueva) {
  return request('/api/auth/change-password', {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
    body: JSON.stringify({ passwordActual, passwordNueva }),
  }, { handleUnauthorized: true })
}

export async function refreshSessionToken(token) {
  return request('/api/auth/refresh', {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
  }, { handleUnauthorized: true })
}

export async function loginUser(credentials) {
  const session = await login(credentials)
  const profile = await getCurrentUser(session.token)
  const mustChange = Boolean(
    session?.mustChangePassword
    ?? session?.debeCambiarPassword
    ?? profile?.mustChangePassword
    ?? profile?.debeCambiarPassword
  )
  return {
    ...session,
    mustChangePassword: mustChange,
    user: {
      ...profile,
      mustChangePassword: mustChange,
      debeCambiarPassword: mustChange,
    },
  }
}
