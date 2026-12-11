/**
 * Calcula la siguiente matrícula oficial secuencial disponible en formato ALU-YYYY-XXXX.
 * Busca el consecutivo más alto del año en curso dentro del padrón existente de alumnos.
 */
export function calculateNextMatricula(studentList = [], year = new Date().getFullYear()) {
  const prefix = `ALU-${year}-`
  let maxNum = 0

  for (const a of studentList || []) {
    if (a && a.matricula) {
      const match = String(a.matricula).trim().match(/^ALU-(\d{4})-(\d+)$/i)
      if (match) {
        const y = parseInt(match[1], 10)
        const seq = parseInt(match[2], 10)
        if (y === year && !Number.isNaN(seq) && seq > maxNum) {
          maxNum = seq
        }
      }
    }
  }

  if (maxNum === 0 && Array.isArray(studentList) && studentList.length > 0) {
    maxNum = studentList.length
  }

  const nextSeq = (maxNum + 1).toString().padStart(4, '0')
  return `${prefix}${nextSeq}`
}

/**
 * Normaliza el nombre de usuario sugerido para un alumno, preservando la
 * matrícula oficial en mayúsculas (ej. ALU-2026-0006) de forma consistente
 * en Super Administrador y Supervisor.
 */
export function formatStudentUsername(alumno) {
  if (!alumno) return ''
  if (alumno.matricula && String(alumno.matricula).trim()) {
    return String(alumno.matricula).trim().toUpperCase()
  }
  const fallback = alumno.correo || alumno.nombre || ''
  return String(fallback).trim().toLowerCase().replace(/\s+/g, '')
}

/**
 * Calcula la siguiente clave docente libre en formato DOC-XXX (ej. DOC-001, DOC-002),
 * buscando el primer entero positivo no ocupado entre todos los docentes existentes
 * (activos o inactivos), replicando exactamente la lógica del backend.
 */
export function calculateNextDocenteCodigo(docentesList = []) {
  const used = new Set()

  for (const d of docentesList || []) {
    if (d && d.codigo) {
      const match = String(d.codigo).trim().match(/^DOC-(\d+)$/i)
      if (match) {
        const num = parseInt(match[1], 10)
        if (!Number.isNaN(num) && num > 0) {
          used.add(num)
        }
      }
    }
  }

  let candidate = 1
  while (used.has(candidate)) {
    candidate++
  }

  return `DOC-${String(candidate).padStart(3, '0')}`
}

/**
 * Normaliza una parte de nombre de usuario removiendo acentos y caracteres especiales.
 */
function normalizeUsernameSegment(value) {
  if (!value) return ''
  return String(value)
    .trim()
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9]/g, '')
}

/**
 * Genera el nombre de usuario estándar para un docente en formato docente.nombre.apellido
 * de forma idéntica en el módulo de Docentes, Usuarios y Backend.
 */
export function formatTeacherUsername(docente) {
  if (!docente) return ''
  const rawFirst = String(docente.nombre || '').trim().split(/\s+/)[0] || ''
  const cleanFirst = normalizeUsernameSegment(rawFirst) || 'prof'
  const cleanLast = normalizeUsernameSegment(docente.apellidoPaterno || '') || 'user'
  return `docente.${cleanFirst}.${cleanLast}`
}

/**
 * Calcula el siguiente folio consecutivo de pago en formato PAG-YYYY-XXXX
 * consultando todos los pagos existentes para el año en curso.
 */
export function calculateNextPaymentFolio(pagosList = [], year = new Date().getFullYear()) {
  const prefix = `PAG-${year}-`
  let maxSeq = 0
  const usedRefs = new Set()

  for (const p of pagosList || []) {
    if (p && p.referencia && String(p.referencia).trim()) {
      const ref = String(p.referencia).trim().toUpperCase()
      usedRefs.add(ref)
      const match = ref.match(/^PAG-(\d{4})-(\d+)$/i)
      if (match) {
        const refYear = parseInt(match[1], 10)
        const seq = parseInt(match[2], 10)
        if (refYear === year && !Number.isNaN(seq) && seq > maxSeq) {
          maxSeq = seq
        }
      }
    }
  }

  let nextSeq = maxSeq + 1
  let candidate = `${prefix}${String(nextSeq).padStart(4, '0')}`
  while (usedRefs.has(candidate)) {
    nextSeq++
    candidate = `${prefix}${String(nextSeq).padStart(4, '0')}`
  }
  return candidate
}

/**
 * Obtiene el folio visible de un pago, priorizando la referencia persistida por el backend.
 */
export function formatPaymentFolio(pago) {
  if (!pago) return ''
  if (pago.referencia && String(pago.referencia).trim()) {
    return String(pago.referencia).trim()
  }
  const baseDate = pago.fechaPago || pago.fechaVencimiento || ''
  const yearMatch = String(baseDate).match(/^(\d{4})/)
  const year = yearMatch ? yearMatch[1] : new Date().getFullYear()
  const numericId = pago.id || 0
  return `PAG-${year}-${String(numericId).padStart(4, '0')}`
}
