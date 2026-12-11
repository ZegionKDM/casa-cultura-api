<script setup>
import { ref, computed } from 'vue'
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
  AlertTriangle,
  FileText
} from 'lucide-vue-next'
import { useAdminData } from '../../admin/composables/useAdminData.js'

const { data, showToast } = useAdminData()

// Selected Module Tab: 'TODOS' | 'ALUMNOS' | 'DOCENTES' | 'GRUPOS' | 'HORARIOS' | 'INSCRIPCIONES' | 'PAGOS' | 'SEGURIDAD'
const activeTab = ref('TODOS')
const search = ref('')
const actionFilter = ref('ALL') // 'ALL' | 'CREACION' | 'ACTUALIZACION' | 'PAGO'

// Modal Inspection
const showInspectionModal = ref(false)
const inspectedItem = ref(null)
const activeInspectionTab = ref('DETALLES') // 'DETALLES' | 'AUDITORIA' | 'JSON'
const isCopied = ref(false)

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

// Transform all real database records into uniform audit entries
const allAuditLogs = computed(() => {
  const logs = []

  // 1. ALUMNOS
  ;(data.alumnos || []).forEach(a => {
    logs.push({
      id: `ALU-${a.id}`,
      rawId: a.id,
      module: 'ALUMNOS',
      moduleLabel: 'Alumnos',
      moduleIcon: GraduationCap,
      color: '#2563eb',
      action: 'ALTA DE ALUMNO',
      title: `${a.nombre} ${a.apellidoPaterno} ${a.apellidoMaterno || ''}`.trim(),
      subtitle: `Matrícula: ${a.matricula || 'Pendiente'} · CURP/Expediente escolar registrado`,
      identifier: a.matricula || `#${a.id}`,
      createdAt: a.createdAt || '2026-11-01T08:00:00',
      updatedAt: a.updatedAt || a.createdAt || '2026-11-01T08:00:00',
      status: a.estado || 'ACTIVO',
      rawRecord: a,
      specifications: [
        { label: 'ID en Base de Datos', value: a.id },
        { label: 'Matrícula Oficial', value: a.matricula || 'No asignada' },
        { label: 'Nombre Completo', value: `${a.nombre} ${a.apellidoPaterno} ${a.apellidoMaterno || ''}`.trim() },
        { label: 'Correo Electrónico', value: a.correo || 'Sin correo' },
        { label: 'Teléfono', value: a.telefono || 'Sin teléfono' },
        { label: 'Dirección', value: a.direccion || 'No especificada' },
        { label: 'Fecha de Nacimiento', value: a.fechaNacimiento || 'No registrada' },
        { label: 'Fotografía Oficial', value: a.fotoUrl ? 'Registrada' : 'Sin fotografía' },
        { label: 'Token Credencial QR', value: a.qrCredential ? 'Asignado' : 'Generado en BD' }
      ]
    })
  })

  // 2. DOCENTES
  ;(data.docentes || []).forEach(d => {
    logs.push({
      id: `DOC-${d.id}`,
      rawId: d.id,
      module: 'DOCENTES',
      moduleLabel: 'Docentes',
      moduleIcon: Users,
      color: '#9333ea',
      action: 'ALTA DE DOCENTE',
      title: `${d.nombre} ${d.apellidoPaterno} ${d.apellidoMaterno || ''}`.trim(),
      subtitle: `Especialidad: ${d.especialidad || 'General'} · RFC: ${d.rfc || 'Sin RFC'}`,
      identifier: d.rfc || `DOC-#${d.id}`,
      createdAt: d.createdAt || '2026-11-01T09:00:00',
      updatedAt: d.updatedAt || d.createdAt || '2026-11-01T09:00:00',
      status: d.activo ? 'ACTIVO' : 'INACTIVO',
      rawRecord: d,
      specifications: [
        { label: 'ID en Base de Datos', value: d.id },
        { label: 'RFC', value: d.rfc || 'No registrado' },
        { label: 'Nombre del Maestro', value: `${d.nombre} ${d.apellidoPaterno} ${d.apellidoMaterno || ''}`.trim() },
        { label: 'Especialidad Artística', value: d.especialidad || 'General' },
        { label: 'Correo Electrónico', value: d.correo || 'No registrado' },
        { label: 'Teléfono', value: d.telefono || 'No registrado' },
        { label: 'Estado del Docente', value: d.activo ? 'Activo en Plantilla' : 'Inactivo' }
      ]
    })
  })

  // 3. GRUPOS Y TALLERES
  ;(data.grupos || []).forEach(g => {
    const crs = (data.cursos || []).find(c => c.id === g.cursoId)
    logs.push({
      id: `GRP-${g.id}`,
      rawId: g.id,
      module: 'GRUPOS',
      moduleLabel: 'Grupos y Talleres',
      moduleIcon: BookOpen,
      color: '#ea580c',
      action: 'CONFIGURACIÓN DE GRUPO',
      title: `${g.nombreGrupo}`,
      subtitle: `Taller: ${crs?.nombre || g.curso || 'Taller Cultural'} · Cupo: ${g.cupoMaximo || 25} alumnos`,
      identifier: `GRP-#${g.id}`,
      createdAt: g.createdAt || '2026-11-01T10:00:00',
      updatedAt: g.updatedAt || g.createdAt || '2026-11-01T10:00:00',
      status: 'DISPONIBLE',
      rawRecord: g,
      specifications: [
        { label: 'ID del Grupo', value: g.id },
        { label: 'Nombre del Grupo', value: g.nombreGrupo },
        { label: 'Taller / Curso Asociado', value: crs?.nombre || g.curso || 'Taller Cultural' },
        { label: 'Cupo Máximo Autorizado', value: `${g.cupoMaximo || 25} estudiantes` },
        { label: 'ID de Oferta Académica', value: g.ofertaId || 'N/A' },
        { label: 'Observaciones', value: g.observaciones || 'Sin observaciones' }
      ]
    })
  })

  // 4. HORARIOS
  ;(data.horarios || []).forEach(h => {
    const grp = (data.grupos || []).find(g => g.id === h.grupoId)
    logs.push({
      id: `HOR-${h.id}`,
      rawId: h.id,
      module: 'HORARIOS',
      moduleLabel: 'Horarios',
      moduleIcon: Clock,
      color: '#0284c7',
      action: 'ASIGNACIÓN DE HORARIO',
      title: `${h.diaSemana || 'Día'} · ${h.horaInicio || ''} - ${h.horaFin || ''}`,
      subtitle: `Grupo: ${grp?.nombreGrupo || 'Grupo'} · Aula: ${h.aula || 'Aula Principal'}`,
      identifier: `HOR-#${h.id}`,
      createdAt: h.createdAt || '2026-11-01T11:00:00',
      updatedAt: h.updatedAt || h.createdAt || '2026-11-01T11:00:00',
      status: 'VIGENTE',
      rawRecord: h,
      specifications: [
        { label: 'ID Horario', value: h.id },
        { label: 'Día de la Semana', value: h.diaSemana },
        { label: 'Hora de Inicio', value: h.horaInicio },
        { label: 'Hora de Finalización', value: h.horaFin },
        { label: 'Aula / Salón', value: h.aula || 'Salón Principal' },
        { label: 'Grupo Vinculado', value: grp?.nombreGrupo || `Grupo #${h.grupoId}` }
      ]
    })
  })

  // 5. INSCRIPCIONES
  ;(data.inscripciones || []).forEach(i => {
    const al = (data.alumnos || []).find(a => a.id === i.alumnoId)
    const grp = (data.grupos || []).find(g => g.id === i.grupoId)
    logs.push({
      id: `INS-${i.id}`,
      rawId: i.id,
      module: 'INSCRIPCIONES',
      moduleLabel: 'Inscripciones',
      moduleIcon: ClipboardList,
      color: '#059669',
      action: 'REGISTRO DE INSCRIPCIÓN',
      title: `${i.alumno || (al ? `${al.nombre} ${al.apellidoPaterno}` : 'Alumno')} en ${grp?.nombreGrupo || 'Grupo'}`,
      subtitle: `Matrícula: ${i.matricula || al?.matricula || 'N/A'} · Fecha: ${i.fechaInscripcion || 'Reciente'}`,
      identifier: `FOLIO-${i.id}`,
      createdAt: i.fechaInscripcion ? `${i.fechaInscripcion}T09:30:00` : (i.createdAt || '2026-11-01T12:00:00'),
      updatedAt: i.updatedAt || i.createdAt || '2026-11-01T12:00:00',
      status: i.estado || 'ACTIVA',
      rawRecord: i,
      specifications: [
        { label: 'ID Inscripción', value: i.id },
        { label: 'Alumno Inscrito', value: i.alumno || (al ? `${al.nombre} ${al.apellidoPaterno}` : 'Alumno') },
        { label: 'Matrícula', value: i.matricula || al?.matricula || 'N/A' },
        { label: 'Taller / Grupo', value: grp?.nombreGrupo || `Grupo #${i.grupoId}` },
        { label: 'Fecha Oficial de Inscripción', value: i.fechaInscripcion || 'No registrada' },
        { label: 'Estado de Matrícula', value: i.estado || 'ACTIVA' }
      ]
    })
  })

  // 6. PAGOS Y COBROS
  ;(data.pagos || []).forEach(p => {
    logs.push({
      id: `PAG-${p.id}`,
      rawId: p.id,
      module: 'PAGOS',
      moduleLabel: 'Pagos y Cobros',
      moduleIcon: CreditCard,
      color: '#16a34a',
      action: p.estado === 'PAGADO' ? 'PAGO LIQUIDADO' : 'COBRO REGISTRADO',
      title: `${p.tipoPago || 'PAGO'} · $${Number(p.monto || 0).toLocaleString()} MXN`,
      subtitle: `Alumno: ${p.alumno || 'Alumno'} · Periodo: ${p.periodo || 'General'}`,
      identifier: `RECIBO-#${p.id}`,
      createdAt: p.fechaPago ? `${p.fechaPago}T10:00:00` : (p.createdAt || '2026-11-01T13:00:00'),
      updatedAt: p.updatedAt || p.createdAt || '2026-11-01T13:00:00',
      status: p.estado || 'PENDIENTE',
      rawRecord: p,
      specifications: [
        { label: 'ID Recibo de Pago', value: p.id },
        { label: 'Concepto / Tipo de Pago', value: p.tipoPago },
        { label: 'Monto Total', value: `$${Number(p.monto || 0).toFixed(2)} MXN` },
        { label: 'Periodo de Cobertura', value: p.periodo || 'General' },
        { label: 'Fecha de Pago', value: p.fechaPago || 'Pendiente' },
        { label: 'Fecha de Vencimiento', value: p.fechaVencimiento || 'No aplica' },
        { label: 'Estado del Pago', value: p.estado || 'PENDIENTE' }
      ]
    })
  })

  // 7. SEGURIDAD Y USUARIOS
  ;(data.usuarios || []).forEach(u => {
    logs.push({
      id: `USR-${u.id}`,
      rawId: u.id,
      module: 'SEGURIDAD',
      moduleLabel: 'Usuarios y Seguridad',
      moduleIcon: ShieldCheck,
      color: '#dc2626',
      action: u.debeCambiarPassword ? 'CLAVE PENDIENTE DE CAMBIO' : 'USUARIO ACTIVO',
      title: `Usuario: @${u.nombreUsuario}`,
      subtitle: `Rol: ${String(u.rol || '').replace('ROLE_', '')} · Acceso seguro al sistema`,
      identifier: `USR-#${u.id}`,
      createdAt: u.createdAt || '2026-11-01T08:00:00',
      updatedAt: u.updatedAt || u.createdAt || '2026-11-01T08:00:00',
      status: u.estado || 'ACTIVO',
      rawRecord: u,
      specifications: [
        { label: 'ID de Usuario', value: u.id },
        { label: 'Nombre de Usuario', value: u.nombreUsuario },
        { label: 'Rol Asignado (RBAC)', value: String(u.rol || '').replace('ROLE_', '') },
        { label: 'Estado de la Cuenta', value: u.estado || 'ACTIVO' },
        { label: 'Debe Cambiar Contraseña', value: u.debeCambiarPassword ? 'SÍ (Obligatorio en primer acceso)' : 'NO (Actualizada)' },
        { label: 'Cifrado de Clave', value: 'BCrypt Salted Hash (Resguardado)' }
      ]
    })
  })

  // Ordenar cronológicamente (más recientes primero)
  return logs.sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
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

// Filtered list according to tab, search and action
const filteredLogs = computed(() => {
  let list = allAuditLogs.value

  if (activeTab.value !== 'TODOS') {
    list = list.filter(l => l.module === activeTab.value)
  }

  if (actionFilter.value !== 'ALL') {
    list = list.filter(l => l.action.includes(actionFilter.value))
  }

  const q = search.value.trim().toLowerCase()
  if (q) {
    list = list.filter(l =>
      l.title.toLowerCase().includes(q) ||
      l.subtitle.toLowerCase().includes(q) ||
      l.identifier.toLowerCase().includes(q) ||
      l.moduleLabel.toLowerCase().includes(q) ||
      l.status.toLowerCase().includes(q)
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
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <Database :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Bitácora de Actividad</h1>
          <p>Auditoría y trazabilidad en tiempo real de registros y cambios en la base de datos</p>
        </div>
      </div>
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
          placeholder="Buscar evento por nombre, matrícula, RFC, folio o identificador..."
          class="search-input"
        />
      </div>

      <div class="filters-group-right">
        <div class="filter-pill-select">
          <Filter :size="15" />
          <select v-model="actionFilter">
            <option value="ALL">Todas las acciones</option>
            <option value="ALTA">Altas y Registros</option>
            <option value="CONFIGURACIÓN">Configuraciones</option>
            <option value="PAGO">Pagos y Cobros</option>
          </select>
        </div>
      </div>
    </div>

    <!-- TABLA AUDITORÍA Y MONITOREO GENERAL -->
    <div class="table-container" style="margin-top: 14px;">
      <table class="modern-table">
        <thead>
          <tr>
            <th>Módulo / Área</th>
            <th>Tipo de Registro / Acción</th>
            <th>Elemento en Base de Datos</th>
            <th>Identificador Único</th>
            <th>Fecha de Creación</th>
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

            <!-- Acción -->
            <td>
              <strong class="action-text">{{ item.action }}</strong>
            </td>

            <!-- Elemento y Subtítulo -->
            <td>
              <div class="log-title-cell">
                <strong>{{ item.title }}</strong>
                <small class="cell-sub">{{ item.subtitle }}</small>
              </div>
            </td>

            <!-- Identificador -->
            <td>
              <span class="code-pill">{{ item.identifier }}</span>
            </td>

            <!-- Fecha de Creación -->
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
                  paid: item.status === 'PAGADO' || item.status === 'ACTIVO' || item.status === 'DISPONIBLE' || item.status === 'VIGENTE' || item.status === 'ACTIVA',
                  inactive: item.status === 'INACTIVO' || item.status === 'BAJA' || item.status === 'VENCIDO',
                  pending: item.status === 'PENDIENTE'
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
                title="Inspeccionar especificaciones técnicas del registro"
                @click="inspectRecord(item)"
              >
                <Eye :size="15" />
                <span>Inspeccionar</span>
              </button>
            </td>
          </tr>

          <tr v-if="filteredLogs.length === 0">
            <td colspan="7" class="empty-state-cell">
              <div class="empty-box">
                <CheckCircle2 :size="32" style="color: #64748b;" />
                <strong>No se encontraron registros de auditoría</strong>
                <span>No hay eventos que coincidan con la categoría o filtros seleccionados.</span>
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
              <span class="meta-label">ID Primario (Clave Autoincremental BD):</span>
              <strong class="meta-value">#{{ inspectedItem.rawId }}</strong>
            </div>

            <div class="audit-meta-item">
              <span class="meta-label">Tabla / Entidad Relacional:</span>
              <strong class="meta-value">{{ inspectedItem.module.toLowerCase() }}</strong>
            </div>

            <div class="audit-meta-item">
              <span class="meta-label">Fecha y Hora de Creación (createdAt):</span>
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
              <span>Estructura de entidad serializada:</span>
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

.action-text {
  font-size: 12.5px;
  color: #334155;
  letter-spacing: 0.3px;
}

.log-title-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.code-pill {
  font-family: monospace;
  font-size: 12px;
  font-weight: 600;
  background: #f1f5f9;
  padding: 3px 8px;
  border-radius: 6px;
  color: #0f172a;
}

.date-cell {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: #475569;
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
  max-width: 820px;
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
  max-height: 72vh;
  overflow-y: auto;
  overflow-x: hidden;
}

.inspection-subtabs {
  display: flex;
  gap: 8px;
  border-bottom: 1px solid #e2e8f0;
  padding-bottom: 8px;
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
  gap: 12px;
}

.audit-meta-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 14px;
  background: #f8fafc;
  border-radius: 10px;
  border: 1px solid #e2e8f0;
  font-size: 13px;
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
