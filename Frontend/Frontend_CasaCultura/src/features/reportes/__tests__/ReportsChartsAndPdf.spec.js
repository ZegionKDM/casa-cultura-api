import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { reactive } from 'vue'
import {
  getCurrentMexicoYear,
  getDynamicCicloEscolarLabel
} from '../../../utils/academicCycle.js'
import {
  buildPeriodWindow,
  computeFinancialSnapshot
} from '../../../utils/financialAnalytics.js'
import { buildInstitutionalReportPdfBytes } from '../../../utils/pdfReportBuilder.js'
import FinancialChartsSection from '../../../components/common/FinancialChartsSection.vue'
import AppTopbar from '../../../components/common/AppTopbar.vue'

// Mock router and services for full view tests
const pushMock = vi.fn()
vi.mock('vue-router', () => ({
  useRouter: () => ({ push: pushMock }),
  useRoute: () => ({ path: '/admin/reportes', meta: {} })
}))

const mockAdminState = reactive({
  usuarios: [],
  roles: [],
  alumnos: [
    { id: 1, nombre: 'Ana', apellidoPaterno: 'López', matricula: 'ALU-2026-0001', estado: 'ACTIVO' },
    { id: 2, nombre: 'Luis', apellidoPaterno: 'Pérez', matricula: 'ALU-2026-0002', estado: 'ACTIVO' }
  ],
  docentes: [
    { id: 10, nombre: 'Prof. Mario', apellidoPaterno: 'Díaz', especialidad: 'Danza', estado: 'ACTIVO' }
  ],
  cursos: [
    { id: 100, nombre: 'Danza Folklórica' },
    { id: 101, nombre: 'Guitarra Clásica' }
  ],
  ofertas: [
    { id: 200, cursoId: 100, cobraInscripcion: true, costoInscripcion: 300, costoMensualidad: 200 },
    { id: 201, cursoId: 101, cobraInscripcion: false, costoInscripcion: 0, costoMensualidad: 250 }
  ],
  grupos: [
    { id: 300, ofertaId: 200, nombreGrupo: 'Danza A' },
    { id: 301, ofertaId: 201, nombreGrupo: 'Guitarra A' }
  ],
  horarios: [],
  inscripciones: [
    { id: 400, alumnoId: 1, grupoId: 300, estado: 'ACTIVA', fechaInscripcion: '2026-01-10' },
    { id: 401, alumnoId: 2, grupoId: 301, estado: 'ACTIVA', fechaInscripcion: '2026-02-15' }
  ],
  asistencias: [
    { id: 500, inscripcionId: 400, fecha: '2026-01-20', estado: 'PRESENTE' },
    { id: 501, inscripcionId: 400, fecha: '2026-03-10', estado: 'RETARDO' },
    { id: 502, inscripcionId: 401, fecha: '2027-01-12', estado: 'PRESENTE' }
  ],
  pagos: [
    { id: 600, inscripcionId: 400, tipoPago: 'INSCRIPCION', monto: 300, estado: 'PAGADO', fechaPago: '2026-01-15' },
    { id: 601, inscripcionId: 400, tipoPago: 'MENSUALIDAD', monto: 200, estado: 'PAGADO', fechaPago: '2026-02-10' },
    { id: 602, inscripcionId: 401, tipoPago: 'MENSUALIDAD', monto: 1250, estado: 'PAGADO', fechaPago: '2027-01-08' },
    { id: 603, inscripcionId: 401, tipoPago: 'MENSUALIDAD', monto: 250, estado: 'PENDIENTE', fechaVencimiento: '2027-01-25' }
  ],
  categorias: []
})

const showToastMock = vi.fn()
const loadAllDataMock = vi.fn().mockResolvedValue(undefined)

vi.mock('../../admin/composables/useAdminData.js', () => ({
  useAdminData: () => ({
    data: mockAdminState,
    showToast: showToastMock,
    loadAllData: loadAllDataMock,
    exportToCsv: vi.fn()
  })
}))

