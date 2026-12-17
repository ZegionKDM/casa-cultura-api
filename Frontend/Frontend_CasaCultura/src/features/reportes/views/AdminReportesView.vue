<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  BarChart3,
  GraduationCap,
  CalendarCheck2,
  UserCheck,
  Calendar,
  CheckCircle2,
  Clock,
  AlertTriangle,
  FileDown,
  ArrowRight,
  History
} from 'lucide-vue-next'
import { useAdminData } from '../../admin/composables/useAdminData.js'
import { getAttendanceReport } from '../../../services/superAdminService.js'
import FinancialChartsSection from '../../../components/common/FinancialChartsSection.vue'
import {
  buildPeriodWindow,
  computeFinancialSnapshot,
  filterAttendancesByWindow,
  getAvailableYears
} from '../../../utils/financialAnalytics.js'
import { getCurrentMexicoYear } from '../../../utils/academicCycle.js'
import { downloadInstitutionalReportPdf } from '../../../utils/pdfReportBuilder.js'

const props = defineProps({
  referenceDate: {
    type: Date,
    default: null
  }
})

const router = useRouter()
const { data, showToast, loadAllData } = useAdminData()

const effectiveReferenceDate = computed(() => props.referenceDate || new Date())
const currentYr = computed(() => getCurrentMexicoYear(effectiveReferenceDate.value))

const periodMode = ref('LAST_12_MONTHS') // 'LAST_12_MONTHS' | 'YEAR'
const selectedYear = ref(currentYr.value)
const isCustomDateRange = ref(false)

const initialWindow = buildPeriodWindow({
  mode: 'LAST_12_MONTHS',
  referenceDate: props.referenceDate || new Date()
})

const reportDates = reactive({
  from: initialWindow.from,
  to: initialWindow.to
})

const reportData = ref(null)
const isReportLoading = ref(false)
const isExportingPdf = ref(false)

const availableYears = computed(() =>
  getAvailableYears({
    pagos: data.pagos || [],
    asistencias: data.asistencias || [],
    referenceDate: effectiveReferenceDate.value
  })
)

watch(
  availableYears,
  (years) => {
    if (years.length > 0 && !years.includes(Number(selectedYear.value))) {
      selectedYear.value = years[0]
    }
  },
  { immediate: true }
)

const activePeriodWindow = computed(() =>
  buildPeriodWindow({
    mode: periodMode.value,
    selectedYear: selectedYear.value,
    referenceDate: effectiveReferenceDate.value
  })
)

const activePeriodLabel = computed(() => {
  if (isCustomDateRange.value) {
    return `Periodo personalizado (${reportDates.from} a ${reportDates.to})`
  }
  return activePeriodWindow.value.label
})

const activePeriodSlug = computed(() => {
  if (isCustomDateRange.value) {
    return `rango_${reportDates.from}_a_${reportDates.to}`
  }
  return periodMode.value === 'YEAR'
    ? `historico_${selectedYear.value}`
    : 'ultimos_12_meses'
})

// Financial snapshot synced with active period mode / historical year
const financialSnapshot = computed(() =>
  computeFinancialSnapshot({
    cursos: data.cursos || [],
    ofertas: data.ofertas || [],
    grupos: data.grupos || [],
    inscripciones: data.inscripciones || [],
    pagos: data.pagos || [],
    mode: periodMode.value,
    selectedYear: selectedYear.value,
    referenceDate: effectiveReferenceDate.value
  })
)

function buildAttendanceSummary(list) {
  const safeList = Array.isArray(list) ? list : []
  const total = safeList.length
  if (total === 0) {
    return {
      total: 0,
      presentes: 0,
      retardos: 0,
      faltas: 0,
      presentesPct: 0,
      retardosPct: 0,
      faltasPct: 0
    }
  }

  const presentes = safeList.filter(a => a.estado === 'PRESENTE').length
  const retardos = safeList.filter(a => a.estado === 'RETARDO').length
  const faltas = safeList.filter(a => a.estado === 'FALTA' || a.estado === 'AUSENTE' || a.estado === 'INACTIVO').length

  const presentesPct = Math.round((presentes / total) * 100)
  const retardosPct = Math.round((retardos / total) * 100)
  const faltasPct = Math.max(0, 100 - presentesPct - retardosPct)

  return {
    total,
    presentes,
    retardos,
    faltas,
    presentesPct,
    retardosPct,
    faltasPct
  }
}

