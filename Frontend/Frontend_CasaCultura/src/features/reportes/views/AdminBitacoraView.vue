<script setup>
import { ref, computed, onMounted } from 'vue'
import {
  Database,
  Users,
  GraduationCap,
  BookOpen,
  Clock,
  ClipboardList,
  CreditCard,
  ShieldCheck,
  Search,
  Eye,
  Calendar,
  X,
  Copy,
  Check,
  Filter,
  CheckCircle2,
  FileText,
  UserCheck,
  Bot,
  RefreshCw,
  Activity
} from 'lucide-vue-next'
import { useAdminData } from '../../admin/composables/useAdminData.js'
import { useRealtimeSync } from '../../../composables/useRealtimeSync.js'
import { getBitacoraEvents } from '../../../services/superAdminService.js'

const { data, showToast } = useAdminData()
const { subscribe: subscribeRealtime } = useRealtimeSync()

// Selected Module Tab: 'TODOS' | 'ALUMNOS' | 'DOCENTES' | 'GRUPOS' | 'HORARIOS' | 'INSCRIPCIONES' | 'PAGOS' | 'SEGURIDAD'
const activeTab = ref('TODOS')
const search = ref('')
const actionFilter = ref('ALL')

// Backend Bitácora State
const backendEvents = ref([])
const isLoading = ref(false)
const hasLoadedFromApi = ref(false)
const apiError = ref('')

// Modal Inspection
const showInspectionModal = ref(false)
const inspectedItem = ref(null)
const activeInspectionTab = ref('DETALLES') // 'DETALLES' | 'AUDITORIA' | 'JSON'
const isCopied = ref(false)

const MODULE_META = {
  ALUMNOS: { label: 'Alumnos', icon: GraduationCap, color: '#2563eb' },
  DOCENTES: { label: 'Docentes', icon: Users, color: '#9333ea' },
  GRUPOS: { label: 'Grupos y Talleres', icon: BookOpen, color: '#ea580c' },
  HORARIOS: { label: 'Horarios', icon: Clock, color: '#0284c7' },
  INSCRIPCIONES: { label: 'Inscripciones', icon: ClipboardList, color: '#059669' },
  PAGOS: { label: 'Pagos y Cobros', icon: CreditCard, color: '#16a34a' },
  SEGURIDAD: { label: 'Usuarios y Seguridad', icon: ShieldCheck, color: '#dc2626' }
}

const SYSTEM_ACTOR_LABEL = 'Sistema / Registro previo'

function getModuleMeta(modulo) {
  const key = String(modulo || '').toUpperCase()
  return MODULE_META[key] || { label: modulo || 'General', icon: Database, color: '#475569' }
}

function getRoleBadgeClass(rol, esSistema) {
  if (esSistema) return 'role-system'
  const r = String(rol || '').toUpperCase().replace(/^ROLE_/, '')
  if (r === 'SUPER_ADMIN') return 'role-super-admin'
  if (r === 'SUPERVISOR') return 'role-supervisor'
  if (r === 'ADMIN') return 'role-admin'
  if (r === 'DOCENTE') return 'role-docente'
  if (r === 'ALUMNO') return 'role-alumno'
  return 'role-system'
}

function formatRoleLabel(rol, label, esSistema) {
  if (label && String(label).trim()) return label
  if (esSistema) return 'Sistema'
  const r = String(rol || '').toUpperCase().replace(/^ROLE_/, '')
  switch (r) {
    case 'SUPER_ADMIN': return 'Super Admin'
    case 'SUPERVISOR': return 'Supervisor'
    case 'ADMIN': return 'Administrador'
    case 'DOCENTE': return 'Docente'
    case 'ALUMNO': return 'Alumno'
    default: return 'Sistema'
  }
}

// Formatting helpers
function formatDate(dateStr) {
  if (!dateStr) return 'Fecha no registrada'
  try {
    const d = new Date(dateStr)
    if (isNaN(d.getTime())) return String(dateStr).slice(0, 16)
    return d.toLocaleString('es-MX', {
      year: 'numeric',
      month: 'short',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit'
    })
  } catch {
    return String(dateStr)
  }
}

function mapBackendEvent(ev) {
  const modKey = String(ev.modulo || 'GENERAL').toUpperCase()
  const meta = getModuleMeta(modKey)
  const esSistema = Boolean(ev.esSistema || (!ev.usuarioUsername && (!ev.usuarioNombre || ev.usuarioNombre === SYSTEM_ACTOR_LABEL)))
  const usuarioUsername = esSistema ? null : (ev.usuarioUsername || null)
  const usuarioNombre = ev.usuarioNombre || (usuarioUsername ? `@${usuarioUsername}` : SYSTEM_ACTOR_LABEL)
  const usuarioRol = ev.usuarioRol || (esSistema ? 'SISTEMA' : 'ADMIN')
  const usuarioRolLabel = formatRoleLabel(usuarioRol, ev.usuarioRolLabel, esSistema)

  return {
    id: ev.id || `${modKey}-${ev.rawId || Math.random()}`,
    rawId: ev.rawId ?? null,
    module: modKey,
    moduleLabel: ev.moduloLabel || meta.label,
    moduleIcon: meta.icon,
    color: meta.color,
    action: ev.accion || 'REGISTRO',
    tipoOperacion: String(ev.tipoOperacion || 'CREACION').toUpperCase(),
    title: ev.titulo || 'Movimiento registrado',
    subtitle: ev.subtitulo || '',
    resumen: ev.resumen || '',
    identifier: ev.identificador || (ev.rawId ? `#${ev.rawId}` : 'N/A'),
    createdAt: ev.createdAt || null,
    updatedAt: ev.updatedAt || ev.createdAt || null,
    status: ev.estado || 'ACTIVO',
    usuarioUsername,
    usuarioNombre,
    usuarioRol,
    usuarioRolLabel,
    esSistema,
    creadoPor: ev.creadoPor || (esSistema ? SYSTEM_ACTOR_LABEL : usuarioUsername),
    modificadoPor: ev.modificadoPor || ev.creadoPor || (esSistema ? SYSTEM_ACTOR_LABEL : usuarioUsername),
    specifications: Array.isArray(ev.especificaciones) ? ev.especificaciones : [],
    rawRecord: {
      id: ev.id,
      rawId: ev.rawId,
      modulo: modKey,
      accion: ev.accion,
      tipoOperacion: ev.tipoOperacion,
      resumen: ev.resumen,
      identificador: ev.identificador,
      estado: ev.estado,
      usuarioUsername,
      usuarioNombre,
      usuarioRol,
      creadoPor: ev.creadoPor || null,
      modificadoPor: ev.modificadoPor || null,
      createdAt: ev.createdAt,
      updatedAt: ev.updatedAt,
      detalles: ev.detalles || {}
    }
  }
}

