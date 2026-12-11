export const ALLOWED_AI_ROLES = Object.freeze(['SUPER_ADMIN', 'SUPERVISOR'])

export function normalizeAiRole(rawRole) {
  if (!rawRole) return ''
  const value = typeof rawRole === 'object' ? (rawRole.nombre || rawRole.name || '') : rawRole
  const normalized = String(value).trim().toUpperCase().replace(/^ROLE_/, '')
  if (normalized === 'SUPER ADMINISTRADOR' || normalized === 'SUPERADMIN') return 'SUPER_ADMIN'
  return normalized
}

export function getStoredAiUser() {
  if (typeof window === 'undefined') return null
  try {
    const serialized = window.localStorage?.getItem?.('casa-cultura-user')
      || window.sessionStorage?.getItem?.('casa-cultura-user')
    return serialized ? JSON.parse(serialized) : null
  } catch {
    return null
  }
}

export function getStoredAiUserRole() {
  const user = getStoredAiUser()
  return normalizeAiRole(user?.rol ?? user?.role ?? '')
}

export function isAiRoleAllowed(role) {
  return ALLOWED_AI_ROLES.includes(normalizeAiRole(role))
}

export function getAiRoleLabel(role) {
  const normalized = normalizeAiRole(role)
  if (normalized === 'SUPER_ADMIN') return 'Super Administrador'
  if (normalized === 'SUPERVISOR') return 'Supervisor'
  return 'Usuario'
}

const ROUTE_NAME_TO_VIEW = Object.freeze({
  'admin-dashboard': 'dashboard',
  'admin-users': 'usuarios',
  'admin-roles': 'roles',
  'admin-students': 'alumnos',
  'admin-teachers': 'docentes',
  'admin-workshops': 'talleres',
  'admin-schedules': 'horarios',
  'admin-registrations': 'inscripciones',
  'admin-attendance': 'asistencias',
  'admin-payments': 'pagos',
  'admin-credentials': 'credenciales',
  'admin-diplomas': 'diplomas',
  'admin-monetization': 'monetizacion',
  'admin-reports': 'reportes',
  'admin-settings': 'configuracion',
  'admin-logs': 'bitacora',
  supervisor: 'resumen',
})

const VIEW_LABELS = Object.freeze({
  dashboard: 'Panel Principal',
  resumen: 'Panel de Supervisión',
  alumnos: 'Gestión de Alumnos',
  'usuarios-alumnos': 'Usuarios de Alumnos',
  talleres: 'Cursos y Talleres',
  horarios: 'Horarios y Clases',
  inscripciones: 'Inscripciones',
  pagos: 'Control de Pagos',
  credenciales: 'Credenciales QR',
  diplomas: 'Emisión de Diplomas',
  configuracion: 'Configuración',
  docentes: 'Gestión de Docentes',
  usuarios: 'Gestión de Usuarios',
  roles: 'Roles y Permisos',
  asistencias: 'Control de Asistencias',
  monetizacion: 'Monetización y Finanzas',
  reportes: 'Reportes y Estadísticas',
  bitacora: 'Bitácora de Actividad',
})

// Vistas permitidas para Supervisor (estrictamente sin módulos exclusivos de Super Admin)
const SUPERVISOR_ALLOWED_VIEWS = new Set([
  'resumen',
  'alumnos',
  'usuarios-alumnos',
  'talleres',
  'horarios',
  'inscripciones',
  'pagos',
  'credenciales',
  'diplomas',
  'configuracion',
])

