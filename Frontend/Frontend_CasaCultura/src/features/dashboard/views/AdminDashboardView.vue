<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import {
  Users,
  ShieldCheck,
  GraduationCap,
  UserCheck,
  BookOpen,
  CalendarDays,
  ClipboardList,
  CheckSquare,
  CreditCard,
  DollarSign,
  TrendingUp,
  AlertCircle,
  Clock,
  LayoutDashboard,
  ArrowRight,
  QrCode,
  Award,
  BarChart3
} from 'lucide-vue-next'
import StatCard from '../components/StatCard.vue'
import DashboardModuleTabs from '../../../components/common/DashboardModuleTabs.vue'
import DashboardPreviewPanel from '../../../components/common/DashboardPreviewPanel.vue'
import { useAdminData } from '../../admin/composables/useAdminData.js'

const router = useRouter()
const { data, loadAllData } = useAdminData()

const isLoading = ref(false)
const errorMessage = ref('')
const activeTab = ref('resumen')
const selectedMetric = ref('revenue') // 'revenue' | 'students'
const hoveredMonth = ref(null)
const hoveredBar = ref(null)

onMounted(async () => {
  isLoading.value = true
  try {
    await loadAllData()
  } catch (err) {
    console.error('Error cargando datos del dashboard:', err)
    errorMessage.value = err.message || 'Error al conectar con el servidor.'
  } finally {
    isLoading.value = false
  }
})

const currentYear = new Date().getFullYear()

function getPaymentAmount(p) {
  if (p.monto && Number(p.monto) > 0) return Number(p.monto)
  if (p.tipoPago === 'INSCRIPCION') return 500
  if (p.tipoPago === 'MENSUALIDAD') return 400
  if (p.tipoPago === 'RECARGO') return 150
  return 400
}

function formatCurrency(val) {
  return `$${Number(val || 0).toLocaleString('es-MX', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })}`
}

function formatShortDate(raw) {
  if (!raw) return 'Sin fecha'
  const str = String(raw)
  return str.length >= 10 ? str.slice(0, 10) : str
}

function getInitials(name, surname) {
  return `${(name || 'A')[0]}${(surname || '')[0] || ''}`.toUpperCase()
}

// 1. STATS CALCULATIONS (REAL BACKEND DATA)
const totalPaidRevenue = computed(() => {
  return (data.pagos || [])
    .filter(p => p.estado === 'PAGADO')
    .reduce((acc, p) => acc + getPaymentAmount(p), 0)
})

const activeEnrollmentsCount = computed(() =>
  (data.inscripciones || []).filter(i => i.estado === 'ACTIVA' || !i.estado).length
)

const pendingAndOverdueCount = computed(() =>
  (data.pagos || []).filter(p => p.estado === 'PENDIENTE' || p.estado === 'VENCIDO').length
)

const studentsWithQrCount = computed(() =>
  (data.alumnos || []).filter(a => Boolean(a.qrCredential || a.qrCredentialHash || a.matricula)).length
)

