import { ref } from 'vue'

export const themes = [
  {
    id: 'default',
    name: 'Predeterminado',
    subtitle: 'Tema institucional clásico con tonos azul pizarra e índigo',
    primaryColor: '#4051a3',
    sidebarBg: '#172033',
    headerBg: '#ffffff',
    bgPreview: '#f5f6fa'
  },
  {
    id: 'light',
    name: 'Modo Claro',
    subtitle: 'Diseño limpio y minimalista con fondos blancos y grises suaves',
    primaryColor: '#2563eb',
    sidebarBg: '#ffffff',
    headerBg: '#ffffff',
    bgPreview: '#f8fafc'
  },
  {
    id: 'dark',
    name: 'Modo Oscuro',
    subtitle: 'Tonos oscuros elegantes de alto contraste para baja luminosidad',
    primaryColor: '#4f46e5',
    sidebarBg: '#0c1220',
    headerBg: '#0c1220',
    bgPreview: '#090d16'
  },
  {
    id: 'salmon',
    name: 'Salmón Institucional',
    subtitle: 'Paleta cálida tradicional inspirada en la pantalla de inicio de sesión',
    primaryColor: '#a6173a',
    sidebarBg: '#800d28',
    headerBg: '#ffffff',
    bgPreview: '#fdf5f7'
  }
]

/**
 * Obtiene el identificador del usuario actualmente autenticado
 * para asegurar personalizaciones individuales e independientes.
 */
export function getCurrentUserIdentifier() {
  if (typeof window === 'undefined') return null
  try {
    const raw = window.localStorage?.getItem('casa-cultura-user') || window.sessionStorage?.getItem('casa-cultura-user')
    if (raw) {
      const u = JSON.parse(raw)
      return u?.nombreUsuario || u?.username || (u?.id ? `id_${u.id}` : null)
    }
  } catch {
    // Si no se puede parsear, fallback a null
  }
  return null
}

/**
 * Genera la clave de almacenamiento específica por usuario.
 * Si no hay usuario autenticado (ej. pantalla pública o login previo),
 * utiliza la clave genérica 'casa-cultura-theme'.
 */
export function getThemeStorageKey(userIdentifier) {
  const user = userIdentifier || getCurrentUserIdentifier()
  return user ? `casa-cultura-theme_${user}` : 'casa-cultura-theme'
}

export function getStoredTheme(userIdentifier) {
  if (typeof window !== 'undefined' && window.localStorage) {
    try {
      const key = getThemeStorageKey(userIdentifier)
      const theme = window.localStorage.getItem(key)
      if (theme) return theme
      // Si el usuario no tiene preferencia aún pero existe una global previa, o default
      return 'default'
    } catch {
      return 'default'
    }
  }
  return 'default'
}

const currentTheme = ref(getStoredTheme())

export function useTheme() {
  function applyTheme(themeId, userIdentifier) {
    const validThemes = ['default', 'light', 'dark', 'salmon']
    const selected = validThemes.includes(themeId) ? themeId : 'default'
    currentTheme.value = selected

    if (typeof window !== 'undefined' && window.localStorage) {
      try {
        const key = getThemeStorageKey(userIdentifier)
        window.localStorage.setItem(key, selected)
      } catch {
        // Ignorar en entornos sin storage
      }
    }

    if (typeof document !== 'undefined' && document.documentElement) {
      document.documentElement.setAttribute('data-theme', selected)
      const themeColorMap = {
        default: '#4051a3',
        light: '#2563eb',
        dark: '#0c1220',
        salmon: '#a6173a'
      }
      const metaThemeColor = document.querySelector('meta[name="theme-color"]')
      if (metaThemeColor) {
        metaThemeColor.setAttribute('content', themeColorMap[selected] || '#4051a3')
      }
    }
  }

  function initTheme(userIdentifier) {
    const saved = getStoredTheme(userIdentifier)
    applyTheme(saved, userIdentifier)
  }

  return {
    themes,
    currentTheme,
    applyTheme,
    initTheme,
    getCurrentUserIdentifier,
    getThemeStorageKey
  }
}
