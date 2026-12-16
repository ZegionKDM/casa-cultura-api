import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { reactive } from 'vue'
import TallerTreeView from '../components/TallerTreeView.vue'
import ScheduleGroupModal from '../components/ScheduleGroupModal.vue'

const mockLoadAllData = vi.fn().mockResolvedValue()
const mockShowToast = vi.fn()
const mockUpdateSchedule = vi.fn().mockResolvedValue({ id: 101 })
const mockDeleteSchedule = vi.fn().mockResolvedValue({})
const mockCreateSchedulesBatch = vi.fn().mockResolvedValue([{ id: 102 }])
const mockConfirmAction = vi.fn().mockResolvedValue(true)

const mockAdminData = reactive({
  cursos: [],
  ofertas: [],
  grupos: [],
  categorias: [],
  docentes: [],
  asignacionesDocentes: [],
  horarios: [],
  inscripciones: [],
  alumnos: []
})

vi.mock('../../admin/composables/useAdminData.js', () => ({
  useAdminData: () => ({
    data: mockAdminData,
    showToast: (...args) => mockShowToast(...args),
    loadAllData: (...args) => mockLoadAllData(...args)
  })
}))

vi.mock('../../../composables/useConfirmDialog.js', () => ({
  confirmAction: (...args) => mockConfirmAction(...args)
}))

vi.mock('../../../services/superAdminService.js', () => ({
  createCourse: vi.fn(),
  updateCourse: vi.fn(),
  createOffer: vi.fn(),
  updateOffer: vi.fn(),
  createGroup: vi.fn(),
  updateGroup: vi.fn(),
  createSchedule: vi.fn(),
  createSchedulesBatch: (...args) => mockCreateSchedulesBatch(...args),
  updateSchedule: (...args) => mockUpdateSchedule(...args),
  deleteSchedule: (...args) => mockDeleteSchedule(...args),
  syncGroupTeachers: vi.fn(),
  createAgeCategory: vi.fn(),
  updateAgeCategory: vi.fn(),
  deleteAgeCategory: vi.fn()
}))

import AdminTalleresView from '../views/AdminTalleresView.vue'

