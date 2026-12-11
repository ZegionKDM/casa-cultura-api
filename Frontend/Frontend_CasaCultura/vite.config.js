import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import vueDevTools from 'vite-plugin-vue-devtools'
import { VitePWA } from 'vite-plugin-pwa'

const BUILD_TIMESTAMP = new Date().toISOString()
const BUILD_VERSION =
  process.env.VITE_APP_VERSION ||
  `${BUILD_TIMESTAMP.replace(/[-:.TZ]/g, '').slice(0, 14)}-${Math.random().toString(36).slice(2, 8)}`

function appVersionManifestPlugin(version, builtAt) {
  const payload = JSON.stringify({ version, builtAt }, null, 2)
  return {
    name: 'sigec-version-manifest',
    configureServer(server) {
      server.middlewares.use('/version.json', (_req, res) => {
        res.setHeader('Content-Type', 'application/json; charset=utf-8')
        res.setHeader('Cache-Control', 'no-store, no-cache, must-revalidate')
        res.end(payload)
      })
    },
    generateBundle() {
      this.emitFile({
        type: 'asset',
        fileName: 'version.json',
        source: payload,
      })
    },
  }
}

// https://vite.dev/config/
export default defineConfig({
  define: {
    __APP_BUILD_VERSION__: JSON.stringify(BUILD_VERSION),
    __APP_BUILD_TIMESTAMP__: JSON.stringify(BUILD_TIMESTAMP),
  },
  plugins: [
    vue(),
    vueDevTools(),
    appVersionManifestPlugin(BUILD_VERSION, BUILD_TIMESTAMP),
    VitePWA({
      registerType: 'autoUpdate',
      injectRegister: 'auto',
      manifest: {
        name: 'SIGEC - Casa de la Cultura de Tlaxiaco',
        short_name: 'SIGEC Tlaxiaco',
        description: 'Sistema de Gestión Escolar y Cultural de la Heroica Ciudad de Tlaxiaco',
        lang: 'es-MX',
        display: 'standalone',
        orientation: 'any',
        start_url: '/',
        scope: '/',
        theme_color: '#4051a3',
        background_color: '#f5f6fa',
        icons: [
          {
            src: 'pwa-192x192.png',
            sizes: '192x192',
            type: 'image/png',
            purpose: 'any',
          },
          {
            src: 'pwa-512x512.png',
            sizes: '512x512',
            type: 'image/png',
            purpose: 'any',
          },
          {
            src: 'pwa-maskable-512x512.png',
            sizes: '512x512',
            type: 'image/png',
            purpose: 'maskable',
          },
        ],
      },
      workbox: {
        globPatterns: ['**/*.{js,css,html,ico,png,svg,woff,woff2}'],
        globIgnores: ['**/version.json'],
        cleanupOutdatedCaches: true,
        clientsClaim: true,
        skipWaiting: true,
        navigateFallback: '/index.html',
        navigateFallbackDenylist: [/^\/api\//, /^\/uploads\//, /^\/version\.json$/],
        runtimeCaching: [
          {
            // Siempre consultar versión más reciente en red para disparar recarga automática tras despliegues
            urlPattern: /\/version\.json(\?.*)?$/i,
            handler: 'NetworkOnly',
          },
          {
            // Regla crítica de seguridad: jamás cachear respuestas del backend (/api/**) ni datos con JWT
            urlPattern: /\/api(\/|$)/i,
            handler: 'NetworkOnly',
          },
          {
            // Evitar almacenamiento en caché de archivos privados subidos por usuarios
            urlPattern: /\/uploads(\/|$)/i,
            handler: 'NetworkOnly',
          },
        ],
      },
    }),
  ],
  server: {
    proxy: {
      '/api/v1/events/stream': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        timeout: 0,
        proxyTimeout: 0,
        headers: {
          'Accept-Encoding': 'identity',
        },
      },
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/uploads': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
})
