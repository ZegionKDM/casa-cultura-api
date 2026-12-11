import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { reactive } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import fs from 'node:fs'
import path from 'node:path'

const mockApiRequest = vi.fn()
const mockRouterPush = vi.fn()
const mockRouterReplace = vi.fn()
const mockLoadAllData = vi.fn().mockResolvedValue()
const mockRefreshModules = vi.fn().mockResolvedValue()
const mockFetchUnprovisionedUsers = vi.fn().mockResolvedValue({ alumnos: [] })

const realtimeSubscribers = []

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

vi.mock('../../../services/apiService', () => ({
  apiRequest: (...args) => mockApiRequest(...args),
  clearStoredSession: vi.fn(),
}))

vi.mock('../../../composables/useRealtimeSync.js', () => ({
  useRealtimeSync: () => ({
    isConnected: { value: true },
    lastEvent: { value: null },
    syncConnection: vi.fn(),
    subscribe: (handler, options) => {
      realtimeSubscribers.push({ handler, options })
      return () => {}
    },
  }),
}))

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
    loadTemplates: vi.fn().mockResolvedValue(),
    credencialTemplateUrl: { value: '' },
    diplomaTemplateUrl: { value: '' },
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
    push: mockRouterPush,
    replace: mockRouterReplace,
    currentRoute: { value: { query: {} } },
  }),
}))

import NotificationBell from '../../../components/common/NotificationBell.vue'
import SupervisorPortalView from '../views/SupervisorPortalView.vue'

