import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount } from '@vue/test-utils'
import { reactive } from 'vue'
import { LayoutDashboard, BookOpen, Users } from 'lucide-vue-next'
import AppTopbar from '../AppTopbar.vue'
import DashboardLayout from '../../DashboardLayout.vue'
import AdminHeader from '../../admin/AdminHeader.vue'

const mockRoute = reactive({
  path: '/admin/talleres',
  meta: {
    title: 'Talleres',
    subtitle: 'Cursos y talleres culturales ofertados'
  }
})

const mockPush = vi.fn()

vi.mock('vue-router', () => ({
  useRoute: () => mockRoute,
  useRouter: () => ({ push: mockPush })
}))

vi.mock('../../../services/apiService', () => ({
  apiRequest: vi.fn().mockResolvedValue([]),
  clearStoredSession: vi.fn()
}))

vi.mock('../../../services/superAdminService.js', () => ({
  notifyAllAutomaticPayments: vi.fn().mockResolvedValue({ totalNotificacionesEnviadas: 0 })
}))

describe('AppTopbar - Navbar Universal Uniforme en Todos los Roles', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockRoute.path = '/admin/talleres'
    mockRoute.meta = {
      title: 'Talleres',
      subtitle: 'Cursos y talleres culturales ofertados'
    }
  })

  it('AdminHeader usa el componente universal AppTopbar y actualiza título/subtítulo dinámicamente al navegar entre Talleres y Usuarios', async () => {
    const wrapper = mount(AdminHeader, {
      global: {
        stubs: {
          RouterLink: { template: '<a class="topbar-icon-btn home-button"><slot /></a>' }
        }
      }
    })

    const topbar = wrapper.findComponent(AppTopbar)
    expect(topbar.exists()).toBe(true)
    expect(wrapper.findAll('header').length).toBe(1)
    expect(wrapper.find('header').classes()).toContain('app-topbar')
    expect(wrapper.find('.topbar-title strong').text()).toBe('Talleres')
    expect(wrapper.find('.topbar-title small').text()).toBe('Cursos y talleres culturales ofertados')

    // Simular navegación a Usuarios
    mockRoute.path = '/admin/usuarios'
    mockRoute.meta = {
      title: 'Usuarios',
      subtitle: 'Gestión de cuentas y accesos del sistema'
    }
    await wrapper.vm.$nextTick()

    expect(wrapper.findAll('header').length).toBe(1)
    expect(wrapper.find('.topbar-title strong').text()).toBe('Usuarios')
    expect(wrapper.find('.topbar-title small').text()).toBe('Gestión de cuentas y accesos del sistema')
  })

  it('DashboardLayout (Supervisor, Docente y Alumno) usa el mismo componente universal AppTopbar con estructura idéntica', async () => {
    const items = [
      { id: 'resumen', label: 'Mi Dashboard', icon: LayoutDashboard },
      { id: 'cursos', label: 'Cursos y Talleres', icon: BookOpen },
      { id: 'usuarios', label: 'Usuarios de Alumnos', icon: Users }
    ]

    for (const role of ['SUPERVISOR', 'DOCENTE', 'ALUMNO']) {
      const wrapper = mount(DashboardLayout, {
        props: {
          role,
          username: 'usuario.demo',
          fullName: 'Usuario Demo',
          badge: role,
          items,
          active: 'cursos'
        },
        global: {
          stubs: {
            RouterLink: { template: '<a><slot /></a>' }
          }
        }
      })

      expect(wrapper.findComponent(AppTopbar).exists()).toBe(true)
      expect(wrapper.findAll('header').length).toBe(1)
      expect(wrapper.find('header').classes()).toContain('app-topbar')
      expect(wrapper.find('.topbar-title strong').text()).toBe('Cursos y Talleres')
      expect(wrapper.find('.menu-button').exists()).toBe(true)
      expect(wrapper.find('.home-button').exists()).toBe(true)
      expect(wrapper.find('.fullscreen-button').exists()).toBe(true)
      expect(wrapper.find('.topbar-user').exists()).toBe(true)

      await wrapper.setProps({ active: 'usuarios' })
      expect(wrapper.find('.topbar-title strong').text()).toBe('Usuarios de Alumnos')
    }
  })

  it('AppTopbar emite toggle-menu, go-home y logout correctamente', async () => {
    const wrapper = mount(AppTopbar, {
      props: {
        title: 'Talleres',
        subtitle: 'Subtítulo de prueba',
        userName: 'Carlos Supervisor',
        userBadge: 'Supervisor',
        showQuickLogout: true
      },
      global: {
        stubs: {
          RouterLink: true
        }
      }
    })

    await wrapper.find('.menu-button').trigger('click')
    expect(wrapper.emitted('toggle-menu')).toHaveLength(1)

    await wrapper.find('.home-button').trigger('click')
    expect(wrapper.emitted('go-home')).toHaveLength(1)

    await wrapper.find('.quick-logout-btn').trigger('click')
    expect(wrapper.emitted('logout')).toHaveLength(1)
  })
})
