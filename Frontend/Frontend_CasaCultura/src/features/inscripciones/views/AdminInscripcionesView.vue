<script setup>
import { ref, computed } from 'vue'
import {
  ClipboardList,
  Plus,
  Search,
  Download,
  Filter,
  BookOpen,
  Eye,
  Users
} from 'lucide-vue-next'
import { useAdminData } from '../../admin/composables/useAdminData.js'
import { confirmAction } from '../../../composables/useConfirmDialog.js'
import InscripcionStatsBanner from '../components/InscripcionStatsBanner.vue'
import InscripcionTable from '../components/InscripcionTable.vue'
import InscripcionFormModal from '../components/InscripcionFormModal.vue'
import GrupoDetalleModal from '../../talleres/components/GrupoDetalleModal.vue'
import {
  createEnrollment,
  createEnrollmentsBatch,
  deactivateEnrollment,
  deleteEnrollment
} from '../../../services/superAdminService.js'

const { data, showToast, loadAllData, exportToCsv } = useAdminData()

const search = ref('')
const isSaving = ref(false)
const showModal = ref(false)
const registrationStatusFilter = ref('ALL') // 'ALL' | 'ACTIVA' | 'BAJA'
const registrationCourseFilter = ref('ALL')
const quickViewGrupoId = ref('')

// Ver Grupo modal state
const showGroupDetailModal = ref(false)
const selectedGroupIdForDetail = ref(null)
const selectedGroupFallback = ref(null)

const registrationStats = computed(() => {
  const total = data.inscripciones?.length || 0
  const active = (data.inscripciones || []).filter(i => i.estado === 'ACTIVA' || !i.estado).length
  const bajas = (data.inscripciones || []).filter(i => i.estado === 'BAJA').length
  const uniqueStudents = new Set((data.inscripciones || []).map(i => i.alumnoId)).size
  return { total, active, bajas, uniqueStudents }
})

const availableGroupsForQuickView = computed(() => {
  return (data.grupos || []).map(grp => {
    const ofr = (data.ofertas || []).find(o => o.id === grp.ofertaId)
    const crs = ofr ? (data.cursos || []).find(c => c.id === ofr.cursoId) : null
    const tallerNombre = crs?.nombre || grp.curso || 'Taller'
    return {
      id: grp.id,
      label: `${tallerNombre} — ${grp.nombreGrupo}`
    }
  })
})

const filteredInscripciones = computed(() => {
  const q = search.value.trim().toLowerCase()
  const statusF = registrationStatusFilter.value
  const courseF = registrationCourseFilter.value

  let list = (data.inscripciones || []).map(i => {
    const al = (data.alumnos || []).find(a => a.id === i.alumnoId)
    const grp = (data.grupos || []).find(g => g.id === i.grupoId)
    const ofr = grp ? (data.ofertas || []).find(o => o.id === grp.ofertaId) : null
    const crs = ofr ? (data.cursos || []).find(c => c.id === ofr.cursoId) : null

    return {
      ...i,
      alumno: i.alumno || (al ? `${al.nombre} ${al.apellidoPaterno} ${al.apellidoMaterno || ''}`.trim() : 'Alumno'),
      matricula: i.matricula || al?.matricula || '',
      fotoUrl: al?.fotoUrl || i.fotoUrl || '',
      grupo: i.grupo || grp?.nombreGrupo || 'Grupo Cultural',
      taller: crs?.nombre || grp?.curso || '',
      cursoId: crs?.id || ofr?.cursoId || '',
      estado: i.estado || 'ACTIVA',
      fechaInscripcion: i.fechaInscripcion ? i.fechaInscripcion.slice(0, 10) : ''
    }
  })

  if (statusF !== 'ALL') {
    list = list.filter(i => (statusF === 'ACTIVA' ? (i.estado === 'ACTIVA' || !i.estado) : i.estado === statusF))
  }
  if (courseF !== 'ALL') {
    list = list.filter(i => String(i.cursoId) === String(courseF))
  }

  if (q) {
    list = list.filter(i =>
      i.alumno.toLowerCase().includes(q) ||
      i.matricula.toLowerCase().includes(q) ||
      i.grupo.toLowerCase().includes(q) ||
      (i.taller && i.taller.toLowerCase().includes(q))
    )
  }

  return list
})