async function loadBitacora(manualRefresh = false, { silent = false } = {}) {
  if (!silent) {
    isLoading.value = true
    apiError.value = ''
  }
  try {
    const events = await getBitacoraEvents()
    backendEvents.value = Array.isArray(events) ? events.map(mapBackendEvent) : []
    hasLoadedFromApi.value = true
    if (manualRefresh) {
      showToast('Bitácora de actividad actualizada.', 'success')
    }
  } catch (err) {
    console.warn('[AdminBitacoraView] No se pudo consultar /api/v1/bitacora, usando respaldo local:', err)
    if (!silent) {
      apiError.value = 'Mostrando respaldo local de registros.'
      hasLoadedFromApi.value = false
    }
  } finally {
    if (!silent) {
      isLoading.value = false
    }
  }
}

onMounted(() => {
  loadBitacora(false)
  subscribeRealtime(
    () => {
      loadBitacora(false, { silent: true })
    },
    { debounceMs: 300, deferWhenModalOpen: true }
  )
})

// Respaldo local (si el API no responde) usando los registros en memoria de useAdminData
const fallbackAuditLogs = computed(() => {
  const logs = []

  ;(data.alumnos || []).forEach(a => {
    const actor = a.creadoPor || null
    const esSistema = !actor
    logs.push({
      id: `ALU-${a.id}`,
      rawId: a.id,
      module: 'ALUMNOS',
      moduleLabel: 'Alumnos',
      moduleIcon: GraduationCap,
      color: '#2563eb',
      action: 'ALTA DE ALUMNO',
      tipoOperacion: 'CREACION',
      title: `${a.nombre} ${a.apellidoPaterno} ${a.apellidoMaterno || ''}`.trim(),
      subtitle: `Matrícula: ${a.matricula || 'Pendiente'} · Expediente escolar registrado`,
      resumen: esSistema
        ? `${SYSTEM_ACTOR_LABEL}: alta de alumno ${a.nombre} ${a.apellidoPaterno}`.trim()
        : `${actor} realizó el registro del alumno ${a.nombre} ${a.apellidoPaterno}`.trim(),
      identifier: a.matricula || `#${a.id}`,
      createdAt: a.createdAt || null,
      updatedAt: a.updatedAt || a.createdAt || null,
      status: a.estado || 'ACTIVO',
      usuarioUsername: actor,
      usuarioNombre: actor ? `@${actor}` : SYSTEM_ACTOR_LABEL,
      usuarioRol: esSistema ? 'SISTEMA' : 'ADMIN',
      usuarioRolLabel: esSistema ? 'Sistema' : 'Usuario',
      esSistema,
      creadoPor: actor || SYSTEM_ACTOR_LABEL,
      modificadoPor: a.modificadoPor || actor || SYSTEM_ACTOR_LABEL,
      rawRecord: a,
      specifications: [
        { label: 'ID en Base de Datos', value: a.id },
        { label: 'Matrícula Oficial', value: a.matricula || 'No asignada' },
        { label: 'Nombre Completo', value: `${a.nombre} ${a.apellidoPaterno} ${a.apellidoMaterno || ''}`.trim() },
        { label: 'Correo Electrónico', value: a.correo || 'Sin correo' },
        { label: 'Teléfono', value: a.telefono || 'Sin teléfono' },
        { label: 'Estado', value: a.estado || 'ACTIVO' }
      ]
    })
  })

  ;(data.docentes || []).forEach(d => {
    const actor = d.creadoPor || null
    const esSistema = !actor
    logs.push({
      id: `DOC-${d.id}`,
      rawId: d.id,
      module: 'DOCENTES',
      moduleLabel: 'Docentes',
      moduleIcon: Users,
      color: '#9333ea',
      action: 'ALTA DE DOCENTE',
      tipoOperacion: 'CREACION',
      title: `${d.nombre} ${d.apellidoPaterno} ${d.apellidoMaterno || ''}`.trim(),
      subtitle: `Especialidad: ${d.especialidad || 'General'} · Código: ${d.codigoEmpleado || d.rfc || 'N/A'}`,
      resumen: esSistema
        ? `${SYSTEM_ACTOR_LABEL}: alta de docente ${d.nombre} ${d.apellidoPaterno}`.trim()
        : `${actor} registró al docente ${d.nombre} ${d.apellidoPaterno}`.trim(),
      identifier: d.codigoEmpleado || d.rfc || `DOC-#${d.id}`,
      createdAt: d.createdAt || null,
      updatedAt: d.updatedAt || d.createdAt || null,
      status: d.estado || (d.activo === false ? 'INACTIVO' : 'ACTIVO'),
      usuarioUsername: actor,
      usuarioNombre: actor ? `@${actor}` : SYSTEM_ACTOR_LABEL,
      usuarioRol: esSistema ? 'SISTEMA' : 'ADMIN',
      usuarioRolLabel: esSistema ? 'Sistema' : 'Usuario',
      esSistema,
      creadoPor: actor || SYSTEM_ACTOR_LABEL,
      modificadoPor: d.modificadoPor || actor || SYSTEM_ACTOR_LABEL,
      rawRecord: d,
      specifications: [
        { label: 'ID en Base de Datos', value: d.id },
        { label: 'Código / RFC', value: d.codigoEmpleado || d.rfc || 'No registrado' },
        { label: 'Nombre del Maestro', value: `${d.nombre} ${d.apellidoPaterno} ${d.apellidoMaterno || ''}`.trim() },
        { label: 'Especialidad Artística', value: d.especialidad || 'General' }
      ]
    })
  })

  ;(data.grupos || []).forEach(g => {
    const crs = (data.cursos || []).find(c => c.id === g.cursoId)
    const actor = g.creadoPor || null
    const esSistema = !actor
    logs.push({
      id: `GRP-${g.id}`,
      rawId: g.id,
      module: 'GRUPOS',
      moduleLabel: 'Grupos y Talleres',
      moduleIcon: BookOpen,
      color: '#ea580c',
      action: 'CONFIGURACIÓN DE GRUPO',
      tipoOperacion: 'CREACION',
      title: `${g.nombreGrupo}`,
      subtitle: `Taller: ${crs?.nombre || g.curso || 'Taller Cultural'}`,
      resumen: esSistema
        ? `${SYSTEM_ACTOR_LABEL}: configuración del grupo ${g.nombreGrupo}`
        : `${actor} configuró el grupo ${g.nombreGrupo}`,
      identifier: `GRP-#${g.id}`,
      createdAt: g.createdAt || null,
      updatedAt: g.updatedAt || g.createdAt || null,
      status: g.estado || 'ACTIVO',
      usuarioUsername: actor,
      usuarioNombre: actor ? `@${actor}` : SYSTEM_ACTOR_LABEL,
      usuarioRol: esSistema ? 'SISTEMA' : 'ADMIN',
      usuarioRolLabel: esSistema ? 'Sistema' : 'Usuario',
      esSistema,
      creadoPor: actor || SYSTEM_ACTOR_LABEL,
      modificadoPor: g.modificadoPor || actor || SYSTEM_ACTOR_LABEL,
      rawRecord: g,
      specifications: [
        { label: 'ID del Grupo', value: g.id },
        { label: 'Nombre del Grupo', value: g.nombreGrupo },
        { label: 'Taller / Curso Asociado', value: crs?.nombre || g.curso || 'Taller Cultural' }
      ]
    })
  })

  ;(data.horarios || []).forEach(h => {
    const grp = (data.grupos || []).find(g => g.id === h.grupoId)
    const actor = h.creadoPor || null
    const esSistema = !actor
    logs.push({
      id: `HOR-${h.id}`,
      rawId: h.id,
      module: 'HORARIOS',
      moduleLabel: 'Horarios',
      moduleIcon: Clock,
      color: '#0284c7',
      action: 'ASIGNACIÓN DE HORARIO',
      tipoOperacion: 'CREACION',
      title: `${h.dia || h.diaSemana || 'Día'} · ${h.horaInicio || ''} - ${h.horaFin || ''}`,
      subtitle: `Grupo: ${grp?.nombreGrupo || 'Grupo'}`,
      resumen: esSistema
        ? `${SYSTEM_ACTOR_LABEL}: horario asignado al grupo ${grp?.nombreGrupo || `#${h.grupoId}`}`
        : `${actor} asignó horario al grupo ${grp?.nombreGrupo || `#${h.grupoId}`}`,
      identifier: `HOR-#${h.id}`,
      createdAt: h.createdAt || null,
      updatedAt: h.updatedAt || h.createdAt || null,
      status: 'VIGENTE',
      usuarioUsername: actor,
      usuarioNombre: actor ? `@${actor}` : SYSTEM_ACTOR_LABEL,
      usuarioRol: esSistema ? 'SISTEMA' : 'ADMIN',
      usuarioRolLabel: esSistema ? 'Sistema' : 'Usuario',
      esSistema,
      creadoPor: actor || SYSTEM_ACTOR_LABEL,
      modificadoPor: h.modificadoPor || actor || SYSTEM_ACTOR_LABEL,
      rawRecord: h,
      specifications: [
        { label: 'ID Horario', value: h.id },
        { label: 'Día', value: h.dia || h.diaSemana || 'N/A' },
        { label: 'Horario', value: `${h.horaInicio || ''} - ${h.horaFin || ''}` },
        { label: 'Grupo', value: grp?.nombreGrupo || `Grupo #${h.grupoId}` }
      ]
    })
  })

  ;(data.inscripciones || []).forEach(i => {
    const al = (data.alumnos || []).find(a => a.id === i.alumnoId)
    const grp = (data.grupos || []).find(g => g.id === i.grupoId)
    const actor = i.creadoPor || null
    const esSistema = !actor
    const alumnoNombre = i.alumno || (al ? `${al.nombre} ${al.apellidoPaterno}` : 'Alumno')
    logs.push({
      id: `INS-${i.id}`,
      rawId: i.id,
      module: 'INSCRIPCIONES',
      moduleLabel: 'Inscripciones',
      moduleIcon: ClipboardList,
      color: '#059669',
      action: 'REGISTRO DE INSCRIPCIÓN',
      tipoOperacion: 'CREACION',
      title: `${alumnoNombre} en ${grp?.nombreGrupo || 'Grupo'}`,
      subtitle: `Matrícula: ${i.matricula || al?.matricula || 'N/A'} · Fecha: ${i.fechaInscripcion || 'Reciente'}`,
      resumen: esSistema
        ? `${SYSTEM_ACTOR_LABEL}: inscripción de ${alumnoNombre}`
        : `${actor} inscribió a ${alumnoNombre} en ${grp?.nombreGrupo || 'Grupo'}`,
      identifier: `FOLIO-${i.id}`,
      createdAt: i.createdAt || (i.fechaInscripcion ? `${i.fechaInscripcion}T09:30:00` : null),
      updatedAt: i.updatedAt || i.createdAt || null,
      status: i.estado || 'ACTIVA',
      usuarioUsername: actor,
      usuarioNombre: actor ? `@${actor}` : SYSTEM_ACTOR_LABEL,
      usuarioRol: esSistema ? 'SISTEMA' : 'ADMIN',
      usuarioRolLabel: esSistema ? 'Sistema' : 'Usuario',
      esSistema,
      creadoPor: actor || SYSTEM_ACTOR_LABEL,
      modificadoPor: i.modificadoPor || actor || SYSTEM_ACTOR_LABEL,
      rawRecord: i,
      specifications: [
        { label: 'ID Inscripción', value: i.id },
        { label: 'Alumno Inscrito', value: alumnoNombre },
        { label: 'Matrícula', value: i.matricula || al?.matricula || 'N/A' },
        { label: 'Grupo', value: grp?.nombreGrupo || `Grupo #${i.grupoId}` },
        { label: 'Estado', value: i.estado || 'ACTIVA' }
      ]
    })
  })

  ;(data.pagos || []).forEach(p => {
    const actor = p.creadoPor || null
    const esSistema = !actor
    logs.push({
      id: `PAG-${p.id}`,
      rawId: p.id,
      module: 'PAGOS',
      moduleLabel: 'Pagos y Cobros',
      moduleIcon: CreditCard,
      color: '#16a34a',
      action: p.estado === 'PAGADO' ? 'PAGO LIQUIDADO' : 'COBRO REGISTRADO',
      tipoOperacion: 'PAGO',
      title: `${p.tipoPago || 'PAGO'} · $${Number(p.monto || 0).toLocaleString()} MXN`,
      subtitle: `Alumno: ${p.alumno || 'Alumno'} · Periodo: ${p.periodo || 'General'}`,
      resumen: esSistema
        ? `${SYSTEM_ACTOR_LABEL}: ${p.tipoPago || 'Pago'} por $${Number(p.monto || 0).toFixed(2)} MXN`
        : `${actor} registró ${p.tipoPago || 'pago'} por $${Number(p.monto || 0).toFixed(2)} MXN`,
      identifier: `RECIBO-#${p.id}`,
      createdAt: p.createdAt || (p.fechaPago ? `${p.fechaPago}T10:00:00` : null),
      updatedAt: p.updatedAt || p.createdAt || null,
      status: p.estado || 'PENDIENTE',
      usuarioUsername: actor,
      usuarioNombre: actor ? `@${actor}` : SYSTEM_ACTOR_LABEL,
      usuarioRol: esSistema ? 'SISTEMA' : 'ADMIN',
      usuarioRolLabel: esSistema ? 'Sistema' : 'Usuario',
      esSistema,
      creadoPor: actor || SYSTEM_ACTOR_LABEL,
      modificadoPor: p.modificadoPor || actor || SYSTEM_ACTOR_LABEL,
      rawRecord: p,
      specifications: [
        { label: 'ID Recibo', value: p.id },
        { label: 'Concepto', value: p.tipoPago || 'N/A' },
        { label: 'Monto Total', value: `$${Number(p.monto || 0).toFixed(2)} MXN` },
        { label: 'Periodo', value: p.periodo || 'General' },
        { label: 'Estado', value: p.estado || 'PENDIENTE' }
      ]
    })
  })

  ;(data.usuarios || []).forEach(u => {
    const actor = u.creadoPor || null
    const esSistema = !actor
    logs.push({
      id: `USR-${u.id}`,
      rawId: u.id,
      module: 'SEGURIDAD',
      moduleLabel: 'Usuarios y Seguridad',
      moduleIcon: ShieldCheck,
      color: '#dc2626',
      action: u.debeCambiarPassword ? 'CLAVE PENDIENTE DE CAMBIO' : 'USUARIO ACTIVO',
      tipoOperacion: 'SEGURIDAD',
      title: `Usuario: @${u.nombreUsuario}`,
      subtitle: `Rol: ${String(u.rol || '').replace('ROLE_', '')} · Acceso al sistema`,
      resumen: esSistema
        ? `${SYSTEM_ACTOR_LABEL}: cuenta @${u.nombreUsuario}`
        : `${actor} registró la cuenta @${u.nombreUsuario}`,
      identifier: `USR-#${u.id}`,
      createdAt: u.createdAt || null,
      updatedAt: u.updatedAt || u.createdAt || null,
      status: u.estado || 'ACTIVO',
      usuarioUsername: actor,
      usuarioNombre: actor ? `@${actor}` : SYSTEM_ACTOR_LABEL,
      usuarioRol: esSistema ? 'SISTEMA' : 'ADMIN',
      usuarioRolLabel: esSistema ? 'Sistema' : 'Usuario',
      esSistema,
      creadoPor: actor || SYSTEM_ACTOR_LABEL,
      modificadoPor: u.modificadoPor || actor || SYSTEM_ACTOR_LABEL,
      rawRecord: u,
      specifications: [
        { label: 'ID de Usuario', value: u.id },
        { label: 'Nombre de Usuario', value: u.nombreUsuario },
        { label: 'Rol Asignado', value: String(u.rol || '').replace('ROLE_', '') },
        { label: 'Estado', value: u.estado || 'ACTIVO' }
      ]
    })
  })

  return logs.sort((a, b) => new Date(b.createdAt || 0) - new Date(a.createdAt || 0))
})

