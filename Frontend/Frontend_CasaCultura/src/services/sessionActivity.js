import {
  LAST_ACTIVITY_STORAGE_KEY,
  clearStoredSession,
  getStoredToken,
  redirectToLogin,
  updateStoredToken,
} from './apiService.js'
import { refreshSessionToken } from './authService.js'
import { getTokenRemainingMs, isTokenValid } from '../utils/jwt.js'

export const INACTIVITY_LIMIT_MS = 2 * 60 * 60 * 1000 // 2 horas sin actividad
export const ACTIVITY_THROTTLE_MS = 30 * 1000 // 30 segundos entre escrituras en localStorage
export const REFRESH_THRESHOLD_MS = 30 * 60 * 1000 // Renovar cuando falten < 30 minutos
export const ACTIVE_REFRESH_INTERVAL_MS = 20 * 60 * 1000 // O cada 20 minutos de uso activo
export const CHECK_INTERVAL_MS = 60 * 1000 // Verificación periódica cada 60 segundos
export const LAST_ACTIVITY_KEY = LAST_ACTIVITY_STORAGE_KEY

const INTERACTION_EVENTS = ['click', 'keydown', 'scroll', 'touchstart']

let lastWriteAt = 0

export function getLastActivityAt() {
  if (typeof window === 'undefined') return null
  const raw = window.localStorage?.getItem?.(LAST_ACTIVITY_KEY)
  if (!raw) return null
  const parsed = Number(raw)
  return Number.isFinite(parsed) && parsed > 0 ? parsed : null
}

export function markSessionActivity(force = false, nowMs = Date.now()) {
  if (typeof window === 'undefined') return null
  if (!force && lastWriteAt > 0 && nowMs - lastWriteAt < ACTIVITY_THROTTLE_MS) {
    return getLastActivityAt() ?? lastWriteAt
  }
  lastWriteAt = nowMs
  try {
    window.localStorage?.setItem?.(LAST_ACTIVITY_KEY, String(nowMs))
  } catch {
    // Ignorar errores de cuota/modo privado
  }
  return nowMs
}

export function isSessionInactive(nowMs = Date.now(), limitMs = INACTIVITY_LIMIT_MS) {
  const lastActivity = getLastActivityAt()
  if (!lastActivity) return false
  return nowMs - lastActivity >= limitMs
}

export function resetActivityThrottleForTests() {
  lastWriteAt = 0
}

/**
 * Crea un gestor de sesión deslizante por inactividad.
 * Mantiene viva la sesión mientras el usuario interactúa y cierra sesión
 * tras 2 horas continuas sin actividad o si el JWT ya venció.
 */