const getAttendanceReportMock = vi.fn().mockResolvedValue({
  total: 2,
  presentes: 1,
  retardos: 1,
  faltas: 0
})

vi.mock('../../../services/superAdminService.js', () => ({
  getAttendanceReport: (...args) => getAttendanceReportMock(...args),
  createPayment: vi.fn(),
  updatePayment: vi.fn(),
  deletePayment: vi.fn(),
  updatePaymentStatus: vi.fn(),
  notifyAllAutomaticPayments: vi.fn(),
  notifyIndividualPayment: vi.fn(),
  notifyIndividualEnrollment: vi.fn()
}))

import AdminDashboardView from '../../dashboard/views/AdminDashboardView.vue'
import AdminPagosView from '../../pagos/views/AdminPagosView.vue'
import AdminReportesView from '../views/AdminReportesView.vue'

describe('Dashboard, Cobros y Reportes: Gráficas SVG, Periodos Históricos, Ciclo Dinámico y PDF', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('alinea exactamente cada nodo SVG <circle> con su etiqueta <text> del eje X y muestra tooltip interactivo', async () => {
    const refDate = new Date('2027-01-15T18:00:00Z')
    const wrapper = mount(FinancialChartsSection, {
      props: {
        cursos: mockAdminState.cursos,
        ofertas: mockAdminState.ofertas,
        grupos: mockAdminState.grupos,
        inscripciones: mockAdminState.inscripciones,
        pagos: mockAdminState.pagos,
        referenceDate: refDate
      }
    })

    const circles = wrapper.findAll('circle[data-month-key]')
    const labels = wrapper.findAll('text[data-axis-key]')

    expect(circles).toHaveLength(12)
    expect(labels).toHaveLength(12)

    circles.forEach((circle, idx) => {
      const key = circle.attributes('data-month-key')
      const label = labels[idx]
      expect(label.attributes('data-axis-key')).toBe(key)
      expect(circle.attributes('cx')).toBe(label.attributes('x'))
    })

    // First point = Feb 2026, last point = Ene 2027
    expect(circles[0].attributes('data-month-key')).toBe('2026-02')
    expect(circles[11].attributes('data-month-key')).toBe('2027-01')

    // Interactive tooltip on hover/focus displays month, year, and MXN amount
    await circles[11].trigger('focus')
    const tooltip = wrapper.find('[data-testid="month-tooltip"]')
    expect(tooltip.exists()).toBe(true)
    expect(tooltip.text()).toContain('Enero 2027')
    expect(tooltip.text()).toContain('1,250.00')
    expect(tooltip.text()).toContain('MXN')
  })

  it('muestra últimos 12 meses móviles por defecto y separa limpiamente el Histórico por Año sin mezclar datos', async () => {
    const refDate = new Date('2027-01-15T18:00:00Z')
    const rolling = buildPeriodWindow({ mode: 'LAST_12_MONTHS', referenceDate: refDate })
    expect(rolling.shortLabel).toBe('Feb 2026 – Ene 2027')
    expect(rolling.months[0].key).toBe('2026-02')
    expect(rolling.months[11].key).toBe('2027-01')

    const rollingSnap = computeFinancialSnapshot({
      cursos: mockAdminState.cursos,
      ofertas: mockAdminState.ofertas,
      grupos: mockAdminState.grupos,
      inscripciones: mockAdminState.inscripciones,
      pagos: mockAdminState.pagos,
      mode: 'LAST_12_MONTHS',
      referenceDate: refDate
    })
    // Includes 2026-02 ($200) + 2027-01 ($1,250) = $1,450 (excludes 2026-01 $300)
    expect(rollingSnap.totalPaidRevenue).toBe(1450)
    expect(rollingSnap.availableYears).toEqual([2027, 2026])

    const wrapper = mount(FinancialChartsSection, {
      props: {
        cursos: mockAdminState.cursos,
        ofertas: mockAdminState.ofertas,
        grupos: mockAdminState.grupos,
        inscripciones: mockAdminState.inscripciones,
        pagos: mockAdminState.pagos,
        referenceDate: refDate
      }
    })

    expect(wrapper.find('[data-testid="period-range-pill"]').text()).toBe('Feb 2026 – Ene 2027')

    // Switch to Histórico por Año -> select 2026
    await wrapper.find('[data-testid="period-historical-btn"]').trigger('click')
    const select = wrapper.find('[data-testid="historical-year-select"]')
    await select.setValue('2026')

    expect(wrapper.find('[data-testid="period-range-pill"]').text()).toBe('Año 2026')
    const circles2026 = wrapper.findAll('circle[data-month-key]')
    expect(circles2026[0].attributes('data-month-key')).toBe('2026-01')
    expect(circles2026[11].attributes('data-month-key')).toBe('2026-12')
    // Only 2026 payments: $300 + $200 = $500
    expect(wrapper.find('[data-testid="chart-pagos-mes"]').text()).toContain('500.00')
    expect(wrapper.find('[data-testid="chart-pagos-mes"]').text()).not.toContain('1,250.00')
  })

  it('calcula Ciclo Escolar dinámicamente en America/Mexico_City sin año hardcodeado', () => {
    // 2027-01-01 02:00 UTC is still 2026-12-31 20:00 in America/Mexico_City
    expect(getCurrentMexicoYear(new Date('2027-01-01T02:00:00Z'))).toBe(2026)
    expect(getDynamicCicloEscolarLabel(new Date('2027-01-01T02:00:00Z'))).toBe('Ciclo Escolar 2026')

    // 2027-01-01 12:00 UTC is 2027-01-01 06:00 in America/Mexico_City
    expect(getCurrentMexicoYear(new Date('2027-01-01T12:00:00Z'))).toBe(2027)
    expect(getDynamicCicloEscolarLabel(new Date('2027-01-01T12:00:00Z'))).toBe('Ciclo Escolar 2027')

    vi.useFakeTimers()
    vi.setSystemTime(new Date('2027-06-10T18:00:00Z'))

    const topbar = mount(AppTopbar, {
      props: {
        title: 'Dashboard',
        showCycleBadge: true
      },
      global: {
        stubs: {
          RouterLink: true,
          ThemeSelector: true
        }
      }
    })

    expect(topbar.text()).toContain('Ciclo Escolar 2027')
    expect(topbar.text()).not.toContain('Ciclo Escolar 2026')
  })

  it('muestra las 3 gráficas financieras en Dashboard, Cobros/Pagos y Reportes y Gráficas', async () => {
    const dashboard = mount(AdminDashboardView, {
      global: {
        stubs: {
          StatCard: true,
          DashboardModuleTabs: true,
          DashboardPreviewPanel: true
        }
      }
    })
    await flushPromises()
    expect(dashboard.find('[data-testid="chart-ingresos-taller"]').exists()).toBe(true)
    expect(dashboard.find('[data-testid="chart-pagos-mes"]').exists()).toBe(true)
    expect(dashboard.find('[data-testid="chart-estado-cobros"]').exists()).toBe(true)

    const pagos = mount(AdminPagosView, {
      global: {
        stubs: {
          PagoStatsBanner: true,
          PagoTable: true,
          InscripcionPagoTable: true,
          PagoFormModal: true,
          PagoEditModal: true,
          PagoDeleteModal: true
        }
      }
    })
    await flushPromises()
    expect(pagos.find('[data-testid="chart-ingresos-taller"]').exists()).toBe(true)
    expect(pagos.find('[data-testid="chart-pagos-mes"]').exists()).toBe(true)
    expect(pagos.find('[data-testid="chart-estado-cobros"]').exists()).toBe(true)

    const reportes = mount(AdminReportesView, {
      props: {
        referenceDate: new Date('2027-01-15T18:00:00Z')
      }
    })
    await flushPromises()
    expect(reportes.find('[data-testid="chart-ingresos-taller"]').exists()).toBe(true)
    expect(reportes.find('[data-testid="chart-pagos-mes"]').exists()).toBe(true)
    expect(reportes.find('[data-testid="chart-estado-cobros"]').exists()).toBe(true)
  })

  it('genera un PDF binario estructurado al hacer clic en Exportar Informe en Reportes y Gráficas', async () => {
    const refDate = new Date('2027-01-15T18:00:00Z')
    const financial = computeFinancialSnapshot({
      cursos: mockAdminState.cursos,
      ofertas: mockAdminState.ofertas,
      grupos: mockAdminState.grupos,
      inscripciones: mockAdminState.inscripciones,
      pagos: mockAdminState.pagos,
      mode: 'YEAR',
      selectedYear: 2026,
      referenceDate: refDate
    })

    const pdfBytes = buildInstitutionalReportPdfBytes({
      periodLabel: 'Histórico anual 2026',
      periodSlug: 'historico_2026',
      from: '2026-01-01',
      to: '2026-12-31',
      generatedAt: refDate,
      globalIndicators: {
        alumnosCount: 2,
        cursosCount: 2,
        gruposCount: 2,
        asistenciasCount: 3,
        presentesPct: 67,
        docentesCount: 1
      },
      attendanceMetrics: {
        total: 2,
        presentes: 1,
        retardos: 1,
        faltas: 0,
        presentesPct: 50,
        retardosPct: 50,
        faltasPct: 0
      },
      attendanceByWorkshop: [
        { id: 100, nombre: 'Danza Folklórica', total: 2, presentCount: 1, lateCount: 1, absentCount: 0, rate: 75 }
      ],
      financial
    })

    expect(pdfBytes).toBeInstanceOf(Uint8Array)
    const pdfText = new TextDecoder('latin1').decode(pdfBytes)
    expect(pdfText.startsWith('%PDF-1.4\n')).toBe(true)
    expect(pdfText.trimEnd().endsWith('%%EOF')).toBe(true)
    expect(pdfText).toContain('CASA DE LA CULTURA DE TLAXIACO')
    expect(pdfText).toContain('1. Indicadores Globales')
    expect(pdfText).toContain('2. Resumen de Asistencias y Permanencia por Taller')
    expect(pdfText).toContain('3. Resumen Financiero y Cobros')
    expect(pdfText).toContain('Danza Folkl')
    expect(pdfText).toContain('xref')
    expect(pdfText).toContain('P\\341gina 1 de')

    // End-to-end button trigger in AdminReportesView
    const createObjectUrlSpy = vi.fn(() => 'blob:mock-report-pdf')
    const revokeObjectUrlSpy = vi.fn()
    const origCreate = URL.createObjectURL
    const origRevoke = URL.revokeObjectURL
    URL.createObjectURL = createObjectUrlSpy
    URL.revokeObjectURL = revokeObjectUrlSpy

    const clickSpy = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})

    try {
      const reportes = mount(AdminReportesView, {
        props: { referenceDate: refDate }
      })
      await flushPromises()

      // Switch to Histórico 2026 and click Exportar Informe
      await reportes.find('[data-testid="reports-mode-historical"]').trigger('click')
      await reportes.find('[data-testid="reports-year-select"]').setValue('2026')
      await flushPromises()

      await reportes.find('[data-testid="export-pdf-report-btn"]').trigger('click')

      expect(createObjectUrlSpy).toHaveBeenCalledTimes(1)
      const blobArg = createObjectUrlSpy.mock.calls[0][0]
      expect(blobArg).toBeInstanceOf(Blob)
      expect(blobArg.type).toBe('application/pdf')
      expect(clickSpy).toHaveBeenCalledTimes(1)
      expect(showToastMock).toHaveBeenCalledWith(expect.stringContaining('PDF'))
    } finally {
      URL.createObjectURL = origCreate
      URL.revokeObjectURL = origRevoke
      clickSpy.mockRestore()
    }
  })
})
