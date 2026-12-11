import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import EmailTemplateConfigSection from '../components/EmailTemplateConfigSection.vue'
import { DEFAULT_EMAIL_TEMPLATE_CONFIG } from '../emailTemplatePresets.js'
import * as superAdminService from '../../../services/superAdminService.js'

vi.mock('../../../services/superAdminService.js', () => ({
  getEmailTemplateConfig: vi.fn(),
  updateEmailTemplateConfig: vi.fn(),
  sendTestEmailTemplate: vi.fn()
}))

const EMOJI_REGEX = /[\u{1F300}-\u{1FAFF}\u{2600}-\u{27BF}]/u

function createMemoryStorage() {
  const store = new Map()
  return {
    getItem: (key) => (store.has(key) ? store.get(key) : null),
    setItem: (key, value) => store.set(key, String(value)),
    removeItem: (key) => store.delete(key),
    clear: () => store.clear()
  }
}

describe('EmailTemplateConfigSection.vue', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    const localMock = createMemoryStorage()
    const sessionMock = createMemoryStorage()
    Object.defineProperty(window, 'localStorage', { value: localMock, configurable: true })
    Object.defineProperty(window, 'sessionStorage', { value: sessionMock, configurable: true })

    superAdminService.getEmailTemplateConfig.mockResolvedValue({
      templateStyle: 'CLASICO',
      institutionName: 'Casa de la Cultura de Tlaxiaco',
      footerLegend: 'Leyenda cargada desde BD.',
      contactInfo: 'Tel. 953 552 0214 | Tlaxiaco, Oax.',
      copyrightText: '© 2026 Casa de la Cultura • Tlaxiaco'
    })
    superAdminService.updateEmailTemplateConfig.mockImplementation(async (payload) => payload)
    superAdminService.sendTestEmailTemplate.mockResolvedValue({
      exito: true,
      destinatario: 'admin@tlaxiaco.gob.mx'
    })
  })

  it('oculta completamente la sección para roles distintos de SUPER_ADMIN sin invocar la API', async () => {
    for (const role of ['SUPERVISOR', 'DOCENTE', 'ALUMNO']) {
      const wrapper = mount(EmailTemplateConfigSection, {
        props: { userRole: role }
      })
      await flushPromises()

      expect(wrapper.find('[data-testid="email-template-config-section"]').exists()).toBe(false)
      expect(superAdminService.getEmailTemplateConfig).not.toHaveBeenCalled()
    }
  })

  it('carga la configuración para SUPER_ADMIN, muestra los 4 estilos y no contiene emojis', async () => {
    window.localStorage.setItem('casa-cultura-user', JSON.stringify({ rol: 'SUPER_ADMIN' }))
    const wrapper = mount(EmailTemplateConfigSection)
    await flushPromises()

    expect(superAdminService.getEmailTemplateConfig).toHaveBeenCalledTimes(1)
    expect(wrapper.find('[data-testid="email-template-config-section"]').exists()).toBe(true)

    expect(wrapper.find('[data-testid="email-style-card-INSTITUCIONAL"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="email-style-card-CLASICO"]').classes()).toContain('active')
    expect(wrapper.find('[data-testid="email-style-card-MINIMALISTA"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="email-style-card-MODERNO"]').exists()).toBe(true)

    const text = wrapper.text()
    expect(text).toContain('Personalización de Correos Electrónicos')
    expect(text).toContain('Institucional')
    expect(text).toContain('Clásico')
    expect(text).toContain('Minimalista')
    expect(text).toContain('Moderno')
    expect(EMOJI_REGEX.test(text)).toBe(false)
  })

  it('actualiza la vista previa en tiempo real al cambiar estilo, editar textos y alternar los 3 tipos de correo', async () => {
    const wrapper = mount(EmailTemplateConfigSection, {
      props: { userRole: 'SUPER_ADMIN' }
    })
    await flushPromises()

    // Cambiar estilo a MODERNO
    await wrapper.find('[data-testid="email-style-card-MODERNO"]').trigger('click')
    expect(wrapper.find('[data-testid="email-style-card-MODERNO"]').classes()).toContain('active')

    // Editar textos del encabezado y footer
    await wrapper.find('#email-institution-name').setValue('Centro Cultural Mixteco')
    await wrapper.find('#email-footer-legend').setValue('Aviso legal actualizado en vivo.')
    await wrapper.find('#email-contact-info').setValue('WhatsApp 953 000 1122')
    await wrapper.find('#email-copyright-text').setValue('© 2026 Centro Cultural Mixteco')

    const preview = wrapper.find('[data-testid="email-live-preview"]')
    expect(preview.text()).toContain('Centro Cultural Mixteco')
    expect(preview.text()).toContain('Aviso legal actualizado en vivo.')
    expect(preview.text()).toContain('WhatsApp 953 000 1122')
    expect(preview.text()).toContain('© 2026 Centro Cultural Mixteco')
    expect(preview.text()).toContain('Comprobante y Confirmación de Pago')
    expect(preview.text()).toContain('$500.00 MXN')

    // Alternar a Pago Próximo a Vencer
    await wrapper.find('[data-testid="preview-tab-UPCOMING"]').trigger('click')
    expect(preview.text()).toContain('Recordatorio de Pago Próximo a Vencer')
    expect(preview.text()).toContain('PRÓXIMO A VENCER')
    expect(preview.text()).toContain('$400.00 MXN')

    // Alternar a Pago Pendiente / Vencido
    await wrapper.find('[data-testid="preview-tab-OVERDUE"]').trigger('click')
    expect(preview.text()).toContain('Aviso de Pago Retrasado')
    expect(preview.text()).toContain('PAGO RETRASADO')
  })

  it('permite restablecer valores predeterminados y guardar cambios vía PUT', async () => {
    const wrapper = mount(EmailTemplateConfigSection, {
      props: { userRole: 'SUPER_ADMIN' }
    })
    await flushPromises()

    await wrapper.find('[data-testid="btn-reset-email-defaults"]').trigger('click')
    expect(wrapper.find('[data-testid="email-style-card-INSTITUCIONAL"]').classes()).toContain('active')
    expect(wrapper.find('#email-institution-name').element.value).toBe(
      DEFAULT_EMAIL_TEMPLATE_CONFIG.institutionName
    )

    await wrapper.find('form.email-editor-form').trigger('submit')
    await flushPromises()

    expect(superAdminService.updateEmailTemplateConfig).toHaveBeenCalledWith(
      DEFAULT_EMAIL_TEMPLATE_CONFIG
    )
    expect(wrapper.find('[data-testid="email-save-feedback"]').text()).toContain(
      'guardadas correctamente'
    )
  })

  it('envía correo de prueba y muestra feedback de éxito y error', async () => {
    const wrapper = mount(EmailTemplateConfigSection, {
      props: { userRole: 'SUPER_ADMIN' }
    })
    await flushPromises()

    // Éxito
    await wrapper.find('[data-testid="input-test-email"]').setValue('admin@tlaxiaco.gob.mx')
    await wrapper.find('form.test-email-row').trigger('submit')
    await flushPromises()

    expect(superAdminService.sendTestEmailTemplate).toHaveBeenCalledWith('admin@tlaxiaco.gob.mx')
    expect(wrapper.find('[data-testid="email-test-feedback"]').text()).toContain(
      'enviado correctamente a admin@tlaxiaco.gob.mx'
    )

    // Error SMTP
    superAdminService.sendTestEmailTemplate.mockRejectedValueOnce(new Error('Error de conexión SMTP'))
    await wrapper.find('form.test-email-row').trigger('submit')
    await flushPromises()

    expect(wrapper.find('[data-testid="email-test-feedback"]').text()).toContain(
      'Error de conexión SMTP'
    )
  })
})
