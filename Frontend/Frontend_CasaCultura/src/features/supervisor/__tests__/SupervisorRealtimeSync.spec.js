import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { reactive } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import {
  canUseRealtimeSync,
  createRealtimeSyncClient,
  getStoredUserRole,
} from '../../../services/realtimeSyncService.js'

const mockLoadAllData = vi.fn().mockResolvedValue()
const mockRefreshModules = vi.fn().mockResolvedValue()
const mockLoadTemplates = vi.fn().mockResolvedValue()
const mockFetchUnprovisionedUsers = vi.fn().mockResolvedValue({ alumnos: [] })

const mockAdminData = reactive({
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
  roles: [],
})

vi.mock('../../admin/composables/useAdminData.js', () => ({
  useAdminData: () => ({
    data: mockAdminData,
    toast: reactive({ show: false, message: '', type: 'success' }),
    showToast: vi.fn(),
    loadAllData: (...args) => mockLoadAllData(...args),
    refreshModules: (...args) => mockRefreshModules(...args),
    exportToCsv: vi.fn(),
  }),
}))

vi.mock('../composables/useDocumentTemplates.js', () => ({
  useDocumentTemplates: () => ({
    loadTemplates: (...args) => mockLoadTemplates(...args),
    credencialTemplateUrl: { value: '' },
    diplomaTemplateUrl: { value: '' },
  }),
}))

let capturedSubHandler = null
let capturedSubOptions = null
const mockSyncConnection = vi.fn()

vi.mock('../../../composables/useRealtimeSync.js', () => ({
  useRealtimeSync: () => ({
    isConnected: { value: true },
    lastEvent: { value: null },
    syncConnection: (...args) => mockSyncConnection(...args),
    subscribe: (handler, options) => {
      capturedSubHandler = handler
      capturedSubOptions = options
      return () => {}
    },
  }),
}))

vi.mock('../../../services/supervisorService', () => ({
  createStudent: vi.fn(),
  updateStudent: vi.fn(),
  deactivateStudent: vi.fn(),
  activateStudent: vi.fn(),
  deleteStudent: vi.fn(),
  generateStudentCredential: vi.fn(),
  enrollStudent: vi.fn(),
  generateStudentUser: vi.fn(),
  getSupervisorData: vi.fn(),
}))

vi.mock('../../../services/superAdminService.js', () => ({
  fetchUnprovisionedUsers: (...args) => mockFetchUnprovisionedUsers(...args),
  notifyAllAutomaticPayments: vi.fn(),
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({
    push: vi.fn(),
    replace: vi.fn(),
  }),
}))

import SupervisorPortalView from '../views/SupervisorPortalView.vue'

function createFakeJwt(payloadObj) {
  const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '')
  const body = btoa(JSON.stringify(payloadObj))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '')
  return `${header}.${body}.signature`
}

function createMemoryStorage() {
  const store = new Map()
  return {
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => store.set(k, String(v)),
    removeItem: (k) => store.delete(k),
    clear: () => store.clear(),
  }
}

