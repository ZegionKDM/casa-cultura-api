import { ref, computed } from 'vue'
import {
  getInstitutionConfig,
  uploadDocumentTemplate,
  resetDocumentTemplate
} from '../../../services/superAdminService.js'

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || ''

const VALID_MIME_TYPES = ['image/png', 'image/jpeg', 'image/jpg', 'image/webp']
const MAX_SIZE_BY_TYPE = {
  credencial: 5 * 1024 * 1024, // 5 MB
  diploma: 10 * 1024 * 1024    // 10 MB
}

// Estado reactivo compartido entre vistas de Super Admin y Supervisor
const rawCredencialTemplateUrl = ref('')
const rawDiplomaTemplateUrl = ref('')
const templateVersion = ref(Date.now())
const isLoadingTemplates = ref(false)
const isSavingTemplate = ref(false)
const hasLoadedTemplates = ref(false)

export function resolveTemplateUrl(url, version = templateVersion.value) {
  if (!url) return ''
  if (url.startsWith('data:') || url.startsWith('blob:')) return url

  let full = url
  if (!/^https?:\/\//i.test(url)) {
    const base = API_BASE_URL
      ? API_BASE_URL.replace(/\/$/, '')
      : (typeof window !== 'undefined' ? window.location.origin : '')
    const path = url.startsWith('/') ? url : `/${url}`
    full = base ? `${base}${path}` : path
  }

  const separator = full.includes('?') ? '&' : '?'
  return `${full}${separator}v=${version}`
}

export function validateTemplateFile(file, tipo = 'credencial') {
  if (!file) {
    return { valid: false, error: 'No se seleccionó ningún archivo.' }
  }

  const mime = String(file.type || '').toLowerCase()
  if (!VALID_MIME_TYPES.includes(mime)) {
    return {
      valid: false,
      error: 'Formato de imagen no compatible. Usa PNG, JPG o WEBP.'
    }
  }

  const maxBytes = MAX_SIZE_BY_TYPE[tipo] || MAX_SIZE_BY_TYPE.credencial
  if (file.size > maxBytes) {
    const maxMb = Math.round(maxBytes / (1024 * 1024))
    return {
      valid: false,
      error: `El archivo excede el tamaño máximo permitido de ${maxMb} MB.`
    }
  }

  return { valid: true }
}

export function hasStoredUserSession() {
  if (typeof window === 'undefined') return false
  try {
    const raw =
      window.localStorage?.getItem?.('casa-cultura-user') ||
      window.sessionStorage?.getItem?.('casa-cultura-user')
    return Boolean(raw)
  } catch {
    return false
  }
}

export function isCurrentUserSuperAdmin() {
  if (typeof window === 'undefined') return false
  try {
    const raw =
      window.localStorage?.getItem?.('casa-cultura-user') ||
      window.sessionStorage?.getItem?.('casa-cultura-user')
    if (!raw) return false
    const user = JSON.parse(raw)
    const rawRole = user?.rol?.nombre || user?.rol || user?.role || ''
    const normalized = String(rawRole).toUpperCase().replace(/^ROLE_/, '')
    return normalized === 'SUPER_ADMIN'
  } catch {
    return false
  }
}

export function useDocumentTemplates() {
  const credencialTemplateUrl = computed(() =>
    resolveTemplateUrl(rawCredencialTemplateUrl.value, templateVersion.value)
  )

  const diplomaTemplateUrl = computed(() =>
    resolveTemplateUrl(rawDiplomaTemplateUrl.value, templateVersion.value)
  )

  function applyConfigPayload(config) {
    if (!config || typeof config !== 'object') return
    rawCredencialTemplateUrl.value = config.credencialPlantillaUrl || ''
    rawDiplomaTemplateUrl.value = config.diplomaPlantillaUrl || ''
    templateVersion.value = Date.now()
  }

  async function loadTemplates(force = false) {
    if (isLoadingTemplates.value) return
    if (hasLoadedTemplates.value && !force) return
    isLoadingTemplates.value = true
    try {
      const config = await getInstitutionConfig()
      applyConfigPayload(config)
      hasLoadedTemplates.value = true
    } catch {
      // Silencioso en caso de que el backend no responda o esté en modo pruebas sin endpoint
    } finally {
      isLoadingTemplates.value = false
    }
  }

  async function uploadTemplate(tipo, file) {
    if (hasStoredUserSession() && !isCurrentUserSuperAdmin()) {
      throw new Error('Acceso denegado: solo el rol Super Admin puede modificar plantillas.')
    }
    const validation = validateTemplateFile(file, tipo)
    if (!validation.valid) {
      throw new Error(validation.error)
    }

    isSavingTemplate.value = true
    try {
      const updated = await uploadDocumentTemplate(tipo, file)
      applyConfigPayload(updated)
      hasLoadedTemplates.value = true
      return updated
    } finally {
      isSavingTemplate.value = false
    }
  }

  async function resetTemplate(tipo) {
    if (hasStoredUserSession() && !isCurrentUserSuperAdmin()) {
      throw new Error('Acceso denegado: solo el rol Super Admin puede restablecer plantillas.')
    }
    isSavingTemplate.value = true
    try {
      const updated = await resetDocumentTemplate(tipo)
      applyConfigPayload(updated)
      hasLoadedTemplates.value = true
      return updated
    } finally {
      isSavingTemplate.value = false
    }
  }

  function resetLocalState() {
    rawCredencialTemplateUrl.value = ''
    rawDiplomaTemplateUrl.value = ''
    hasLoadedTemplates.value = false
    templateVersion.value = Date.now()
  }

  return {
    credencialTemplateUrl,
    diplomaTemplateUrl,
    rawCredencialTemplateUrl,
    rawDiplomaTemplateUrl,
    isLoadingTemplates,
    isSavingTemplate,
    loadTemplates,
    uploadTemplate,
    resetTemplate,
    resetLocalState
  }
}
