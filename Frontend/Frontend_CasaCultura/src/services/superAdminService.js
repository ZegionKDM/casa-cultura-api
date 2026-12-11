import { apiRequest, apiUpload, apiDownload } from './apiService'

const DATA_ENDPOINTS = {
  alumnos: '/api/v1/alumnos',
  docentes: '/api/v1/docentes',
  cursos: '/api/v1/cursos',
  ofertas: '/api/v1/ofertas',
  grupos: '/api/v1/grupos',
  categorias: '/api/v1/categorias-edad',
  inscripciones: '/api/v1/inscripciones',
  pagos: '/api/v1/pagos',
  asistencias: '/api/v1/asistencias',
  usuarios: '/api/v1/auth/usuarios',
  roles: '/api/v1/roles',
  horarios: '/api/v1/horarios',
  asignacionesDocentes: '/api/v1/asignaciones-docentes'
}

const safeFetch = (url) =>
  apiRequest(url)
    .then((res) => (Array.isArray(res) ? res : Array.isArray(res?.data) ? res.data : (res || [])))
    .catch((err) => {
      console.warn(`[getSuperAdminData] Fallo al consultar ${url}:`, err?.message || err)
      return null
    })

export async function getSuperAdminModules(keys = []) {
  const uniqueKeys = [...new Set((keys || []).filter((key) => Boolean(DATA_ENDPOINTS[key])))]
  if (uniqueKeys.length === 0) return {}

  const entries = await Promise.all(
    uniqueKeys.map(async (key) => [key, await safeFetch(DATA_ENDPOINTS[key])])
  )

  const patch = {}
  for (const [key, value] of entries) {
    if (value !== null) {
      patch[key] = value
    }
  }
  return patch
}

export function getSuperAdminData() {
  const keys = Object.keys(DATA_ENDPOINTS)
  return Promise.all(keys.map((key) => safeFetch(DATA_ENDPOINTS[key]))).then((results) => {
    const payload = {}
    keys.forEach((key, idx) => {
      payload[key] = results[idx]
    })
    return payload
  })
}

// Alumnos
export function getNextStudentMatricula() {
  return apiRequest('/api/v1/alumnos/siguiente-matricula')
}

export function createStudent(student) {
  return apiRequest('/api/v1/alumnos', { method: 'POST', body: JSON.stringify(student) })
}

export function updateStudent(id, student) {
  return apiRequest(`/api/v1/alumnos/${id}`, { method: 'PUT', body: JSON.stringify(student) })
}

export function deactivateStudent(id) {
  return apiRequest(`/api/v1/alumnos/${id}/desactivar`, { method: 'PATCH' })
}

export function activateStudent(id) {
  return apiRequest(`/api/v1/alumnos/${id}/activar`, { method: 'PATCH' })
}

export function deleteStudent(id) {
  return apiRequest(`/api/v1/alumnos/${id}`, { method: 'DELETE' })
}

export function regenerateStudentQr(id) {
  return apiRequest(`/api/v1/alumnos/${id}/qr`, { method: 'POST' })
}

export function generateStudentCredential(id) {
  return apiRequest(`/api/v1/alumnos/${id}/credencial`, { method: 'POST' })
}

export function generateStudentUser(id, request) {
  return apiRequest(`/api/v1/alumnos/${id}/usuario`, { method: 'POST', body: JSON.stringify(request) })
}

export function importStudentsFile(file) {
  const formData = new FormData()
  formData.append('archivo', file)
  return apiUpload('/api/v1/alumnos/importacion', formData)
}

export function downloadStudentsImportTemplate(formato = 'xlsx') {
  return apiDownload(`/api/v1/alumnos/importacion/plantilla?formato=${encodeURIComponent(formato)}`)
}

// Docentes
export function getNextTeacherCode() {
  return apiRequest('/api/v1/docentes/siguiente-codigo')
}

export function createTeacher(teacher) {
  return apiRequest('/api/v1/docentes', { method: 'POST', body: JSON.stringify(teacher) })
}

export function updateTeacher(id, teacher) {
  return apiRequest(`/api/v1/docentes/${id}`, { method: 'PUT', body: JSON.stringify(teacher) })
}

export function deactivateTeacher(id) {
  return apiRequest(`/api/v1/docentes/${id}/desactivar`, { method: 'PATCH' })
}

export function assignTeacherToGroup(assignment) {
  return apiRequest('/api/v1/asignaciones-docentes', { method: 'POST', body: JSON.stringify(assignment) })
}

export function syncGroupTeachers(grupoId, payload) {
  return apiRequest(`/api/v1/asignaciones-docentes/grupo/${grupoId}/docentes`, {
    method: 'PUT',
    body: JSON.stringify(payload)
  })
}

export function removeTeacherFromGroup(grupoId, docenteId) {
  return apiRequest(`/api/v1/asignaciones-docentes/grupo/${grupoId}/docente/${docenteId}`, {
    method: 'DELETE'
  })
}

