import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount } from '@vue/test-utils'
import { LayoutDashboard, QrCode, BookOpen } from 'lucide-vue-next'
import DashboardLayout from '../../../components/DashboardLayout.vue'
import SupervisorPortalView from '../views/SupervisorPortalView.vue'
import router from '../../../router/index.js'

vi.mock('../../../services/superAdminService.js', () => ({
  getSuperAdminData: vi.fn().mockResolvedValue({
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
  }),
  fetchUnprovisionedUsers: vi.fn().mockResolvedValue([]),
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

describe('Supervisor Sidebar Categorizado y DashboardLayout', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    const localStore = createMemoryStorage()
    const sessionStore = createMemoryStorage()
    Object.defineProperty(globalThis, 'localStorage', { value: localStore, writable: true, configurable: true })
    Object.defineProperty(globalThis, 'sessionStorage', { value: sessionStore, writable: true, configurable: true })
    if (typeof window !== 'undefined') {
      Object.defineProperty(window, 'localStorage', { value: localStore, writable: true, configurable: true })
      Object.defineProperty(window, 'sessionStorage', { value: sessionStore, writable: true, configurable: true })
    }
  })

  it('SupervisorPortalView renderiza las 4 categorías con sus enlaces en el orden exacto', async () => {
    const wrapper = mount(SupervisorPortalView, {
      global: {
        plugins: [router]
      }
    })

    const sections = wrapper.findAll('.sidebar .menu-section')
    expect(sections.length).toBe(4)

    const structure = sections.map((sec) => ({
      title: sec.find('.menu-title').text().trim(),
      items: sec.findAll('.nav-btn .nav-label').map((el) => el.text().trim())
    }))

    expect(structure).toEqual([
      {
        title: 'PRINCIPAL',
        items: ['Mi Dashboard']
      },
      {
        title: 'GESTIÓN ACADÉMICA',
        items: [
          'Gestión de Alumnos',
          'Usuarios de Alumnos',
          'Cursos y Talleres',
          'Horarios y Clases',
          'Asignar a Cursos'
        ]
      },
      {
        title: 'CONTROL Y DOCUMENTACIÓN',
        items: ['Control de Pagos', 'Credenciales QR', 'Emisión de Diplomas']
      },
      {
        title: 'CONFIGURACIÓN',
        items: ['Configuración']
      }
    ])

    // Verifica que el footer "Cerrar sesión" esté fuera del contenedor desplazable .menu
    const menuEl = wrapper.find('.sidebar .menu')
    const footerEl = wrapper.find('.sidebar .sidebar-footer')
    expect(menuEl.exists()).toBe(true)
    expect(footerEl.exists()).toBe(true)
    expect(menuEl.find('.sidebar-footer').exists()).toBe(false)
    expect(footerEl.text()).toContain('Cerrar sesión')
  })

  it('DashboardLayout resuelve el título activo en el topbar y emite navigate al hacer clic en una sección agrupada', async () => {
    const groupedItems = [
      {
        title: 'PRINCIPAL',
        items: [{ id: 'resumen', label: 'Mi Dashboard', icon: LayoutDashboard }]
      },
      {
        title: 'CONTROL Y DOCUMENTACIÓN',
        items: [{ id: 'credenciales', label: 'Credenciales QR', icon: QrCode }]
      }
    ]

    const wrapper = mount(DashboardLayout, {
      props: {
        role: 'SUPERVISOR',
        username: 'Supervisor',
        items: groupedItems,
        active: 'credenciales'
      },
      global: {
        plugins: [router]
      }
    })

    expect(wrapper.find('.topbar-title strong').text()).toBe('Credenciales QR')

    const buttons = wrapper.findAll('.nav-btn')
    expect(buttons[1].classes()).toContain('active')

    await buttons[0].trigger('click')
    expect(wrapper.emitted('navigate')).toEqual([['resumen']])
  })

  it('DashboardLayout mantiene retrocompatibilidad con arreglos planos (Alumno / Docente)', () => {
    const flatItems = [
      { id: 'resumen', label: 'Mi Dashboard', icon: LayoutDashboard },
      { id: 'cursos', label: 'Mis Cursos', icon: BookOpen }
    ]

    const wrapper = mount(DashboardLayout, {
      props: {
        role: 'ALUMNO',
        username: 'Alumno',
        items: flatItems,
        active: 'cursos'
      },
      global: {
        plugins: [router]
      }
    })

    const titles = wrapper.findAll('.menu-title').map((el) => el.text().trim())
    expect(titles).toEqual(['MENÚ PRINCIPAL'])
    expect(wrapper.find('.topbar-title strong').text()).toBe('Mis Cursos')
  })
})
