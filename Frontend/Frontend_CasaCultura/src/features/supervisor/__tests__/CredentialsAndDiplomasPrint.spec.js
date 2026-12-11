import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import SupervisorCredentialsTab from '../components/SupervisorCredentialsTab.vue'
import SupervisorDiplomasTab from '../components/SupervisorDiplomasTab.vue'
import BatchCredentialsPrintModal from '../components/BatchCredentialsPrintModal.vue'
import DiplomaPrintModal from '../components/DiplomaPrintModal.vue'
import {
  useDocumentTemplates,
  validateTemplateFile,
  isCurrentUserSuperAdmin
} from '../composables/useDocumentTemplates.js'
import {
  FACTORY_CREDENTIAL_TEMPLATE_DEFAULTS,
  FACTORY_DIPLOMA_TEMPLATE_DEFAULTS,
  getDefaultVigencia
} from '../constants/documentTemplateDefaults.js'
import { useToast } from '../../../composables/useToast.js'
import {
  buildCredentialsPrintDocument,
  buildDiplomaPrintDocument
} from '../../../utils/printDocument.js'

vi.mock('../../../services/superAdminService.js', () => ({
  getInstitutionConfig: vi.fn(),
  uploadDocumentTemplate: vi.fn(),
  resetDocumentTemplate: vi.fn()
}))

vi.mock('../../../composables/useConfirmDialog.js', () => ({
  confirmAction: vi.fn()
}))

import {
  getInstitutionConfig,
  uploadDocumentTemplate,
  resetDocumentTemplate
} from '../../../services/superAdminService.js'
import { confirmAction } from '../../../composables/useConfirmDialog.js'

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

function createMemoryStorage() {
  const store = new Map()
  return {
    getItem: (key) => (store.has(key) ? store.get(key) : null),
    setItem: (key, val) => store.set(key, String(val)),
    removeItem: (key) => store.delete(key),
    clear: () => store.clear()
  }
}

