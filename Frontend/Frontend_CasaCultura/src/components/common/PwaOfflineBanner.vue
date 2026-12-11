<script setup>
import { Wifi, WifiOff } from 'lucide-vue-next'
import { usePwa } from '../../composables/usePwa.js'

const { isOnline, justReconnected } = usePwa()
</script>

<template>
  <transition name="pwa-status-slide">
    <div
      v-if="!isOnline || justReconnected"
      class="pwa-network-banner no-print"
      :class="isOnline ? 'is-online' : 'is-offline'"
      role="status"
      aria-live="polite"
      data-testid="pwa-network-banner"
    >
      <WifiOff v-if="!isOnline" :size="16" class="pwa-network-icon" aria-hidden="true" />
      <Wifi v-else :size="16" class="pwa-network-icon" aria-hidden="true" />
      <span class="pwa-network-text">
        {{
          isOnline
            ? 'Conexión a internet restablecida.'
            : 'Sin conexión a internet. Algunas consultas y acciones en línea no están disponibles.'
        }}
      </span>
    </div>
  </transition>
</template>

<style scoped>
.pwa-network-banner {
  position: fixed;
  left: 50%;
  bottom: calc(16px + env(safe-area-inset-bottom, 0px));
  transform: translateX(-50%);
  z-index: 1200;
  display: inline-flex;
  align-items: center;
  gap: 9px;
  max-width: min(520px, calc(100vw - 28px));
  padding: 10px 16px;
  border-radius: 12px;
  font-family: inherit;
  font-size: 13px;
  font-weight: 600;
  line-height: 1.35;
  box-shadow: 0 10px 28px rgba(15, 23, 42, 0.2);
  border: 1px solid var(--border-color, #e2e8f0);
}

.pwa-network-banner.is-offline {
  background: var(--surface-bg, #ffffff);
  color: #b45309;
  border-color: #fcd34d;
}

:global([data-theme='dark']) .pwa-network-banner.is-offline {
  background: #1e293b;
  color: #fde68a;
  border-color: rgba(251, 191, 36, 0.45);
}

.pwa-network-banner.is-online {
  background: var(--surface-bg, #ffffff);
  color: #15803d;
  border-color: #86efac;
}

:global([data-theme='dark']) .pwa-network-banner.is-online {
  background: #064e3b;
  color: #a7f3d0;
  border-color: rgba(52, 211, 153, 0.45);
}

.pwa-network-icon {
  flex-shrink: 0;
}

.pwa-network-text {
  min-width: 0;
}

.pwa-status-slide-enter-active,
.pwa-status-slide-leave-active {
  transition: opacity 0.22s ease, transform 0.22s ease;
}

.pwa-status-slide-enter-from,
.pwa-status-slide-leave-to {
  opacity: 0;
  transform: translate(-50%, 14px);
}

@media print {
  .pwa-network-banner {
    display: none !important;
  }
}
</style>
