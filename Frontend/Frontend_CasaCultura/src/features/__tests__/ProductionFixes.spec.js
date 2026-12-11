import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { reactive } from 'vue'

import {
  extractMediaUrl,
  resolveMediaUrl,
  formatAgeCategoryLabel
} from '../../utils/mediaUrl.js'
import {
  prioritizeVideoDevices,
  pickPreferredVideoDevice,
  isVirtualCameraLabel
} from '../../utils/cameraSelector.js'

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

const mockToast = reactive({
  show: false,
  message: '',
  type: 'success'
})

const mockShowToast = vi.fn((message, type = 'success') => {
  mockToast.show = true
  mockToast.message = message
  mockToast.type = type
})

const mockLoadAllData = vi.fn().mockResolvedValue(mockAdminData)
const mockConfirmAction = vi.fn().mockResolvedValue(true)

vi.mock('../admin/composables/useAdminData.js', () => ({
  useAdminData: () => ({
    data: mockAdminData,
    toast: mockToast,
    showToast: mockShowToast,
    loadAllData: mockLoadAllData,
    exportToCsv: vi.fn()
  })
}))

vi.mock('../../composables/useConfirmDialog.js', () => ({
  confirmAction: (...args) => mockConfirmAction(...args)
}))

const mockUpdateCourse = vi.fn()
const mockUpdateOffer = vi.fn()
const mockCreateOffer = vi.fn()
const mockCreateAgeCategory = vi.fn()
const mockUpdateAgeCategory = vi.fn()
const mockDeleteAgeCategory = vi.fn()
const mockUploadStudentPhoto = vi.fn()

vi.mock('../../services/superAdminService.js', () => ({
  createCourse: vi.fn().mockResolvedValue({ id: 10 }),
  updateCourse: (...args) => mockUpdateCourse(...args),
  createOffer: (...args) => mockCreateOffer(...args),
  updateOffer: (...args) => mockUpdateOffer(...args),
  createGroup: vi.fn().mockResolvedValue({ id: 20 }),
  updateGroup: vi.fn().mockResolvedValue({ id: 20 }),
  getGroupDetail: vi.fn().mockResolvedValue({ id: 20, docentes: [], alumnos: [], horarios: [] }),
  createSchedule: vi.fn().mockResolvedValue({ id: 30 }),
  createSchedulesBatch: vi.fn().mockResolvedValue([]),
  assignTeacherToGroup: vi.fn().mockResolvedValue({}),
  syncGroupTeachers: vi.fn().mockResolvedValue([]),
  removeTeacherFromGroup: vi.fn().mockResolvedValue({}),
  createAgeCategory: (...args) => mockCreateAgeCategory(...args),
  updateAgeCategory: (...args) => mockUpdateAgeCategory(...args),
  deleteAgeCategory: (...args) => mockDeleteAgeCategory(...args),
  getNextStudentMatricula: vi.fn().mockRejectedValue(new Error('offline-test'))
}))

vi.mock('../../services/archivoService.js', () => ({
  uploadStudentPhoto: (...args) => mockUploadStudentPhoto(...args),
  uploadTeacherPhoto: vi.fn().mockResolvedValue({ url: '/uploads/fotos/docentes/doc.webp' }),
  uploadUserPhoto: vi.fn().mockResolvedValue({ url: '/uploads/fotos/usuarios/usr.webp' })
}))

vi.mock('../../utils/imageCompressor.js', () => ({
  convertToWebP: vi.fn().mockResolvedValue({
    file: new File(['webp'], 'foto_alumno.webp', { type: 'image/webp' }),
    compressedSize: 12000,
    previewUrl: 'blob:preview'
  })
}))

import AlumnoFormModal from '../alumnos/components/AlumnoFormModal.vue'
import CategoriaModal from '../talleres/components/CategoriaModal.vue'
import AdminTalleresView from '../talleres/views/AdminTalleresView.vue'

