import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { existsSync, readFileSync, statSync } from 'node:fs'
import { resolve } from 'node:path'

import { resetPwaStateForTests } from '../usePwa.js'
import PwaOfflineBanner from '../../components/common/PwaOfflineBanner.vue'
import PwaInstallButton from '../../components/common/PwaInstallButton.vue'

const PROJECT_ROOT = process.cwd()
const SRC_ROOT = resolve(PROJECT_ROOT, 'src')
const PUBLIC_ROOT = resolve(PROJECT_ROOT, 'public')
const EMOJI_REGEX = /[\u{1F300}-\u{1FAFF}\u{2600}-\u{27BF}]/u

function setNavigatorOnline(value) {
  Object.defineProperty(window.navigator, 'onLine', {
    value,
    configurable: true,
  })
}

function mockStandaloneMedia(isStandalone) {
  Object.defineProperty(window, 'matchMedia', {
    writable: true,
    configurable: true,
    value: vi.fn().mockImplementation((query) => ({
      matches: query === '(display-mode: standalone)' ? isStandalone : false,
      media: query,
      onchange: null,
      addListener: vi.fn(),
      removeListener: vi.fn(),
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      dispatchEvent: vi.fn(),
    })),
  })
}

describe('Soporte PWA (Manifest, Workbox NetworkOnly, Offline, Instalación y Safe Area)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    setNavigatorOnline(true)
    mockStandaloneMedia(false)
    resetPwaStateForTests()
  })

  afterEach(() => {
    resetPwaStateForTests()
  })

  it('index.html incluye metadatos móviles Android/iOS y viewport-fit=cover', () => {
    const html = readFileSync(resolve(PROJECT_ROOT, 'index.html'), 'utf8')
    expect(html).toContain('viewport-fit=cover')
    expect(html).toContain('name="theme-color"')
    expect(html).toContain('name="apple-mobile-web-app-capable" content="yes"')
    expect(html).toContain('name="apple-mobile-web-app-status-bar-style" content="default"')
    expect(html).toContain('name="apple-mobile-web-app-title" content="SIGEC Tlaxiaco"')
    expect(html).toContain('rel="apple-touch-icon"')
    expect(html).toContain('/apple-touch-icon.png')
  })

  it('existen los iconos PWA generados en public/ (192, 512, maskable y apple-touch-icon)', () => {
    const icons = [
      'pwa-192x192.png',
      'pwa-512x512.png',
      'pwa-maskable-512x512.png',
      'apple-touch-icon.png',
    ]
    for (const file of icons) {
      const fullPath = resolve(PUBLIC_ROOT, file)
      expect(existsSync(fullPath), `Missing icon ${file}`).toBe(true)
      expect(statSync(fullPath).size).toBeGreaterThan(1000)
    }
  })

  it('vite.config.js configura VitePWA con manifest institucional y regla crítica NetworkOnly para /api/**', () => {
    const configSrc = readFileSync(resolve(PROJECT_ROOT, 'vite.config.js'), 'utf8')
    expect(configSrc).toContain('VitePWA')
    expect(configSrc).toContain("registerType: 'autoUpdate'")
    expect(configSrc).toContain('SIGEC - Casa de la Cultura de Tlaxiaco')
    expect(configSrc).toContain('SIGEC Tlaxiaco')
    expect(configSrc).toContain("display: 'standalone'")
    expect(configSrc).toContain("start_url: '/'")
    expect(configSrc).toContain("scope: '/'")
    expect(configSrc).toContain("purpose: 'maskable'")
    expect(configSrc).toContain("handler: 'NetworkOnly'")
    expect(configSrc).toContain('/api')
    expect(configSrc).toContain('navigateFallbackDenylist')
  })

  it('PwaOfflineBanner muestra aviso discreto al perder red y confirma al reconectar', async () => {
    const wrapper = mount(PwaOfflineBanner)
    expect(wrapper.find('[data-testid="pwa-network-banner"]').exists()).toBe(false)

    setNavigatorOnline(false)
    window.dispatchEvent(new Event('offline'))
    await flushPromises()

    const offlineBanner = wrapper.find('[data-testid="pwa-network-banner"]')
    expect(offlineBanner.exists()).toBe(true)
    expect(offlineBanner.text()).toContain('Sin conexión a internet')

    setNavigatorOnline(true)
    window.dispatchEvent(new Event('online'))
    await flushPromises()

    const onlineBanner = wrapper.find('[data-testid="pwa-network-banner"]')
    expect(onlineBanner.exists()).toBe(true)
    expect(onlineBanner.text()).toContain('Conexión a internet restablecida')
    wrapper.unmount()
  })

  it('PwaInstallButton solo se muestra tras beforeinstallprompt, ejecuta prompt() y se oculta al instalar', async () => {
    const wrapper = mount(PwaInstallButton, { props: { variant: 'login' } })
    expect(wrapper.find('[data-testid="pwa-install-btn"]').exists()).toBe(false)

    const promptMock = vi.fn().mockResolvedValue(undefined)
    const beforeInstallEvent = new Event('beforeinstallprompt')
    beforeInstallEvent.preventDefault = vi.fn()
    beforeInstallEvent.prompt = promptMock
    beforeInstallEvent.userChoice = Promise.resolve({ outcome: 'accepted', platform: 'web' })

    window.dispatchEvent(beforeInstallEvent)
    await flushPromises()

    expect(beforeInstallEvent.preventDefault).toHaveBeenCalledTimes(1)
    const btn = wrapper.find('[data-testid="pwa-install-btn"]')
    expect(btn.exists()).toBe(true)
    expect(btn.text()).toContain('Instalar App')

    await btn.trigger('click')
    await flushPromises()

    expect(promptMock).toHaveBeenCalledTimes(1)
    expect(wrapper.find('[data-testid="pwa-install-btn"]').exists()).toBe(false)
    wrapper.unmount()
  })

  it('PwaInstallButton permanece oculto cuando la app ya se ejecuta en modo standalone', async () => {
    mockStandaloneMedia(true)
    resetPwaStateForTests()

    const wrapper = mount(PwaInstallButton, { props: { variant: 'card' } })
    const beforeInstallEvent = new Event('beforeinstallprompt')
    beforeInstallEvent.preventDefault = vi.fn()
    beforeInstallEvent.prompt = vi.fn()
    beforeInstallEvent.userChoice = Promise.resolve({ outcome: 'dismissed' })

    window.dispatchEvent(beforeInstallEvent)
    await flushPromises()

    expect(wrapper.find('[data-testid="pwa-install-card"]').exists()).toBe(false)
    wrapper.unmount()
  })

  it('respeta áreas seguras (safe-area-inset), evita desbordamiento horizontal y no contiene emojis en UI PWA', () => {
    const mainCss = readFileSync(resolve(SRC_ROOT, 'assets/main.css'), 'utf8')
    const topbarSrc = readFileSync(resolve(SRC_ROOT, 'components/common/AppTopbar.vue'), 'utf8')
    const dashboardLayoutSrc = readFileSync(resolve(SRC_ROOT, 'components/DashboardLayout.vue'), 'utf8')
    const adminCss = readFileSync(resolve(SRC_ROOT, 'assets/styles/admin-module.css'), 'utf8')
    const offlineSrc = readFileSync(resolve(SRC_ROOT, 'components/common/PwaOfflineBanner.vue'), 'utf8')
    const installSrc = readFileSync(resolve(SRC_ROOT, 'components/common/PwaInstallButton.vue'), 'utf8')

    expect(mainCss).toContain('env(safe-area-inset-top')
    expect(mainCss).toContain('env(safe-area-inset-bottom')
    expect(mainCss).toContain('overflow-x: hidden')
    expect(topbarSrc).toContain('env(safe-area-inset-top')
    expect(dashboardLayoutSrc).toContain('env(safe-area-inset-bottom')
    expect(adminCss).toContain('env(safe-area-inset-bottom')

    expect(offlineSrc).toContain('no-print')
    expect(offlineSrc).toContain('@media print')
    expect(installSrc).toContain('no-print')
    expect(installSrc).toContain('@media print')
    expect(EMOJI_REGEX.test(offlineSrc)).toBe(false)
    expect(EMOJI_REGEX.test(installSrc)).toBe(false)
  })
})