describe('Supervisor -> Módulo de Notificaciones (Campanita + SSE)', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    realtimeSubscribers.length = 0
  })

  it('muestra únicamente Pagos y Alumnos sin usuario para Supervisor, excluyendo alertas de Docentes y Super Admin', async () => {
    mockApiRequest.mockResolvedValue([
      {
        id: 'inscripcion-pendiente-10',
        tipo: 'PAGO_INSCRIPCION_PENDIENTE',
        titulo: 'Pago pendiente de inscripción',
        detalle: 'El alumno Sofía Méndez adeuda $300.00 en Danza.',
        fecha: '2026-04-20',
        severidad: 'warning',
        ruta: '/supervisor?tab=pagos',
        liberable: true,
        metadata: { modulo: 'pagos' },
      },
      {
        id: 'alumno-sin-usuario-42',
        tipo: 'ALUMNO_SIN_USUARIO',
        titulo: 'Alumno sin cuenta de acceso',
        detalle: 'Camila Ortiz (ALU-2026-0042) aún no tiene usuario.',
        fecha: '2026-04-15',
        severidad: 'info',
        ruta: '/supervisor?tab=alumnos',
        liberable: true,
        metadata: { modulo: 'alumnos' },
      },
      // Defensivo: aunque llegaran alertas de Super Admin, el componente las filtra
      {
        id: 'docente-sin-usuario-9',
        tipo: 'DOCENTE_SIN_USUARIO',
        titulo: 'Docente sin cuenta de acceso',
        detalle: 'Maestro Prueba no tiene usuario.',
        severidad: 'info',
        ruta: '/admin/usuarios',
      },
      {
        id: 'mensual-monetizacion-2026-04',
        tipo: 'MENSUAL_MONETIZACION',
        titulo: 'Reporte mensual de monetización',
        detalle: 'Resumen financiero mensual.',
        severidad: 'info',
        ruta: '/admin/reportes',
      },
    ])

    const wrapper = mount(NotificationBell, {
      props: { role: 'SUPERVISOR' },
    })
    await flushPromises()

    expect(wrapper.find('[data-testid="notification-badge"]').text()).toBe('2')

    await wrapper.find('[data-testid="notification-bell-btn"]').trigger('click')
    await flushPromises()

    const items = wrapper.findAll('.notification-item')
    expect(items).toHaveLength(2)
    expect(wrapper.text()).toContain('Pago pendiente de inscripción')
    expect(wrapper.text()).toContain('Alumno sin cuenta de acceso')
    expect(wrapper.text()).not.toContain('Docente sin cuenta de acceso')
    expect(wrapper.text()).not.toContain('Reporte mensual de monetización')
  })

  it('muestra estado vacío claro "Sin notificaciones pendientes" cuando no hay alertas', async () => {
    mockApiRequest.mockResolvedValue([])

    const wrapper = mount(NotificationBell, {
      props: { role: 'SUPERVISOR' },
    })
    await flushPromises()

    expect(wrapper.find('[data-testid="notification-badge"]').exists()).toBe(false)

    await wrapper.find('[data-testid="notification-bell-btn"]').trigger('click')
    await flushPromises()

    const empty = wrapper.find('[data-testid="notifications-empty"]')
    expect(empty.exists()).toBe(true)
    expect(empty.text()).toContain('Sin notificaciones pendientes')
  })

  it('al hacer clic en una notificación navega al módulo propio del Supervisor (pagos/alumnos) y nunca a /admin/*', async () => {
    mockApiRequest.mockResolvedValue([
      {
        id: 'pago-retrasado-1',
        tipo: 'PAGO_RETRASADO',
        titulo: 'Pago retrasado / vencido',
        detalle: 'Adeudo vencido de $200.00.',
        severidad: 'danger',
        ruta: '/supervisor?tab=pagos',
        metadata: { modulo: 'pagos' },
      },
      {
        id: 'alumno-sin-usuario-2',
        tipo: 'ALUMNO_SIN_USUARIO',
        titulo: 'Alumno sin cuenta de acceso',
        detalle: 'Sin cuenta creada.',
        severidad: 'info',
        ruta: '/supervisor?tab=alumnos',
        metadata: { modulo: 'alumnos' },
      },
    ])

    const wrapper = mount(SupervisorPortalView, {
      global: {
        stubs: {
          Teleport: true,
          AiAssistantDrawer: true,
          AdminPagosView: { template: '<div data-testid="supervisor-pagos-view">Pagos Supervisor</div>' },
          AdminInscripcionesView: true,
          AdminTalleresView: true,
          AdminHorariosView: true,
          AdminUsuariosView: true,
          AdminConfiguracionView: true,
          SupervisorCredentialsTab: true,
          SupervisorDiplomasTab: true,
          DashboardLayout: {
            props: ['items', 'active'],
            emits: ['navigate'],
            template: `
              <div class="layout-stub" :data-active="active">
                <header><slot name="topbar-actions" /></header>
                <main><slot /></main>
              </div>
            `,
          },
        },
      },
    })
    await flushPromises()

    // Abrir campanita y hacer clic en alerta de Pagos
    await wrapper.find('[data-testid="notification-bell-btn"]').trigger('click')
    await flushPromises()

    const pagosBtn = wrapper.find('[data-notification-type="PAGO_RETRASADO"] .notif-link-btn')
    await pagosBtn.trigger('click')
    await flushPromises()

    expect(wrapper.find('.layout-stub').attributes('data-active')).toBe('pagos')
    expect(mockRouterPush).not.toHaveBeenCalled()

    // Abrir campanita y hacer clic en alerta de Alumno sin usuario
    await wrapper.find('[data-testid="notification-bell-btn"]').trigger('click')
    await flushPromises()

    const alumnosBtn = wrapper.find('[data-notification-type="ALUMNO_SIN_USUARIO"] .notif-link-btn')
    await alumnosBtn.trigger('click')
    await flushPromises()

    expect(wrapper.find('.layout-stub').attributes('data-active')).toBe('alumnos')
    expect(mockRouterPush).not.toHaveBeenCalled()
  })

  it('se sincroniza en tiempo real vía SSE al crear usuario o liquidar pago y actualiza el contador sin F5', async () => {
    mockApiRequest
      .mockResolvedValueOnce([
        {
          id: 'inscripcion-pendiente-10',
          tipo: 'PAGO_INSCRIPCION_PENDIENTE',
          titulo: 'Pago pendiente de inscripción',
          detalle: 'Adeudo $300.00',
          severidad: 'warning',
          ruta: '/supervisor?tab=pagos',
          metadata: { modulo: 'pagos' },
        },
        {
          id: 'alumno-sin-usuario-42',
          tipo: 'ALUMNO_SIN_USUARIO',
          titulo: 'Alumno sin cuenta de acceso',
          detalle: 'Camila Ortiz sin acceso',
          severidad: 'info',
          ruta: '/supervisor?tab=alumnos',
          metadata: { modulo: 'alumnos' },
        },
      ])
      // Después del evento SSE USUARIOS: desaparece la alerta del alumno sin usuario
      .mockResolvedValueOnce([
        {
          id: 'inscripcion-pendiente-10',
          tipo: 'PAGO_INSCRIPCION_PENDIENTE',
          titulo: 'Pago pendiente de inscripción',
          detalle: 'Adeudo $300.00',
          severidad: 'warning',
          ruta: '/supervisor?tab=pagos',
          metadata: { modulo: 'pagos' },
        },
      ])
      // Después del evento SSE PAGOS: ya no quedan notificaciones
      .mockResolvedValueOnce([])

    const wrapper = mount(NotificationBell, {
      props: { role: 'SUPERVISOR' },
    })
    await flushPromises()

    expect(wrapper.find('[data-testid="notification-badge"]').text()).toBe('2')

    const bellSub = realtimeSubscribers.find(
      (s) => Array.isArray(s.options?.modules) && s.options.modules.includes('PAGOS') && s.options.modules.includes('USUARIOS')
    )
    expect(bellSub).toBeTruthy()
    expect(bellSub.options.modules).toEqual(expect.arrayContaining(['PAGOS', 'ALUMNOS', 'INSCRIPCIONES', 'USUARIOS']))

    // Simular evento SSE cuando se crea la cuenta de usuario del alumno
    await bellSub.handler({ modules: ['USUARIOS'] })
    await flushPromises()
    expect(wrapper.find('[data-testid="notification-badge"]').text()).toBe('1')

    // Simular evento SSE cuando se liquida el pago
    await bellSub.handler({ modules: ['PAGOS'] })
    await flushPromises()
    expect(wrapper.find('[data-testid="notification-badge"]').exists()).toBe(false)
  })

  it('usa variables CSS de los 4 temas visuales y no contiene emojis Unicode ni backdrop-filter', () => {
    const bellSource = fs.readFileSync(
      path.resolve(process.cwd(), 'src/components/common/NotificationBell.vue'),
      'utf8'
    )
    expect(bellSource).toContain('var(--surface-bg')
    expect(bellSource).toContain('var(--surface-subtle')
    expect(bellSource).toContain('var(--border-color')
    expect(bellSource).toContain('var(--text-primary')
    expect(bellSource).toContain('var(--accent-primary')
    expect(bellSource).not.toContain('backdrop-filter')
    expect(bellSource).not.toContain('transition: all')
    expect(/[\u{1F300}-\u{1FAFF}]/u.test(bellSource)).toBe(false)
  })
})
