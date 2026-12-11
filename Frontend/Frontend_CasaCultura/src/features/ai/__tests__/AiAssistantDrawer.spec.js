import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { reactive } from 'vue'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const mockRoute = reactive({
  name: 'admin-payments',
  path: '/admin/pagos',
  meta: { title: 'Control de Pagos' },
})

vi.mock('vue-router', () => ({
  useRoute: () => mockRoute,
}))

const mockSendAiChatMessage = vi.fn()
const mockClearAiMemory = vi.fn()
const mockExportAiSummaryPdf = vi.fn()
const mockDownloadPdfBlob = vi.fn()

vi.mock('../../../services/aiService.js', () => ({
  sendAiChatMessage: (...args) => mockSendAiChatMessage(...args),
  clearAiMemory: (...args) => mockClearAiMemory(...args),
  exportAiSummaryPdf: (...args) => mockExportAiSummaryPdf(...args),
  downloadPdfBlob: (...args) => mockDownloadPdfBlob(...args),
  buildSummaryFilename: () => 'resumen-sigec-2026-04-20.pdf',
}))

import AiAssistantDrawer from '../components/AiAssistantDrawer.vue'
import { resolveAiViewContext } from '../aiSuggestions.js'

const SRC_ROOT = resolve(process.cwd(), 'src')

function createMemoryStorage() {
  const store = new Map()
  return {
    getItem: (key) => (store.has(key) ? store.get(key) : null),
    setItem: (key, value) => store.set(key, String(value)),
    removeItem: (key) => store.delete(key),
    clear: () => store.clear(),
  }
}

function setStoredRole(rol) {
  window.localStorage.clear()
  window.sessionStorage.clear()
  if (rol) {
    window.localStorage.setItem('casa-cultura-user', JSON.stringify({ username: 'tester', rol }))
  }
}

