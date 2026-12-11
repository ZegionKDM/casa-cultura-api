<script setup>
import { computed, defineAsyncComponent, onMounted, reactive, ref, watch } from 'vue'
import DashboardLayout from '../../../components/DashboardLayout.vue'
import { clearStoredSession } from '../../../services/apiService'
import {
  createStudent,
  updateStudent,
  deactivateStudent,
  activateStudent,
  deleteStudent,
  generateStudentCredential,
  enrollStudent,
  generateStudentUser,
  getSupervisorData
} from '../../../services/supervisorService'
import {
  fetchUnprovisionedUsers,
  notifyAllAutomaticPayments
} from '../../../services/superAdminService.js'
import { useRouter } from 'vue-router'
import {
  LayoutDashboard,
  GraduationCap,
  ClipboardList,
  Users,
  BookOpen,
  CalendarDays,
  CreditCard,
  QrCode as QrIcon,
  Award,
  Plus,
  Search,
  CheckCircle2,
  AlertCircle,
  X,
  Sparkles,
  ArrowRight,
  ArrowUpDown,
  Filter,
  Layers,
  Calendar,
  Settings,
  Bell,
  Mail,
  Loader2,
  UserCheck,
  UserX,
  Clock,
  Download,
  FileSpreadsheet
} from 'lucide-vue-next'
import { useAdminData } from '../../admin/composables/useAdminData.js'
import { useRealtimeSync } from '../../../composables/useRealtimeSync.js'
import { useDocumentTemplates } from '../composables/useDocumentTemplates.js'
import { confirmAction } from '../../../composables/useConfirmDialog.js'
import { formatStudentUsername } from '../../../utils/matriculaGenerator.js'
import { extractMediaUrl, resolveMediaUrl } from '../../../utils/mediaUrl.js'
import { resolvePaymentAmount } from '../../../utils/workshopBilling.js'
import StatCard from '../../dashboard/components/StatCard.vue'
import AlumnoTable from '../../alumnos/components/AlumnoTable.vue'
import AlumnoFormModal from '../../alumnos/components/AlumnoFormModal.vue'
import AlumnoImportModal from '../../alumnos/components/AlumnoImportModal.vue'
import StudentCredentialModal from '../../alumnos/components/StudentCredentialModal.vue'
import StudentUserModal from '../../alumnos/components/StudentUserModal.vue'
import CameraCaptureModal from '../../../components/common/CameraCaptureModal.vue'
import DashboardModuleTabs from '../../../components/common/DashboardModuleTabs.vue'
import DashboardPreviewPanel from '../../../components/common/DashboardPreviewPanel.vue'
import NotificationBell from '../../../components/common/NotificationBell.vue'
import AiAssistantDrawer from '../../ai/components/AiAssistantDrawer.vue'

// Integrated modules for Supervisor
const AdminInscripcionesView = defineAsyncComponent(() => import('../../inscripciones/views/AdminInscripcionesView.vue'))
const AdminTalleresView = defineAsyncComponent(() => import('../../talleres/views/AdminTalleresView.vue'))
const AdminHorariosView = defineAsyncComponent(() => import('../../horarios/views/AdminHorariosView.vue'))
const AdminPagosView = defineAsyncComponent(() => import('../../pagos/views/AdminPagosView.vue'))
const AdminUsuariosView = defineAsyncComponent(() => import('../../usuarios/views/AdminUsuariosView.vue'))
const AdminConfiguracionView = defineAsyncComponent(() => import('../../reportes/views/AdminConfiguracionView.vue'))
import SupervisorCredentialsTab from '../components/SupervisorCredentialsTab.vue'
import SupervisorDiplomasTab from '../components/SupervisorDiplomasTab.vue'

const router = useRouter()
const activeView = ref('resumen')
const dashboardTab = ref('resumen')
const notificationBellRef = ref(null)
const { data, toast, showToast, loadAllData, refreshModules, exportToCsv } = useAdminData()
const { loadTemplates } = useDocumentTemplates()

const isLoading = ref(true)
const errorMessage = ref('')
const successMessage = ref('')
const isSaving = ref(false)

// Notifications and Unprovisioned summary
const unprovisionedStudentsCount = ref(0)
const unprovisionedStudents = ref([])
const isNotifyingPayments = ref(false)

// Student search & filter & sort
const studentSearch = ref('')
const studentFilter = ref('ALL') // 'ALL' | 'ACTIVE' | 'INACTIVE'
const studentSortBy = ref('RECIENTES') // 'RECIENTES' | 'ANTIGUOS' | 'NOMBRE_ASC' | 'NOMBRE_DESC'

// Modals state for Alumno
const showStudentModal = ref(false)
const showImportModal = ref(false)
const studentModalMode = ref('create') // 'create' | 'edit'
const editingStudentId = ref(null)
const editingStudentData = ref({})
const capturedPhotoUrl = ref('')

const showCredentialModal = ref(false)
const credentialInfo = ref(null)

const showUserModal = ref(false)
const userStudentId = ref(null)
const userStudentDefaultUsername = ref('')
const userStudentName = ref('')
const userStudentPhoto = ref('')
const currentStudent = ref(null)
const userErrorMessage = ref('')

const showCameraModal = ref(false)

function getInitialUser() {
  if (typeof window !== 'undefined') {
    try {
      const raw = window.localStorage?.getItem('casa-cultura-user') || window.sessionStorage?.getItem('casa-cultura-user')
      return raw ? JSON.parse(raw) : {}
    } catch {
      return {}
    }
  }
  return {}
}

const currentUser = getInitialUser()

// Supervisor display name
const supervisorName = computed(() => {
  if (currentUser.persona?.nombre) {
    return `${currentUser.persona.nombre} ${currentUser.persona.apellidoPaterno || ''}`.trim()
  }
  return currentUser.nombreUsuario || 'Supervisor'
})

// Current date formatted
const formattedDate = computed(() => {
  return new Date().toLocaleDateString('es-MX', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric'
  })
})

// Complete categorized nav items for supervisor portal (matches AdminSidebar hierarchy)
const navItems = [
  {
    title: 'PRINCIPAL',
    items: [
      { id: 'resumen', label: 'Mi Dashboard', icon: LayoutDashboard }
    ]
  },
  {
    title: 'GESTIÓN ACADÉMICA',
    items: [
      { id: 'alumnos', label: 'Gestión de Alumnos', icon: GraduationCap },
      { id: 'usuarios-alumnos', label: 'Usuarios de Alumnos', icon: Users },
      { id: 'talleres', label: 'Cursos y Talleres', icon: BookOpen },
      { id: 'horarios', label: 'Horarios y Clases', icon: CalendarDays },
      { id: 'inscripciones', label: 'Asignar a Cursos', icon: ClipboardList }
    ]
  },
  {
    title: 'CONTROL Y DOCUMENTACIÓN',
    items: [
      { id: 'pagos', label: 'Control de Pagos', icon: CreditCard },
      { id: 'credenciales', label: 'Credenciales QR', icon: QrIcon },
      { id: 'diplomas', label: 'Emisión de Diplomas', icon: Award }
    ]
  },
  {
    title: 'CONFIGURACIÓN',
    items: [
      { id: 'configuracion', label: 'Configuración', icon: Settings }
    ]
  }
]

// Helper: Estimate or read real payment amount
function getPaymentAmount(p) {
  return resolvePaymentAmount(p, data.ofertas, data.grupos, data.inscripciones)
}

// 1. STATS CALCULATIONS (REAL BACKEND DATA FOR SUPERVISOR)
const stats = computed(() => {
  const activeStudents = (data.alumnos || []).filter(a => a.estado === 'ACTIVO' || !a.estado).length
  const totalCourses = (data.cursos || []).length
  const totalGroups = (data.grupos || []).length
  const activeEnrollments = (data.inscripciones || []).filter(i => i.estado === 'ACTIVA' || !i.estado).length
  const paidCount = (data.pagos || []).filter(p => p.estado === 'PAGADO').length
  const pendingCount = (data.pagos || []).filter(p => p.estado === 'PENDIENTE' || p.estado === 'VENCIDO').length
  const totalStudents = (data.alumnos || []).length
  const studentsWithUser = Math.max(0, totalStudents - unprovisionedStudentsCount.value)

  return [
    {
      title: 'Total Alumnos',
      value: totalStudents,
      subtitle: `Activos: ${activeStudents}`,
      icon: Users,
      color: '#6366f1'
    },
    {
      title: 'Cursos y Talleres',
      value: totalCourses,
      subtitle: `Grupos: ${totalGroups}`,
      icon: BookOpen,
      color: '#f59e0b'
    },
    {
      title: 'Inscripciones Activas',
      value: activeEnrollments,
      subtitle: 'Ciclo actual',
      icon: CalendarDays,
      color: '#3b82f6'
    },
    {
      title: 'Control de Cobros',
      value: `${paidCount} pagados`,
      subtitle: `${pendingCount} pendientes`,
      icon: CreditCard,
      color: '#10b981'
    },
    {
      title: 'Usuarios de Alumnos',
      value: `${studentsWithUser} cuentas`,
      subtitle: `${unprovisionedStudentsCount.value} sin usuario`,
      icon: GraduationCap,
      color: '#8b5cf6'
    }
  ]
})

// 2. AGENDA DE HOY (Horarios del día en curso)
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

