<script setup>
import { ref, watch } from 'vue'
import {
  BookOpen,
  Calendar,
  Plus,
  Pencil,
  ChevronDown,
  ChevronUp,
  Tag,
  Clock,
  GraduationCap,
  AlertCircle,
  FolderPlus,
  Eye,
  Trash2
} from 'lucide-vue-next'

const props = defineProps({
  courses: {
    type: Array,
    required: true
  }
})

const emit = defineEmits([
  'add-group',
  'edit-group',
  'view-group',
  'edit-course',
  'add-schedule',
  'edit-schedule',
  'delete-schedule',
  'assign-teacher'
])

const expandedWorkshops = ref(new Set())

watch(
  () => props.courses,
  (newCourses) => {
    if (newCourses && newCourses.length > 0 && expandedWorkshops.value.size === 0) {
      newCourses.forEach(c => expandedWorkshops.value.add(c.id))
    }
  },
  { immediate: true }
)

function toggleWorkshopExpand(courseId) {
  if (expandedWorkshops.value.has(courseId)) {
    expandedWorkshops.value.delete(courseId)
  } else {
    expandedWorkshops.value.add(courseId)
  }
}

function expandAll() {
  props.courses.forEach(c => expandedWorkshops.value.add(c.id))
}

function collapseAll() {
  expandedWorkshops.value.clear()
}

defineExpose({
  expandAll,
  collapseAll
})

const dayNamesMap = {
  MONDAY: 'Lunes',
  TUESDAY: 'Martes',
  WEDNESDAY: 'Miércoles',
  THURSDAY: 'Jueves',
  FRIDAY: 'Viernes',
  SATURDAY: 'Sábado',
  SUNDAY: 'Domingo',
  LUNES: 'Lunes',
  MARTES: 'Martes',
  MIERCOLES: 'Miércoles',
  JUEVES: 'Jueves',
  VIERNES: 'Viernes',
  SABADO: 'Sábado',
  DOMINGO: 'Domingo'
}

function formatDay(d) {
  return dayNamesMap[d] || d
}

function formatTime(t) {
  if (!t) return ''
  return String(t).substring(0, 5)
}

function getGroupTeachers(group) {
  if (Array.isArray(group.docentesAsignados) && group.docentesAsignados.length > 0) {
    return group.docentesAsignados
  }
  return group.docenteAsignado ? [group.docenteAsignado] : []
}
</script>

