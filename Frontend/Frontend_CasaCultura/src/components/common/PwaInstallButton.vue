<script setup>
import { Download, Loader2, Smartphone } from 'lucide-vue-next'
import { usePwa } from '../../composables/usePwa.js'

defineProps({
  /**
   * 'login' -> botón discreto tipo píldora debajo de la tarjeta de inicio de sesión
   * 'card'  -> tarjeta discreta dentro del módulo de Configuración
   */
  variant: {
    type: String,
    default: 'login',
    validator: (v) => ['login', 'card'].includes(v),
  },
})

const { canInstall, isInstalling, promptInstall } = usePwa()

async function handleInstallClick() {
  await promptInstall()
}
</script>

<template>
  <!-- Variante discreta para Login -->
  <button
    v-if="canInstall && variant === 'login'"
    type="button"
    class="pwa-install-pill no-print"
    :disabled="isInstalling"
    data-testid="pwa-install-btn"
    @click="handleInstallClick"
  >
    <Loader2 v-if="isInstalling" :size="15" class="pwa-spin" aria-hidden="true" />
    <Download v-else :size="15" aria-hidden="true" />
    <span>{{ isInstalling ? 'Preparando instalación...' : 'Instalar App' }}</span>
  </button>

  <!-- Variante tarjeta discreta para Configuración -->
  <section
    v-else-if="canInstall && variant === 'card'"
    class="pwa-install-card no-print"
    data-testid="pwa-install-card"
  >
    <div class="pwa-install-card-left">
      <div class="pwa-install-card-icon" aria-hidden="true">
        <Smartphone :size="20" />
      </div>
      <div class="pwa-install-card-copy">
        <h3>Aplicación Instalable (PWA)</h3>
        <p>Instala SIGEC Tlaxiaco en tu dispositivo para acceder en pantalla completa con inicio más rápido.</p>
      </div>
    </div>

    <button
      type="button"
      class="pwa-install-action-btn"
      :disabled="isInstalling"
      data-testid="pwa-install-btn"
      @click="handleInstallClick"
    >
      <Loader2 v-if="isInstalling" :size="16" class="pwa-spin" aria-hidden="true" />
      <Download v-else :size="16" aria-hidden="true" />
      <span>{{ isInstalling ? 'Instalando...' : 'Instalar App' }}</span>
    </button>
  </section>
</template>

<style scoped>
/* Variante Login */
.pwa-install-pill {
  margin-top: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 8px 16px;
  border-radius: 999px;
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  background: var(--surface-bg, #ffffff);
  color: var(--accent-soft-text, #4051a3);
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.05);
  transition: background 0.18s ease, color 0.18s ease, border-color 0.18s ease, transform 0.15s ease;
}

.pwa-install-pill:hover:not(:disabled) {
  background: var(--accent-soft-bg, #eef2ff);
  border-color: var(--accent-primary, #4051a3);
  transform: translateY(-1px);
}

.pwa-install-pill:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

/* Variante Tarjeta en Configuración */
.pwa-install-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px;
  padding: 18px 22px;
  border-radius: 14px;
  background: var(--surface-bg, #ffffff);
  border: 1px solid var(--border-color, #e2e8f0);
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.04);
  font-family: inherit;
}

.pwa-install-card-left {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
  flex: 1 1 260px;
}

.pwa-install-card-icon {
  width: 42px;
  height: 42px;
  border-radius: 11px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  background: var(--accent-soft-bg, #eef2ff);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  color: var(--accent-soft-text, #4051a3);
}

.pwa-install-card-copy {
  min-width: 0;
}

.pwa-install-card-copy h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.pwa-install-card-copy p {
  margin: 3px 0 0;
  font-size: 13px;
  color: var(--text-secondary, #64748b);
  line-height: 1.4;
}

.pwa-install-action-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  height: 38px;
  padding: 0 16px;
  border-radius: 10px;
  border: none;
  background: var(--accent-gradient, linear-gradient(135deg, #4051a3 0%, #5b6cd9 100%));
  color: #ffffff;
  font-family: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  box-shadow: var(--accent-shadow, 0 4px 12px rgba(64, 81, 163, 0.22));
  transition: background 0.18s ease, transform 0.15s ease, opacity 0.15s ease;
}

.pwa-install-action-btn:hover:not(:disabled) {
  background: var(--accent-gradient-hover, linear-gradient(135deg, #313f82 0%, #4051a3 100%));
  transform: translateY(-1px);
}

.pwa-install-action-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.pwa-spin {
  animation: pwa-rotate 0.9s linear infinite;
}

@keyframes pwa-rotate {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}

@media print {
  .pwa-install-pill,
  .pwa-install-card {
    display: none !important;
  }
}
</style>