const SUPERVISOR_SUGGESTIONS = Object.freeze({
  resumen: [
    {
      label: 'Resumen operativo actual',
      prompt: 'Dame un resumen operativo actual de alumnos, talleres, inscripciones y estado de pagos registrados.',
    },
    {
      label: 'Alertas y pendientes clave',
      prompt: '¿Qué pagos pendientes o vencidos y qué alumnos sin cuenta de acceso requieren atención prioritaria?',
    },
    {
      label: 'Cupos y grupos activos',
      prompt: 'Muéstrame el estado de ocupación de los talleres y grupos con mayor o menor cantidad de inscritos.',
    },
  ],
  alumnos: [
    {
      label: 'Resumen del padrón actual',
      prompt: 'Resume el estado actual del padrón de alumnos registrados: activos, inactivos y distribución general.',
    },
    {
      label: 'Alumnos sin inscripción activa',
      prompt: 'Identifica cuántos alumnos registrados están activos y si hay casos relevantes por atender en el padrón.',
    },
    {
      label: 'Cobertura de accesos',
      prompt: 'Indícame cuántos alumnos cuentan ya con usuario de acceso y cuántos faltan por habilitar.',
    },
  ],
  'usuarios-alumnos': [
    {
      label: 'Estado de cuentas de alumnos',
      prompt: 'Resume cuántas cuentas de usuario de alumnos están activas y cuántos alumnos aún no tienen cuenta.',
    },
    {
      label: 'Accesos pendientes por crear',
      prompt: '¿Qué prioridades hay respecto a la provisión de accesos para el padrón actual de alumnos?',
    },
    {
      label: 'Resumen de credenciales de acceso',
      prompt: 'Genera un resumen breve del estado de cuentas de alumnos registradas en el sistema.',
    },
  ],
  talleres: [
    {
      label: 'Resumen de talleres y cuotas',
      prompt: 'Resume los cursos y talleres registrados, sus grupos activos, categorías de edad y configuración de inscripción y mensualidad.',
    },
    {
      label: 'Talleres con mayor demanda',
      prompt: '¿Cuáles son los talleres y grupos con mayor número de inscripciones registradas actualmente?',
    },
    {
      label: 'Categorías de edad y cupos',
      prompt: 'Indica las categorías de edad con rango de años y qué talleres o grupos aún tienen cupo disponible.',
    },
  ],
  horarios: [
    {
      label: 'Resumen de grupos y horarios',
      prompt: 'Resume los grupos y horarios registrados actualmente para los talleres activos.',
    },
    {
      label: 'Distribución por talleres',
      prompt: '¿Cómo están distribuidos los grupos vigentes entre los distintos cursos y talleres?',
    },
    {
      label: 'Grupos con mayor carga',
      prompt: 'Indica qué grupos tienen más alumnos inscritos según los registros actuales.',
    },
  ],
  inscripciones: [
    {
      label: 'Resumen de inscripciones activas',
      prompt: 'Dame un resumen de las inscripciones registradas, separando activas y bajas registradas.',
    },
    {
      label: 'Distribución por taller',
      prompt: '¿Cómo se distribuyen las inscripciones vigentes entre los talleres registrados?',
    },
    {
      label: 'Pendientes de asignación',
      prompt: 'Compara el total de alumnos activos frente a las inscripciones registradas y señala hallazgos clave.',
    },
  ],
  pagos: [
    {
      label: 'Resumir estado de pagos',
      prompt: 'Resume el estado actual de los pagos registrados: pagados, pendientes y vencidos.',
    },
    {
      label: 'Pagos pendientes y vencidos',
      prompt: '¿Cuántos pagos pendientes o vencidos existen y qué montos representan según los registros?',
    },
    {
      label: 'Cuotas por taller e inscripción',
      prompt: 'Desglosa los pagos por concepto (inscripción, mensualidad, recargo) y qué talleres cobran inscripción o solo mensualidad.',
    },
  ],
  credenciales: [
    {
      label: 'Credenciales QR activas e inactivas',
      prompt: 'Resume el total de alumnos activos con credencial QR vigente y cuántos alumnos inactivos tienen estado de baja.',
    },
    {
      label: 'Verificación de padrón activo',
      prompt: 'Indica cuántos alumnos activos e inactivos existen actualmente antes de emitir credenciales.',
    },
    {
      label: 'Resumen de grupos para entrega',
      prompt: 'Resume los talleres y grupos con alumnos activos para organizar la entrega de credenciales.',
    },
  ],
  diplomas: [
    {
      label: 'Resumen para emisión de diplomas',
      prompt: 'Resume el total de alumnos con inscripciones activas por taller para apoyar la emisión de diplomas.',
    },
    {
      label: 'Talleres con más participantes',
      prompt: '¿Qué talleres concentran más alumnos inscritos actualmente para emisión de diplomas?',
    },
    {
      label: 'Verificación de padrón inscrito',
      prompt: 'Genera un resumen estructurado de alumnos inscritos por curso según los datos registrados.',
    },
  ],
  configuracion: [
    {
      label: 'Resumen operativo general',
      prompt: 'Dame un resumen general del estado operativo del plantel con base en los datos registrados.',
    },
    {
      label: 'Estado de pagos y cobranza',
      prompt: 'Resume la situación actual de pagos registrados, pendientes y vencidos.',
    },
    {
      label: 'Resumen de padrón y talleres',
      prompt: 'Presenta un resumen consolidado de alumnos activos, talleres y grupos vigentes.',
    },
  ],
})

