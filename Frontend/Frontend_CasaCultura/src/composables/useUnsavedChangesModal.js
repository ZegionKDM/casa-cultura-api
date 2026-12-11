import { confirmAction } from './useConfirmDialog.js'

/**
 * Composable for handling modal closures safely:
 * 1. Prevents modal from closing when users drag/select text inside inputs or modal card.
 * 2. Prompts a confirmation warning if the user attempts to close with unsaved data/changes.
 */
export function useUnsavedChangesModal(checkIsDirty, emitClose) {
  let isBackdropMouseDown = false

  function handleBackdropMouseDown(e) {
    isBackdropMouseDown = (e.target === e.currentTarget)
  }

  function handleBackdropMouseUp(e) {
    if (isBackdropMouseDown && e.target === e.currentTarget) {
      handleCloseAttempt()
    }
    isBackdropMouseDown = false
  }

  async function handleCloseAttempt() {
    let dirty = false
    try {
      dirty = typeof checkIsDirty === 'function' ? checkIsDirty() : Boolean(checkIsDirty?.value ?? checkIsDirty)
    } catch (err) {
      dirty = false
    }

    if (dirty) {
      const confirmed = await confirmAction({
        title: 'Cambios sin guardar',
        message: '¿Estás seguro de salir? Se perderán los datos o cambios que no se hayan guardado.',
        confirmText: 'Salir sin guardar',
        cancelText: 'Continuar editando',
        variant: 'warning'
      })
      if (!confirmed) {
        return
      }
    }

    if (typeof emitClose === 'function') {
      emitClose()
    }
  }

  return {
    handleBackdropMouseDown,
    handleBackdropMouseUp,
    handleCloseAttempt
  }
}