describe('Supervisor -> Sincronización en tiempo real (SSE)', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    capturedSubHandler = null
    capturedSubOptions = null
    document.body.innerHTML = ''

    Object.defineProperty(window, 'localStorage', {
      value: createMemoryStorage(),
      configurable: true,
    })
    Object.defineProperty(window, 'sessionStorage', {
      value: createMemoryStorage(),
      configurable: true,
    })

    mockAdminData.alumnos = [
      {
        id: 1,
        personaId: 101,
        nombre: 'Sofía',
        apellidoPaterno: 'Méndez',
        apellidoMaterno: 'Ruiz',
        matricula: 'ALU-2026-0001',
        estado: 'ACTIVO',
      },
    ]
    mockAdminData.cursos = [{ id: 10, nombre: 'Danza Folklórica' }]
    mockAdminData.pagos = [{ id: 20, inscripcionId: 1, monto: 200, estado: 'PAGADO' }]
    mockAdminData.usuarios = []
  })

  afterEach(() => {
    document.body.innerHTML = ''
  })

  it('reconoce al rol SUPERVISOR desde JWT o rol objeto { nombre: "SUPERVISOR" } y reconecta si cambia el token', async () => {
    const expFuture = Math.floor(Date.now() / 1000) + 3600
    const supToken = createFakeJwt({ sub: 'supervisor1', role: 'ROLE_SUPERVISOR', exp: expFuture })

    window.sessionStorage.setItem('casa-cultura-token', supToken)
    window.sessionStorage.setItem('casa-cultura-user', JSON.stringify({ rol: { nombre: 'SUPERVISOR' } }))

    expect(getStoredUserRole()).toBe('SUPERVISOR')
    expect(canUseRealtimeSync()).toBe(true)

    let currentToken = supToken
    const fetchMock = vi.fn().mockImplementation(async () => ({
      ok: true,
      status: 200,
      body: {
        getReader: () => ({ read: () => new Promise(() => {}) }),
      },
    }))

    const client = createRealtimeSyncClient({
      fetchImpl: fetchMock,
      getToken: () => currentToken,
      canConnect: () => true,
      streamUrl: '/api/v1/events/stream',
    })

    client.sync()
    await flushPromises()
    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(fetchMock.mock.calls[0][1].headers.Authorization).toBe(`Bearer ${supToken}`)

    // Al refrescarse el token, sync() debe reconectar automáticamente con el nuevo Bearer token
    const refreshedToken = createFakeJwt({ sub: 'supervisor1', role: 'ROLE_SUPERVISOR', exp: expFuture + 7200 })
    currentToken = refreshedToken
    client.sync()
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(fetchMock.mock.calls[1][1].headers.Authorization).toBe(`Bearer ${refreshedToken}`)

    client.stop()
  })

  it('SupervisorPortalView activa SSE al montar y refleja automáticamente cambios de Super Admin sin F5', async () => {
    mockRefreshModules.mockImplementation(async (modules) => {
      if (modules.includes('ALUMNOS')) {
        mockAdminData.alumnos = [
          ...mockAdminData.alumnos,
          {
            id: 2,
            personaId: 102,
            nombre: 'Mateo',
            apellidoPaterno: 'Nuevo',
            apellidoMaterno: 'SSE',
            matricula: 'ALU-2026-0002',
            estado: 'ACTIVO',
          },
        ]
      }
      if (modules.includes('TALLERES')) {
        mockAdminData.cursos = [
          ...mockAdminData.cursos,
          { id: 11, nombre: 'Pintura al Óleo SSE' },
        ]
      }
      if (modules.includes('PAGOS')) {
        mockAdminData.pagos = [
          ...mockAdminData.pagos,
          { id: 21, inscripcionId: 2, monto: 300, estado: 'PENDIENTE' },
        ]
      }
    })

    const wrapper = mount(SupervisorPortalView, {
      global: {
        stubs: {
          Teleport: true,
          AiAssistantDrawer: true,
          CameraCaptureModal: true,
          AlumnoImportModal: true,
          StudentCredentialModal: true,
          StudentUserModal: true,
          SupervisorCredentialsTab: true,
          SupervisorDiplomasTab: true,
          AdminInscripcionesView: true,
          AdminTalleresView: true,
          AdminHorariosView: true,
          AdminPagosView: true,
          AdminUsuariosView: true,
          AdminConfiguracionView: true,
        },
      },
    })

    await flushPromises()

    // 1. Verifica conexión explícita SSE y suscripción con protección de modales abiertos
    expect(mockSyncConnection).toHaveBeenCalledTimes(1)
    expect(capturedSubHandler).toBeTypeOf('function')
    expect(capturedSubOptions.deferWhenModalOpen).toBe(true)
    expect(capturedSubOptions.modules).toEqual(
      expect.arrayContaining([
        'ALUMNOS',
        'DOCENTES',
        'TALLERES',
        'GRUPOS',
        'HORARIOS',
        'CATEGORIAS',
        'INSCRIPCIONES',
        'PAGOS',
        'ASISTENCIAS',
        'USUARIOS',
        'PLANTILLAS',
        'BITACORA',
      ])
    )

    // Navegar a la vista de Alumnos
    wrapper.vm.activeView = 'alumnos'
    await flushPromises()
    expect(wrapper.text()).not.toContain('Mateo Nuevo')

    // 2. Super Admin crea un alumno -> SSE dispara refresco y aparece automáticamente sin F5
    capturedSubHandler({ modules: ['ALUMNOS', 'BITACORA'] })
    await flushPromises()

    expect(mockRefreshModules).toHaveBeenCalledWith(['ALUMNOS'], { silent: true })
    expect(mockFetchUnprovisionedUsers).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).toContain('Mateo Nuevo')

    // 3. Super Admin crea taller y registra pago -> Supervisor refresca módulos correspondientes
    capturedSubHandler({ modules: ['TALLERES', 'PAGOS'] })
    await flushPromises()

    expect(mockRefreshModules).toHaveBeenCalledWith(['TALLERES', 'PAGOS'], { silent: true })
    expect(mockAdminData.cursos.some((c) => c.nombre === 'Pintura al Óleo SSE')).toBe(true)
    expect(mockAdminData.pagos).toHaveLength(2)

    // 4. Super Admin modifica/restablece plantilla -> Supervisor recarga plantillas
    capturedSubHandler({ modules: ['PLANTILLAS'] })
    await flushPromises()
    expect(mockLoadTemplates).toHaveBeenCalledWith(true)

    wrapper.unmount()
  })

  it('no cierra el formulario ni borra lo que escribe el Supervisor si llega un evento SSE con un modal abierto', async () => {
    vi.useFakeTimers()
    let modalOpen = true
    let onModalClosedCb = null

    const client = createRealtimeSyncClient({
      fetchImpl: vi.fn().mockReturnValue(new Promise(() => {})),
      getToken: () => 'jwt-supervisor',
      canConnect: () => true,
      hasModalOpen: () => modalOpen,
      waitModalClosed: (cb) => {
        onModalClosedCb = cb
        return () => {
          onModalClosedCb = null
        }
      },
    })

    const refreshSpy = vi.fn()
    client.subscribe(refreshSpy, {
      modules: ['ALUMNOS', 'TALLERES', 'PAGOS'],
      debounceMs: 300,
      deferWhenModalOpen: true,
    })

    // Simular evento SSE mientras Supervisor escribe en el modal de Nuevo Alumno
    client.dispatchEvent({ modulo: 'ALUMNOS', accion: 'CREATED', actor: 'superadmin' })
    await vi.advanceTimersByTimeAsync(500)

    // El refresco quedó diferido para no interrumpir el modal
    expect(refreshSpy).not.toHaveBeenCalled()

    // Al cerrar el modal, el refresco pendiente se ejecuta inmediatamente
    modalOpen = false
    onModalClosedCb?.()
    expect(refreshSpy).toHaveBeenCalledTimes(1)
    expect(refreshSpy.mock.calls[0][0].modules).toEqual(['ALUMNOS'])

    client.stop()
    vi.useRealTimers()
  })
})
