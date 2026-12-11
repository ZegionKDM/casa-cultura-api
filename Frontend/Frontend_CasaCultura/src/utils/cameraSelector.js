/**
 * Utilidad de selección inteligente de cámaras para captura de fotografías.
 * Prioriza cámaras físicas/integradas del equipo y relega dispositivos virtuales
 * como "Enlace a Windows / Phone Link" únicamente como respaldo si no hay cámara física.
 */

const VIRTUAL_CAMERA_PATTERNS = [
  'phone link',
  'enlace a windows',
  'enlace movil',
  'enlace telef',
  'windows virtual',
  'virtual camera',
  'virtual cam',
  'obs virtual',
  'droidcam',
  'iriun',
  'epoccam',
  'camo',
  'continuity camera',
  'snap camera',
  'manycam',
  'ivcam',
  'splashtop',
  'ndi video',
  'screen capture'
]

const PHYSICAL_CAMERA_PATTERNS = [
  'integrated',
  'integrada',
  'built-in',
  'webcam',
  'hd camera',
  'hd user facing',
  'usb2.0',
  'usb video',
  'usb camera',
  'facetime',
  'front camera',
  'back camera',
  'rear camera',
  'logitech',
  'realtek',
  'chicony',
  'bison',
  'sunplus',
  'hp ',
  'hp truevision',
  'lenovo',
  'dell',
  'acer',
  'asus',
  'microsoft lifecam',
  'c920',
  'c922',
  'c270'
]

function normalizeLabel(label) {
  return String(label || '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim()
}

export function isVirtualCameraLabel(label) {
  const normalized = normalizeLabel(label)
  if (!normalized) return false
  return VIRTUAL_CAMERA_PATTERNS.some((pattern) => normalized.includes(pattern))
}

export function isPhysicalCameraLabel(label) {
  const normalized = normalizeLabel(label)
  if (!normalized || isVirtualCameraLabel(normalized)) return false
  return PHYSICAL_CAMERA_PATTERNS.some((pattern) => normalized.includes(pattern))
}

/**
 * Ordena las cámaras `videoinput` disponibles colocando primero las cámaras físicas/integradas,
 * luego dispositivos sin clasificar y al final los dispositivos virtuales (Phone Link, etc.).
 *
 * @param {MediaDeviceInfo[]} devices
 * @returns {Array<{ deviceId: string, label: string, isVirtual: boolean, isPhysical: boolean, priority: number }>}
 */
export function prioritizeVideoDevices(devices = []) {
  return (devices || [])
    .filter((d) => d && d.kind === 'videoinput')
    .map((d, index) => {
      const label = String(d.label || '').trim()
      const isVirtual = isVirtualCameraLabel(label)
      const isPhysical = isPhysicalCameraLabel(label)
      const priority = isVirtual ? 2 : isPhysical ? 0 : 1
      return {
        deviceId: d.deviceId || '',
        groupId: d.groupId || '',
        label: label || `Cámara ${index + 1}`,
        rawLabel: label,
        isVirtual,
        isPhysical,
        priority,
        originalIndex: index
      }
    })
    .sort((a, b) => {
      if (a.priority !== b.priority) return a.priority - b.priority
      return a.originalIndex - b.originalIndex
    })
}

/**
 * Retorna la mejor cámara disponible (física prioritaria; virtual solo como último recurso).
 *
 * @param {MediaDeviceInfo[]} devices
 * @returns {object|null}
 */
export function pickPreferredVideoDevice(devices = []) {
  const sorted = prioritizeVideoDevices(devices)
  return sorted.length > 0 ? sorted[0] : null
}

/**
 * Determina si una cámara seleccionada debe considerarse frontal (modo espejo)
 * según su etiqueta o configuración de facingMode.
 */
export function shouldMirrorCamera(label, fallbackFacingMode = 'user') {
  const normalized = normalizeLabel(label)
  if (!normalized) return fallbackFacingMode === 'user'
  if (normalized.includes('back') || normalized.includes('rear') || normalized.includes('trasera') || normalized.includes('environment')) {
    return false
  }
  return true
}