const todayIsoDate = computed(() => {
  const now = new Date()
  const y = now.getFullYear()
  const m = String(now.getMonth() + 1).padStart(2, '0')
  const d = String(now.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
})

const todayAttendancesCount = computed(() =>
  (data.asistencias || []).filter(a => String(a.fecha || '').slice(0, 10) === todayIsoDate.value).length
)

const stats = computed(() => {
  const activeStudents = (data.alumnos || []).filter(a => a.estado === 'ACTIVO' || !a.estado).length
  const activeTeachers = (data.docentes || []).filter(d => d.estado === 'ACTIVO' || !d.estado).length
  const activeCourses = (data.cursos || []).length

  return [
    {
      title: 'Total Alumnos',
      value: (data.alumnos || []).length,
      subtitle: `Activos: ${activeStudents}`,
      icon: Users,
      color: '#6366f1'
    },
    {
      title: 'Total Docentes',
      value: (data.docentes || []).length,
      subtitle: `Activos: ${activeTeachers}`,
      icon: GraduationCap,
      color: '#16a34a'
    },
    {
      title: 'Total Talleres',
      value: activeCourses,
      subtitle: `Grupos: ${(data.grupos || []).length}`,
      icon: BookOpen,
      color: '#f59e0b'
    },
    {
      title: 'Inscripciones Activas',
      value: activeEnrollmentsCount.value,
      subtitle: 'Ciclo actual',
      icon: CalendarDays,
      color: '#3b82f6'
    },
    {
      title: 'Ingresos Totales',
      value: formatCurrency(totalPaidRevenue.value),
      subtitle: `Año ${currentYear}`,
      icon: DollarSign,
      color: '#ef4444'
    }
  ]
})

// 2. REAL BAR CHART DATA: Revenue / Students by Workshop
const workshopStats = computed(() => {
  if (!(data.cursos || []).length) return []

  return data.cursos.map(curso => {
    const ofertaIds = (data.ofertas || [])
      .filter(o => o.cursoId === curso.id)
      .map(o => o.id)

    const matchedGroups = (data.grupos || []).filter(
      g => (g.ofertaId && ofertaIds.includes(g.ofertaId)) || g.cursoId === curso.id || g.nombreCurso === curso.nombre
    )
    const groupIds = matchedGroups.map(g => g.id)

    const enrollments = (data.inscripciones || []).filter(ins => groupIds.includes(ins.grupoId))
    const enrollmentIds = enrollments.map(ins => ins.id)

    const paidPayments = (data.pagos || []).filter(
      p => enrollmentIds.includes(p.inscripcionId) && p.estado === 'PAGADO'
    )
    const revenue = paidPayments.reduce((acc, p) => acc + getPaymentAmount(p), 0)

    return {
      id: curso.id,
      nombre: curso.nombre,
      shortName: curso.nombre.length > 12 ? curso.nombre.slice(0, 10) + '...' : curso.nombre,
      gruposCount: matchedGroups.length,
      alumnos: enrollments.length,
      ingresos: revenue
    }
  })
})

const maxWorkshopValue = computed(() => {
  if (workshopStats.value.length === 0) return 1
  const vals = workshopStats.value.map(w => (selectedMetric.value === 'revenue' ? w.ingresos : w.alumnos))
  const max = Math.max(...vals, 0)
  return max === 0 ? 1 : max
})

// 3. REAL LINE CHART: Monthly Payments Breakdown for Current Year
const monthNames = ['Ene', 'Feb', 'Mar', 'Abr', 'May', 'Jun', 'Jul', 'Ago', 'Sep', 'Oct', 'Nov', 'Dic']

const monthlyPaymentData = computed(() => {
  const totals = Array(12).fill(0)
  const counts = Array(12).fill(0)

  ;(data.pagos || []).forEach(p => {
    const dateStr = p.fechaPago || p.fechaVencimiento
    if (dateStr) {
      const d = new Date(dateStr)
      if (!isNaN(d.getTime())) {
        const month = d.getMonth()
        if (month >= 0 && month < 12) {
          const amt = getPaymentAmount(p)
          if (p.estado === 'PAGADO') {
            totals[month] += amt
          }
          counts[month] += 1
        }
      }
    }
  })

  return monthNames.map((name, idx) => ({
    name,
    total: totals[idx],
    count: counts[idx]
  }))
})

const maxMonthlyTotal = computed(() => {
  const vals = monthlyPaymentData.value.map(m => m.total)
  const max = Math.max(...vals, 0)
  return max === 0 ? 1000 : max
})

const linePoints = computed(() => {
  const width = 500
  const height = 180
  const topPadding = 20
  const bottomPadding = 20
  const usableHeight = height - topPadding - bottomPadding
  const step = width / (monthNames.length - 1)

  return monthlyPaymentData.value.map((m, idx) => {
    const x = Math.round(idx * step)
    const ratio = m.total / maxMonthlyTotal.value
    const y = Math.round(height - bottomPadding - ratio * usableHeight)
    return { x, y, ...m }
  })
})

const svgPolylineString = computed(() => linePoints.value.map(p => `${p.x},${p.y}`).join(' '))

const svgAreaString = computed(() => {
  if (linePoints.value.length === 0) return ''
  const first = linePoints.value[0]
  const last = linePoints.value[linePoints.value.length - 1]
  const points = linePoints.value.map(p => `${p.x},${p.y}`).join(' ')
  return `${first.x},200 ${points} ${last.x},200`
})

// 4. REAL DONUT CHART: Payment Status Breakdown
const paymentDistribution = computed(() => {
  const pagos = data.pagos || []
  const total = pagos.length
  if (total === 0) {
    return {
      total: 0,
      pagados: 0,
      pendientes: 0,
      vencidos: 0,
      pagadosPct: 0,
      pendientesPct: 0,
      vencidosPct: 0,
      conicGradient: 'conic-gradient(#e2e8f0 0% 100%)'
    }
  }

  const pagados = pagos.filter(p => p.estado === 'PAGADO').length
  const pendientes = pagos.filter(p => p.estado === 'PENDIENTE').length
  const vencidos = pagos.filter(p => p.estado === 'VENCIDO').length

  const pagadosPct = Math.round((pagados / total) * 100)
  const pendientesPct = Math.round((pendientes / total) * 100)
  const vencidosPct = Math.max(0, 100 - pagadosPct - pendientesPct)

  const stop1 = pagadosPct
  const stop2 = pagadosPct + pendientesPct

  const conic = `conic-gradient(
    #16a34a 0% ${stop1}%,
    #f59e0b ${stop1}% ${stop2}%,
    #ef4444 ${stop2}% 100%
  )`

  return {
    total,
    pagados,
    pendientes,
    vencidos,
    pagadosPct,
    pendientesPct,
    vencidosPct,
    conicGradient: conic
  }
})

// 5. TOP WORKSHOPS
const topTalleres = computed(() => {
  return [...workshopStats.value].sort((a, b) => b.alumnos - a.alumnos).slice(0, 5)
})

const topRevenueWorkshops = computed(() => {
  return [...workshopStats.value].sort((a, b) => b.ingresos - a.ingresos).slice(0, 5)
})

// 6. AGENDA DE HOY
const dayNamesEs = {
  0: { name: 'Domingo', key: 'SUNDAY' },
  1: { name: 'Lunes', key: 'MONDAY' },
  2: { name: 'Martes', key: 'TUESDAY' },
  3: { name: 'Miércoles', key: 'WEDNESDAY' },
  4: { name: 'Jueves', key: 'THURSDAY' },
  5: { name: 'Viernes', key: 'FRIDAY' },
  6: { name: 'Sábado', key: 'SATURDAY' }
}

const todayInfo = computed(() => {
  const now = new Date()
  const d = dayNamesEs[now.getDay()]
  const dateFormatted = now.toLocaleDateString('es-MX', { day: 'numeric', month: 'long', year: 'numeric' })
  return {
    dayName: d.name,
    dayKey: d.key,
    fullDate: `${d.name}, ${dateFormatted}`
  }
})

const todaySchedules = computed(() => {
  const currentKey = todayInfo.value.dayKey
  const now = new Date()
  const curMinutes = now.getHours() * 60 + now.getMinutes()

  return (data.horarios || [])
    .filter(h => String(h.dia).toUpperCase() === currentKey)
    .map(h => {
      const g = (data.grupos || []).find(grp => grp.id === h.grupoId) || {}
      const oferta = (data.ofertas || []).find(o => o.id === g.ofertaId) || {}
      const curso = (data.cursos || []).find(c => c.id === oferta.cursoId) || {}

      let status = 'upcoming'
      let statusLabel = 'Próxima'
      if (h.horaInicio && h.horaFin) {
        const [sh, sm] = String(h.horaInicio).split(':').map(Number)
        const [eh, em] = String(h.horaFin).split(':').map(Number)
        const startMins = sh * 60 + (sm || 0)
        const endMins = eh * 60 + (em || 0)
        if (curMinutes >= startMins && curMinutes <= endMins) {
          status = 'active'
          statusLabel = 'En curso'
        } else if (curMinutes > endMins) {
          status = 'finished'
          statusLabel = 'Concluida'
        }
      }

      return {
        id: h.id,
        nombreCurso: curso.nombre || h.nombre || 'Taller Cultural',
        nombreGrupo: g.nombreGrupo || h.nombreGrupo || 'Grupo',
        horario: `${String(h.horaInicio).substring(0, 5)} - ${String(h.horaFin).substring(0, 5)}`,
        status,
        statusLabel
      }
    })
    .sort((a, b) => a.horario.localeCompare(b.horario))
})

// 7. PREVIEWS DATA (3-5 ITEMS PER MODULE, REUSING ALREADY-FETCHED STATE)
function resolveUserRoleName(u) {
  if (!u) return 'Sin rol'
  if (typeof u.rol === 'string' && u.rol.trim()) {
    return u.rol.trim().replace(/^ROLE_/i, '')
  }
  if (u.rol && typeof u.rol === 'object' && u.rol.nombre) {
    return String(u.rol.nombre).trim().replace(/^ROLE_/i, '')
  }
  const direct = u.nombreRol || u.rolNombre
  if (typeof direct === 'string' && direct.trim()) {
    return direct.trim().replace(/^ROLE_/i, '')
  }
  if (Array.isArray(u.roles) && u.roles.length > 0) {
    const first = u.roles[0]
    const raw = typeof first === 'string' ? first : (first?.nombre || first?.authority || '')
    if (raw) return String(raw).trim().replace(/^ROLE_/i, '')
  }
  if (u.rolId != null) {
    const match = (data.roles || []).find(r => String(r.id) === String(u.rolId))
    if (match?.nombre) return String(match.nombre).trim().replace(/^ROLE_/i, '')
  }
  return 'Sin rol'
}

function getRoleBadgeClass(roleName) {
  const norm = String(roleName || '').toUpperCase()
  if (norm.includes('SUPER_ADMIN') || norm === 'ADMIN') return 'role-badge-admin'
  if (norm.includes('SUPERVISOR')) return 'role-badge-supervisor'
  if (norm.includes('DOCENTE')) return 'role-badge-docente'
  if (norm.includes('ALUMNO')) return 'role-badge-alumno'
  return 'role-badge-default'
}

const recentUsers = computed(() => {
  return [...(data.usuarios || [])].slice(-5).reverse().map(u => {
    const persona = u.persona || {}
    const fullName = persona.nombre
      ? `${persona.nombre} ${persona.apellidoPaterno || ''}`.trim()
      : (u.nombre ? `${u.nombre} ${u.apellidoPaterno || ''}`.trim() : (u.nombreCompleto || u.nombreUsuario || 'Usuario'))
    const roleName = resolveUserRoleName(u)
    const active = u.activo !== false && u.estado !== 'INACTIVO'
    return {
      id: u.id,
      nombre: fullName,
      username: u.nombreUsuario || u.username || '',
      rol: roleName,
      rolBadgeClass: getRoleBadgeClass(roleName),
      correo: u.correo || persona.correo || 'Sin correo',
      estado: active ? 'ACTIVO' : 'INACTIVO',
      active
    }
  })
})

const activeUsersCount = computed(() =>
  (data.usuarios || []).filter(u => u.activo !== false && u.estado !== 'INACTIVO').length
)

const rolesPreview = computed(() => {
  const usuarios = data.usuarios || []
  return (data.roles || []).slice(0, 6).map(r => {
    const roleName = String(r.nombre || '').toUpperCase()
    const assigned = usuarios.filter(u => {
      const uRole = resolveUserRoleName(u).toUpperCase()
      return uRole === roleName || (u.rolId != null && String(u.rolId) === String(r.id))
    }).length
    return {
      id: r.id,
      nombre: r.nombre || 'Rol',
      descripcion: r.descripcion || 'Permisos configurados en el sistema',
      usuariosCount: assigned
    }
  })
})

const recentStudents = computed(() => {
  return [...(data.alumnos || [])].slice(-5).reverse().map(a => ({
    id: a.id,
    nombre: `${a.nombre || ''} ${a.apellidoPaterno || ''}`.trim() || 'Alumno',
    matricula: a.matricula || 'Sin matrícula',
    contacto: a.telefono || a.correo || 'Sin contacto',
    fotoUrl: a.fotoUrl || '',
    estado: a.estado || 'ACTIVO',
    hasQr: Boolean(a.qrCredential || a.qrCredentialHash || a.matricula)
  }))
})

const recentTeachers = computed(() => {
  return [...(data.docentes || [])].slice(-5).reverse().map(d => ({
    id: d.id,
    nombre: `${d.nombre || ''} ${d.apellidoPaterno || ''}`.trim() || 'Docente',
    especialidad: d.especialidad || d.area || 'Docencia Cultural',
    contacto: d.telefono || d.correo || 'Sin contacto',
    estado: d.estado || 'ACTIVO'
  }))
})

const distinctSpecialtiesCount = computed(() => {
  const set = new Set((data.docentes || []).map(d => d.especialidad).filter(Boolean))
  return set.size
})

const recentEnrollments = computed(() => {
  return [...(data.inscripciones || [])].slice(-5).reverse().map(ins => {
    const al = (data.alumnos || []).find(a => a.id === ins.alumnoId)
    const grp = (data.grupos || []).find(g => g.id === ins.grupoId)
    const ofr = grp ? (data.ofertas || []).find(o => o.id === grp.ofertaId) : null
    const crs = ofr ? (data.cursos || []).find(c => c.id === ofr.cursoId) : null
    return {
      id: ins.id,
      alumno: al ? `${al.nombre} ${al.apellidoPaterno || ''}`.trim() : (ins.alumnoNombre || `Alumno #${ins.alumnoId}`),
      matricula: al?.matricula || '',
      taller: crs ? `${crs.nombre} (${grp?.nombreGrupo || 'Grupo'})` : (grp?.nombreGrupo || 'Taller'),
      fecha: formatShortDate(ins.fechaInscripcion || ins.createdAt),
      estado: ins.estado || 'ACTIVA'
    }
  })
})

const recentAttendances = computed(() => {
  return [...(data.asistencias || [])].slice(-5).reverse().map(att => {
    const insc = (data.inscripciones || []).find(i => i.id === att.inscripcionId)
    const al = (data.alumnos || []).find(a => a.id === (att.alumnoId || insc?.alumnoId))
    const grp = (data.grupos || []).find(g => g.id === (att.grupoId || insc?.grupoId))
    const ofr = grp ? (data.ofertas || []).find(o => o.id === grp.ofertaId) : null
    const crs = ofr ? (data.cursos || []).find(c => c.id === ofr.cursoId) : null
    const estado = String(att.estado || 'PRESENTE').toUpperCase()
    return {
      id: att.id,
      alumno: al ? `${al.nombre} ${al.apellidoPaterno || ''}`.trim() : (att.alumnoNombre || 'Alumno'),
      taller: crs?.nombre || grp?.nombreGrupo || 'Sesión Cultural',
      fecha: formatShortDate(att.fecha),
      estado
    }
  })
})

const attendanceSummary = computed(() => {
  const list = data.asistencias || []
  const presentes = list.filter(a => String(a.estado || '').toUpperCase() === 'PRESENTE').length
  const retardos = list.filter(a => String(a.estado || '').toUpperCase() === 'RETARDO').length
  const faltas = list.filter(a => String(a.estado || '').toUpperCase() === 'FALTA' || String(a.estado || '').toUpperCase() === 'AUSENTE').length
  return { total: list.length, presentes, retardos, faltas }
})

const recentPayments = computed(() => {
  if (!(data.pagos || []).length) return []

  return [...data.pagos].reverse().slice(0, 5).map(p => {
    const inscripcion = (data.inscripciones || []).find(i => i.id === p.inscripcionId)
    const alumno = (data.alumnos || []).find(a => a.id === inscripcion?.alumnoId)
    const grupo = (data.grupos || []).find(g => g.id === inscripcion?.grupoId)
    const oferta = grupo ? (data.ofertas || []).find(o => o.id === grupo.ofertaId) : null
    const curso = oferta ? (data.cursos || []).find(c => c.id === oferta.cursoId) : null

    const alumnoName = alumno
      ? `${alumno.nombre} ${alumno.apellidoPaterno}`.trim()
      : (p.alumno || `Inscripción #${p.inscripcionId}`)

    const tallerName = curso
      ? `${curso.nombre} (${grupo.nombreGrupo})`
      : (grupo?.nombreGrupo || p.taller || 'Taller General')

    return {
      id: p.id,
      alumno: alumnoName,
      fotoUrl: alumno?.fotoUrl || '',
      taller: tallerName,
      fecha: formatShortDate(p.fechaPago || p.fechaVencimiento),
      monto: formatCurrency(getPaymentAmount(p)),
      estado: p.estado || 'PENDIENTE'
    }
  })
})

const qrCoveragePct = computed(() => {
  const total = (data.alumnos || []).length
  if (!total) return 0
  return Math.round((studentsWithQrCount.value / total) * 100)
})

const diplomaCandidates = computed(() => {
  return (data.inscripciones || [])
    .filter(i => i.estado === 'ACTIVA' || !i.estado)
    .slice(-5)
    .reverse()
    .map(ins => {
      const al = (data.alumnos || []).find(a => a.id === ins.alumnoId)
      const grp = (data.grupos || []).find(g => g.id === ins.grupoId)
      const ofr = grp ? (data.ofertas || []).find(o => o.id === grp.ofertaId) : null
      const crs = ofr ? (data.cursos || []).find(c => c.id === ofr.cursoId) : null
      return {
        id: ins.id,
        alumno: al ? `${al.nombre} ${al.apellidoPaterno || ''}`.trim() : `Alumno #${ins.alumnoId}`,
        matricula: al?.matricula || 'Sin matrícula',
        taller: crs?.nombre || grp?.nombreGrupo || 'Taller Cultural',
        grupo: grp?.nombreGrupo || 'Grupo activo'
      }
    })
})

// 8. HORIZONTAL QUICK ACCESS TABS (EXCLUDES CONFIGURACIÓN & BITÁCORA)
const dashboardTabs = computed(() => [
  { id: 'resumen', label: 'Resumen', icon: LayoutDashboard },
  { id: 'usuarios', label: 'Usuarios', icon: Users, badge: (data.usuarios || []).length },
  { id: 'roles', label: 'Roles', icon: ShieldCheck, badge: (data.roles || []).length },
  { id: 'alumnos', label: 'Alumnos', icon: GraduationCap, badge: (data.alumnos || []).length },
  { id: 'docentes', label: 'Docentes', icon: UserCheck, badge: (data.docentes || []).length },
  { id: 'talleres', label: 'Talleres', icon: BookOpen, badge: (data.cursos || []).length },
  {
    id: 'horarios',
    label: 'Horarios',
    icon: CalendarDays,
    badge: todaySchedules.value.length,
    badgeTone: todaySchedules.value.length > 0 ? 'accent' : 'neutral'
  },
  { id: 'inscripciones', label: 'Inscripciones', icon: ClipboardList, badge: activeEnrollmentsCount.value },
  {
    id: 'asistencias',
    label: 'Asistencias',
    icon: CheckSquare,
    badge: todayAttendancesCount.value > 0 ? todayAttendancesCount.value : (data.asistencias || []).length
  },
  {
    id: 'pagos',
    label: 'Pagos',
    icon: CreditCard,
    badge: pendingAndOverdueCount.value,
    badgeTone: pendingAndOverdueCount.value > 0 ? 'danger' : 'success'
  },
  { id: 'credenciales', label: 'Credenciales QR', icon: QrCode, badge: studentsWithQrCount.value },
  { id: 'diplomas', label: 'Emisión de Diplomas', icon: Award, badge: activeEnrollmentsCount.value },
  { id: 'monetizacion', label: 'Monetización y Reportes', icon: TrendingUp }
])

function navigateTo(path) {
  router.push(path)
}
</script>

<template>
  <div class="dashboard-content">
    <!-- HEADER SIEMPRE VISIBLE CON BOTÓN ESCANEAR ASISTENCIA -->
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <LayoutDashboard :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Resumen general</h1>
          <p>Información en tiempo real y acceso rápido a módulos del sistema.</p>
        </div>
      </div>

      <div class="page-title-actions">
        <button
          type="button"
          class="quick-qr-action-btn"
          @click="router.push('/asistencia/escaner-qr-respaldo')"
          title="Abrir Escáner de Asistencia QR (USB + Cámara)"
        >
          <span class="qr-btn-icon-wrapper">
            <QrCode :size="20" class="qr-btn-icon" />
          </span>
          <div class="qr-btn-text">
            <span class="qr-btn-title">Escanear Asistencia</span>
            <span class="qr-btn-sub">Lector QR</span>
          </div>
        </button>

        <span class="date">
          Año {{ currentYear }}
        </span>
      </div>
    </div>

    <div
      v-if="errorMessage"
      class="error-banner"
    >
      <AlertCircle :size="18" />
      <span>{{ errorMessage }}</span>
    </div>

    <!-- BARRA HORIZONTAL DE PESTAÑAS (ACCESO RÁPIDO Y VISTA PREVIA) -->
    <DashboardModuleTabs
      v-model="activeTab"
      :tabs="dashboardTabs"
      aria-label="Módulos del Panel de Super Administrador"
    />

    <!-- ================================================================ -->
    <!-- TAB 1: RESUMEN (KPIs + GRÁFICAS COMPACTAS + PULSO OPERATIVO)     -->
    <!-- ================================================================ -->
    <div v-if="activeTab === 'resumen'" class="tab-panel-stack" role="tabpanel">
      <div class="stats-grid compact-stats-grid">
        <StatCard
          v-for="stat in stats"
          :key="stat.title"
          v-bind="stat"
        />
      </div>

      <section class="charts-grid compact-charts-grid">
        <!-- 1. GRÁFICA DE BARRAS POR TALLER -->
        <div class="panel large-panel">
          <div class="panel-header">
            <div>
              <h3>{{ selectedMetric === 'revenue' ? 'Ingresos por Taller' : 'Alumnos por Taller' }}</h3>
              <p>Datos reales del catálogo y pagos</p>
            </div>

            <select v-model="selectedMetric">
              <option value="revenue">Ingresos ($)</option>
              <option value="students">Alumnos Inscritos</option>
            </select>
          </div>

          <div
            v-if="workshopStats.length"
            class="bar-chart compact-bar-chart"
          >
            <div
              v-for="taller in workshopStats"
              :key="taller.id"
              class="bar-column"
              @mouseenter="hoveredBar = taller"
              @mouseleave="hoveredBar = null"
            >
              <div
                v-if="hoveredBar?.id === taller.id"
                class="bar-tooltip"
              >
                <strong>{{ taller.nombre }}</strong>
                <span>{{ selectedMetric === 'revenue' ? `$${taller.ingresos.toLocaleString('es-MX')}` : `${taller.alumnos} alumnos` }}</span>
              </div>

              <div
                class="bar"
                :style="{
                  height: `${Math.max(8, ((selectedMetric === 'revenue' ? taller.ingresos : taller.alumnos) / maxWorkshopValue) * 100)}%`,
                  backgroundColor: selectedMetric === 'revenue' ? '#6366f1' : '#3b82f6'
                }"
              ></div>
              <span :title="taller.nombre">{{ taller.shortName }}</span>
            </div>
          </div>

          <div
            v-else
            class="empty-chart"
          >
            <BookOpen :size="32" />
            <p>No hay talleres registrados en el catálogo aún.</p>
          </div>
        </div>

        <!-- 2. GRÁFICA DE LÍNEA: PAGOS POR MES -->
        <div class="panel large-panel">
          <div class="panel-header">
            <div>
              <h3>Pagos por Mes</h3>
              <p>Recaudación mensual en {{ currentYear }}</p>
            </div>
            <span class="chart-tag"><TrendingUp :size="14" /> Real</span>
          </div>

          <div class="line-chart-container">
            <svg viewBox="0 0 500 200" class="line-svg">
              <defs>
                <linearGradient id="areaGrad" x1="0%" y1="0%" x2="0%" y2="100%">
                  <stop offset="0%" stop-color="#6366f1" stop-opacity="0.35" />
                  <stop offset="100%" stop-color="#6366f1" stop-opacity="0.0" />
                </linearGradient>
              </defs>

              <line x1="0" y1="40" x2="500" y2="40" stroke="#f1f5f9" stroke-dasharray="4" />
              <line x1="0" y1="100" x2="500" y2="100" stroke="#f1f5f9" stroke-dasharray="4" />
              <line x1="0" y1="160" x2="500" y2="160" stroke="#f1f5f9" stroke-dasharray="4" />

              <polygon v-if="linePoints.length" :points="svgAreaString" fill="url(#areaGrad)" />

              <polyline
                v-if="linePoints.length"
                :points="svgPolylineString"
                fill="none"
                stroke="#6366f1"
                stroke-width="3"
                stroke-linecap="round"
                stroke-linejoin="round"
              />

              <circle
                v-for="pt in linePoints"
                :key="pt.name"
                :cx="pt.x"
                :cy="pt.y"
                r="5"
                class="data-circle"
                :class="{ active: hoveredMonth?.name === pt.name }"
                @mouseenter="hoveredMonth = pt"
                @mouseleave="hoveredMonth = null"
              />
            </svg>

            <div
              v-if="hoveredMonth"
              class="month-tooltip"
              :style="{ left: `${(hoveredMonth.x / 500) * 100}%` }"
            >
              <strong>{{ hoveredMonth.name }}</strong>
              <span>${{ hoveredMonth.total.toLocaleString('es-MX') }} ({{ hoveredMonth.count }} pagos)</span>
            </div>

            <div class="months">
              <span v-for="m in monthNames" :key="m">{{ m }}</span>
            </div>
          </div>
        </div>

        <!-- 3. DONA DE ESTADO DE PAGOS -->
        <div class="panel recurrent-panel">
          <div class="panel-header">
            <div>
              <h3>Estado de Cobros</h3>
              <p>Distribución de pagos</p>
            </div>
          </div>

          <div class="donut-section">
            <div
              class="donut"
              :style="{ background: paymentDistribution.conicGradient }"
            >
              <div class="donut-center">
                <strong>{{ paymentDistribution.pagadosPct }}%</strong>
                <small>Al corriente</small>
              </div>
            </div>

            <div class="legend">
              <div class="legend-row">
                <span class="dot green"></span>
                <span>Pagados</span>
                <strong>{{ paymentDistribution.pagados }} ({{ paymentDistribution.pagadosPct }}%)</strong>
              </div>

              <div class="legend-row">
                <span class="dot yellow"></span>
                <span>Pendientes</span>
                <strong>{{ paymentDistribution.pendientes }} ({{ paymentDistribution.pendientesPct }}%)</strong>
              </div>

              <div class="legend-row">
                <span class="dot red"></span>
                <span>Vencidos</span>
                <strong>{{ paymentDistribution.vencidos }} ({{ paymentDistribution.vencidosPct }}%)</strong>
              </div>
            </div>
          </div>
        </div>
      </section>

      <!-- PULSO COMPACTO DEL DÍA (EVITA SCROLL LARGO; DETALLE EN PESTAÑAS) -->
      <section class="summary-pulse-grid">
        <div class="panel pulse-card">
          <div class="pulse-card-head">
            <div class="pulse-title-group">
              <div class="agenda-icon-wrap compact-icon">
                <CalendarDays :size="18" />
              </div>
              <div>
                <h3>Agenda de Hoy · {{ todayInfo.dayName }}</h3>
                <p>{{ todaySchedules.length ? `${todaySchedules.length} sesiones programadas` : 'Sin sesiones programadas hoy' }}</p>
              </div>
            </div>
            <button type="button" class="pulse-link-btn" @click="activeTab = 'horarios'">
              Ver horarios <ArrowRight :size="14" />
            </button>
          </div>
          <div v-if="todaySchedules.length" class="pulse-mini-list">
            <div v-for="item in todaySchedules.slice(0, 3)" :key="item.id" class="pulse-mini-row">
              <span class="pulse-time"><Clock :size="12" /> {{ item.horario }}</span>
              <strong class="pulse-main-text">{{ item.nombreCurso }}</strong>
              <span class="status-pill" :class="item.status">{{ item.statusLabel }}</span>
            </div>
          </div>
          <p v-else class="pulse-empty-note">Sin clases registradas para {{ todayInfo.dayName }}.</p>
        </div>

        <div class="panel pulse-card">
          <div class="pulse-card-head">
            <div class="pulse-title-group">
              <div class="agenda-icon-wrap compact-icon">
                <CreditCard :size="18" />
              </div>
              <div>
                <h3>Movimientos Recientes</h3>
                <p>{{ pendingAndOverdueCount }} pendientes o vencidos · {{ paymentDistribution.pagados }} cobrados</p>
              </div>
            </div>
            <button type="button" class="pulse-link-btn" @click="activeTab = 'pagos'">
              Ver pagos <ArrowRight :size="14" />
            </button>
          </div>
          <div v-if="recentPayments.length" class="pulse-mini-list">
            <div v-for="pago in recentPayments.slice(0, 3)" :key="pago.id" class="pulse-mini-row">
              <strong class="pulse-main-text">{{ pago.alumno }}</strong>
              <span class="pulse-sub-text">{{ pago.monto }}</span>
              <span
                class="status"
                :class="{
                  paid: pago.estado === 'PAGADO',
                  pending: pago.estado === 'PENDIENTE',
                  overdue: pago.estado === 'VENCIDO'
                }"
              >
                {{ pago.estado }}
              </span>
            </div>
          </div>
          <p v-else class="pulse-empty-note">Aún no se registran movimientos de pago.</p>
        </div>
      </section>
    </div>

    <!-- ================================================================ -->
    <!-- TAB 2: USUARIOS                                                  -->
    <!-- ================================================================ -->
    <DashboardPreviewPanel
      v-else-if="activeTab === 'usuarios'"
      title="Usuarios del Sistema"
      subtitle="Vista rápida de cuentas registradas y estado de acceso"
      :icon="Users"
      :highlights="[
        { label: 'Total usuarios', value: (data.usuarios || []).length, tone: 'accent' },
        { label: 'Activos', value: activeUsersCount, tone: 'success' },
        { label: 'Inactivos', value: Math.max(0, (data.usuarios || []).length - activeUsersCount), tone: 'neutral' }
      ]"
      @open-module="navigateTo('/admin/usuarios')"
    >
      <div v-if="recentUsers.length" class="table-responsive">
        <table class="preview-compact-table">
          <thead>
            <tr>
              <th>Usuario</th>
              <th>Rol</th>
              <th>Correo</th>
              <th>Estado</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="u in recentUsers" :key="u.id">
              <td>
                <strong>{{ u.nombre }}</strong>
                <span v-if="u.username" class="cell-sub-inline">@{{ u.username }}</span>
              </td>
              <td><span class="preview-tag" :class="u.rolBadgeClass">{{ u.rol }}</span></td>
              <td>{{ u.correo }}</td>
              <td>
                <span class="status" :class="u.active ? 'paid' : 'overdue'">{{ u.estado }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="empty-state-mini">
        <p>No hay usuarios registrados en el sistema.</p>
      </div>
    </DashboardPreviewPanel>

    <!-- ================================================================ -->
    <!-- TAB 3: ROLES                                                     -->
    <!-- ================================================================ -->
    <DashboardPreviewPanel
      v-else-if="activeTab === 'roles'"
      title="Roles y Permisos"
      subtitle="Distribución de perfiles de acceso en la plataforma"
      :icon="ShieldCheck"
      :highlights="[
        { label: 'Roles definidos', value: (data.roles || []).length, tone: 'accent' },
        { label: 'Usuarios asignados', value: (data.usuarios || []).length, tone: 'neutral' }
      ]"
      @open-module="navigateTo('/admin/roles')"
    >
      <div v-if="rolesPreview.length" class="preview-roles-grid">
        <div v-for="r in rolesPreview" :key="r.id" class="preview-role-card">
          <div class="preview-role-top">
            <strong>{{ r.nombre }}</strong>
            <span class="preview-tag">{{ r.usuariosCount }} usuario(s)</span>
          </div>
          <p>{{ r.descripcion }}</p>
        </div>
      </div>
      <div v-else class="empty-state-mini">
        <p>No hay roles configurados todavía.</p>
      </div>
    </DashboardPreviewPanel>

    <!-- ================================================================ -->
    <!-- TAB 4: ALUMNOS                                                   -->
    <!-- ================================================================ -->
    <DashboardPreviewPanel
      v-else-if="activeTab === 'alumnos'"
      title="Padrón de Alumnos"
      subtitle="Últimos alumnos dados de alta en Casa de la Cultura"
      :icon="GraduationCap"
      :highlights="[
        { label: 'Total alumnos', value: (data.alumnos || []).length, tone: 'accent' },
        { label: 'Activos', value: (data.alumnos || []).filter(a => a.estado === 'ACTIVO' || !a.estado).length, tone: 'success' },
        { label: 'Con credencial QR', value: studentsWithQrCount, tone: 'neutral' }
      ]"
      @open-module="navigateTo('/admin/alumnos')"
    >
      <div v-if="recentStudents.length" class="table-responsive">
        <table class="preview-compact-table">
          <thead>
            <tr>
              <th>Alumno</th>
              <th>Matrícula</th>
              <th>Contacto</th>
              <th>Estado</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="st in recentStudents" :key="st.id">
              <td>
                <div class="user-cell-mini">
                  <div class="avatar-mini">
                    <img v-if="st.fotoUrl" :src="st.fotoUrl" alt="Foto" class="avatar-img-table" />
                    <span v-else>{{ getInitials(st.nombre) }}</span>
                  </div>
                  <strong>{{ st.nombre }}</strong>
                </div>
              </td>
              <td><span class="preview-tag">{{ st.matricula }}</span></td>
              <td>{{ st.contacto }}</td>
              <td>
                <span class="status" :class="st.estado === 'INACTIVO' ? 'overdue' : 'paid'">{{ st.estado }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="empty-state-mini">
        <p>No hay alumnos registrados todavía.</p>
      </div>
    </DashboardPreviewPanel>

    <!-- ================================================================ -->
    <!-- TAB 5: DOCENTES                                                  -->
    <!-- ================================================================ -->
    <DashboardPreviewPanel
      v-else-if="activeTab === 'docentes'"
      title="Plantilla de Docentes"
      subtitle="Instructores culturales registrados y especialidades"
      :icon="UserCheck"
      :highlights="[
        { label: 'Total docentes', value: (data.docentes || []).length, tone: 'accent' },
        { label: 'Activos', value: (data.docentes || []).filter(d => d.estado === 'ACTIVO' || !d.estado).length, tone: 'success' },
        { label: 'Especialidades', value: distinctSpecialtiesCount, tone: 'neutral' }
      ]"
      @open-module="navigateTo('/admin/docentes')"
    >
      <div v-if="recentTeachers.length" class="table-responsive">
        <table class="preview-compact-table">
          <thead>
            <tr>
              <th>Docente</th>
              <th>Especialidad</th>
              <th>Contacto</th>
              <th>Estado</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="doc in recentTeachers" :key="doc.id">
              <td><strong>{{ doc.nombre }}</strong></td>
              <td>{{ doc.especialidad }}</td>
              <td>{{ doc.contacto }}</td>
              <td>
                <span class="status" :class="doc.estado === 'INACTIVO' ? 'overdue' : 'paid'">{{ doc.estado }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="empty-state-mini">
        <p>No hay docentes registrados todavía.</p>
      </div>
    </DashboardPreviewPanel>

    <!-- ================================================================ -->
    <!-- TAB 6: TALLERES                                                  -->
    <!-- ================================================================ -->
    <DashboardPreviewPanel
      v-else-if="activeTab === 'talleres'"
      title="Catálogo de Talleres y Cursos"
      subtitle="Talleres culturales con mayor demanda y grupos asignados"
      :icon="BookOpen"
      :highlights="[
        { label: 'Talleres', value: (data.cursos || []).length, tone: 'accent' },
        { label: 'Grupos', value: (data.grupos || []).length, tone: 'neutral' },
        { label: 'Categorías', value: (data.categorias || []).length, tone: 'neutral' }
      ]"
      @open-module="navigateTo('/admin/talleres')"
    >
      <div v-if="topTalleres.length" class="table-responsive">
        <table class="preview-compact-table">
          <thead>
            <tr>
              <th>Taller</th>
              <th>Grupos</th>
              <th>Inscritos</th>
              <th>Ingresos recaudados</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="t in topTalleres" :key="t.id">
              <td><strong>{{ t.nombre }}</strong></td>
              <td>{{ t.gruposCount }}</td>
              <td><span class="preview-tag">{{ t.alumnos }} alumnos</span></td>
              <td><strong>{{ formatCurrency(t.ingresos) }}</strong></td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="empty-state-mini">
        <p>No hay talleres registrados en el catálogo.</p>
      </div>
    </DashboardPreviewPanel>

    <!-- ================================================================ -->
    <!-- TAB 7: HORARIOS                                                  -->
    <!-- ================================================================ -->
    <DashboardPreviewPanel
      v-else-if="activeTab === 'horarios'"
      :title="`Horarios y Clases de Hoy (${todayInfo.dayName})`"
      :subtitle="todayInfo.fullDate"
      :icon="CalendarDays"
      :highlights="[
        { label: 'Clases hoy', value: todaySchedules.length, tone: 'accent' },
        { label: 'En curso', value: todaySchedules.filter(s => s.status === 'active').length, tone: 'success' },
        { label: 'Próximas', value: todaySchedules.filter(s => s.status === 'upcoming').length, tone: 'warning' },
        { label: 'Sesiones semanales', value: (data.horarios || []).length, tone: 'neutral' }
      ]"
      @open-module="navigateTo('/admin/horarios')"
    >
      <div v-if="todaySchedules.length" class="today-schedules-cards">
        <div
          v-for="item in todaySchedules.slice(0, 6)"
          :key="item.id"
          class="today-card"
          :class="item.status"
        >
          <div class="card-time-row">
            <Clock :size="13" />
            <strong>{{ item.horario }}</strong>
            <span class="status-pill" :class="item.status">{{ item.statusLabel }}</span>
          </div>
          <div class="card-course-title">{{ item.nombreCurso }}</div>
          <div class="card-group-subtitle">{{ item.nombreGrupo }}</div>
        </div>
      </div>
      <div v-else class="empty-state-mini">
        <p>No hay talleres con clases programadas para hoy ({{ todayInfo.dayName }}).</p>
      </div>
    </DashboardPreviewPanel>

    <!-- ================================================================ -->
    <!-- TAB 8: INSCRIPCIONES                                             -->
    <!-- ================================================================ -->
    <DashboardPreviewPanel
      v-else-if="activeTab === 'inscripciones'"
      title="Inscripciones a Talleres"
      subtitle="Últimas asignaciones de alumnos a grupos culturales"
      :icon="ClipboardList"
      :highlights="[
        { label: 'Inscripciones activas', value: activeEnrollmentsCount, tone: 'accent' },
        { label: 'Total histórico', value: (data.inscripciones || []).length, tone: 'neutral' },
        { label: 'Grupos registrados', value: (data.grupos || []).length, tone: 'neutral' }
      ]"
      @open-module="navigateTo('/admin/inscripciones')"
    >
      <div v-if="recentEnrollments.length" class="table-responsive">
        <table class="preview-compact-table">
          <thead>
            <tr>
              <th>Alumno</th>
              <th>Taller / Grupo</th>
              <th>Fecha</th>
              <th>Estado</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="ins in recentEnrollments" :key="ins.id">
              <td><strong>{{ ins.alumno }}</strong></td>
              <td>{{ ins.taller }}</td>
              <td>{{ ins.fecha }}</td>
              <td>
                <span class="status" :class="ins.estado === 'ACTIVA' ? 'paid' : 'pending'">{{ ins.estado }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="empty-state-mini">
        <p>No se han registrado inscripciones aún.</p>
      </div>
    </DashboardPreviewPanel>

    <!-- ================================================================ -->
    <!-- TAB 9: ASISTENCIAS                                               -->
    <!-- ================================================================ -->
    <DashboardPreviewPanel
      v-else-if="activeTab === 'asistencias'"
      title="Control de Asistencias"
      subtitle="Últimos registros de asistencia tomados por QR o pase de lista"
      :icon="CheckSquare"
      :highlights="[
        { label: 'Total registros', value: attendanceSummary.total, tone: 'accent' },
        { label: 'Presentes', value: attendanceSummary.presentes, tone: 'success' },
        { label: 'Retardos', value: attendanceSummary.retardos, tone: 'warning' },
        { label: 'Faltas', value: attendanceSummary.faltas, tone: 'danger' }
      ]"
      @open-module="navigateTo('/admin/asistencias')"
    >
      <div v-if="recentAttendances.length" class="table-responsive">
        <table class="preview-compact-table">
          <thead>
            <tr>
              <th>Alumno</th>
              <th>Taller / Grupo</th>
              <th>Fecha</th>
              <th>Estado</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="att in recentAttendances" :key="att.id">
              <td><strong>{{ att.alumno }}</strong></td>
              <td>{{ att.taller }}</td>
              <td>{{ att.fecha }}</td>
              <td>
                <span
                  class="status"
                  :class="{
                    paid: att.estado === 'PRESENTE',
                    pending: att.estado === 'RETARDO',
                    overdue: att.estado === 'FALTA' || att.estado === 'AUSENTE'
                  }"
                >
                  {{ att.estado }}
                </span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="empty-state-mini">
        <p>No hay registros de asistencia capturados todavía.</p>
      </div>
    </DashboardPreviewPanel>

    <!-- ================================================================ -->
    <!-- TAB 10: PAGOS                                                    -->
    <!-- ================================================================ -->
    <DashboardPreviewPanel
      v-else-if="activeTab === 'pagos'"
      title="Control de Pagos y Adeudos"
      subtitle="Últimos movimientos registrados y balance de cobranza"
      :icon="CreditCard"
      :highlights="[
        { label: 'Pagados', value: paymentDistribution.pagados, tone: 'success' },
        { label: 'Pendientes', value: paymentDistribution.pendientes, tone: 'warning' },
        { label: 'Vencidos', value: paymentDistribution.vencidos, tone: 'danger' },
        { label: 'Recaudado', value: formatCurrency(totalPaidRevenue), tone: 'accent' }
      ]"
      @open-module="navigateTo('/admin/pagos')"
    >
      <div v-if="recentPayments.length" class="table-responsive">
        <table class="preview-compact-table">
          <thead>
            <tr>
              <th>Alumno</th>
              <th>Taller</th>
              <th>Fecha</th>
              <th>Monto</th>
              <th>Estado</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="pago in recentPayments" :key="pago.id">
              <td>
                <div class="user-cell-mini">
                  <div class="avatar-mini">
                    <img v-if="pago.fotoUrl" :src="pago.fotoUrl" alt="Foto" class="avatar-img-table" />
                    <span v-else>{{ getInitials(pago.alumno) }}</span>
                  </div>
                  <strong>{{ pago.alumno }}</strong>
                </div>
              </td>
              <td>{{ pago.taller }}</td>
              <td>{{ pago.fecha }}</td>
              <td><strong>{{ pago.monto }}</strong></td>
              <td>
                <span
                  class="status"
                  :class="{
                    paid: pago.estado === 'PAGADO',
                    pending: pago.estado === 'PENDIENTE',
                    overdue: pago.estado === 'VENCIDO'
                  }"
                >
                  {{ pago.estado }}
                </span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="empty-state-mini">
        <p>No se han registrado pagos en el sistema aún.</p>
      </div>
    </DashboardPreviewPanel>

    <!-- ================================================================ -->
    <!-- TAB 11: CREDENCIALES QR                                          -->
    <!-- ================================================================ -->
    <DashboardPreviewPanel
      v-else-if="activeTab === 'credenciales'"
      title="Credenciales Digitales QR"
      subtitle="Cobertura de identificación y últimos alumnos listos para impresión"
      :icon="QrCode"
      :highlights="[
        { label: 'Con credencial QR', value: studentsWithQrCount, tone: 'success' },
        { label: 'Sin código asignado', value: Math.max(0, (data.alumnos || []).length - studentsWithQrCount), tone: 'warning' },
        { label: 'Cobertura QR', value: `${qrCoveragePct}%`, tone: 'accent' }
      ]"
      @open-module="navigateTo('/admin/credenciales')"
    >
      <div v-if="recentStudents.length" class="table-responsive">
        <table class="preview-compact-table">
          <thead>
            <tr>
              <th>Alumno</th>
              <th>Matrícula</th>
              <th>Estado de Credencial</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="st in recentStudents" :key="st.id">
              <td><strong>{{ st.nombre }}</strong></td>
              <td><span class="preview-tag">{{ st.matricula }}</span></td>
              <td>
                <span class="status" :class="st.hasQr ? 'paid' : 'pending'">
                  {{ st.hasQr ? 'QR LISTO' : 'PENDIENTE' }}
                </span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="empty-state-mini">
        <p>No hay alumnos disponibles para emisión de credenciales.</p>
      </div>
    </DashboardPreviewPanel>

    <!-- ================================================================ -->
    <!-- TAB 12: EMISIÓN DE DIPLOMAS                                      -->
    <!-- ================================================================ -->
    <DashboardPreviewPanel
      v-else-if="activeTab === 'diplomas'"
      title="Emisión de Diplomas y Constancias"
      subtitle="Alumnos inscritos elegibles para generación de constancias oficiales"
      :icon="Award"
      :highlights="[
        { label: 'Inscripciones elegibles', value: activeEnrollmentsCount, tone: 'accent' },
        { label: 'Talleres disponibles', value: (data.cursos || []).length, tone: 'neutral' },
        { label: 'Alumnos registrados', value: (data.alumnos || []).length, tone: 'neutral' }
      ]"
      @open-module="navigateTo('/admin/diplomas')"
    >
      <div v-if="diplomaCandidates.length" class="table-responsive">
        <table class="preview-compact-table">
          <thead>
            <tr>
              <th>Alumno</th>
              <th>Matrícula</th>
              <th>Taller</th>
              <th>Grupo</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in diplomaCandidates" :key="item.id">
              <td><strong>{{ item.alumno }}</strong></td>
              <td><span class="preview-tag">{{ item.matricula }}</span></td>
              <td>{{ item.taller }}</td>
              <td>{{ item.grupo }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="empty-state-mini">
        <p>No hay inscripciones activas para emitir diplomas todavía.</p>
      </div>
    </DashboardPreviewPanel>

    <!-- ================================================================ -->
    <!-- TAB 13: MONETIZACIÓN Y REPORTES                                  -->
    <!-- ================================================================ -->
    <DashboardPreviewPanel
      v-else-if="activeTab === 'monetizacion'"
      title="Monetización y Reportes Financieros"
      subtitle="Rendimiento financiero por taller y acceso directo a reportes ejecutivos"
      :icon="TrendingUp"
      action-label="Abrir Monetización"
      secondary-action-label="Abrir Reportes"
      :secondary-action-icon="BarChart3"
      :highlights="[
        { label: 'Ingresos totales', value: formatCurrency(totalPaidRevenue), tone: 'accent' },
        { label: 'Al corriente', value: `${paymentDistribution.pagadosPct}%`, tone: 'success' },
        { label: 'Pagos registrados', value: (data.pagos || []).length, tone: 'neutral' },
        { label: 'Talleres activos', value: (data.cursos || []).length, tone: 'neutral' }
      ]"
      @open-module="navigateTo('/admin/monetizacion')"
      @secondary-action="navigateTo('/admin/reportes')"
    >
      <div v-if="topRevenueWorkshops.length" class="table-responsive">
        <table class="preview-compact-table">
          <thead>
            <tr>
              <th>Taller</th>
              <th>Grupos</th>
              <th>Inscritos</th>
              <th>Ingresos recaudados</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="t in topRevenueWorkshops" :key="t.id">
              <td><strong>{{ t.nombre }}</strong></td>
              <td>{{ t.gruposCount }}</td>
              <td>{{ t.alumnos }}</td>
              <td><strong>{{ formatCurrency(t.ingresos) }}</strong></td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="empty-state-mini">
        <p>No hay datos financieros por taller registrados todavía.</p>
      </div>
    </DashboardPreviewPanel>
  </div>
</template>

<style scoped src="../../../assets/styles/dashboard.css"></style>
<style scoped src="../../../assets/styles/dashboard-tabs.css"></style>