const allAuditLogs = computed(() => {
  if (hasLoadedFromApi.value) {
    return backendEvents.value
  }
  return fallbackAuditLogs.value
})

// Counts per tab
const tabCounts = computed(() => {
  const all = allAuditLogs.value
  return {
    TODOS: all.length,
    ALUMNOS: all.filter(l => l.module === 'ALUMNOS').length,
    DOCENTES: all.filter(l => l.module === 'DOCENTES').length,
    GRUPOS: all.filter(l => l.module === 'GRUPOS').length,
    HORARIOS: all.filter(l => l.module === 'HORARIOS').length,
    INSCRIPCIONES: all.filter(l => l.module === 'INSCRIPCIONES').length,
    PAGOS: all.filter(l => l.module === 'PAGOS').length,
    SEGURIDAD: all.filter(l => l.module === 'SEGURIDAD').length
  }
})

function matchesActionFilter(item, filterValue) {
  if (filterValue === 'ALL') return true
  const actionUp = String(item.action || '').toUpperCase()
  const tipoUp = String(item.tipoOperacion || '').toUpperCase()
  switch (filterValue) {
    case 'ALTA':
      return tipoUp === 'CREACION' || actionUp.includes('ALTA') || actionUp.includes('REGISTRO')
    case 'ACTUALIZACION':
      return tipoUp === 'ACTUALIZACION' || actionUp.includes('ACTUALIZ') || actionUp.includes('REACTIV')
    case 'ELIMINACION':
      return tipoUp === 'ELIMINACION' || actionUp.includes('BAJA') || actionUp.includes('ELIMIN') || actionUp.includes('DESACTIV')
    case 'IMPORTACION':
      return tipoUp === 'IMPORTACION' || actionUp.includes('IMPORTAC')
    case 'CONFIGURACIÓN':
      return actionUp.includes('CONFIGURAC') || actionUp.includes('ASIGNAC')
    case 'PAGO':
      return tipoUp === 'PAGO' || actionUp.includes('PAGO') || actionUp.includes('COBRO')
    case 'SEGURIDAD':
      return tipoUp === 'SEGURIDAD' || item.module === 'SEGURIDAD'
    default:
      return actionUp.includes(filterValue) || tipoUp === filterValue
  }
}