export function getTeacherAssignmentsByGroup(grupoId) {
  return apiRequest(`/api/v1/asignaciones-docentes/grupo/${grupoId}`)
}

export function getAllTeacherAssignments() {
  return apiRequest('/api/v1/asignaciones-docentes')
}

// Cursos, Categorías, Ofertas y Grupos
export function createCourse(course) {
  return apiRequest('/api/v1/cursos', { method: 'POST', body: JSON.stringify(course) })
}

export function updateCourse(id, course) {
  return apiRequest(`/api/v1/cursos/${id}`, { method: 'PUT', body: JSON.stringify(course) })
}

export function createAgeCategory(category) {
  return apiRequest('/api/v1/categorias-edad', { method: 'POST', body: JSON.stringify(category) })
}

export function updateAgeCategory(id, category) {
  return apiRequest(`/api/v1/categorias-edad/${id}`, { method: 'PUT', body: JSON.stringify(category) })
}

export function deleteAgeCategory(id) {
  return apiRequest(`/api/v1/categorias-edad/${id}`, { method: 'DELETE' })
}

export function createOffer(offer) {
  return apiRequest('/api/v1/ofertas', { method: 'POST', body: JSON.stringify(offer) })
}

export function updateOffer(id, offer) {
  return apiRequest(`/api/v1/ofertas/${id}`, { method: 'PUT', body: JSON.stringify(offer) })
}

export function createGroup(group) {
  return apiRequest('/api/v1/grupos', { method: 'POST', body: JSON.stringify(group) })
}

export function updateGroup(id, group) {
  return apiRequest(`/api/v1/grupos/${id}`, { method: 'PUT', body: JSON.stringify(group) })
}

export function getGroupDetail(grupoId) {
  return apiRequest(`/api/v1/grupos/${grupoId}/detalle`)
}

// Horarios
export function createSchedule(schedule) {
  return apiRequest('/api/v1/horarios', { method: 'POST', body: JSON.stringify(schedule) })
}

export function createSchedulesBatch(batchPayload) {
  return apiRequest('/api/v1/horarios/batch', { method: 'POST', body: JSON.stringify(batchPayload) })
}

export function updateSchedule(id, schedule) {
  return apiRequest(`/api/v1/horarios/${id}`, { method: 'PUT', body: JSON.stringify(schedule) })
}

export function getAllSchedules() {
  return apiRequest('/api/v1/horarios')
}

export function deleteSchedule(id) {
  return apiRequest(`/api/v1/horarios/${id}`, { method: 'DELETE' })
}

export function getGroupSchedules(grupoId) {
  return apiRequest(`/api/v1/grupos/${grupoId}/horarios`)
}

// Inscripciones
export function createEnrollment(enrollment) {
  return apiRequest('/api/v1/inscripciones', { method: 'POST', body: JSON.stringify(enrollment) })
}

export function createEnrollmentsBatch(batch) {
  return apiRequest('/api/v1/inscripciones/batch', {
    method: 'POST',
    body: JSON.stringify(batch),
  })
}

export function deactivateEnrollment(id) {
  return apiRequest(`/api/v1/inscripciones/${id}/baja`, { method: 'PATCH' })
}

// Pagos
export function getNextPaymentFolio() {
  return apiRequest('/api/v1/pagos/siguiente-folio')
}

export function createPayment(payment) {
  return apiRequest('/api/v1/pagos', { method: 'POST', body: JSON.stringify(payment) })
}

export function updatePaymentStatus(id, estado) {
  return apiRequest(`/api/v1/pagos/${id}/estado`, {
    method: 'PATCH',
    body: JSON.stringify({ estado })
  })
}

// Usuarios
export function createUser(user) {
  return apiRequest('/api/v1/auth/usuarios', { method: 'POST', body: JSON.stringify(user) })
}

export function deactivateUser(id) {
  return apiRequest(`/api/v1/auth/usuarios/${id}/desactivar`, { method: 'PATCH' })
}

export function activateUser(id) {
  return apiRequest(`/api/v1/auth/usuarios/${id}/activar`, { method: 'PATCH' })
}

export function deleteUser(id) {
  return apiRequest(`/api/v1/auth/usuarios/${id}`, { method: 'DELETE' })
}

export function resetUserPassword(id, password) {
  return apiRequest(`/api/v1/auth/usuarios/${id}/password`, {
    method: 'PUT',
    body: JSON.stringify({ passwordNueva: password }),
  })
}

// Roles
export function createRole(role) {
  return apiRequest('/api/v1/roles', { method: 'POST', body: JSON.stringify(role) })
}

export function updateRole(id, role) {
  return apiRequest(`/api/v1/roles/${id}`, { method: 'PUT', body: JSON.stringify(role) })
}

export function deleteRole(id) {
  return apiRequest(`/api/v1/roles/${id}`, { method: 'DELETE' })
}

// Asistencias
export function registerAttendance(attendance) {
  return apiRequest('/api/v1/asistencias/manual', { method: 'POST', body: JSON.stringify(attendance) })
}

