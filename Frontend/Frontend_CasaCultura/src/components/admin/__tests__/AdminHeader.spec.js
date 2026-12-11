import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount } from '@vue/test-utils'
import AdminHeader from '../AdminHeader.vue'

// Mock vue-router
vi.mock('vue-router', () => ({
  useRoute: () => ({ path: '/admin/dashboard', meta: { title: 'Dashboard' } }),
  useRouter: () => ({ push: vi.fn() })
}))

// Mock apiService
const mockNotifications = [
  {
    id: 'pago-faltante-1',
    tipo: 'PAGO_FALTANTE',
    titulo: 'Pago vencido de alumno',
    detalle: 'Juan Pérez adeuda $450.00 en Música',
    fecha: '2026-11-19',
    severidad: 'danger',
    ruta: '/admin/pagos',
    liberable: true
  },
  {
    id: 'alumno-sin-usuario-2',
    tipo: 'ALUMNO_SIN_USUARIO',
    titulo: 'Alumno sin usuario de acceso',
    detalle: 'Carlos Ruiz no cuenta con cuenta de acceso',
    fecha: '2026-11-19',
    severidad: 'warning',
    ruta: '/admin/usuarios',
    liberable: true
  },
  {
    id: 'mensual-monetizacion-2026-11',
    tipo: 'MENSUAL_MONETIZACION',
    titulo: 'Resumen mensual: Monetización, Reportes y Gráficas',
    detalle: 'Métricas de Noviembre 2026 listas para revisión',
    fecha: '2026-11-19',
    severidad: 'info',
    ruta: '/admin/monetizacion',
    liberable: true
  }
]

vi.mock('../../../services/apiService', () => ({
  apiRequest: vi.fn((url) => {
    if (url === '/api/v1/notificaciones') {
      return Promise.resolve([...mockNotifications])
    }
    return Promise.resolve({ success: true })
  }),
  clearStoredSession: vi.fn()
}))

describe('AdminHeader.vue - Apartado de Notificaciones', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  const mountHeader = (options = {}) => {
    return mount(AdminHeader, {
      global: {
        stubs: {
          RouterLink: { template: '<a><slot /></a>' }
        }
      },
      ...options
    })
  }

  it('renderiza el botón de notificaciones y la insignia de conteo', async () => {
    const wrapper = mountHeader()
    await wrapper.vm.$nextTick()
    await new Promise((r) => setTimeout(r, 60))

    const badge = wrapper.find('.notification-badge')
    expect(badge.exists()).toBe(true)
    expect(badge.text()).toBe('3')
  })

  it('abre el panel de notificaciones y muestra los tres tipos requeridos', async () => {
    const wrapper = mountHeader()
    await wrapper.vm.$nextTick()
    await new Promise((r) => setTimeout(r, 60))

    const button = wrapper.find('button.notification')
    await button.trigger('click')

    const panel = wrapper.find('.notifications-panel')
    expect(panel.exists()).toBe(true)

    const items = wrapper.findAll('.notification-item')
    expect(items.length).toBe(3)

    // Verifica que los 3 tipos están presentes
    expect(wrapper.find('.severidad-danger').text()).toContain('Pago vencido')
    expect(wrapper.find('.severidad-warning').text()).toContain('Alumno sin usuario')
    expect(wrapper.find('.severidad-info').text()).toContain('Resumen mensual')
  })

  it('permite liberar una notificación individualmente', async () => {
    const wrapper = mountHeader()
    await wrapper.vm.$nextTick()
    await new Promise((r) => setTimeout(r, 60))

    // Abrir panel
    await wrapper.find('button.notification').trigger('click')

    const liberarBtns = wrapper.findAll('.liberar-single-btn')
    expect(liberarBtns.length).toBe(3)

    // Liberar la primera
    await liberarBtns[0].trigger('click')
    await wrapper.vm.$nextTick()

    // El conteo disminuye
    const items = wrapper.findAll('.notification-item')
    expect(items.length).toBe(2)
  })

  it('permite liberar todas las notificaciones', async () => {
    const wrapper = mountHeader()
    await wrapper.vm.$nextTick()
    await new Promise((r) => setTimeout(r, 60))

    await wrapper.find('button.notification').trigger('click')

    const liberarTodasBtn = wrapper.find('.liberar-todas-btn')
    expect(liberarTodasBtn.exists()).toBe(true)

    await liberarTodasBtn.trigger('click')
    await wrapper.vm.$nextTick()

    expect(wrapper.findAll('.notification-item').length).toBe(0)
    expect(wrapper.find('.notifications-empty').exists()).toBe(true)
    expect(wrapper.find('.notifications-empty').text()).toContain('¡Todo al día!')
  })

  it('cierra el panel automáticamente al hacer clic fuera del apartado', async () => {
    const wrapper = mountHeader({ attachTo: document.body })
    await wrapper.vm.$nextTick()
    await new Promise((r) => setTimeout(r, 60))

    // Abrir panel
    await wrapper.find('button.notification').trigger('click')
    expect(wrapper.find('.notifications-panel').exists()).toBe(true)

    // Clic fuera del wrapper (en el document body)
    const outsideEvent = new MouseEvent('click', { bubbles: true })
    document.body.dispatchEvent(outsideEvent)
    await wrapper.vm.$nextTick()

    expect(wrapper.find('.notifications-panel').exists()).toBe(false)
    wrapper.unmount()
  })
})