// Filtered list according to tab, search and action
const filteredLogs = computed(() => {
  let list = allAuditLogs.value

  if (activeTab.value !== 'TODOS') {
    list = list.filter(l => l.module === activeTab.value)
  }

  if (actionFilter.value !== 'ALL') {
    list = list.filter(l => matchesActionFilter(l, actionFilter.value))
  }

  const q = search.value.trim().toLowerCase()
  if (q) {
    list = list.filter(l =>
      String(l.title || '').toLowerCase().includes(q) ||
      String(l.subtitle || '').toLowerCase().includes(q) ||
      String(l.resumen || '').toLowerCase().includes(q) ||
      String(l.identifier || '').toLowerCase().includes(q) ||
      String(l.moduleLabel || '').toLowerCase().includes(q) ||
      String(l.action || '').toLowerCase().includes(q) ||
      String(l.status || '').toLowerCase().includes(q) ||
      String(l.usuarioUsername || '').toLowerCase().includes(q) ||
      String(l.usuarioNombre || '').toLowerCase().includes(q) ||
      String(l.usuarioRol || '').toLowerCase().includes(q) ||
      String(l.usuarioRolLabel || '').toLowerCase().includes(q) ||
      String(l.creadoPor || '').toLowerCase().includes(q) ||
      String(l.modificadoPor || '').toLowerCase().includes(q)
    )
  }

  return list
})

