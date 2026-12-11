const MODAL_SELECTORS = [
  '.modal-backdrop',
  '.modal-overlay',
  '.camera-modal-backdrop',
  '.global-confirm-backdrop',
  '.payment-reminder-modal-overlay',
  '.force-pwd-overlay',
  '.batch-print-backdrop',
  '.diploma-print-backdrop',
  '.confirm-modal-backdrop',
  '[role="dialog"]',
  '[aria-modal="true"]',
  '[data-modal-open="true"]',
]

function isElementVisible(el) {
  if (!el || typeof window === 'undefined') return false
  if (el.hidden || el.getAttribute?.('aria-hidden') === 'true') return false
  const style = window.getComputedStyle?.(el)
  if (style && (style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0')) {
    return false
  }
  return true
}

/**
 * Detecta si actualmente existe un modal abierto o un formulario modal en edición
 * para evitar cerrar modales, perder capturas o recargar la página abruptamente.
 */
export function hasOpenEditingModal() {
  if (typeof document === 'undefined') return false

  for (const selector of MODAL_SELECTORS) {
    const matches = document.querySelectorAll(selector)
    for (const el of matches) {
      if (isElementVisible(el)) {
        return true
      }
    }
  }

  const active = document.activeElement
  if (
    active &&
    ['INPUT', 'TEXTAREA', 'SELECT'].includes(active.tagName) &&
    active.closest?.('.modal-card, .modal-content, .modal-box, .modal-container, form[data-editing="true"]')
  ) {
    return true
  }

  return false
}

/**
 * Ejecuta `callback` tan pronto como ya no exista ningún modal/formulario abierto.
 * Retorna una función `cancel()` para detener la observación si el componente se desmonta.
 */
export function onEditingModalClosed(callback, { pollIntervalMs = 1200 } = {}) {
  if (typeof callback !== 'function') {
    return () => {}
  }

  if (!hasOpenEditingModal()) {
    callback()
    return () => {}
  }

  let finished = false
  let observer = null
  let pollTimer = null

  const cleanup = () => {
    if (observer) {
      observer.disconnect()
      observer = null
    }
    if (pollTimer != null) {
      clearInterval(pollTimer)
      pollTimer = null
    }
  }

  const check = () => {
    if (finished) return
    if (!hasOpenEditingModal()) {
      finished = true
      cleanup()
      callback()
    }
  }

  if (typeof MutationObserver !== 'undefined' && typeof document !== 'undefined' && document.body) {
    observer = new MutationObserver(check)
    observer.observe(document.body, {
      childList: true,
      subtree: true,
      attributes: true,
      attributeFilter: ['class', 'style', 'hidden', 'aria-hidden', 'data-modal-open'],
    })
  }

  if (pollIntervalMs > 0) {
    pollTimer = setInterval(check, pollIntervalMs)
  }

  return () => {
    finished = true
    cleanup()
  }
}