// 3. MOVIMIENTOS RECIENTES DE PAGOS
const recentPayments = computed(() => {
  if (!data.pagos || data.pagos.length === 0) return []

  return [...data.pagos].reverse().slice(0, 5).map(p => {
    const inscripcion = (data.inscripciones || []).find(i => i.id === p.inscripcionId)
    const alumno = (data.alumnos || []).find(a => a.id === inscripcion?.alumnoId)
    const grupo = (data.grupos || []).find(g => g.id === inscripcion?.grupoId)
    const oferta = grupo ? (data.ofertas || []).find(o => o.id === grupo.ofertaId) : null
    const curso = oferta ? (data.cursos || []).find(c => c.id === oferta.cursoId) : null

    const alumnoName = alumno
      ? `${alumno.nombre} ${alumno.apellidoPaterno}`.trim()
      : (p.alumno || `Inscripción #${p.inscripcionId}`)

    const tallerName = curso ? `${curso.nombre} (${grupo.nombreGrupo})` : (grupo?.nombreGrupo || p.taller || 'Taller General')
    const dateFormatted = p.fechaPago || p.fechaVencimiento || 'Sin fecha'
    const amountFormatted = `${getPaymentAmount(p).toFixed(2)}`

    return {
      id: p.id,
      alumno: alumnoName,
      fotoUrl: alumno?.fotoUrl || '',
      taller: tallerName,
      fecha: dateFormatted,
      monto: amountFormatted,
      tipoPago: p.tipoPago,
      estado: p.estado || 'PENDIENTE'
    }
  })
})

// 4. ÚLTIMOS ALUMNOS REGISTRADOS
const recentStudents = computed(() => {
  if (!data.alumnos || data.alumnos.length === 0) return []
  return [...data.alumnos].slice(-5).reverse()
})

// 5. VISTAS PREVIAS COMPACTAS PARA LAS PESTAÑAS DEL DASHBOARD DEL SUPERVISOR
const activeEnrollmentsCount = computed(() =>
  (data.inscripciones || []).filter(i => i.estado === 'ACTIVA' || !i.estado).length
)

const pendingPaymentsCount = computed(() =>
  (data.pagos || []).filter(p => p.estado === 'PENDIENTE' || p.estado === 'VENCIDO').length
)

const studentsWithQrCount = computed(() =>
  (data.alumnos || []).filter(a => Boolean(a.qrCredential || a.qrCredentialHash || a.matricula)).length
)

const qrCoveragePct = computed(() => {
  const total = (data.alumnos || []).length
  if (!total) return 0
  return Math.round((studentsWithQrCount.value / total) * 100)
})

const supervisorWorkshopsPreview = computed(() => {
  return (data.cursos || []).slice(0, 5).map(curso => {
    const ofertaIds = (data.ofertas || []).filter(o => o.cursoId === curso.id).map(o => o.id)
    const grupos = (data.grupos || []).filter(
      g => (g.ofertaId && ofertaIds.includes(g.ofertaId)) || g.cursoId === curso.id || g.nombreCurso === curso.nombre
    )
    const groupIds = grupos.map(g => g.id)
    const inscritos = (data.inscripciones || []).filter(i => groupIds.includes(i.grupoId)).length
    return {
      id: curso.id,
      nombre: curso.nombre || 'Taller',
      gruposCount: grupos.length,
      inscritos
    }
  })
})

const recentEnrollmentsPreview = computed(() => {
  return [...(data.inscripciones || [])].slice(-5).reverse().map(ins => {
    const al = (data.alumnos || []).find(a => a.id === ins.alumnoId)
    const grp = (data.grupos || []).find(g => g.id === ins.grupoId)
    const ofr = grp ? (data.ofertas || []).find(o => o.id === grp.ofertaId) : null
    const crs = ofr ? (data.cursos || []).find(c => c.id === ofr.cursoId) : null
    const rawDate = ins.fechaInscripcion || ins.createdAt
    return {
      id: ins.id,
      alumno: al ? `${al.nombre} ${al.apellidoPaterno || ''}`.trim() : (ins.alumnoNombre || `Alumno #${ins.alumnoId}`),
      taller: crs ? `${crs.nombre} (${grp?.nombreGrupo || 'Grupo'})` : (grp?.nombreGrupo || 'Taller'),
      fecha: rawDate ? String(rawDate).slice(0, 10) : 'Sin fecha',
      estado: ins.estado || 'ACTIVA'
    }
  })
})

