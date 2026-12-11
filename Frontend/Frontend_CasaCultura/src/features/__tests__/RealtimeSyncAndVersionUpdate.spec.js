import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { createRealtimeSyncClient, parseSseFrame } from '../../services/realtimeSyncService.js'
import { createAppVersionUpdater } from '../../composables/useAppVersionUpdater.js'
import { hasOpenEditingModal } from '../../utils/activeModalGuard.js'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const FRONTEND_ROOT = path.resolve(__dirname, '../../../')

function createMockSseStream(chunks, { keepOpen = false } = {}) {
  const encoder = new TextEncoder()
  let index = 0
  return {
    getReader() {
      return {
        async read() {
          if (index < chunks.length) {
            const value = encoder.encode(chunks[index++])
            return { value, done: false }
          }
          if (keepOpen) {
            return new Promise(() => {})
          }
          return { value: undefined, done: true }
        },
      }
    },
  }
}

function createMemoryStorage() {
  const store = new Map()
  return {
    getItem: (k) => (store.has(k) ? store.get(k) : null),
    setItem: (k, v) => store.set(k, String(v)),
    removeItem: (k) => store.delete(k),
    clear: () => store.clear(),
  }
}

describe('Sincronización en tiempo real (SSE) y actualización automática de versión', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    document.body.innerHTML = ''
    Object.defineProperty(window, 'sessionStorage', {
      value: createMemoryStorage(),
      configurable: true,
    })
  })

  afterEach(() => {
    vi.useRealTimers()
    document.body.innerHTML = ''
  })

  it('parsea frames SSE de mutación e ignora comentarios heartbeat', () => {
    expect(parseSseFrame(': heartbeat')).toBeNull()

    const parsed = parseSseFrame(
      'id: 42\nevent: mutation\ndata: {"modulo":"ALUMNOS","accion":"UPDATED","timestamp":"2026-06-01T10:00:00Z"}'
    )
    expect(parsed).toEqual({
      id: '42',
      event: 'mutation',
      data: {
        modulo: 'ALUMNOS',
        accion: 'UPDATED',
        timestamp: '2026-06-01T10:00:00Z',
      },
    })
  })

  it('conecta con Authorization Bearer, aplica debounce de 300ms y agrupa eventos por módulo', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      body: createMockSseStream(
        [
          'event: connected\ndata: {"status":"CONNECTED"}\n\n',
          ': heartbeat\n\n',
          'event: mutation\ndata: {"modulo":"ALUMNOS","accion":"CREATED","timestamp":"2026-06-01T10:00:01Z"}\n\n',
          'event: mutation\ndata: {"modulo":"PAGOS","accion":"UPDATED","timestamp":"2026-06-01T10:00:02Z"}\n\n',
        ],
        { keepOpen: true }
      ),
    })

    const client = createRealtimeSyncClient({
      fetchImpl: fetchMock,
      getToken: () => 'fake-jwt-token',
      canConnect: () => true,
      streamUrl: '/api/v1/events/stream',
    })

    const handler = vi.fn()
    client.subscribe(handler, { modules: ['ALUMNOS', 'PAGOS'], debounceMs: 300 })

    // Permitir que la lectura del stream procese los chunks
    await vi.advanceTimersByTimeAsync(10)

    expect(fetchMock).toHaveBeenCalledTimes(1)
    const [url, options] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/v1/events/stream')
    expect(url).not.toContain('token=')
    expect(options.headers.Authorization).toBe('Bearer fake-jwt-token')
    expect(options.headers.Accept).toBe('text/event-stream')
    expect(client.isConnected.value).toBe(true)

    // Antes de los 300ms no debe haber disparado todavía
    expect(handler).not.toHaveBeenCalled()

    await vi.advanceTimersByTimeAsync(310)
    expect(handler).toHaveBeenCalledTimes(1)
    expect(handler.mock.calls[0][0].modules).toEqual(['ALUMNOS', 'PAGOS'])
    expect(handler.mock.calls[0][0].events).toHaveLength(2)

    client.stop()
    expect(client.isConnected.value).toBe(false)
  })

  it('se reconecta automáticamente tras una desconexión y se detiene al cerrar sesión', async () => {
    let callCount = 0
    const fetchMock = vi.fn().mockImplementation(async () => {
      callCount += 1
      if (callCount === 1) {
        return {
          ok: true,
          status: 200,
          body: createMockSseStream(['event: connected\ndata: {"status":"CONNECTED"}\n\n'], { keepOpen: false }),
        }
      }
      return {
        ok: true,
        status: 200,
        body: createMockSseStream(
          ['event: mutation\ndata: {"modulo":"TALLERES","accion":"UPDATED"}\n\n'],
          { keepOpen: true }
        ),
      }
    })

    const client = createRealtimeSyncClient({
      fetchImpl: fetchMock,
      getToken: () => 'jwt-reconnect',
      canConnect: () => true,
      retryDelaysMs: [500, 1000],
    })

    const handler = vi.fn()
    client.subscribe(handler, { modules: ['TALLERES'], debounceMs: 50 })

    await vi.advanceTimersByTimeAsync(20)
    expect(fetchMock).toHaveBeenCalledTimes(1)

    // Tras el backoff de 500ms debe reconectarse
    await vi.advanceTimersByTimeAsync(600)
    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(handler).toHaveBeenCalledTimes(1)

    // Al dispararse sigec:session-cleared debe detenerse inmediatamente
    window.dispatchEvent(new CustomEvent('sigec:session-cleared'))
    expect(client.isConnected.value).toBe(false)
  })

  it('protege modales y formularios abiertos difiriendo refrescos hasta que el modal se cierra', async () => {
    const backdrop = document.createElement('div')
    backdrop.className = 'modal-backdrop'
    document.body.appendChild(backdrop)
    expect(hasOpenEditingModal()).toBe(true)

    let modalClosedCallback = null
    const client = createRealtimeSyncClient({
      fetchImpl: vi.fn().mockReturnValue(new Promise(() => {})),
      getToken: () => 'jwt-modal',
      canConnect: () => true,
      hasModalOpen: () => document.querySelector('.modal-backdrop') !== null,
      waitModalClosed: (cb) => {
        modalClosedCallback = cb
        return () => {
          modalClosedCallback = null
        }
      },
    })

    const handler = vi.fn()
    client.subscribe(handler, { modules: ['ASISTENCIAS'], debounceMs: 300, deferWhenModalOpen: true })
    client.dispatchEvent({ modulo: 'ASISTENCIAS', accion: 'CREATED', timestamp: '2026-06-01T12:00:00Z' })

    await vi.advanceTimersByTimeAsync(400)
    // El modal sigue abierto: no debe refrescar ni cerrarlo
    expect(handler).not.toHaveBeenCalled()
    expect(document.querySelector('.modal-backdrop')).not.toBeNull()

    // Al cerrarse el modal, el refresco pendiente se aplica automáticamente
    backdrop.remove()
    modalClosedCallback?.()
    expect(handler).toHaveBeenCalledTimes(1)
    expect(handler.mock.calls[0][0].modules).toEqual(['ASISTENCIAS'])

    client.stop()
  })

  it('detecta nueva versión en /version.json y recarga automáticamente cuando no hay modales abiertos', async () => {
    const reloadSpy = vi.fn()
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      json: async () => ({ version: 'build-v2', builtAt: '2026-06-01T15:00:00Z' }),
    })

    const updater = createAppVersionUpdater({
      currentVersion: 'build-v1',
      fetchImpl: fetchMock,
      reloadFn: reloadSpy,
      hasModalOpen: () => false,
    })

    const detected = await updater.checkForUpdate()
    expect(detected).toBe(true)
    expect(reloadSpy).toHaveBeenCalledTimes(1)
    expect(window.sessionStorage.getItem('sigec-reloaded-version')).toBe('build-v2')
  })

  it('muestra aviso discreto y difiere la recarga de versión si hay un formulario/modal abierto', async () => {
    const reloadSpy = vi.fn()
    let modalOpen = true
    let resumeOnClose = null

    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      json: async () => ({ version: 'build-v3', builtAt: '2026-06-01T16:00:00Z' }),
    })

    const updater = createAppVersionUpdater({
      currentVersion: 'build-v1',
      fetchImpl: fetchMock,
      reloadFn: reloadSpy,
      hasModalOpen: () => modalOpen,
      waitModalClosed: (cb) => {
        resumeOnClose = cb
        return () => {
          resumeOnClose = null
        }
      },
    })

    const detected = await updater.checkForUpdate()
    expect(detected).toBe(true)
    expect(updater.updateAvailable.value).toBe(true)
    expect(reloadSpy).not.toHaveBeenCalled()

    // Al cerrarse el modal, aplica automáticamente la nueva versión
    modalOpen = false
    resumeOnClose?.()
    expect(reloadSpy).toHaveBeenCalledTimes(1)
  })

  it('configura nginx.conf y vite.config.js correctamente para SSE y actualización sin caché', () => {
    const nginxConf = fs.readFileSync(path.join(FRONTEND_ROOT, 'nginx.conf'), 'utf-8')
    const viteConf = fs.readFileSync(path.join(FRONTEND_ROOT, 'vite.config.js'), 'utf-8')

    // Reglas SSE en Nginx
    expect(nginxConf).toContain('location = /api/v1/events/stream')
    expect(nginxConf).toContain('proxy_buffering off;')
    expect(nginxConf).toContain('proxy_cache off;')
    expect(nginxConf).toContain('proxy_http_version 1.1;')
    expect(nginxConf).toContain("proxy_set_header Connection '';")
    expect(nginxConf).toContain('proxy_read_timeout 3600s;')
    expect(nginxConf).toContain('X-Accel-Buffering "no"')

    // Reglas no-cache en Nginx para shell HTML, SW, manifest y version.json
    expect(nginxConf).toContain('location = /index.html')
    expect(nginxConf).toContain('location = /sw.js')
    expect(nginxConf).toContain('location = /registerSW.js')
    expect(nginxConf).toContain('location = /manifest.webmanifest')
    expect(nginxConf).toContain('location = /version.json')
    expect(nginxConf).toContain('no-store, no-cache, must-revalidate')

    // Reglas Vite / PWA para version.json
    expect(viteConf).toContain('version.json')
    expect(viteConf).toContain('__APP_BUILD_VERSION__')
    expect(viteConf).toContain("registerType: 'autoUpdate'")
    expect(viteConf).toContain('skipWaiting: true')
    expect(viteConf).toContain('clientsClaim: true')
    expect(viteConf).toContain("handler: 'NetworkOnly'")
  })
})
