/**
 * Utilidad para cálculo y gestión de ciclos escolares activos y fechas en zona horaria America/Mexico_City.
 *
 * Regla de negocio:
 * - Semestre A: Enero a Junio (meses 1 a 6) -> ${year}-A (ej. 2026-A)
 * - Semestre B: Julio a Diciembre (meses 7 a 12) -> ${year}-B (ej. 2026-B)
 */
export const MEXICO_TIMEZONE = 'America/Mexico_City'

export function getMexicoDateParts(date = new Date()) {
  const safeDate = date instanceof Date && !Number.isNaN(date.getTime()) ? date : new Date()
  try {
    const formatter = new Intl.DateTimeFormat('en-CA', {
      timeZone: MEXICO_TIMEZONE,
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
      hour12: false
    })
    const parts = {}
    for (const part of formatter.formatToParts(safeDate)) {
      if (part.type !== 'literal') {
        parts[part.type] = part.value
      }
    }
    const year = Number(parts.year)
    const month = Number(parts.month) // 1..12
    const day = Number(parts.day)
    const hour = parts.hour === '24' ? '00' : String(parts.hour || '00').padStart(2, '0')
    const minute = String(parts.minute || '00').padStart(2, '0')
    const second = String(parts.second || '00').padStart(2, '0')
    const monthStr = String(month).padStart(2, '0')
    const dayStr = String(day).padStart(2, '0')
    return {
      year,
      month,
      monthIndex: month - 1,
      day,
      hour,
      minute,
      second,
      isoDate: `${year}-${monthStr}-${dayStr}`,
      formattedDateTime: `${dayStr}/${monthStr}/${year} ${hour}:${minute} (Oaxaca)`
    }
  } catch {
    const year = safeDate.getFullYear()
    const month = safeDate.getMonth() + 1
    const day = safeDate.getDate()
    const hour = String(safeDate.getHours()).padStart(2, '0')
    const minute = String(safeDate.getMinutes()).padStart(2, '0')
    const second = String(safeDate.getSeconds()).padStart(2, '0')
    const monthStr = String(month).padStart(2, '0')
    const dayStr = String(day).padStart(2, '0')
    return {
      year,
      month,
      monthIndex: month - 1,
      day,
      hour,
      minute,
      second,
      isoDate: `${year}-${monthStr}-${dayStr}`,
      formattedDateTime: `${dayStr}/${monthStr}/${year} ${hour}:${minute}`
    }
  }
}

export function getCurrentMexicoYear(date = new Date()) {
  return getMexicoDateParts(date).year
}

export function getDynamicCicloEscolarLabel(date = new Date()) {
  return `Ciclo Escolar ${getCurrentMexicoYear(date)}`
}

export function getAutoCicloActivo(date = new Date()) {
  const { year, month } = getMexicoDateParts(date)
  const semester = month <= 6 ? 'A' : 'B'
  return `${year}-${semester}`
}
