<script setup>
import { ref, computed } from 'vue'
import {
  BookOpen,
  Tag,
  Plus,
  Search
} from 'lucide-vue-next'
import { useAdminData } from '../../admin/composables/useAdminData.js'
import { confirmAction } from '../../../composables/useConfirmDialog.js'
import TallerStatsBanner from '../components/TallerStatsBanner.vue'
import TallerTreeView from '../components/TallerTreeView.vue'
import TallerWizardModal from '../components/TallerWizardModal.vue'
import DirectGroupModal from '../components/DirectGroupModal.vue'
import ScheduleGroupModal from '../components/ScheduleGroupModal.vue'
import AssignTeacherGroupModal from '../components/AssignTeacherGroupModal.vue'
import CategoriaModal from '../components/CategoriaModal.vue'
import CursoEditModal from '../components/CursoEditModal.vue'
import GrupoDetalleModal from '../components/GrupoDetalleModal.vue'
import {
  createCourse,
  updateCourse,
  createOffer,
  updateOffer,
  createGroup,
  updateGroup,
  createSchedule,
  createSchedulesBatch,
  updateSchedule,
  deleteSchedule,
  syncGroupTeachers,
  createAgeCategory,
  updateAgeCategory,
  deleteAgeCategory
} from '../../../services/superAdminService.js'
import { formatAgeCategoryLabel } from '../../../utils/mediaUrl.js'

const { data, showToast, loadAllData } = useAdminData()

const search = ref('')
const isSaving = ref(false)
const treeViewRef = ref(null)

// Modals state
const showWizardModal = ref(false)
const showGroupModal = ref(false)
const groupModalMode = ref('create')
const selectedCourseForGroup = ref(null)
const selectedGroupForEdit = ref(null)

const showScheduleModal = ref(false)
const scheduleModalMode = ref('create')
const editingSchedule = ref(null)
const selectedGroupForSchedule = ref(null)
const selectedCourseNameForSchedule = ref('')

const showAssignModal = ref(false)
const selectedGroupForAssign = ref(null)
const selectedCourseNameForAssign = ref('')

const showGroupDetailModal = ref(false)
const selectedGroupIdForDetail = ref(null)
const selectedGroupFallback = ref(null)

const showCategoryModal = ref(false)
const showEditCourseModal = ref(false)
const selectedCourseForEdit = ref(null)

// Quick stats for workshops view
const workshopStats = computed(() => {
  const totalCourses = data.cursos?.length || 0
  const totalGroups = data.grupos?.length || 0
  const teacherIds = new Set((data.asignacionesDocentes || []).filter(a => a.activo !== false).map(a => a.docenteId))
  ;(data.grupos || []).forEach(g => {
    ;(g.docenteIds || []).forEach(id => teacherIds.add(id))
  })
  const assignedTeachersCount = teacherIds.size
  const totalStudents = data.inscripciones?.length || 0
  return { totalCourses, totalGroups, assignedTeachersCount, totalStudents }
})