let isBackdropMouseDown = false
function onBackdropMouseDown(e) {
  isBackdropMouseDown = (e.target === e.currentTarget)
}
function onBackdropMouseUp(e) {
  if (isBackdropMouseDown && e.target === e.currentTarget) {
    showInspectionModal.value = false
  }
  isBackdropMouseDown = false
}

function inspectRecord(item) {
  inspectedItem.value = item
  activeInspectionTab.value = 'DETALLES'
  isCopied.value = false
  showInspectionModal.value = true
}

function copyJsonToClipboard() {
  if (!inspectedItem.value) return
  const jsonStr = JSON.stringify(inspectedItem.value.rawRecord, null, 2)
  navigator.clipboard.writeText(jsonStr)
  isCopied.value = true
  showToast('Especificaciones JSON copiadas al portapapeles.', 'success')
  setTimeout(() => {
    isCopied.value = false
  }, 2500)
}
</script>

<template>
  <div class="feature-view">
    <!-- Header Row -->
    <div class="page-title bitacora-header-row">
      <div class="title-with-icon">
        <div class="title-icon">
          <Database :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Bitácora de Actividad</h1>
          <p>Auditoría y trazabilidad de registros, cambios y usuarios responsables en el sistema</p>
        </div>
      </div>

      <button
        type="button"
        class="refresh-bitacora-btn"
        :disabled="isLoading"
        title="Recargar eventos de auditoría"
        @click="loadBitacora(true)"
      >
        <RefreshCw :size="15" :class="{ spinning: isLoading }" />
        <span>{{ isLoading ? 'Actualizando...' : 'Actualizar' }}</span>
      </button>
    </div>

    <!-- TABS DE NAVEGACIÓN EXCLUSIVOS POR MÓDULO -->
    <div class="audit-tabs-bar">
      <button
        class="audit-tab"
        :class="{ active: activeTab === 'TODOS' }"
        @click="activeTab = 'TODOS'"
      >
        <Database :size="15" />
        <span>General (Todos)</span>
        <span class="tab-pill">{{ tabCounts.TODOS }}</span>
      </button>

      <button
        class="audit-tab"
        :class="{ active: activeTab === 'ALUMNOS' }"
        @click="activeTab = 'ALUMNOS'"
      >
        <GraduationCap :size="15" />
        <span>Alumnos</span>
        <span class="tab-pill">{{ tabCounts.ALUMNOS }}</span>
      </button>

      <button
        class="audit-tab"
        :class="{ active: activeTab === 'DOCENTES' }"
        @click="activeTab = 'DOCENTES'"
      >
        <Users :size="15" />
        <span>Docentes</span>
        <span class="tab-pill">{{ tabCounts.DOCENTES }}</span>
      </button>

      <button
        class="audit-tab"
        :class="{ active: activeTab === 'GRUPOS' }"
        @click="activeTab = 'GRUPOS'"
      >
        <BookOpen :size="15" />
        <span>Grupos</span>
        <span class="tab-pill">{{ tabCounts.GRUPOS }}</span>
      </button>

      <button
        class="audit-tab"
        :class="{ active: activeTab === 'HORARIOS' }"
        @click="activeTab = 'HORARIOS'"
      >
        <Clock :size="15" />
        <span>Horarios</span>
        <span class="tab-pill">{{ tabCounts.HORARIOS }}</span>
      </button>

      <button
        class="audit-tab"
        :class="{ active: activeTab === 'INSCRIPCIONES' }"
        @click="activeTab = 'INSCRIPCIONES'"
      >
        <ClipboardList :size="15" />
        <span>Inscripciones</span>
        <span class="tab-pill">{{ tabCounts.INSCRIPCIONES }}</span>
      </button>

      <button
        class="audit-tab"
        :class="{ active: activeTab === 'PAGOS' }"
        @click="activeTab = 'PAGOS'"
      >
        <CreditCard :size="15" />
        <span>Pagos</span>
        <span class="tab-pill">{{ tabCounts.PAGOS }}</span>
      </button>

      <button
        class="audit-tab"
        :class="{ active: activeTab === 'SEGURIDAD' }"
        @click="activeTab = 'SEGURIDAD'"
      >
        <ShieldCheck :size="15" />
        <span>Seguridad</span>
        <span class="tab-pill">{{ tabCounts.SEGURIDAD }}</span>
      </button>
    </div>

    <!-- FILTROS Y BUSCADOR -->
    <div class="filter-actions-bar" style="margin-top: 14px;">
      <div class="search-input-wrapper">
        <Search class="search-icon" :size="18" />
        <input
          v-model="search"
          type="text"
          placeholder="Buscar evento por usuario responsable, rol, nombre, matrícula, RFC, folio o identificador..."
          class="search-input"
        />
      </div>

      <div class="filters-group-right">
        <div class="filter-pill-select">
          <Filter :size="15" />
          <select v-model="actionFilter">
            <option value="ALL">Todas las acciones</option>
            <option value="ALTA">Altas y Registros</option>
            <option value="ACTUALIZACION">Actualizaciones</option>
            <option value="ELIMINACION">Bajas y Eliminaciones</option>
            <option value="IMPORTACION">Importaciones Masivas</option>
            <option value="CONFIGURACIÓN">Configuraciones</option>
            <option value="PAGO">Pagos y Cobros</option>
            <option value="SEGURIDAD">Seguridad y Accesos</option>
          </select>
        </div>
      </div>
    </div>

    <!-- TABLA AUDITORÍA Y MONITOREO GENERAL -->
    <div class="table-container bitacora-table-wrapper" style="margin-top: 14px;">
      <table class="modern-table bitacora-table">
        <thead>
          <tr>
            <th>Módulo / Área</th>
            <th>Realizado Por</th>
            <th>Tipo de Registro / Acción</th>
            <th>Elemento en Base de Datos</th>
            <th>Identificador Único</th>
            <th>Fecha y Hora</th>
            <th>Estado</th>
            <th style="text-align: right; padding-right: 20px;">Acción</th>
          </tr>
        </thead>

        <tbody>
          <tr
            v-for="item in filteredLogs"
            :key="item.id"
            class="audit-row"
          >
            <!-- Módulo -->
            <td>
              <div class="module-badge-tag" :style="{ color: item.color, borderColor: item.color }">
                <component :is="item.moduleIcon" :size="14" />
                <span>{{ item.moduleLabel }}</span>
              </div>
            </td>

            <!-- Realizado Por (Usuario Responsable) -->
            <td>
              <div class="actor-cell">
                <div class="actor-avatar" :class="{ 'is-system': item.esSistema }">
                  <Bot v-if="item.esSistema" :size="14" />
                  <UserCheck v-else :size="14" />
                </div>
                <div class="actor-info">
                  <div class="actor-top-line">
                    <strong class="actor-primary">
                      {{ item.esSistema ? item.usuarioNombre : `@${item.usuarioUsername}` }}
                    </strong>
                    <span class="role-badge" :class="getRoleBadgeClass(item.usuarioRol, item.esSistema)">
                      {{ item.usuarioRolLabel }}
                    </span>
                  </div>
                  <small
                    v-if="!item.esSistema && item.usuarioNombre && item.usuarioNombre !== item.usuarioUsername && item.usuarioNombre !== `@${item.usuarioUsername}`"
                    class="actor-fullname"
                  >
                    {{ item.usuarioNombre }}
                  </small>
                </div>
              </div>
            </td>

            <!-- Acción -->
            <td>
              <strong class="action-text">{{ item.action }}</strong>
            </td>

            <!-- Elemento y Subtítulo -->
            <td>
              <div class="log-title-cell">
                <strong>{{ item.title }}</strong>
                <small v-if="item.subtitle" class="cell-sub">{{ item.subtitle }}</small>
                <small v-if="item.resumen" class="cell-summary">{{ item.resumen }}</small>
              </div>
            </td>

            <!-- Identificador -->
            <td>
              <span class="code-pill">{{ item.identifier }}</span>
            </td>

            <!-- Fecha y Hora -->
            <td>
              <div class="date-cell">
                <Calendar :size="13" class="icon-muted" />
                <span>{{ formatDate(item.createdAt) }}</span>
              </div>
            </td>

            <!-- Estado -->
            <td>
              <span
                class="status"
                :class="{
                  paid: ['PAGADO', 'ACTIVO', 'DISPONIBLE', 'VIGENTE', 'ACTIVA', 'COMPLETADO'].includes(item.status),
                  inactive: ['INACTIVO', 'BAJA', 'VENCIDO', 'ELIMINADO', 'CANCELADO'].includes(item.status),
                  pending: ['PENDIENTE', 'CON OBSERVACIONES'].includes(item.status)
                }"
              >
                {{ item.status }}
              </span>
            </td>

            <!-- Botón Inspeccionar -->
            <td style="text-align: right; padding-right: 18px;">
              <button
                type="button"
                class="inspect-btn"
                title="Inspeccionar trazabilidad y especificaciones técnicas del registro"
                @click="inspectRecord(item)"
              >
                <Eye :size="15" />
                <span>Inspeccionar</span>
              </button>
            </td>
          </tr>

          <tr v-if="filteredLogs.length === 0">
            <td colspan="8" class="empty-state-cell">
              <div class="empty-box">
                <CheckCircle2 :size="32" style="color: #64748b;" />
                <strong>No se encontraron registros de auditoría</strong>
                <span>No hay eventos que coincidan con la categoría, usuario responsable o filtros seleccionados.</span>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <!-- MODAL DE INSPECCIÓN TÉCNICA DEL REGISTRO -->
    <div
      v-if="showInspectionModal && inspectedItem"
      class="modal-backdrop"
      @mousedown="onBackdropMouseDown" @mouseup="onBackdropMouseUp"
    >
      <div class="modal-card inspection-modal-card">
        <div class="modal-header">
          <div class="modal-title-group">
            <component :is="inspectedItem.moduleIcon" :size="22" :style="{ color: inspectedItem.color }" />
            <div>
              <h3>Inspección Detallada de Registro</h3>
              <p class="modal-sub">Módulo: {{ inspectedItem.moduleLabel }} · {{ inspectedItem.identifier }}</p>
            </div>
          </div>
          <button
            type="button"
            class="close-btn"
            @click="showInspectionModal = false"
          >
            <X :size="18" />
          </button>
        </div>

        <div class="inspection-modal-body">
          <!-- Tarjeta Destacada: Trazabilidad del Responsable -->
          <div class="traceability-banner" :class="{ 'is-system': inspectedItem.esSistema }">
            <div class="traceability-left">
              <div class="traceability-avatar" :class="{ 'is-system': inspectedItem.esSistema }">
                <Bot v-if="inspectedItem.esSistema" :size="18" />
                <UserCheck v-else :size="18" />
              </div>
              <div class="traceability-text">
                <div class="traceability-actor-row">
                  <span class="traceability-label">Realizado por:</span>
                  <strong class="traceability-name">{{ inspectedItem.usuarioNombre }}</strong>
                  <span v-if="!inspectedItem.esSistema && inspectedItem.usuarioUsername" class="traceability-handle">
                    (@{{ inspectedItem.usuarioUsername }})
                  </span>
                  <span class="role-badge" :class="getRoleBadgeClass(inspectedItem.usuarioRol, inspectedItem.esSistema)">
                    {{ inspectedItem.usuarioRolLabel }}
                  </span>
                </div>
                <p class="traceability-summary">
                  <Activity :size="13" />
                  <span>{{ inspectedItem.resumen || `${inspectedItem.action}: ${inspectedItem.title}` }}</span>
                </p>
              </div>
            </div>
            <div class="traceability-timestamp">
              <Calendar :size="13" />
              <span>{{ formatDate(inspectedItem.createdAt) }}</span>
            </div>
          </div>

          <!-- Pestañas internas de inspección -->
          <div class="inspection-subtabs">
            <button
              class="subtab-btn"
              :class="{ active: activeInspectionTab === 'DETALLES' }"
              @click="activeInspectionTab = 'DETALLES'"
            >
              <FileText :size="14" />
              <span>Especificaciones Técnicas</span>
            </button>
            <button
              class="subtab-btn"
              :class="{ active: activeInspectionTab === 'AUDITORIA' }"
              @click="activeInspectionTab = 'AUDITORIA'"
            >
              <Database :size="14" />
              <span>Metadatos de Base de Datos</span>
            </button>
            <button
              class="subtab-btn"
              :class="{ active: activeInspectionTab === 'JSON' }"
              @click="activeInspectionTab = 'JSON'"
            >
              <ShieldCheck :size="14" />
              <span>Objeto RAW (JSON)</span>
            </button>
          </div>

          <!-- TAB 1: ESPECIFICACIONES CLAVE - VALOR -->
          <div v-if="activeInspectionTab === 'DETALLES'" class="specs-grid">
            <div
              v-for="spec in inspectedItem.specifications"
              :key="spec.label"
              class="spec-card-item"
            >
              <span class="spec-label">{{ spec.label }}</span>
              <strong class="spec-value">{{ spec.value }}</strong>
            </div>
          </div>

          <!-- TAB 2: AUDITORÍA DE BASE DE DATOS -->
          <div v-else-if="activeInspectionTab === 'AUDITORIA'" class="audit-meta-panel">
            <div class="audit-meta-item">
              <span class="meta-label">Usuario Responsable del Evento:</span>
              <strong class="meta-value">
                {{ inspectedItem.esSistema ? inspectedItem.usuarioNombre : `${inspectedItem.usuarioNombre} (@${inspectedItem.usuarioUsername})` }}
              </strong>
            </div>

            <div class="audit-meta-item">
              <span class="meta-label">Rol del Responsable:</span>
              <span class="role-badge" :class="getRoleBadgeClass(inspectedItem.usuarioRol, inspectedItem.esSistema)">
                {{ inspectedItem.usuarioRolLabel }}
              </span>
            </div>

            <div class="audit-meta-item">
              <span class="meta-label">Creado por (creado_por):</span>
              <strong class="meta-value">{{ inspectedItem.creadoPor || SYSTEM_ACTOR_LABEL }}</strong>
            </div>

            <div class="audit-meta-item">
              <span class="meta-label">Última modificación por (modificado_por):</span>
              <strong class="meta-value">{{ inspectedItem.modificadoPor || SYSTEM_ACTOR_LABEL }}</strong>
            </div>

            <div class="audit-meta-item">
              <span class="meta-label">ID Primario (Clave Autoincremental BD):</span>
              <strong class="meta-value">#{{ inspectedItem.rawId ?? 'N/A' }}</strong>
            </div>

            <div class="audit-meta-item">
              <span class="meta-label">Tabla / Entidad Relacional:</span>
              <strong class="meta-value">{{ inspectedItem.module.toLowerCase() }}</strong>
            </div>

            <div class="audit-meta-item">
              <span class="meta-label">Fecha y Hora de Registro (createdAt):</span>
              <strong class="meta-value">{{ formatDate(inspectedItem.createdAt) }}</strong>
            </div>

            <div class="audit-meta-item">
              <span class="meta-label">Última Modificación Registrada (updatedAt):</span>
              <strong class="meta-value">{{ formatDate(inspectedItem.updatedAt) }}</strong>
            </div>

            <div class="audit-meta-item">
              <span class="meta-label">Estado de Transacción:</span>
              <span class="status paid">CONFIRMADO EN BASE DE DATOS (COMMIT)</span>
            </div>
          </div>

          <!-- TAB 3: JSON RAW DE BASE DE DATOS -->
          <div v-else-if="activeInspectionTab === 'JSON'" class="json-viewer-container">
            <div class="json-actions-bar">
              <span>Estructura de auditoría y entidad serializada:</span>
              <button type="button" class="copy-btn" @click="copyJsonToClipboard">
                <Check v-if="isCopied" :size="14" />
                <Copy v-else :size="14" />
                <span>{{ isCopied ? '¡Copiado!' : 'Copiar JSON' }}</span>
              </button>
            </div>
            <pre class="json-code-box">{{ JSON.stringify(inspectedItem.rawRecord, null, 2) }}</pre>
          </div>
        </div>

        <div class="modal-footer-actions">
          <button
            type="button"
            class="btn-cancel"
            @click="showInspectionModal = false"
          >
            Cerrar Inspección
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.bitacora-header-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.refresh-bitacora-btn {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 8px 14px;
  border-radius: 10px;
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #334155;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s ease;
}

