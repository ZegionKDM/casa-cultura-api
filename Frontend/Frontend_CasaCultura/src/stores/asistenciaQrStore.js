import { defineStore } from 'pinia'
import { ref, computed } from 'vue'

export const useAsistenciaQrStore = defineStore('asistenciaQr', () => {
  const scanHistory = ref([])
  const soundEnabled = ref(true)
  const isPaused = ref(false)
  const lastScannedRecord = ref(null)

  // Métricas rápidas de la sesión actual
  const totalScans = computed(() => scanHistory.value.length)
  const successScans = computed(() => scanHistory.value.filter(s => s.badgeStatus === 'success').length)
  const alreadyScans = computed(() => scanHistory.value.filter(s => s.badgeStatus === 'already').length)
  const errorScans = computed(() => scanHistory.value.filter(s => s.badgeStatus === 'error').length)

  function addScan(entry) {
    const record = {
      id: entry.id || Date.now() + Math.random(),
      alumno: entry.alumno || 'Estudiante',
      matricula: entry.matricula || 'N/A',
      grupo: entry.grupo || 'Sin grupo asignado',
      fotoUrl: entry.fotoUrl || '',
      hora: entry.hora || new Date().toLocaleTimeString('es-MX', { hour12: false }),
      fecha: entry.fecha || new Date().toLocaleDateString('es-MX'),
      badgeStatus: entry.badgeStatus || 'success', // 'success' | 'already' | 'error'
      badgeLabel: entry.badgeLabel || 'Asistencia registrada',
      detail: entry.detail || '',
      rawCode: entry.rawCode || ''
    }

    // Agregar al inicio para ver el más reciente arriba
    scanHistory.value.unshift(record)
    lastScannedRecord.value = record
    return record
  }

  function clearHistory() {
    scanHistory.value = []
    lastScannedRecord.value = null
  }

  function toggleSound() {
    soundEnabled.value = !soundEnabled.value
  }

  function togglePause() {
    isPaused.value = !isPaused.value
  }

  return {
    scanHistory,
    soundEnabled,
    isPaused,
    lastScannedRecord,
    totalScans,
    successScans,
    alreadyScans,
    errorScans,
    addScan,
    clearHistory,
    toggleSound,
    togglePause
  }
})
