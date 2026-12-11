import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createRouter, createMemoryHistory } from 'vue-router'
import AdminDashboardView from '../views/AdminDashboardView.vue'
import SupervisorPortalView from '../../supervisor/views/SupervisorPortalView.vue'
import * as superAdminService from '../../../services/superAdminService.js'
import { useAdminData } from '../../admin/composables/useAdminData.js'

const mockDataset = {
  alumnos: [
    { id: 1, nombre: 'Ana', apellidoPaterno: 'López', matricula: 'ALU-2026-0001', telefono: '9531002000', estado: 'ACTIVO', qrCredential: 'QR-001' },
    { id: 2, nombre: 'Carlos', apellidoPaterno: 'Pérez', matricula: 'ALU-2026-0002', correo: 'carlos@test.mx', estado: 'ACTIVO', qrCredential: 'QR-002' }
  ],
  docentes: [
    { id: 10, nombre: 'Sofía', apellidoPaterno: 'Méndez', especialidad: 'Pintura', telefono: '9531112222', estado: 'ACTIVO' }
  ],
  cursos: [
    { id: 100, nombre: 'Danza Folklórica' },
    { id: 101, nombre: 'Pintura al Óleo' }
  ],
  ofertas: [
    { id: 200, cursoId: 100 },
    { id: 201, cursoId: 101 }
  ],
  grupos: [
    { id: 300, ofertaId: 200, nombreGrupo: 'Grupo A' },
    { id: 301, ofertaId: 201, nombreGrupo: 'Grupo B' }
  ],
  categorias: [{ id: 1, nombre: 'Artes Escénicas' }],
  horarios: [],
  asignacionesDocentes: [],
  inscripciones: [
    { id: 400, alumnoId: 1, grupoId: 300, fechaInscripcion: '2026-02-10', estado: 'ACTIVA' }
  ],
  pagos: [
    { id: 500, inscripcionId: 400, monto: 500, tipoPago: 'INSCRIPCION', fechaPago: '2026-02-11', estado: 'PAGADO' },
    { id: 501, inscripcionId: 400, monto: 400, tipoPago: 'MENSUALIDAD', fechaVencimiento: '2026-03-11', estado: 'PENDIENTE' }
  ],
  asistencias: [
    { id: 600, inscripcionId: 400, alumnoId: 1, grupoId: 300, fecha: '2026-02-15', estado: 'PRESENTE' }
  ],
  usuarios: [
    { id: 700, nombreUsuario: 'admin', rol: { nombre: 'SUPER_ADMIN' }, correo: 'admin@cc.mx', activo: true }
  ],
  roles: [
    { id: 1, nombre: 'SUPER_ADMIN', descripcion: 'Control total' },
    { id: 2, nombre: 'SUPERVISOR', descripcion: 'Operación diaria' }
  ]
}

vi.mock('../../../services/superAdminService.js', () => ({
  getSuperAdminData: vi.fn(),
  fetchUnprovisionedUsers: vi.fn(),
  notifyAllAutomaticPayments: vi.fn().mockResolvedValue({ totalNotificacionesEnviadas: 0 })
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
  getSupervisorData: vi.fn().mockResolvedValue({ alumnos: [] })
}))

function createMemoryStorage() {
  const store = new Map()
  return {
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => store.set(k, String(v)),
    removeItem: (k) => store.delete(k),
    clear: () => store.clear()
  }
}

function makeTestRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: { template: '<div />' } },
      { path: '/admin/dashboard', component: { template: '<div />' } },
      { path: '/admin/:module', component: { template: '<div />' } },
      { path: '/supervisor', component: { template: '<div />' } },
      { path: '/asistencia/escaner-qr-respaldo', component: { template: '<div />' } }
    ]
  })
}