<template>
  <div v-if="courses.length > 0" class="workshops-tree-container">
    <div
      v-for="course in courses"
      :key="course.id"
      class="course-card-hierarchy"
      :class="{ 'is-expanded': expandedWorkshops.has(course.id) }"
    >
      <!-- Course Card Header (Level 1: Course & Current Cycle) -->
      <div
        class="course-header-bar"
        @click="toggleWorkshopExpand(course.id)"
      >
        <div class="course-title-section">
          <div class="course-avatar-box">
            <BookOpen :size="22" />
          </div>
          <div>
            <div class="course-title-row">
              <h2>{{ course.nombre }}</h2>
              <span
                v-if="course.ofertaActual"
                class="cycle-pill"
              >
                <Calendar :size="12" />
                {{ course.ofertaActual.tipo }}
                <small v-if="course.ofertaActual.fechaInicio">({{ course.ofertaActual.fechaInicio }} a {{ course.ofertaActual.fechaFin }})</small>
              </span>
              <span
                v-else
                class="cycle-pill no-cycle"
              >
                Sin ciclo activo
              </span>
            </div>
            <div class="course-meta-tags">
              <span class="course-meta-tag meta-tag">
                <strong>{{ course.totalGrupos }}</strong> {{ course.totalGrupos === 1 ? 'Grupo' : 'Grupos' }}
              </span>
              <span class="meta-bullet">•</span>
              <span class="course-meta-tag meta-tag">
                <strong>{{ course.totalAlumnos }}</strong> {{ course.totalAlumnos === 1 ? 'Alumno inscrito' : 'Alumnos inscritos' }}
              </span>
              <template v-if="course.ofertaActual">
                <span class="meta-bullet">•</span>
                <span
                  v-if="course.ofertaActual.cobraInscripcion === false"
                  class="course-meta-tag meta-tag"
                >
                  Sin inscripción · Mensualidad <strong>${{ Number(course.ofertaActual.costoMensualidad ?? 200).toLocaleString('es-MX', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) }}</strong>
                </span>
                <span
                  v-else
                  class="course-meta-tag meta-tag"
                >
                  Inscripción <strong>${{ Number(course.ofertaActual.costoInscripcion ?? 300).toLocaleString('es-MX', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) }}</strong>
                  + Mensualidad <strong>${{ Number(course.ofertaActual.costoMensualidad ?? 200).toLocaleString('es-MX', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) }}</strong>
                </span>
              </template>
            </div>
          </div>
        </div>

        <div
          class="course-actions-section"
          @click.stop
        >
          <button
            class="modify-workshop-btn"
            title="Modificar todas las características del taller (nombre, ciclo, fechas)"
            @click="emit('edit-course', course)"
          >
            <Pencil :size="14" />
            <span>Modificar Taller</span>
          </button>

          <button
            class="primary-action-btn"
            title="Agregar un nuevo grupo a este taller"
            @click="emit('add-group', course)"
          >
            <Plus :size="15" />
            + Agregar Grupo
          </button>

          <button
            class="expand-toggle-btn"
            @click="toggleWorkshopExpand(course.id)"
          >
            <ChevronUp
              v-if="expandedWorkshops.has(course.id)"
              :size="19"
            />
            <ChevronDown
              v-else
              :size="19"
            />
          </button>
        </div>
      </div>

      <!-- Course Expanded Body (Level 2: Groups Grid) -->
      <div
        v-if="expandedWorkshops.has(course.id)"
        class="course-groups-body"
      >
        <div
          v-if="course.grupos.length > 0"
          class="groups-grid"
        >
          <div
            v-for="group in course.grupos"
            :key="group.id"
            class="group-card-item"
          >
            <!-- Group Header: Title, Category & Quick Edit -->
            <div class="group-card-header group-card-header-flex">
              <div>
                <div class="group-title-row">
                  <h4>{{ group.nombreGrupo }}</h4>
                  <span class="category-badge">
                    <Tag :size="11" />
                    {{ group.categoriaNombre }}
                  </span>
                </div>
                <small class="group-id-sub">Grupo ID: #{{ group.id }}</small>
              </div>
              <button
                type="button"
                class="group-edit-icon-btn"
                title="Editar grupo y docentes"
                @click="emit('edit-group', group, course)"
              >
                <Pencil :size="13" />
                <span>Editar</span>
              </button>
            </div>

            <!-- Teacher Section (Supports Multiple Teachers) -->
            <div class="group-section-block">
              <div class="section-label-row">
                <span class="section-label">
                  Docentes a cargo
                  <span v-if="getGroupTeachers(group).length > 0" class="teacher-count-pill">
                    {{ getGroupTeachers(group).length }}
                  </span>
                </span>
                <button
                  type="button"
                  class="sub-action-link"
                  @click="emit('assign-teacher', group, course.nombre)"
                >
                  {{ getGroupTeachers(group).length > 0 ? 'Gestionar' : '+ Asignar' }}
                </button>
              </div>

              <div
                v-if="getGroupTeachers(group).length > 0"
                class="multi-teachers-list"
              >
                <div
                  v-for="doc in getGroupTeachers(group)"
                  :key="doc.id"
                  class="teacher-assigned-badge"
                >
                  <div class="teacher-avatar">
                    {{ (doc.nombre || doc.nombreCompleto || 'D').charAt(0).toUpperCase() }}
                  </div>
                  <div class="teacher-info">
                    <strong>
                      {{ doc.nombreCompleto || `${doc.nombre || ''} ${doc.apellidoPaterno || ''} ${doc.apellidoMaterno || ''}`.trim() }}
                    </strong>
                    <small>{{ doc.especialidad || 'Docente de Taller' }}</small>
                  </div>
                </div>
              </div>
              <div
                v-else
                class="no-teacher-badge"
              >
                <AlertCircle :size="14" />
                <span>Sin docente asignado todavía</span>
              </div>
            </div>

            <!-- Schedules Section -->
            <div class="group-section-block">
              <div class="section-label-row">
                <span class="section-label">Horarios Semanales</span>
                <button
                  type="button"
                  class="sub-action-link"
                  @click="emit('add-schedule', group, course.nombre)"
                >
                  + Horario
                </button>
              </div>

              <div
                v-if="group.horariosList && group.horariosList.length > 0"
                class="schedules-pill-list"
              >
                <div
                  v-for="sched in group.horariosList"
                  :key="sched.id"
                  class="schedule-tag schedule-tag-row"
                  :data-schedule-id="sched.id"
                >
                  <div class="schedule-tag-info">
                    <Clock :size="12" />
                    <span><strong>{{ formatDay(sched.dia) }}:</strong> {{ formatTime(sched.horaInicio) }} - {{ formatTime(sched.horaFin) }}</span>
                  </div>
                  <div class="schedule-tag-actions">
                    <button
                      type="button"
                      class="schedule-row-btn edit"
                      :title="`Editar horario (${formatDay(sched.dia)} ${formatTime(sched.horaInicio)} - ${formatTime(sched.horaFin)})`"
                      aria-label="Editar horario"
                      @click.stop="emit('edit-schedule', sched, group, course.nombre)"
                    >
                      <Pencil :size="12" />
                    </button>
                    <button
                      type="button"
                      class="schedule-row-btn delete"
                      :title="`Eliminar horario (${formatDay(sched.dia)} ${formatTime(sched.horaInicio)} - ${formatTime(sched.horaFin)})`"
                      aria-label="Eliminar horario"
                      @click.stop="emit('delete-schedule', sched, group, course.nombre)"
                    >
                      <Trash2 :size="12" />
                    </button>
                  </div>
                </div>
              </div>
              <div
                v-else
                class="no-schedules-box"
              >
                <span>Sin horarios programados</span>
              </div>
            </div>

            <!-- Students, Enrollment Stats & Quick View Group -->
            <div class="group-card-footer group-card-footer-actions">
              <div class="students-count-tag">
                <GraduationCap :size="14" />
                <span><strong>{{ group.totalInscritos }}</strong> alumnos inscritos</span>
              </div>
              <button
                type="button"
                class="btn-ver-grupo"
                title="Ver detalle completo del grupo, docentes y alumnos inscritos"
                @click="emit('view-group', group, course)"
              >
                <Eye :size="14" />
                <span>Ver Grupo</span>
              </button>
            </div>
          </div>
        </div>

        <!-- Empty state for this specific course -->
        <div
          v-else
          class="empty-course-groups"
        >
          <FolderPlus :size="36" />
          <h4>No hay grupos creados para {{ course.nombre }}</h4>
          <p>Crea el primer grupo (por ejemplo: "Grupo A - Niños" o "Grupo B - Adultos") para comenzar a inscribir alumnos y programar clases.</p>
          <button
            class="primary-button small"
            @click="emit('add-group', course)"
          >
            <Plus :size="15" />
            Crear Primer Grupo
          </button>
        </div>
      </div>
    </div>
  </div>

  <div
    v-else
    class="no-workshops-found"
  >
    <BookOpen :size="48" />
    <h3>No se encontraron talleres</h3>
    <p>Intenta con otro término de búsqueda o crea tu primer taller cultural.</p>
  </div>