const diplomaCandidatesPreview = computed(() => {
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

const supervisorDashboardTabs = computed(() => [
  { id: 'resumen', label: 'Resumen', icon: LayoutDashboard },
  { id: 'alumnos', label: 'Gestión de Alumnos', icon: GraduationCap, badge: (data.alumnos || []).length },
  {
    id: 'usuarios-alumnos',
    label: 'Usuarios de Alumnos',
    icon: Users,
    badge: unprovisionedStudentsCount.value,
    badgeTone: unprovisionedStudentsCount.value > 0 ? 'warning' : 'success'
  },
  { id: 'talleres', label: 'Cursos y Talleres', icon: BookOpen, badge: (data.cursos || []).length },
  {
    id: 'horarios',
    label: 'Horarios y Clases',
    icon: CalendarDays,
    badge: todaySchedules.value.length,
    badgeTone: todaySchedules.value.length > 0 ? 'accent' : 'neutral'
  },
  { id: 'inscripciones', label: 'Asignar a Cursos', icon: ClipboardList, badge: activeEnrollmentsCount.value },
  {
    id: 'pagos',
    label: 'Control de Pagos',
    icon: CreditCard,
    badge: pendingPaymentsCount.value,
    badgeTone: pendingPaymentsCount.value > 0 ? 'danger' : 'success'
  },
  { id: 'credenciales', label: 'Credenciales QR', icon: QrIcon, badge: studentsWithQrCount.value },
  { id: 'diplomas', label: 'Emisión de Diplomas', icon: Award, badge: activeEnrollmentsCount.value }
])

// Filtered and sorted students list
const filteredStudents = computed(() => {
  let list = [...(data.alumnos || [])]

  if (activeView.value === 'alumnos') {
    if (studentFilter.value === 'ACTIVE') {
      list = list.filter((s) => s.estado === 'ACTIVO' || !s.estado)
    } else if (studentFilter.value === 'INACTIVE') {
      list = list.filter((s) => s.estado === 'INACTIVO')
    }
  }

  const q = studentSearch.value.trim().toLowerCase()
  if (q) {
    list = list.filter((student) => {
      const fullName = `${student.nombre} ${student.apellidoPaterno} ${student.apellidoMaterno || ''}`.toLowerCase()
      const mat = (student.matricula || '').toLowerCase()
      const correo = (student.correo || '').toLowerCase()
      const tel = student.telefono || ''
      return fullName.includes(q) || mat.includes(q) || correo.includes(q) || tel.includes(q)
    })
  }

  list.sort((a, b) => {
    if (studentSortBy.value === 'NOMBRE_ASC') {
      const nameA = `${a.nombre} ${a.apellidoPaterno || ''} ${a.apellidoMaterno || ''}`.trim().toLowerCase()
      const nameB = `${b.nombre} ${b.apellidoPaterno || ''} ${b.apellidoMaterno || ''}`.trim().toLowerCase()
      return nameA.localeCompare(nameB)
    }
    if (studentSortBy.value === 'NOMBRE_DESC') {
      const nameA = `${a.nombre} ${a.apellidoPaterno || ''} ${a.apellidoMaterno || ''}`.trim().toLowerCase()
      const nameB = `${b.nombre} ${b.apellidoPaterno || ''} ${b.apellidoMaterno || ''}`.trim().toLowerCase()
      return nameB.localeCompare(nameA)
    }
    if (studentSortBy.value === 'ANTIGUOS') {
      const dateA = a.fechaCreacion || a.createdAt ? new Date(a.fechaCreacion || a.createdAt).getTime() : a.id
      const dateB = b.fechaCreacion || b.createdAt ? new Date(b.fechaCreacion || b.createdAt).getTime() : b.id
      return dateA - dateB
    }
    // RECIENTES (default)
    const dateA = a.fechaCreacion || a.createdAt ? new Date(a.fechaCreacion || a.createdAt).getTime() : a.id
    const dateB = b.fechaCreacion || b.createdAt ? new Date(b.fechaCreacion || b.createdAt).getTime() : b.id
    return dateB - dateA
  })

  return list
})

watch(activeView, () => {
  studentSearch.value = ''
  if (activeView.value === 'resumen') {
    loadUnprovisionedSummary()
  }
})

const SUPERVISOR_SYNC_MODULES = [
  'ALUMNOS',
  'DOCENTES',
  'TALLERES',
  'GRUPOS',
  'HORARIOS',
  'CATEGORIAS',
  'INSCRIPCIONES',
  'PAGOS',
  'ASISTENCIAS',
  'USUARIOS',
  'PLANTILLAS',
  'BITACORA',
]

const { subscribe: subscribeRealtime, syncConnection: syncRealtime } = useRealtimeSync()

watch(
  () => data.alumnos,
  (alumnosList) => {
    if (!showCredentialModal.value || !credentialInfo.value?.id || !Array.isArray(alumnosList)) return
    const fresh = alumnosList.find((a) => Number(a.id) === Number(credentialInfo.value.id))
    if (!fresh) return
    credentialInfo.value = {
      ...credentialInfo.value,
      ...fresh,
      nombreCompleto: `${fresh.nombre || ''} ${fresh.apellidoPaterno || ''} ${fresh.apellidoMaterno || ''}`.trim() || credentialInfo.value.nombreCompleto,
      qrCredential: fresh.qrCredential || credentialInfo.value.qrCredential || fresh.matricula,
      estado: fresh.estado || 'ACTIVO'
    }
  }
)

const SUPERVISOR_NOTIFICATION_TABS = new Set(['pagos', 'alumnos', 'usuarios-alumnos'])

function handleNotificationNavigate(payload) {
  const requestedTab = String(payload?.tab || '').trim().toLowerCase()
  const safeTab = SUPERVISOR_NOTIFICATION_TABS.has(requestedTab) ? requestedTab : 'pagos'
  activeView.value = safeTab
}

onMounted(async () => {
  const initialTab = String(router?.currentRoute?.value?.query?.tab || '').trim().toLowerCase()
  if (SUPERVISOR_NOTIFICATION_TABS.has(initialTab)) {
    activeView.value = initialTab
  }
  syncRealtime?.()
  subscribeRealtime(
    ({ modules }) => {
      const dataModules = (modules || []).filter((m) => m !== 'PLANTILLAS' && m !== 'BITACORA')
      if (dataModules.length > 0) {
        if (typeof refreshModules === 'function') {
          refreshModules(dataModules, { silent: true })
        } else {
          loadAllData(true, { silent: true })
        }
      }
      if (modules.includes('ALUMNOS') || modules.includes('USUARIOS')) {
        loadUnprovisionedSummary()
      }
      if (modules.includes('PLANTILLAS')) {
        loadTemplates(true)
      }
    },
    { modules: SUPERVISOR_SYNC_MODULES, debounceMs: 300, deferWhenModalOpen: true }
  )
  await loadData()
  await loadUnprovisionedSummary()
})

async function loadData() {
  isLoading.value = true
  errorMessage.value = ''
  try {
    await loadAllData(true)
  } catch (error) {
    errorMessage.value = error.message
    if (error.message && (error.message.includes('401') || error.message.includes('403'))) {
      clearStoredSession()
      router.push('/')
    }
  } finally {
    isLoading.value = false
  }
}

async function loadUnprovisionedSummary() {
  try {
    const res = await fetchUnprovisionedUsers()
    const alumnosList = Array.isArray(res?.alumnos) ? res.alumnos : []
    unprovisionedStudents.value = alumnosList
    unprovisionedStudentsCount.value = alumnosList.length
  } catch (e) {
    unprovisionedStudents.value = []
    unprovisionedStudentsCount.value = 0
  }
}

async function handleSendPaymentNotifs() {
  const confirmed = await confirmAction({
    title: 'Avisos de Pago por Correo',
    message: '¿Deseas enviar avisos de pagos retrasados y recordatorios de vencimiento por correo electrónico a todos los alumnos?',
    confirmText: 'Enviar avisos por correo',
    cancelText: 'Cancelar',
    variant: 'info'
  })
  if (!confirmed) {
    return
  }
  isNotifyingPayments.value = true
  try {
    const res = await notifyAllAutomaticPayments(7)
    const count = res?.totalNotificacionesEnviadas ?? res?.data?.totalNotificacionesEnviadas ?? 0
    const retrasados = res?.pagosRetrasadosNotificados ?? res?.data?.pagosRetrasadosNotificados ?? 0
    const porVencer = res?.pagosPorVencerNotificados ?? res?.data?.pagosPorVencerNotificados ?? 0
    showToast(`Se enviaron ${count} avisos de pago por correo (${retrasados} retrasados, ${porVencer} próximos a vencer).`, 'success')
  } catch (err) {
    showToast(err.message || 'Error al enviar notificaciones de pago por correo', 'error')
  } finally {
    isNotifyingPayments.value = false
  }
}

// Student Modal Handlers
function openCreateStudentModal() {
  studentModalMode.value = 'create'
  editingStudentId.value = null
  editingStudentData.value = {
    nombre: '',
    apellidoPaterno: '',
    apellidoMaterno: '',
    fechaNacimiento: '',
    telefono: '',
    direccion: '',
    correo: '',
    matricula: '',
    fotoUrl: ''
  }
  capturedPhotoUrl.value = ''
  showStudentModal.value = true
}

function handleEditStudent(alumno) {
  studentModalMode.value = 'edit'
  editingStudentId.value = alumno.id
  editingStudentData.value = { ...alumno }
  capturedPhotoUrl.value = alumno.fotoUrl || ''
  showStudentModal.value = true
}

async function handleSaveStudent(formData) {
  isSaving.value = true
  errorMessage.value = ''
  successMessage.value = ''
  try {
    if (studentModalMode.value === 'create') {
      const res = await createStudent(formData)
      successMessage.value = res?.qrCredential
        ? `Alumno registrado exitosamente. Matrícula: ${formData.matricula} · Credencial QR generada.`
        : `Alumno "${formData.nombre} ${formData.apellidoPaterno}" registrado correctamente.`
      const createdAlumno = res?.data?.alumno || res?.alumno || res?.data || res
      const qrCode = res?.data?.qrCredential || res?.qrCredential || createdAlumno?.qrCredential || createdAlumno?.matricula
      credentialInfo.value = {
        ...createdAlumno,
        nombreCompleto: `${createdAlumno.nombre || formData.nombre} ${createdAlumno.apellidoPaterno || formData.apellidoPaterno} ${createdAlumno.apellidoMaterno || formData.apellidoMaterno || ''}`.trim(),
        qrCredential: qrCode,
        vigencia: `Ciclo ${new Date().getFullYear()}-${new Date().getMonth() < 6 ? 'A' : 'B'}`
      }
      showCredentialModal.value = true
    } else {
      await updateStudent(editingStudentId.value, formData)
      successMessage.value = `Alumno "${formData.nombre} ${formData.apellidoPaterno}" actualizado correctamente.`
    }
    showStudentModal.value = false
    await loadAllData(true, { silent: true })
    await loadUnprovisionedSummary()
  } catch (err) {
    errorMessage.value = err.message || 'Error al guardar el alumno en el servidor.'
  } finally {
    isSaving.value = false
  }
}

async function handleDeactivateStudent(id) {
  const confirmed = await confirmAction({
    title: 'Dar de Baja a Alumno',
    message: 'El alumno pasará a estado INACTIVO y seguirá visible en el listado para poder reactivarlo después. ¿Deseas continuar?',
    confirmText: 'Dar de baja',
    cancelText: 'Cancelar',
    variant: 'warning'
  })
  if (!confirmed) return
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await deactivateStudent(id)
    successMessage.value = 'Alumno dado de baja (INACTIVO). Puedes activarlo nuevamente en cualquier momento.'
    await loadAllData(true, { silent: true })
    await loadUnprovisionedSummary()
  } catch (err) {
    errorMessage.value = err.message || 'Error al dar de baja al alumno.'
  }
}

async function handleActivateStudent(id) {
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await activateStudent(id)
    successMessage.value = 'Alumno activado exitosamente.'
    await loadAllData(true, { silent: true })
    await loadUnprovisionedSummary()
  } catch (err) {
    errorMessage.value = err.message || 'Error al activar al alumno.'
  }
}

async function handleDeleteStudent(alumno) {
  const fullName = `${alumno.nombre || ''} ${alumno.apellidoPaterno || ''} ${alumno.apellidoMaterno || ''}`.trim()
  const mat = alumno.matricula || `ID #${alumno.id}`
  const confirmed = await confirmAction({
    title: 'Eliminación Permanente de Alumno',
    message: `¿Estás seguro de eliminar definitivamente al alumno "${fullName}" (${mat})?\n\nEsta acción es irreversible y borrará el expediente y su cuenta de usuario vinculada (si existe). Si el alumno tiene inscripciones activas o pagos registrados, no podrá eliminarse.`,
    confirmText: 'Eliminar permanentemente',
    cancelText: 'Cancelar',
    variant: 'danger'
  })
  if (!confirmed) return
  errorMessage.value = ''
  successMessage.value = ''
  try {
    await deleteStudent(alumno.id)
    successMessage.value = `Alumno "${fullName}" eliminado permanentemente.`
    await loadAllData(true, { silent: true })
    await loadUnprovisionedSummary()
  } catch (err) {
    errorMessage.value = err.message || 'No se pudo eliminar al alumno.'
  }
}

function handleExportStudents() {
  const rows = filteredStudents.value.map(a => ({
    ID: a.id,
    Matrícula: a.matricula,
    Nombre: a.nombre,
    'Apellido Paterno': a.apellidoPaterno,
    'Apellido Materno': a.apellidoMaterno,
    CURP: a.curp || '',
    Teléfono: a.telefono,
    Correo: a.correo,
    Estado: a.estado,
    'Fecha Nacimiento': a.fechaNacimiento
  }))
  exportToCsv(rows, 'alumnos')
}

async function handleStudentsImported(summary) {
  await Promise.all([loadAllData(true, { silent: true }), loadUnprovisionedSummary()])
  const imported = summary?.importados || 0
  const failed = summary?.erroresCount || 0
  if (imported > 0) {
    const msg = `Se importaron ${imported} alumno(s) correctamente${failed > 0 ? ` (${failed} fila(s) con observaciones)` : ''}.`
    successMessage.value = msg
    showToast(msg)
  }
}

async function handleViewCredential(alumno) {
  errorMessage.value = ''
  try {
    const res = await generateStudentCredential(alumno.id)
    const freshAlumno = res?.alumno || res?.data?.alumno || null
    credentialInfo.value = {
      ...alumno,
      ...(freshAlumno || {}),
      qrCredential: res?.data?.qrCredential || res?.qrCredential || res?.qrCredentialHash || alumno.matricula,
      estado: freshAlumno?.estado || alumno.estado || 'ACTIVO'
    }
    showCredentialModal.value = true
  } catch (err) {
    const msg = err.message || 'Error al generar la credencial QR del alumno.'
    errorMessage.value = msg
    showToast(msg, 'error')
  }
}

