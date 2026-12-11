import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import SupervisorCredentialsTab from '../components/SupervisorCredentialsTab.vue'
import SupervisorDiplomasTab from '../components/SupervisorDiplomasTab.vue'
import BatchCredentialsPrintModal from '../components/BatchCredentialsPrintModal.vue'
import DiplomaPrintModal from '../components/DiplomaPrintModal.vue'
import {
  useDocumentTemplates,
  validateTemplateFile
} from '../composables/useDocumentTemplates.js'
import {
  buildCredentialsPrintDocument,
  buildDiplomaPrintDocument
} from '../../../utils/printDocument.js'

vi.mock('../../../services/superAdminService.js', () => ({
  getInstitutionConfig: vi.fn(),
  uploadDocumentTemplate: vi.fn(),
  resetDocumentTemplate: vi.fn()
}))

import {
  getInstitutionConfig,
  uploadDocumentTemplate,
  resetDocumentTemplate
} from '../../../services/superAdminService.js'

const sampleStudents = [
  { id: 1, nombre: 'María', apellidoPaterno: 'López', matricula: 'ALU-2026-0001', correo: 'maria@test.mx' },
  { id: 2, nombre: 'Carlos', apellidoPaterno: 'Méndez', matricula: 'ALU-2026-0002', correo: 'carlos@test.mx' },
  { id: 3, nombre: 'Sofía', apellidoPaterno: 'Ruiz', matricula: 'ALU-2026-0003', correo: 'sofia@test.mx' },
  { id: 4, nombre: 'Diego', apellidoPaterno: 'Ortiz', matricula: 'ALU-2026-0004', correo: 'diego@test.mx' }
]

const sampleCourses = [
  { id: 10, nombre: 'Pintura y Dibujo' },
  { id: 11, nombre: 'Danza Folklórica' }
]

const sampleGroups = [
  { id: 100, cursoId: 10, nombre: 'Grupo A' }
]

const sampleEnrollments = [
  { id: 500, alumnoId: 1, grupoId: 100, estado: 'ACTIVA' }
]