// Hierarchical structure computed
const workshopsWithHierarchy = computed(() => {
  const q = search.value.trim().toLowerCase()

  return (data.cursos || []).map(curso => {
    const ofertas = (data.ofertas || []).filter(o => o.cursoId === curso.id || o.curso === curso.nombre)
    const ofertaIds = new Set(ofertas.map(o => o.id))

    const grupos = (data.grupos || []).filter(g =>
      (g.ofertaId && ofertaIds.has(g.ofertaId)) ||
      g.cursoId === curso.id ||
      g.nombreCurso === curso.nombre ||
      g.curso === curso.nombre
    ).map(grupo => {
      const categoria = (data.categorias || []).find(c => c.id === grupo.categoriaId) || { nombre: grupo.categoria || 'General' }

      const asignacionesGrupo = (data.asignacionesDocentes || [])
        .filter(a => a.grupoId === grupo.id && a.activo !== false)
        .sort((a, b) => b.id - a.id)

      const docentesMap = new Map()

      if (Array.isArray(grupo.docentes)) {
        grupo.docentes.forEach(docSummary => {
          if (!docSummary?.id) return
          const fullDoc = (data.docentes || []).find(d => d.id === docSummary.id)
          docentesMap.set(docSummary.id, fullDoc || {
            id: docSummary.id,
            nombre: docSummary.nombreCompleto || 'Docente Asignado',
            nombreCompleto: docSummary.nombreCompleto,
            especialidad: docSummary.especialidad || 'Docente de Taller'
          })
        })
      }

      asignacionesGrupo.forEach(asig => {
        if (!asig?.docenteId || docentesMap.has(asig.docenteId)) return
        const fullDoc = (data.docentes || []).find(d => d.id === asig.docenteId)
        docentesMap.set(asig.docenteId, fullDoc || {
          id: asig.docenteId,
          nombre: asig.docente || asig.nombreDocente || 'Docente Asignado',
          nombreCompleto: asig.docente || asig.nombreDocente || 'Docente Asignado'
        })
      })

      const docentesAsignados = Array.from(docentesMap.values())
      const asignacion = asignacionesGrupo[0] || null
      const docente = docentesAsignados[0] || null

      const dayOrder = { MONDAY: 1, TUESDAY: 2, WEDNESDAY: 3, THURSDAY: 4, FRIDAY: 5, SATURDAY: 6, SUNDAY: 7 }
      const horarios = (data.horarios || [])
        .filter(h => h.grupoId === grupo.id)
        .sort((a, b) => {
          const da = dayOrder[String(a.dia || '').toUpperCase()] || 99
          const db = dayOrder[String(b.dia || '').toUpperCase()] || 99
          if (da !== db) return da - db
          return String(a.horaInicio || '').localeCompare(String(b.horaInicio || ''))
        })
      const inscritos = (data.inscripciones || []).filter(i => i.grupoId === grupo.id)

      return {
        ...grupo,
        categoriaObj: categoria,
        categoriaNombre: formatAgeCategoryLabel(categoria) || 'General',
        docenteAsignado: docente,
        docentesAsignados,
        asignacionActual: asignacion,
        horariosList: horarios,
        totalInscritos: inscritos.length,
        inscripcionesList: inscritos
      }
    })

    const totalAlumnos = grupos.reduce((acc, g) => acc + g.totalInscritos, 0)
    const ofertaActual = ofertas[ofertas.length - 1] || null

    return {
      ...curso,
      ofertas,
      ofertaActual,
      grupos,
      totalGrupos: grupos.length,
      totalAlumnos
    }
  }).filter(c => {
    if (!q) return true
    const matchCourse = c.nombre.toLowerCase().includes(q)
    const matchGroup = c.grupos.some(g =>
      g.nombreGrupo?.toLowerCase().includes(q) ||
      g.categoriaNombre?.toLowerCase().includes(q) ||
      (g.docentesAsignados || []).some(doc =>
        `${doc.nombre || ''} ${doc.apellidoPaterno || ''} ${doc.apellidoMaterno || ''} ${doc.nombreCompleto || ''}`
          .toLowerCase()
          .includes(q)
      )
    )
    return matchCourse || matchGroup
  })
})

function expandAll() {
  if (treeViewRef.value) treeViewRef.value.expandAll()
}

function collapseAll() {
  if (treeViewRef.value) treeViewRef.value.collapseAll()
}

// Modal open handlers
function openAddGroup(course) {
  groupModalMode.value = 'create'
  selectedCourseForGroup.value = course
  selectedGroupForEdit.value = null
  showGroupModal.value = true
}

function openEditGroup(group, course) {
  groupModalMode.value = 'edit'
  selectedCourseForGroup.value = course
  selectedGroupForEdit.value = group
  showGroupModal.value = true
}

