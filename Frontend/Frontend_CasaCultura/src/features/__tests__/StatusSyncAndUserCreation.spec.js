import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { reactive } from 'vue'
import { createPinia, setActivePinia } from 'pinia'

vi.mock('qrcode', () => ({
  default: {
    toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,MOCK_QR')
  }
}))

const mockShowToast = vi.fn()
const mockLoadAllData = vi.fn().mockResolvedValue()
const mockAdminData = reactive({
  alumnos: [
    { id: 1, personaId: 101, nombre: 'Sofía', apellidoPaterno: 'Cruz', apellidoMaterno: 'Paz', matricula: 'ALU-2026-001', correo: 'sofia@test.mx', estado: 'ACTIVO' },
    { id: 2, personaId: 102, nombre: 'Mateo', apellidoPaterno: 'Ruiz', apellidoMaterno: 'Díaz', matricula: 'ALU-2026-002', correo: 'mateo@test.mx', estado: 'INACTIVO' }
  ],
  docentes: [
    { id: 10, personaId: 201, nombre: 'Carlos', apellidoPaterno: 'Vega', apellidoMaterno: 'Sol', codigo: 'DOC-001', especialidad: 'Música', correo: 'carlos@test.mx', estado: 'ACTIVO' }
  ],
  usuarios: [
    { id: 99, personaId: 999, nombreUsuario: 'superadmin', rol: 'SUPER_ADMIN', estado: 'ACTIVO' }
  ],
  grupos: [],
  cursos: [],
  asignacionesDocentes: [],
  inscripciones: [],
  horarios: [],
  asistencias: []
})

vi.mock('../admin/composables/useAdminData.js', () => ({
  useAdminData: () => ({
    data: mockAdminData,
    showToast: mockShowToast,
    loadAllData: mockLoadAllData,
    exportToCsv: vi.fn()
  })
}))

const mockGenerateStudentCredential = vi.fn()
const mockGenerateStudentUser = vi.fn().mockResolvedValue({ message: 'Usuario alumno creado' })
const mockGenerateTeacherUser = vi.fn().mockResolvedValue({ message: 'Usuario docente creado' })

vi.mock('../../services/superAdminService.js', () => ({
  createStudent: vi.fn(),
  updateStudent: vi.fn(),
  deactivateStudent: vi.fn(),
  activateStudent: vi.fn(),
  deleteStudent: vi.fn(),
  generateStudentCredential: (...args) => mockGenerateStudentCredential(...args),
  generateStudentUser: (...args) => mockGenerateStudentUser(...args),
  createTeacher: vi.fn(),
  updateTeacher: vi.fn(),
  deactivateTeacher: vi.fn(),
  activateTeacher: vi.fn(),
  deleteTeacher: vi.fn(),
  assignTeacherToGroup: vi.fn(),
  generateTeacherUser: (...args) => mockGenerateTeacherUser(...args)
}))

const mockRegisterQrAttendance = vi.fn()

vi.mock('../../services/asistenciaQrService.js', () => ({
  registerQrAttendance: (...args) => mockRegisterQrAttendance(...args)
}))

vi.mock('../../composables/useConfirmDialog.js', () => ({
  useConfirmDialog: () => ({
    confirmAction: vi.fn().mockResolvedValue(true)
  })
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({
    push: vi.fn(),
    back: vi.fn()
  })
}))

import StudentCredentialModal from '../alumnos/components/StudentCredentialModal.vue'
import SupervisorCredentialsTab from '../supervisor/components/SupervisorCredentialsTab.vue'
import BatchCredentialsPrintModal from '../supervisor/components/BatchCredentialsPrintModal.vue'
import { buildCredentialsPrintDocument } from '../../utils/printDocument.js'
import AsistenciaFormModal from '../asistencias/components/AsistenciaFormModal.vue'
import AdminAlumnosView from '../alumnos/views/AdminAlumnosView.vue'
import AdminDocentesView from '../docentes/views/AdminDocentesView.vue'