function openGroupDetailById(grupoId) {
  const id = Number(grupoId)
  if (!id) return
  const grp = (data.grupos || []).find(g => Number(g.id) === id)
  const ofr = grp ? (data.ofertas || []).find(o => o.id === grp.ofertaId) : null
  const crs = ofr ? (data.cursos || []).find(c => c.id === ofr.cursoId) : null
  const cat = grp ? (data.categorias || []).find(c => c.id === grp.categoriaId) : null

  const docentesMap = new Map()
  if (Array.isArray(grp?.docentes)) {
    grp.docentes.forEach(d => {
      if (d?.id) docentesMap.set(d.id, d)
    })
  }
  ;(data.asignacionesDocentes || [])
    .filter(a => Number(a.grupoId) === id && a.activo !== false)
    .forEach(a => {
      if (!a?.docenteId || docentesMap.has(a.docenteId)) return
      const doc = (data.docentes || []).find(d => d.id === a.docenteId)
      docentesMap.set(a.docenteId, {
        id: a.docenteId,
        codigo: doc?.codigo || doc?.codigoEmpleado || '',
        nombreCompleto: doc
          ? `${doc.nombre || ''} ${doc.apellidoPaterno || ''} ${doc.apellidoMaterno || ''}`.trim()
          : (a.docente || a.nombreDocente || 'Docente Asignado'),
        especialidad: doc?.especialidad || '',
        fotoUrl: doc?.fotoUrl || null
      })
    })

  const alumnosList = (data.inscripciones || [])
    .filter(ins => Number(ins.grupoId) === id)
    .map(ins => {
      const al = (data.alumnos || []).find(a => a.id === ins.alumnoId)
      return {
        inscripcionId: ins.id,
        alumnoId: ins.alumnoId,
        matricula: al?.matricula || ins.matricula || '',
        nombreCompleto: al
          ? `${al.nombre || ''} ${al.apellidoPaterno || ''} ${al.apellidoMaterno || ''}`.trim()
          : (ins.alumno || 'Alumno'),
        fotoUrl: al?.fotoUrl || null,
        estado: ins.estado || 'ACTIVA',
        fechaInscripcion: ins.fechaInscripcion || null
      }
    })

  selectedGroupFallback.value = {
    id,
    nombreGrupo: grp?.nombreGrupo || 'Grupo',
    tallerNombre: crs?.nombre || grp?.curso || '',
    cicloTipo: ofr?.tipo || grp?.oferta || '',
    cicloFechaInicio: ofr?.fechaInicio || null,
    cicloFechaFin: ofr?.fechaFin || null,
    categoriaNombre: cat?.nombre || grp?.categoria || 'General',
    edadMinima: cat?.edadMinima ?? null,
    edadMaxima: cat?.edadMaxima ?? null,
    docentes: Array.from(docentesMap.values()),
    horarios: (data.horarios || []).filter(h => Number(h.grupoId) === id),
    alumnos: alumnosList
  }
  selectedGroupIdForDetail.value = id
  showGroupDetailModal.value = true
}

function handleViewGroupFromRow(item) {
  if (item?.grupoId) {
    openGroupDetailById(item.grupoId)
  }
}

function handleQuickViewGroup() {
  if (quickViewGrupoId.value) {
    openGroupDetailById(quickViewGrupoId.value)
  }
}