export function createSessionActivityManager({
  router = null,
  refreshFn = refreshSessionToken,
  onExpire = null,
  nowFn = () => Date.now(),
  inactivityLimitMs = INACTIVITY_LIMIT_MS,
  throttleMs = ACTIVITY_THROTTLE_MS,
  refreshThresholdMs = REFRESH_THRESHOLD_MS,
  activeRefreshIntervalMs = ACTIVE_REFRESH_INTERVAL_MS,
  checkIntervalMs = CHECK_INTERVAL_MS,
} = {}) {
  let active = false
  let intervalId = null
  let removeRouteHook = null
  let inFlightRefresh = null
  let lastRefreshedAt = 0
  let localLastWriteAt = 0
  let hasPendingActivitySinceRefresh = false

  function readLastActivity(now) {
    const stored = getLastActivityAt()
    if (stored != null) return stored
    writeLastActivity(now, true)
    return now
  }

  function writeLastActivity(now, force = false) {
    if (!force && localLastWriteAt > 0 && now - localLastWriteAt < throttleMs) {
      return false
    }
    localLastWriteAt = now
    lastWriteAt = now
    try {
      window.localStorage?.setItem?.(LAST_ACTIVITY_KEY, String(now))
    } catch {
      // Ignorar errores de almacenamiento
    }
    return true
  }

  function expireSession() {
    stop()
    clearStoredSession()
    if (typeof onExpire === 'function') {
      onExpire()
      return
    }
    if (router) {
      const currentPath = router.currentRoute?.value?.path || ''
      if (currentPath !== '/' && currentPath !== '/login') {
        router.replace({ path: '/login', query: { expired: 'true' } }).catch(() => {
          redirectToLogin(true)
        })
        return
      }
    }
    redirectToLogin(true)
  }

  async function attemptSilentRefresh(token, now) {
    if (inFlightRefresh) return inFlightRefresh
    inFlightRefresh = Promise.resolve()
      .then(() => refreshFn(token))
      .then((res) => {
        if (res?.token) {
          const mustChange = res.mustChangePassword ?? res.debeCambiarPassword
          const patch = typeof mustChange === 'boolean'
            ? { mustChangePassword: mustChange, debeCambiarPassword: mustChange }
            : null
          updateStoredToken(res.token, patch)
          lastRefreshedAt = nowFn()
          hasPendingActivitySinceRefresh = false
        }
        return res
      })
      .catch((err) => {
        const msg = String(err?.message || '').toLowerCase()
        if (err?.status === 401 || msg.includes('expirado') || msg.includes('no es válida')) {
          expireSession()
        }
        return null
      })
      .finally(() => {
        inFlightRefresh = null
      })
    return inFlightRefresh
  }

  async function checkSession() {
    const token = getStoredToken()
    if (!token) {
      stop()
      return { status: 'unauthenticated' }
    }

    const now = nowFn()
    const lastActivity = readLastActivity(now)
    const idleMs = now - lastActivity
    const remainingMs = getTokenRemainingMs(token, now)

    if (remainingMs <= 0 || idleMs >= inactivityLimitMs) {
      expireSession()
      return { status: 'expired' }
    }

    const recentlyActive = hasPendingActivitySinceRefresh || lastActivity > lastRefreshedAt
    const needsRefreshByExpiry = remainingMs <= refreshThresholdMs
    const needsRefreshByActiveInterval = lastRefreshedAt > 0
      && (now - lastRefreshedAt >= activeRefreshIntervalMs)

    if (recentlyActive && (needsRefreshByExpiry || needsRefreshByActiveInterval)) {
      await attemptSilentRefresh(token, now)
      return { status: 'refreshed' }
    }

    return { status: 'active' }
  }

  function recordActivity(force = false) {
    if (!active) return
    const token = getStoredToken()
    if (!token) return
    const now = nowFn()
    if (!isTokenValid(token, now)) {
      expireSession()
      return
    }
    hasPendingActivitySinceRefresh = true
    writeLastActivity(now, force)

    const remainingMs = getTokenRemainingMs(token, now)
    const shouldRefreshNow = remainingMs <= refreshThresholdMs
      || (lastRefreshedAt > 0 && now - lastRefreshedAt >= activeRefreshIntervalMs)
    if (shouldRefreshNow) {
      void attemptSilentRefresh(token, now)
    }
  }

  function handleInteraction() {
    recordActivity(false)
  }

  function handleStorageSync(event) {
    if (!event) return
    if (event.key === 'casa-cultura-token' && !event.newValue) {
      expireSession()
      return
    }
    if (event.key === LAST_ACTIVITY_KEY && event.newValue) {
      const synced = Number(event.newValue)
      if (Number.isFinite(synced) && synced > localLastWriteAt) {
        localLastWriteAt = synced
        hasPendingActivitySinceRefresh = true
      }
    }
  }

  function start() {
    if (active || typeof window === 'undefined') return
    const token = getStoredToken()
    if (!token || !isTokenValid(token, nowFn())) return

    active = true
    const now = nowFn()
    lastRefreshedAt = now
    hasPendingActivitySinceRefresh = false
    if (getLastActivityAt() == null) {
      writeLastActivity(now, true)
    }

    for (const evt of INTERACTION_EVENTS) {
      window.addEventListener(evt, handleInteraction, { passive: true })
    }
    window.addEventListener('storage', handleStorageSync)

    if (router && typeof router.afterEach === 'function') {
      removeRouteHook = router.afterEach((to) => {
        if (to.path !== '/' && to.path !== '/login' && to.path !== '/asistencia/escaner-qr') {
          recordActivity(false)
        }
      })
    }

    intervalId = window.setInterval(() => {
      void checkSession()
    }, checkIntervalMs)
  }

  function stop() {
    if (!active) return
    active = false
    if (typeof window !== 'undefined') {
      for (const evt of INTERACTION_EVENTS) {
        window.removeEventListener(evt, handleInteraction)
      }
      window.removeEventListener('storage', handleStorageSync)
      if (intervalId !== null) {
        window.clearInterval(intervalId)
        intervalId = null
      }
    }
    if (typeof removeRouteHook === 'function') {
      removeRouteHook()
      removeRouteHook = null
    }
  }

  return {
    start,
    stop,
    recordActivity,
    checkSession,
    isActive: () => active,
  }
}

let singletonManager = null

export function syncSessionActivity(router) {
  const token = getStoredToken()
  const authenticated = Boolean(token && isTokenValid(token))
  if (!authenticated) {
    stopSessionActivity()
    return
  }
  if (!singletonManager) {
    singletonManager = createSessionActivityManager({ router })
  }
  if (!singletonManager.isActive()) {
    singletonManager.start()
  }
}

export function stopSessionActivity() {
  if (singletonManager) {
    singletonManager.stop()
    singletonManager = null
  }
}
