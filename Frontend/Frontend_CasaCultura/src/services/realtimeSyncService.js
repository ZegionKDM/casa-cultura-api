import { ref } from 'vue'
import { extractRoleFromToken, isTokenValid } from '../utils/jwt.js'
import { hasOpenEditingModal, onEditingModalClosed } from '../utils/activeModalGuard.js'

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || ''
const SSE_STREAM_PATH = '/api/v1/events/stream'
const ALLOWED_ROLES = new Set(['SUPER_ADMIN', 'ADMIN', 'SUPERVISOR', 'DOCENTE'])
const DEFAULT_RETRY_DELAYS_MS = [1000, 2000, 5000, 10000, 15000]

export function readStoredToken() {
  if (typeof window === 'undefined') return null
  try {
    return (
      window.localStorage?.getItem?.('casa-cultura-token') ||
      window.sessionStorage?.getItem?.('casa-cultura-token') ||
      null
    )
  } catch {
    return null
  }
}

export function getStoredUserRole() {
  if (typeof window === 'undefined') return ''
  try {
    const token = readStoredToken()
    const roleFromToken = token && isTokenValid(token) ? extractRoleFromToken(token) : null
    if (roleFromToken) return roleFromToken

    const raw =
      window.localStorage?.getItem?.('casa-cultura-user') ||
      window.sessionStorage?.getItem?.('casa-cultura-user')
    if (!raw) return ''
    const parsed = JSON.parse(raw)
    const rawRole =
      (typeof parsed?.rol === 'object' ? parsed?.rol?.nombre : parsed?.rol) ||
      (typeof parsed?.role === 'object' ? parsed?.role?.nombre : parsed?.role) ||
      parsed?.nombreRol ||
      ''
    return String(rawRole)
      .replace(/^ROLE_/, '')
      .toUpperCase()
      .trim()
  } catch {
    return ''
  }
}

export function canUseRealtimeSync() {
  const token = readStoredToken()
  if (!token || !isTokenValid(token)) return false
  const role = getStoredUserRole()
  return ALLOWED_ROLES.has(role)
}

export function parseSseFrame(rawFrame) {
  if (!rawFrame) return null
  const lines = rawFrame.split(/\r?\n/)
  let eventName = 'message'
  let id = null
  const dataLines = []

  for (const line of lines) {
    if (!line || line.startsWith(':')) continue
    const sepIdx = line.indexOf(':')
    const field = (sepIdx === -1 ? line : line.slice(0, sepIdx)).trim()
    let value = sepIdx === -1 ? '' : line.slice(sepIdx + 1)
    if (value.startsWith(' ')) value = value.slice(1)

    if (field === 'event') eventName = value.trim()
    else if (field === 'id') id = value.trim()
    else if (field === 'data') dataLines.push(value)
  }

  if (dataLines.length === 0) return null
  const rawData = dataLines.join('\n')
  let parsedData = rawData
  try {
    parsedData = JSON.parse(rawData)
  } catch {
    // Mantener texto plano si no es JSON
  }

  return { event: eventName, id, data: parsedData }
}

