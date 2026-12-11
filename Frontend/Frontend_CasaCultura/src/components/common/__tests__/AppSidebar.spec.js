import { describe, it, expect, vi } from 'vitest'
import { mount, RouterLinkStub } from '@vue/test-utils'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import AppSidebar from '../AppSidebar.vue'
import AdminSidebar from '../../admin/AdminSidebar.vue'
import DashboardLayout from '../../DashboardLayout.vue'
import { LayoutDashboard, Users, BookOpen, QrCode } from 'lucide-vue-next'

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal()
  return {
    ...actual,
    useRouter: () => ({ push: vi.fn() })
  }
})

describe('AppSidebar — Unificación de estructura, proporciones y temas para los 4 roles', () => {
  it('AdminSidebar (Super Admin) delega completamente en AppSidebar manteniendo sus categorías y rutas', () => {
    const wrapper = mount(AdminSidebar, {
      global: {
        stubs: {
          RouterLink: RouterLinkStub
        }
      }
    })

    const sharedSidebar = wrapper.findComponent(AppSidebar)
    expect(sharedSidebar.exists()).toBe(true)
    expect(wrapper.find('aside.sidebar.app-sidebar').exists()).toBe(true)
    expect(wrapper.find('.sidebar-role-pill').text()).toBe('Super Administrador')
    expect(wrapper.find('.logo-card img.brand-logo-img').exists()).toBe(true)
    expect(wrapper.find('.sidebar-footer .sidebar-logout-btn').text()).toContain('Cerrar sesión')

    const sectionTitles = wrapper.findAll('.menu-title').map((el) => el.text().trim())
    expect(sectionTitles).toEqual([
      'PRINCIPAL',
      'ADMINISTRACIÓN',
      'CONTROL',
      'DOCUMENTACIÓN',
      'MONETIZACIÓN Y ESTADÍSTICAS',
      'CONFIGURACIÓN'
    ])
  })

  it('DashboardLayout delega en AppSidebar para Supervisor, Docente y Alumno conservando menús independientes', () => {
    const roleCases = [
      {
        role: 'SUPERVISOR',
        expectedLabel: 'Panel del Supervisor',
        items: [
          { title: 'PRINCIPAL', items: [{ id: 'resumen', label: 'Mi Dashboard', icon: LayoutDashboard }] },
          { title: 'GESTIÓN ACADÉMICA', items: [{ id: 'alumnos', label: 'Gestión de Alumnos', icon: Users }] }
        ]
      },
      {
        role: 'DOCENTE',
        expectedLabel: 'Portal del Docente',
        items: [
          { id: 'resumen', label: 'Mi Dashboard', icon: LayoutDashboard },
          { id: 'grupos', label: 'Mis Talleres', icon: BookOpen }
        ]
      },
      {
        role: 'ALUMNO',
        expectedLabel: 'Portal del Alumno',
        items: [
          { id: 'resumen', label: 'Mi Dashboard', icon: LayoutDashboard },
          { id: 'credencial', label: 'Mi Credencial', icon: QrCode }
        ]
      }
    ]

    for (const tc of roleCases) {
      const wrapper = mount(DashboardLayout, {
        props: {
          role: tc.role,
          fullName: 'Usuario Prueba',
          items: tc.items,
          active: 'resumen'
        },
        global: {
          stubs: {
            RouterLink: RouterLinkStub
          }
        }
      })

      const sharedSidebar = wrapper.findComponent(AppSidebar)
      expect(sharedSidebar.exists()).toBe(true)
      expect(wrapper.find('aside.sidebar.app-sidebar').exists()).toBe(true)
      expect(wrapper.find('.sidebar-role-pill').text()).toBe(tc.expectedLabel)
      expect(wrapper.find('.sidebar-nav-item.nav-btn.active').text()).toContain('Mi Dashboard')
      expect(wrapper.find('.sidebar-footer .sidebar-logout-btn').text()).toContain('Cerrar sesión')
    }
  })

  it('define todos los tokens CSS --sidebar-* y --topbar-* en themes.css para los 4 temas sin overrides conflictivos', () => {
    const themesCss = readFileSync(
      resolve(__dirname, '../../../assets/styles/themes.css'),
      'utf8'
    )

    const requiredThemeSelectors = [
      '[data-theme="default"]',
      '[data-theme="light"]',
      '[data-theme="dark"]',
      '[data-theme="salmon"]'
    ]
    for (const sel of requiredThemeSelectors) {
      expect(themesCss).toContain(sel)
    }

    const requiredTokens = [
      '--app-bg:',
      '--app-text:',
      '--sidebar-bg:',
      '--sidebar-border:',
      '--sidebar-brand-title:',
      '--sidebar-role-bg:',
      '--sidebar-item-text:',
      '--sidebar-item-hover-bg:',
      '--sidebar-item-active-bg:',
      '--sidebar-item-active-text:',
      '--sidebar-logout-bg:',
      '--sidebar-logout-text:',
      '--topbar-bg:',
      '--topbar-border:',
      '--topbar-btn-bg:',
      '--topbar-avatar-bg:',
      '--topbar-badge-bg:'
    ]
    for (const token of requiredTokens) {
      // Every token must be defined across all 4 theme blocks
      const occurrences = themesCss.split(token).length - 1
      expect(occurrences).toBeGreaterThanOrEqual(4)
    }

    // Ensure legacy hardcoded sidebar active overrides that broke color consistency across roles are gone
    expect(themesCss).not.toMatch(/\[data-theme="(dark|light|salmon|default)"\]\s+\.sidebar\s+\.(menu-item|nav-btn)\.active/)
    expect(themesCss).not.toMatch(/\[data-theme="salmon"\]\s+\.topbar\s+\.menu-button/)
  })

  it('evita fugas globales de .role-pill hacia el sidebar desde supervisor.css y docente.css', () => {
    const supervisorCss = readFileSync(
      resolve(__dirname, '../../../assets/styles/supervisor.css'),
      'utf8'
    )
    const docenteCss = readFileSync(
      resolve(__dirname, '../../../assets/styles/docente.css'),
      'utf8'
    )

    // No top-level unscoped ".role-pill {" rule that could bleed into .sidebar .role-pill
    expect(supervisorCss).not.toMatch(/^\.role-pill\s*\{/m)
    expect(supervisorCss).not.toMatch(/^\[data-theme="dark"\]\s+\.role-pill\s*\{/m)
    expect(docenteCss).not.toMatch(/^\.role-pill\s*\{/m)
  })
})