.refresh-bitacora-btn:hover:not(:disabled) {
  background: #f8fafc;
  border-color: #94a3b8;
  color: #0f172a;
}

.refresh-bitacora-btn:disabled {
  opacity: 0.65;
  cursor: not-allowed;
}

.spinning {
  animation: spin 0.9s linear infinite;
}

@keyframes spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

.audit-tabs-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  overflow-x: auto;
  padding: 4px 2px;
  border-bottom: 2px solid #e2e8f0;
}

.audit-tab {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 10px 16px;
  background: none;
  border: none;
  border-bottom: 2px solid transparent;
  margin-bottom: -2px;
  font-size: 13.5px;
  font-weight: 600;
  color: #64748b;
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.2s ease;
}

.audit-tab:hover {
  color: #1e293b;
}

.audit-tab.active {
  color: #4f46e5;
  border-bottom-color: #4f46e5;
}

.tab-pill {
  padding: 2px 7px;
  border-radius: 12px;
  background: #f1f5f9;
  color: #475569;
  font-size: 11px;
  font-weight: 700;
}

.audit-tab.active .tab-pill {
  background: #eef2ff;
  color: #4338ca;
}

.bitacora-table-wrapper {
  overflow-x: auto;
}

.bitacora-table {
  min-width: 1060px;
}

