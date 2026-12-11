import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import fs from 'node:fs'
import path from 'node:path'

// Mock asistenciaService
const mockRegistrarAsistenciaQr = vi.fn()
vi.mock('../../../services/asistenciaService.js', () => ({
  registrarAsistenciaQr: (...args) => mockRegistrarAsistenciaQr(...args)
}))

// Mock html5-qrcode (dynamically imported only in camera mode)
const mockStart = vi.fn()
const mockStop = vi.fn()
const mockClear = vi.fn()
const mockGetCameras = vi.fn()
let lastDecodeCallback = null
let lastInstance = null

class MockHtml5Qrcode {
  constructor(elementId) {
    this.elementId = elementId
    this.isScanning = false
    lastInstance = this
  }

  static getCameras() {
    return mockGetCameras()
  }

  async start(cameraIdOrConfig, config, onSuccess, onError) {
    lastDecodeCallback = onSuccess
    await mockStart(cameraIdOrConfig, config, onSuccess, onError)
    this.isScanning = true
  }

  async stop() {
    this.isScanning = false
    await mockStop()
  }

  async clear() {
    await mockClear()
  }
}

vi.mock('html5-qrcode', () => ({
  Html5Qrcode: MockHtml5Qrcode
}))

// Storage mock for Node 25+ / Vitest router tests
function createMemoryStorage() {
  const data = new Map()
  return {
    getItem: (k) => (data.has(k) ? data.get(k) : null),
    setItem: (k, v) => data.set(k, String(v)),
    removeItem: (k) => data.delete(k),
    clear: () => data.clear()
  }
}

function installStorageMocks() {
  const ls = createMemoryStorage()
  const ss = createMemoryStorage()
  Object.defineProperty(globalThis, 'localStorage', { value: ls, configurable: true, writable: true })
  Object.defineProperty(globalThis, 'sessionStorage', { value: ss, configurable: true, writable: true })
  if (typeof window !== 'undefined') {
    Object.defineProperty(window, 'localStorage', { value: ls, configurable: true, writable: true })
    Object.defineProperty(window, 'sessionStorage', { value: ss, configurable: true, writable: true })
  }
  return { ls, ss }
}

import AsistenciaQrView from '../views/AsistenciaQrView.vue'
import { useAsistenciaQrStore } from '../../../stores/asistenciaQrStore.js'

const mockPush = vi.fn()
vi.mock('vue-router', async () => {
  const actual = await vi.importActual('vue-router')
  return {
    ...actual,
    useRouter: () => ({ push: mockPush })
  }
})