function openGroupDetail(group, course) {
  const oferta = (course?.ofertas || []).find(o => o.id === group.ofertaId) || course?.ofertaActual || null
  const alumnosFallback = (group.inscripcionesList || []).map(ins => {
    const alumno = (data.alumnos || []).find(a => a.id === ins.alumnoId)
    return {
      inscripcionId: ins.id,
      alumnoId: ins.alumnoId,
      matricula: alumno?.matricula || ins.matricula || '',
      nombreCompleto: alumno
        ? `${alumno.nombre || ''} ${alumno.apellidoPaterno || ''} ${alumno.apellidoMaterno || ''}`.trim()
        : (ins.alumno || ins.nombreAlumno || 'Alumno'),
      fotoUrl: alumno?.fotoUrl || null,
      estado: ins.estado || 'ACTIVA',
      fechaInscripcion: ins.fechaInscripcion || null
    }
  })

  selectedGroupFallback.value = {
    id: group.id,
    nombreGrupo: group.nombreGrupo,
    tallerNombre: course?.nombre || group.curso || '',
    cicloTipo: oferta?.tipo || group.oferta || '',
    cicloFechaInicio: oferta?.fechaInicio || null,
    cicloFechaFin: oferta?.fechaFin || null,
    categoriaNombre: group.categoriaObj?.nombre || group.categoria || 'General',
    edadMinima: group.categoriaObj?.edadMinima ?? null,
    edadMaxima: group.categoriaObj?.edadMaxima ?? null,
    docentes: (group.docentesAsignados || []).map(d => ({
      id: d.id,
      codigo: d.codigo || d.codigoEmpleado || '',
      nombreCompleto: d.nombreCompleto || `${d.nombre || ''} ${d.apellidoPaterno || ''} ${d.apellidoMaterno || ''}`.trim(),
      especialidad: d.especialidad || '',
      fotoUrl: d.fotoUrl || null
    })),
    horarios: group.horariosList || [],
    alumnos: alumnosFallback
  }
  selectedGroupIdForDetail.value = group.id
  showGroupDetailModal.value = true
}

function openEditCourse(course) {
  selectedCourseForEdit.value = course
  showEditCourseModal.value = true
}

function openAddSchedule(group, courseName) {
  scheduleModalMode.value = 'create'
  editingSchedule.value = null
  selectedGroupForSchedule.value = group
  selectedCourseNameForSchedule.value = courseName
  showScheduleModal.value = true
}

function openEditSchedule(schedule, group, courseName) {
  scheduleModalMode.value = 'edit'
  editingSchedule.value = { ...schedule }
  selectedGroupForSchedule.value = group
  selectedCourseNameForSchedule.value = courseName
  showScheduleModal.value = true
}

function openAssignTeacher(group, courseName) {
  selectedGroupForAssign.value = group
  selectedCourseNameForAssign.value = courseName
  showAssignModal.value = true
}