.module-badge-tag {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.85);
  border: 1px solid currentColor;
  font-size: 11.5px;
  font-weight: 700;
  white-space: nowrap;
}

/* Actor (Realizado Por) Column */
.actor-cell {
  display: flex;
  align-items: center;
  gap: 9px;
  min-width: 175px;
}

.actor-avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: #eef2ff;
  color: #4338ca;
  flex-shrink: 0;
  border: 1px solid #c7d2fe;
}

.actor-avatar.is-system {
  background: #f1f5f9;
  color: #64748b;
  border-color: #cbd5e1;
}

.actor-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.actor-top-line {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.actor-primary {
  font-size: 12.5px;
  color: #0f172a;
  font-weight: 700;
  line-height: 1.2;
}

.actor-fullname {
  font-size: 11.5px;
  color: #64748b;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 190px;
}

.role-badge {
  display: inline-flex;
  align-items: center;
  padding: 2px 7px;
  border-radius: 999px;
  font-size: 10.5px;
  font-weight: 700;
  letter-spacing: 0.2px;
  white-space: nowrap;
}

.role-super-admin {
  background: #eef2ff;
  color: #4338ca;
  border: 1px solid #c7d2fe;
}

.role-supervisor {
  background: #ecfeff;
  color: #0e7490;
  border: 1px solid #a5f3fc;
}

.role-admin {
  background: #f5f3ff;
  color: #6d28d9;
  border: 1px solid #ddd6fe;
}

.role-docente {
  background: #fff7ed;
  color: #c2410c;
  border: 1px solid #fed7aa;
}

.role-alumno {
  background: #eff6ff;
  color: #1d4ed8;
  border: 1px solid #bfdbfe;
}

.role-system {
  background: #f1f5f9;
  color: #475569;
  border: 1px solid #cbd5e1;
}

.action-text {
  font-size: 12px;
  color: #334155;
  letter-spacing: 0.25px;
}

.log-title-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  max-width: 320px;
}

