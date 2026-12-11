import { apiUpload } from './apiService'

/**
 * Resuelve un nombre de archivo con formato ligero WebP.
 * @param {File|Blob} file 
 * @param {string} prefix 
 * @returns {string}
 */
function resolveWebpFileName(file, prefix) {
  if (file?.name) {
    if (file.name.toLowerCase().endsWith('.webp')) {
      return file.name
    }
    return file.name.replace(/\.[^/.]+$/, '.webp')
  }
  return `${prefix}_${Date.now()}.webp`
}

/**
 * Sube una fotografía de alumno antes de guardarlo o durante su registro en formato WebP ligero.
 * @param {File|Blob} file Archivo o Blob de imagen (WebP)
 * @returns {Promise<{ url: string }>}
 */
export async function uploadStudentPhoto(file) {
  const formData = new FormData()
  const fileName = resolveWebpFileName(file, 'foto_alumno')
  formData.append('archivo', file, fileName)

  return apiUpload('/api/v1/archivos/fotos/alumno', formData)
}

/**
 * Actualiza la fotografía de un alumno ya existente en formato WebP ligero.
 * @param {number|string} studentId ID del alumno
 * @param {File|Blob} file Archivo o Blob de imagen (WebP)
 * @returns {Promise<{ url: string }>}
 */
export async function updateStudentPhoto(studentId, file) {
  const formData = new FormData()
  const fileName = resolveWebpFileName(file, `foto_alumno_${studentId}`)
  formData.append('archivo', file, fileName)

  return apiUpload(`/api/v1/alumnos/${studentId}/foto`, formData)
}

/**
 * Sube una fotografía de docente antes de guardarlo o durante su registro en formato WebP ligero.
 * @param {File|Blob} file Archivo o Blob de imagen (WebP)
 * @returns {Promise<{ url: string }>}
 */
export async function uploadTeacherPhoto(file) {
  const formData = new FormData()
  const fileName = resolveWebpFileName(file, 'foto_docente')
  formData.append('archivo', file, fileName)

  return apiUpload('/api/v1/archivos/fotos/docente', formData)
}

/**
 * Sube una fotografía de usuario administrativo (supervisor o super admin) en formato WebP ligero.
 * @param {File|Blob} file Archivo o Blob de imagen (WebP)
 * @returns {Promise<{ url: string }>}
 */
export async function uploadUserPhoto(file) {
  const formData = new FormData()
  const fileName = resolveWebpFileName(file, 'foto_usuario')
  formData.append('archivo', file, fileName)

  return apiUpload('/api/v1/archivos/fotos/usuario', formData)
}
