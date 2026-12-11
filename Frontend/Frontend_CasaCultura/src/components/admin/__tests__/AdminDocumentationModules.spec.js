import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount } from '@vue/test-utils'
import AdminSidebar from '../AdminSidebar.vue'
import AdminCredencialesView from '../../../features/admin/views/AdminCredencialesView.vue'
import AdminDiplomasView from '../../../features/admin/views/AdminDiplomasView.vue'
import router from '../../../router/index.js'

vi.mock('../../../services/superAdminService.js', () => ({
  getSuperAdminData: vi.fn().mockResolvedValue({
    alumnos: [
      { id: 1, nombre: 'Juan', apellidoPaterno: 'Pérez', matricula: 'ALU-2026-0001', correo: 'juan@test.com' }
    ],
    cursos: [
      { id: 10, nombre: 'Pintura al Óleo' }
    ],
    grupos: [
      { id: 20, cursoId: 10, nombre: 'Grupo A' }
    ],
    inscripciones: [
      { id: 30, alumnoId: 1, grupoId: 20, estado: 'ACTIVA' }
    ],
    docentes: [],
    ofertas: [],
    categorias: [],
    horarios: [],
    asignacionesDocentes: [],
    pagos: [],
    asistencias: [],
    usuarios: [],
    roles: []
  })
}))

function createMemoryStorage() {
  const store = new Map()
  return {
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => store.set(k, String(v)),
    removeItem: (k) => store.delete(k),
    clear: () => store.clear()
  }
}

describe('Super Admin - Módulos de Credenciales QR y Emisión de Diplomas', () => {
  let localStore
  let sessionStore

  beforeEach(() => {
    vi.clearAllMocks()
    localStore = createMemoryStorage()
    sessionStore = createMemoryStorage()
    Object.defineProperty(globalThis, 'localStorage', { value: localStore, writable: true, configurable: true })
    Object.defineProperty(globalThis, 'sessionStorage', { value: sessionStore, writable: true, configurable: true })
    if (typeof window !== 'undefined') {
      Object.defineProperty(window, 'localStorage', { value: localStore, writable: true, configurable: true })
      Object.defineProperty(window, 'sessionStorage', { value: sessionStore, writable: true, configurable: true })
    }
  })

  it('AdminSidebar muestra la sección DOCUMENTACIÓN con accesos a Credenciales QR y Emisión de Diplomas', () => {
    const wrapper = mount(AdminSidebar, {
      global: {
        plugins: [router]
      }
    })

    const sectionTitles = wrapper.findAll('.menu-title').map((el) => el.text().trim())
    expect(sectionTitles).toContain('DOCUMENTACIÓN')

    const controlIdx = sectionTitles.indexOf('CONTROL')
    const docsIdx = sectionTitles.indexOf('DOCUMENTACIÓN')
    const monetizacionIdx = sectionTitles.indexOf('MONETIZACIÓN Y ESTADÍSTICAS')
    expect(docsIdx).toBeGreaterThan(controlIdx)
    expect(docsIdx).toBeLessThan(monetizacionIdx)

    const links = wrapper.findAll('a.menu-item')
    const credLink = links.find((l) => l.attributes('href') === '/admin/credenciales')
    const dipLink = links.find((l) => l.attributes('href') === '/admin/diplomas')

    expect(credLink).toBeTruthy()
    expect(credLink.text()).toContain('Credenciales QR')
    expect(dipLink).toBeTruthy()
    expect(dipLink.text()).toContain('Emisión de Diplomas')
  })

  it('Vue Router resuelve /admin/credenciales y /admin/diplomas bajo AdminLayout y permite acceso a SUPER_ADMIN', async () => {
    const makeJwt = (role) => {
      const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))
      const payload = btoa(JSON.stringify({ sub: 'admin', role, exp: Math.floor(Date.now() / 1000) + 7200 }))
      return `${header}.${payload}.sig`
    }
    localStore.setItem('casa-cultura-token', makeJwt('SUPER_ADMIN'))
    localStore.setItem('casa-cultura-user', JSON.stringify({ id: 1, rol: 'ROLE_SUPER_ADMIN', debeCambiarPassword: false }))

    await router.push('/admin/credenciales')
    await router.isReady()
    expect(router.currentRoute.value.path).toBe('/admin/credenciales')
    expect(router.currentRoute.value.name).toBe('admin-credentials')
    expect(router.currentRoute.value.matched[0].path).toBe('/admin')
    expect(router.currentRoute.value.meta.requiresAdmin).toBe(true)

    await router.push('/admin/diplomas')
    expect(router.currentRoute.value.path).toBe('/admin/diplomas')
    expect(router.currentRoute.value.name).toBe('admin-diplomas')
    expect(router.currentRoute.value.matched[0].path).toBe('/admin')
    expect(router.currentRoute.value.meta.requiresAdmin).toBe(true)
  })

  it('Vue Router redirige a /login si un SUPERVISOR intenta acceder a /admin/credenciales o /admin/diplomas', async () => {
    const makeJwt = (role) => {
      const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))
      const payload = btoa(JSON.stringify({ sub: 'sup', role, exp: Math.floor(Date.now() / 1000) + 7200 }))
      return `${header}.${payload}.sig`
    }
    localStore.setItem('casa-cultura-token', makeJwt('SUPERVISOR'))
    localStore.setItem('casa-cultura-user', JSON.stringify({ id: 2, rol: 'ROLE_SUPERVISOR', debeCambiarPassword: false }))

    await router.push('/admin/credenciales')
    expect(router.currentRoute.value.path).toBe('/login')

    await router.push('/admin/diplomas')
    expect(router.currentRoute.value.path).toBe('/login')
  })

  it('AdminCredencialesView y AdminDiplomasView renderizan los módulos reutilizados con datos de Super Admin', async () => {
    const credWrapper = mount(AdminCredencialesView)
    await new Promise((r) => setTimeout(r, 30))
    await credWrapper.vm.$nextTick()
    expect(credWrapper.text()).toContain('Centro de Credenciales Estudiantiles')
    expect(credWrapper.text()).toContain('ALU-2026-0001')

    const dipWrapper = mount(AdminDiplomasView)
    await new Promise((r) => setTimeout(r, 30))
    await dipWrapper.vm.$nextTick()
    expect(dipWrapper.text()).toContain('Emisión de Diplomas y Reconocimientos')
    expect(dipWrapper.text()).toContain('Pintura al Óleo')
  })
})
