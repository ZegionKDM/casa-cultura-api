<script setup>
import { computed, ref, watch } from 'vue'
import {
  X,
  Users,
  BookOpen,
  Tag,
  Calendar,
  Clock,
  GraduationCap,
  Search,
  UserCheck,
  Loader2,
  AlertCircle
} from 'lucide-vue-next'
import { getGroupDetail } from '../../../services/superAdminService.js'
import { useRealtimeSync } from '../../../composables/useRealtimeSync.js'
import { formatAgeCategoryLabel, resolveMediaUrl } from '../../../utils/mediaUrl.js'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  grupoId: {
    type: [Number, String],
    default: null
  },
  fallbackData: {
    type: Object,
    default: null
  }
})

const emit = defineEmits(['close'])
const { subscribe: subscribeRealtime } = useRealtimeSync()

const isLoading = ref(false)
const loadError = ref('')
const detail = ref(null)
const studentSearch = ref('')

const dayNamesMap = {
  MONDAY: 'Lunes',
  TUESDAY: 'Martes',
  WEDNESDAY: 'Miércoles',
  THURSDAY: 'Jueves',
  FRIDAY: 'Viernes',
  SATURDAY: 'Sábado',
  SUNDAY: 'Domingo'
}

function formatDay(day) {
  return dayNamesMap[day] || day || ''
}

function formatTime(t) {
  if (!t) return ''
  return String(t).slice(0, 5)
}

async function fetchDetail(id, { silent = false } = {}) {
  if (!id) return
  if (!silent) {
    isLoading.value = true
    loadError.value = ''
  }
  try {
    const res = await getGroupDetail(id)
    detail.value = res?.data || res
  } catch (err) {
    if (!silent) {
      loadError.value = err?.message || 'No se pudo cargar el detalle actualizado del grupo.'
    }
  } finally {
    if (!silent) {
      isLoading.value = false
    }
  }
}

subscribeRealtime(
  () => {
    if (props.show && props.grupoId) {
      fetchDetail(props.grupoId, { silent: true })
    }
  },
  { modules: ['GRUPOS', 'DOCENTES', 'INSCRIPCIONES', 'HORARIOS', 'ALUMNOS'], debounceMs: 300 }
)

watch(
  () => [props.show, props.grupoId],
  ([show, id]) => {
    if (show && id) {
      studentSearch.value = ''
      detail.value = props.fallbackData || null
      fetchDetail(id)
    } else if (!show) {
      loadError.value = ''
    }
  },
  { immediate: true }
)

const resolvedDetail = computed(() => detail.value || props.fallbackData || null)

const categoryDisplay = computed(() => {
  const d = resolvedDetail.value
  if (!d) return 'General'
  return formatAgeCategoryLabel({
    nombre: d.categoriaNombre || d.categoria || 'General',
    edadMinima: d.edadMinima,
    edadMaxima: d.edadMaxima
  }) || 'General'
})

const teachersList = computed(() => resolvedDetail.value?.docentes || [])
const allStudents = computed(() => resolvedDetail.value?.alumnos || [])

const activeStudentsCount = computed(() =>
  allStudents.value.filter((a) => !a.estado || a.estado === 'ACTIVA').length
)

const filteredStudents = computed(() => {
  const q = studentSearch.value.trim().toLowerCase()
  if (!q) return allStudents.value
  return allStudents.value.filter((a) => {
    const name = (a.nombreCompleto || `${a.nombre || ''} ${a.apellidoPaterno || ''} ${a.apellidoMaterno || ''}`).toLowerCase()
    const mat = (a.matricula || '').toLowerCase()
    const status = (a.estado || '').toLowerCase()
    return name.includes(q) || mat.includes(q) || status.includes(q)
  })
})
</script>