</template>

<style scoped>
.course-meta-tags {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 4px;
}

.course-meta-tags .course-meta-tag,
.course-meta-tags .meta-tag {
  font-size: 12px;
  color: #475569 !important;
  font-weight: 500;
}

.course-meta-tags .course-meta-tag strong,
.course-meta-tags .meta-tag strong {
  color: #0f172a !important;
  font-weight: 700;
}

.course-meta-tags .meta-bullet {
  color: #64748b !important;
  font-size: 12px;
}

/* Modo Oscuro */
:global([data-theme="dark"]) .course-meta-tags .course-meta-tag,
:global([data-theme="dark"]) .course-meta-tags .meta-tag {
  color: #94a3b8 !important;
}

:global([data-theme="dark"]) .course-meta-tags .course-meta-tag strong,
:global([data-theme="dark"]) .course-meta-tags .meta-tag strong {
  color: #f8fafc !important;
}

:global([data-theme="dark"]) .course-meta-tags .meta-bullet {
  color: #64748b !important;
}

/* Modo Salmón */
:global([data-theme="salmon"]) .course-meta-tags .course-meta-tag,
:global([data-theme="salmon"]) .course-meta-tags .meta-tag {
  color: #475569 !important;
}

:global([data-theme="salmon"]) .course-meta-tags .course-meta-tag strong,
:global([data-theme="salmon"]) .course-meta-tags .meta-tag strong {
  color: #1e293b !important;
}

