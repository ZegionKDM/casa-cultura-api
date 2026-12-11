import { apiRequest } from './apiService.js'
import { getSuperAdminData } from './superAdminService.js'

export function getSupervisorData() {
  return getSuperAdminData()
}

export function createStudent(student) {
  return apiRequest('/api/v1/alumnos', {
    method: 'POST',
    body: JSON.stringify(student),
  })
}

export function updateStudent(id, student) {
  return apiRequest(`/api/v1/alumnos/${id}`, {
    method: 'PUT',
    body: JSON.stringify(student),
  })
}

export function deactivateStudent(id) {
  return apiRequest(`/api/v1/alumnos/${id}/desactivar`, {
    method: 'PATCH',
  })
}

export function activateStudent(id) {
  return apiRequest(`/api/v1/alumnos/${id}/activar`, {
    method: 'PATCH',
  })
}

export function deleteStudent(id) {
  return apiRequest(`/api/v1/alumnos/${id}`, {
    method: 'DELETE',
  })
}

export function generateStudentCredential(id) {
  return apiRequest(`/api/v1/alumnos/${id}/credencial`, {
    method: 'POST',
  })
}

export function generateStudentUser(id, request) {
  const body = typeof request === 'object' ? request : { password: request }
  return apiRequest(`/api/v1/alumnos/${id}/usuario`, {
    method: 'POST',
    body: JSON.stringify(body),
  })
}

export function enrollStudent(alumnoId, grupoId) {
  return apiRequest('/api/v1/inscripciones', {
    method: 'POST',
    body: JSON.stringify({ alumnoId, grupoId }),
  })
}