const SUPER_ADMIN_SUGGESTIONS = Object.freeze({
  dashboard: [
    {
      label: 'Resumen ejecutivo institucional',
      prompt: 'Elabora un resumen ejecutivo institucional con los principales indicadores reales: alumnos, docentes, talleres, inscripciones y pagos.',
    },
    {
      label: 'Estado financiero y cobranza',
      prompt: 'Resume la situación actual de pagos, ingresos registrados, adeudos pendientes y vencidos.',
    },
    {
      label: 'Riesgos y focos de atención',
      prompt: 'Identifica los principales focos de atención operativos con base en los registros actuales del sistema.',
    },
  ],
  alumnos: [
    {
      label: 'Resumen del padrón actual',
      prompt: 'Resume el estado actual del padrón de alumnos: total registrados, activos, inactivos y cobertura de cuentas.',
    },
    {
      label: 'Inscripciones y retención',
      prompt: 'Analiza la relación entre alumnos activos, inscripciones vigentes y asistencias registradas.',
    },
    {
      label: 'Situación de pagos del alumnado',
      prompt: 'Resume el comportamiento de pagos pendientes y vencidos del padrón actual.',
    },
  ],
  docentes: [
    {
      label: 'Resumen de planta docente',
      prompt: 'Resume el estado actual de los docentes registrados, cuántos están activos y su participación en talleres y grupos.',
    },
    {
      label: 'Carga de grupos por docente',
      prompt: 'Analiza cómo se distribuyen los grupos y talleres activos entre los docentes registrados.',
    },
    {
      label: 'Docentes y cuentas de acceso',
      prompt: 'Resume el estado de los usuarios vinculados a docentes y si existen pendientes relevantes.',
    },
  ],
  talleres: [
    {
      label: 'Resumen de talleres, cuotas y grupos',
      prompt: 'Resume todos los talleres registrados, sus grupos activos, categorías de edad, cuotas de inscripción/mensualidad y docentes asignados.',
    },
    {
      label: 'Talleres con mayor demanda',
      prompt: '¿Qué talleres presentan mayor número de inscripciones y mayor actividad registrada?',
    },
    {
      label: 'Cobertura multi-docente y cupos',
      prompt: 'Revisa los grupos vigentes, cuántos docentes tiene asignados cada grupo y si hay capacidad disponible.',
    },
  ],
  horarios: [
    {
      label: 'Resumen de horarios y grupos',
      prompt: 'Resume la estructura actual de grupos, talleres y docentes asignados en los registros.',
    },
    {
      label: 'Ocupación por grupo',
      prompt: 'Indica qué grupos tienen mayor ocupación y cuáles aún cuentan con lugares disponibles.',
    },
    {
      label: 'Asistencia por grupos',
      prompt: 'Resume las métricas de asistencia registradas en los grupos vigentes.',
    },
  ],
  inscripciones: [
    {
      label: 'Resumen de inscripciones vigentes',
      prompt: 'Resume el volumen actual de inscripciones registradas y su distribución por taller y estado.',
    },
    {
      label: 'Talleres con más inscritos',
      prompt: 'Indica qué talleres concentran la mayor cantidad de inscripciones activas.',
    },
    {
      label: 'Relación inscripción vs pagos',
      prompt: 'Compara el volumen de inscripciones activas frente a los pagos registrados y pendientes.',
    },
  ],
  asistencias: [
    {
      label: 'Resumen global de asistencias',
      prompt: 'Resume los registros globales de asistencias: presentes, faltas, retardos o tendencias disponibles.',
    },
    {
      label: 'Observaciones de participación',
      prompt: '¿Qué hallazgos relevantes muestran los datos reales de asistencia registrados hasta ahora?',
    },
    {
      label: 'Cruce con padrón activo',
      prompt: 'Compara los registros de asistencia disponibles con la matrícula de alumnos e inscripciones activas.',
    },
  ],
  pagos: [
    {
      label: 'Resumir estado de pagos',
      prompt: 'Resume el estado actual de pagos: cobrados, pendientes, vencidos y monto total registrado.',
    },
    {
      label: 'Análisis de cartera pendiente',
      prompt: 'Detalla la situación de pagos pendientes y vencidos para seguimiento administrativo.',
    },
    {
      label: 'Desglose por concepto y cuotas',
      prompt: 'Desglosa los pagos registrados por concepto (inscripción, mensualidad, recargo) y estado.',
    },
  ],
  monetizacion: [
    {
      label: 'Resumen financiero global',
      prompt: 'Elabora un resumen financiero con los montos cobrados, montos pendientes y distribución de ingresos registrados.',
    },
    {
      label: 'Ingresos por tipo de pago',
      prompt: 'Presenta el desglose de ingresos registrados según el tipo de pago y su peso relativo.',
    },
    {
      label: 'Pendientes por recuperar',
      prompt: 'Resume cuántos pagos siguen pendientes o vencidos y qué impacto tienen en la recaudación.',
    },
  ],
  usuarios: [
    {
      label: 'Resumen de cuentas por rol',
      prompt: 'Resume el total de usuarios registrados distribuidos por rol y estado (activos/inactivos).',
    },
    {
      label: 'Revisión de accesos del sistema',
      prompt: 'Indica cuántos usuarios tienen acceso habilitado y qué perfiles predominan en el sistema.',
    },
    {
      label: 'Actividad reciente de usuarios',
      prompt: 'Resume los eventos relevantes recientes registrados en la bitácora del sistema.',
    },
  ],
  roles: [
    {
      label: 'Distribución de roles actuales',
      prompt: 'Resume cómo se distribuyen los usuarios registrados entre los distintos roles del sistema.',
    },
    {
      label: 'Cuentas administrativas activas',
      prompt: 'Indica cuántos usuarios con roles administrativos y de supervisión se encuentran activos.',
    },
    {
      label: 'Resumen de gobernanza y auditoría',
      prompt: 'Presenta un resumen breve de usuarios por rol y eventos recientes en la bitácora.',
    },
  ],
  credenciales: [
    {
      label: 'Credenciales QR activas e inactivas',
      prompt: 'Resume cuántos alumnos activos tienen credencial QR vigente y cuántos inactivos tienen estado de baja.',
    },
    {
      label: 'Distribución por talleres',
      prompt: 'Agrupa la información de alumnos activos por taller para facilitar la emisión y entrega de credenciales.',
    },
    {
      label: 'Estado de cuentas vinculadas',
      prompt: 'Indica el estado actual del padrón de alumnos y sus cuentas de acceso registradas.',
    },
  ],
  diplomas: [
    {
      label: 'Resumen para emisión de diplomas',
      prompt: 'Resume los alumnos con inscripciones activas y talleres vigentes para la emisión de diplomas.',
    },
    {
      label: 'Participación por taller',
      prompt: '¿Qué talleres concentran más alumnos inscritos actualmente para planificar diplomas?',
    },
    {
      label: 'Cruce con asistencias',
      prompt: 'Resume los datos disponibles de inscripciones y asistencias relevantes para emisión de constancias o diplomas.',
    },
  ],
  reportes: [
    {
      label: 'Informe ejecutivo consolidado',
      prompt: 'Genera un informe ejecutivo consolidado con métricas reales de alumnos, docentes, talleres, pagos y asistencias.',
    },
    {
      label: 'Indicadores financieros clave',
      prompt: 'Resume los indicadores clave de cobranza, pagos completados y adeudos registrados.',
    },
    {
      label: 'Indicadores académicos clave',
      prompt: 'Resume los indicadores académicos actuales: matrícula, talleres, grupos y participación.',
    },
  ],
  configuracion: [
    {
      label: 'Estado general del sistema',
      prompt: 'Presenta un resumen ejecutivo del estado general del sistema con base en los registros actuales.',
    },
    {
      label: 'Resumen de usuarios y roles',
      prompt: 'Resume el total de cuentas activas por rol dentro de la plataforma.',
    },
    {
      label: 'Resumen de operación y pagos',
      prompt: 'Indica cómo se encuentra actualmente la operación académica y el control de pagos.',
    },
  ],
  bitacora: [
    {
      label: 'Actividad reciente y responsables',
      prompt: 'Resume los eventos más recientes en la bitácora indicando qué usuario responsable realizó cada acción.',
    },
    {
      label: 'Acciones clave de auditoría',
      prompt: 'Identifica los tipos de movimientos más frecuentes registrados en la bitácora reciente.',
    },
    {
      label: 'Panorama operativo y seguridad',
      prompt: 'Resume la actividad reciente junto con el total de usuarios activos por rol.',
    },
  ],
})

