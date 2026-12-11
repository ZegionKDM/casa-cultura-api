/**
 * Normaliza y sanea cadenas leídas por lectores de códigos QR USB-HID (emulación de teclado).
 * 
 * Resuelve desajustes comunes de distribución de teclado físico (ej. lector configurado
 * en US/Inglés conectado a un equipo con layout Español / Latinoamericano) donde caracteres
 * como el guión '-' son convertidos en apóstrofe '\'', barra '/', o guión bajo '_'.
 * 
 * @param {string} raw - Texto sin procesar emitido por el lector o ingresado manualmente.
 * @returns {string} - Cadena limpia y normalizada para el backend.
 */
export function normalizeQrPayload(raw) {
  if (!raw || typeof raw !== 'string') return ''

  // 1. Eliminar caracteres de control invisibles (STX, ETX, CR, LF, etc.) y espacios extremos
  let clean = raw.replace(/[\x00-\x1F\x7F]/g, '').trim()

  if (!clean) return ''

  // 2. Normalización de UUID (formato 8-4-4-4-12 caracteres hexadecimales)
  // Detecta si los separadores fueron reemplazados por apóstrofes, barras o guiones bajos
  const uuidRegex = /^([0-9a-fA-F]{8})[^0-9a-fA-F]([0-9a-fA-F]{4})[^0-9a-fA-F]([0-9a-fA-F]{4})[^0-9a-fA-F]([0-9a-fA-F]{4})[^0-9a-fA-F]([0-9a-fA-F]{12})$/
  const uuidMatch = clean.match(uuidRegex)
  if (uuidMatch) {
    return [uuidMatch[1], uuidMatch[2], uuidMatch[3], uuidMatch[4], uuidMatch[5]].join('-').toLowerCase()
  }

  // 3. Normalización de matrículas institucionales (ej. ALU'2026'0001 -> ALU-2026-0001)
  if (/^[A-Za-z]{2,6}['/_][A-Za-z0-9]/.test(clean)) {
    clean = clean.replace(/['/_]/g, '-')
  }

  return clean
}
