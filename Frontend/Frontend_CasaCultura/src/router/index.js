import { useTheme } from '../composables/useTheme'
import { createRouter, createWebHistory } from 'vue-router'
import { clearStoredSession, getStoredToken } from '../services/apiService'
import { isSessionInactive, markSessionActivity } from '../services/sessionActivity'
import { extractRoleFromToken, isTokenValid, userMustChangePassword } from '../utils/jwt'

// Layouts
import AdminLayout from '../layouts/AdminLayout.vue'

// Auth Feature
import LoginView from '../features/auth/views/LoginView.vue'

// Role Portals
import StudentPortalView from '../features/alumnos/views/StudentPortalView.vue'
import SupervisorPortalView from '../features/supervisor/views/SupervisorPortalView.vue'
import DocentePortalView from '../features/docentes/views/DocentePortalView.vue'

// Admin Features
import AdminDashboardView from '../features/dashboard/views/AdminDashboardView.vue'
import AdminUsuariosView from '../features/usuarios/views/AdminUsuariosView.vue'
import AdminRolesView from '../features/usuarios/views/AdminRolesView.vue'
import AdminAlumnosView from '../features/alumnos/views/AdminAlumnosView.vue'
import AdminDocentesView from '../features/docentes/views/AdminDocentesView.vue'
import AdminTalleresView from '../features/talleres/views/AdminTalleresView.vue'
import AdminHorariosView from '../features/horarios/views/AdminHorariosView.vue'
import AdminInscripcionesView from '../features/inscripciones/views/AdminInscripcionesView.vue'
import AdminAsistenciasView from '../features/asistencias/views/AdminAsistenciasView.vue'
import AdminPagosView from '../features/pagos/views/AdminPagosView.vue'
import AdminCredencialesView from '../features/admin/views/AdminCredencialesView.vue'
import AdminDiplomasView from '../features/admin/views/AdminDiplomasView.vue'
import AdminMonetizacionView from '../features/reportes/views/AdminMonetizacionView.vue'
import AdminReportesView from '../features/reportes/views/AdminReportesView.vue'
import AdminConfiguracionView from '../features/reportes/views/AdminConfiguracionView.vue'
import AdminBitacoraView from '../features/reportes/views/AdminBitacoraView.vue'
import AsistenciaQrView from '../features/asistencias/views/AsistenciaQrView.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/login',
      alias: '/',
      name: 'login',
      component: LoginView,
      meta: { public: true }
    },
    {
      path: '/alumno',
      name: 'student',
      component: StudentPortalView,
      meta: {
        requiresAuth: true,
        allowedRoles: ['ALUMNO']
      }
    },
    {
      path: '/supervisor',
      name: 'supervisor',
      component: SupervisorPortalView,
      meta: {
        requiresAuth: true,
        allowedRoles: ['SUPERVISOR']
      }
    },
    {
      path: '/docente',
      name: 'docente',
      component: DocentePortalView,
      meta: {
        title: 'Portal del Docente',
        subtitle: 'Panel de Control e Instrucción',
        requiresAuth: true,
        requiresTeacher: true,
        allowedRoles: ['DOCENTE']
      }
    },
    {
      path: '/asistencia/escaner-qr',
      name: 'asistencia-qr-scanner',
      component: AsistenciaQrView,
      props: { allowCamera: false },
      meta: {
        title: 'Escáner QR de Asistencia',
        subtitle: 'Terminal pública exclusiva para lector óptico USB-HID',
        publicUsbOnly: true
      }
    },
    {
      path: '/asistencia/escaner-qr-respaldo',
      name: 'asistencia-qr-protected',
      component: AsistenciaQrView,
      props: { allowCamera: true },
      meta: {
        title: 'Escáner QR de Asistencia (Respaldo)',
        subtitle: 'Terminal protegida con lector óptico USB-HID y cámara de respaldo',
        requiresAuth: true,
        allowedRoles: ['SUPER_ADMIN', 'SUPERVISOR']
      }
    },
    {
      path: '/super-admin',
      redirect: '/admin/dashboard',
    },
    {
      path: '/admin',
      component: AdminLayout,
      redirect: '/admin/dashboard',
      meta: {
        requiresAuth: true,
        requiresAdmin: true,
        allowedRoles: ['SUPER_ADMIN']
      },
      children: [
        {
          path: 'dashboard',
          name: 'admin-dashboard',
          component: AdminDashboardView,
          meta: {
            title: 'Dashboard',
            subtitle: 'Panel de Control Principal',
            type: 'dashboard',
            requiresAdmin: true
          }
        },
        {
          path: 'usuarios',
          name: 'admin-users',
          component: AdminUsuariosView,
          meta: {
            title: 'Usuarios',
            subtitle: 'Gestión de cuentas y accesos del sistema',
            type: 'users',
            requiresAdmin: true
          }
        },
        {
          path: 'roles',
          name: 'admin-roles',
          component: AdminRolesView,
          meta: {
            title: 'Roles',
            subtitle: 'Roles del sistema (persistentes)',
            type: 'roles',
            requiresAdmin: true
          }
        },
        {
          path: 'alumnos',
          name: 'admin-students',
          component: AdminAlumnosView,
          meta: {
            title: 'Alumnos',
            subtitle: 'Padrón de estudiantes inscritos',
            type: 'students',
            requiresAdmin: true
          }
        },
        {
          path: 'docentes',
          name: 'admin-teachers',
          component: AdminDocentesView,
          meta: {
            title: 'Docentes',
            subtitle: 'Plantilla de instructores y talleristas',
            type: 'teachers',
            requiresAdmin: true
          }
        },
        {
          path: 'talleres',
          name: 'admin-workshops',
          component: AdminTalleresView,
          meta: {
            title: 'Talleres',
            subtitle: 'Cursos y talleres culturales ofertados',
            type: 'workshops',
            requiresAdmin: true
          }
        },
        {
          path: 'horarios',
          name: 'admin-schedules',
          component: AdminHorariosView,
          meta: {
            title: 'Horarios',
            subtitle: 'Programación semanal de talleres',
            type: 'schedules',
            requiresAdmin: true
          }
        },
        {
          path: 'inscripciones',
          name: 'admin-registrations',
          component: AdminInscripcionesView,
          meta: {
            title: 'Inscripciones',
            subtitle: 'Control de matrículas en grupos',
            type: 'registrations',
            requiresAdmin: true
          }
        },
        {
          path: 'asistencias',
          name: 'admin-attendance',
          component: AdminAsistenciasView,
          meta: {
            title: 'Asistencias',
            subtitle: 'Registro diario y control de faltas',
            type: 'attendance',
            requiresAdmin: true
          }
        },
        {
          path: 'pagos',
          name: 'admin-payments',
          component: AdminPagosView,
          meta: {
            title: 'Pagos',
            subtitle: 'Control de cuotas y mensualidades',
            type: 'payments',
            requiresAdmin: true
          }
        },
        {
          path: 'credenciales',
          name: 'admin-credentials',
          component: AdminCredencialesView,
          meta: {
            title: 'Credenciales QR',
            subtitle: 'Generación de código QR e impresión masiva de credenciales',
            type: 'credentials',
            requiresAdmin: true
          }
        },
        {
          path: 'diplomas',
          name: 'admin-diplomas',
          component: AdminDiplomasView,
          meta: {
            title: 'Emisión de Diplomas',
            subtitle: 'Acreditación de talleres, constancias y reconocimientos oficiales',
            type: 'diplomas',
            requiresAdmin: true
          }
        },
        {
          path: 'monetizacion',
          name: 'admin-monetization',
          component: AdminMonetizacionView,
          meta: {
            title: 'Monetización',
            subtitle: 'Ingresos y finanzas del centro cultural',
            type: 'monetization',
            requiresAdmin: true
          }
        },
        {
          path: 'reportes',
          name: 'admin-reports',
          component: AdminReportesView,
          meta: {
            title: 'Reportes y Gráficas',
            subtitle: 'Estadísticas e informes analíticos',
            type: 'reports',
            requiresAdmin: true
          }
        },
        {
          path: 'configuracion',
          name: 'admin-settings',
          component: AdminConfiguracionView,
          meta: {
            title: 'Configuración',
            subtitle: 'Parámetros generales de la institución',
            type: 'settings',
            requiresAdmin: true
          }
        },
        {
          path: 'bitacora',
          name: 'admin-logs',
          component: AdminBitacoraView,
          meta: {
            title: 'Bitácora de Actividad',
            subtitle: 'Auditoría y registro de eventos',
            type: 'logs',
            requiresAdmin: true
          }
        }
      ]
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/login'
    }
  ]
})

