import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { reactive } from 'vue'

const mockAdminData = reactive({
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

const mockShowToast = vi.fn()
const mockLoadAllData = vi.fn().mockResolvedValue(mockAdminData)
const mockExportToCsv = vi.fn()

vi.mock('../admin/composables/useAdminData.js', () => ({
  useAdminData: () => ({
    data: mockAdminData,
    toast: reactive({ show: false, message: '', type: 'success' }),
    showToast: mockShowToast,
    loadAllData: mockLoadAllData,
    exportToCsv: mockExportToCsv
  })
}))

vi.mock('../../composables/useConfirmDialog.js', () => ({
  confirmAction: vi.fn().mockResolvedValue(true)
}))

const mockGetGroupDetail = vi.fn()
const mockSyncGroupTeachers = vi.fn()
const mockDownloadStudentsImportTemplate = vi.fn()
const mockImportStudentsFile = vi.fn()

vi.mock('../../services/superAdminService.js', () => ({
  createCourse: vi.fn().mockResolvedValue({ id: 1 }),
  updateCourse: vi.fn().mockResolvedValue({ id: 1 }),
  createOffer: vi.fn().mockResolvedValue({ id: 10 }),
  updateOffer: vi.fn().mockResolvedValue({ id: 10 }),
  createGroup: vi.fn().mockResolvedValue({ id: 100 }),
  updateGroup: vi.fn().mockResolvedValue({ id: 100 }),
  getGroupDetail: (...args) => mockGetGroupDetail(...args),
  createSchedule: vi.fn().mockResolvedValue({ id: 1 }),
  createSchedulesBatch: vi.fn().mockResolvedValue([]),
  assignTeacherToGroup: vi.fn().mockResolvedValue({}),
  syncGroupTeachers: (...args) => mockSyncGroupTeachers(...args),
  removeTeacherFromGroup: vi.fn().mockResolvedValue({}),
  createAgeCategory: vi.fn().mockResolvedValue({ id: 1 }),
  updateAgeCategory: vi.fn().mockResolvedValue({ id: 1 }),
  deleteAgeCategory: vi.fn().mockResolvedValue({}),
  createStudent: vi.fn().mockResolvedValue({ id: 1 }),
  updateStudent: vi.fn().mockResolvedValue({ id: 1 }),
  deactivateStudent: vi.fn().mockResolvedValue({}),
  activateStudent: vi.fn().mockResolvedValue({}),
  deleteStudent: vi.fn().mockResolvedValue({}),
  generateStudentCredential: vi.fn().mockResolvedValue({ qrCredential: 'QR-1' }),
  generateStudentUser: vi.fn().mockResolvedValue({ message: 'OK' }),
  getNextStudentMatricula: vi.fn().mockResolvedValue({ matricula: 'ALU-2026-0099' }),
  createEnrollment: vi.fn().mockResolvedValue({ id: 1 }),
  createEnrollmentsBatch: vi.fn().mockResolvedValue([]),
  deactivateEnrollment: vi.fn().mockResolvedValue({}),
  deleteEnrollment: vi.fn().mockResolvedValue({}),
  downloadStudentsImportTemplate: (...args) => mockDownloadStudentsImportTemplate(...args),
  importStudentsFile: (...args) => mockImportStudentsFile(...args)
}))

import MultiTeacherPicker from '../talleres/components/MultiTeacherPicker.vue'
import GrupoDetalleModal from '../talleres/components/GrupoDetalleModal.vue'
import AlumnoImportModal from '../alumnos/components/AlumnoImportModal.vue'
import CategoriaModal from '../talleres/components/CategoriaModal.vue'
import AdminTalleresView from '../talleres/views/AdminTalleresView.vue'
import AdminInscripcionesView from '../inscripciones/views/AdminInscripcionesView.vue'
import AdminAlumnosView from '../alumnos/views/AdminAlumnosView.vue'

describe('SIGEC Tlaxiaco — Nuevas funcionalidades (4 requerimientos)', () => {
  beforeEach(() => {
    vi.clearAllMocks()

    mockAdminData.docentes = [
      { id: 1, nombre: 'Elena', apellidoPaterno: 'Mendez', especialidad: 'Violín' },
      { id: 2, nombre: 'Carlos', apellidoPaterno: 'Rojas', especialidad: 'Cello' },
      { id: 3, nombre: 'Sofia', apellidoPaterno: 'Vega', especialidad: 'Piano' },
      { id: 4, nombre: 'Marco', apellidoPaterno: 'Luna', especialidad: 'Percusión' }
    ]
    mockAdminData.categorias = [
      { id: 1, nombre: 'Juvenil', edadMinima: 12, edadMaxima: 17 }
    ]
    mockAdminData.cursos = [
      { id: 10, nombre: 'Orquesta Sinfónica' }
    ]
    mockAdminData.ofertas = [
      { id: 20, cursoId: 10, tipo: 'SEMESTRAL 2026-A', fechaInicio: '2026-02-01', fechaFin: '2026-07-01' }
    ]
    mockAdminData.grupos = [
      {
        id: 100,
        ofertaId: 20,
        categoriaId: 1,
        nombreGrupo: 'Grupo Ensamble A',
        docenteIds: [1, 2, 3],
        docentes: [
          { id: 1, nombreCompleto: 'Elena Mendez', especialidad: 'Violín' },
          { id: 2, nombreCompleto: 'Carlos Rojas', especialidad: 'Cello' },
          { id: 3, nombreCompleto: 'Sofia Vega', especialidad: 'Piano' }
        ]
      }
    ]
    mockAdminData.horarios = [
      { id: 50, grupoId: 100, dia: 'TUESDAY', horaInicio: '16:00:00', horaFin: '18:00:00' }
    ]
    mockAdminData.alumnos = [
      {
        id: 500,
        matricula: 'ALU-2026-0001',
        nombre: 'Diego',
        apellidoPaterno: 'Salazar',
        apellidoMaterno: 'Cruz',
        estado: 'ACTIVO'
      }
    ]
    mockAdminData.inscripciones = [
      {
        id: 900,
        alumnoId: 500,
        grupoId: 100,
        estado: 'ACTIVA',
        fechaInscripcion: '2026-02-05'
      }
    ]
    mockAdminData.asignacionesDocentes = []

    mockGetGroupDetail.mockResolvedValue({
      id: 100,
      nombreGrupo: 'Grupo Ensamble A',
      tallerNombre: 'Orquesta Sinfónica',
      cicloTipo: 'SEMESTRAL 2026-A',
      cicloFechaInicio: '2026-02-01',
      cicloFechaFin: '2026-07-01',
      categoriaNombre: 'Juvenil',
      edadMinima: 12,
      edadMaxima: 17,
      docentes: [
        { id: 1, nombreCompleto: 'Elena Mendez', especialidad: 'Violín' },
        { id: 2, nombreCompleto: 'Carlos Rojas', especialidad: 'Cello' },
        { id: 3, nombreCompleto: 'Sofia Vega', especialidad: 'Piano' }
      ],
      horarios: [
        { id: 50, dia: 'TUESDAY', horaInicio: '16:00:00', horaFin: '18:00:00' }
      ],
      alumnos: [
        {
          inscripcionId: 900,
          alumnoId: 500,
          matricula: 'ALU-2026-0001',
          nombreCompleto: 'Diego Salazar Cruz',
          estado: 'ACTIVA'
        }
      ]
    })

    mockDownloadStudentsImportTemplate.mockResolvedValue({
      blob: new Blob(['nombres,apellido_paterno'], { type: 'text/csv' }),
      filename: 'plantilla_alumnos_sigec.csv'
    })

    mockImportStudentsFile.mockResolvedValue({
      totalFilas: 3,
      importados: 2,
      erroresCount: 1,
      alumnosCreados: [
        { fila: 2, matricula: 'ALU-2026-0010', nombreCompleto: 'Ana Lopez', estado: 'ACTIVO' },
        { fila: 3, matricula: 'ALU-2026-0011', nombreCompleto: 'Luis Diaz', estado: 'ACTIVO' }
      ],
      errores: [
        { fila: 4, nombreReferencia: 'Duplicado', motivo: 'CURP duplicada en el sistema.' }
      ]
    })
  })

  it('1. MultiTeacherPicker permite agregar 3+ docentes, evita duplicados y permite quitarlos', async () => {
    const wrapper = mount(MultiTeacherPicker, {
      props: {
        modelValue: [1, 2],
        docentes: mockAdminData.docentes
      }
    })

    // Solo docentes 3 y 4 deben aparecer en el selector (1 y 2 ya están asignados -> evita duplicados)
    const optionValues = wrapper.findAll('select option').map(o => o.element.value)
    expect(optionValues).not.toContain('1')
    expect(optionValues).not.toContain('2')
    expect(optionValues).toContain('3')
    expect(optionValues).toContain('4')

    // Agregar 3er docente
    await wrapper.find('select').setValue('3')
    await wrapper.find('.picker-add-btn').trigger('click')

    expect(wrapper.emitted('update:modelValue')[0][0]).toEqual([1, 2, 3])

    // Quitar docente #1
    await wrapper.findAll('.chip-remove-btn')[0].trigger('click')
    expect(wrapper.emitted('update:modelValue')[1][0]).toEqual([2])
  })

  it('2A. Talleres muestra los 3 docentes asignados y abre "Ver Grupo" con docentes y alumnos', async () => {
    const wrapper = mount(AdminTalleresView, {
      global: {
        stubs: { Teleport: true }
      }
    })

    expect(wrapper.text()).toContain('Elena Mendez')
    expect(wrapper.text()).toContain('Carlos Rojas')
    expect(wrapper.text()).toContain('Sofia Vega')

    const verGrupoBtn = wrapper.find('.btn-ver-grupo')
    expect(verGrupoBtn.exists()).toBe(true)
    await verGrupoBtn.trigger('click')
    await flushPromises()

    expect(mockGetGroupDetail).toHaveBeenCalledWith(100)
    expect(wrapper.text()).toContain('Orquesta Sinfónica')
    expect(wrapper.text()).toContain('Grupo Ensamble A')
    expect(wrapper.text()).toContain('ALU-2026-0001')
    expect(wrapper.text()).toContain('Diego Salazar Cruz')
  })

  it('2B. Inscripciones ofrece acceso rápido "Ver Grupo" en tabla y barra superior', async () => {
    const wrapper = mount(AdminInscripcionesView, {
      global: {
        stubs: { Teleport: true }
      }
    })

    expect(wrapper.find('.quick-group-inspector-bar').exists()).toBe(true)
    const rowVerGrupoBtn = wrapper.find('.view-group-pill')
    expect(rowVerGrupoBtn.exists()).toBe(true)

    await rowVerGrupoBtn.trigger('click')
    await flushPromises()

    expect(mockGetGroupDetail).toHaveBeenCalledWith(100)
    expect(wrapper.findComponent(GrupoDetalleModal).props('show')).toBe(true)
  })

  it('3. Gestión de Alumnos integra "Importar Excel / CSV", descarga plantilla y muestra resumen parcial', async () => {
    const wrapper = mount(AdminAlumnosView, {
      global: {
        stubs: { Teleport: true }
      }
    })

    const importBtn = wrapper.find('.import-excel-btn')
    expect(importBtn.exists()).toBe(true)
    expect(importBtn.text()).toContain('Importar Excel / CSV')

    const modalWrapper = mount(AlumnoImportModal, {
      props: { show: true },
      global: {
        stubs: { Teleport: true }
      }
    })

    // Verifica columnas requeridas visibles
    for (const col of ['nombres', 'apellido_paterno', 'apellido_materno', 'fecha_nacimiento', 'curp', 'correo', 'telefono', 'direccion']) {
      expect(modalWrapper.text()).toContain(col)
    }

    // Simular carga de archivo CSV e importación
    const file = new File(['nombres,apellido_paterno\nAna,Lopez'], 'alumnos.csv', { type: 'text/csv' })
    const input = modalWrapper.find('input[type="file"]')
    Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
    await input.trigger('change')

    await modalWrapper.find('.modal-footer .btn-primary').trigger('click')
    await flushPromises()

    expect(mockImportStudentsFile).toHaveBeenCalledTimes(1)
    expect(modalWrapper.text()).toContain('ALU-2026-0010')
    expect(modalWrapper.text()).toContain('CURP duplicada en el sistema.')
    expect(modalWrapper.emitted('imported')).toBeTruthy()
  })

  it('4. CategoriaModal aplica inputs estilizados uniformes y valida rangos de edad', async () => {
    const wrapper = mount(CategoriaModal, {
      props: {
        show: true,
        categorias: mockAdminData.categorias
      }
    })

    const nombreInput = wrapper.find('#cat-nombre')
    const minInput = wrapper.find('#cat-min')
    const maxInput = wrapper.find('#cat-max')
    expect(nombreInput.exists()).toBe(true)
    expect(minInput.exists()).toBe(true)
    expect(maxInput.exists()).toBe(true)

    // Intentar enviar rango inválido (min > max)
    await nombreInput.setValue('Prueba')
    await minInput.setValue('25')
    await maxInput.setValue('10')
    await wrapper.find('form.add-category-card').trigger('submit')

    expect(wrapper.text()).toContain('La edad máxima debe ser mayor o igual a la edad mínima.')
    expect(wrapper.emitted('create')).toBeFalsy()
  })
})