// Form submit handlers
async function handleCreateFullWorkshop(payload) {
  isSaving.value = true
  try {
    const createdCourse = await createCourse({ nombre: payload.nombreCurso.trim() })
    const courseId = createdCourse.id || createdCourse.data?.id

    const createdOffer = await createOffer({
      cursoId: Number(courseId),
      tipo: payload.tipoOferta.trim(),
      fechaInicio: payload.fechaInicio,
      fechaFin: payload.fechaFin,
      cobraInscripcion: payload.cobraInscripcion !== undefined ? Boolean(payload.cobraInscripcion) : true,
      costoInscripcion: payload.cobraInscripcion === false ? 0 : Number(payload.costoInscripcion ?? 300),
      costoMensualidad: Number(payload.costoMensualidad ?? 200)
    })
    const offerId = createdOffer.id || createdOffer.data?.id

    if (payload.crearGrupoInicial) {
      const docenteIds = Array.isArray(payload.docenteIds)
        ? payload.docenteIds.map(Number).filter(Boolean)
        : (payload.docenteId ? [Number(payload.docenteId)] : [])

      const createdGroup = await createGroup({
        ofertaId: Number(offerId),
        categoriaId: Number(payload.categoriaId),
        nombreGrupo: payload.nombreGrupo.trim(),
        docenteIds
      })
      const groupId = createdGroup.id || createdGroup.data?.id

      if (docenteIds.length > 0 && (payload.fechaInicio || payload.fechaFin)) {
        await syncGroupTeachers(Number(groupId), {
          docenteIds,
          fechaInicio: payload.fechaInicio,
          fechaFin: payload.fechaFin || null
        })
      }

      if (payload.slots && payload.slots.length > 0) {
        const slotsPayload = payload.slots.map(s => ({
          dias: s.dias,
          horaInicio: s.horaInicio.length === 5 ? `${s.horaInicio}:00` : s.horaInicio,
          horaFin: s.horaFin.length === 5 ? `${s.horaFin}:00` : s.horaFin
        }))
        await createSchedulesBatch({
          grupoId: Number(groupId),
          slots: slotsPayload
        })
      } else if (payload.dia && payload.horaInicio && payload.horaFin) {
        await createSchedule({
          grupoId: Number(groupId),
          dia: payload.dia,
          horaInicio: payload.horaInicio.length === 5 ? `${payload.horaInicio}:00` : payload.horaInicio,
          horaFin: payload.horaFin.length === 5 ? `${payload.horaFin}:00` : payload.horaFin
        })
      }
    }
    showToast('¡Taller cultural y grupo estructurados exitosamente!')
    showWizardModal.value = false
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al estructurar taller', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleSaveDirectGroup(payload) {
  isSaving.value = true
  try {
    const docenteIds = Array.isArray(payload.docenteIds)
      ? payload.docenteIds.map(Number).filter(Boolean)
      : (payload.docenteId ? [Number(payload.docenteId)] : [])

    if (payload.mode === 'edit' && payload.grupoId) {
      await updateGroup(Number(payload.grupoId), {
        ofertaId: Number(payload.ofertaId),
        categoriaId: Number(payload.categoriaId),
        nombreGrupo: payload.nombreGrupo.trim(),
        docenteIds
      })
      showToast('¡Grupo y docentes actualizados correctamente!')
      showGroupModal.value = false
      await loadAllData(true)
      return
    }

    let ofertaId = payload.ofertaId
    if (!ofertaId) {
      const newOff = await createOffer({
        cursoId: Number(payload.cursoId),
        tipo: `SEMESTRAL ${new Date().getFullYear()}-1`,
        fechaInicio: new Date().toISOString().slice(0, 10),
        fechaFin: new Date(new Date().setMonth(new Date().getMonth() + 5)).toISOString().slice(0, 10)
      })
      ofertaId = newOff.id || newOff.data?.id
    }

    const createdGroup = await createGroup({
      ofertaId: Number(ofertaId),
      categoriaId: Number(payload.categoriaId),
      nombreGrupo: payload.nombreGrupo.trim(),
      docenteIds
    })
    const groupId = createdGroup.id || createdGroup.data?.id

    if (payload.agregarHorarioInicial) {
      if (payload.slots && payload.slots.length > 0) {
        const slotsPayload = payload.slots.map(s => ({
          dias: s.dias,
          horaInicio: s.horaInicio.length === 5 ? `${s.horaInicio}:00` : s.horaInicio,
          horaFin: s.horaFin.length === 5 ? `${s.horaFin}:00` : s.horaFin
        }))
        await createSchedulesBatch({
          grupoId: Number(groupId),
          slots: slotsPayload
        })
      } else if (payload.dia && payload.horaInicio && payload.horaFin) {
        await createSchedule({
          grupoId: Number(groupId),
          dia: payload.dia,
          horaInicio: payload.horaInicio.length === 5 ? `${payload.horaInicio}:00` : payload.horaInicio,
          horaFin: payload.horaFin.length === 5 ? `${payload.horaFin}:00` : payload.horaFin
        })
      }
    }

    showToast('¡Nuevo grupo agregado con éxito al taller!')
    showGroupModal.value = false
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al guardar grupo', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleSaveScheduleBatch({ grupoId, slots }) {
  isSaving.value = true
  try {
    const slotsPayload = slots.map(s => ({
      dias: s.dias,
      horaInicio: s.horaInicio.length === 5 ? `${s.horaInicio}:00` : s.horaInicio,
      horaFin: s.horaFin.length === 5 ? `${s.horaFin}:00` : s.horaFin
    }))
    const created = await createSchedulesBatch({
      grupoId: Number(grupoId),
      slots: slotsPayload
    })
    const count = Array.isArray(created) ? created.length : 1
    showToast(`¡Se asignaron exitosamente ${count} horario(s) al grupo!`)
    showScheduleModal.value = false
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al programar horarios', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleUpdateSchedule({ id, grupoId, dia, horaInicio, horaFin }) {
  isSaving.value = true
  try {
    await updateSchedule(Number(id), {
      grupoId: Number(grupoId),
      dia,
      horaInicio: horaInicio.length === 5 ? `${horaInicio}:00` : horaInicio,
      horaFin: horaFin.length === 5 ? `${horaFin}:00` : horaFin
    })
    showToast('Horario actualizado correctamente.')
    showScheduleModal.value = false
    editingSchedule.value = null
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al actualizar el horario', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleDeleteSchedule(sched, group, courseName) {
  const dayNames = {
    MONDAY: 'Lunes',
    TUESDAY: 'Martes',
    WEDNESDAY: 'Miércoles',
    THURSDAY: 'Jueves',
    FRIDAY: 'Viernes',
    SATURDAY: 'Sábado',
    SUNDAY: 'Domingo'
  }
  const diaLabel = dayNames[String(sched?.dia || '').toUpperCase()] || sched?.dia || ''
  const rango = `${String(sched?.horaInicio || '').substring(0, 5)} - ${String(sched?.horaFin || '').substring(0, 5)}`
  const groupLabel = group?.nombreGrupo || 'este grupo'
  const confirmed = await confirmAction({
    title: 'Eliminar Horario',
    message: `¿Estás seguro de eliminar el horario "${diaLabel} ${rango}" del grupo "${groupLabel}"${courseName ? ` (${courseName})` : ''}?`,
    confirmText: 'Eliminar horario',
    cancelText: 'Cancelar',
    variant: 'danger'
  })
  if (!confirmed) return

  isSaving.value = true
  try {
    await deleteSchedule(Number(sched.id))
    showToast('Horario eliminado correctamente.')
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al eliminar el horario', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleAssignTeacherToGroup(payload) {
  isSaving.value = true
  try {
    await syncGroupTeachers(Number(payload.grupoId), {
      docenteIds: payload.docenteIds || [],
      fechaInicio: payload.fechaInicio,
      fechaFin: payload.fechaFin || null
    })
    const count = (payload.docenteIds || []).length
    showToast(count > 0 ? `Equipo docente actualizado (${count} docente${count === 1 ? '' : 's'} asignado${count === 1 ? '' : 's'}).` : 'Se removieron los docentes del grupo.')
    showAssignModal.value = false
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al actualizar docentes del grupo', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleCreateAgeCategory(payload) {
  isSaving.value = true
  try {
    await createAgeCategory(payload)
    showToast('Nueva categoría de edad registrada.')
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al crear categoría', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleUpdateAgeCategory(payload) {
  isSaving.value = true
  try {
    await updateAgeCategory(payload.id, {
      nombre: payload.nombre,
      edadMinima: payload.edadMinima,
      edadMaxima: payload.edadMaxima
    })
    showToast('Categoría de edad actualizada correctamente.')
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al actualizar categoría de edad', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleDeleteAgeCategory(category) {
  isSaving.value = true
  try {
    await deleteAgeCategory(category.id)
    showToast(`Categoría "${category.nombre}" eliminada correctamente.`)
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'No se puede eliminar la categoría porque está en uso.', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleUpdateCourseCharacteristics(payload) {
  isSaving.value = true
  try {
    await updateCourse(payload.id, { nombre: payload.nombre })

    if (payload.tipoOferta && payload.fechaInicio && payload.fechaFin) {
      const offerPayload = {
        cursoId: Number(payload.id),
        tipo: payload.tipoOferta,
        fechaInicio: payload.fechaInicio,
        fechaFin: payload.fechaFin,
        cobraInscripcion: Boolean(payload.cobraInscripcion),
        costoInscripcion: payload.cobraInscripcion ? Number(payload.costoInscripcion) : 0,
        costoMensualidad: Number(payload.costoMensualidad)
      }
      if (payload.ofertaId) {
        await updateOffer(payload.ofertaId, offerPayload)
      } else {
        await createOffer(offerPayload)
      }
    }

    showToast('¡Características del taller actualizadas exitosamente!')
    showEditCourseModal.value = false
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al actualizar taller', 'error')
  } finally {
    isSaving.value = false
  }
}
</script>

<template>
  <div class="feature-view">
    <!-- Header Row -->
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <BookOpen :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Talleres</h1>
          <p>Cursos y talleres culturales ofertados</p>
        </div>
      </div>

      <div class="header-actions-group">
        <button class="secondary-button" @click="showCategoryModal = true">
          <Tag :size="16" />
          Categorías de Edad
        </button>

        <button class="primary-button" @click="showWizardModal = true">
          <Plus :size="18" />
          Nuevo Taller Cultural
        </button>
      </div>
    </div>

    <!-- Quick Stats Banner Component -->
    <TallerStatsBanner :stats="workshopStats" />

    <!-- Toolbar with Search and Expand Controls -->
    <div class="toolbar ws-toolbar">
      <div class="search-box ws-search">
        <Search :size="18" />
        <input
          v-model="search"
          type="text"
          placeholder="Buscar taller, grupo, categoría de edad, docente..."
        />
      </div>

      <div class="ws-expand-controls">
        <button class="secondary-button small" @click="expandAll">
          Expandir Todo
        </button>
        <button class="secondary-button small" @click="collapseAll">
          Colapsar Todo
        </button>
      </div>
    </div>

    <!-- Hierarchical Tree View Component -->
    <TallerTreeView
      ref="treeViewRef"
      :courses="workshopsWithHierarchy"
      @add-group="openAddGroup"
      @edit-group="openEditGroup"
      @view-group="openGroupDetail"
      @edit-course="openEditCourse"
      @add-schedule="openAddSchedule"
      @edit-schedule="openEditSchedule"
      @delete-schedule="handleDeleteSchedule"
      @assign-teacher="openAssignTeacher"
    />

    <!-- Wizard Modal Component -->
    <TallerWizardModal
      :show="showWizardModal"
      :is-saving="isSaving"
      :categorias="data.categorias || []"
      :docentes="data.docentes || []"
      @close="showWizardModal = false"
      @save="handleCreateFullWorkshop"
    />

    <!-- Direct Group Modal Component (Create & Edit) -->
    <DirectGroupModal
      :show="showGroupModal"
      :mode="groupModalMode"
      :is-saving="isSaving"
      :course="selectedCourseForGroup"
      :group="selectedGroupForEdit"
      :categorias="data.categorias || []"
      :docentes="data.docentes || []"
      @close="showGroupModal = false"
      @save="handleSaveDirectGroup"
    />

    <!-- Schedule Group Modal Component (Create & Edit) -->
    <ScheduleGroupModal
      :show="showScheduleModal"
      :mode="scheduleModalMode"
      :editing-schedule="editingSchedule"
      :is-saving="isSaving"
      :group="selectedGroupForSchedule"
      :course-name="selectedCourseNameForSchedule"
      :docentes="data.docentes || []"
      :asignaciones-docentes="data.asignacionesDocentes || []"
      :horarios="data.horarios || []"
      :grupos="data.grupos || []"
      @close="showScheduleModal = false; editingSchedule = null"
      @save="handleSaveScheduleBatch"
      @update="handleUpdateSchedule"
    />

    <!-- Assign Teacher Group Modal Component (Multiple Teachers) -->
    <AssignTeacherGroupModal
      :show="showAssignModal"
      :is-saving="isSaving"
      :group="selectedGroupForAssign"
      :course-name="selectedCourseNameForAssign"
      :docentes="data.docentes || []"
      @close="showAssignModal = false"
      @save="handleAssignTeacherToGroup"
    />

    <!-- Group Detail Modal Component ("Ver Grupo") -->
    <GrupoDetalleModal
      :show="showGroupDetailModal"
      :grupo-id="selectedGroupIdForDetail"
      :fallback-data="selectedGroupFallback"
      @close="showGroupDetailModal = false"
    />

    <!-- Age Category Modal Component -->
    <CategoriaModal
      :show="showCategoryModal"
      :is-saving="isSaving"
      :categorias="data.categorias || []"
      @close="showCategoryModal = false"
      @create="handleCreateAgeCategory"
      @update="handleUpdateAgeCategory"
      @delete="handleDeleteAgeCategory"
    />

    <!-- Course Edit Modal Component -->
    <CursoEditModal
      :show="showEditCourseModal"
      :is-saving="isSaving"
      :course="selectedCourseForEdit"
      @close="showEditCourseModal = false"
      @save="handleUpdateCourseCharacteristics"
    />
  </div>
</template>
