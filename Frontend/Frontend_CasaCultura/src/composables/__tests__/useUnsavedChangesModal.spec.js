import { describe, it, expect, vi } from 'vitest'
import { useUnsavedChangesModal } from '../useUnsavedChangesModal.js'
import { confirmDialogState, handleConfirm, handleCancel } from '../useConfirmDialog.js'

describe('useUnsavedChangesModal', () => {
  it('does NOT close modal when mousedown is on an input or child element (text selection)', () => {
    const onClose = vi.fn()
    const { handleBackdropMouseDown, handleBackdropMouseUp } = useUnsavedChangesModal(() => false, onClose)

    const backdropElem = {}
    const inputElem = {}

    // Simulating dragging mouse: mousedown inside input
    handleBackdropMouseDown({ target: inputElem, currentTarget: backdropElem })

    // Mouse released on backdrop
    handleBackdropMouseUp({ target: backdropElem, currentTarget: backdropElem })

    expect(onClose).not.toHaveBeenCalled()
  })

  it('closes modal when genuinely clicking backdrop (mousedown & mouseup on backdrop) without unsaved changes', () => {
    const onClose = vi.fn()
    const { handleBackdropMouseDown, handleBackdropMouseUp } = useUnsavedChangesModal(() => false, onClose)

    const backdropElem = {}

    // Mousedown on backdrop
    handleBackdropMouseDown({ target: backdropElem, currentTarget: backdropElem })

    // Mouseup on backdrop
    handleBackdropMouseUp({ target: backdropElem, currentTarget: backdropElem })

    expect(onClose).toHaveBeenCalledOnce()
  })

  it('asks confirmation when isDirty is true on close attempt', async () => {
    const onClose = vi.fn()
    const { handleCloseAttempt } = useUnsavedChangesModal(() => true, onClose)

    // User cancels confirm
    const attempt1 = handleCloseAttempt()
    expect(confirmDialogState.isOpen).toBe(true)
    expect(confirmDialogState.message).toContain('Se perderán los datos o cambios que no se hayan guardado')
    handleCancel()
    await attempt1
    expect(onClose).not.toHaveBeenCalled()

    // User accepts confirm
    const attempt2 = handleCloseAttempt()
    expect(confirmDialogState.isOpen).toBe(true)
    handleConfirm()
    await attempt2
    expect(onClose).toHaveBeenCalledOnce()
  })
})