describe('Dashboard Quick Access Tabs (Super Admin y Supervisor)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    const { hasLoaded } = useAdminData()
    hasLoaded.value = false

    superAdminService.getSuperAdminData.mockResolvedValue(JSON.parse(JSON.stringify(mockDataset)))
    superAdminService.fetchUnprovisionedUsers.mockResolvedValue({
      alumnos: [
        { id: 2, nombre: 'Carlos', apellidoPaterno: 'Pérez', matricula: 'ALU-2026-0002', correo: 'carlos@test.mx' }
      ]
    })

    const localStore = createMemoryStorage()
    const sessionStore = createMemoryStorage()
    Object.defineProperty(globalThis, 'localStorage', { value: localStore, writable: true, configurable: true })
    Object.defineProperty(globalThis, 'sessionStorage', { value: sessionStore, writable: true, configurable: true })
    if (typeof window !== 'undefined') {
      Object.defineProperty(window, 'localStorage', { value: localStore, writable: true, configurable: true })
      Object.defineProperty(window, 'sessionStorage', { value: sessionStore, writable: true, configurable: true })
    }
  })

  it('AdminDashboardView renderiza las 13 pestañas (sin Configuración ni Bitácora), mantiene el botón QR visible y navega al módulo completo sin peticiones extra', async () => {
    const router = makeTestRouter()
    await router.push('/admin/dashboard')
    await router.isReady()

    const wrapper = mount(AdminDashboardView, {
      global: { plugins: [router] }
    })
    await flushPromises()

    const tabs = wrapper.findAll('[role="tab"]')
    const tabLabels = tabs.map((t) => t.find('.dashboard-tab-label').text().trim())

    expect(tabLabels).toEqual([
      'Resumen',
      'Usuarios',
      'Roles',
      'Alumnos',
      'Docentes',
      'Talleres',
      'Horarios',
      'Inscripciones',
      'Asistencias',
      'Pagos',
      'Credenciales QR',
      'Emisión de Diplomas',
      'Monetización y Reportes'
    ])
    expect(tabLabels).not.toContain('Configuración')
    expect(tabLabels).not.toContain('Bitácora')

    // Botón QR siempre visible en Resumen
    expect(wrapper.find('.quick-qr-action-btn').exists()).toBe(true)

    // Cambiar a pestaña Alumnos -> muestra vista previa real sin peticiones adicionales
    const alumnosTab = wrapper.find('[data-tab-id="alumnos"]')
    await alumnosTab.trigger('click')
    expect(wrapper.text()).toContain('Ana López')
    expect(wrapper.text()).toContain('ALU-2026-0001')
    expect(wrapper.find('.quick-qr-action-btn').exists()).toBe(true)
    expect(superAdminService.getSuperAdminData).toHaveBeenCalledTimes(1)

    // Abrir módulo completo redirige a /admin/alumnos
    await wrapper.find('.preview-primary-btn').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/admin/alumnos')

    // Cambiar a Monetización y Reportes y verificar ambos accesos
    await router.push('/admin/dashboard')
    await wrapper.find('[data-tab-id="monetizacion"]').trigger('click')
    expect(wrapper.find('.preview-secondary-btn').text()).toContain('Abrir Reportes')
    await wrapper.find('.preview-secondary-btn').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/admin/reportes')
  })

  it('SupervisorPortalView renderiza las 9 pestañas (sin Configuración), muestra vistas previas reales y mantiene visible el botón Escanear Asistencia', async () => {
    const router = makeTestRouter()
    await router.push('/supervisor')
    await router.isReady()

    const wrapper = mount(SupervisorPortalView, {
      global: { plugins: [router] }
    })
    await flushPromises()

    const tabs = wrapper.findAll('[role="tab"]')
    const tabLabels = tabs.map((t) => t.find('.dashboard-tab-label').text().trim())

    expect(tabLabels).toEqual([
      'Resumen',
      'Gestión de Alumnos',
      'Usuarios de Alumnos',
      'Cursos y Talleres',
      'Horarios y Clases',
      'Asignar a Cursos',
      'Control de Pagos',
      'Credenciales QR',
      'Emisión de Diplomas'
    ])
    expect(tabLabels).not.toContain('Configuración')

    // Botón Escanear Asistencia siempre visible
    expect(wrapper.find('.header-qr-btn').exists()).toBe(true)

    // Cambiar a pestaña Usuarios de Alumnos -> muestra alumno sin cuenta con badge 1
    const unprovTab = wrapper.find('[data-tab-id="usuarios-alumnos"]')
    expect(unprovTab.find('.dashboard-tab-badge').text()).toBe('1')
    await unprovTab.trigger('click')
    expect(wrapper.text()).toContain('Carlos Pérez')
    expect(wrapper.find('.header-qr-btn').exists()).toBe(true)

    // Cambiar a pestaña Control de Pagos y abrir el módulo completo
    await wrapper.find('[data-tab-id="pagos"]').trigger('click')
    expect(wrapper.text()).toContain('Control de Pagos')
    expect(wrapper.text()).toContain('Ana López')

    // Clic en "Abrir módulo completo" cambia activeView a 'pagos'
    await wrapper.find('.preview-primary-btn').trigger('click')
    await flushPromises()
    expect(wrapper.find('.dashboard-tabs-shell').exists()).toBe(false)
  })
})