describe('Permisos, Selección Individual e Impresión Aislada de Credenciales y Diplomas', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    useDocumentTemplates().resetLocalState()
    getInstitutionConfig.mockResolvedValue({
      credencialPlantillaUrl: null,
      diplomaPlantillaUrl: null
    })
  })

  it('oculta todos los controles de diseño al Supervisor pero muestra el diseño activo del Super Admin', async () => {
    getInstitutionConfig.mockResolvedValue({
      credencialPlantillaUrl: '/uploads/plantillas/credencial/activo.png',
      diplomaPlantillaUrl: '/uploads/plantillas/diploma/activo-diploma.webp'
    })

    // 1. Tabs de Supervisor
    const credTab = mount(SupervisorCredentialsTab, {
      props: { alumnos: sampleStudents, canManageDesign: false }
    })
    expect(credTab.text()).not.toContain('Requisitos para Subir Diseños')

    const dipTab = mount(SupervisorDiplomasTab, {
      props: {
        alumnos: sampleStudents,
        cursos: sampleCourses,
        grupos: sampleGroups,
        inscripciones: sampleEnrollments,
        canManageDesign: false
      }
    })
    expect(dipTab.text()).not.toContain('Requisitos para Subir Diseños')

    // 2. Modal de Credenciales para Supervisor
    const credModal = mount(BatchCredentialsPrintModal, {
      props: { show: true, alumnos: sampleStudents, canManageDesign: false }
    })
    await flushPromises()
    expect(credModal.find('[data-testid="credential-design-controls"]').exists()).toBe(false)
    expect(credModal.text()).not.toContain('Subir Diseño Propio')
    expect(credModal.text()).not.toContain('Cambiar Diseño')
    // Renderiza la imagen de fondo activa configurada por Super Admin
    const cardBgImg = credModal.find('img.card-bg-img')
    expect(cardBgImg.exists()).toBe(true)
    expect(cardBgImg.attributes('src')).toContain('/uploads/plantillas/credencial/activo.png')

    // 3. Modal de Diplomas para Supervisor
    const dipModal = mount(DiplomaPrintModal, {
      props: {
        show: true,
        alumnos: sampleStudents,
        cursos: sampleCourses,
        canManageDesign: false
      }
    })
    await flushPromises()
    expect(dipModal.find('[data-testid="diploma-design-controls"]').exists()).toBe(false)
    expect(dipModal.text()).not.toContain('Subir Diseño Propio')
    expect(dipModal.text()).not.toContain('Cambiar Diseño')
    const dipBgImg = dipModal.find('img.diploma-bg-img')
    expect(dipBgImg.exists()).toBe(true)
    expect(dipBgImg.attributes('src')).toContain('/uploads/plantillas/diploma/activo-diploma.webp')
  })

  it('permite al Super Admin subir, reemplazar y restablecer diseños personalizados', async () => {
    uploadDocumentTemplate
      .mockResolvedValueOnce({
        credencialPlantillaUrl: '/uploads/plantillas/credencial/v1.png',
        diplomaPlantillaUrl: null
      })
      .mockResolvedValueOnce({
        credencialPlantillaUrl: '/uploads/plantillas/credencial/v2.webp',
        diplomaPlantillaUrl: null
      })
    resetDocumentTemplate.mockResolvedValue({
      credencialPlantillaUrl: null,
      diplomaPlantillaUrl: null
    })

    const credTab = mount(SupervisorCredentialsTab, {
      props: { alumnos: sampleStudents, canManageDesign: true }
    })
    expect(credTab.text()).toContain('Requisitos para Subir Diseños')

    const modal = mount(BatchCredentialsPrintModal, {
      props: { show: true, alumnos: sampleStudents, canManageDesign: true }
    })
    await flushPromises()
    expect(modal.find('[data-testid="credential-design-controls"]').exists()).toBe(true)

    const { uploadTemplate, resetTemplate } = useDocumentTemplates()
    const file1 = new File(['png'], 'design1.png', { type: 'image/png' })
    const file2 = new File(['webp'], 'design2.webp', { type: 'image/webp' })

    await uploadTemplate('credencial', file1)
    await flushPromises()
    expect(modal.find('img.card-bg-img').attributes('src')).toContain('/uploads/plantillas/credencial/v1.png')

    await uploadTemplate('credencial', file2)
    await flushPromises()
    expect(modal.find('img.card-bg-img').attributes('src')).toContain('/uploads/plantillas/credencial/v2.webp')

    await resetTemplate('credencial')
    await flushPromises()
    expect(modal.find('img.card-bg-img').exists()).toBe(false)
  })

  it('valida tipo de archivo y tamaño máximo para credenciales (5 MB) y diplomas (10 MB)', () => {
    const badFile = new File(['%PDF'], 'doc.pdf', { type: 'application/pdf' })
    expect(validateTemplateFile(badFile, 'credencial').valid).toBe(false)

    const bigCred = { type: 'image/png', size: 6 * 1024 * 1024 }
    expect(validateTemplateFile(bigCred, 'credencial').valid).toBe(false)
    expect(validateTemplateFile(bigCred, 'diploma').valid).toBe(true)

    const tooBigDip = { type: 'image/webp', size: 11 * 1024 * 1024 }
    expect(validateTemplateFile(tooBigDip, 'diploma').valid).toBe(false)
  })

  it('permite selección individual, deseleccionar todos, filtrar por matrícula y abrir 1 alumno desde la tabla', async () => {
    const tab = mount(SupervisorCredentialsTab, {
      props: { alumnos: sampleStudents, canManageDesign: false }
    })

    // Abrir impresión individual desde la fila del 2do alumno
    const rowPrintBtns = tab.findAll('.btn-print-row')
    expect(rowPrintBtns.length).toBe(4)
    await rowPrintBtns[1].trigger('click')
    await flushPromises()

    const modal = tab.findComponent(BatchCredentialsPrintModal)
    expect(modal.props('show')).toBe(true)
    expect(modal.props('initialSelectedIds')).toEqual([2])
    expect(modal.find('[data-testid="selection-counter"]').text()).toContain('1 de 4 alumnos seleccionados')
    expect(modal.find('[data-testid="selection-counter"]').text()).toContain('1 hoja')
    expect(modal.findAll('.id-card').length).toBe(1)

    // Seleccionar todos y luego deseleccionar todos
    const selectAllBtn = modal.findAll('.btn-select-action')[0]
    const deselectAllBtn = modal.findAll('.btn-select-action')[1]
    await selectAllBtn.trigger('click')
    expect(modal.findAll('.id-card').length).toBe(4)

    await deselectAllBtn.trigger('click')
    expect(modal.findAll('.id-card').length).toBe(0)
    expect(modal.find('.print-action-btn').attributes('disabled')).toBeDefined()

    // Buscar por matrícula y seleccionar manualmente 1 checkbox
    await modal.find('.input-search-mini').setValue('ALU-2026-0003')
    const checkboxes = modal.findAll('input.student-checkbox')
    expect(checkboxes.length).toBe(1)
    await checkboxes[0].trigger('change')
    expect(modal.findAll('.id-card').length).toBe(1)
    expect(modal.find('.id-card').text()).toContain('Sofía Ruiz')
  })

  it('genera documento de impresión aislado para Credenciales Carta (2×4) y Oficio (2×5) con medidas exactas CR80 y sin hojas en blanco', () => {
    // 1 sola credencial en Carta -> conserva CR80 85.6mm x 54mm y 1 hoja limpia
    const singleCarta = buildCredentialsPrintDocument({
      pages: [[sampleStudents[0]]],
      paperSize: 'letter',
      selectedVigencia: 'Ciclo 2026-A',
      customBgUrl: 'https://example.com/custom-card.png',
      qrMap: { 1: 'data:image/png;base64,AAAA' }
    })

    expect(singleCarta.styles).toContain('@page { size: letter portrait; margin: 0; }')
    expect(singleCarta.styles).toContain('grid-template-columns: repeat(2, 85.6mm)')
    expect(singleCarta.styles).toContain('grid-template-rows: repeat(4, 54mm)')
    expect(singleCarta.styles).toContain('width: 85.6mm;')
    expect(singleCarta.styles).toContain('height: 54mm;')
    expect(singleCarta.styles).toContain('.printable-sheet:not(:last-child)')
    expect(singleCarta.styles).toContain('.printable-sheet:last-child')
    expect(singleCarta.bodyHtml).toContain('class="card-bg-img"')
    expect(singleCarta.bodyHtml).toContain('https://example.com/custom-card.png')
    expect(singleCarta.bodyHtml).not.toContain('Hoja 1 de')
    expect(singleCarta.bodyHtml).not.toContain('Deseleccionar')

    // Oficio 2x5
    const oficio = buildCredentialsPrintDocument({
      pages: [sampleStudents],
      paperSize: 'legal',
      selectedVigencia: 'Ciclo 2026-A',
      customBgUrl: '',
      qrMap: {}
    })

    expect(oficio.styles).toContain('@page { size: 215.9mm 340mm; margin: 0; }')
    expect(oficio.styles).toContain('grid-template-rows: repeat(5, 54mm)')
  })

  it('genera documento de impresión aislado para Diploma en 1 hoja Carta Horizontal (279.4mm × 215.9mm) sin cortes ni hojas extra', () => {
    const diplomaDoc = buildDiplomaPrintDocument({
      form: {
        tipoDocumento: 'DIPLOMA',
        nombreAlumno: 'María López',
        nombreCurso: 'Pintura y Dibujo',
        horasLectivas: '60 horas',
        ciclo: 'Ciclo Escolar 2026-A',
        lugarFecha: 'Tlaxiaco, Oaxaca',
        textoReconocimiento: 'Por acreditar satisfactoriamente:',
        firmante1Nombre: 'Dir. General',
        firmante1Cargo: 'Dirección',
        firmante2Nombre: 'Mtro. Juan',
        firmante2Cargo: 'Tallerista'
      },
      customBgUrl: 'https://example.com/diploma-bg.jpg',
      logoUrl: '/assets/logo-casa-cultura.png'
    })

    expect(diplomaDoc.styles).toContain('size: letter landscape;')
    expect(diplomaDoc.styles).toContain('width: 279.4mm;')
    expect(diplomaDoc.styles).toContain('height: 215.9mm;')
    expect(diplomaDoc.styles).toContain('page-break-after: avoid;')
    expect(diplomaDoc.bodyHtml).toContain('class="diploma-bg-img"')
    expect(diplomaDoc.bodyHtml).toContain('https://example.com/diploma-bg.jpg')
    expect(diplomaDoc.bodyHtml).toContain('María López')
    expect(diplomaDoc.bodyHtml).toContain('Pintura y Dibujo')
  })
})