describe('Separación de Escáner QR (Terminal Pública USB-HID vs Ruta Protegida USB + Cámara)', () => {
  let originalMediaDevices

  beforeEach(() => {
    installStorageMocks()
    setActivePinia(createPinia())
    vi.clearAllMocks()
    lastDecodeCallback = null
    lastInstance = null

    originalMediaDevices = navigator.mediaDevices
    Object.defineProperty(navigator, 'mediaDevices', {
      configurable: true,
      writable: true,
      value: {
        getUserMedia: vi.fn()
      }
    })

    mockGetCameras.mockResolvedValue([
      { id: 'cam-front', label: 'Front Camera' },
      { id: 'cam-rear', label: 'Back Camera (environment)' }
    ])
    mockStart.mockResolvedValue(undefined)
    mockStop.mockResolvedValue(undefined)
    mockClear.mockResolvedValue(undefined)
  })

  afterEach(() => {
    Object.defineProperty(navigator, 'mediaDevices', {
      configurable: true,
      writable: true,
      value: originalMediaDevices
    })
  })

  it('en modo público (allowCamera = false) oculta todo control de cámara y nunca inicializa html5-qrcode', () => {
    const wrapper = mount(AsistenciaQrView, {
      props: { allowCamera: false }
    })

    expect(wrapper.find('[data-testid="scanner-mode-switcher"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="mode-btn-camera"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="camera-reader-viewport"]').exists()).toBe(false)
    expect(mockGetCameras).not.toHaveBeenCalled()
    expect(mockStart).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('Lector Óptico USB-HID')

    wrapper.unmount()
  })

  it('en modo protegido (allowCamera = true) inicia por defecto en USB-HID y activa cámara trasera al cambiar de modo', async () => {
    const wrapper = mount(AsistenciaQrView, {
      props: { allowCamera: true }
    })

    expect(wrapper.find('[data-testid="scanner-mode-switcher"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="mode-btn-usb"]').classes()).toContain('is-active')
    expect(mockStart).not.toHaveBeenCalled()

    await wrapper.find('[data-testid="mode-btn-camera"]').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-testid="mode-btn-camera"]').classes()).toContain('is-active')
    expect(mockGetCameras).toHaveBeenCalledTimes(1)
    expect(mockStart).toHaveBeenCalledTimes(1)
    // Priorizó la cámara trasera por su etiqueta
    expect(mockStart.mock.calls[0][0]).toBe('cam-rear')
    // Muestra botón para cambiar de cámara porque hay >1 cámara disponible
    expect(wrapper.find('[data-testid="btn-switch-camera"]').exists()).toBe(true)

    wrapper.unmount()
  })

  it('procesa las lecturas QR de la cámara con el mismo flujo de normalización, API e historial de Pinia', async () => {
    mockRegistrarAsistenciaQr.mockResolvedValueOnce({
      alumno: 'Juan Alumno Pérez',
      matricula: 'ALU-2026-0001',
      grupo: 'Pintura Infantil',
      estado: 'ASISTENCIA',
      mensaje: 'Asistencia registrada correctamente'
    })

    const wrapper = mount(AsistenciaQrView, {
      props: { allowCamera: true }
    })

    await wrapper.find('[data-testid="mode-btn-camera"]').trigger('click')
    await flushPromises()

    expect(typeof lastDecodeCallback).toBe('function')
    lastDecodeCallback('  ALU-2026-0001  ')
    await flushPromises()

    expect(mockRegistrarAsistenciaQr).toHaveBeenCalledWith('ALU-2026-0001')

    const store = useAsistenciaQrStore()
    expect(store.totalScans).toBe(1)
    expect(store.scanHistory[0].alumno).toBe('Juan Alumno Pérez')
    expect(store.scanHistory[0].badgeStatus).toBe('success')

    wrapper.unmount()
  })

  it('permite alternar entre cámaras disponibles con el botón Cambiar Cámara', async () => {
    const wrapper = mount(AsistenciaQrView, {
      props: { allowCamera: true }
    })

    await wrapper.find('[data-testid="mode-btn-camera"]').trigger('click')
    await flushPromises()
    expect(mockStart.mock.calls[0][0]).toBe('cam-rear')

    await wrapper.find('[data-testid="btn-switch-camera"]').trigger('click')
    await flushPromises()

    expect(mockStop).toHaveBeenCalledTimes(1)
    expect(mockStart).toHaveBeenCalledTimes(2)
    expect(mockStart.mock.calls[1][0]).toBe('cam-front')

    wrapper.unmount()
  })

  it('muestra mensajes claros cuando se deniega permiso de cámara o no existe cámara', async () => {
    const permErr = new Error('Permission denied')
    permErr.name = 'NotAllowedError'
    mockStart.mockRejectedValueOnce(permErr)

    const wrapper = mount(AsistenciaQrView, {
      props: { allowCamera: true }
    })

    await wrapper.find('[data-testid="mode-btn-camera"]').trigger('click')
    await flushPromises()

    const errorBox = wrapper.find('[data-testid="camera-error-box"]')
    expect(errorBox.exists()).toBe(true)
    expect(errorBox.text()).toContain('Permiso de cámara denegado')

    const notFoundErr = new Error('Requested device not found')
    notFoundErr.name = 'NotFoundError'
    mockStart.mockRejectedValueOnce(notFoundErr)

    await wrapper.find('[data-testid="btn-retry-camera"]').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-testid="camera-error-box"]').text()).toContain('No se detectó ninguna cámara disponible')

    wrapper.unmount()
  })

  it('libera completamente la cámara y los tracks del MediaStream al volver a USB-HID, pausar o desmontar', async () => {
    const wrapper = mount(AsistenciaQrView, {
      props: { allowCamera: true },
      attachTo: document.body
    })

    await wrapper.find('[data-testid="mode-btn-camera"]').trigger('click')
    await flushPromises()

    // Simular un elemento <video> con un MediaStreamTrack activo dentro del contenedor
    const trackStopSpy = vi.fn()
    const viewportEl = wrapper.find('[data-testid="camera-reader-viewport"]').element
    const videoEl = document.createElement('video')
    Object.defineProperty(videoEl, 'srcObject', {
      configurable: true,
      writable: true,
      value: { getTracks: () => [{ stop: trackStopSpy }] }
    })
    viewportEl.appendChild(videoEl)

    // 1) Pausar el escaneo debe detener Html5Qrcode y los tracks del MediaStream
    await wrapper.find('.btn-pause').trigger('click')
    await flushPromises()
    expect(mockStop).toHaveBeenCalledTimes(1)
    expect(mockClear).toHaveBeenCalledTimes(1)
    expect(trackStopSpy).toHaveBeenCalledTimes(1)

    // Reanudar reactiva la cámara
    await wrapper.find('.btn-resume').trigger('click')
    await flushPromises()
    expect(mockStart).toHaveBeenCalledTimes(2)

    // 2) Volver a modo USB-HID detiene la cámara nuevamente
    await wrapper.find('[data-testid="mode-btn-usb"]').trigger('click')
    await flushPromises()
    expect(mockStop).toHaveBeenCalledTimes(2)
    expect(mockClear).toHaveBeenCalledTimes(2)

    // 3) Activar cámara y desmontar vista libera la cámara al salir
    await wrapper.find('[data-testid="mode-btn-camera"]').trigger('click')
    await flushPromises()
    expect(lastInstance.isScanning).toBe(true)

    wrapper.unmount()
    await flushPromises()
    expect(mockStop).toHaveBeenCalledTimes(3)
  })
})

