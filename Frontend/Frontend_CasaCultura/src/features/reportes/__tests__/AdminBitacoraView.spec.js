import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { reactive } from 'vue'
import AdminBitacoraView from '../views/AdminBitacoraView.vue'

const { getBitacoraEventsMock, showToastMock, adminState } = vi.hoisted(() => ({
  getBitacoraEventsMock: vi.fn(),
  showToastMock: vi.fn(),
  adminState: {
    alumnos: [],
    docentes: [],
    cursos: [],
    ofertas: [],
    grupos: [],
    horarios: [],
    inscripciones: [],
    pagos: [],
    usuarios: []
  }
}))

vi.mock('../../../services/superAdminService.js', () => ({
  getBitacoraEvents: getBitacoraEventsMock
}))

vi.mock('../../admin/composables/useAdminData.js', () => ({
  useAdminData: () => ({
    data: reactive(adminState),
    showToast: showToastMock
  })
}))

const sampleEvents = [
  {
    id: 'BIT-1',
    rawId: 101,
    modulo: 'ALUMNOS',
    moduloLabel: 'Alumnos',
    accion: 'ALTA DE ALUMNO',
    tipoOperacion: 'CREACION',
    titulo: 'Andrea Sosa Mendez',
    subtitulo: 'Matrícula: ALU-2026-001 · Expediente escolar registrado',
    resumen: 'adminx realizó el registro del alumno Andrea Sosa Mendez',
    identificador: 'ALU-2026-001',
    estado: 'ACTIVO',
    createdAt: '2026-04-05T10:15:00',
    updatedAt: '2026-04-05T10:15:00',
    usuarioUsername: 'adminx',
    usuarioNombre: 'Laura Directora',
    usuarioRol: 'SUPER_ADMIN',
    usuarioRolLabel: 'Super Admin',
    esSistema: false,
    creadoPor: 'adminx',
    modificadoPor: 'adminx',
    especificaciones: [
      { label: 'Módulo', value: 'Alumnos' },
      { label: 'Realizado por', value: 'Laura Directora (@adminx)' }
    ],
    detalles: { matricula: 'ALU-2026-001' }
  },
  {
    id: 'BIT-2',
    rawId: 202,
    modulo: 'PAGOS',
    moduloLabel: 'Pagos y Cobros',
    accion: 'PAGO LIQUIDADO',
    tipoOperacion: 'PAGO',
    titulo: 'MENSUALIDAD · $200.00 MXN',
    subtitulo: 'Alumno: Andrea Sosa · Periodo: Abril 2026',
    resumen: 'supervisor1 liquidó el pago MENSUALIDAD por $200.00 MXN',
    identificador: 'RECIBO-#202',
    estado: 'PAGADO',
    createdAt: '2026-04-05T11:30:00',
    updatedAt: '2026-04-05T11:30:00',
    usuarioUsername: 'supervisor1',
    usuarioNombre: 'Marco Supervisor',
    usuarioRol: 'SUPERVISOR',
    usuarioRolLabel: 'Supervisor',
    esSistema: false,
    creadoPor: 'supervisor1',
    modificadoPor: 'supervisor1',
    especificaciones: [
      { label: 'Concepto', value: 'MENSUALIDAD' },
      { label: 'Monto', value: '$200.00 MXN' }
    ],
    detalles: { monto: 200 }
  },
  {
    id: 'ALU-303',
    rawId: 303,
    modulo: 'ALUMNOS',
    moduloLabel: 'Alumnos',
    accion: 'ALTA DE ALUMNO',
    tipoOperacion: 'CREACION',
    titulo: 'Alumno Historico Previo',
    subtitulo: 'Matrícula: LEG-001',
    resumen: 'Sistema / Registro previo: alta de alumno Alumno Historico Previo',
    identificador: 'LEG-001',
    estado: 'ACTIVO',
    createdAt: '2025-11-01T08:00:00',
    updatedAt: '2025-11-01T08:00:00',
    usuarioUsername: null,
    usuarioNombre: 'Sistema / Registro previo',
    usuarioRol: 'SISTEMA',
    usuarioRolLabel: 'Sistema',
    esSistema: true,
    creadoPor: 'Sistema / Registro previo',
    modificadoPor: 'Sistema / Registro previo',
    especificaciones: [
      { label: 'Matrícula', value: 'LEG-001' }
    ],
    detalles: { matricula: 'LEG-001' }
  },
  {
    id: 'BIT-4',
    rawId: 404,
    modulo: 'SEGURIDAD',
    moduloLabel: 'Usuarios y Seguridad',
    accion: 'ALTA DE USUARIO',
    tipoOperacion: 'SEGURIDAD',
    titulo: 'Usuario: @docente.juan',
    subtitulo: 'Rol: DOCENTE',
    resumen: 'adminx creó la cuenta @docente.juan (DOCENTE)',
    identificador: 'USR-#404',
    estado: 'ACTIVO',
    createdAt: '2026-04-05T12:00:00',
    updatedAt: '2026-04-05T12:00:00',
    usuarioUsername: 'adminx',
    usuarioNombre: 'Laura Directora',
    usuarioRol: 'SUPER_ADMIN',
    usuarioRolLabel: 'Super Admin',
    esSistema: false,
    creadoPor: 'adminx',
    modificadoPor: 'adminx',
    especificaciones: [{ label: 'Usuario', value: '@docente.juan' }],
    detalles: { rol: 'DOCENTE' }
  }
]

