import { describe, it, expect, beforeEach, afterEach } from 'vitest'
import { useTheme, getStoredTheme, getThemeStorageKey, getCurrentUserIdentifier } from '../useTheme.js'
import { getAutoCicloActivo } from '../../utils/academicCycle.js'

describe('useTheme - Aislamiento de personalización por usuario', () => {
  const store = new Map()
  const localStorageMock = {
    getItem: (k) => store.get(k) ?? null,
    setItem: (k, v) => store.set(k, String(v)),
    removeItem: (k) => store.delete(k),
    clear: () => store.clear()
  }

  beforeEach(() => {
    store.clear()
    if (typeof window !== 'undefined') {
      Object.defineProperty(window, 'localStorage', { value: localStorageMock, writable: true, configurable: true })
      document.documentElement.removeAttribute('data-theme')
    }
  })

  afterEach(() => {
    store.clear()
    if (typeof document !== 'undefined') {
      document.documentElement.removeAttribute('data-theme')
    }
  })

  it('guarda el tema de forma independiente para el usuario A y usuario B', () => {
    const { applyTheme, initTheme } = useTheme()

    // 1. Usuario A ("admin_general") selecciona Modo Oscuro
    localStorageMock.setItem('casa-cultura-user', JSON.stringify({ nombreUsuario: 'admin_general' }))
    applyTheme('dark')

    expect(localStorageMock.getItem('casa-cultura-theme_admin_general')).toBe('dark')
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')

    // 2. Usuario B ("supervisor_juan") inicia sesión y selecciona Modo Salmón
    localStorageMock.setItem('casa-cultura-user', JSON.stringify({ nombreUsuario: 'supervisor_juan' }))
    applyTheme('salmon')

    expect(localStorageMock.getItem('casa-cultura-theme_supervisor_juan')).toBe('salmon')
    expect(document.documentElement.getAttribute('data-theme')).toBe('salmon')

    // 3. Verificar que la personalización del Usuario A no fue sobreescrita
    expect(localStorageMock.getItem('casa-cultura-theme_admin_general')).toBe('dark')

    // 4. Regresa Usuario A y se inicializa su tema
    localStorageMock.setItem('casa-cultura-user', JSON.stringify({ nombreUsuario: 'admin_general' }))
    initTheme('admin_general')
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')

    // 5. Regresa Usuario B y se inicializa su tema
    localStorageMock.setItem('casa-cultura-user', JSON.stringify({ nombreUsuario: 'supervisor_juan' }))
    initTheme('supervisor_juan')
    expect(document.documentElement.getAttribute('data-theme')).toBe('salmon')
  })
})

describe('getAutoCicloActivo - Cálculo automático de ciclo escolar', () => {
  it('calcula correctamente semestre A para fechas entre Enero y Junio', () => {
    const enero = new Date(2026, 0, 15) // Enero 2026
    const marzo = new Date(2026, 2, 21) // Marzo 2026
    const junio = new Date(2026, 5, 30) // Junio 2026

    expect(getAutoCicloActivo(enero)).toBe('2026-A')
    expect(getAutoCicloActivo(marzo)).toBe('2026-A')
    expect(getAutoCicloActivo(junio)).toBe('2026-A')
  })

  it('calcula correctamente semestre B para fechas entre Julio y Diciembre', () => {
    const julio = new Date(2026, 6, 1) // Julio 2026
    const octubre = new Date(2026, 9, 12) // Octubre 2026
    const diciembre = new Date(2026, 11, 25) // Diciembre 2026

    expect(getAutoCicloActivo(julio)).toBe('2026-B')
    expect(getAutoCicloActivo(octubre)).toBe('2026-B')
    expect(getAutoCicloActivo(diciembre)).toBe('2026-B')
  })

  it('calcula correctamente para cualquier año futuro', () => {
    const futuroA = new Date(2027, 2, 10)
    const futuroB = new Date(2027, 8, 15)

    expect(getAutoCicloActivo(futuroA)).toBe('2027-A')
    expect(getAutoCicloActivo(futuroB)).toBe('2027-B')
  })
})