describe('Guards de Vue Router y enlaces de navegación para rutas QR', () => {
  function makeMockJwt(role, offsetSeconds = 3600) {
    const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))
    const payload = btoa(JSON.stringify({
      sub: 'tester',
      role,
      exp: Math.floor(Date.now() / 1000) + offsetSeconds
    }))
    return `${header}.${payload}.sig`
  }

  beforeEach(() => {
    installStorageMocks()
    vi.resetModules()
  })

  it('protege /asistencia/escaner-qr-respaldo solo para SUPER_ADMIN y SUPERVISOR y mantiene /asistencia/escaner-qr sin cámara', async () => {
    const { default: router } = await import('../../../router/index.js')

    // Verificar props configuradas en las rutas
    const publicRoute = router.getRoutes().find((r) => r.path === '/asistencia/escaner-qr')
    const protectedRoute = router.getRoutes().find((r) => r.path === '/asistencia/escaner-qr-respaldo')
    expect(publicRoute?.props?.default).toEqual({ allowCamera: false })
    expect(protectedRoute?.props?.default).toEqual({ allowCamera: true })

    // 1. Usuario sin autenticar: puede entrar a /asistencia/escaner-qr pero NO a /asistencia/escaner-qr-respaldo
    await router.push('/asistencia/escaner-qr')
    expect(router.currentRoute.value.path).toBe('/asistencia/escaner-qr')

    await router.push('/asistencia/escaner-qr-respaldo')
    expect(router.currentRoute.value.path).toBe('/login')

    // 2. ALUMNO -> bloqueado y redirigido a /login
    localStorage.setItem('casa-cultura-token', makeMockJwt('ALUMNO'))
    localStorage.setItem('casa-cultura-user', JSON.stringify({ rol: 'ALUMNO' }))
    await router.push('/asistencia/escaner-qr-respaldo')
    expect(router.currentRoute.value.path).toBe('/login')

    // 3. DOCENTE -> bloqueado y redirigido a /login
    localStorage.setItem('casa-cultura-token', makeMockJwt('DOCENTE'))
    localStorage.setItem('casa-cultura-user', JSON.stringify({ rol: 'DOCENTE' }))
    await router.push('/asistencia/escaner-qr-respaldo')
    expect(router.currentRoute.value.path).toBe('/login')

    // 4. SUPERVISOR -> permitido
    localStorage.setItem('casa-cultura-token', makeMockJwt('SUPERVISOR'))
    localStorage.setItem('casa-cultura-user', JSON.stringify({ rol: 'SUPERVISOR' }))
    await router.push('/asistencia/escaner-qr-respaldo')
    expect(router.currentRoute.value.path).toBe('/asistencia/escaner-qr-respaldo')

    // 5. SUPER_ADMIN -> permitido
    localStorage.setItem('casa-cultura-token', makeMockJwt('SUPER_ADMIN'))
    localStorage.setItem('casa-cultura-user', JSON.stringify({ rol: 'SUPER_ADMIN' }))
    await router.push('/admin/dashboard')
    await router.push('/asistencia/escaner-qr-respaldo')
    expect(router.currentRoute.value.path).toBe('/asistencia/escaner-qr-respaldo')
  })

  it('mantiene LoginView en /asistencia/escaner-qr y conecta Super Admin y Supervisor a /asistencia/escaner-qr-respaldo', () => {
    const srcRoot = path.resolve(__dirname, '../../..')
    const loginCode = fs.readFileSync(path.join(srcRoot, 'features/auth/views/LoginView.vue'), 'utf8')
    const adminDashCode = fs.readFileSync(path.join(srcRoot, 'features/dashboard/views/AdminDashboardView.vue'), 'utf8')
    const adminAsistCode = fs.readFileSync(path.join(srcRoot, 'features/asistencias/views/AdminAsistenciasView.vue'), 'utf8')
    const supervisorCode = fs.readFileSync(path.join(srcRoot, 'features/supervisor/views/SupervisorPortalView.vue'), 'utf8')

    expect(loginCode).toContain("'/asistencia/escaner-qr'")
    expect(loginCode).not.toContain('/asistencia/escaner-qr-respaldo')

    expect(adminDashCode).toContain("'/asistencia/escaner-qr-respaldo'")
    expect(adminAsistCode).toContain("'/asistencia/escaner-qr-respaldo'")
    expect(supervisorCode).toContain("'/asistencia/escaner-qr-respaldo'")
    expect(supervisorCode).not.toContain("'/asistencia/escaner-qr'")
  })
})