describe('Permisos, Selección Individual e Impresión Aislada de Credenciales y Diplomas', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    Object.defineProperty(window, 'localStorage', {
      value: createMemoryStorage(),
      configurable: true
    })
    Object.defineProperty(window, 'sessionStorage', {
      value: createMemoryStorage(),
      configurable: true
    })
    useToast().hideToast()
    useDocumentTemplates().resetLocalState()
    confirmAction.mockResolvedValue(true)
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

  it('restringe el botón "Restaurar diseño original" exclusivamente a SUPER_ADMIN (oculta a ADMIN y SUPERVISOR)', async () => {
    expect(isCurrentUserSuperAdmin()).toBe(false)

    // ADMIN no debe ser tratado como SUPER_ADMIN ni ver controles de reset
    window.localStorage.setItem('casa-cultura-user', JSON.stringify({ rol: { nombre: 'ADMIN' } }))
    expect(isCurrentUserSuperAdmin()).toBe(false)

    const credAdmin = mount(BatchCredentialsPrintModal, {
      props: { show: true, alumnos: sampleStudents, canManageDesign: true }
    })
    const dipAdmin = mount(DiplomaPrintModal, {
      props: { show: true, alumnos: sampleStudents, cursos: sampleCourses, canManageDesign: true }
    })
    await flushPromises()
    expect(credAdmin.find('[data-testid="reset-credential-design-btn"]').exists()).toBe(false)
    expect(dipAdmin.find('[data-testid="reset-diploma-design-btn"]').exists()).toBe(false)

    // SUPERVISOR tampoco ve los botones de reset
    window.localStorage.setItem('casa-cultura-user', JSON.stringify({ rol: { nombre: 'SUPERVISOR' } }))
    expect(isCurrentUserSuperAdmin()).toBe(false)

    const credSup = mount(BatchCredentialsPrintModal, {
      props: { show: true, alumnos: sampleStudents, canManageDesign: true }
    })
    const dipSup = mount(DiplomaPrintModal, {
      props: { show: true, alumnos: sampleStudents, cursos: sampleCourses, canManageDesign: true }
    })
    await flushPromises()
    expect(credSup.find('[data-testid="reset-credential-design-btn"]').exists()).toBe(false)
    expect(dipSup.find('[data-testid="reset-diploma-design-btn"]').exists()).toBe(false)

    // SUPER_ADMIN sí ve ambos botones claramente identificados
    window.localStorage.setItem('casa-cultura-user', JSON.stringify({ rol: { nombre: 'SUPER_ADMIN' } }))
    expect(isCurrentUserSuperAdmin()).toBe(true)

    const credSuper = mount(BatchCredentialsPrintModal, {
      props: { show: true, alumnos: sampleStudents, canManageDesign: true }
    })
    const dipSuper = mount(DiplomaPrintModal, {
      props: { show: true, alumnos: sampleStudents, cursos: sampleCourses, canManageDesign: true }
    })
    await flushPromises()
    expect(credSuper.find('[data-testid="reset-credential-design-btn"]').exists()).toBe(true)
    expect(credSuper.find('[data-testid="reset-credential-design-btn"]').text()).toContain('Restaurar diseño original')
    expect(dipSuper.find('[data-testid="reset-diploma-design-btn"]').exists()).toBe(true)
    expect(dipSuper.find('[data-testid="reset-diploma-design-btn"]').text()).toContain('Restaurar diseño original')
  })

  it('restaura el diseño original de Credencial tras confirmar sin afectar Diploma y muestra toast', async () => {
    window.localStorage.setItem('casa-cultura-user', JSON.stringify({ rol: { nombre: 'SUPER_ADMIN' } }))
    getInstitutionConfig.mockResolvedValue({
      credencialPlantillaUrl: '/uploads/plantillas/credencial/custom.png',
      diplomaPlantillaUrl: '/uploads/plantillas/diploma/intact-diploma.png'
    })
    resetDocumentTemplate.mockResolvedValue({
      credencialPlantillaUrl: null,
      diplomaPlantillaUrl: '/uploads/plantillas/diploma/intact-diploma.png'
    })

    const modal = mount(BatchCredentialsPrintModal, {
      props: { show: true, alumnos: sampleStudents, canManageDesign: true }
    })
    await flushPromises()

    // Modificar parámetros locales (tamaño Oficio y vigencia distinta)
    const segmentBtns = modal.findAll('.segment-btn')
    await segmentBtns[1].trigger('click') // Tamaño Oficio ('legal')
    await modal.find('.select-vigencia').setValue('Ciclo 2027-B')
    expect(modal.find('img.card-bg-img').exists()).toBe(true)

    // 1. Cancelar confirmación NO debe llamar al backend ni revertir cambios
    confirmAction.mockResolvedValueOnce(false)
    await modal.find('[data-testid="reset-credential-design-btn"]').trigger('click')
    await flushPromises()
    expect(confirmAction).toHaveBeenCalledTimes(1)
    expect(resetDocumentTemplate).not.toHaveBeenCalled()
    expect(modal.find('img.card-bg-img').exists()).toBe(true)
    expect(modal.find('.select-vigencia').element.value).toBe('Ciclo 2027-B')

    // 2. Confirmar restauración persiste en backend, restaura parámetros de fábrica, no toca Diploma y muestra toast
    confirmAction.mockResolvedValueOnce(true)
    await modal.find('[data-testid="reset-credential-design-btn"]').trigger('click')
    await flushPromises()

    expect(resetDocumentTemplate).toHaveBeenCalledWith('credencial')
    expect(modal.find('img.card-bg-img').exists()).toBe(false)
    expect(modal.find('.select-vigencia').element.value).toBe(getDefaultVigencia())
    expect(modal.findAll('.segment-btn')[0].classes()).toContain('active')
    expect(FACTORY_CREDENTIAL_TEMPLATE_DEFAULTS.paperSize).toBe('letter')

    // La plantilla de Diploma permanece intacta
    const { diplomaTemplateUrl } = useDocumentTemplates()
    expect(diplomaTemplateUrl.value).toContain('/uploads/plantillas/diploma/intact-diploma.png')

    // Toast de confirmación activo
    const { toast } = useToast()
    expect(toast.show).toBe(true)
    expect(toast.type).toBe('success')
    expect(toast.message).toContain('credencial restaurado')
  })

  it('restaura todos los parámetros originales de Diploma tras confirmar sin afectar Credencial y muestra toast', async () => {
    window.localStorage.setItem('casa-cultura-user', JSON.stringify({ rol: { nombre: 'SUPER_ADMIN' } }))
    getInstitutionConfig.mockResolvedValue({
      credencialPlantillaUrl: '/uploads/plantillas/credencial/intact-cred.png',
      diplomaPlantillaUrl: '/uploads/plantillas/diploma/custom-dip.png'
    })
    resetDocumentTemplate.mockResolvedValue({
      credencialPlantillaUrl: '/uploads/plantillas/credencial/intact-cred.png',
      diplomaPlantillaUrl: null
    })

    const modal = mount(DiplomaPrintModal, {
      props: {
        show: true,
        alumnos: sampleStudents,
        cursos: sampleCourses,
        initialData: { alumno: 'María López', taller: 'Pintura y Dibujo' },
        canManageDesign: true
      }
    })
    await flushPromises()

    // Modificar tipo de documento y textos personalizables del diploma
    const docTypeBtns = modal.findAll('.segmented-control button')
    await docTypeBtns[2].trigger('click') // CONSTANCIA
    const textInputs = modal.findAll('input.input-text')
    // Modificar firmantes y horas
    await textInputs[2].setValue('120 horas modificadas')
    await textInputs[6].setValue('Director Modificado')
    expect(modal.find('img.diploma-bg-img').exists()).toBe(true)

    // 1. Cancelar no ejecuta el reset
    confirmAction.mockResolvedValueOnce(false)
    await modal.find('[data-testid="reset-diploma-design-btn"]').trigger('click')
    await flushPromises()
    expect(resetDocumentTemplate).not.toHaveBeenCalled()
    expect(modal.find('img.diploma-bg-img').exists()).toBe(true)

    // 2. Confirmar restaura el diseño original de fábrica y persiste en backend
    confirmAction.mockResolvedValueOnce(true)
    await modal.find('[data-testid="reset-diploma-design-btn"]').trigger('click')
    await flushPromises()

    expect(resetDocumentTemplate).toHaveBeenCalledWith('diploma')
    expect(modal.find('img.diploma-bg-img').exists()).toBe(false)
    expect(modal.find('.diploma-doc-type h2').text()).toBe(FACTORY_DIPLOMA_TEMPLATE_DEFAULTS.tipoDocumento)
    expect(modal.text()).toContain(FACTORY_DIPLOMA_TEMPLATE_DEFAULTS.horasLectivas)
    expect(modal.text()).toContain(FACTORY_DIPLOMA_TEMPLATE_DEFAULTS.firmante1Nombre)
    expect(modal.text()).toContain(FACTORY_DIPLOMA_TEMPLATE_DEFAULTS.firmante2Nombre)
    expect(modal.text()).toContain(FACTORY_DIPLOMA_TEMPLATE_DEFAULTS.textoReconocimiento)

    // La plantilla de Credencial permanece intacta
    const { credencialTemplateUrl } = useDocumentTemplates()
    expect(credencialTemplateUrl.value).toContain('/uploads/plantillas/credencial/intact-cred.png')

    // Toast de confirmación activo
    const { toast } = useToast()
    expect(toast.show).toBe(true)
    expect(toast.type).toBe('success')
    expect(toast.message).toContain('diploma restaurado')
  })
})