function resolveRawViewKey({ vistaOverride, route }) {
  if (vistaOverride && typeof vistaOverride === 'string' && vistaOverride.trim()) {
    return vistaOverride.trim().toLowerCase()
  }

  const routeName = route?.name ? String(route.name) : ''
  if (routeName && ROUTE_NAME_TO_VIEW[routeName]) {
    return ROUTE_NAME_TO_VIEW[routeName]
  }

  const routePath = route?.path ? String(route.path).toLowerCase() : ''
  if (routePath.includes('pagos')) return 'pagos'
  if (routePath.includes('alumnos')) return 'alumnos'
  if (routePath.includes('docentes')) return 'docentes'
  if (routePath.includes('talleres')) return 'talleres'
  if (routePath.includes('horarios')) return 'horarios'
  if (routePath.includes('inscripciones')) return 'inscripciones'
  if (routePath.includes('asistencias')) return 'asistencias'
  if (routePath.includes('credenciales')) return 'credenciales'
  if (routePath.includes('diplomas')) return 'diplomas'
  if (routePath.includes('monetizacion')) return 'monetizacion'
  if (routePath.includes('reportes')) return 'reportes'
  if (routePath.includes('usuarios')) return 'usuarios'
  if (routePath.includes('roles')) return 'roles'
  if (routePath.includes('bitacora')) return 'bitacora'
  if (routePath.includes('configuracion')) return 'configuracion'
  if (routePath.includes('supervisor')) return 'resumen'
  return 'dashboard'
}

