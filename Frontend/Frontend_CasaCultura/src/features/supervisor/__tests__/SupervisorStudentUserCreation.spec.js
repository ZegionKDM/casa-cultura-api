import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { reactive } from 'vue'
import { createPinia, setActivePinia } from 'pinia'

const mockShowToast = vi.fn()
const mockLoadAllData = vi.fn().mockResolvedValue()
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
  roles: []
})

vi.mock('../../admin/composables/useAdminData.js', () => ({
  useAdminData: () => ({
    data: mockAdminData,
    toast: reactive({ show: false, message: '', type: 'success' }),
    showToast: mockShowToast,
    loadAllData: mockLoadAllData,
    exportToCsv: vi.fn()
  })
}))

vi.mock('../../../composables/useRealtimeSync.js', () => ({
  useRealtimeSync: () => ({
    isConnected: { value: true },
    lastEvent: { value: null },
    subscribe: vi.fn(() => () => {})
  })
}))

const mockGenerateStudentUser = vi.fn()
const mockUpdateStudent = vi.fn().mockResolvedValue({})

vi.mock('../../../services/supervisorService', () => ({
  createStudent: vi.fn(),
  updateStudent: (...args) => mockUpdateStudent(...args),
  deactivateStudent: vi.fn(),
  activateStudent: vi.fn(),
  deleteStudent: vi.fn(),
  generateStudentCredential: vi.fn(),
  enrollStudent: vi.fn(),
  generateStudentUser: (...args) => mockGenerateStudentUser(...args),
  getSupervisorData: vi.fn()
}))

const mockFetchUnprovisionedUsers = vi.fn()

vi.mock('../../../services/superAdminService.js', () => ({
  fetchUnprovisionedUsers: (...args) => mockFetchUnprovisionedUsers(...args),
  notifyAllAutomaticPayments: vi.fn()
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({
    push: vi.fn(),
    replace: vi.fn()
  })
}))

import SupervisorPortalView from '../views/SupervisorPortalView.vue'

describe('Supervisor -> Gestión de Alumnos -> Crear Acceso Usuario', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()

    mockAdminData.alumnos = [
      {
        id: 42,
        personaId: 542,
        nombre: 'Camila',
        apellidoPaterno: 'Ortiz',
        apellidoMaterno: 'Vega',
        matricula: 'ALU-2026-0042',
        correo: 'camila@test.mx',
        telefono: '9531002000',
        fechaNacimiento: '2012-03-10',
        direccion: 'Centro',
        fotoUrl: '',
        estado: 'ACTIVO'
      }
    ]
    mockAdminData.usuarios = [
      { id: 1, personaId: 900, nombreUsuario: 'supervisor1', rol: 'SUPERVISOR', estado: 'ACTIVO' }
    ]
    mockFetchUnprovisionedUsers.mockResolvedValue({
      total: 1,
      alumnos: [mockAdminData.alumnos[0]],
      docentes: []
    })
  })

  it('abre el modal precargado, envía la petición, muestra toast y actualiza la fila a Con acceso', async () => {
    mockGenerateStudentUser.mockResolvedValue({
      id: 77,
      personaId: 542,
      nombreUsuario: 'ALU-2026-0042',
      rol: 'ALUMNO',
      estado: 'ACTIVO'
    })

    const wrapper = mount(SupervisorPortalView, {
      global: {
        stubs: {
          Teleport: true,
          DashboardLayout: {
            props: ['items', 'active'],
            emits: ['navigate'],
            template: `<div class="stub-layout">
              <button class="nav-alumnos" @click="$emit('navigate', 'alumnos')">Gestión de Alumnos</button>
              <slot />
            </div>`
          },
          AlumnoFormModal: true,
          AlumnoImportModal: true,
          StudentCredentialModal: true,
          CameraCaptureModal: true,
          AiAssistantDrawer: true,
          SupervisorCredentialsTab: true,
          SupervisorDiplomasTab: true
        }
      }
    })
    await flushPromises()

    // Navegar a Gestión de Alumnos
    await wrapper.find('.nav-alumnos').trigger('click')
    await flushPromises()

    // Antes de crear cuenta, la fila muestra "Sin usuario"
    expect(wrapper.text()).toContain('Sin usuario')
    expect(wrapper.text()).not.toContain('Con acceso')

    // Abrir menú de tres puntos y pulsar "Crear Acceso Usuario (Pendiente)"
    await wrapper.find('button.action-button').trigger('click')
    const createUserBtn = wrapper.findAll('.row-menu button').find((b) => b.text().includes('Crear Acceso Usuario'))
    expect(createUserBtn).toBeTruthy()
    expect(createUserBtn.text()).toContain('Pendiente')
    await createUserBtn.trigger('click')
    await flushPromises()

    // Verificar modal abierto con datos del alumno precargados
    expect(wrapper.find('.modal-backdrop').exists()).toBe(true)
    expect(wrapper.find('.modal-card').text()).toContain('Camila Ortiz Vega')
    expect(wrapper.find('.user-matricula-text').text()).toBe('ALU-2026-0042')

    // Ingresar contraseña y enviar formulario
    const passInput = wrapper.find('#initial-student-pass')
    await passInput.setValue('Alumno2026!')
    await wrapper.find('.modal-card form').trigger('submit')
    await flushPromises()

    expect(mockGenerateStudentUser).toHaveBeenCalledWith(42, {
      nombreUsuario: 'ALU-2026-0042',
      password: 'Alumno2026!',
      fotoUrl: null
    })
    expect(mockShowToast).toHaveBeenCalledWith(
      expect.stringContaining('ALU-2026-0042'),
      'success'
    )
    expect(mockLoadAllData).toHaveBeenCalledWith(true, { silent: true })

    // Modal cerrado y fila actualizada automáticamente a "Con acceso"
    expect(wrapper.find('.modal-backdrop').exists()).toBe(false)
    expect(wrapper.text()).toContain('Con acceso')
    expect(wrapper.text()).not.toContain('Sin usuario')
  })

  it('muestra mensaje de error claro y toast si falla la creación del usuario', async () => {
    mockGenerateStudentUser.mockRejectedValue(
      new Error('Este alumno ya cuenta con un usuario creado en el sistema.')
    )

    const wrapper = mount(SupervisorPortalView, {
      global: {
        stubs: {
          Teleport: true,
          DashboardLayout: {
            props: ['items', 'active'],
            emits: ['navigate'],
            template: `<div class="stub-layout">
              <button class="nav-alumnos" @click="$emit('navigate', 'alumnos')">Gestión de Alumnos</button>
              <slot />
            </div>`
          },
          AlumnoFormModal: true,
          AlumnoImportModal: true,
          StudentCredentialModal: true,
          CameraCaptureModal: true,
          AiAssistantDrawer: true,
          SupervisorCredentialsTab: true,
          SupervisorDiplomasTab: true
        }
      }
    })
    await flushPromises()

    await wrapper.find('.nav-alumnos').trigger('click')
    await flushPromises()

    await wrapper.find('button.action-button').trigger('click')
    const createUserBtn = wrapper.findAll('.row-menu button').find((b) => b.text().includes('Crear Acceso Usuario'))
    await createUserBtn.trigger('click')
    await flushPromises()

    await wrapper.find('.modal-card form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('.modal-backdrop').exists()).toBe(true)
    expect(wrapper.find('.error-text').text()).toContain('ya cuenta con un usuario')
    expect(mockShowToast).toHaveBeenCalledWith(
      expect.stringContaining('ya cuenta con un usuario'),
      'error'
    )
  })
})
