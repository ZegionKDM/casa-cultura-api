import { describe, it, expect, beforeEach } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'
import { useAsistenciaQrStore } from '../../../stores/asistenciaQrStore'

describe('useAsistenciaQrStore', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
  })

  it('inicializa con valores por defecto', () => {
    const store = useAsistenciaQrStore()
    expect(store.scanHistory).toEqual([])
    expect(store.soundEnabled).toBe(true)
    expect(store.isPaused).toBe(false)
    expect(store.totalScans).toBe(0)
    expect(store.successScans).toBe(0)
  })

  it('agrega registros y computa métricas correctamente', () => {
    const store = useAsistenciaQrStore()

    store.addScan({
      alumno: 'Juan Pérez',
      matricula: 'ALU-1001',
      grupo: 'Danza Folklórica',
      badgeStatus: 'success',
      badgeLabel: 'Asistencia registrada'
    })

    store.addScan({
      alumno: 'María López',
      matricula: 'ALU-1002',
      grupo: 'Piano Inicial',
      badgeStatus: 'already',
      badgeLabel: 'Ya registrado hoy'
    })

    store.addScan({
      alumno: 'Desconocido',
      matricula: 'N/A',
      grupo: 'Desconocido',
      badgeStatus: 'error',
      badgeLabel: 'QR inválido / No encontrado'
    })

    expect(store.totalScans).toBe(3)
    expect(store.successScans).toBe(1)
    expect(store.alreadyScans).toBe(1)
    expect(store.errorScans).toBe(1)
    expect(store.scanHistory[0].alumno).toBe('Desconocido') // unshift
  })

  it('permite alternar sonido y pausa', () => {
    const store = useAsistenciaQrStore()
    expect(store.soundEnabled).toBe(true)
    store.toggleSound()
    expect(store.soundEnabled).toBe(false)

    expect(store.isPaused).toBe(false)
    store.togglePause()
    expect(store.isPaused).toBe(true)
  })

  it('limpia el historial correctamente', () => {
    const store = useAsistenciaQrStore()
    store.addScan({ alumno: 'Test', badgeStatus: 'success' })
    expect(store.totalScans).toBe(1)

    store.clearHistory()
    expect(store.totalScans).toBe(0)
    expect(store.lastScannedRecord).toBeNull()
  })
})
