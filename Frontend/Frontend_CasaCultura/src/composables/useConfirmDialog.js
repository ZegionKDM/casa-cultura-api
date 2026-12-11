import { reactive } from 'vue'

export const confirmDialogState = reactive({
  isOpen: false,
  title: 'Confirmación',
  message: '',
  confirmText: 'Aceptar',
  cancelText: 'Cancelar',
  variant: 'warning', // 'warning' | 'danger' | 'info'
  resolve: null
})

/**
 * Shows an in-app confirmation modal dialog without native browser localhost alert.
 * Returns a Promise that resolves to true if confirmed, false if cancelled.
 *
 * @param {Object} options
 * @param {string} [options.title='Confirmación']
 * @param {string} options.message
 * @param {string} [options.confirmText='Aceptar']
 * @param {string} [options.cancelText='Cancelar']
 * @param {'warning'|'danger'|'info'} [options.variant='warning']
 * @returns {Promise<boolean>}
 */
export function confirmAction({
  title = 'Confirmación',
  message = '¿Deseas continuar con esta acción?',
  confirmText = 'Aceptar',
  cancelText = 'Cancelar',
  variant = 'warning'
} = {}) {
  return new Promise((resolve) => {
    confirmDialogState.title = title
    confirmDialogState.message = message
    confirmDialogState.confirmText = confirmText
    confirmDialogState.cancelText = cancelText
    confirmDialogState.variant = variant
    confirmDialogState.isOpen = true
    confirmDialogState.resolve = resolve
  })
}

export function handleConfirm() {
  if (confirmDialogState.resolve) {
    confirmDialogState.resolve(true)
  }
  confirmDialogState.isOpen = false
  confirmDialogState.resolve = null
}

export function handleCancel() {
  if (confirmDialogState.resolve) {
    confirmDialogState.resolve(false)
  }
  confirmDialogState.isOpen = false
  confirmDialogState.resolve = null
}