.cell-summary {
  font-size: 11.5px;
  color: #4338ca;
  font-weight: 500;
}

.code-pill {
  font-family: monospace;
  font-size: 12px;
  font-weight: 600;
  background: #f1f5f9;
  padding: 3px 8px;
  border-radius: 6px;
  color: #0f172a;
  white-space: nowrap;
}

.date-cell {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: #475569;
  white-space: nowrap;
}

.inspect-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: 8px;
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #4338ca;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s ease;
  white-space: nowrap;
}

.inspect-btn:hover {
  background: #eef2ff;
  border-color: #a5b4fc;
}

.empty-state-cell {
  padding: 45px 20px;
  text-align: center;
}

.empty-box {
  display: inline-flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}

/* INSPECTION MODAL */
.inspection-modal-card {
  max-width: 840px;
  overflow: hidden;
}

.modal-sub {
  margin: 2px 0 0 0;
  font-size: 12px;
  color: #64748b;
}

.inspection-modal-body {
  padding: 20px 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  max-height: 74vh;
  overflow-y: auto;
  overflow-x: hidden;
}

/* Traceability Banner inside Modal */
.traceability-banner {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  padding: 14px 16px;
  border-radius: 12px;
  background: linear-gradient(135deg, #eef2ff 0%, #f8fafc 100%);
  border: 1px solid #c7d2fe;
  flex-wrap: wrap;
}

.traceability-banner.is-system {
  background: linear-gradient(135deg, #f8fafc 0%, #f1f5f9 100%);
  border-color: #cbd5e1;
}

.traceability-left {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  flex: 1;
  min-width: 240px;
}

.traceability-avatar {
  width: 38px;
  height: 38px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: #4f46e5;
  color: #ffffff;
  flex-shrink: 0;
}

.traceability-avatar.is-system {
  background: #64748b;
}

.traceability-text {
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.traceability-actor-row {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
  font-size: 13px;
}

.traceability-label {
  color: #64748b;
  font-weight: 600;
}

.traceability-name {
  color: #0f172a;
  font-weight: 700;
}

.traceability-handle {
  color: #4338ca;
  font-family: monospace;
  font-size: 12.5px;
  font-weight: 600;
}

.traceability-summary {
  margin: 0;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: #334155;
}

.traceability-timestamp {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px;
  border-radius: 8px;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  font-size: 12px;
  font-weight: 600;
  color: #475569;
  white-space: nowrap;
}

.inspection-subtabs {
  display: flex;
  gap: 8px;
  border-bottom: 1px solid #e2e8f0;
  padding-bottom: 8px;
  flex-wrap: wrap;
}

.subtab-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 14px;
  border-radius: 8px;
  border: 1px solid transparent;
  background: none;
  font-size: 13px;
  font-weight: 600;
  color: #64748b;
  cursor: pointer;
}

.subtab-btn.active {
  background: #eef2ff;
  color: #4338ca;
  border-color: #c7d2fe;
}

.specs-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

@media (max-width: 640px) {
  .specs-grid {
    grid-template-columns: 1fr;
  }
}

.spec-card-item {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 10px 14px;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.spec-label {
  font-size: 11px;
  text-transform: uppercase;
  color: #64748b;
  font-weight: 600;
  letter-spacing: 0.3px;
}

.spec-value {
  font-size: 13.5px;
  color: #0f172a;
  word-break: break-word;
}

.audit-meta-panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.audit-meta-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  padding: 11px 14px;
  background: #f8fafc;
  border-radius: 10px;
  border: 1px solid #e2e8f0;
  font-size: 13px;
  flex-wrap: wrap;
}

.meta-label {
  color: #64748b;
  font-weight: 600;
}

.meta-value {
  color: #0f172a;
}

.json-viewer-container {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.json-actions-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  color: #64748b;
}

.copy-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px;
  border-radius: 6px;
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #334155;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.copy-btn:hover {
  background: #f1f5f9;
}

.json-code-box {
  background: #0f172a;
  color: #38bdf8;
  padding: 14px;
  border-radius: 10px;
  font-family: monospace;
  font-size: 12px;
  line-height: 1.5;
  max-height: 320px;
  overflow-y: auto;
  margin: 0;
}

.modal-footer-actions {
  display: flex;
  justify-content: flex-end;
  padding: 16px 24px;
  border-top: 1px solid #e2e8f0;
}
</style>
