import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { reactive } from 'vue'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

// Mock shared admin data & services
const mockAdminState = reactive({
  alumnos: [],
  docentes: [],
  cursos: [],
  ofertas: [],
  grupos: [],
  categorias: [],
  inscripciones: [],
  pagos: [],
  asistencias: [],
  usuarios: [],
  roles: [],
  horarios: [],
  asignacionesDocentes: []
})

vi.mock('../admin/composables/useAdminData.js', () => ({
  useAdminData: () => ({
    data: mockAdminState,
    showToast: vi.fn(),
    loadAllData: vi.fn().mockResolvedValue(mockAdminState),
    exportToCsv: vi.fn()
  })
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: vi.fn() }),
  useRoute: () => ({ path: '/admin/dashboard', query: {} })
}))

const mockGetNextStudentMatricula = vi.fn()
const mockFetchUnprovisionedUsers = vi.fn()
const mockGenerateStudentUser = vi.fn()

vi.mock('../../services/superAdminService.js', () => ({
  getNextStudentMatricula: (...args) => mockGetNextStudentMatricula(...args),
  fetchUnprovisionedUsers: (...args) => mockFetchUnprovisionedUsers(...args),
  generateStudentUser: (...args) => mockGenerateStudentUser(...args),
  generateTeacherUser: vi.fn().mockResolvedValue({}),
  createSchedulesBatch: vi.fn().mockResolvedValue({}),
  deleteSchedule: vi.fn().mockResolvedValue({}),
  notifyAllAutomaticPayments: vi.fn().mockResolvedValue({})
}))

import AlumnoFormModal from '../alumnos/components/AlumnoFormModal.vue'
import UnprovisionedUsersModal from '../usuarios/components/UnprovisionedUsersModal.vue'
import AdminDashboardView from '../dashboard/views/AdminDashboardView.vue'
import AdminHorariosView from '../horarios/views/AdminHorariosView.vue'
import { calculateNextMatricula, formatStudentUsername } from '../../utils/matriculaGenerator.js'