describe('Sincronización de estatus en credenciales, bloqueo de asistencia y creación de acceso de usuario', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('StudentCredentialModal refleja ACTIVO vs INACTIVO / BAJA en tiempo real', async () => {
    const wrapper = mount(StudentCredentialModal, {
      props: {
        show: true,
        credentialInfo: {
          id: 2,
          nombre: 'Mateo Ruiz',
          matricula: 'ALU-2026-002',
          estado: 'INACTIVO',
          qrCredential: 'ALU-2026-002'
        }
      }
    })
    await flushPromises()

    expect(wrapper.find('.cred-badge').text()).toBe('INACTIVO / BAJA')
    expect(wrapper.find('.cred-badge').classes()).toContain('inactive')
    expect(wrapper.find('.cred-inactive-alert').exists()).toBe(true)

    // Al reactivarse vuelve a ESTUDIANTE ACTIVO automáticamente
    await wrapper.setProps({
      credentialInfo: {
        id: 2,
        nombre: 'Mateo Ruiz',
        matricula: 'ALU-2026-002',
        estado: 'ACTIVO',
        qrCredential: 'ALU-2026-002'
      }
    })
    await flushPromises()

    expect(wrapper.find('.cred-badge').text()).toBe('ESTUDIANTE ACTIVO')
    expect(wrapper.find('.cred-badge').classes()).not.toContain('inactive')
    expect(wrapper.find('.cred-inactive-alert').exists()).toBe(false)
  })

  it('SupervisorCredentialsTab, BatchCredentialsPrintModal y printDocument sincronizan estatus ACTIVO / INACTIVO', async () => {
    const alumnos = [
      { id: 1, nombre: 'Sofía', apellidoPaterno: 'Cruz', matricula: 'ALU-2026-001', estado: 'ACTIVO' },
      { id: 2, nombre: 'Mateo', apellidoPaterno: 'Ruiz', matricula: 'ALU-2026-002', estado: 'INACTIVO' }
    ]

    const tabWrapper = mount(SupervisorCredentialsTab, {
      props: { alumnos, canManageDesign: true }
    })
    const badges = tabWrapper.findAll('.status-badge')
    expect(badges[0].text()).toBe('ACTIVO')
    expect(badges[0].classes()).toContain('active')
    expect(badges[1].text()).toBe('INACTIVO / BAJA')
    expect(badges[1].classes()).toContain('inactive')

    const batchWrapper = mount(BatchCredentialsPrintModal, {
      props: { show: true, alumnos, initialSelectedIds: [1, 2] }
    })
    await flushPromises()
    const printPills = batchWrapper.findAll('.status-pill-print')
    expect(printPills.some(p => p.text() === 'ESTUDIANTE ACTIVO' && !p.classes().includes('inactive'))).toBe(true)
    expect(printPills.some(p => p.text() === 'INACTIVO / BAJA' && p.classes().includes('inactive'))).toBe(true)

    const doc = buildCredentialsPrintDocument({
      pages: [alumnos],
      qrMap: { 1: 'data:image/png;base64,A', 2: 'data:image/png;base64,B' },
      selectedVigencia: 'Ciclo 2026-A'
    })
    expect(doc.bodyHtml).toContain('<span class="status-pill-print">ESTUDIANTE ACTIVO</span>')
    expect(doc.bodyHtml).toContain('<span class="status-pill-print inactive">INACTIVO / BAJA</span>')
  })

  it('AsistenciaFormModal bloquea registro manual para alumnos INACTIVO y permite alumnos ACTIVO', async () => {
    const wrapper = mount(AsistenciaFormModal, {
      props: {
        show: true,
        isSaving: false,
        alumnos: [
          { id: 1, nombre: 'Sofía', apellidoPaterno: 'Cruz', matricula: 'ALU-2026-001', estado: 'ACTIVO' },
          { id: 2, nombre: 'Mateo', apellidoPaterno: 'Ruiz', matricula: 'ALU-2026-002', estado: 'INACTIVO' }
        ],
        inscripciones: [
          { id: 50, alumnoId: 1, grupoId: 100, grupo: 'Pintura A', estado: 'ACTIVA' },
          { id: 51, alumnoId: 2, grupoId: 100, grupo: 'Pintura A', estado: 'ACTIVA' }
        ],
        horarios: [
          { id: 300, grupoId: 100, dia: 'MONDAY', horaInicio: '10:00:00', horaFin: '12:00:00' }
        ]
      }
    })

    const items = wrapper.findAll('.picker-item')
    expect(items).toHaveLength(2)
    expect(items[1].text()).toContain('INACTIVO / BAJA')

    // Seleccionar alumno INACTIVO -> alerta de bloqueo y botón deshabilitado
    await items[1].trigger('click')
    expect(wrapper.find('.blocked-student-banner').exists()).toBe(true)
    expect(wrapper.find('.blocked-student-banner').text()).toContain('Asistencia bloqueada')
    expect(wrapper.find('button[type="submit"]').attributes('disabled')).toBeDefined()

    await wrapper.find('form').trigger('submit')
    expect(wrapper.emitted('save')).toBeUndefined()

    // Cambiar a alumno ACTIVO -> permite guardar con horarioId válido
    await wrapper.find('.clear-person-btn').trigger('click')
    await wrapper.findAll('.picker-item')[0].trigger('click')
    expect(wrapper.find('.blocked-student-banner').exists()).toBe(false)
    expect(wrapper.find('button[type="submit"]').attributes('disabled')).toBeUndefined()

    await wrapper.find('form').trigger('submit')
    expect(wrapper.emitted('save')).toHaveLength(1)
    expect(wrapper.emitted('save')[0][0]).toMatchObject({
      inscripcionId: 50,
      horarioId: 300,
      estado: 'PRESENTE'
    })
  })

  it('AdminAlumnosView abre StudentUserModal al pulsar Crear Acceso Usuario y registra el usuario', async () => {
    const wrapper = mount(AdminAlumnosView, {
      global: {
        stubs: {
          StudentFormModal: true,
          StudentCredentialModal: true,
          CameraCaptureModal: true,
          StudentUserModal: {
            props: ['show', 'targetName', 'defaultUsername'],
            emits: ['confirm', 'close'],
            template: `<div v-if="show" class="stub-student-user-modal">
              <span class="target">{{ targetName }}</span>
              <button class="confirm-create-user" @click="$emit('confirm', { nombreUsuario: defaultUsername, password: 'Password123!' })">Confirmar</button>
            </div>`
          }
        }
      }
    })

    // Abrir menú de acciones de la primera fila (orden descendente por ID -> Mateo id=2)
    await wrapper.findAll('button.action-button')[0].trigger('click')
    const menuButtons = wrapper.findAll('.row-menu button')
    const createUserBtn = menuButtons.find(b => b.text().includes('Crear Acceso Usuario'))
    expect(createUserBtn).toBeTruthy()
    expect(createUserBtn.text()).toContain('Pendiente')
    await createUserBtn.trigger('click')

    expect(wrapper.find('.stub-student-user-modal').exists()).toBe(true)
    expect(wrapper.find('.stub-student-user-modal .target').text()).toContain('Mateo')

    await wrapper.find('.confirm-create-user').trigger('click')
    await flushPromises()

    expect(mockGenerateStudentUser).toHaveBeenCalledWith(2, expect.objectContaining({ password: 'Password123!' }))
    expect(mockShowToast).toHaveBeenCalled()
    expect(mockLoadAllData).toHaveBeenCalledWith(true)
  })

  it('AdminDocentesView abre DocenteUserModal al pulsar Crear Acceso Usuario (Pendiente) y registra el usuario', async () => {
    const wrapper = mount(AdminDocentesView, {
      global: {
        stubs: {
          DocenteFormModal: true,
          DocenteAssignModal: true,
          EspecialidadModal: true,
          CameraCaptureModal: true,
          DocenteUserModal: {
            props: ['show', 'targetName', 'defaultUsername'],
            emits: ['confirm', 'close'],
            template: `<div v-if="show" class="stub-docente-user-modal">
              <span class="target">{{ targetName }}</span>
              <button class="confirm-create-docente-user" @click="$emit('confirm', { nombreUsuario: defaultUsername, password: 'Docente123!' })">Confirmar</button>
            </div>`
          }
        }
      }
    })

    await wrapper.findAll('button.action-button')[0].trigger('click')
    const menuButtons = wrapper.findAll('.row-menu button')
    const createUserBtn = menuButtons.find(b => b.text().includes('Crear Acceso Usuario'))
    expect(createUserBtn).toBeTruthy()
    expect(createUserBtn.text()).toContain('Pendiente')
    await createUserBtn.trigger('click')

    expect(wrapper.find('.stub-docente-user-modal').exists()).toBe(true)
    await wrapper.find('.confirm-create-docente-user').trigger('click')
    await flushPromises()

    expect(mockGenerateTeacherUser).toHaveBeenCalledWith(10, expect.objectContaining({ password: 'Docente123!' }))
    expect(mockShowToast).toHaveBeenCalled()
    expect(mockLoadAllData).toHaveBeenCalledWith(true)
  })
})
