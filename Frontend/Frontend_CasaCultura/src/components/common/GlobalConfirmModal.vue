<script setup>
import { onMounted, onUnmounted } from 'vue'
import {
  AlertTriangle,
  AlertCircle,
  Info,
  X
} from 'lucide-vue-next'
import {
  confirmDialogState,
  handleConfirm,
  handleCancel
} from '../../composables/useConfirmDialog.js'

function handleKeydown(e) {
  if (!confirmDialogState.isOpen) return
  if (e.key === 'Escape') {
    e.preventDefault()
    handleCancel()
  } else if (e.key === 'Enter') {
    e.preventDefault()
    handleConfirm()
  }
}

onMounted(() => {
  window.addEventListener('keydown', handleKeydown)
})

onUnmounted(() => {
  window.removeEventListener('keydown', handleKeydown)
})
</script>

<template>
  <Transition name="confirm-fade">
    <div
      v-if="confirmDialogState.isOpen"
      class="global-confirm-backdrop"
      role="dialog"
      aria-modal="true"
      @click.self="handleCancel"
    >
      <div class="global-confirm-card" :class="confirmDialogState.variant">
        <button
          type="button"
          class="confirm-close-btn"
          aria-label="Cerrar"
          @click="handleCancel"
        >
          <X :size="18" />
        </button>

        <div class="confirm-body">
          <div class="confirm-icon-box" :class="confirmDialogState.variant">
            <AlertTriangle
              v-if="confirmDialogState.variant === 'warning'"
              :size="26"
            />
            <AlertCircle
              v-else-if="confirmDialogState.variant === 'danger'"
              :size="26"
            />
            <Info
              v-else
              :size="26"
            />
          </div>

          <div class="confirm-text">
            <h3 class="confirm-title">{{ confirmDialogState.title }}</h3>
            <p class="confirm-message">{{ confirmDialogState.message }}</p>
          </div>
        </div>

        <div class="confirm-actions">
          <button
            type="button"
            class="btn-cancel"
            @click="handleCancel"
          >
            {{ confirmDialogState.cancelText }}
          </button>

          <button
            type="button"
            class="btn-confirm"
            :class="confirmDialogState.variant"
            @click="handleConfirm"
          >
            {{ confirmDialogState.confirmText }}
          </button>
        </div>
      </div>
    </div>
  </Transition>
</template>

<style scoped>
.global-confirm-backdrop {
  position: fixed;
  top: 0;
  left: 0;
  width: 100vw;
  height: 100vh;
  background-color: rgba(15, 23, 42, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 999999;
  padding: 16px;
  box-sizing: border-box;
  overscroll-behavior: contain;
}

.global-confirm-card {
  position: relative;
  background: #ffffff;
  width: 100%;
  max-width: 440px;
  border-radius: 16px;
  box-shadow: 0 20px 40px -10px rgba(0, 0, 0, 0.25), 0 0 0 1px rgba(0, 0, 0, 0.05);
  padding: 24px;
  box-sizing: border-box;
  animation: confirm-pop 150ms ease-out;
}

.confirm-close-btn {
  position: absolute;
  top: 16px;
  right: 16px;
  background: transparent;
  border: none;
  color: #94a3b8;
  cursor: pointer;
  padding: 6px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: background-color 150ms ease-out, color 150ms ease-out;
}

.confirm-close-btn:hover {
  background: #f1f5f9;
  color: #334155;
}

.confirm-body {
  display: flex;
  gap: 16px;
  align-items: flex-start;
  margin-bottom: 24px;
}

.confirm-icon-box {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.confirm-icon-box.warning {
  background: #fef3c7;
  color: #d97706;
}

.confirm-icon-box.danger {
  background: #fee2e2;
  color: #dc2626;
}

.confirm-icon-box.info {
  background: #eff6ff;
  color: #2563eb;
}

.confirm-text {
  flex: 1;
  min-width: 0;
}

.confirm-title {
  margin: 0 0 6px;
  font-size: 17px;
  font-weight: 700;
  color: #0f172a;
  line-height: 1.3;
}

.confirm-message {
  margin: 0;
  font-size: 13.5px;
  color: #475569;
  line-height: 1.5;
  white-space: pre-line;
}

.confirm-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.btn-cancel {
  padding: 9px 18px;
  background: #f8fafc;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  color: #475569;
  cursor: pointer;
  transition: background-color 150ms ease-out, color 150ms ease-out, border-color 150ms ease-out;
}

.btn-cancel:hover {
  background: #f1f5f9;
  color: #1e293b;
  border-color: #94a3b8;
}

.btn-confirm {
  padding: 9px 20px;
  border: none;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  color: #ffffff;
  cursor: pointer;
  transition: background-color 150ms ease-out, opacity 150ms ease-out;
  box-shadow: 0 2px 6px rgba(0, 0, 0, 0.1);
}

.btn-confirm.warning {
  background: #d97706;
}

.btn-confirm.warning:hover {
  background: #b45309;
}

.btn-confirm.danger {
  background: #dc2626;
}

.btn-confirm.danger:hover {
  background: #b91c1c;
}

.btn-confirm.info {
  background: #2563eb;
}

.btn-confirm.info:hover {
  background: #1d4ed8;
}

/* Animations */
.confirm-fade-enter-active,
.confirm-fade-leave-active {
  transition: opacity 150ms ease-out;
}

.confirm-fade-enter-from,
.confirm-fade-leave-to {
  opacity: 0;
}

@keyframes confirm-pop {
  0% {
    opacity: 0;
    transform: scale(0.97) translateY(4px);
  }
  100% {
    opacity: 1;
    transform: scale(1) translateY(0);
  }
}

/* Theme support */
:global([data-theme="dark"]) .global-confirm-card {
  background: #111827 !important;
  border: 1px solid #1f2937 !important;
  box-shadow: 0 25px 50px -12px rgba(0, 0, 0, 0.7) !important;
}

:global([data-theme="dark"]) .confirm-title {
  color: #f8fafc !important;
}

:global([data-theme="dark"]) .confirm-message {
  color: #cbd5e1 !important;
}

:global([data-theme="dark"]) .confirm-close-btn:hover {
  background: #1f2937 !important;
  color: #ffffff !important;
}

:global([data-theme="dark"]) .btn-cancel {
  background: #1e293b !important;
  border-color: #334155 !important;
  color: #cbd5e1 !important;
}

:global([data-theme="dark"]) .btn-cancel:hover {
  background: #334155 !important;
  color: #ffffff !important;
}

:global([data-theme="dark"]) .confirm-icon-box.warning {
  background: #2d2415 !important;
  color: #fbbf24 !important;
}

:global([data-theme="dark"]) .confirm-icon-box.danger {
  background: #3c1414 !important;
  color: #f87171 !important;
}

:global([data-theme="dark"]) .confirm-icon-box.info {
  background: #172554 !important;
  color: #60a5fa !important;
}

:global([data-theme="salmon"]) .global-confirm-card {
  background: #ffffff !important;
  border: 1px solid #fecdd3 !important;
}

:global([data-theme="salmon"]) .confirm-title {
  color: #831843 !important;
}
</style>
