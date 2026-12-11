import { describe, it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import { LayoutDashboard, Users, CreditCard } from 'lucide-vue-next'
import DashboardModuleTabs from '../DashboardModuleTabs.vue'

const sampleTabs = [
  { id: 'resumen', label: 'Resumen', icon: LayoutDashboard },
  { id: 'usuarios', label: 'Usuarios', icon: Users, badge: 12 },
  { id: 'pagos', label: 'Pagos', icon: CreditCard, badge: 0, badgeTone: 'success' }
]

describe('DashboardModuleTabs', () => {
  it('renderiza las pestañas con icono, etiqueta y badges numéricos incluyendo 0', () => {
    const wrapper = mount(DashboardModuleTabs, {
      props: {
        tabs: sampleTabs,
        modelValue: 'resumen'
      }
    })

    const buttons = wrapper.findAll('[role="tab"]')
    expect(buttons.length).toBe(3)
    expect(buttons[0].classes()).toContain('active')
    expect(buttons[0].attributes('aria-selected')).toBe('true')
    expect(buttons[0].find('.dashboard-tab-badge').exists()).toBe(false)

    expect(buttons[1].text()).toContain('Usuarios')
    expect(buttons[1].find('.dashboard-tab-badge').text()).toBe('12')

    expect(buttons[2].text()).toContain('Pagos')
    expect(buttons[2].find('.dashboard-tab-badge').text()).toBe('0')
    expect(buttons[2].find('.dashboard-tab-badge').classes()).toContain('success')
  })

  it('emite update:modelValue al hacer clic y al navegar con teclado', async () => {
    const wrapper = mount(DashboardModuleTabs, {
      props: {
        tabs: sampleTabs,
        modelValue: 'resumen'
      }
    })

    const buttons = wrapper.findAll('[role="tab"]')
    await buttons[1].trigger('click')
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual(['usuarios'])

    await buttons[0].trigger('keydown', { key: 'ArrowRight' })
    expect(wrapper.emitted('update:modelValue')?.[1]).toEqual(['usuarios'])

    await buttons[0].trigger('keydown', { key: 'End' })
    expect(wrapper.emitted('update:modelValue')?.[2]).toEqual(['pagos'])

    await wrapper.setProps({ modelValue: 'pagos' })
    await buttons[2].trigger('keydown', { key: 'Home' })
    expect(wrapper.emitted('update:modelValue')?.[3]).toEqual(['resumen'])
  })

  it('muestra flechas de desplazamiento horizontal cuando hay overflow en el contenedor', async () => {
    const wrapper = mount(DashboardModuleTabs, {
      props: {
        tabs: sampleTabs,
        modelValue: 'resumen'
      }
    })

    const track = wrapper.find('.dashboard-tabs-track').element
    Object.defineProperty(track, 'scrollWidth', { value: 900, configurable: true })
    Object.defineProperty(track, 'clientWidth', { value: 400, configurable: true })
    Object.defineProperty(track, 'scrollLeft', { value: 50, writable: true, configurable: true })

    await wrapper.find('.dashboard-tabs-track').trigger('scroll')
    const leftBtn = wrapper.find('.tabs-scroll-btn.left')
    const rightBtn = wrapper.find('.tabs-scroll-btn.right')
    expect(leftBtn.isVisible()).toBe(true)
    expect(rightBtn.isVisible()).toBe(true)
  })
})
