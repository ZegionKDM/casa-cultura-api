import { reactive, ref } from 'vue'
import { getSuperAdminData, getSuperAdminModules } from '../../../services/superAdminService.js'
import { useToast } from '../../../composables/useToast.js'

const SSE_MODULE_TO_DATA_KEYS = {
  ALUMNOS: ['alumnos'],
  DOCENTES: ['docentes', 'asignacionesDocentes'],
  TALLERES: ['cursos', 'ofertas', 'grupos'],
  GRUPOS: ['grupos', 'asignacionesDocentes', 'horarios'],
  HORARIOS: ['horarios'],
  CATEGORIAS: ['categorias'],
  INSCRIPCIONES: ['inscripciones', 'grupos', 'pagos'],
  PAGOS: ['pagos'],
  ASISTENCIAS: ['asistencias'],
  USUARIOS: ['usuarios', 'roles']
}

// Centralized reactive state shared across admin & supervisor features
const data = reactive({
  alumnos: [],
  docentes: [],
  cursos: [],
  ofertas: [],
  grupos: [],
  categorias: [],
  horarios: [],
  asignacionesDocentes: [],
  inscripciones: [],
  pagos: [],
  asistencias: [],
  usuarios: [],
  roles: []
})

const isLoading = ref(false)
const isSyncing = ref(false)
const hasLoaded = ref(false)
let inFlightPromise = null
let queuedSilentRefresh = false
const queuedModuleKeys = new Set()
const { toast, showToast } = useToast()

function applyDataPatch(patch) {
  if (!patch || typeof patch !== 'object') return
  for (const [key, value] of Object.entries(patch)) {
    if (value !== null && value !== undefined && Object.prototype.hasOwnProperty.call(data, key)) {
      data[key] = value
    }
  }
}

function resolveDataKeysForModules(modules = []) {
  const keys = new Set()
  for (const mod of modules || []) {
    const normalized = String(mod || '').toUpperCase()
    const mapped = SSE_MODULE_TO_DATA_KEYS[normalized]
    if (Array.isArray(mapped)) {
      mapped.forEach((k) => keys.add(k))
    }
  }
  return [...keys]
}

export function useAdminData() {

  async function loadAllData(force = false, options = {}) {
    const silent = Boolean(options?.silent)

    if (inFlightPromise) {
      if (force || silent) {
        queuedSilentRefresh = true
      }
      return inFlightPromise
    }
    if (hasLoaded.value && !force) return

    if (silent) {
      isSyncing.value = true
    } else {
      isLoading.value = true
    }

    inFlightPromise = (async () => {
      try {
        const res = await getSuperAdminData()
        applyDataPatch(res)
        hasLoaded.value = true
      } catch (err) {
        console.warn('Advertencia al sincronizar datos globales:', err)
        if (force && !silent) {
          showToast(err.message || 'Error cargando información', 'error')
        }
      } finally {
        inFlightPromise = null
        if (silent) {
          isSyncing.value = false
        } else {
          isLoading.value = false
        }
      }

      if (queuedSilentRefresh) {
        queuedSilentRefresh = false
        queuedModuleKeys.clear()
        await loadAllData(true, { silent: true })
      } else if (queuedModuleKeys.size > 0) {
        const nextKeys = [...queuedModuleKeys]
        queuedModuleKeys.clear()
        await refreshDataKeys(nextKeys)
      }
    })()

    return inFlightPromise
  }

  async function refreshDataKeys(keys = []) {
    const uniqueKeys = [...new Set((keys || []).filter(Boolean))]
    if (uniqueKeys.length === 0) return

    if (!hasLoaded.value) {
      return loadAllData(true, { silent: true })
    }

    if (inFlightPromise) {
      uniqueKeys.forEach((k) => queuedModuleKeys.add(k))
      return inFlightPromise
    }

    isSyncing.value = true
    inFlightPromise = (async () => {
      try {
        const patch = await getSuperAdminModules(uniqueKeys)
        applyDataPatch(patch)
      } catch (err) {
        console.warn('Advertencia al sincronizar módulos en tiempo real:', err)
      } finally {
        inFlightPromise = null
        isSyncing.value = false
      }

      if (queuedSilentRefresh) {
        queuedSilentRefresh = false
        queuedModuleKeys.clear()
        await loadAllData(true, { silent: true })
      } else if (queuedModuleKeys.size > 0) {
        const nextKeys = [...queuedModuleKeys]
        queuedModuleKeys.clear()
        await refreshDataKeys(nextKeys)
      }
    })()

    return inFlightPromise
  }

  async function refreshModules(modules = [], options = {}) {
    const keys = resolveDataKeysForModules(modules)
    if (keys.length === 0) {
      if (options?.fallbackFull) {
        return loadAllData(true, { silent: true })
      }
      return
    }
    return refreshDataKeys(keys)
  }

  function exportToCsv(filename, rows) {
    if (!rows || rows.length === 0) {
      showToast('No hay datos disponibles para exportar', 'error')
      return
    }

    const keys = Object.keys(rows[0]).filter(k => k !== 'raw')
    const csvContent = [
      keys.join(','),
      ...rows.map(row => keys.map(k => `"${String(row[k] || '').replace(/"/g, '""')}"`).join(','))
    ].join('\n')

    const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.setAttribute('href', url)
    link.setAttribute('download', `${filename}_${new Date().toISOString().slice(0, 10)}.csv`)
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    showToast('Archivo CSV exportado exitosamente.')
  }

  return {
    data,
    isLoading,
    isSyncing,
    hasLoaded,
    toast,
    showToast,
    loadAllData,
    refreshModules,
    exportToCsv
  }
}