function handleOpenUserModal(alumno) {
  const fullAlumno = (data.alumnos || []).find(a => Number(a.id) === Number(alumno?.id)) || alumno
  const merged = { ...fullAlumno, ...alumno }
  currentStudent.value = merged
  userStudentId.value = merged.id
  userStudentDefaultUsername.value = formatStudentUsername(merged)
  userStudentName.value = `${merged.nombre || ''} ${merged.apellidoPaterno || ''} ${merged.apellidoMaterno || ''}`.trim()
  userStudentPhoto.value = merged.fotoUrl || ''
  userErrorMessage.value = ''
  showUserModal.value = true
}

function mergeCreatedUserIntoState(createdUser, student) {
  const userObj = createdUser?.data || createdUser
  const personaId = userObj?.personaId ?? student?.personaId ?? null
  const username = userObj?.nombreUsuario || userStudentDefaultUsername.value
  const normalizedUser = {
    ...(userObj && typeof userObj === 'object' ? userObj : {}),
    personaId,
    nombreUsuario: username,
    rol: userObj?.rol || 'ALUMNO',
    estado: userObj?.estado || 'ACTIVO'
  }
  const existingList = Array.isArray(data.usuarios) ? [...data.usuarios] : []
  const idx = existingList.findIndex(u =>
    (normalizedUser.id != null && Number(u.id) === Number(normalizedUser.id)) ||
    (personaId != null && Number(u.personaId ?? u.persona?.id) === Number(personaId))
  )
  if (idx >= 0) {
    existingList[idx] = { ...existingList[idx], ...normalizedUser }
  } else {
    existingList.push(normalizedUser)
  }
  data.usuarios = existingList

  if (student?.id != null) {
    unprovisionedStudents.value = unprovisionedStudents.value.filter(s => Number(s.id) !== Number(student.id))
    unprovisionedStudentsCount.value = unprovisionedStudents.value.length
  }
  return username
}

async function handleConfirmStudentUser(payload) {
  isSaving.value = true
  userErrorMessage.value = ''
  try {
    const request = typeof payload === 'object' ? payload : { password: payload }
    const createdUser = await generateStudentUser(userStudentId.value, request)
    const originalPhoto = currentStudent.value?.fotoUrl || ''
    if (request.fotoUrl && request.fotoUrl !== originalPhoto && currentStudent.value) {
      await updateStudent(userStudentId.value, {
        ...currentStudent.value,
        fotoUrl: request.fotoUrl
      })
    }
    const createdUsername = mergeCreatedUserIntoState(createdUser, currentStudent.value)
    const msg = createdUsername
      ? `Cuenta de usuario @${createdUsername} creada exitosamente para ${userStudentName.value || 'el alumno'}.`
      : 'Acceso y usuario creados exitosamente para el alumno.'
    successMessage.value = msg
    showToast(msg, 'success')
    showUserModal.value = false
    await loadAllData(true, { silent: true })
    await loadUnprovisionedSummary()
    notificationBellRef.value?.refresh?.({ silent: true })
  } catch (err) {
    const msg = err.message || 'Error al generar acceso de alumno'
    userErrorMessage.value = msg
    showToast(msg, 'error')
  } finally {
    isSaving.value = false
  }
}

function onStudentPhotoSaved(eventData) {
  const normalizedUrl = extractMediaUrl(eventData)
  if (!normalizedUrl) return
  capturedPhotoUrl.value = normalizedUrl
  if (showUserModal.value) {
    userStudentPhoto.value = normalizedUrl
  } else {
    editingStudentData.value = { ...(editingStudentData.value || {}), fotoUrl: normalizedUrl }
  }
  showCameraModal.value = false
  showToast('Fotografía capturada y asignada al alumno con éxito.', 'success')
}

function onStudentPhotoUploaded(uploadedUrl) {
  const normalizedUrl = extractMediaUrl(uploadedUrl)
  if (!normalizedUrl) return
  capturedPhotoUrl.value = normalizedUrl
  if (showUserModal.value) {
    userStudentPhoto.value = normalizedUrl
  } else {
    editingStudentData.value = { ...(editingStudentData.value || {}), fotoUrl: normalizedUrl }
  }
  showToast('Fotografía subida y asignada al alumno con éxito.', 'success')
}

function getInitials(name, surname) {
  return `${(name || 'A')[0]}${(surname || 'L')[0]}`.toUpperCase()
}
</script>