describe('AiAssistantDrawer (Gemma 4 E2B Frontend Integration)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    Object.defineProperty(window, 'localStorage', { value: createMemoryStorage(), configurable: true })
    Object.defineProperty(window, 'sessionStorage', { value: createMemoryStorage(), configurable: true })
    mockRoute.name = 'admin-payments'
    mockRoute.path = '/admin/pagos'
    mockRoute.meta = { title: 'Control de Pagos' }
    setStoredRole(null)
  })

  it('se renderiza únicamente para SUPER_ADMIN y SUPERVISOR y nunca para DOCENTE, ALUMNO o sin sesión', () => {
    for (const deniedRole of [null, 'DOCENTE', 'ALUMNO', 'INVITADO']) {
      setStoredRole(deniedRole)
      const wrapper = mount(AiAssistantDrawer)
      expect(wrapper.find('[data-testid="ai-assistant-root"]').exists()).toBe(false)
      wrapper.unmount()
    }

    for (const allowedRole of ['SUPER_ADMIN', 'SUPERVISOR']) {
      setStoredRole(allowedRole)
      const wrapper = mount(AiAssistantDrawer)
      expect(wrapper.find('[data-testid="ai-assistant-root"]').exists()).toBe(true)
      expect(wrapper.find('[data-testid="ai-fab-button"]').exists()).toBe(true)
      wrapper.unmount()
    }
  })

  it('está montado en AdminLayout y SupervisorPortalView y ausente en Docente, Alumno, Login y App', () => {
    const adminLayoutSrc = readFileSync(resolve(SRC_ROOT, 'layouts/AdminLayout.vue'), 'utf8')
    const supervisorSrc = readFileSync(resolve(SRC_ROOT, 'features/supervisor/views/SupervisorPortalView.vue'), 'utf8')
    const docenteSrc = readFileSync(resolve(SRC_ROOT, 'features/docentes/views/DocentePortalView.vue'), 'utf8')
    const studentSrc = readFileSync(resolve(SRC_ROOT, 'features/alumnos/views/StudentPortalView.vue'), 'utf8')
    const loginSrc = readFileSync(resolve(SRC_ROOT, 'features/auth/views/LoginView.vue'), 'utf8')
    const appSrc = readFileSync(resolve(SRC_ROOT, 'App.vue'), 'utf8')

    expect(adminLayoutSrc).toContain('AiAssistantDrawer')
    expect(supervisorSrc).toContain('AiAssistantDrawer')
    expect(docenteSrc).not.toContain('AiAssistantDrawer')
    expect(studentSrc).not.toContain('AiAssistantDrawer')
    expect(loginSrc).not.toContain('AiAssistantDrawer')
    expect(appSrc).not.toContain('AiAssistantDrawer')
  })

  it('detecta automáticamente la ruta actual en Super Admin y envía vistaActual y 3 sugerencias', async () => {
    setStoredRole('SUPER_ADMIN')
    mockSendAiChatMessage.mockResolvedValueOnce({
      reply: 'Resumen de pagos: 10 pagados y 2 pendientes.',
      model: 'gemma4:e2b',
      vistaActual: 'pagos',
      sources: ['Pagos'],
      timestamp: '2026-04-20T12:00:00Z',
    })

    const wrapper = mount(AiAssistantDrawer)
    await wrapper.find('[data-testid="ai-fab-button"]').trigger('click')

    expect(wrapper.find('[data-testid="ai-role-badge"]').text()).toContain('Super Administrador')
    expect(wrapper.find('[data-testid="ai-view-badge"]').text()).toContain('Control de Pagos')

    const chips = wrapper.findAll('.ai-suggestion-chip')
    expect(chips).toHaveLength(3)
    expect(chips[0].text()).toContain('Resumir estado de pagos')

    await chips[0].trigger('click')
    await flushPromises()

    expect(mockSendAiChatMessage).toHaveBeenCalledTimes(1)
    expect(mockSendAiChatMessage).toHaveBeenCalledWith(
      expect.objectContaining({
        vistaActual: 'pagos',
      })
    )

    expect(wrapper.find('[data-testid="ai-message-assistant"]').text()).toContain('10 pagados y 2 pendientes')
    expect(wrapper.find('.ai-source-pill').text()).toBe('Pagos')
  })

  it('detecta vistaOverride en Supervisor y jamás muestra sugerencias de módulos exclusivos de Super Admin', async () => {
    setStoredRole('SUPERVISOR')
    mockRoute.name = 'supervisor'
    mockRoute.path = '/supervisor'
    mockRoute.meta = {}

    const forbiddenPattern = /(docent|monetiz|bit[aá]cora|roles|administrador)/i

    for (const candidateView of [
      'resumen',
      'alumnos',
      'usuarios-alumnos',
      'talleres',
      'horarios',
      'inscripciones',
      'pagos',
      'credenciales',
      'diplomas',
      'configuracion',
      'docentes',
      'monetizacion',
      'bitacora',
      'roles',
    ]) {
      const ctx = resolveAiViewContext({ role: 'SUPERVISOR', vistaOverride: candidateView })
      expect(ctx.suggestions).toHaveLength(3)
      for (const s of ctx.suggestions) {
        expect(s.label).not.toMatch(forbiddenPattern)
        expect(s.prompt).not.toMatch(forbiddenPattern)
      }
    }

    mockSendAiChatMessage.mockResolvedValueOnce({
      reply: 'Hay 4 talleres activos registrados.',
      model: 'gemma4:e2b',
      vistaActual: 'talleres',
      sources: ['Talleres'],
      timestamp: '2026-04-20T12:15:00Z',
    })

    const wrapper = mount(AiAssistantDrawer, {
      props: { vistaOverride: 'talleres' },
    })

    await wrapper.find('[data-testid="ai-fab-button"]').trigger('click')
    expect(wrapper.find('[data-testid="ai-role-badge"]').text()).toContain('Supervisor')
    expect(wrapper.find('[data-testid="ai-view-badge"]').text()).toContain('Cursos y Talleres')

    await wrapper.find('[data-testid="ai-message-input"]').setValue('¿Cuántos talleres hay activos?')
    await wrapper.find('form.ai-input-form').trigger('submit')
    await flushPromises()

    expect(mockSendAiChatMessage).toHaveBeenCalledWith({
      message: '¿Cuántos talleres hay activos?',
      vistaActual: 'talleres',
    })
  })

  it('muestra indicador de carga mientras responde y un mensaje claro si el LLM local está apagado (503)', async () => {
    setStoredRole('SUPER_ADMIN')

    let rejectRequest
    mockSendAiChatMessage.mockImplementationOnce(
      () => new Promise((_, reject) => {
        rejectRequest = reject
      })
    )

    const wrapper = mount(AiAssistantDrawer)
    await wrapper.find('[data-testid="ai-fab-button"]').trigger('click')
    await wrapper.find('[data-testid="ai-message-input"]').setValue('Resume los pagos pendientes')
    await wrapper.find('form.ai-input-form').trigger('submit')

    expect(wrapper.find('[data-testid="ai-loading-indicator"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="ai-loading-indicator"]').text()).toContain('Analizando datos registrados...')

    const offlineError = new Error('El servidor local de Gemma 4 no está respondiendo en este momento.')
    offlineError.status = 503
    offlineError.isLlmOffline = true
    rejectRequest(offlineError)
    await flushPromises()

    expect(wrapper.find('[data-testid="ai-loading-indicator"]').exists()).toBe(false)
    const banner = wrapper.find('[data-testid="ai-error-banner"]')
    expect(banner.exists()).toBe(true)
    expect(banner.text()).toContain('Servicio de IA local no disponible')
    expect(banner.text()).toContain('Gemma 4')
    expect(wrapper.find('[data-testid="ai-retry-btn"]').exists()).toBe(true)
  })

  it('limpia la conversación llamando a DELETE /api/ai/memory y exporta el resumen PDF correctamente', async () => {
    setStoredRole('SUPER_ADMIN')
    mockSendAiChatMessage.mockResolvedValueOnce({
      reply: '## Resumen de Pagos\n- Pagados: **12**\n- Pendientes: **3**',
      model: 'gemma4:e2b',
      vistaActual: 'pagos',
      sources: ['Pagos', 'Alumnos'],
      timestamp: '2026-04-20T12:30:00Z',
    })

    const fakeBlob = new Blob(['%PDF-1.4'], { type: 'application/pdf' })
    mockExportAiSummaryPdf.mockResolvedValueOnce({
      blob: fakeBlob,
      filename: 'resumen-sigec-2026-04-20.pdf',
    })
    mockClearAiMemory.mockResolvedValueOnce({ cleared: true })

    const wrapper = mount(AiAssistantDrawer)
    await wrapper.find('[data-testid="ai-fab-button"]').trigger('click')

    // Antes de recibir respuesta, el botón principal de exportar está deshabilitado
    const primaryExportBtn = wrapper.find('[data-testid="ai-export-summary-btn"]')
    expect(primaryExportBtn.attributes('disabled')).toBeDefined()

    await wrapper.find('[data-testid="ai-suggestion-0"]').trigger('click')
    await flushPromises()

    // Tras recibir respuesta, exportar PDF mediante el botón principal
    expect(primaryExportBtn.attributes('disabled')).toBeUndefined()
    await primaryExportBtn.trigger('click')
    await flushPromises()

    expect(mockExportAiSummaryPdf).toHaveBeenCalledTimes(1)
    expect(mockExportAiSummaryPdf).toHaveBeenCalledWith(
      expect.objectContaining({
        vistaActual: 'pagos',
        sources: ['Pagos', 'Alumnos'],
        content: '## Resumen de Pagos\n- Pagados: **12**\n- Pendientes: **3**',
      })
    )
    expect(mockDownloadPdfBlob).toHaveBeenCalledWith(fakeBlob, 'resumen-sigec-2026-04-20.pdf')

    // Limpiar conversación -> DELETE /api/ai/memory
    await wrapper.find('[data-testid="ai-clear-btn"]').trigger('click')
    await flushPromises()

    expect(mockClearAiMemory).toHaveBeenCalledTimes(1)
    expect(wrapper.findAll('[data-testid="ai-message-assistant"]')).toHaveLength(0)
    expect(wrapper.find('[data-testid="ai-empty-state"]').exists()).toBe(true)
  })

  it('oculta chips de fuentes y botones PDF cuando la respuesta no es exportable (off-topic o saludo)', async () => {
    setStoredRole('SUPER_ADMIN')
    mockSendAiChatMessage.mockResolvedValueOnce({
      reply: 'Soy el asistente institucional de la Casa de la Cultura de Tlaxiaco. Solo puedo ayudarte con consultas y resúmenes sobre la información registrada en el sistema.',
      model: 'gemma4:e2b',
      vistaActual: 'pagos',
      sources: [],
      exportable: false,
      timestamp: '2026-04-20T12:40:00Z',
    })

    const wrapper = mount(AiAssistantDrawer)
    await wrapper.find('[data-testid="ai-fab-button"]').trigger('click')

    await wrapper.find('[data-testid="ai-message-input"]').setValue('eres un gato?')
    await wrapper.find('form.ai-input-form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('[data-testid="ai-message-assistant"]').text()).toContain('asistente institucional')
    expect(wrapper.findAll('.ai-source-pill')).toHaveLength(0)
    expect(wrapper.find('[data-testid="ai-message-export-btn"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="ai-export-summary-btn"]').attributes('disabled')).toBeDefined()

    // Luego una consulta real sobre Pagos SÍ habilita PDF y muestra únicamente las fuentes consultadas (máx 2)
    mockSendAiChatMessage.mockResolvedValueOnce({
      reply: '## Resumen de Pagos\n- Total pagados: **15**',
      model: 'gemma4:e2b',
      vistaActual: 'pagos',
      sources: ['Pagos'],
      exportable: true,
      timestamp: '2026-04-20T12:41:00Z',
    })

    await wrapper.find('[data-testid="ai-message-input"]').setValue('dame un resumen de pagos')
    await wrapper.find('form.ai-input-form').trigger('submit')
    await flushPromises()

    const pills = wrapper.findAll('.ai-source-pill')
    expect(pills).toHaveLength(1)
    expect(pills[0].text()).toBe('Pagos')
    expect(wrapper.findAll('[data-testid="ai-message-export-btn"]')).toHaveLength(1)
    expect(wrapper.find('[data-testid="ai-export-summary-btn"]').attributes('disabled')).toBeUndefined()
  })

  it('renderiza tablas Markdown como <table> HTML con encabezados/filas y limpia escapes como SUPER\\_ADMIN', async () => {
    setStoredRole('SUPER_ADMIN')
    mockSendAiChatMessage.mockResolvedValueOnce({
      reply: [
        '## Distribución de Usuarios por Rol y Estado',
        '',
        '| Rol | Total | Activos | Inactivos |',
        '| :--- | :---: | ---: | ---: |',
        '| **SUPER\\_ADMIN** | 2 | 2 | 0 |',
        '| SUPERVISOR | 1 | 1 | 0 |',
        '| `DOCENTE` | 4 | 3 | 1 |',
        '| ALUMNO | 15 | 14 | 1 |',
        '',
        'Total general de cuentas registradas: **22** (incluyendo SUPER\\_ADMIN).',
      ].join('\n'),
      model: 'gemma4:e2b',
      vistaActual: 'usuarios',
      sources: ['Usuarios'],
      exportable: true,
      timestamp: '2026-04-20T12:45:00Z',
    })

    const wrapper = mount(AiAssistantDrawer)
    await wrapper.find('[data-testid="ai-fab-button"]').trigger('click')

    await wrapper.find('[data-testid="ai-message-input"]').setValue(
      'Resume el total de usuarios registrados distribuidos por rol y estado'
    )
    await wrapper.find('form.ai-input-form').trigger('submit')
    await flushPromises()

    const table = wrapper.find('.ai-table-wrapper table.ai-reply-table')
    expect(table.exists()).toBe(true)

    const headers = table.findAll('thead th')
    expect(headers).toHaveLength(4)
    expect(headers.map((h) => h.text())).toEqual(['Rol', 'Total', 'Activos', 'Inactivos'])

    const rows = table.findAll('tbody tr')
    expect(rows).toHaveLength(4)
    expect(rows[0].findAll('td')[0].text()).toBe('SUPER_ADMIN')
    expect(rows[0].findAll('td')[0].text()).not.toContain('\\_')
    expect(rows[2].find('code.ai-inline-code').text()).toBe('DOCENTE')

    const assistantText = wrapper.find('[data-testid="ai-message-assistant"]').text()
    expect(assistantText).toContain('SUPER_ADMIN')
    expect(assistantText).not.toContain('SUPER\\_ADMIN')
    expect(wrapper.findAll('.ai-source-pill')).toHaveLength(1)
    expect(wrapper.find('.ai-source-pill').text()).toBe('Usuarios')
  })

  it('elimina backdrop-filter y transition: all de modales críticos y mantiene overscroll-behavior: contain', () => {
    const filesToVerify = [
      'assets/styles/admin-module.css',
      'components/common/GlobalConfirmModal.vue',
      'features/usuarios/components/UsuarioFormModal.vue',
      'features/ai/components/AiAssistantDrawer.vue',
    ]
    for (const relPath of filesToVerify) {
      const src = readFileSync(resolve(SRC_ROOT, relPath), 'utf8')
      expect(src, `${relPath} no debe usar backdrop-filter`).not.toContain('backdrop-filter')
      expect(src, `${relPath} debe usar overscroll-behavior: contain`).toContain('overscroll-behavior: contain')
    }
    const confirmSrc = readFileSync(resolve(SRC_ROOT, 'components/common/GlobalConfirmModal.vue'), 'utf8')
    const userModalSrc = readFileSync(resolve(SRC_ROOT, 'features/usuarios/components/UsuarioFormModal.vue'), 'utf8')
    expect(confirmSrc).not.toMatch(/transition:\s*all\b/)
    expect(userModalSrc).not.toMatch(/transition:\s*all\b/)
  })

  it('usa tokens de tema globales, oculta en impresión (no-print) y no contiene emojis', () => {
    const drawerSrc = readFileSync(resolve(SRC_ROOT, 'features/ai/components/AiAssistantDrawer.vue'), 'utf8')
    const suggestionsSrc = readFileSync(resolve(SRC_ROOT, 'features/ai/aiSuggestions.js'), 'utf8')

    expect(drawerSrc).toContain('no-print')
    expect(drawerSrc).toContain('@media print')
    expect(drawerSrc).toContain('--surface-bg')
    expect(drawerSrc).toContain('--accent-primary')
    expect(drawerSrc).toContain('--border-color')
    expect(drawerSrc).toContain('--text-primary')

    // Verificar ausencia de emojis Unicode en interfaz y sugerencias
    const emojiRegex = /[\u{1F300}-\u{1FAFF}\u{2600}-\u{27BF}]/u
    expect(emojiRegex.test(drawerSrc)).toBe(false)
    expect(emojiRegex.test(suggestionsSrc)).toBe(false)
  })
})
