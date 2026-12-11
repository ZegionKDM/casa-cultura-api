import { ref } from 'vue'

const STORAGE_KEY = 'casa_cultura_especialidades_docentes'

const DEFAULT_SPECIALTIES = [
  'Artes plásticas y pintura',
  'Banda filarmónica y viento',
  'Canto y expresión vocal',
  'Danza folclórica y tradicional',
  'Danza moderna y clásica',
  'Escultura y modelado',
  'Fotografía cultural',
  'Guitarra clásica y cuerdas',
  'Informática y nuevas tecnologías',
  'Música tradicional',
  'Piano y teclados',
  'Teatro y expresión escénica'
]

export function formatSpecialty(str) {
  if (!str || typeof str !== 'string') return ''
  const trimmed = str.trim()
  if (!trimmed) return ''
  // Respetar la primera mayúscula:
  if (trimmed === trimmed.toUpperCase()) {
    return trimmed.charAt(0).toUpperCase() + trimmed.slice(1).toLowerCase()
  }
  return trimmed.charAt(0).toUpperCase() + trimmed.slice(1)
}

function loadPersistedSpecialties() {
  try {
    if (typeof window !== 'undefined' && window.localStorage) {
      const raw = localStorage.getItem(STORAGE_KEY)
      if (raw) {
        const parsed = JSON.parse(raw)
        if (Array.isArray(parsed) && parsed.length > 0) {
          return parsed.map(formatSpecialty).filter(Boolean)
        }
      }
    }
  } catch (e) {
    console.warn('No se pudieron cargar especialidades de localStorage', e)
  }
  return [...DEFAULT_SPECIALTIES]
}

function saveSpecialties(list) {
  try {
    if (typeof window !== 'undefined' && window.localStorage) {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(list))
    }
  } catch (e) {
    console.warn('No se pudieron guardar especialidades en localStorage', e)
  }
}

// Global reactive state shared across components
const especialidadesList = ref(loadPersistedSpecialties())

export function useEspecialidades() {
  function syncWithCatalog(courses = [], docentes = []) {
    if (!Array.isArray(courses)) courses = []
    if (!Array.isArray(docentes)) docentes = []

    const currentList = Array.isArray(especialidadesList.value) ? especialidadesList.value : []
    const existing = new Set(currentList.map(e => (typeof e === 'string' ? e.toLowerCase() : '')))
    let updated = false

    // Merge names of existing courses as options
    courses.forEach(c => {
      if (c && typeof c.nombre === 'string') {
        const formatted = formatSpecialty(c.nombre)
        if (formatted && !existing.has(formatted.toLowerCase())) {
          existing.add(formatted.toLowerCase())
          currentList.push(formatted)
          updated = true
        }
      }
    })

    // Merge existing teacher specialties
    docentes.forEach(d => {
      if (d && typeof d.especialidad === 'string') {
        const formatted = formatSpecialty(d.especialidad)
        if (formatted && !existing.has(formatted.toLowerCase())) {
          existing.add(formatted.toLowerCase())
          currentList.push(formatted)
          updated = true
        }
      }
    })

    if (updated) {
      currentList.sort((a, b) => a.localeCompare(b, 'es', { sensitivity: 'base' }))
      especialidadesList.value = currentList
      saveSpecialties(especialidadesList.value)
    }
  }

  function addEspecialidad(nombre) {
    const formatted = formatSpecialty(nombre)
    if (!formatted) return ''

    const currentList = Array.isArray(especialidadesList.value) ? especialidadesList.value : []
    const exists = currentList.find(
      e => typeof e === 'string' && e.toLowerCase() === formatted.toLowerCase()
    )

    if (exists) {
      return exists
    }

    currentList.push(formatted)
    currentList.sort((a, b) => a.localeCompare(b, 'es', { sensitivity: 'base' }))
    especialidadesList.value = currentList
    saveSpecialties(especialidadesList.value)
    return formatted
  }

  function removeEspecialidad(nombre) {
    const formatted = formatSpecialty(nombre)
    if (!formatted) return
    const currentList = Array.isArray(especialidadesList.value) ? especialidadesList.value : []
    especialidadesList.value = currentList.filter(
      e => typeof e === 'string' && e.toLowerCase() !== formatted.toLowerCase()
    )
    saveSpecialties(especialidadesList.value)
  }

  return {
    especialidadesList,
    formatSpecialty,
    addEspecialidad,
    removeEspecialidad,
    syncWithCatalog
  }
}