:global([data-theme="salmon"]) .course-meta-tags .meta-bullet {
  color: #94a3b8 !important;
}

.group-card-header-flex {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}

.group-edit-icon-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 10px;
  border-radius: 8px;
  border: 1px solid var(--border-subtle, #e2e8f0);
  background: var(--bg-surface, #ffffff);
  color: var(--text-secondary, #475569);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  flex-shrink: 0;
  transition: all 0.15s ease;
}

.group-edit-icon-btn:hover {
  border-color: var(--accent-primary, #9b2242);
  color: var(--accent-primary, #9b2242);
}

.teacher-count-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 19px;
  height: 19px;
  padding: 0 5px;
  margin-left: 4px;
  border-radius: 999px;
  background: rgba(155, 34, 66, 0.12);
  color: var(--accent-primary, #9b2242);
  font-size: 11px;
  font-weight: 700;
}

.multi-teachers-list {
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.schedule-tag-row {
  justify-content: space-between;
  gap: 8px;
}

.schedule-tag-info {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.schedule-tag-actions {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-left: auto;
  flex-shrink: 0;
}

.schedule-row-btn {
  width: 24px;
  height: 24px;
  border-radius: 6px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--text-secondary, #64748b);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0;
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease, border-color 0.15s ease;
}

.schedule-row-btn.edit:hover {
  background: rgba(99, 102, 241, 0.12);
  border-color: rgba(99, 102, 241, 0.3);
  color: #4f46e5;
}

.schedule-row-btn.delete:hover {
  background: rgba(239, 68, 68, 0.12);
  border-color: rgba(239, 68, 68, 0.3);
  color: #dc2626;
}

:global([data-theme="dark"]) .schedule-row-btn {
  color: #94a3b8;
}

:global([data-theme="dark"]) .schedule-row-btn.edit:hover {
  background: rgba(129, 140, 248, 0.2);
  border-color: rgba(129, 140, 248, 0.35);
  color: #a5b4fc;
}

:global([data-theme="dark"]) .schedule-row-btn.delete:hover {
  background: rgba(248, 113, 113, 0.2);
  border-color: rgba(248, 113, 113, 0.35);
  color: #fca5a5;
}

:global([data-theme="salmon"]) .schedule-row-btn.edit:hover {
  background: rgba(217, 95, 75, 0.14);
  border-color: rgba(217, 95, 75, 0.35);
  color: #b44634;
}

.group-card-footer-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}

.btn-ver-grupo {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: 9px;
  border: 1px solid rgba(155, 34, 66, 0.25);
  background: rgba(155, 34, 66, 0.08);
  color: var(--accent-primary, #9b2242);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s ease;
}

.btn-ver-grupo:hover {
  background: var(--accent-primary, #9b2242);
  color: #ffffff;
  border-color: var(--accent-primary, #9b2242);
}

:global([data-theme="dark"]) .group-edit-icon-btn {
  background: rgba(30, 41, 59, 0.9);
  border-color: rgba(148, 163, 184, 0.28);
  color: #cbd5e1;
}

:global([data-theme="dark"]) .group-edit-icon-btn:hover {
  border-color: #fb7185;
  color: #fda4af;
}

:global([data-theme="dark"]) .teacher-count-pill {
  background: rgba(244, 63, 94, 0.2);
  color: #fda4af;
}

:global([data-theme="dark"]) .btn-ver-grupo {
  background: rgba(244, 63, 94, 0.16);
  border-color: rgba(244, 63, 94, 0.35);
  color: #fda4af;
}

:global([data-theme="dark"]) .btn-ver-grupo:hover {
  background: #e11d48;
  border-color: #e11d48;
  color: #ffffff;
}

:global([data-theme="salmon"]) .btn-ver-grupo {
  background: rgba(217, 95, 75, 0.12);
  border-color: rgba(217, 95, 75, 0.35);
  color: #b44634;
}

:global([data-theme="salmon"]) .btn-ver-grupo:hover {
  background: #d95f4b;
  border-color: #d95f4b;
  color: #ffffff;
}
</style>
