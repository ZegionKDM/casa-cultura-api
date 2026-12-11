import { describe, it, expect, beforeAll, beforeEach, vi } from 'vitest'
import { flushPromises } from '@vue/test-utils'
import { decodeJwtPayload, isTokenValid, extractRoleFromToken, getTokenRemainingMs } from '../../utils/jwt.js'
import {
  INACTIVITY_LIMIT_MS,
  LAST_ACTIVITY_KEY,
  createSessionActivityManager,
  resetActivityThrottleForTests,
} from '../../services/sessionActivity.js'

function createStorageMock() {
  let store = {}
  return {
    getItem: (key) => (Object.prototype.hasOwnProperty.call(store, key) ? store[key] : null),
    setItem: (key, value) => { store[key] = String(value) },
    removeItem: (key) => { delete store[key] },
    clear: () => { store = {} },
  }
}

function makeJwt(role, offsetSeconds = 7200) {
  const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))
  const payload = btoa(JSON.stringify({
    sub: 'usuario_prueba',
    role,
    exp: Math.floor(Date.now() / 1000) + offsetSeconds,
  }))
  return `${header}.${payload}.signature`
}

describe('Endurecimiento de Seguridad en Frontend (JWT, Router Guards y Cambio Obligatorio)', () => {
  let router

  beforeAll(async () => {
    Object.defineProperty(window, 'localStorage', { value: createStorageMock(), configurable: true })
    Object.defineProperty(window, 'sessionStorage', { value: createStorageMock(), configurable: true })
    const mod = await import('../index.js')
    router = mod.default
  })

  beforeEach(async () => {
    localStorage.clear()
    sessionStorage.clear()
    resetActivityThrottleForTests()
    await router.push('/login')
  })

  it('valida correctamente la expiración (exp) y el rol dentro del token JWT', () => {
    const validToken = makeJwt('SUPER_ADMIN', 7200)
    const expiredToken = makeJwt('SUPER_ADMIN', -60)

    expect(decodeJwtPayload(validToken)?.role).toBe('SUPER_ADMIN')
    expect(extractRoleFromToken(validToken)).toBe('SUPER_ADMIN')
    expect(isTokenValid(validToken)).toBe(true)
    expect(isTokenValid(expiredToken)).toBe(false)
    expect(isTokenValid('token-invalido')).toBe(false)
  })

  it('bloquea acceso directo por URL a /admin/diplomas y demás rutas privadas sin sesión y redirige a /login', async () => {
    for (const privatePath of ['/admin/diplomas', '/admin/dashboard', '/supervisor', '/docente', '/alumno']) {
      await router.push(privatePath)
      expect(router.currentRoute.value.path).toBe('/login')
    }
  })

  it('limpia la sesión y redirige a /login?expired=true cuando el JWT ha expirado', async () => {
    localStorage.setItem('casa-cultura-token', makeJwt('SUPER_ADMIN', -120))
    localStorage.setItem('casa-cultura-user', JSON.stringify({ nombreUsuario: 'admin', rol: 'SUPER_ADMIN' }))

    await router.push('/admin/diplomas')
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.expired).toBe('true')
    expect(localStorage.getItem('casa-cultura-token')).toBeNull()
    expect(localStorage.getItem('casa-cultura-user')).toBeNull()
  })

  it('bloquea acceso cuando el rol no coincide o fue manipulado en localStorage', async () => {
    // Supervisor intentando acceder a /admin/diplomas
    localStorage.setItem('casa-cultura-token', makeJwt('SUPERVISOR', 3600))
    localStorage.setItem('casa-cultura-user', JSON.stringify({ nombreUsuario: 'sup', rol: 'SUPERVISOR' }))
    await router.push('/admin/diplomas')
    expect(router.currentRoute.value.path).toBe('/login')

    // Usuario manipula localStorage para ponerse SUPER_ADMIN teniendo JWT de ALUMNO
    localStorage.setItem('casa-cultura-token', makeJwt('ALUMNO', 3600))
    localStorage.setItem('casa-cultura-user', JSON.stringify({ nombreUsuario: 'alu', rol: 'SUPER_ADMIN' }))
    await router.push('/admin/diplomas')
    expect(router.currentRoute.value.path).toBe('/login')
    expect(localStorage.getItem('casa-cultura-token')).toBeNull()
  })

  it('bloquea paneles privados si mustChangePassword === true y exige cambio de contraseña en /login', async () => {
    localStorage.setItem('casa-cultura-token', makeJwt('SUPER_ADMIN', 3600))
    localStorage.setItem('casa-cultura-user', JSON.stringify({
      nombreUsuario: 'superadmin',
      rol: 'SUPER_ADMIN',
      mustChangePassword: true,
      debeCambiarPassword: true,
    }))

    await router.push('/admin/diplomas')
    expect(router.currentRoute.value.path).toBe('/login')

    // Una vez cambiado (mustChangePassword: false), permite el acceso
    localStorage.setItem('casa-cultura-user', JSON.stringify({
      nombreUsuario: 'superadmin',
      rol: 'SUPER_ADMIN',
      mustChangePassword: false,
      debeCambiarPassword: false,
    }))

    await router.push('/admin/diplomas')
    expect(router.currentRoute.value.path).toBe('/admin/diplomas')
  })

  it('renueva silenciosamente el JWT cuando hay actividad y faltan menos de 30 minutos para vencer', async () => {
    let currentNow = Date.now()
    const initialExpSec = Math.floor((currentNow + 25 * 60 * 1000) / 1000)
    const freshExpSec = Math.floor((currentNow + 2 * 60 * 60 * 1000) / 1000)

    const encodeToken = (exp) => {
      const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))
      const payload = btoa(JSON.stringify({ sub: 'superadmin', role: 'SUPER_ADMIN', exp }))
      return `${header}.${payload}.sig`
    }

    const initialToken = encodeToken(initialExpSec)
    const refreshedToken = encodeToken(freshExpSec)
    localStorage.setItem('casa-cultura-token', initialToken)
    localStorage.setItem('casa-cultura-user', JSON.stringify({ nombreUsuario: 'superadmin', rol: 'SUPER_ADMIN', mustChangePassword: false }))

    const refreshFn = vi.fn().mockResolvedValue({
      token: refreshedToken,
      type: 'Bearer',
      expiresIn: INACTIVITY_LIMIT_MS,
      mustChangePassword: false,
    })
    const onExpire = vi.fn()

    const manager = createSessionActivityManager({
      refreshFn,
      onExpire,
      nowFn: () => currentNow,
      checkIntervalMs: 60_000,
    })

    manager.start()
    expect(manager.isActive()).toBe(true)

    // Simular interacción real del usuario (click) después de 35s (supera throttle de 30s)
    currentNow += 35_000
    window.dispatchEvent(new Event('click'))
    await flushPromises()

    expect(refreshFn).toHaveBeenCalledTimes(1)
    expect(refreshFn).toHaveBeenCalledWith(initialToken)
    expect(localStorage.getItem('casa-cultura-token')).toBe(refreshedToken)
    expect(getTokenRemainingMs(localStorage.getItem('casa-cultura-token'), currentNow)).toBeGreaterThan(90 * 60 * 1000)
    expect(Number(localStorage.getItem(LAST_ACTIVITY_KEY))).toBe(currentNow)
    expect(onExpire).not.toHaveBeenCalled()

    manager.stop()
  })

  it('cierra la sesión y limpia storage tras 2 horas continuas sin actividad', async () => {
    let currentNow = Date.now()
    const validFarExp = Math.floor((currentNow + 4 * 60 * 60 * 1000) / 1000)
    const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))
    const payload = btoa(JSON.stringify({ sub: 'supervisor', role: 'SUPERVISOR', exp: validFarExp }))
    const token = `${header}.${payload}.sig`

    localStorage.setItem('casa-cultura-token', token)
    localStorage.setItem('casa-cultura-user', JSON.stringify({ nombreUsuario: 'supervisor', rol: 'SUPERVISOR' }))

    const refreshFn = vi.fn()
    const onExpire = vi.fn()

    const manager = createSessionActivityManager({
      refreshFn,
      onExpire,
      nowFn: () => currentNow,
      checkIntervalMs: 60_000,
    })

    manager.start()

    // Avanzar exactamente 2 horas sin registrar ninguna actividad
    currentNow += INACTIVITY_LIMIT_MS
    const result = await manager.checkSession()

    expect(result.status).toBe('expired')
    expect(onExpire).toHaveBeenCalledTimes(1)
    expect(refreshFn).not.toHaveBeenCalled()
    expect(localStorage.getItem('casa-cultura-token')).toBeNull()
    expect(localStorage.getItem('casa-cultura-user')).toBeNull()
    expect(localStorage.getItem(LAST_ACTIVITY_KEY)).toBeNull()
    expect(manager.isActive()).toBe(false)
  })
})