<template>
  <Teleport to="body">
    <div
      v-if="show"
      class="modal-backdrop group-detail-backdrop"
      @click.self="emit('close')"
    >
      <div class="modal-card modal-card-group-detail">
        <!-- Header -->
        <div class="modal-header">
          <div class="detail-header-title">
            <div class="detail-header-icon">
              <Users :size="20" />
            </div>
            <div>
              <h3>{{ resolvedDetail?.nombreGrupo || 'Detalle del Grupo' }}</h3>
              <p class="detail-subtitle">
                {{ resolvedDetail?.tallerNombre || 'Taller Cultural' }}
                <span v-if="resolvedDetail?.id"> • Grupo #{{ resolvedDetail.id }}</span>
              </p>
            </div>
          </div>
          <button
            type="button"
            class="modal-close"
            aria-label="Cerrar detalle del grupo"
            @click="emit('close')"
          >
            <X :size="20" />
          </button>
        </div>

        <div class="modal-body group-detail-body">
          <div v-if="isLoading && !resolvedDetail" class="detail-loading-state">
            <Loader2 :size="22" class="spin-icon" />
            <span>Cargando información del grupo...</span>
          </div>

          <div v-if="loadError" class="detail-error-banner">
            <AlertCircle :size="16" />
            <span>{{ loadError }}</span>
          </div>

          <template v-if="resolvedDetail">
            <!-- Section 1: Basic Group Info -->
            <div class="detail-info-grid">
              <div class="detail-info-card">
                <span class="info-label"><BookOpen :size="13" /> Taller</span>
                <strong>{{ resolvedDetail.tallerNombre || 'Sin taller' }}</strong>
              </div>

              <div class="detail-info-card">
                <span class="info-label"><Tag :size="13" /> Categoría y Rango de Edad</span>
                <strong>{{ categoryDisplay }}</strong>
              </div>

              <div class="detail-info-card">
                <span class="info-label"><Calendar :size="13" /> Ciclo Vigente</span>
                <strong>{{ resolvedDetail.cicloTipo || 'Sin ciclo registrado' }}</strong>
                <small v-if="resolvedDetail.cicloFechaInicio">
                  {{ resolvedDetail.cicloFechaInicio }} a {{ resolvedDetail.cicloFechaFin || '—' }}
                </small>
              </div>

              <div class="detail-info-card">
                <span class="info-label"><Clock :size="13" /> Horarios Semanales</span>
                <div v-if="resolvedDetail.horarios && resolvedDetail.horarios.length > 0" class="detail-schedule-chips">
                  <span
                    v-for="h in resolvedDetail.horarios"
                    :key="h.id || `${h.dia}-${h.horaInicio}`"
                    class="detail-schedule-chip"
                  >
                    {{ formatDay(h.dia) }} {{ formatTime(h.horaInicio) }}-{{ formatTime(h.horaFin) }}
                  </span>
                </div>
                <small v-else>Sin horarios programados</small>
              </div>
            </div>

            <!-- Section 2: Teachers in Charge -->
            <div class="detail-section">
              <div class="detail-section-header">
                <h4>
                  <UserCheck :size="16" />
                  <span>Docentes a cargo</span>
                </h4>
                <span class="section-count-pill">{{ teachersList.length }} {{ teachersList.length === 1 ? 'docente' : 'docentes' }}</span>
              </div>

              <div v-if="teachersList.length > 0" class="teachers-cards-grid">
                <div
                  v-for="doc in teachersList"
                  :key="doc.id"
                  class="detail-teacher-card"
                >
                  <div class="person-avatar">
                    <img
                      v-if="doc.fotoUrl"
                      :src="resolveMediaUrl(doc.fotoUrl)"
                      :alt="doc.nombreCompleto || doc.nombre"
                    />
                    <span v-else>{{ (doc.nombreCompleto || doc.nombre || 'D').charAt(0).toUpperCase() }}</span>
                  </div>
                  <div class="person-meta">
                    <strong>{{ doc.nombreCompleto || `${doc.nombre || ''} ${doc.apellidoPaterno || ''}`.trim() }}</strong>
                    <small>{{ doc.especialidad || 'Docente de Taller' }}</small>
                    <small v-if="doc.codigo" class="person-code">{{ doc.codigo }}</small>
                  </div>
                </div>
              </div>
              <div v-else class="detail-empty-box">
                No hay docentes asignados a este grupo todavía.
              </div>
            </div>

            <!-- Section 3: Enrolled Students -->
            <div class="detail-section">
              <div class="detail-section-header">
                <h4>
                  <GraduationCap :size="16" />
                  <span>Alumnos inscritos</span>
                </h4>
                <div class="students-summary-pills">
                  <span class="section-count-pill active-pill">{{ activeStudentsCount }} activos</span>
                  <span class="section-count-pill">{{ allStudents.length }} total</span>
                </div>
              </div>

              <div v-if="allStudents.length > 0" class="students-search-row">
                <Search :size="15" class="search-inline-icon" />
                <input
                  v-model="studentSearch"
                  type="text"
                  class="students-search-input"
                  placeholder="Filtrar alumno por nombre, matrícula o estado..."
                />
              </div>

              <div v-if="filteredStudents.length > 0" class="detail-students-table-wrap">
                <table class="detail-students-table">
                  <thead>
                    <tr>
                      <th>Matrícula</th>
                      <th>Alumno</th>
                      <th>Estado</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="al in filteredStudents" :key="al.inscripcionId || al.alumnoId">
                      <td class="matricula-col">{{ al.matricula || 'Sin matrícula' }}</td>
                      <td>
                        <div class="student-name-cell">
                          <div class="student-mini-avatar">
                            <img
                              v-if="al.fotoUrl"
                              :src="resolveMediaUrl(al.fotoUrl)"
                              :alt="al.nombreCompleto"
                            />
                            <span v-else>{{ (al.nombreCompleto || 'A').charAt(0).toUpperCase() }}</span>
                          </div>
                          <span>{{ al.nombreCompleto }}</span>
                        </div>
                      </td>
                      <td>
                        <span
                          class="detail-status-badge"
                          :class="{ 'is-baja': al.estado === 'BAJA' }"
                        >
                          {{ al.estado || 'ACTIVA' }}
                        </span>
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <div v-else class="detail-empty-box">
                {{ allStudents.length === 0 ? 'Aún no hay alumnos inscritos en este grupo.' : 'Ningún alumno coincide con el filtro.' }}
              </div>
            </div>
          </template>
        </div>

        <div class="modal-footer">
          <button type="button" class="btn-primary" @click="emit('close')">
            Cerrar
          </button>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.group-detail-backdrop {
  z-index: 10050;
}