function getStoredUser() {
  try {
    const serializedUser = localStorage.getItem('casa-cultura-user')
      || sessionStorage.getItem('casa-cultura-user')
    return serializedUser ? JSON.parse(serializedUser) : null
  } catch {
    clearStoredSession()
    return null
  }
}

function isLoginPath(path) {
  return path === '/' || path === '/login'
}

router.beforeEach((to) => {
  const token = getStoredToken()
  const user = getStoredUser()
  const tokenValid = isTokenValid(token)
  const tokenRole = tokenValid ? extractRoleFromToken(token) : null
  const storedRole = String(user?.rol || '').trim().toUpperCase().replace(/^ROLE_/, '')
  const role = tokenRole || storedRole

  // Rutas públicas permitidas sin autenticación
  if (isLoginPath(to.path) || to.path === '/asistencia/escaner-qr') {
    if (token && !tokenValid) {
      clearStoredSession()
    }
    if (to.path === '/asistencia/escaner-qr' && tokenValid && role === 'ALUMNO') {
      return '/alumno'
    }
    return true
  }

  // 1) Bloquear toda ruta privada si falta token, está expirado o corrupto
  if (!token || !tokenValid || !user || isSessionInactive()) {
    const hadExpiredToken = Boolean(token)
    clearStoredSession()
    return hadExpiredToken ? { path: '/login', query: { expired: 'true' } } : '/login'
  }

  // 2) Bloquear si el rol en almacenamiento no coincide con el rol firmado en el JWT
  if (!role || (tokenRole && storedRole && tokenRole !== storedRole)) {
    clearStoredSession()
    return '/login'
  }

  // 3) Bloquear acceso a paneles si el usuario debe cambiar su contraseña obligatoriamente
  if (userMustChangePassword(user)) {
    return '/login'
  }

  // 4) Validar que el rol del usuario coincida con la ruta solicitada (meta y prefijos)
  const matchedAllowedRoles = [...to.matched]
    .reverse()
    .find((record) => Array.isArray(record.meta?.allowedRoles) && record.meta.allowedRoles.length > 0)
    ?.meta?.allowedRoles

  if (Array.isArray(matchedAllowedRoles) && !matchedAllowedRoles.includes(role)) {
    return '/login'
  }

  if (to.path.startsWith('/docente') && role !== 'DOCENTE') {
    return '/login'
  }

  if (to.path.startsWith('/alumno') && role !== 'ALUMNO') {
    return '/login'
  }

  if (to.path.startsWith('/supervisor') && role !== 'SUPERVISOR') {
    return '/login'
  }

  if ((to.path.startsWith('/admin') || to.path === '/super-admin') && role !== 'SUPER_ADMIN') {
    return '/login'
  }

  markSessionActivity(false)
  return true
})

router.afterEach((to) => {
  try {
    if (isLoginPath(to.path)) {
      if (typeof document !== 'undefined' && document.documentElement) {
        document.documentElement.setAttribute('data-theme', 'default')
      }
    } else {
      useTheme().initTheme()
    }
  } catch {}
})

export default router