describe('Correcciones de producción SIGEC Tlaxiaco (4 incidencias)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockToast.show = false
    mockToast.message = ''
    mockToast.type = 'success'
    mockUpdateCourse.mockResolvedValue({ id: 1, nombre: 'Danza Folklórica' })
    mockUpdateOffer.mockResolvedValue({ id: 11, fechaInicio: '2026-08-01', fechaFin: '2026-12-15' })
    mockCreateOffer.mockResolvedValue({ id: 12 })
    mockCreateAgeCategory.mockResolvedValue({ id: 3, nombre: 'Adultos', edadMinima: 18, edadMaxima: 60 })
    mockUpdateAgeCategory.mockResolvedValue({ id: 1, nombre: 'Infantil', edadMinima: 6, edadMaxima: 12 })
    mockDeleteAgeCategory.mockResolvedValue({})
    mockUploadStudentPhoto.mockResolvedValue({ url: '/uploads/fotos/alumnos/foto_test.webp' })

    mockAdminData.cursos = [
      { id: 1, nombre: 'Danza Folklórica' }
    ]
    mockAdminData.ofertas = [
      { id: 11, cursoId: 1, tipo: 'SEMESTRAL 2026-A', fechaInicio: '2026-02-01', fechaFin: '2026-07-01' }
    ]
    mockAdminData.grupos = []
    mockAdminData.categorias = [
      { id: 1, nombre: 'Infantil', edadMinima: 6, edadMaxima: 12 },
      { id: 2, nombre: 'Juvenil', edadMinima: 13, edadMaxima: 17 }
    ]
    mockAdminData.docentes = []
    mockAdminData.horarios = []
    mockAdminData.inscripciones = []
    mockAdminData.asignacionesDocentes = []
  })

  it('1. Normaliza URLs de fotografías de alumnos (elimina localhost:8080 y extrae url desde objeto { url, preview })', () => {
    expect(extractMediaUrl({ url: '/uploads/fotos/alumnos/a.webp', preview: 'blob:1' })).toBe('/uploads/fotos/alumnos/a.webp')
    expect(resolveMediaUrl('http://localhost:8080/uploads/fotos/alumnos/a.webp')).toBe('/uploads/fotos/alumnos/a.webp')
    expect(resolveMediaUrl('/uploads/fotos/alumnos/a.webp')).toBe('/uploads/fotos/alumnos/a.webp')
    expect(resolveMediaUrl({ url: 'http://127.0.0.1:8080/uploads/fotos/alumnos/b.jpg' })).toBe('/uploads/fotos/alumnos/b.jpg')
    expect(resolveMediaUrl('[object Object]')).toBe('')
  })

  it('1b y 2b. AlumnoFormModal resuelve foto normalizada y permite subir archivo directo sin abrir permisos de cámara', async () => {
    const wrapper = mount(AlumnoFormModal, {
      props: {
        show: true,
        editingId: 5,
        initialData: {
          id: 5,
          nombre: 'Lucía',
          apellidoPaterno: 'Mendoza',
          matricula: 'ALU-2026-0005',
          fotoUrl: 'http://localhost:8080/uploads/fotos/alumnos/lucia.webp'
        }
      }
    })

    await flushPromises()
    const img = wrapper.find('img.photo-preview-img')
    expect(img.exists()).toBe(true)
    expect(img.attributes('src')).toBe('/uploads/fotos/alumnos/lucia.webp')

    // Debe existir un input[type="file"][accept="image/*"] directo y botón "Subir imagen"
    const fileInput = wrapper.find('input[type="file"][accept="image/*"]')
    expect(fileInput.exists()).toBe(true)
    expect(wrapper.text()).toContain('Subir imagen')
    expect(wrapper.text()).toContain('Usar cámara')

    // Simular subida directa de archivo sin invocar open-camera
    const mockFile = new File(['abc'], 'foto.jpg', { type: 'image/jpeg' })
    Object.defineProperty(fileInput.element, 'files', { value: [mockFile] })
    await fileInput.trigger('change')
    await flushPromises()

    expect(mockUploadStudentPhoto).toHaveBeenCalledTimes(1)
    expect(wrapper.emitted('open-camera')).toBeFalsy()
    expect(wrapper.emitted('photo-uploaded')?.[0]).toEqual(['/uploads/fotos/alumnos/foto_test.webp'])
    expect(wrapper.find('img.photo-preview-img').attributes('src')).toBe('/uploads/fotos/alumnos/foto_test.webp')
  })

  it('2. Prioriza cámaras físicas/integradas y relega "Enlace a Windows / Phone Link" al final como fallback', () => {
    const devices = [
      { kind: 'videoinput', deviceId: 'virtual-1', label: 'Windows Virtual Camera (Phone Link)' },
      { kind: 'videoinput', deviceId: 'virtual-2', label: 'Enlace a Windows - Samsung' },
      { kind: 'videoinput', deviceId: 'physical-1', label: 'Integrated Webcam HD (04f2:b6d9)' },
      { kind: 'audioinput', deviceId: 'mic-1', label: 'Microphone Array' }
    ]

    expect(isVirtualCameraLabel('Enlace a Windows')).toBe(true)
    expect(isVirtualCameraLabel('Phone Link Camera')).toBe(true)
    expect(isVirtualCameraLabel('Integrated Webcam HD')).toBe(false)

    const prioritized = prioritizeVideoDevices(devices)
    expect(prioritized).toHaveLength(3)
    expect(prioritized[0].deviceId).toBe('physical-1')
    expect(pickPreferredVideoDevice(devices)?.deviceId).toBe('physical-1')

    // Fallback: si únicamente existe Phone Link, se selecciona esa cámara
    const onlyVirtual = [
      { kind: 'videoinput', deviceId: 'virtual-1', label: 'Enlace Móvil (Phone Link)' }
    ]
    expect(pickPreferredVideoDevice(onlyVirtual)?.deviceId).toBe('virtual-1')
  })

  it('3. AdminTalleresView importa y ejecuta updateOffer al guardar cambios de fechas del taller sin ReferenceError', async () => {
    const wrapper = mount(AdminTalleresView, {
      global: {
        stubs: {
          TallerStatsBanner: true,
          TallerTreeView: {
            template: '<button class="trigger-edit" @click="$emit(\'edit-course\', courses[0])">Editar</button>',
            props: ['courses']
          },
          TallerWizardModal: true,
          DirectGroupModal: true,
          ScheduleGroupModal: true,
          AssignTeacherGroupModal: true,
          CategoriaModal: true
        }
      }
    })

    await wrapper.find('.trigger-edit').trigger('click')
    await flushPromises()

    // Modificar fechas en CursoEditModal y enviar formulario
    const dateInputs = wrapper.findAll('input[type="date"]')
    expect(dateInputs.length).toBeGreaterThanOrEqual(2)
    await dateInputs[0].setValue('2026-08-10')
    await dateInputs[1].setValue('2026-12-18')

    await wrapper.find('form').trigger('submit.prevent')
    await flushPromises()

    expect(mockUpdateCourse).toHaveBeenCalledWith(1, { nombre: 'Danza Folklórica' })
    expect(mockUpdateOffer).toHaveBeenCalledWith(11, expect.objectContaining({
      cursoId: 1,
      fechaInicio: '2026-08-10',
      fechaFin: '2026-12-18'
    }))
    expect(mockShowToast).toHaveBeenCalledWith('¡Características del taller actualizadas exitosamente!')
  })

  it('4. Categorías de Edad formatean rango correctamente y soportan crear, editar y eliminar en CategoriaModal', async () => {
    expect(formatAgeCategoryLabel({ nombre: 'Infantil', edadMinima: 6, edadMaxima: 12 })).toBe('Infantil (6 - 12 años)')
    expect(formatAgeCategoryLabel({ nombre: 'General' })).toBe('General')
    expect(formatAgeCategoryLabel({ nombre: 'Infantil', edadMinima: null, edadMaxima: null })).toBe('Infantil')

    const wrapper = mount(CategoriaModal, {
      props: {
        show: true,
        categorias: [
          { id: 1, nombre: 'Infantil', edadMinima: 6, edadMaxima: 12 },
          { id: 2, nombre: 'Juvenil', edadMinima: 13, edadMaxima: 17 }
        ]
      }
    })

    expect(wrapper.text()).toContain('Categorías Disponibles (2)')
    expect(wrapper.text()).toContain('Infantil (6 - 12 años)')
    expect(wrapper.text()).toContain('Juvenil (13 - 17 años)')

    // Validación: edad mínima > edad máxima
    await wrapper.find('#cat-nombre').setValue('Adultos')
    await wrapper.find('#cat-min').setValue('40')
    await wrapper.find('#cat-max').setValue('20')
    await wrapper.find('form').trigger('submit.prevent')
    expect(wrapper.text()).toContain('La edad máxima debe ser mayor o igual a la edad mínima.')
    expect(wrapper.emitted('create')).toBeFalsy()

    // Creación válida
    await wrapper.find('#cat-min').setValue('18')
    await wrapper.find('#cat-max').setValue('60')
    await wrapper.find('form').trigger('submit.prevent')
    expect(wrapper.emitted('create')?.[0]).toEqual([{ nombre: 'Adultos', edadMinima: 18, edadMaxima: 60 }])

    // Edición desde chip
    const editButtons = wrapper.findAll('.chip-edit-btn')
    await editButtons[0].trigger('click')
    expect(wrapper.find('#cat-nombre').element.value).toBe('Infantil')
    await wrapper.find('#cat-max').setValue('11')
    await wrapper.find('form').trigger('submit.prevent')
    expect(wrapper.emitted('update')?.[0]).toEqual([{ id: 1, nombre: 'Infantil', edadMinima: 6, edadMaxima: 11 }])

    // Eliminación con confirmación
    const deleteButtons = wrapper.findAll('.chip-delete-btn')
    await deleteButtons[1].trigger('click')
    await flushPromises()
    expect(mockConfirmAction).toHaveBeenCalledTimes(1)
    expect(wrapper.emitted('delete')?.[0]?.[0]).toEqual({ id: 2, nombre: 'Juvenil', edadMinima: 13, edadMaxima: 17 })
  })
})