.modal-card-group-detail {
  max-width: 820px;
  width: 94vw;
}

.detail-header-title {
  display: flex;
  align-items: center;
  gap: 12px;
}

.detail-header-icon {
  width: 42px;
  height: 42px;
  border-radius: 10px;
  background: var(--accent-soft-bg, #eef2ff);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  color: var(--accent-soft-text, #4051a3);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.detail-subtitle {
  margin: 2px 0 0;
  font-size: 12.5px;
  color: var(--text-secondary, #64748b);
}

.group-detail-body {
  display: flex;
  flex-direction: column;
  gap: 18px;
  max-height: 72vh;
  overflow-y: auto;
}

.detail-loading-state {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 28px;
  color: var(--text-secondary, #64748b);
  font-size: 13.5px;
}

.spin-icon {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

.detail-error-banner {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-radius: 8px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #991b1b;
  font-size: 12.5px;
}

.detail-info-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.detail-info-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 14px;
  border-radius: 10px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-subtle, #f8fafc);
}

.info-label {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--text-secondary, #64748b);
  text-transform: uppercase;
  letter-spacing: 0.02em;
}

.detail-info-card strong {
  font-size: 14px;
  color: var(--text-primary, #0f172a);
}

.detail-info-card small {
  font-size: 12px;
  color: var(--text-secondary, #64748b);
}

.detail-schedule-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 2px;
}

.detail-schedule-chip {
  font-size: 11.5px;
  font-weight: 600;
  padding: 3px 8px;
  border-radius: 6px;
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #4051a3);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
}

.detail-section {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.detail-section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.detail-section-header h4 {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  margin: 0;
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.students-summary-pills {
  display: inline-flex;
  gap: 6px;
}

.section-count-pill {
  font-size: 11.5px;
  font-weight: 700;
  padding: 3px 9px;
  border-radius: 999px;
  background: var(--surface-subtle, #f1f5f9);
  border: 1px solid var(--border-color, #cbd5e1);
  color: var(--text-secondary, #475569);
}

.section-count-pill.active-pill {
  background: #ecfdf5;
  border-color: #a7f3d0;
  color: #047857;
}

.teachers-cards-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 10px;
}

.detail-teacher-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-bg, #ffffff);
}

.person-avatar {
  width: 38px;
  height: 38px;
  border-radius: 50%;
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #4051a3);
  font-weight: 700;
  font-size: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  flex-shrink: 0;
}

.person-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.person-meta {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.person-meta strong {
  font-size: 13px;
  color: var(--text-primary, #0f172a);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.person-meta small {
  font-size: 11.5px;
  color: var(--text-secondary, #64748b);
}

.person-code {
  font-family: monospace;
  font-weight: 600;
}

.students-search-row {
  position: relative;
  display: flex;
  align-items: center;
}

.search-inline-icon {
  position: absolute;
  left: 12px;
  color: var(--text-muted, #94a3b8);
  pointer-events: none;
}

.students-search-input {
  width: 100%;
  height: 38px;
  padding: 0 12px 0 34px;
  border-radius: 9px;
  border: 1.5px solid var(--border-color, #cbd5e1);
  background: var(--surface-bg, #ffffff);
  color: var(--text-primary, #0f172a);
  font-size: 13px;
  font-family: inherit;
  outline: none;
}

.students-search-input:focus {
  border-color: var(--accent-primary, #4051a3);
}

.detail-students-table-wrap {
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 10px;
  overflow: hidden;
  max-height: 260px;
  overflow-y: auto;
}

.detail-students-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.detail-students-table thead th {
  text-align: left;
  padding: 9px 12px;
  font-size: 11.5px;
  font-weight: 700;
  color: var(--text-secondary, #475569);
  background: var(--surface-subtle, #f8fafc);
  border-bottom: 1px solid var(--border-color, #e2e8f0);
  position: sticky;
  top: 0;
}

.detail-students-table tbody td {
  padding: 9px 12px;
  border-bottom: 1px solid var(--border-color, #f1f5f9);
  color: var(--text-primary, #1e293b);
}

.detail-students-table tbody tr:last-child td {
  border-bottom: none;
}

.matricula-col {
  font-family: monospace;
  font-weight: 600;
  white-space: nowrap;
}

.student-name-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.student-mini-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #4051a3);
  font-size: 11px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  flex-shrink: 0;
}

.student-mini-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.detail-status-badge {
  display: inline-flex;
  align-items: center;
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  background: #dcfce7;
  color: #166534;
}

.detail-status-badge.is-baja {
  background: #fee2e2;
  color: #991b1b;
}

.detail-empty-box {
  padding: 16px;
  border: 1px dashed var(--border-color, #cbd5e1);
  border-radius: 10px;
  text-align: center;
  font-size: 12.5px;
  color: var(--text-secondary, #64748b);
  background: var(--surface-subtle, #f8fafc);
}

:global([data-theme="dark"]) .detail-info-card,
:global([data-theme="dark"]) .detail-empty-box {
  background: #1e293b;
  border-color: #334155;
}

:global([data-theme="dark"]) .detail-teacher-card,
:global([data-theme="dark"]) .students-search-input,
:global([data-theme="dark"]) .detail-students-table-wrap {
  background: #0f172a;
  border-color: #334155;
}

:global([data-theme="dark"]) .detail-students-table thead th {
  background: #1e293b;
  border-color: #334155;
}

:global([data-theme="dark"]) .detail-students-table tbody td {
  border-color: #1e293b;
}

@media (max-width: 640px) {
  .detail-info-grid {
    grid-template-columns: 1fr;
  }
}
</style>
