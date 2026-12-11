<script setup>
import { RefreshCw, X } from 'lucide-vue-next'
import { useAppVersionUpdater } from '../../composables/useAppVersionUpdater.js'

const { updateAvailable, dismissed, applyUpdateNow, dismissBanner } = useAppVersionUpdater()
</script>

<template>
  <transition name="version-banner-slide">
    <aside
      v-if="updateAvailable && !dismissed"
      class="app-version-banner"
      role="status"
      aria-live="polite"
    >
      <div class="version-banner-body">
        <RefreshCw :size="18" class="version-banner-icon" />
        <div class="version-banner-copy">
          <strong>Nueva versión disponible</strong>
          <span>Se aplicará automáticamente al cerrar tu formulario actual.</span>
        </div>
      </div>

      <div class="version-banner-actions">
        <button
          type="button"
          class="version-banner-btn"
          @click="applyUpdateNow"
        >
          Actualizar ahora
        </button>
        <button
          type="button"
          class="version-banner-close"
          aria-label="Ocultar aviso de actualización"
          @click="dismissBanner"
        >
          <X :size="15" />
        </button>
      </div>
    </aside>
  </transition>
</template>

<style scoped>
.app-version-banner {
  position: fixed;
  right: 20px;
  bottom: 20px;
  z-index: 10050;
  display: flex;
  align-items: center;
  gap: 14px;
  max-width: 440px;
  padding: 12px 16px;
  border-radius: 12px;
  background: #1e293b;
  color: #f8fafc;
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.28);
  border: 1px solid rgba(148, 163, 184, 0.25);
}

.version-banner-body {
  display: flex;
  align-items: center;
  gap: 10px;
}

.version-banner-icon {
  color: #38bdf8;
  flex-shrink: 0;
}

.version-banner-copy {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 0.84rem;
  line-height: 1.3;
}

.version-banner-copy strong {
  font-size: 0.88rem;
  color: #ffffff;
}

.version-banner-copy span {
  color: #cbd5e1;
}

.version-banner-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.version-banner-btn {
  border: none;
  border-radius: 8px;
  padding: 7px 12px;
  background: #38bdf8;
  color: #0f172a;
  font-weight: 700;
  font-size: 0.8rem;
  cursor: pointer;
  white-space: nowrap;
}

.version-banner-btn:hover {
  background: #7dd3fc;
}

.version-banner-close {
  border: none;
  background: transparent;
  color: #94a3b8;
  cursor: pointer;
  padding: 4px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 6px;
}

.version-banner-close:hover {
  color: #f8fafc;
  background: rgba(148, 163, 184, 0.16);
}

.version-banner-slide-enter-active,
.version-banner-slide-leave-active {
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.version-banner-slide-enter-from,
.version-banner-slide-leave-to {
  opacity: 0;
  transform: translateY(12px);
}

@media (max-width: 640px) {
  .app-version-banner {
    left: 12px;
    right: 12px;
    bottom: 12px;
    max-width: none;
    flex-wrap: wrap;
  }
}
</style>
