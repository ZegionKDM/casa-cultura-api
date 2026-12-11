import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import {
  calculateNextDocenteCodigo,
  formatTeacherUsername,
  calculateNextPaymentFolio,
  formatPaymentFolio
} from '../../../utils/matriculaGenerator.js'

const { getNextTeacherCodeMock, getNextPaymentFolioMock } = vi.hoisted(() => ({
  getNextTeacherCodeMock: vi.fn(),
  getNextPaymentFolioMock: vi.fn()
}))

vi.mock('../../../services/superAdminService.js', () => ({
  getNextTeacherCode: getNextTeacherCodeMock,
  getNextPaymentFolio: getNextPaymentFolioMock,
  getNextStudentMatricula: vi.fn().mockResolvedValue({ matricula: 'ALU-2026-0001' })
}))

import DocenteFormModal from '../components/DocenteFormModal.vue'
import PagoFormModal from '../../pagos/components/PagoFormModal.vue'
import PagoTable from '../../pagos/components/PagoTable.vue'

describe('Docentes and Pagos automatic identifiers', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getNextTeacherCodeMock.mockResolvedValue({ codigo: 'DOC-004' })
    getNextPaymentFolioMock.mockResolvedValue({ folio: 'PAG-2026-0005' })
  })

  it('calculates next free DOC-XXX code respecting both active and inactive teachers and reusing deleted gaps', () => {
    expect(calculateNextDocenteCodigo([])).toBe('DOC-001')

    const withInactive = [
      { id: 1, codigo: 'DOC-001', estado: 'ACTIVO' },
      { id: 2, codigo: 'DOC-002', estado: 'INACTIVO' },
      { id: 3, codigo: 'DOC-003', estado: 'ACTIVO' }
    ]
    expect(calculateNextDocenteCodigo(withInactive)).toBe('DOC-004')

    // Gap at DOC-002 after physical deletion -> reuses DOC-002 matching backend
    const withGap = [
      { id: 1, codigo: 'DOC-001', estado: 'ACTIVO' },
      { id: 3, codigo: 'DOC-003', estado: 'ACTIVO' }
    ]
    expect(calculateNextDocenteCodigo(withGap)).toBe('DOC-002')
  })

  it('formats teacher username consistently without accents or invalid chars', () => {
    expect(formatTeacherUsername({ nombre: 'José Ángel', apellidoPaterno: 'Peña' })).toBe('docente.jose.pena')
    expect(formatTeacherUsername({ nombre: 'María', apellidoPaterno: 'Hernández' })).toBe('docente.maria.hernandez')
  })

  it('calculates sequential payment folios PAG-YYYY-XXXX without resetting to 0001', () => {
    const existing = [
      { id: 1, referencia: 'PAG-2026-0001' },
      { id: 2, referencia: 'PAG-2026-0004' },
      { id: 3, referencia: 'PAG-2025-0099' }
    ]
    expect(calculateNextPaymentFolio(existing, 2026)).toBe('PAG-2026-0005')
    expect(calculateNextPaymentFolio([], 2026)).toBe('PAG-2026-0001')
    expect(formatPaymentFolio({ id: 7, referencia: 'PAG-2026-0012' })).toBe('PAG-2026-0012')
  })

  it('DocenteFormModal displays the real next teacher code and resets cleanly after editing', async () => {
    const docentes = [
      { id: 1, codigo: 'DOC-001', estado: 'ACTIVO' },
      { id: 2, codigo: 'DOC-002', estado: 'INACTIVO' },
      { id: 3, codigo: 'DOC-003', estado: 'ACTIVO' }
    ]

    const wrapper = mount(DocenteFormModal, {
      props: {
        show: true,
        editingId: null,
        initialData: {},
        docentes
      }
    })

    await flushPromises()

    const readonlyCodeInput = wrapper.find('input.input-readonly')
    expect(readonlyCodeInput.exists()).toBe(true)
    expect(readonlyCodeInput.element.value).toBe('DOC-004')
    expect(readonlyCodeInput.element.value).not.toContain('ej. DOC-001')

    // Switch to edit mode then back to create mode -> must not leak edited teacher's data
    await wrapper.setProps({
      editingId: 1,
      initialData: {
        id: 1,
        codigo: 'DOC-001',
        nombre: 'Elena',
        apellidoPaterno: 'Vargas',
        especialidad: 'Pintura',
        telefono: '9531234567',
        direccion: 'Calle 1',
        correo: 'elena@example.com'
      }
    })
    await flushPromises()
    expect(wrapper.find('input.input-readonly').element.value).toBe('DOC-001')

    await wrapper.setProps({
      editingId: null,
      initialData: { codigo: '', nombre: '', apellidoPaterno: '' }
    })
    await flushPromises()
    expect(wrapper.find('input.input-readonly').element.value).toBe('DOC-004')
  })

  it('PagoFormModal previews next consecutive folio synced with backend and PagoTable displays it', async () => {
    const year = new Date().getFullYear()
    getNextPaymentFolioMock.mockResolvedValue({ folio: `PAG-${year}-0006` })

    const wrapper = mount(PagoFormModal, {
      props: {
        show: true,
        pagos: [
          { id: 1, referencia: `PAG-${year}-0004` },
          { id: 2, referencia: `PAG-${year}-0005` }
        ],
        inscripciones: [
          { id: 10, alumnoId: 1, grupoId: 2, estado: 'ACTIVA', alumno: 'Ana Ruiz', matricula: 'ALU-2026-0001' }
        ],
        alumnos: [
          { id: 1, nombre: 'Ana', apellidoPaterno: 'Ruiz', matricula: 'ALU-2026-0001' }
        ]
      }
    })

    await flushPromises()

    const folioInput = wrapper.find('input[disabled][readonly]')
    expect(folioInput.exists()).toBe(true)
    expect(folioInput.element.value).toBe(`PAG-${year}-0006`)

    const tableWrapper = mount(PagoTable, {
      props: {
        pagos: [
          {
            id: 55,
            referencia: `PAG-${year}-0006`,
            alumno: 'Ana Ruiz',
            matricula: 'ALU-2026-0001',
            monto: 500,
            tipoPago: 'INSCRIPCION',
            periodo: 'Abril 2026',
            fechaPago: `${year}-04-10`,
            estado: 'PAGADO'
          }
        ]
      }
    })

    expect(tableWrapper.text()).toContain(`PAG-${year}-0006`)
  })
})