export function registerQrAttendance(payload) {
  return apiRequest('/api/v1/asistencias/qr', { method: 'POST', body: JSON.stringify(payload) })
}

export function generateAbsences(date) {
  const query = date ? `?fecha=${date}` : ''
  return apiRequest(`/api/v1/asistencias/faltas${query}`, { method: 'POST' })
}

// Reportes
export function getAttendanceReport(from, to) {
  const params = new URLSearchParams()
  if (from) params.set('desde', from)
  if (to) params.set('hasta', to)
  return apiRequest(`/api/v1/reportes/asistencias/resumen?${params.toString()}`)
}
// Gestión adicional de Pagos
export function updatePayment(id, payment) {
  return apiRequest(`/api/v1/pagos/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payment)
  })
}

export function deletePayment(id) {
  return apiRequest(`/api/v1/pagos/${id}`, {
    method: 'DELETE'
  })
}

// Gestión de Docentes y Usuarios Adicionales
export function generateTeacherUser(id, request) {
  return apiRequest(`/api/v1/docentes/${id}/usuario`, {
    method: 'POST',
    body: JSON.stringify(request)
  })
}

export function fetchUnprovisionedUsers() {
  return apiRequest('/api/v1/auth/usuarios/sin-usuario')
}

export function updateUser(id, user) {
  return apiRequest(`/api/v1/auth/usuarios/${id}`, {
    method: 'PUT',
    body: JSON.stringify(user)
  })
}

// Notificaciones de Pagos por Correo (Automáticas e Individuales)
export function notifyUpcomingPayments(days = 7) {
  return apiRequest(`/api/v1/pagos/notificar-vencimientos?dias=${days}`, { method: 'POST' })
}

export function notifyLatePayments() {
  return apiRequest('/api/v1/pagos/notificar-retrasados', { method: 'POST' })
}

export function notifyAllAutomaticPayments(days = 7) {
  return apiRequest(`/api/v1/pagos/notificar-automatico?dias=${days}`, { method: 'POST' })
}

export function notifyIndividualPayment(id) {
  return apiRequest(`/api/v1/pagos/${id}/notificar`, { method: 'POST' })
}

export function notifyIndividualEnrollment(inscripcionId) {
  return apiRequest(`/api/v1/pagos/inscripciones/${inscripcionId}/notificar`, { method: 'POST' })
}
export function activateTeacher(id) {
  return apiRequest(`/api/v1/docentes/${id}/activar`, { method: 'PATCH' })
}

export function deleteTeacher(id) {
  return apiRequest(`/api/v1/docentes/${id}`, { method: 'DELETE' })
}

export function deleteEnrollment(id) {
  return apiRequest(`/api/v1/inscripciones/${id}`, { method: 'DELETE' })
}

export function getInstitutionConfig() {
  return apiRequest('/api/v1/configuracion/institucion')
}

export function updateInstitutionConfig(data) {
  return apiRequest('/api/v1/configuracion/institucion', {
    method: 'PUT',
    body: JSON.stringify(data)
  })
}

// Plantillas de Credenciales y Diplomas (Solo Super Admin puede subir o restablecer)
export function uploadDocumentTemplate(tipo, file) {
  const formData = new FormData()
  formData.append('archivo', file)
  return apiUpload(`/api/v1/configuracion/institucion/plantillas/${tipo}`, formData)
}

export function resetDocumentTemplate(tipo) {
  return apiRequest(`/api/v1/configuracion/institucion/plantillas/${tipo}`, {
    method: 'DELETE'
  })
}

export function changeMyPassword(passwordActual, passwordNueva) {
  return apiRequest('/api/v1/auth/me/password', {
    method: 'PUT',
    body: JSON.stringify({ passwordActual, passwordNueva })
  })
}

// Personalización de Correos Electrónicos (Solo Super Admin)
export function getEmailTemplateConfig() {
  return apiRequest('/api/admin/config/email-template')
}

export function updateEmailTemplateConfig(data) {
  return apiRequest('/api/admin/config/email-template', {
    method: 'PUT',
    body: JSON.stringify(data)
  })
}

export function sendTestEmailTemplate(email) {
  return apiRequest('/api/admin/config/email-template/test', {
    method: 'POST',
    body: JSON.stringify({ email })
  })
}

// Bitácora de Actividad con trazabilidad de usuario responsable
export function getBitacoraEvents(params = {}) {
  const query = new URLSearchParams()
  if (params.modulo && params.modulo !== 'TODOS') query.set('modulo', params.modulo)
  if (params.accion && params.accion !== 'ALL') query.set('accion', params.accion)
  if (params.q && String(params.q).trim()) query.set('q', String(params.q).trim())
  const qs = query.toString()
  return apiRequest(`/api/v1/bitacora${qs ? `?${qs}` : ''}`).then((res) =>
    Array.isArray(res) ? res : Array.isArray(res?.data) ? res.data : []
  )
}

