import { onUnmounted } from 'vue'
import {
  lastRealtimeEvent,
  realtimeConnected,
  subscribeRealtimeEvents,
  syncRealtimeConnection,
} from '../services/realtimeSyncService.js'

/**
 * Composable Vue para suscribirse a eventos SSE del backend con limpieza automática al desmontar.
 */
export function useRealtimeSync() {
  const unsubscribers = []

  function subscribe(handler, options = {}) {
    const unsubscribe = subscribeRealtimeEvents(handler, options)
    unsubscribers.push(unsubscribe)
    return unsubscribe
  }

  onUnmounted(() => {
    while (unsubscribers.length > 0) {
      const fn = unsubscribers.pop()
      try {
        fn?.()
      } catch {
        // Ignorar errores en limpieza
      }
    }
  })

  return {
    isConnected: realtimeConnected,
    lastEvent: lastRealtimeEvent,
    subscribe,
    syncConnection: syncRealtimeConnection,
  }
}