describe('Talleres / Grupos -> Gestión y validación de Horarios Semanales', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockConfirmAction.mockResolvedValue(true)

    mockAdminData.cursos = [{ id: 1, nombre: 'Danza Folklórica' }]
    mockAdminData.ofertas = [{ id: 10, cursoId: 1, tipo: 'SEMESTRAL', fechaInicio: '2026-01-01', fechaFin: '2026-06-30' }]
    mockAdminData.categorias = [{ id: 5, nombre: 'Juvenil', edadMinima: 12, edadMaxima: 17 }]
    mockAdminData.docentes = [
      { id: 1, nombre: 'Carlos', apellidoPaterno: 'Reyes', especialidad: 'Danza' },
      { id: 2, nombre: 'Lucía', apellidoPaterno: 'Vega', especialidad: 'Danza' },
      { id: 3, nombre: 'Marco', apellidoPaterno: 'Sosa', especialidad: 'Danza' }
    ]
    mockAdminData.grupos = [
      {
        id: 20,
        ofertaId: 10,
        categoriaId: 5,
        nombreGrupo: 'Grupo A',
        docenteIds: [1, 2],
        docentes: [
          { id: 1, nombreCompleto: 'Carlos Reyes' },
          { id: 2, nombreCompleto: 'Lucía Vega' }
        ]
      },
      {
        id: 21,
        ofertaId: 10,
        categoriaId: 5,
        nombreGrupo: 'Grupo B',
        docenteIds: [3],
        docentes: [{ id: 3, nombreCompleto: 'Marco Sosa' }]
      }
    ]
    mockAdminData.asignacionesDocentes = []
    mockAdminData.horarios = [
      { id: 101, grupoId: 20, dia: 'MONDAY', horaInicio: '13:00:00', horaFin: '15:00:00' },
      { id: 102, grupoId: 20, dia: 'WEDNESDAY', horaInicio: '16:00:00', horaFin: '17:30:00' }
    ]
    mockAdminData.inscripciones = []
  })

  it('TallerTreeView muestra botones de Editar y Eliminar por cada horario existente y emite los eventos', async () => {
    const courses = [
      {
        id: 1,
        nombre: 'Danza Folklórica',
        totalGrupos: 1,
        totalAlumnos: 0,
        grupos: [
          {
            id: 20,
            nombreGrupo: 'Grupo A',
            categoriaNombre: 'Juvenil',
            docentesAsignados: [{ id: 1, nombre: 'Carlos', apellidoPaterno: 'Reyes' }],
            horariosList: [
              { id: 101, grupoId: 20, dia: 'MONDAY', horaInicio: '13:00:00', horaFin: '15:00:00' }
            ],
            totalInscritos: 0
          }
        ]
      }
    ]

    const wrapper = mount(TallerTreeView, { props: { courses } })
    const editBtn = wrapper.find('[data-schedule-id="101"] .schedule-row-btn.edit')
    const deleteBtn = wrapper.find('[data-schedule-id="101"] .schedule-row-btn.delete')

    expect(editBtn.exists()).toBe(true)
    expect(deleteBtn.exists()).toBe(true)

    await editBtn.trigger('click')
    expect(wrapper.emitted('edit-schedule')).toBeTruthy()
    expect(wrapper.emitted('edit-schedule')[0][0].id).toBe(101)

    await deleteBtn.trigger('click')
    expect(wrapper.emitted('delete-schedule')).toBeTruthy()
    expect(wrapper.emitted('delete-schedule')[0][0].id).toBe(101)
  })

  it('ScheduleGroupModal en modo edición precarga el horario y permite ajustarlo sin falso empalme consigo mismo', async () => {
    const wrapper = mount(ScheduleGroupModal, {
      props: {
        show: true,
        mode: 'edit',
        editingSchedule: { id: 101, grupoId: 20, dia: 'MONDAY', horaInicio: '13:00:00', horaFin: '15:00:00' },
        group: mockAdminData.grupos[0],
        courseName: 'Danza Folklórica',
        docentes: mockAdminData.docentes,
        asignacionesDocentes: [],
        horarios: mockAdminData.horarios,
        grupos: mockAdminData.grupos
      }
    })
    await flushPromises()

    expect(wrapper.find('[data-testid="existing-schedules-reference"]').text()).toContain('Editando')
    const startInput = wrapper.find('[data-testid="edit-hora-inicio"]')
    const endInput = wrapper.find('[data-testid="edit-hora-fin"]')
    expect(startInput.element.value).toBe('13:00')
    expect(endInput.element.value).toBe('15:00')

    // Cambiar a 13:30 - 15:30 (se traslapa con su propio horario 13:00-15:00 -> permitido)
    await startInput.setValue('13:30')
    await endInput.setValue('15:30')
    await wrapper.find('form').trigger('submit')

    expect(wrapper.emitted('update')).toBeTruthy()
    expect(wrapper.emitted('update')[0][0]).toEqual({
      id: 101,
      grupoId: 20,
      dia: 'MONDAY',
      horaInicio: '13:30',
      horaFin: '15:30'
    })
  })

  it('permite el mismo horario en otro grupo del mismo taller con docentes distintos, y bloquea en español si comparten docente', async () => {
    // Caso 1: Grupo B (Docente 3) en Miércoles 16:00 - 17:30 (mismo horario que Grupo A con Docentes 1 y 2) -> PERMITIDO
    const wrapperAllowed = mount(ScheduleGroupModal, {
      props: {
        show: true,
        mode: 'create',
        group: mockAdminData.grupos[1],
        courseName: 'Danza Folklórica',
        docentes: mockAdminData.docentes,
        asignacionesDocentes: [],
        horarios: mockAdminData.horarios,
        grupos: mockAdminData.grupos
      }
    })
    await flushPromises()
    await wrapperAllowed.find('form').trigger('submit')
    expect(wrapperAllowed.emitted('save')).toBeTruthy()

    // Caso 2: Grupo C comparte a Lucía Vega (id: 2) con Grupo A -> Miércoles 16:00 - 17:30 debe BLOQUEARSE en español
    const grupoC = {
      id: 22,
      ofertaId: 10,
      categoriaId: 5,
      nombreGrupo: 'Grupo C',
      docenteIds: [2, 3],
      docentes: [
        { id: 2, nombreCompleto: 'Lucía Vega' },
        { id: 3, nombreCompleto: 'Marco Sosa' }
      ]
    }
    const wrapperBlocked = mount(ScheduleGroupModal, {
      props: {
        show: true,
        mode: 'create',
        group: grupoC,
        courseName: 'Danza Folklórica',
        docentes: mockAdminData.docentes,
        asignacionesDocentes: [],
        horarios: mockAdminData.horarios,
        grupos: [...mockAdminData.grupos, grupoC]
      }
    })
    await flushPromises()
    await wrapperBlocked.find('form').trigger('submit')

    expect(wrapperBlocked.emitted('save')).toBeFalsy()
    const alertText = wrapperBlocked.find('.schedule-conflict-alert').text()
    expect(alertText).toContain('Lucía Vega')
    expect(alertText).toContain('Miércoles')
    expect(alertText).toContain('Grupo A')
    expect(alertText).not.toContain('WEDNESDAY')
  })

  it('AdminTalleresView ejecuta updateSchedule al editar y deleteSchedule con confirmación al eliminar', async () => {
    const wrapper = mount(AdminTalleresView, {
      global: {
        stubs: {
          TallerWizardModal: true,
          DirectGroupModal: true,
          AssignTeacherGroupModal: true,
          GrupoDetalleModal: true,
          CategoriaModal: true,
          CursoEditModal: true
        }
      }
    })
    await flushPromises()

    // Editar horario 101
    await wrapper.find('[data-schedule-id="101"] .schedule-row-btn.edit').trigger('click')
    await flushPromises()
    await wrapper.find('[data-testid="edit-hora-inicio"]').setValue('14:00')
    await wrapper.find('[data-testid="edit-hora-fin"]').setValue('16:00')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mockUpdateSchedule).toHaveBeenCalledWith(101, {
      grupoId: 20,
      dia: 'MONDAY',
      horaInicio: '14:00:00',
      horaFin: '16:00:00'
    })
    expect(mockLoadAllData).toHaveBeenCalledWith(true)

    // Eliminar horario 102
    await wrapper.find('[data-schedule-id="102"] .schedule-row-btn.delete').trigger('click')
    await flushPromises()

    expect(mockConfirmAction).toHaveBeenCalledTimes(1)
    expect(mockDeleteSchedule).toHaveBeenCalledWith(102)
  })
})
