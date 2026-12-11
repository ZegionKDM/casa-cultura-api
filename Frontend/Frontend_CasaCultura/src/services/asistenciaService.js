import { apiRequest } from './apiService.js'

/**
 * Registra asistencia automáticamente a partir de la credencial leída del código QR.
 * @param {string} credential - Cadena de texto o código decodificado del QR
 */
export function registrarAsistenciaQr(credential) {
  return apiRequest('/api/v1/asistencias/qr', {
    method: 'POST',
    body: JSON.stringify({ credential })
  })
}

/**
 * Registra asistencia manual para un alumno en un horario específico.
 */
export function registrarAsistenciaManual(payload) {
  return apiRequest('/api/v1/asistencias/manual', {
    method: 'POST',
    body: JSON.stringify(payload)
  })
}

/**
 * Obtiene la lista general de asistencias del día o filtrada por alumno.
 */
export function getAsistencias(fecha = '', alumnoId = null) {
  const params = new URLSearchParams()
  if (fecha) params.append('fecha', fecha)
  if (alumnoId) params.append('alumnoId', alumnoId)
  const query = params.toString() ? `?${params.toString()}` : ''
  return apiRequest(`/api/v1/asistencias${query}`)
}