// Overall attendance stats (all loaded records) for Global Indicator card
const overallAttendanceStats = computed(() => buildAttendanceSummary(data.asistencias || []))

// Attendances strictly filtered to the active report date range (prevents mixing years!)
const periodAttendances = computed(() =>
  filterAttendancesByWindow(data.asistencias || [], {
    from: reportDates.from,
    to: reportDates.to
  })
)

const periodAttendanceStats = computed(() => buildAttendanceSummary(periodAttendances.value))

// Current active metrics (from backend range API or period-filtered local dataset)
const activeMetrics = computed(() => {
  if (reportData.value && typeof reportData.value.total === 'number') {
    const tot = reportData.value.total || 0
    const pres = reportData.value.presentes || 0
    const ret = reportData.value.retardos || 0
    const fal = reportData.value.faltas || 0

    const presPct = tot > 0 ? Math.round((pres / tot) * 100) : 0
    const retPct = tot > 0 ? Math.round((ret / tot) * 100) : 0
    const falPct = tot > 0 ? Math.max(0, 100 - presPct - retPct) : 0

    return {
      isCustom: true,
      total: tot,
      presentes: pres,
      retardos: ret,
      faltas: fal,
      presentesPct: presPct,
      retardosPct: retPct,
      faltasPct: falPct
    }
  }

  return {
    isCustom: true,
    ...periodAttendanceStats.value
  }
})

// Attendance by Workshop strictly filtered to the active period window
const attendanceByWorkshop = computed(() => {
  const cursos = data.cursos || []
  const filteredAtt = periodAttendances.value
  if (cursos.length === 0 || filteredAtt.length === 0) return []

  return cursos.map(c => {
    const ofertaIds = (data.ofertas || []).filter(o => o.cursoId === c.id).map(o => o.id)
    const groupIds = (data.grupos || [])
      .filter(g => (g.ofertaId && ofertaIds.includes(g.ofertaId)) || g.cursoId === c.id || g.nombreCurso === c.nombre)
      .map(g => g.id)
    const enrollmentIds = (data.inscripciones || [])
      .filter(i => groupIds.includes(i.grupoId))
      .map(i => i.id)

    const workshopAttendances = filteredAtt.filter(a => enrollmentIds.includes(a.inscripcionId))
    const total = workshopAttendances.length
    const presentCount = workshopAttendances.filter(a => a.estado === 'PRESENTE').length
    const lateCount = workshopAttendances.filter(a => a.estado === 'RETARDO').length
    const absentCount = workshopAttendances.filter(a => a.estado === 'FALTA' || a.estado === 'AUSENTE' || a.estado === 'INACTIVO').length

    const rate = total > 0 ? Math.round(((presentCount + (lateCount * 0.5)) / total) * 100) : 0

    return {
      id: c.id,
      nombre: c.nombre,
      total,
      presentCount,
      lateCount,
      absentCount,
      rate
    }
  }).sort((a, b) => b.total - a.total)
})

function selectRolling12Months() {
  periodMode.value = 'LAST_12_MONTHS'
  isCustomDateRange.value = false
  const win = buildPeriodWindow({
    mode: 'LAST_12_MONTHS',
    referenceDate: effectiveReferenceDate.value
  })
  reportDates.from = win.from
  reportDates.to = win.to
  fetchReport(false)
}

function selectHistoricalYear(yearValue) {
  const yr = Number(yearValue)
  if (!Number.isFinite(yr)) return
  selectedYear.value = yr
  periodMode.value = 'YEAR'
  isCustomDateRange.value = false
  const win = buildPeriodWindow({
    mode: 'YEAR',
    selectedYear: yr,
    referenceDate: effectiveReferenceDate.value
  })
  reportDates.from = win.from
  reportDates.to = win.to
  fetchReport(false)
}

function onManualDateInput() {
  isCustomDateRange.value = true
}