describe('AdminBitacoraView — Trazabilidad de Usuario Responsable', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getBitacoraEventsMock.mockResolvedValue(sampleEvents)
  })

  it('muestra la columna REALIZADO POR con usuario responsable, rol y respaldo de registros previos', async () => {
    const wrapper = mount(AdminBitacoraView)
    await flushPromises()

    expect(getBitacoraEventsMock).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('Realizado Por')
    expect(wrapper.text()).toContain('@adminx')
    expect(wrapper.text()).toContain('Super Admin')
    expect(wrapper.text()).toContain('Laura Directora')
    expect(wrapper.text()).toContain('@supervisor1')
    expect(wrapper.text()).toContain('Supervisor')
    expect(wrapper.text()).toContain('Sistema / Registro previo')
    expect(wrapper.text()).toContain('adminx realizó el registro del alumno Andrea Sosa Mendez')
  })

  it('filtra los eventos por nombre de usuario responsable o rol desde el buscador', async () => {
    const wrapper = mount(AdminBitacoraView)
    await flushPromises()

    const searchInput = wrapper.find('input.search-input')
    await searchInput.setValue('supervisor1')

    const rows = wrapper.findAll('tbody tr.audit-row')
    expect(rows).toHaveLength(1)
    expect(rows[0].text()).toContain('@supervisor1')
    expect(rows[0].text()).toContain('RECIBO-#202')

    await searchInput.setValue('Sistema / Registro previo')
    const legacyRows = wrapper.findAll('tbody tr.audit-row')
    expect(legacyRows).toHaveLength(1)
    expect(legacyRows[0].text()).toContain('LEG-001')
  })

  it('mantiene las 8 pestañas de módulo funcionando correctamente con sus contadores', async () => {
    const wrapper = mount(AdminBitacoraView)
    await flushPromises()

    const tabs = wrapper.findAll('button.audit-tab')
    expect(tabs).toHaveLength(8)
    expect(tabs[0].text()).toContain('General (Todos)')
    expect(tabs[0].text()).toContain('4')
    expect(tabs[1].text()).toContain('Alumnos')
    expect(tabs[1].text()).toContain('2')

    // Cambiar a Pagos
    await tabs[6].trigger('click')
    const pagoRows = wrapper.findAll('tbody tr.audit-row')
    expect(pagoRows).toHaveLength(1)
    expect(pagoRows[0].text()).toContain('PAGO LIQUIDADO')
  })

  it('muestra la trazabilidad del actor y metadatos creado_por / modificado_por dentro del modal Inspeccionar', async () => {
    const wrapper = mount(AdminBitacoraView)
    await flushPromises()

    const inspectButtons = wrapper.findAll('button.inspect-btn')
    await inspectButtons[1].trigger('click')

    // Banner superior de trazabilidad
    expect(wrapper.find('.traceability-banner').exists()).toBe(true)
    expect(wrapper.find('.traceability-banner').text()).toContain('Marco Supervisor')
    expect(wrapper.find('.traceability-banner').text()).toContain('@supervisor1')
    expect(wrapper.find('.traceability-banner').text()).toContain('Supervisor')
    expect(wrapper.find('.traceability-banner').text()).toContain('supervisor1 liquidó el pago MENSUALIDAD por $200.00 MXN')

    // Subpestaña Metadatos de Base de Datos
    const subtabs = wrapper.findAll('button.subtab-btn')
    await subtabs[1].trigger('click')
    const auditPanelText = wrapper.find('.audit-meta-panel').text()
    expect(auditPanelText).toContain('Creado por (creado_por):')
    expect(auditPanelText).toContain('Última modificación por (modificado_por):')
    expect(auditPanelText).toContain('supervisor1')
  })
})