/**
 * Resuelve el contexto de vista (vistaActual, etiqueta legible y exactamente 3 sugerencias)
 * aplicando aislamiento estricto de RBAC entre SUPER_ADMIN y SUPERVISOR.
 */
export function resolveAiViewContext({ role, vistaOverride = '', vistaLabelOverride = '', route = null }) {
  const normalizedRole = normalizeAiRole(role)
  const rawView = resolveRawViewKey({ vistaOverride, route })

  if (normalizedRole === 'SUPERVISOR') {
    const safeView = SUPERVISOR_ALLOWED_VIEWS.has(rawView) ? rawView : 'resumen'
    const suggestions = SUPERVISOR_SUGGESTIONS[safeView] || SUPERVISOR_SUGGESTIONS.resumen
    const vistaLabel = vistaLabelOverride?.trim()
      || VIEW_LABELS[safeView]
      || 'Panel de Supervisión'

    return {
      vistaActual: safeView,
      vistaLabel,
      suggestions,
    }
  }

  const adminView = SUPER_ADMIN_SUGGESTIONS[rawView] ? rawView : 'dashboard'
  const suggestions = SUPER_ADMIN_SUGGESTIONS[adminView] || SUPER_ADMIN_SUGGESTIONS.dashboard
  const vistaLabel = vistaLabelOverride?.trim()
    || (route?.meta?.title ? String(route.meta.title) : '')
    || VIEW_LABELS[adminView]
    || 'Panel Principal'

  return {
    vistaActual: adminView,
    vistaLabel,
    suggestions,
  }
}