async function fetchReport(notifyUser = false) {
  isReportLoading.value = true
  try {
    reportData.value = await getAttendanceReport(reportDates.from, reportDates.to)
    if (notifyUser) {
      showToast('Reporte analítico actualizado con éxito.')
    }
  } catch (err) {
    reportData.value = null
    if (notifyUser) {
      showToast(err.message || 'Error al consultar reporte del servidor', 'error')
    }
  } finally {
    isReportLoading.value = false
  }
}

function handleExportPdfReport() {
  isExportingPdf.value = true
  try {
    downloadInstitutionalReportPdf({
      periodLabel: activePeriodLabel.value,
      periodSlug: activePeriodSlug.value,
      from: reportDates.from,
      to: reportDates.to,
      generatedAt: effectiveReferenceDate.value,
      globalIndicators: {
        alumnosCount: (data.alumnos || []).length,
        cursosCount: (data.cursos || []).length,
        gruposCount: (data.grupos || []).length,
        asistenciasCount: (data.asistencias || []).length,
        presentesPct: overallAttendanceStats.value.presentesPct,
        docentesCount: (data.docentes || []).length
      },
      attendanceMetrics: activeMetrics.value,
      attendanceByWorkshop: attendanceByWorkshop.value,
      financial: financialSnapshot.value
    })
    showToast('Informe institucional en PDF generado y descargado correctamente.')
  } catch (err) {
    showToast(err.message || 'No se pudo generar el informe PDF', 'error')
  } finally {
    isExportingPdf.value = false
  }
}

onMounted(async () => {
  if (!(data.cursos || []).length && !(data.pagos || []).length) {
    await loadAllData()
  }
  await fetchReport(false)
})
</script>