describe('Correcciones funcionales y visuales (Super Admin & Supervisor)', () => {
  const year = new Date().getFullYear()

  beforeEach(() => {
    vi.clearAllMocks()
    mockGetNextStudentMatricula.mockRejectedValue(new Error('offline-test'))
    mockFetchUnprovisionedUsers.mockResolvedValue({ total: 0, alumnos: [], docentes: [] })
    mockGenerateStudentUser.mockResolvedValue({ success: true })
    mockAdminState.usuarios = []
    mockAdminState.roles = []
    mockAdminState.cursos = []
    mockAdminState.horarios = []
    mockAdminState.grupos = []
    mockAdminState.ofertas = []
    mockAdminState.docentes = []
    mockAdminState.alumnos = []
    mockAdminState.inscripciones = []
    mockAdminState.pagos = []
    mockAdminState.asistencias = []
    mockAdminState.asignacionesDocentes = []
  })

  it('1. Calcula la siguiente matrícula real (ALU-YYYY-0006) aunque AlumnoFormModal se monte antes de cargar alumnos (caso Supervisor)', async () => {
    const wrapper = mount(AlumnoFormModal, {
      props: {
        show: false,
        editingId: null,
        initialData: {},
        alumnos: []
      }
    })

    // Simula carga asíncrona del padrón en SupervisorPortalView (5 alumnos existentes)
    const fiveStudents = [1, 2, 3, 4, 5].map((n) => ({
      id: n,
      matricula: `ALU-${year}-${String(n).padStart(4, '0')}`
    }))

    await wrapper.setProps({
      alumnos: fiveStudents,
      initialData: {
        nombre: '',
        apellidoPaterno: '',
        apellidoMaterno: '',
        matricula: '',
        fechaNacimiento: '',
        telefono: '',
        direccion: '',
        correo: '',
        fotoUrl: ''
      },
      show: true
    })
    await flushPromises()

    const matriculaInput = wrapper.find('input[placeholder="ALU-2026-0001"]')
    expect(matriculaInput.exists()).toBe(true)
    expect(matriculaInput.element.value).toBe(`ALU-${year}-0006`)
    expect(wrapper.find('h3').text()).toBe('Nuevo Alumno')

    // Verifica modo edición con editingId explícito
    await wrapper.setProps({
      editingId: 2,
      initialData: {
        id: 2,
        nombre: 'Sofía',
        apellidoPaterno: 'Pérez',
        matricula: `ALU-${year}-0002`
      }
    })
    await flushPromises()
    expect(wrapper.find('h3').text()).toBe('Editar Alumno')
    expect(wrapper.find('input[placeholder="ALU-2026-0001"]').element.value).toBe(`ALU-${year}-0002`)
  })

  it('1b. Sincroniza la siguiente matrícula con la respuesta del backend cuando está disponible', async () => {
    mockGetNextStudentMatricula.mockResolvedValue({ matricula: `ALU-${year}-0012` })

    const wrapper = mount(AlumnoFormModal, {
      props: {
        show: false,
        editingId: null,
        alumnos: [{ id: 1, matricula: `ALU-${year}-0005` }]
      }
    })

    await wrapper.setProps({ show: true })
    await flushPromises()

    expect(wrapper.find('input[placeholder="ALU-2026-0001"]').element.value).toBe(`ALU-${year}-0012`)
    expect(calculateNextMatricula([{ matricula: `ALU-${year}-0005` }], year)).toBe(`ALU-${year}-0006`)
  })

  it('2. UnprovisionedUsersModal valida contraseña de 8 caracteres, preserva matrícula en mayúsculas y preselecciona initialAlumno', async () => {
    const alumnoSinCuenta = {
      id: 42,
      personaId: 100,
      nombre: 'Carlos',
      apellidoPaterno: 'Ramírez',
      matricula: `ALU-${year}-0006`,
      correo: 'carlos@ejemplo.com'
    }
    mockFetchUnprovisionedUsers.mockResolvedValue({
      total: 1,
      alumnos: [alumnoSinCuenta],
      docentes: []
    })

    expect(formatStudentUsername(alumnoSinCuenta)).toBe(`ALU-${year}-0006`)

    const wrapper = mount(UnprovisionedUsersModal, {
      props: {
        show: false,
        onlyAlumnos: true,
        initialAlumno: alumnoSinCuenta
      }
    })

    await wrapper.setProps({ show: true })
    await flushPromises()

    // Debe abrir directamente el panel inline para Carlos Ramírez con su matrícula oficial
    expect(wrapper.text()).toContain('Crear Cuenta de Acceso')
    expect(wrapper.text()).toContain('Carlos Ramírez')

    const inputs = wrapper.findAll('.inline-provision-panel input')
    expect(inputs[0].element.value).toBe(`ALU-${year}-0006`)

    // Contraseña de 6 caracteres debe ser rechazada (backend exige >= 8)
    await inputs[1].setValue('123456')
    await wrapper.find('.btn-confirm-save').trigger('click')
    expect(wrapper.text()).toContain('al menos 8 caracteres')
    expect(mockGenerateStudentUser).not.toHaveBeenCalled()

    // Contraseña de 8+ caracteres crea usuario llamando a generateStudentUser
    await inputs[1].setValue('Alumno123!')
    await wrapper.find('.btn-confirm-save').trigger('click')
    await flushPromises()

    expect(mockGenerateStudentUser).toHaveBeenCalledWith(42, {
      nombreUsuario: `ALU-${year}-0006`,
      password: 'Alumno123!'
    })
    expect(wrapper.emitted('user-created')).toBeTruthy()
  })

  it('3. Pestaña rápida Usuarios en AdminDashboardView muestra el rol real (string de API) y nunca "Sin rol"', async () => {
    mockAdminState.roles = [
      { id: 1, nombre: 'SUPER_ADMIN', descripcion: 'Control total' },
      { id: 2, nombre: 'SUPERVISOR', descripcion: 'Gestión operativa' },
      { id: 3, nombre: 'ALUMNO', descripcion: 'Portal estudiantil' }
    ]
    mockAdminState.usuarios = [
      {
        id: 1,
        personaId: 10,
        rolId: 1,
        rol: 'SUPER_ADMIN',
        nombreUsuario: 'admin',
        estado: 'ACTIVO',
        persona: { id: 10, nombre: 'Admin', apellidoPaterno: 'Principal', correo: 'admin@cultura.mx' }
      },
      {
        id: 2,
        personaId: 11,
        rolId: 2,
        rol: 'SUPERVISOR',
        nombreUsuario: 'sup1',
        estado: 'ACTIVO',
        persona: { id: 11, nombre: 'María', apellidoPaterno: 'López', correo: 'maria@cultura.mx' }
      },
      {
        id: 3,
        personaId: 12,
        rolId: 3,
        rol: 'ALUMNO',
        nombreUsuario: `ALU-${year}-0001`,
        estado: 'ACTIVO',
        persona: { id: 12, nombre: 'Juan', apellidoPaterno: 'García', correo: 'juan@cultura.mx' }
      }
    ]

    const wrapper = mount(AdminDashboardView)
    await flushPromises()

    // Cambiar a la pestaña rápida "Usuarios"
    const usersTabBtn = wrapper.findAll('button').find((b) => b.text().includes('Usuarios'))
    expect(usersTabBtn).toBeTruthy()
    await usersTabBtn.trigger('click')
    await flushPromises()

    const tableText = wrapper.find('.preview-compact-table').text()
    expect(tableText).toContain('SUPER_ADMIN')
    expect(tableText).toContain('SUPERVISOR')
    expect(tableText).toContain('ALUMNO')
    expect(tableText).not.toContain('Sin rol')
    expect(wrapper.find('.role-badge-admin').exists()).toBe(true)
    expect(wrapper.find('.role-badge-supervisor').exists()).toBe(true)
    expect(wrapper.find('.role-badge-alumno').exists()).toBe(true)
  })

  it('4. Filtros de Horarios tienen un solo borde limpio, icono izquierdo y flecha derecha sin colisión CSS en los 4 temas', () => {
    mockAdminState.cursos = [{ id: 1, nombre: 'Danza Folklórica' }]
    const wrapper = mount(AdminHorariosView)

    const wrappers = wrapper.findAll('.filter-select-wrapper')
    expect(wrappers.length).toBe(2)

    wrappers.forEach((w) => {
      expect(w.find('.select-icon').exists()).toBe(true)
      expect(w.find('select.filter-select').exists()).toBe(true)
      expect(w.find('.select-chevron').exists()).toBe(true)
    })

    // Verificación anti-regresión en hojas CSS: ninguna regla global añade borde interno a .filter-select
    const stylesDir = resolve(process.cwd(), 'src/assets/styles')
    const supervisorCss = readFileSync(resolve(stylesDir, 'supervisor.css'), 'utf8')
    const studentCss = readFileSync(resolve(stylesDir, 'student.css'), 'utf8')
    const adminCss = readFileSync(resolve(stylesDir, 'admin-module.css'), 'utf8')
    const themesCss = readFileSync(resolve(stylesDir, 'themes.css'), 'utf8')

    expect(supervisorCss).not.toMatch(/^\.filter-select\s*\{/m)
    expect(studentCss).not.toMatch(/\[data-theme="dark"\]\s+\.filter-select,/m)
    expect(adminCss).toMatch(/\.filter-select-wrapper\s*>\s*\.filter-select\s*\{[\s\S]*border:\s*none\s*!important;/m)
    expect(themesCss).toMatch(/\.filter-select-wrapper\s*>\s*\.filter-select\s*\{[\s\S]*border:\s*none\s*!important;/m)
    expect(themesCss).toContain('[data-theme="salmon"] .filter-select-wrapper')
    expect(themesCss).toContain('[data-theme="light"] .filter-select-wrapper')
    expect(themesCss).toContain('[data-theme="dark"] .filter-select-wrapper')
  })
})
