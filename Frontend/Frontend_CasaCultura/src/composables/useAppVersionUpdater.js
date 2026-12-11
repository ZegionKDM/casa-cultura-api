import { ref } from 'vue'
import { hasOpenEditingModal, onEditingModalClosed } from '../utils/activeModalGuard.js'

/* global __APP_BUILD_VERSION__ */
const CURRENT_BUILD_VERSION =
  typeof __APP_BUILD_VERSION__ !== 'undefined' ? __APP_BUILD_VERSION__ : 'dev-local'

const DEFAULT_CHECK_INTERVAL_MS = 60 * 1000
const RELOAD_GUARD_KEY = 'sigec-reloaded-version'

export function createAppVersionUpdater({
  currentVersion = CURRENT_BUILD_VERSION,
  versionUrl = '/version.json',
  checkIntervalMs = DEFAULT_CHECK_INTERVAL_MS,
  fetchImpl = (...args) => fetch(...args),
  reloadFn = () => {
    if (typeof window !== 'undefined') {
      window.location.reload()
    }
  },
  hasModalOpen = hasOpenEditingModal,
  waitModalClosed = onEditingModalClosed,
} = {}) {
  const updateAvailable = ref(false)
  const latestVersion = ref(currentVersion)
  const dismissed = ref(false)

  let started = false
  let intervalId = null
  let cancelModalWatcher = null
  let isChecking = false
  let reloading = false
  let swControllerListener = null

  function triggerReload(targetVersion) {
    if (reloading) return
    reloading = true
    try {
      if (typeof window !== 'undefined' && targetVersion) {
        window.sessionStorage?.setItem?.(RELOAD_GUARD_KEY, String(targetVersion))
      }
    } catch {
      // Ignorar errores de almacenamiento
    }
    reloadFn()
  }

  function handleNewVersionDetected(nextVersion) {
    const versionTag = String(nextVersion || `sw-${Date.now()}`)
    latestVersion.value = versionTag

    // Evitar bucles infinitos si el navegador ya recargó a esta misma versión
    try {
      const alreadyReloaded =
        typeof window !== 'undefined'
          ? window.sessionStorage?.getItem?.(RELOAD_GUARD_KEY)
          : null
      if (alreadyReloaded && alreadyReloaded === versionTag) {
        return
      }
    } catch {
      // Continuar
    }

    if (!hasModalOpen()) {
      triggerReload(versionTag)
      return
    }

    updateAvailable.value = true
    dismissed.value = false

    if (!cancelModalWatcher) {
      cancelModalWatcher = waitModalClosed(() => {
        cancelModalWatcher = null
        if (updateAvailable.value) {
          triggerReload(latestVersion.value)
        }
      })
    }
  }

  async function checkForUpdate() {
    if (isChecking || reloading) return false
    isChecking = true
    try {
      if (typeof navigator !== 'undefined' && navigator.serviceWorker?.getRegistration) {
        try {
          const registration = await navigator.serviceWorker.getRegistration()
          await registration?.update?.()
        } catch {
          // El SW puede no estar disponible en pruebas o modo desarrollo
        }
      }

      const separator = versionUrl.includes('?') ? '&' : '?'
      const response = await fetchImpl(`${versionUrl}${separator}t=${Date.now()}`, {
        method: 'GET',
        cache: 'no-store',
        headers: {
          'Cache-Control': 'no-cache, no-store',
          Pragma: 'no-cache',
        },
      })
      if (!response?.ok) return false

      const manifest = await response.json().catch(() => null)
      const remoteVersion = manifest?.version ? String(manifest.version).trim() : ''
      if (!remoteVersion || remoteVersion === currentVersion) {
        return false
      }

      handleNewVersionDetected(remoteVersion)
      return true
    } catch {
      return false
    } finally {
      isChecking = false
    }
  }

  function applyUpdateNow() {
    if (cancelModalWatcher) {
      cancelModalWatcher()
      cancelModalWatcher = null
    }
    triggerReload(latestVersion.value || `manual-${Date.now()}`)
  }

  function dismissBanner() {
    dismissed.value = true
  }

  function handleVisibilityChange() {
    if (typeof document !== 'undefined' && document.visibilityState === 'visible') {
      checkForUpdate()
    }
  }

  function handleOnline() {
    checkForUpdate()
  }

  function start() {
    if (started || typeof window === 'undefined') return
    started = true

    if (checkIntervalMs > 0) {
      intervalId = setInterval(() => {
        if (typeof document === 'undefined' || document.visibilityState === 'visible') {
          checkForUpdate()
        }
      }, checkIntervalMs)
    }

    window.addEventListener('online', handleOnline)
    if (typeof document !== 'undefined') {
      document.addEventListener('visibilitychange', handleVisibilityChange)
    }

    if (typeof navigator !== 'undefined' && navigator.serviceWorker?.addEventListener) {
      swControllerListener = () => {
        handleNewVersionDetected(`sw-${Date.now()}`)
      }
      navigator.serviceWorker.addEventListener('controllerchange', swControllerListener)
    }
  }

  function stop() {
    if (!started) return
    started = false
    if (intervalId != null) {
      clearInterval(intervalId)
      intervalId = null
    }
    if (cancelModalWatcher) {
      cancelModalWatcher()
      cancelModalWatcher = null
    }
    if (typeof window !== 'undefined') {
      window.removeEventListener('online', handleOnline)
    }
    if (typeof document !== 'undefined') {
      document.removeEventListener('visibilitychange', handleVisibilityChange)
    }
    if (swControllerListener && typeof navigator !== 'undefined' && navigator.serviceWorker?.removeEventListener) {
      navigator.serviceWorker.removeEventListener('controllerchange', swControllerListener)
      swControllerListener = null
    }
  }

  return {
    currentVersion,
    updateAvailable,
    latestVersion,
    dismissed,
    checkForUpdate,
    applyUpdateNow,
    dismissBanner,
    start,
    stop,
  }
}

const defaultUpdater = createAppVersionUpdater()

export function useAppVersionUpdater() {
  return defaultUpdater
}