export function createRealtimeSyncClient({
  fetchImpl = (...args) => fetch(...args),
  getToken = readStoredToken,
  canConnect = canUseRealtimeSync,
  streamUrl = `${API_BASE_URL}${SSE_STREAM_PATH}`,
  retryDelaysMs = DEFAULT_RETRY_DELAYS_MS,
  hasModalOpen = hasOpenEditingModal,
  waitModalClosed = onEditingModalClosed,
} = {}) {
  const isConnected = ref(false)
  const lastEvent = ref(null)

  let running = false
  let activeController = null
  let activeToken = null
  let reconnectTimer = null
  let retryAttempt = 0
  let listenersAttached = false
  const subscribers = new Set()

  function clearReconnectTimer() {
    if (reconnectTimer != null) {
      clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
  }

  function flushSubscriber(sub) {
    if (sub.pendingEvents.length === 0) return

    if (sub.deferWhenModalOpen && hasModalOpen()) {
      if (!sub.cancelModalWait) {
        sub.cancelModalWait = waitModalClosed(() => {
          sub.cancelModalWait = null
          flushSubscriber(sub)
        })
      }
      return
    }

    const batch = sub.pendingEvents.splice(0, sub.pendingEvents.length)
    const uniqueModules = [...new Set(batch.map((e) => e.modulo).filter(Boolean))]
    const latest = batch[batch.length - 1]
    try {
      sub.handler({
        events: batch,
        modules: uniqueModules,
        latest,
      })
    } catch (err) {
      console.warn('[realtimeSyncService] Error procesando evento en suscriptor:', err)
    }
  }

  function dispatchEvent(eventPayload) {
    if (!eventPayload || !eventPayload.modulo) return
    const normalized = {
      ...eventPayload,
      modulo: String(eventPayload.modulo).toUpperCase(),
      accion: String(eventPayload.accion || 'UPDATED').toUpperCase(),
    }
    lastEvent.value = normalized

    for (const sub of subscribers) {
      if (sub.modules && !sub.modules.has(normalized.modulo)) {
        continue
      }
      sub.pendingEvents.push(normalized)
      if (sub.debounceTimer != null) {
        clearTimeout(sub.debounceTimer)
      }
      sub.debounceTimer = setTimeout(() => {
        sub.debounceTimer = null
        flushSubscriber(sub)
      }, sub.debounceMs)
    }
  }

  function scheduleReconnect() {
    if (!running) return
    clearReconnectTimer()
    const delay = retryDelaysMs[Math.min(retryAttempt, retryDelaysMs.length - 1)]
    retryAttempt += 1
    reconnectTimer = setTimeout(() => {
      reconnectTimer = null
      if (running) {
        connectLoop()
      }
    }, delay)
  }

  function handleWindowOnline() {
    if (!running || isConnected.value) return
    retryAttempt = 0
    clearReconnectTimer()
    connectLoop()
  }

  function handleVisibilityChange() {
    if (typeof document === 'undefined' || document.visibilityState !== 'visible') return
    if (!running || isConnected.value) return
    retryAttempt = 0
    clearReconnectTimer()
    connectLoop()
  }

  function handleSessionCleared() {
    stop()
  }

  function handleTokenUpdated() {
    sync()
  }

  function attachBrowserListeners() {
    if (listenersAttached || typeof window === 'undefined') return
    listenersAttached = true
    window.addEventListener('online', handleWindowOnline)
    window.addEventListener('sigec:session-cleared', handleSessionCleared)
    window.addEventListener('sigec:token-updated', handleTokenUpdated)
    if (typeof document !== 'undefined') {
      document.addEventListener('visibilitychange', handleVisibilityChange)
    }
  }

  function detachBrowserListeners() {
    if (!listenersAttached || typeof window === 'undefined') return
    listenersAttached = false
    window.removeEventListener('online', handleWindowOnline)
    window.removeEventListener('sigec:session-cleared', handleSessionCleared)
    window.removeEventListener('sigec:token-updated', handleTokenUpdated)
    if (typeof document !== 'undefined') {
      document.removeEventListener('visibilitychange', handleVisibilityChange)
    }
  }

  async function connectLoop() {
    if (!running) return
    if (!canConnect()) {
      stop()
      return
    }

    const token = getToken()
    if (!token) {
      stop()
      return
    }

    if (activeController) {
      activeController.abort()
    }
    const controller = new AbortController()
    activeController = controller
    activeToken = token

    try {
      const response = await fetchImpl(streamUrl, {
        method: 'GET',
        headers: {
          Authorization: `Bearer ${token}`,
          Accept: 'text/event-stream',
          'Cache-Control': 'no-cache',
        },
        cache: 'no-store',
        signal: controller.signal,
      })

      if (response.status === 401 || response.status === 403) {
        isConnected.value = false
        stop()
        return
      }

      if (!response.ok || !response.body) {
        isConnected.value = false
        scheduleReconnect()
        return
      }

      isConnected.value = true
      retryAttempt = 0

      const reader = response.body.getReader()
      const decoder = new TextDecoder('utf-8')
      let buffer = ''

      while (running && !controller.signal.aborted) {
        const { value, done } = await reader.read()
        if (done) break
        buffer += decoder.decode(value, { stream: true })

        let boundary = buffer.search(/\r?\n\r?\n/)
        while (boundary !== -1) {
          const rawFrame = buffer.slice(0, boundary)
          const sepMatch = buffer.slice(boundary).match(/^\r?\n\r?\n/)
          buffer = buffer.slice(boundary + (sepMatch ? sepMatch[0].length : 2))

          const parsed = parseSseFrame(rawFrame)
          if (parsed && parsed.event === 'mutation' && parsed.data && typeof parsed.data === 'object') {
            dispatchEvent(parsed.data)
          }

          boundary = buffer.search(/\r?\n\r?\n/)
        }
      }

      isConnected.value = false
      if (running && !controller.signal.aborted) {
        scheduleReconnect()
      }
    } catch (err) {
      isConnected.value = false
      if (err?.name === 'AbortError' || !running) {
        return
      }
      scheduleReconnect()
    } finally {
      if (activeController === controller) {
        activeController = null
      }
    }
  }

  function start() {
    if (!canConnect()) {
      stop()
      return false
    }
    const currentToken = getToken()
    if (running) {
      if (currentToken && activeToken && currentToken !== activeToken) {
        retryAttempt = 0
        clearReconnectTimer()
        connectLoop()
      }
      return true
    }
    running = true
    retryAttempt = 0
    attachBrowserListeners()
    connectLoop()
    return true
  }

  function stop() {
    running = false
    activeToken = null
    isConnected.value = false
    clearReconnectTimer()
    detachBrowserListeners()
    if (activeController) {
      activeController.abort()
      activeController = null
    }
    for (const sub of subscribers) {
      if (sub.debounceTimer != null) {
        clearTimeout(sub.debounceTimer)
        sub.debounceTimer = null
      }
      if (sub.cancelModalWait) {
        sub.cancelModalWait()
        sub.cancelModalWait = null
      }
      sub.pendingEvents.length = 0
    }
  }

  function sync() {
    if (canConnect()) {
      start()
    } else {
      stop()
    }
  }

  function subscribe(handler, { modules = null, debounceMs = 300, deferWhenModalOpen = false } = {}) {
    if (typeof handler !== 'function') {
      return () => {}
    }

    const sub = {
      handler,
      modules: Array.isArray(modules) && modules.length > 0
        ? new Set(modules.map((m) => String(m).toUpperCase()))
        : null,
      debounceMs: Math.max(0, Number(debounceMs) || 0),
      deferWhenModalOpen: Boolean(deferWhenModalOpen),
      debounceTimer: null,
      cancelModalWait: null,
      pendingEvents: [],
    }

    subscribers.add(sub)
    if (canConnect() && !running) {
      start()
    }

    return () => {
      if (sub.debounceTimer != null) {
        clearTimeout(sub.debounceTimer)
        sub.debounceTimer = null
      }
      if (sub.cancelModalWait) {
        sub.cancelModalWait()
        sub.cancelModalWait = null
      }
      sub.pendingEvents.length = 0
      subscribers.delete(sub)
    }
  }

  return {
    isConnected,
    lastEvent,
    start,
    stop,
    sync,
    subscribe,
    dispatchEvent,
  }
}

const defaultClient = createRealtimeSyncClient()

export const realtimeConnected = defaultClient.isConnected
export const lastRealtimeEvent = defaultClient.lastEvent
export const startRealtimeSync = () => defaultClient.start()
export const stopRealtimeSync = () => defaultClient.stop()
export const syncRealtimeConnection = () => defaultClient.sync()
export const subscribeRealtimeEvents = (handler, options) => defaultClient.subscribe(handler, options)