<template>
  <DashboardLayout
    role="SUPERVISOR"
    :username="supervisorName"
    :foto-url="resolveMediaUrl(currentUser.persona?.fotoUrl || currentUser.fotoUrl || '')"
    :items="navItems"
    :active="activeView"
    @navigate="activeView = $event"
  >
    <template #topbar-actions>
      <NotificationBell
        ref="notificationBellRef"
        role="SUPERVISOR"
        @navigate="handleNotificationNavigate"
      />
    </template>
    <!-- Global Toast feedback from useAdminData() (used by embedded AdminTalleresView, AdminPagosView, etc.) -->
    <Teleport to="body">
      <transition name="toast-slide">
        <div
          v-if="toast.show"
          class="toast-alert"
          :class="toast.type"
        >
          <CheckCircle2
            v-if="toast.type === 'success'"
            :size="20"
            class="toast-icon-svg"
          />
          <AlertCircle
            v-else
            :size="20"
            class="toast-icon-svg"
          />
          <span class="toast-message-text">{{ toast.message }}</span>
          <button
            type="button"
            class="toast-close"
            title="Cerrar notificación"
            @click="toast.show = false"
          >
            <X :size="16" />
          </button>
        </div>
      </transition>
    </Teleport>

    <!-- ALERTS FEEDBACK -->
    <Transition name="fade">
      <div v-if="errorMessage" class="alert-banner error" role="alert">
        <AlertCircle :size="18" class="alert-icon" />
        <div class="alert-content">
          <strong>Atención:</strong>
          <span>{{ errorMessage }}</span>
        </div>
        <button type="button" class="alert-close" @click="errorMessage = ''">
          <X :size="16" />
        </button>
      </div>
    </Transition>

    <Transition name="fade">
      <div v-if="successMessage" class="alert-banner success" role="alert">
        <CheckCircle2 :size="18" class="alert-icon" />
        <div class="alert-content">
          <strong>Operación Exitosa:</strong>
          <span>{{ successMessage }}</span>
        </div>
        <button type="button" class="alert-close" @click="successMessage = ''">
          <X :size="16" />
        </button>
      </div>
    </Transition>

    <!-- LOADING STATE -->
    <div v-if="isLoading" class="loading-state">
      <div class="spinner"></div>
      <p>Cargando información del sistema...</p>
    </div>

    <!-- MAIN VIEWS -->
    <main v-else class="supervisor-main">
      <!-- ============================================== -->
      <!-- VIEW 1: RESUMEN / DASHBOARD                    -->
      <!-- ============================================== -->
      <section v-if="activeView === 'resumen'" class="view-content dashboard-content">
        <!-- 1. HEADER EJECUTIVO (ESTILO SUPER ADMIN) -->
        <div class="page-title">
          <div class="title-with-icon">
            <div class="title-icon">
              <LayoutDashboard :size="24" :stroke-width="2" />
            </div>
            <div>
              <div class="title-with-pill">
                <h1>Resumen de Supervisión</h1>
                <span class="role-pill">
                  Supervisor Operativo
                </span>
              </div>
              <p>Información en tiempo real y control operativo del Sistema de Gestión Escolar y Cultural.</p>
            </div>
          </div>

          <div class="header-right-actions">
            <span class="date">
              {{ todayInfo.fullDate }}
            </span>
            <button
              type="button"
              class="header-qr-btn"
              @click="router.push('/asistencia/escaner-qr-respaldo')"
              title="Tomar Asistencia con Escáner QR (USB + Cámara)"
            >
              <QrIcon :size="16" />
              <span>Escanear Asistencia</span>
            </button>
            <button
              type="button"
              class="header-primary-btn"
              @click="openCreateStudentModal(); activeView = 'alumnos'"
            >
              <Plus :size="16" />
              <span>Registrar Alumno</span>
            </button>
            <button
              type="button"
              class="header-secondary-btn"
              @click="activeView = 'inscripciones'"
            >
              <ClipboardList :size="16" />
              <span>Inscripción</span>
            </button>
          </div>
        </div>

        <!-- 2. KPI STATS CARDS (STATCARD IDENTICO A SUPER ADMIN) -->
        <!-- 2. BARRA HORIZONTAL DE PESTAÑAS (ACCESO RÁPIDO Y VISTA PREVIA) -->
        <DashboardModuleTabs
          v-model="dashboardTab"
          :tabs="supervisorDashboardTabs"
          aria-label="Módulos del Panel de Supervisor"
        />

        <!-- TAB 1: RESUMEN (KPIs + CENTRO DE OPERACIÓN Y AVISOS COMPACTO) -->
        <div v-if="dashboardTab === 'resumen'" class="tab-panel-stack" role="tabpanel">
          <div class="stats-grid compact-stats-grid">
            <StatCard
              v-for="stat in stats"
              :key="stat.title"
              v-bind="stat"
            />
          </div>

          <div class="supervisor-summary-grid">
            <!-- PANEL IZQUIERDO: CENTRO DE OPERACIÓN Y AVISOS -->
            <div class="panel supervisor-ops-panel">
              <div class="panel-header">
                <div>
                  <h3>Centro de Operación y Avisos</h3>
                  <p>Notificaciones automatizadas y pendientes prioritarios</p>
                </div>
                <span class="chart-tag"><Sparkles :size="13" /> Operativo</span>
              </div>

              <div class="supervision-alerts-stack" style="margin-bottom: 0;">
                <!-- Aviso de Cobros Automáticos -->
                <div class="supervision-compact-card notif-card">
                  <div class="compact-card-top">
                    <div class="compact-icon-wrap amber">
                      <Mail :size="18" />
                    </div>
                    <div class="compact-card-title">
                      <h4>Avisos y Recordatorios de Cobros</h4>
                      <p>Envío por correo a alumnos con mensualidades o inscripciones pendientes.</p>
                    </div>
                  </div>
                  <div class="compact-card-actions">
                    <button
                      type="button"
                      class="btn-supervisor-action amber"
                      :disabled="isNotifyingPayments"
                      @click="handleSendPaymentNotifs"
                    >
                      <Loader2 v-if="isNotifyingPayments" :size="15" class="spin" />
                      <Mail v-else :size="15" />
                      <span>{{ isNotifyingPayments ? 'Enviando avisos...' : 'Notificar Todo Automático' }}</span>
                    </button>
                    <button
                      type="button"
                      class="btn-supervisor-outline"
                      @click="activeView = 'pagos'"
                    >
                      <CreditCard :size="15" />
                      <span>Ver Cobros</span>
                    </button>
                  </div>
                </div>

                <!-- Alumnos sin Usuario -->
                <div class="supervision-compact-card unprovisioned-card">
                  <div class="compact-card-top">
                    <div class="compact-icon-wrap indigo">
                      <UserX :size="18" />
                    </div>
                    <div class="compact-card-title">
                      <div class="title-with-badge">
                        <h4>Alumnos sin Cuenta de Usuario</h4>
                        <span
                          class="status-count-badge"
                          :class="unprovisionedStudentsCount > 0 ? 'badge-warning' : 'badge-success'"
                        >
                          {{ unprovisionedStudentsCount }} pendientes
                        </span>
                      </div>
                      <p v-if="unprovisionedStudentsCount > 0">
                        Existen <strong>{{ unprovisionedStudentsCount }}</strong> alumnos dados de alta sin usuario. Puedes crearles su cuenta en un clic.
                      </p>
                      <p v-else>
                        Todos los alumnos cuentan con un usuario asignado para ingresar.
                      </p>
                    </div>
                  </div>
                  <div class="compact-card-actions">
                    <button
                      type="button"
                      class="btn-supervisor-action indigo"
                      @click="dashboardTab = 'usuarios-alumnos'"
                    >
                      <Users :size="15" />
                      <span>Revisar Alumnos sin Cuenta</span>
                    </button>
                  </div>
                </div>
              </div>
            </div>

            <!-- PANEL DERECHO: PULSO RÁPIDO DEL DÍA -->
            <div class="supervisor-pulse-stack">
              <div class="panel pulse-card">
                <div class="pulse-card-head">
                  <div class="pulse-title-group">
                    <div class="agenda-icon-wrap compact-icon">
                      <CalendarDays :size="18" />
                    </div>
                    <div>
                      <h3>Clases de Hoy · {{ todayInfo.dayName }}</h3>
                      <p>{{ todaySchedules.length ? `${todaySchedules.length} sesiones programadas` : 'Sin sesiones para hoy' }}</p>
                    </div>
                  </div>
                  <button type="button" class="pulse-link-btn" @click="dashboardTab = 'horarios'">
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
                <p v-else class="pulse-empty-note">Sin clases programadas para hoy ({{ todayInfo.dayName }}).</p>
              </div>

              <div class="panel pulse-card">
                <div class="pulse-card-head">
                  <div class="pulse-title-group">
                    <div class="agenda-icon-wrap compact-icon">
                      <CreditCard :size="18" />
                    </div>
                    <div>
                      <h3>Movimientos Recientes</h3>
                      <p>{{ pendingPaymentsCount }} pendientes o vencidos</p>
                    </div>
                  </div>
                  <button type="button" class="pulse-link-btn" @click="dashboardTab = 'pagos'">
                    Ver pagos <ArrowRight :size="14" />
                  </button>
                </div>

                <div v-if="recentPayments.length" class="pulse-mini-list">
                  <div v-for="pago in recentPayments.slice(0, 3)" :key="pago.id" class="pulse-mini-row">
                    <strong class="pulse-main-text">{{ pago.alumno }}</strong>
                    <span class="pulse-sub-text">${{ pago.monto }}</span>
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
                <p v-else class="pulse-empty-note">No se han registrado pagos en el sistema aún.</p>
              </div>
            </div>
          </div>
        </div>

        <!-- TAB 2: GESTIÓN DE ALUMNOS -->
        <DashboardPreviewPanel
          v-else-if="dashboardTab === 'alumnos'"
          title="Gestión de Alumnos"
          subtitle="Últimos estudiantes dados de alta en el padrón"
          :icon="GraduationCap"
          secondary-action-label="Nuevo Alumno"
          :secondary-action-icon="Plus"
          :highlights="[
            { label: 'Total alumnos', value: (data.alumnos || []).length, tone: 'accent' },
            { label: 'Activos', value: (data.alumnos || []).filter(a => a.estado === 'ACTIVO' || !a.estado).length, tone: 'success' },
            { label: 'Con credencial QR', value: studentsWithQrCount, tone: 'neutral' }
          ]"
          @secondary-action="openCreateStudentModal()"
          @open-module="activeView = 'alumnos'"
        >
          <div v-if="recentStudents.length" class="table-responsive">
            <table class="preview-compact-table">
              <thead>
                <tr>
                  <th>Alumno</th>
                  <th>Matrícula</th>
                  <th>Contacto</th>
                  <th>Estado</th>
                  <th style="text-align: right;">Credencial</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="student in recentStudents" :key="student.id">
                  <td>
                    <div class="user-cell-mini">
                      <div class="avatar-mini">
                        <img v-if="resolveMediaUrl(student.fotoUrl)" :src="resolveMediaUrl(student.fotoUrl)" alt="Foto" class="avatar-img-table" />
                        <span v-else>{{ getInitials(student.nombre, student.apellidoPaterno) }}</span>
                      </div>
                      <strong>{{ student.nombre }} {{ student.apellidoPaterno }}</strong>
                    </div>
                  </td>
                  <td><span class="preview-tag">{{ student.matricula }}</span></td>
                  <td>{{ student.telefono || student.correo || 'Sin contacto' }}</td>
                  <td>
                    <span class="status" :class="student.estado === 'INACTIVO' ? 'overdue' : 'paid'">
                      {{ student.estado || 'ACTIVO' }}
                    </span>
                  </td>
                  <td style="text-align: right;">
                    <button
                      type="button"
                      class="preview-inline-btn"
                      title="Ver credencial digital con código QR"
                      @click="handleViewCredential(student)"
                    >
                      <QrIcon :size="14" />
                      <span>Ver QR</span>
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-else class="empty-state-mini">
            <p>No hay alumnos registrados en el sistema todavía.</p>
          </div>
        </DashboardPreviewPanel>

        <!-- TAB 3: USUARIOS DE ALUMNOS -->
        <DashboardPreviewPanel
          v-else-if="dashboardTab === 'usuarios-alumnos'"
          title="Usuarios de Alumnos"
          subtitle="Control de cuentas de acceso al portal estudiantil"
          :icon="Users"
          :highlights="[
            { label: 'Con cuenta activa', value: Math.max(0, (data.alumnos || []).length - unprovisionedStudentsCount), tone: 'success' },
            { label: 'Sin cuenta', value: unprovisionedStudentsCount, tone: unprovisionedStudentsCount > 0 ? 'warning' : 'success' },
            { label: 'Total padrón', value: (data.alumnos || []).length, tone: 'accent' }
          ]"
          @open-module="activeView = 'usuarios-alumnos'"
        >
          <div v-if="unprovisionedStudents.length" class="table-responsive">
            <table class="preview-compact-table">
              <thead>
                <tr>
                  <th>Alumno sin cuenta</th>
                  <th>Matrícula</th>
                  <th>Contacto</th>
                  <th style="text-align: right;">Acción rápida</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="st in unprovisionedStudents.slice(0, 5)" :key="st.id">
                  <td><strong>{{ st.nombre }} {{ st.apellidoPaterno || '' }}</strong></td>
                  <td><span class="preview-tag">{{ st.matricula || 'Sin matrícula' }}</span></td>
                  <td>{{ st.correo || st.telefono || 'Sin contacto' }}</td>
                  <td style="text-align: right;">
                    <button
                      type="button"
                      class="preview-inline-btn"
                      @click="handleOpenUserModal(st)"
                    >
                      <Plus :size="14" />
                      <span>Crear usuario</span>
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-else class="empty-state-mini">
            <p>Todos los alumnos dados de alta cuentan con usuario de acceso.</p>
          </div>
        </DashboardPreviewPanel>

        <!-- TAB 4: CURSOS Y TALLERES -->
        <DashboardPreviewPanel
          v-else-if="dashboardTab === 'talleres'"
          title="Cursos y Talleres"
          subtitle="Catálogo cultural vigente y distribución de grupos"
          :icon="BookOpen"
          :highlights="[
            { label: 'Talleres', value: (data.cursos || []).length, tone: 'accent' },
            { label: 'Grupos', value: (data.grupos || []).length, tone: 'neutral' },
            { label: 'Categorías', value: (data.categorias || []).length, tone: 'neutral' }
          ]"
          @open-module="activeView = 'talleres'"
        >
          <div v-if="supervisorWorkshopsPreview.length" class="table-responsive">
            <table class="preview-compact-table">
              <thead>
                <tr>
                  <th>Curso / Taller</th>
                  <th>Grupos</th>
                  <th>Alumnos inscritos</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="curso in supervisorWorkshopsPreview" :key="curso.id">
                  <td><strong>{{ curso.nombre }}</strong></td>
                  <td>{{ curso.gruposCount }}</td>
                  <td><span class="preview-tag">{{ curso.inscritos }} inscritos</span></td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-else class="empty-state-mini">
            <p>No hay cursos o talleres registrados todavía.</p>
          </div>
        </DashboardPreviewPanel>

        <!-- TAB 5: HORARIOS Y CLASES -->
        <DashboardPreviewPanel
          v-else-if="dashboardTab === 'horarios'"
          :title="`Horarios y Clases de Hoy (${todayInfo.dayName})`"
          :subtitle="todayInfo.fullDate"
          :icon="CalendarDays"
          :highlights="[
            { label: 'Clases hoy', value: todaySchedules.length, tone: 'accent' },
            { label: 'En curso', value: todaySchedules.filter(s => s.status === 'active').length, tone: 'success' },
            { label: 'Próximas', value: todaySchedules.filter(s => s.status === 'upcoming').length, tone: 'warning' },
            { label: 'Sesiones semanales', value: (data.horarios || []).length, tone: 'neutral' }
          ]"
          @open-module="activeView = 'horarios'"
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
            <p>No hay talleres con clases programadas para el día de hoy ({{ todayInfo.dayName }}).</p>
          </div>
        </DashboardPreviewPanel>

        <!-- TAB 6: ASIGNAR A CURSOS -->
        <DashboardPreviewPanel
          v-else-if="dashboardTab === 'inscripciones'"
          title="Asignar a Cursos e Inscripciones"
          subtitle="Últimas asignaciones de alumnos a grupos de talleres"
          :icon="ClipboardList"
          :highlights="[
            { label: 'Inscripciones activas', value: activeEnrollmentsCount, tone: 'accent' },
            { label: 'Total histórico', value: (data.inscripciones || []).length, tone: 'neutral' },
            { label: 'Grupos activos', value: (data.grupos || []).length, tone: 'neutral' }
          ]"
          @open-module="activeView = 'inscripciones'"
        >
          <div v-if="recentEnrollmentsPreview.length" class="table-responsive">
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
                <tr v-for="ins in recentEnrollmentsPreview" :key="ins.id">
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
            <p>No hay asignaciones a cursos registradas todavía.</p>
          </div>
        </DashboardPreviewPanel>

        <!-- TAB 7: CONTROL DE PAGOS -->
        <DashboardPreviewPanel
          v-else-if="dashboardTab === 'pagos'"
          title="Control de Pagos"
          subtitle="Últimos movimientos registrados y avisos automáticos"
          :icon="CreditCard"
          :secondary-action-label="isNotifyingPayments ? 'Enviando avisos...' : 'Notificar Todo Automático'"
          :secondary-action-icon="Mail"
          :secondary-disabled="isNotifyingPayments"
          :highlights="[
            { label: 'Pagados', value: (data.pagos || []).filter(p => p.estado === 'PAGADO').length, tone: 'success' },
            { label: 'Pendientes / Vencidos', value: pendingPaymentsCount, tone: pendingPaymentsCount > 0 ? 'danger' : 'success' },
            { label: 'Total movimientos', value: (data.pagos || []).length, tone: 'accent' }
          ]"
          @secondary-action="handleSendPaymentNotifs"
          @open-module="activeView = 'pagos'"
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
                        <img v-if="resolveMediaUrl(pago.fotoUrl)" :src="resolveMediaUrl(pago.fotoUrl)" alt="Foto" class="avatar-img-table" />
                        <span v-else>{{ pago.alumno ? pago.alumno.charAt(0).toUpperCase() : 'A' }}</span>
                      </div>
                      <strong>{{ pago.alumno }}</strong>
                    </div>
                  </td>
                  <td>{{ pago.taller }}</td>
                  <td>{{ pago.fecha }}</td>
                  <td><strong>${{ pago.monto }}</strong></td>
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

        <!-- TAB 8: CREDENCIALES QR -->
        <DashboardPreviewPanel
          v-else-if="dashboardTab === 'credenciales'"
          title="Credenciales QR"
          subtitle="Identificación estudiantil e impresión individual o por lote"
          :icon="QrIcon"
          :highlights="[
            { label: 'Con credencial QR', value: studentsWithQrCount, tone: 'success' },
            { label: 'Pendientes', value: Math.max(0, (data.alumnos || []).length - studentsWithQrCount), tone: 'warning' },
            { label: 'Cobertura', value: `${qrCoveragePct}%`, tone: 'accent' }
          ]"
          @open-module="activeView = 'credenciales'"
        >
          <div v-if="recentStudents.length" class="table-responsive">
            <table class="preview-compact-table">
              <thead>
                <tr>
                  <th>Alumno</th>
                  <th>Matrícula</th>
                  <th>Estado QR</th>
                  <th style="text-align: right;">Vista rápida</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="student in recentStudents" :key="student.id">
                  <td><strong>{{ student.nombre }} {{ student.apellidoPaterno }}</strong></td>
                  <td><span class="preview-tag">{{ student.matricula }}</span></td>
                  <td>
                    <span class="status" :class="(student.qrCredential || student.qrCredentialHash || student.matricula) ? 'paid' : 'pending'">
                      {{ (student.qrCredential || student.qrCredentialHash || student.matricula) ? 'QR LISTO' : 'PENDIENTE' }}
                    </span>
                  </td>
                  <td style="text-align: right;">
                    <button
                      type="button"
                      class="preview-inline-btn"
                      @click="handleViewCredential(student)"
                    >
                      <QrIcon :size="14" />
                      <span>Ver credencial</span>
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-else class="empty-state-mini">
            <p>No hay alumnos registrados para emitir credenciales QR.</p>
          </div>
        </DashboardPreviewPanel>

        <!-- TAB 9: EMISIÓN DE DIPLOMAS -->
        <DashboardPreviewPanel
          v-else-if="dashboardTab === 'diplomas'"
          title="Emisión de Diplomas"
          subtitle="Alumnos inscritos listos para constancias y reconocimientos"
          :icon="Award"
          :highlights="[
            { label: 'Elegibles activos', value: activeEnrollmentsCount, tone: 'accent' },
            { label: 'Talleres disponibles', value: (data.cursos || []).length, tone: 'neutral' },
            { label: 'Alumnos registrados', value: (data.alumnos || []).length, tone: 'neutral' }
          ]"
          @open-module="activeView = 'diplomas'"
        >
          <div v-if="diplomaCandidatesPreview.length" class="table-responsive">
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
                <tr v-for="item in diplomaCandidatesPreview" :key="item.id">
                  <td><strong>{{ item.alumno }}</strong></td>
                  <td><span class="preview-tag">{{ item.matricula }}</span></td>
                  <td>{{ item.taller }}</td>
                  <td>{{ item.grupo }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-else class="empty-state-mini">
            <p>No hay inscripciones activas para generar diplomas todavía.</p>
          </div>
        </DashboardPreviewPanel>
      </section>

      <!-- ============================================== -->
      <!-- VIEW 2: GESTIÓN DE ALUMNOS                     -->
      <!-- ============================================== -->
      <section v-else-if="activeView === 'alumnos'" class="view-content">
        <!-- Header Row -->
        <div class="page-title">
          <div class="title-with-icon">
            <div class="title-icon">
              <GraduationCap :size="24" :stroke-width="2" />
            </div>
            <div>
              <h1>Padrón de Alumnos</h1>
              <p>Registro, edición y control del padrón estudiantil</p>
            </div>
          </div>

          <div class="header-actions">
            <button
              class="export-button"
              @click="handleExportStudents"
            >
              <Download :size="18" />
              Exportar CSV
            </button>
            <button
              class="secondary-button import-excel-btn"
              @click="showImportModal = true"
            >
              <FileSpreadsheet :size="18" />
              Importar Excel / CSV
            </button>
            <button
              class="primary-button"
              @click="openCreateStudentModal"
            >
              <Plus :size="18" />
              Nuevo Alumno
            </button>
          </div>
        </div>

        <div class="module-content-wrapper">
          <div class="filter-actions-bar">
            <div class="filter-left-group">
              <div class="search-input-wrapper">
                <Search class="search-icon" :size="16" />
                <input
                  v-model="studentSearch"
                  type="text"
                  placeholder="Buscar por nombre, matrícula o correo..."
                  class="search-input"
                />
              </div>

              <div class="filter-pill-select">
                <Filter :size="15" />
                <select v-model="studentFilter">
                  <option value="ALL">Todos los Estados</option>
                  <option value="ACTIVE">Activos</option>
                  <option value="INACTIVE">Inactivos</option>
                </select>
              </div>

              <div class="filter-pill-select">
                <ArrowUpDown :size="15" />
                <select v-model="studentSortBy">
                  <option value="RECIENTES">Más recientes</option>
                  <option value="ANTIGUOS">Más antiguos</option>
                  <option value="NOMBRE_ASC">Nombre (A - Z)</option>
                  <option value="NOMBRE_DESC">Nombre (Z - A)</option>
                </select>
              </div>
            </div>
          </div>

          <AlumnoTable
            :alumnos="filteredStudents"
            :usuarios="data.usuarios || []"
            @edit="handleEditStudent"
            @deactivate="handleDeactivateStudent"
            @activate="handleActivateStudent"
            @delete="handleDeleteStudent"
            @view-credential="handleViewCredential"
            @create-user="handleOpenUserModal"
          />
        </div>
      </section>

      <!-- ============================================== -->
      <!-- VIEW 3: ASIGNAR A CURSOS / INSCRIPCIONES       -->
      <!-- ============================================== -->
      <section v-else-if="activeView === 'inscripciones'" class="view-content">
        <AdminInscripcionesView />
      </section>

      <!-- ============================================== -->
      <!-- VIEW 4: CURSOS Y TALLERES (Super Admin Feature) -->
      <!-- ============================================== -->
      <section v-else-if="activeView === 'talleres'" class="view-content">
        <AdminTalleresView />
      </section>

      <!-- ============================================== -->
      <!-- VIEW 5: HORARIOS Y CLASES (Super Admin Feature) -->
      <!-- ============================================== -->
      <section v-else-if="activeView === 'horarios'" class="view-content">
        <AdminHorariosView />
      </section>

      <!-- ============================================== -->
      <!-- VIEW 6: CONTROL DE COBROS Y PAGOS (Restricted)  -->
      <!-- ============================================== -->
      <section v-else-if="activeView === 'pagos'" class="view-content">
        <AdminPagosView :allow-modifications="false" />
      </section>

      <!-- ============================================== -->
      <!-- VIEW 7: USUARIOS DE ALUMNOS (Only Students)    -->
      <!-- ============================================== -->
      <section v-else-if="activeView === 'usuarios-alumnos'" class="view-content">
        <AdminUsuariosView
          :only-alumnos="true"
          @users-updated="loadUnprovisionedSummary"
        />
      </section>

      <!-- ============================================== -->
      <!-- VIEW 8: APARTADO EXCLUSIVO DE CREDENCIALES     -->
      <!-- ============================================== -->
      <section v-else-if="activeView === 'credenciales'" class="view-content">
        <SupervisorCredentialsTab :alumnos="data.alumnos || []" :can-manage-design="false" />
      </section>

      <!-- ============================================== -->
      <!-- VIEW 9: APARTADO EXCLUSIVO DE DIPLOMAS         -->
      <!-- ============================================== -->
      <section v-else-if="activeView === 'diplomas'" class="view-content">
        <SupervisorDiplomasTab
          :alumnos="data.alumnos || []"
          :cursos="data.cursos || []"
          :inscripciones="data.inscripciones || []"
          :grupos="data.grupos || []"
          :can-manage-design="false"
        />
      </section>

      <!-- ============================================== -->
      <!-- VIEW 10: CONFIGURACIÓN GENERAL                 -->
      <!-- ============================================== -->
      <section v-else-if="activeView === 'configuracion'" class="view-content">
        <AdminConfiguracionView />
      </section>
    </main>

    <!-- ============================================== -->
    <!-- OVERLAY MODALS                                 -->
    <!-- ============================================== -->

    <!-- Modal 1: Formulario Crear / Editar Alumno (Overlay) -->
    <AlumnoFormModal
      :show="showStudentModal"
      :editing-id="editingStudentId"
      :mode="studentModalMode"
      :initial-data="editingStudentData"
      :alumnos="data.alumnos || []"
      :is-saving="isSaving"
      :photo-url="capturedPhotoUrl"
      @close="showStudentModal = false"
      @save="handleSaveStudent"
      @open-camera="showCameraModal = true"
      @photo-uploaded="onStudentPhotoUploaded"
      @clear-photo="capturedPhotoUrl = ''; editingStudentData.fotoUrl = ''"
    />

    <!-- Modal 2: Credencial QR Oficial -->
    <StudentCredentialModal
      :show="showCredentialModal"
      :credential-info="credentialInfo"
      @close="showCredentialModal = false"
    />

    <!-- Modal 3: Crear Acceso de Usuario (usuario y contraseña definibles) -->
    <StudentUserModal
      :show="showUserModal"
      :is-saving="isSaving"
      :error-message="userErrorMessage"
      :default-username="userStudentDefaultUsername"
      :target-name="userStudentName"
      :initial-photo-url="userStudentPhoto"
      @close="showUserModal = false"
      @confirm="handleConfirmStudentUser"
      @open-camera="showCameraModal = true"
      @photo-uploaded="onStudentPhotoUploaded"
    />

    <!-- Modal 4: Cámara Web / Móvil para Foto -->
    <CameraCaptureModal
      v-if="showCameraModal"
      :show="showCameraModal"
      entity-type="alumno"
      title="Tomar Foto del Alumno"
      @close="showCameraModal = false"
      @photo-saved="onStudentPhotoSaved"
    />

    <!-- Modal 5: Importación Masiva Excel / CSV -->
    <AlumnoImportModal
      :show="showImportModal"
      @close="showImportModal = false"
      @imported="handleStudentsImported"
    />

    <!-- Asistente de IA contextual exclusivo para Supervisión -->
    <AiAssistantDrawer :vista-override="activeView" />
  </DashboardLayout>
</template>

<style src="../../../assets/styles/admin-module.css"></style>
<style src="../../../assets/styles/dashboard.css"></style>
<style src="../../../assets/styles/dashboard-tabs.css"></style>
<style src="../../../assets/styles/supervisor.css"></style>
<style scoped>
/* =====================================================
   SUPERVISOR DASHBOARD ENHANCEMENTS (PARITY WITH SUPER ADMIN)
   ===================================================== */
.title-with-pill {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-right-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.header-primary-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: #4f46e5;
  color: white;
  padding: 8px 14px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  border: none;
  cursor: pointer;
  box-shadow: 0 2px 8px rgba(79, 70, 229, 0.25);
  transition: all 0.2s ease;
}

.header-primary-btn:hover {
  background: #4338ca;
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(79, 70, 229, 0.35);
}

.header-qr-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  background: linear-gradient(135deg, #4f46e5 0%, #3b82f6 100%);
  color: #ffffff;
  border: none;
  padding: 8px 15px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 2px 8px rgba(79, 70, 229, 0.25);
  transition: all 0.2s ease;
}

.header-qr-btn:hover {
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(79, 70, 229, 0.35);
  background: linear-gradient(135deg, #4338ca 0%, #2563eb 100%);
}

.header-secondary-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: white;
  color: #334155;
  border: 1px solid #e2e8f0;
  padding: 8px 14px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
}

.header-secondary-btn:hover {
  background: #f8fafc;
  color: #0f172a;
  border-color: #cbd5e1;
}

.supervision-alerts-stack {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-bottom: 20px;
}

.supervision-compact-card {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  transition: all 0.2s ease;
}

.supervision-compact-card:hover {
  background: #ffffff;
  box-shadow: 0 3px 10px rgba(0, 0, 0, 0.04);
}

.compact-card-top {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.compact-icon-wrap {
  width: 36px;
  height: 36px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.compact-icon-wrap.amber { background: #fef3c7; color: #d97706; }
.compact-icon-wrap.indigo { background: #e0e7ff; color: #4338ca; }

.compact-card-title h4 {
  margin: 0;
  font-size: 14px;
  font-weight: 700;
  color: #1e293b;
}

.compact-card-title p {
  margin: 3px 0 0;
  font-size: 12px;
  color: #64748b;
  line-height: 1.4;
}

.compact-card-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.panel-subheading {
  margin: 8px 0 12px;
  font-size: 11px;
  font-weight: 700;
  color: #64748b;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

.quick-cards-grid-compact {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

@media (max-width: 600px) {
  .quick-cards-grid-compact {
    grid-template-columns: repeat(2, 1fr);
  }
}

.quick-card-compact {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  cursor: pointer;
  font-size: 12px;
  font-weight: 600;
  color: #334155;
  transition: all 0.2s ease;
}

.quick-card-compact:hover {
  background: #ffffff;
  border-color: #cbd5e1;
  transform: translateY(-1px);
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
}

.quick-icon {
  width: 26px;
  height: 26px;
  border-radius: 6px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.quick-icon.blue { background: #eff6ff; color: #2563eb; }
.quick-icon.emerald { background: #ecfdf5; color: #059669; }
.quick-icon.indigo { background: #eef2ff; color: #4f46e5; }
.quick-icon.amber { background: #fffbeb; color: #d97706; }

.matricula-tag-table {
  display: inline-block;
  padding: 2px 6px;
  background: #eff6ff;
  color: #1d4ed8;
  border-radius: 4px;
  font-family: monospace;
  font-size: 11px;
  font-weight: 700;
}

/* =====================================================
   SUPERVISION ALERTS GRID & WIDGETS
   ===================================================== */
.supervision-alerts-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(360px, 1fr));
  gap: 16px;
  margin-bottom: 24px;
}

.supervision-card {
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 18px 20px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.04);
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 14px;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.supervision-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.06);
}

.supervision-card-header {
  display: flex;
  align-items: flex-start;
  gap: 14px;
}

.supervision-icon-wrap {
  width: 44px;
  height: 44px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.supervision-icon-wrap.amber {
  background: #fef3c7;
  color: #d97706;
}

.supervision-icon-wrap.indigo {
  background: #e0e7ff;
  color: #4338ca;
}

.supervision-card-title h4 {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: #1e293b;
}

.supervision-card-title p {
  margin: 3px 0 0;
  font-size: 12.5px;
  color: #64748b;
}

.title-with-badge {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.status-count-badge {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  font-size: 11px;
  font-weight: 700;
  border-radius: 9999px;
  text-transform: uppercase;
  letter-spacing: 0.3px;
}

.status-count-badge.badge-warning {
  background: #fef3c7;
  color: #b45309;
  border: 1px solid #fde68a;
}

.status-count-badge.badge-success {
  background: #dcfce7;
  color: #15803d;
  border: 1px solid #bbf7d0;
}

.supervision-desc {
  margin: 0 0 14px;
  font-size: 13px;
  color: #475569;
  line-height: 1.5;
}

.supervision-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.btn-supervisor-action {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 8px 14px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  border: none;
  cursor: pointer;
  transition: all 0.2s ease;
}

.btn-supervisor-action.amber {
  background: #d97706;
  color: #ffffff;
}

.btn-supervisor-action.amber:hover {
  background: #b45309;
}

.btn-supervisor-action.indigo {
  background: #4338ca;
  color: #ffffff;
}

.btn-supervisor-action.indigo:hover {
  background: #3730a3;
}

.btn-supervisor-outline {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 8px 14px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  background: #f8fafc;
  color: #475569;
  border: 1px solid #cbd5e1;
  cursor: pointer;
  transition: all 0.2s ease;
}

.btn-supervisor-outline:hover {
  background: #f1f5f9;
  color: #1e293b;
}

.quick-card-icon.slate {
  background: #f1f5f9;
  color: #475569;
}

.quick-card-icon.amber {
  background: #fef3c7;
  color: #d97706;
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

/* RECENT STUDENTS LIST & ITEM */
.recent-students-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.recent-student-item {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 10px 14px;
  background: #f8fafc;
  border: 1px solid #f1f5f9;
  border-radius: 10px;
  transition: all 0.2s ease;
}

.recent-student-item:hover {
  background: #f1f5f9;
  border-color: #e2e8f0;
}

.avatar-sm {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: linear-gradient(135deg, #4f46e5 0%, #6366f1 100%);
  color: white;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 700;
  flex-shrink: 0;
  overflow: hidden;
}

.avatar-sm-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 50%;
}

.avatar-xs-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 50%;
}

.student-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.student-info strong {
  font-size: 13px;
  color: #1e293b;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.student-meta-tags {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 2px;
}


.active-text {
  font-size: 11px;
  color: #15803d;
  font-weight: 600;
}

.btn-icon-subtle {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  border: none;
  background: transparent;
  color: #64748b;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: all 0.15s ease;
}

.btn-icon-subtle:hover {
  background: #e2e8f0;
  color: #1e293b;
}

.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 30px;
  color: #94a3b8;
  font-size: 13px;
}

/* FILTERS & SEARCH */
.filter-actions-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 20px;
}

.filter-left-group {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.search-input-wrapper {
  position: relative;
  display: flex;
  align-items: center;
  background: #fbfbfc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 0 12px;
  width: 320px;
  height: 40px;
}

.search-input-wrapper .search-icon {
  color: #94a3b8;
  margin-right: 8px;
  flex-shrink: 0;
}

.search-input {
  border: none !important;
  background: transparent !important;
  width: 100% !important;
  height: 100% !important;
  font-size: 13.5px !important;
  color: #1e293b !important;
  outline: none !important;
}

.filter-pill-select {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  background: #fbfbfc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 0 12px;
  height: 40px;
}

.filter-pill-select select {
  border: none !important;
  background: transparent !important;
  outline: none !important;
  font-size: 13px !important;
  color: #334155 !important;
  cursor: pointer !important;
}

.module-content-wrapper {
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 20px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.04);
}

/* Encabezado estándar (.page-title, .title-with-icon, .title-icon, h1, p) heredado de main.css y themes.css */

.primary-button {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 9px 18px;
  background: #4051a3;
  color: white;
  border: none;
  border-radius: 8px;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(64, 81, 163, 0.2);
  transition: all 0.2s ease;
}

.primary-button:hover {
  background: #334182;
  transform: translateY(-1px);
}

/* =====================================================
   DARK MODE SCOPED OVERRIDES FOR SUPERVISOR
   ===================================================== */
:global([data-theme="dark"]) .supervision-card {
  background: #111827 !important;
  border-color: #1f2937 !important;
  color: #f1f5f9 !important;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.4) !important;
}

:global([data-theme="dark"]) .supervision-card:hover {
  background: #162032 !important;
  border-color: #374151 !important;
}

:global([data-theme="dark"]) .supervision-card-title h4 {
  color: #f8fafc !important;
}

:global([data-theme="dark"]) .supervision-card-title p,
:global([data-theme="dark"]) .supervision-desc {
  color: #94a3b8 !important;
}

:global([data-theme="dark"]) .supervision-desc strong {
  color: #f8fafc !important;
}

:global([data-theme="dark"]) .supervision-icon-wrap.amber {
  background: #451a03 !important;
  color: #fbbf24 !important;
}

:global([data-theme="dark"]) .supervision-icon-wrap.indigo {
  background: #1e1b4b !important;
  color: #a5b4fc !important;
}

:global([data-theme="dark"]) .btn-supervisor-outline {
  background: #1e293b !important;
  border-color: #334155 !important;
  color: #cbd5e1 !important;
}

:global([data-theme="dark"]) .btn-supervisor-outline:hover {
  background: #334155 !important;
  color: #ffffff !important;
}

:global([data-theme="dark"]) .recent-student-item {
  background: #1e293b !important;
  border-color: #334155 !important;
}

:global([data-theme="dark"]) .recent-student-item:hover {
  background: #27354a !important;
}

:global([data-theme="dark"]) .student-info strong {
  color: #f8fafc !important;
}

:global([data-theme="dark"]) .student-meta-tags {
  color: #94a3b8 !important;
}

:global([data-theme="dark"]) .btn-icon-subtle {
  color: #94a3b8 !important;
}

:global([data-theme="dark"]) .btn-icon-subtle:hover {
  background: #334155 !important;
  color: #ffffff !important;
}

:global([data-theme="dark"]) .empty-state {
  color: #94a3b8 !important;
}

:global([data-theme="dark"]) .panel {
  background: #111827 !important;
  border-color: #1f2937 !important;
  box-shadow: 0 4px 14px rgba(0, 0, 0, 0.35) !important;
}

:global([data-theme="dark"]) .panel-header h3,
:global([data-theme="dark"]) .header-text h3 {
  color: #f8fafc !important;
}

:global([data-theme="dark"]) .header-text p {
  color: #94a3b8 !important;
}

:global([data-theme="dark"]) .header-deco-icon {
  color: #818cf8 !important;
}

:global([data-theme="dark"]) .link-button {
  color: #818cf8 !important;
}

:global([data-theme="dark"]) .link-button:hover {
  background: #1e293b !important;
}

:global([data-theme="dark"]) .quick-card {
  background: #1e293b !important;
  border-color: #334155 !important;
}

:global([data-theme="dark"]) .quick-card:hover {
  background: #27354a !important;
  border-color: #475569 !important;
}

:global([data-theme="dark"]) .quick-card-info strong {
  color: #f8fafc !important;
}

:global([data-theme="dark"]) .quick-card-info span {
  color: #94a3b8 !important;
}

:global([data-theme="dark"]) .quick-arrow {
  color: #64748b !important;
}

:global([data-theme="dark"]) .supervisor-hero {
  background: #111827 !important;
  border-color: #1f2937 !important;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.4) !important;
}

:global([data-theme="dark"]) .supervisor-hero h1,
:global([data-theme="dark"]) .supervisor-hero h2,
:global([data-theme="dark"]) .hero-greeting,
:global([data-theme="dark"]) .hero-greeting strong {
  color: #f8fafc !important;
}

:global([data-theme="dark"]) .hero-date,
:global([data-theme="dark"]) .hero-divider {
  color: #94a3b8 !important;
}

:global([data-theme="dark"]) .supervisor-hero .role-pill,
:global([data-theme="dark"]) .title-with-pill .role-pill {
  background: #1e293b !important;
  border-color: #334155 !important;
  color: #818cf8 !important;
}

:global([data-theme="dark"]) .btn-action.secondary {
  background: #1e293b !important;
  border-color: #334155 !important;
  color: #e2e8f0 !important;
}

:global([data-theme="dark"]) .btn-action.secondary:hover {
  background: #334155 !important;
  color: #ffffff !important;
}

:global([data-theme="dark"]) .stat-card {
  background: #111827 !important;
  border-color: #1f2937 !important;
  box-shadow: 0 4px 14px rgba(0, 0, 0, 0.35) !important;
}

:global([data-theme="dark"]) .stat-value {
  color: #f8fafc !important;
}

:global([data-theme="dark"]) .stat-label,
:global([data-theme="dark"]) .stat-subtitle {
  color: #94a3b8 !important;
}

:global([data-theme="dark"]) .module-content-wrapper {
  background: #111827 !important;
  border-color: #1f2937 !important;
  color: #f1f5f9 !important;
}

:global([data-theme="dark"]) .search-input-wrapper {
  background: #1e293b !important;
  border-color: #334155 !important;
}

:global([data-theme="dark"]) .search-input {
  color: #f8fafc !important;
}

:global([data-theme="dark"]) .filter-pill-select {
  background: #1e293b !important;
  border-color: #334155 !important;
}

:global([data-theme="dark"]) .filter-pill-select select {
  background: #1e293b !important;
  color: #f8fafc !important;
}

/* Títulos en modo oscuro heredan var(--text-primary) y var(--text-secondary) desde main.css y themes.css */
</style>