<template>
  <div class="feature-view">
    <!-- Header Row -->
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <BarChart3 :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Reportes y Gráficas</h1>
          <p>Estadísticas analíticas de asistencia y desempeño institucional</p>
        </div>
      </div>

      <div class="header-actions-group">
        <button
          type="button"
          class="secondary-button"
          data-testid="export-pdf-report-btn"
          :disabled="isExportingPdf"
          @click="handleExportPdfReport"
        >
          <FileDown :size="16" />
          {{ isExportingPdf ? 'Generando PDF...' : 'Exportar Informe' }}
        </button>
      </div>
    </div>

    <div class="special-panel">
      <!-- SELECTOR DE PERIODO: ÚLTIMOS 12 MESES vs HISTÓRICO POR AÑO -->
      <div class="reports-period-bar" role="region" aria-label="Selector de periodo de reportes">
        <div class="reports-period-meta">
          <span class="period-pill-badge">
            <History v-if="periodMode === 'YEAR'" :size="13" />
            <Calendar v-else :size="13" />
            {{ activePeriodLabel }}
          </span>
          <small>Las gráficas financieras, asistencias y la exportación PDF reflejan exactamente este periodo.</small>
        </div>

        <div class="reports-period-controls">
          <div class="period-segmented-control" role="group" aria-label="Modo de periodo de reportes">
            <button
              type="button"
              class="period-seg-btn"
              :class="{ active: periodMode === 'LAST_12_MONTHS' && !isCustomDateRange }"
              :aria-pressed="periodMode === 'LAST_12_MONTHS' && !isCustomDateRange"
              data-testid="reports-mode-rolling"
              @click="selectRolling12Months"
            >
              Últimos 12 meses
            </button>
            <button
              type="button"
              class="period-seg-btn"
              :class="{ active: periodMode === 'YEAR' && !isCustomDateRange }"
              :aria-pressed="periodMode === 'YEAR' && !isCustomDateRange"
              data-testid="reports-mode-historical"
              @click="selectHistoricalYear(selectedYear)"
            >
              Histórico por Año
            </button>
          </div>

          <label class="historical-year-select-wrap">
            <span class="historical-year-label">Año:</span>
            <select
              class="historical-year-select"
              data-testid="reports-year-select"
              :value="selectedYear"
              aria-label="Seleccionar año histórico"
              @change="selectHistoricalYear($event.target.value)"
            >
              <option v-for="yr in availableYears" :key="yr" :value="yr">
                {{ yr }}
              </option>
            </select>
          </label>
        </div>
      </div>

      <h2>Indicadores Globales de la Institución</h2>
      <p>Supervisión consolidada de los principales registros y expedientes escolares.</p>

      <div class="special-grid">
        <article class="special-card">
          <div class="card-icon-wrap indigo">
            <GraduationCap :size="24" />
          </div>
          <h3>Padrón Estudiantil</h3>
          <p class="card-amount text-indigo">{{ data.alumnos.length }} alumnos</p>
          <span class="card-sub">{{ data.cursos.length }} talleres y {{ data.grupos.length }} grupos en curso</span>
          <button @click="router.push('/admin/alumnos')">
            Ver padrón <ArrowRight :size="14" />
          </button>
        </article>

        <article class="special-card">
          <div class="card-icon-wrap green">
            <CalendarCheck2 :size="24" />
          </div>
          <h3>Control de Asistencias</h3>
          <p class="card-amount text-success">{{ data.asistencias.length }} registros</p>
          <span class="card-sub">{{ overallAttendanceStats.presentesPct }}% asistencia general registrada</span>
          <button @click="router.push('/admin/asistencias')">
            Registro diario <ArrowRight :size="14" />
          </button>
        </article>

        <article class="special-card">
          <div class="card-icon-wrap amber">
            <UserCheck :size="24" />
          </div>
          <h3>Plantilla Docente</h3>
          <p class="card-amount text-amber">{{ data.docentes.length }} instructores</p>
          <span class="card-sub">Plantilla activa de talleristas</span>
          <button @click="router.push('/admin/docentes')">
            Consultar docentes <ArrowRight :size="14" />
          </button>
        </article>
      </div>

      <!-- GENERADOR DE REPORTES ANALÍTICOS -->
      <div class="report-interactive-box">
        <div class="report-box-header">
          <div>
            <h3>Filtro Analítico por Rango de Fechas</h3>
            <p>Genera métricas consolidadas de asistencias directamente desde el servicio de reportes.</p>
          </div>
        </div>

        <div class="report-controls">
          <div class="date-field">
            <label>Desde:</label>
            <input
              v-model="reportDates.from"
              type="date"
              @change="onManualDateInput"
            />
          </div>
          <div class="date-field">
            <label>Hasta:</label>
            <input
              v-model="reportDates.to"
              type="date"
              @change="onManualDateInput"
            />
          </div>
          <button
            class="primary-button btn-generate"
            :disabled="isReportLoading"
            @click="fetchReport(true)"
          >
            <BarChart3 :size="16" />
            {{ isReportLoading ? 'Consultando...' : 'Actualizar Métricas' }}
          </button>
        </div>

        <!-- METRIC CARDS -->
        <div class="report-metrics-grid">
          <div class="metric-box total">
            <div class="metric-icon-wrap">
              <Calendar :size="18" />
            </div>
            <span>Total Evaluado</span>
            <strong>{{ activeMetrics.total }} registros</strong>
            <small>{{ activeMetrics.isCustom ? 'Periodo seleccionado' : 'Ciclo general' }}</small>
          </div>

          <div class="metric-box present">
            <div class="metric-icon-wrap">
              <CheckCircle2 :size="18" />
            </div>
            <span>Asistencias</span>
            <strong>{{ activeMetrics.presentes }}</strong>
            <small>{{ activeMetrics.presentesPct }}% de efectividad</small>
          </div>

          <div class="metric-box late">
            <div class="metric-icon-wrap">
              <Clock :size="18" />
            </div>
            <span>Retardos</span>
            <strong>{{ activeMetrics.retardos }}</strong>
            <small>{{ activeMetrics.retardosPct }}% con retardo</small>
          </div>

          <div class="metric-box absent">
            <div class="metric-icon-wrap">
              <AlertTriangle :size="18" />
            </div>
            <span>Faltas</span>
            <strong>{{ activeMetrics.faltas }}</strong>
            <small>{{ activeMetrics.faltasPct }}% inasistencias</small>
          </div>
        </div>

        <!-- VISUAL COMPARATIVE ATTENDANCE BAR -->
        <div class="attendance-visual-bar-card">
          <div class="bar-title-row">
            <h4>Proporción Visual de Asistencias</h4>
            <span class="ratio-tag">{{ activeMetrics.presentesPct }}% Presentes</span>
          </div>

          <div class="attendance-multi-bar">
            <div
              class="bar-seg present"
              :style="{ width: `${activeMetrics.presentesPct}%` }"
              title="Asistencias"
            ></div>
            <div
              class="bar-seg late"
              :style="{ width: `${activeMetrics.retardosPct}%` }"
              title="Retardos"
            ></div>
            <div
              class="bar-seg absent"
              :style="{ width: `${activeMetrics.faltasPct}%` }"
              title="Faltas"
            ></div>
          </div>

          <div class="bar-legend">
            <div class="leg-item">
              <span class="dot green"></span>
              <span>Asistencias: <strong>{{ activeMetrics.presentes }} ({{ activeMetrics.presentesPct }}%)</strong></span>
            </div>
            <div class="leg-item">
              <span class="dot yellow"></span>
              <span>Retardos: <strong>{{ activeMetrics.retardos }} ({{ activeMetrics.retardosPct }}%)</strong></span>
            </div>
            <div class="leg-item">
              <span class="dot red"></span>
              <span>Faltas: <strong>{{ activeMetrics.faltas }} ({{ activeMetrics.faltasPct }}%)</strong></span>
            </div>
          </div>
        </div>
      </div>

      <!-- ASISTENCIA POR TALLER CULTURAL -->
      <div class="workshop-attendance-section">
        <div class="section-title-row">
          <div>
            <h3>Asistencia y Permanencia por Taller</h3>
            <p>Monitoreo del índice de presentismo de cada curso cultural ofertado.</p>
          </div>
        </div>

        <div class="table-container">
          <table class="modern-table">
            <thead>
              <tr>
                <th>Taller Cultural</th>
                <th>Total Clases Registradas</th>
                <th>Presentes</th>
                <th>Retardos</th>
                <th>Faltas</th>
                <th style="text-align: right; padding-right: 20px;">Índice de Asistencia</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="ws in attendanceByWorkshop" :key="ws.id">
                <td>
                  <strong>{{ ws.nombre }}</strong>
                </td>
                <td>{{ ws.total }}</td>
                <td><span class="cell-sub text-success">{{ ws.presentCount }}</span></td>
                <td><span class="cell-sub text-amber">{{ ws.lateCount }}</span></td>
                <td><span class="cell-sub text-danger">{{ ws.absentCount }}</span></td>
                <td style="text-align: right; padding-right: 20px;">
                  <div class="rate-badge-wrap">
                    <span
                      class="status"
                      :class="{
                        paid: ws.rate >= 80,
                        pending: ws.rate >= 60 && ws.rate < 80,
                        inactive: ws.rate < 60
                      }"
                    >
                      {{ ws.rate }}%
                    </span>
                  </div>
                </td>
              </tr>
              <tr v-if="attendanceByWorkshop.length === 0">
                <td colspan="6" class="empty-table-cell">
                  No se tienen registros de asistencia asociados a los talleres en el periodo seleccionado.
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- ANÁLISIS FINANCIERO Y GRÁFICAS DE COBROS DEL PERIODO -->
      <div class="financial-reports-section">
        <div class="section-title-row">
          <div>
            <h3>Resumen Financiero y Gráficas de Cobros</h3>
            <p>Ingresos por taller, recaudación mensual y estado de cobros para {{ activePeriodLabel }}.</p>
          </div>
        </div>

        <FinancialChartsSection
          v-model:period-mode="periodMode"
          v-model:selected-year="selectedYear"
          :cursos="data.cursos || []"
          :ofertas="data.ofertas || []"
          :grupos="data.grupos || []"
          :inscripciones="data.inscripciones || []"
          :pagos="data.pagos || []"
          :show-period-selector="false"
          :reference-date="effectiveReferenceDate"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.reports-period-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  padding: 14px 16px;
  margin-bottom: 20px;
  border-radius: 14px;
  background: var(--app-surface-muted, #f8fafc);
  border: 1px solid var(--app-border, #e2e8f0);
}

.reports-period-meta {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.period-pill-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  width: fit-content;
  padding: 4px 10px;
  border-radius: 999px;
  background: color-mix(in srgb, var(--app-accent, #6366f1) 12%, transparent);
  color: var(--app-accent, #4338ca);
  font-size: 12px;
  font-weight: 700;
}

.reports-period-meta small {
  font-size: 11.5px;
  color: var(--app-muted, #64748b);
}

.reports-period-controls {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.period-segmented-control {
  display: inline-flex;
  background: var(--app-surface, #ffffff);
  border: 1px solid var(--app-border, #dbe2ec);
  border-radius: 10px;
  padding: 3px;
  gap: 3px;
}

.period-seg-btn {
  border: none;
  background: transparent;
  color: var(--app-muted, #475569);
  font-size: 12px;
  font-weight: 600;
  padding: 6px 12px;
  border-radius: 7px;
  cursor: pointer;
  transition: background-color 0.16s ease, color 0.16s ease;
}

.period-seg-btn.active {
  background: var(--app-accent, #4f46e5);
  color: #ffffff;
}

.historical-year-select-wrap {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  font-weight: 600;
  color: var(--app-muted, #475569);
}

.historical-year-select {
  padding: 6px 10px;
  border-radius: 9px;
  border: 1px solid var(--app-border, #cbd5e1);
  background: var(--app-surface, #ffffff);
  color: var(--app-text, #0f172a);
  font-size: 12.5px;
  font-weight: 700;
  cursor: pointer;
  outline: none;
}

.historical-year-select:focus {
  border-color: var(--app-accent, #4f46e5);
}

.financial-reports-section {
  margin-top: 24px;
  padding-top: 22px;
  border-top: 1px solid var(--app-border, #edf0f4);
}

.special-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(230px, 1fr));
  gap: 16px;
  margin-top: 18px;
}

.special-card {
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 14px;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.03);
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.special-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 20px rgba(0, 0, 0, 0.06);
}

.card-icon-wrap {
  width: 44px;
  height: 44px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 6px;
}

.card-icon-wrap.indigo { background: #eef2ff; color: #6366f1; }
.card-icon-wrap.green { background: #ecfdf5; color: #10b981; }
.card-icon-wrap.amber { background: #fffbeb; color: #f59e0b; }

.special-card h3 {
  font-size: 13px;
  font-weight: 600;
  color: #64748b;
  margin: 0;
  text-transform: uppercase;
  letter-spacing: 0.4px;
}

.card-amount {
  font-size: 22px;
  font-weight: 800;
  margin: 2px 0;
  line-height: 1.2;
}

.text-indigo { color: #4338ca !important; }
.text-success { color: #16a34a !important; }
.text-amber { color: #d97706 !important; }
.text-danger { color: #dc2626 !important; }

.card-sub {
  font-size: 11.5px;
  color: #94a3b8;
  margin-bottom: 8px;
}

.special-card button {
  margin-top: auto;
  padding: 8px 12px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
  background: #f8fafc;
  color: #334155;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: space-between;
  transition: background-color 0.2s ease, color 0.2s ease, border-color 0.2s ease;
}

.special-card button:hover {
  background: #4f46e5;
  color: #ffffff;
  border-color: #4f46e5;
}

/* REPORT TOOL */
.report-interactive-box {
  margin-top: 28px;
  padding-top: 22px;
  border-top: 1px solid #edf0f4;
}

.report-box-header h3 {
  margin: 0 0 4px;
  font-size: 16px;
  color: #0f172a;
}

.report-box-header p {
  margin: 0 0 16px;
  font-size: 12px;
  color: #64748b;
}

.report-controls {
  display: flex;
  align-items: flex-end;
  gap: 14px;
  flex-wrap: wrap;
  margin-bottom: 20px;
}

.date-field {
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.date-field label {
  font-size: 12px;
  font-weight: 600;
  color: #475569;
}

.date-field input {
  padding: 9px 12px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  background: white;
  font-size: 13px;
  color: #1e293b;
  outline: none;
}

.date-field input:focus {
  border-color: #4f46e5;
}

.btn-generate {
  height: 39px;
  padding: 0 16px;
}

/* METRICS GRID */
.report-metrics-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 14px;
  margin-bottom: 22px;
}

.metric-box {
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.metric-icon-wrap {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 4px;
}

.metric-box.total .metric-icon-wrap { background: #eef2ff; color: #4f46e5; }
.metric-box.present .metric-icon-wrap { background: #ecfdf5; color: #10b981; }
.metric-box.late .metric-icon-wrap { background: #fffbeb; color: #f59e0b; }
.metric-box.absent .metric-icon-wrap { background: #fef2f2; color: #ef4444; }

.metric-box span {
  font-size: 11.5px;
  font-weight: 600;
  color: #64748b;
  text-transform: uppercase;
}

.metric-box strong {
  font-size: 20px;
  color: #0f172a;
}

.metric-box small {
  font-size: 11px;
  color: #94a3b8;
}

/* ATTENDANCE MULTI BAR */
.attendance-visual-bar-card {
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 20px;
  margin-bottom: 26px;
}

.bar-title-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 14px;
}

.bar-title-row h4 {
  margin: 0;
  font-size: 14px;
  color: #0f172a;
}

.ratio-tag {
  font-size: 11.5px;
  font-weight: 700;
  background: #ecfdf5;
  color: #065f46;
  padding: 3px 9px;
  border-radius: 20px;
}

.attendance-multi-bar {
  height: 14px;
  background: #f1f5f9;
  border-radius: 8px;
  overflow: hidden;
  display: flex;
  margin-bottom: 14px;
}

.bar-seg.present { background: #10b981; }
.bar-seg.late { background: #f59e0b; }
.bar-seg.absent { background: #ef4444; }

.bar-legend {
  display: flex;
  gap: 20px;
  flex-wrap: wrap;
}

.leg-item {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: #475569;
}

.dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
}

.dot.green { background: #10b981; }
.dot.yellow { background: #f59e0b; }
.dot.red { background: #ef4444; }

/* WORKSHOP ATTENDANCE */
.workshop-attendance-section {
  margin-top: 10px;
  padding-top: 22px;
  border-top: 1px solid #edf0f4;
}

.section-title-row {
  margin-bottom: 16px;
}

.section-title-row h3 {
  margin: 0 0 4px;
  font-size: 16px;
  color: #0f172a;
}

.section-title-row p {
  margin: 0;
  font-size: 12px;
  color: #64748b;
}

.rate-badge-wrap {
  display: inline-flex;
  justify-content: flex-end;
}

:global([data-theme="dark"]) .special-card,
:global([data-theme="dark"]) .metric-box,
:global([data-theme="dark"]) .attendance-visual-bar-card,
:global([data-theme="dark"]) .workshop-attendance-section,
:global([data-theme="dark"]) .report-interactive-box {
  background: #0f172a !important;
  border-color: #1e293b !important;
  color: #f1f5f9 !important;
}

:global([data-theme="dark"]) .special-card h3,
:global([data-theme="dark"]) .metric-box span,
:global([data-theme="dark"]) .report-box-header p,
:global([data-theme="dark"]) .section-title-row p,
:global([data-theme="dark"]) .leg-item {
  color: #94a3b8 !important;
}

:global([data-theme="dark"]) .special-card .card-amount,
:global([data-theme="dark"]) .metric-box strong,
:global([data-theme="dark"]) .report-box-header h3,
:global([data-theme="dark"]) .section-title-row h3,
:global([data-theme="dark"]) .bar-title-row h4 {
  color: #f8fafc !important;
}

:global([data-theme="dark"]) .special-card button {
  background: #1e293b !important;
  border-color: #334155 !important;
  color: #cbd5e1 !important;
}

:global([data-theme="dark"]) .special-card button:hover {
  background: #4f46e5 !important;
  color: #ffffff !important;
}

:global([data-theme="dark"]) .date-field input {
  background: #1e293b !important;
  border-color: #334155 !important;
  color: #f8fafc !important;
}

:global([data-theme="dark"]) .date-field label {
  color: #94a3b8 !important;
}
</style>
