import { computed, ref } from 'vue'

function detectStandaloneMode() {
  if (typeof window === 'undefined') return false
  try {
    const mediaStandalone = typeof window.matchMedia === 'function'
      && window.matchMedia('(display-mode: standalone)').matches
    const iosStandalone = Boolean(window.navigator?.standalone)
    return Boolean(mediaStandalone || iosStandalone)
  } catch {
    return false
  }
}

function detectOnlineStatus() {
  if (typeof navigator === 'undefined') return true
  return navigator.onLine !== false
}

const isOnline = ref(detectOnlineStatus())
const justReconnected = ref(false)
const deferredPrompt = ref(null)
const isInstalled = ref(detectStandaloneMode())
const isInstalling = ref(false)
const installOutcome = ref(null)

let listenersInitialized = false
let reconnectTimer = null
let boundOnOnline = null
let boundOnOffline = null
let boundOnBeforeInstallPrompt = null
let boundOnAppInstalled = null

export function initPwaListeners() {
  if (typeof window === 'undefined' || listenersInitialized) return
  listenersInitialized = true

  isOnline.value = detectOnlineStatus()
  isInstalled.value = detectStandaloneMode()

  boundOnOnline = () => {
    const wasOffline = !isOnline.value
    isOnline.value = true
    if (wasOffline) {
      justReconnected.value = true
      if (reconnectTimer) clearTimeout(reconnectTimer)
      reconnectTimer = setTimeout(() => {
        justReconnected.value = false
      }, 3200)
    }
  }

  boundOnOffline = () => {
    isOnline.value = false
    justReconnected.value = false
    if (reconnectTimer) {
      clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
  }

  boundOnBeforeInstallPrompt = (event) => {
    event.preventDefault()
    if (isInstalled.value) return
    deferredPrompt.value = event
  }

  boundOnAppInstalled = () => {
    isInstalled.value = true
    deferredPrompt.value = null
    installOutcome.value = 'accepted'
  }

  window.addEventListener('online', boundOnOnline)
  window.addEventListener('offline', boundOnOffline)
  window.addEventListener('beforeinstallprompt', boundOnBeforeInstallPrompt)
  window.addEventListener('appinstalled', boundOnAppInstalled)
}

export function resetPwaStateForTests() {
  if (typeof window !== 'undefined' && listenersInitialized) {
    if (boundOnOnline) window.removeEventListener('online', boundOnOnline)
    if (boundOnOffline) window.removeEventListener('offline', boundOnOffline)
    if (boundOnBeforeInstallPrompt) window.removeEventListener('beforeinstallprompt', boundOnBeforeInstallPrompt)
    if (boundOnAppInstalled) window.removeEventListener('appinstalled', boundOnAppInstalled)
  }
  if (reconnectTimer) {
    clearTimeout(reconnectTimer)
    reconnectTimer = null
  }
  listenersInitialized = false
  isOnline.value = detectOnlineStatus()
  justReconnected.value = false
  deferredPrompt.value = null
  isInstalled.value = detectStandaloneMode()
  isInstalling.value = false
  installOutcome.value = null
}

export function usePwa() {
  initPwaListeners()

  const canInstall = computed(() => Boolean(deferredPrompt.value) && !isInstalled.value)

  async function promptInstall() {
    const promptEvent = deferredPrompt.value
    if (!promptEvent || isInstalling.value || isInstalled.value) {
      return null
    }

    isInstalling.value = true
    try {
      await promptEvent.prompt()
      const choiceResult = await promptEvent.userChoice
      const outcome = choiceResult?.outcome || 'dismissed'
      installOutcome.value = outcome
      if (outcome === 'accepted') {
        isInstalled.value = true
      }
      deferredPrompt.value = null
      return outcome
    } catch {
      return null
    } finally {
      isInstalling.value = false
    }
  }

  return {
    isOnline,
    justReconnected,
    canInstall,
    isInstalled,
    isInstalling,
    installOutcome,
    promptInstall,
  }
}
