/**
 * Utilidad para cálculo y gestión de ciclos escolares activos en SIGEC Tlaxiaco.
 *
 * Regla de negocio:
 * - Semestre A: Enero a Junio (meses 0 a 5 en JavaScript Date) -> ${year}-A (ej. 2026-A)
 * - Semestre B: Julio a Diciembre (meses 6 a 11 en JavaScript Date) -> ${year}-B (ej. 2026-B)
 */
export function getAutoCicloActivo(date = new Date()) {
  const year = date.getFullYear()
  const semester = date.getMonth() < 6 ? 'A' : 'B'
  return `${year}-${semester}`
}