async function handleCreateEnrollment(payload) {
  isSaving.value = true
  try {
    if (payload.alumnoIds && payload.alumnoIds.length > 1) {
      await createEnrollmentsBatch(payload)
      showToast(`¡Se inscribieron exitosamente ${payload.alumnoIds.length} alumnos al grupo!`)
    } else {
      const alumnoId = payload.alumnoIds ? payload.alumnoIds[0] : payload.alumnoId
      await createEnrollment({ alumnoId, grupoId: payload.grupoId })
      showToast('Inscripción registrada correctamente.')
    }
    showModal.value = false
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al registrar inscripción', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleDeactivateEnrollment(id) {
  const confirmed = await confirmAction({
    title: 'Baja de Inscripción',
    message: '¿Estás seguro de dar de baja esta inscripción?',
    confirmText: 'Dar de baja',
    cancelText: 'Cancelar',
    variant: 'danger'
  })
  if (!confirmed) return
  try {
    await deactivateEnrollment(id)
    showToast('Inscripción dada de baja correctamente.')
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al dar de baja la inscripción', 'error')
  }
}

async function handleDeleteEnrollment(item) {
  const nombre = item.alumno || 'este alumno'
  const confirmed = await confirmAction({
    title: 'Eliminar Inscripción',
    message: `¿Estás seguro de eliminar permanentemente la inscripción de ${nombre}? Se eliminará del grupo y se removerán los registros asociados.`,
    confirmText: 'Eliminar inscripción',
    cancelText: 'Cancelar',
    variant: 'danger'
  })
  if (!confirmed) return
  try {
    await deleteEnrollment(item.id)
    showToast('Inscripción eliminada correctamente.')
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al eliminar la inscripción', 'error')
  }
}

function handleExport() {
  const rows = filteredInscripciones.value.map(i => ({
    ID: i.id,
    Alumno: i.alumno,
    Matricula: i.matricula,
    Grupo: i.grupo,
    Taller: i.taller || '',
    Fecha: i.fechaInscripcion || '',
    Estado: i.estado
  }))
  exportToCsv(rows, 'inscripciones')
}
</script>

<template>
  <div class="feature-view">
    <!-- Header Row -->
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <ClipboardList :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Inscripciones</h1>
          <p>Control de matrículas en grupos</p>
        </div>
      </div>

      <div class="header-actions-group">
        <button class="primary-button" @click="showModal = true">
          <Plus :size="18" />
          Nueva Inscripción
        </button>
      </div>
    </div>

    <!-- Stats Banner -->
    <InscripcionStatsBanner :stats="registrationStats" />

    <!-- Quick Access Bar: Consultar / Ver Grupo -->
    <div v-if="availableGroupsForQuickView.length > 0" class="quick-group-inspector-bar">
      <div class="quick-group-label">
        <Users :size="16" />
        <span>Acceso rápido a grupos:</span>
      </div>
      <div class="quick-group-controls">
        <select v-model="quickViewGrupoId" class="quick-group-select" aria-label="Seleccionar grupo para consultar">
          <option value="">Selecciona un grupo para consultar docentes y alumnos inscritos...</option>
          <option v-for="g in availableGroupsForQuickView" :key="g.id" :value="g.id">
            {{ g.label }}
          </option>
        </select>
        <button
          type="button"
          class="secondary-button small quick-view-btn"
          :disabled="!quickViewGrupoId"
          @click="handleQuickViewGroup"
        >
          <Eye :size="15" />
          <span>Ver Grupo</span>
        </button>
      </div>
    </div>

    <!-- Filters & Actions Toolbar -->
    <div class="module-content-wrapper">
      <div class="filter-actions-bar">
        <div class="search-input-wrapper">
          <Search class="search-icon" :size="18" />
          <input
            v-model="search"
            type="text"
            placeholder="Buscar por alumno, matrícula o grupo..."
            class="search-input"
          />
        </div>

        <div class="filters-group-right">
          <div class="filter-pill-select">
            <Filter :size="15" />
            <select v-model="registrationStatusFilter">
              <option value="ALL">Todas las inscripciones</option>
              <option value="ACTIVA">Solo Activas</option>
              <option value="BAJA">Solo Bajas</option>
            </select>
          </div>

          <div class="filter-pill-select">
            <BookOpen :size="15" />
            <select v-model="registrationCourseFilter">
              <option value="ALL">Todos los Talleres</option>
              <option v-for="c in data.cursos" :key="c.id" :value="c.id">
                {{ c.nombre }}
              </option>
            </select>
          </div>

          <button class="export-button" @click="handleExport">
            <Download :size="16" />
            Exportar Lista
          </button>
        </div>
      </div>

      <!-- Inscripcion Table Component -->
      <InscripcionTable
        :inscripciones="filteredInscripciones"
        @view-group="handleViewGroupFromRow"
        @deactivate="handleDeactivateEnrollment"
        @delete="handleDeleteEnrollment"
      />
    </div>

    <!-- Form Modal Component -->
    <InscripcionFormModal
      :show="showModal"
      :is-saving="isSaving"
      :alumnos="data.alumnos || []"
      :grupos="data.grupos || []"
      :ofertas="data.ofertas || []"
      :cursos="data.cursos || []"
      :categorias="data.categorias || []"
      :docentes="data.docentes || []"
      :asignaciones-docentes="data.asignacionesDocentes || []"
      :horarios="data.horarios || []"
      :inscripciones="data.inscripciones || []"
      @close="showModal = false"
      @save="handleCreateEnrollment"
    />

    <!-- Group Detail Modal ("Ver Grupo") -->
    <GrupoDetalleModal
      :show="showGroupDetailModal"
      :grupo-id="selectedGroupIdForDetail"
      :fallback-data="selectedGroupFallback"
      @close="showGroupDetailModal = false"
    />
  </div>
</template>

<style scoped>
.quick-group-inspector-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 16px;
  padding: 12px 16px;
  border-radius: 12px;
  background: var(--bg-surface, #ffffff);
  border: 1px solid var(--border-subtle, #e2e8f0);
}

.quick-group-label {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.quick-group-controls {
  display: flex;
  align-items: center;
  gap: 10px;
  flex: 1;
  min-width: 260px;
  max-width: 560px;
}

.quick-group-select {
  flex: 1;
  min-width: 0;
  height: 38px;
  padding: 0 12px;
  border-radius: 9px;
  border: 1px solid var(--border-subtle, #cbd5e1);
  background: var(--bg-subtle, #f8fafc);
  color: var(--text-primary, #0f172a);
  font-size: 13px;
  font-family: inherit;
  outline: none;
}

.quick-group-select:focus {
  border-color: var(--accent-primary, #9b2242);
  box-shadow: 0 0 0 3px rgba(155, 34, 66, 0.12);
}

.quick-view-btn {
  flex-shrink: 0;
  white-space: nowrap;
}

:global([data-theme="dark"]) .quick-group-inspector-bar {
  background: rgba(15, 23, 42, 0.72);
  border-color: rgba(148, 163, 184, 0.22);
}

:global([data-theme="dark"]) .quick-group-select {
  background: rgba(30, 41, 59, 0.9);
  border-color: rgba(148, 163, 184, 0.3);
  color: #f8fafc;
}
</style>
