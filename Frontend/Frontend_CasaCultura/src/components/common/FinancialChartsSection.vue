<script setup>
import { computed, ref, watch } from 'vue'
import { BookOpen, Calendar, History, TrendingUp } from 'lucide-vue-next'
import {
  computeFinancialSnapshot,
  formatCurrencyMXN
} from '../../utils/financialAnalytics.js'
import { getCurrentMexicoYear } from '../../utils/academicCycle.js'

const props = defineProps({
  cursos: {
    type: Array,
    default: () => []
  },
  ofertas: {
    type: Array,
    default: () => []
  },
  grupos: {
    type: Array,
    default: () => []
  },
  inscripciones: {
    type: Array,
    default: () => []
  },
  pagos: {
    type: Array,
    default: () => []
  },
  periodMode: {
    type: String,
    default: 'LAST_12_MONTHS' // 'LAST_12_MONTHS' | 'YEAR'
  },
  selectedYear: {
    type: Number,
    default: null
  },
  showPeriodSelector: {
    type: Boolean,
    default: true
  },
  compact: {
    type: Boolean,
    default: false
  },
  referenceDate: {
    type: Date,
    default: null
  }
})

const emit = defineEmits(['update:periodMode', 'update:selectedYear', 'period-change'])

const internalMode = ref(props.periodMode || 'LAST_12_MONTHS')
const internalYear = ref(props.selectedYear || getCurrentMexicoYear(props.referenceDate || new Date()))
const selectedMetric = ref('revenue') // 'revenue' | 'students'
const hoveredBar = ref(null)
const hoveredMonth = ref(null)

// Unique SVG gradient ID per component instance to avoid collisions when mounted multiple times
const gradientId = `sigecAreaGrad-${Math.random().toString(36).slice(2, 8)}`

watch(
  () => props.periodMode,
  (val) => {
    if (val && val !== internalMode.value) internalMode.value = val
  }
)

watch(
  () => props.selectedYear,
  (val) => {
    if (val && Number(val) !== Number(internalYear.value)) internalYear.value = Number(val)
  }
)

const effectiveReferenceDate = computed(() => props.referenceDate || new Date())

const snapshot = computed(() =>
  computeFinancialSnapshot({
    cursos: props.cursos,
    ofertas: props.ofertas,
    grupos: props.grupos,
    inscripciones: props.inscripciones,
    pagos: props.pagos,
    mode: internalMode.value,
    selectedYear: internalYear.value,
    referenceDate: effectiveReferenceDate.value
  })
)

const availableYears = computed(() => snapshot.value.availableYears)

watch(
  availableYears,
  (years) => {
    if (years.length > 0 && !years.includes(Number(internalYear.value))) {
      internalYear.value = years[0]
    }
  },
  { immediate: true }
)

function setPeriodMode(mode) {
  internalMode.value = mode
  emit('update:periodMode', mode)
  emit('period-change', {
    mode,
    year: Number(internalYear.value),
    window: snapshot.value.window
  })
}

function onYearSelect(event) {
  const yr = Number(event.target.value)
  internalYear.value = yr
  internalMode.value = 'YEAR'
  emit('update:selectedYear', yr)
  emit('update:periodMode', 'YEAR')
  emit('period-change', {
    mode: 'YEAR',
    year: yr,
    window: snapshot.value.window
  })
}

// 1. Workshop Bar Chart helpers
const workshopStats = computed(() => snapshot.value.workshopStats)

const maxWorkshopValue = computed(() => {
  if (!workshopStats.value.length) return 1
  const vals = workshopStats.value.map((w) => (selectedMetric.value === 'revenue' ? w.ingresos : w.alumnos))
  const max = Math.max(...vals, 0)
  return max === 0 ? 1 : max
})

// 2. Unified SVG Line Chart coordinates (exact 1:1 alignment between circles and X-axis month labels)
const SVG_WIDTH = 600
const SVG_HEIGHT = 238
const PAD_LEFT = 28
const PAD_RIGHT = 28
const PLOT_TOP = 24
const PLOT_BOTTOM = 190
const USABLE_WIDTH = SVG_WIDTH - PAD_LEFT - PAD_RIGHT
const USABLE_HEIGHT = PLOT_BOTTOM - PLOT_TOP

const maxMonthlyTotal = computed(() => {
  const vals = snapshot.value.monthlySeries.map((m) => m.total)
  const max = Math.max(...vals, 0)
  return max === 0 ? 1000 : max
})

const linePoints = computed(() => {
  const series = snapshot.value.monthlySeries
  if (!series.length) return []
  const denom = Math.max(1, series.length - 1)
  return series.map((m, idx) => {
    const x = Number((PAD_LEFT + (idx * USABLE_WIDTH) / denom).toFixed(2))
    const ratio = m.total / maxMonthlyTotal.value
    const y = Number((PLOT_BOTTOM - ratio * USABLE_HEIGHT).toFixed(2))
    const tooltipLeftPct = Math.min(86, Math.max(14, (x / SVG_WIDTH) * 100))
    return {
      ...m,
      x,
      y,
      tooltipLeftPct
    }
  })
})

const svgPolylineString = computed(() => linePoints.value.map((p) => `${p.x},${p.y}`).join(' '))

const svgAreaString = computed(() => {
  if (!linePoints.value.length) return ''
  const first = linePoints.value[0]
  const last = linePoints.value[linePoints.value.length - 1]
  const pts = linePoints.value.map((p) => `${p.x},${p.y}`).join(' ')
  return `${first.x},${PLOT_BOTTOM} ${pts} ${last.x},${PLOT_BOTTOM}`
})

// 3. Payment status donut distribution
const paymentDistribution = computed(() => snapshot.value.paymentDistribution)

defineExpose({
  snapshot,
  linePoints
})
</script>

<template>
  <div class="financial-charts-wrapper" :class="{ 'is-compact': compact }">
    <!-- Selector de Periodo: Últimos 12 meses vs Histórico por Año -->
    <div v-if="showPeriodSelector" class="financial-period-bar" data-testid="financial-period-bar">
      <div class="period-segmented" role="group" aria-label="Periodo de análisis financiero">
        <button
          type="button"
          class="period-seg-btn"
          :class="{ active: internalMode === 'LAST_12_MONTHS' }"
          :aria-pressed="internalMode === 'LAST_12_MONTHS'"
          data-testid="period-last-12-btn"
          @click="setPeriodMode('LAST_12_MONTHS')"
        >
          <Calendar :size="14" />
          <span>Últimos 12 meses</span>
        </button>

        <button
          type="button"
          class="period-seg-btn"
          :class="{ active: internalMode === 'YEAR' }"
          :aria-pressed="internalMode === 'YEAR'"
          data-testid="period-historical-btn"
          @click="setPeriodMode('YEAR')"
        >
          <History :size="14" />
          <span>Histórico por Año</span>
        </button>
      </div>

      <div class="period-meta-right">
        <div v-if="internalMode === 'YEAR'" class="historical-year-picker">
          <label for="financial-historical-year">Año:</label>
          <select
            id="financial-historical-year"
            :value="internalYear"
            data-testid="historical-year-select"
            @change="onYearSelect"
          >
            <option v-for="yr in availableYears" :key="yr" :value="yr">
              {{ yr }}
            </option>
          </select>
        </div>

        <span class="period-range-pill" data-testid="period-range-pill">
          {{ snapshot.window.shortLabel }}
        </span>
      </div>
    </div>

    <!-- Grid de 3 Gráficas Financieras -->
    <section class="fin-charts-grid">
      <!-- 1. GRÁFICA DE BARRAS: INGRESOS / ALUMNOS POR TALLER -->
      <div class="fin-panel" data-testid="chart-ingresos-taller">
        <div class="fin-panel-header">
          <div>
            <h3>{{ selectedMetric === 'revenue' ? 'Ingresos por Taller' : 'Alumnos por Taller' }}</h3>
            <p>{{ selectedMetric === 'revenue' ? snapshot.window.subtitle : 'Inscritos activos por disciplina' }}</p>
          </div>

          <select
            v-model="selectedMetric"
            class="fin-metric-select"
            aria-label="Métrica por taller"
          >
            <option value="revenue">Ingresos ($)</option>
            <option value="students">Alumnos Inscritos</option>
          </select>
        </div>

        <div v-if="workshopStats.length" class="fin-bar-chart">
          <div
            v-for="taller in workshopStats"
            :key="taller.id"
            class="fin-bar-column"
            @mouseenter="hoveredBar = taller"
            @mouseleave="hoveredBar = null"
          >
            <div v-if="hoveredBar?.id === taller.id" class="fin-bar-tooltip">
              <strong>{{ taller.nombre }}</strong>
              <span>
                {{
                  selectedMetric === 'revenue'
                    ? formatCurrencyMXN(taller.ingresos)
                    : `${taller.alumnos} alumno(s)`
                }}
              </span>
            </div>

            <div class="fin-bar-track">
              <div
                class="fin-bar-fill"
                :style="{
                  height: `${Math.max(8, ((selectedMetric === 'revenue' ? taller.ingresos : taller.alumnos) / maxWorkshopValue) * 100)}%`,
                  backgroundColor: selectedMetric === 'revenue' ? '#6366f1' : '#3b82f6'
                }"
              ></div>
            </div>
            <span class="fin-bar-label" :title="taller.nombre">{{ taller.shortName }}</span>
          </div>
        </div>

        <div v-else class="fin-empty-chart">
          <BookOpen :size="30" />
          <p>No hay talleres registrados en el catálogo aún.</p>
        </div>
      </div>

      <!-- 2. GRÁFICA DE LÍNEA: PAGOS POR MES (ALINEACIÓN EXACTA SVG) -->
      <div class="fin-panel" data-testid="chart-pagos-mes">
        <div class="fin-panel-header">
          <div>
            <h3>Pagos por Mes</h3>
            <p data-testid="pagos-mes-subtitle">{{ snapshot.window.subtitle }}</p>
          </div>
          <span class="fin-chart-tag">
            <TrendingUp :size="13" />
            <span>{{ formatCurrencyMXN(snapshot.totalPaidRevenue) }}</span>
          </span>
        </div>

        <div class="fin-line-chart-container">
          <!-- Tooltip interactivo -->
          <div
            v-if="hoveredMonth"
            class="fin-month-tooltip"
            data-testid="month-tooltip"
            :style="{ left: `${hoveredMonth.tooltipLeftPct}%` }"
          >
            <strong>{{ hoveredMonth.fullLabel }}</strong>
            <span>{{ formatCurrencyMXN(hoveredMonth.total) }} MXN · {{ hoveredMonth.paidCount }} {{ hoveredMonth.paidCount === 1 ? 'pago' : 'pagos' }}</span>
          </div>

          <!-- SVG unificado: puntos y etiquetas X usan exactamente el mismo pt.x -->
          <svg
            :viewBox="`0 0 ${SVG_WIDTH} ${SVG_HEIGHT}`"
            class="fin-line-svg"
            role="img"
            :aria-label="`Gráfica de pagos por mes: ${snapshot.window.label}`"
            @mouseleave="hoveredMonth = null"
          >
            <defs>
              <linearGradient :id="gradientId" x1="0%" y1="0%" x2="0%" y2="100%">
                <stop offset="0%" stop-color="#6366f1" stop-opacity="0.32" />
                <stop offset="100%" stop-color="#6366f1" stop-opacity="0.02" />
              </linearGradient>
            </defs>

            <!-- Líneas guía horizontales -->
            <line :x1="PAD_LEFT" y1="32" :x2="SVG_WIDTH - PAD_RIGHT" y2="32" class="fin-grid-line" stroke-dasharray="4 4" />
            <line :x1="PAD_LEFT" y1="111" :x2="SVG_WIDTH - PAD_RIGHT" y2="111" class="fin-grid-line" stroke-dasharray="4 4" />
            <line :x1="PAD_LEFT" :y1="PLOT_BOTTOM" :x2="SVG_WIDTH - PAD_RIGHT" :y2="PLOT_BOTTOM" class="fin-axis-baseline" />

            <!-- Guías verticales tenues alineadas a cada mes -->
            <line
              v-for="pt in linePoints"
              :key="`guide-${pt.key}`"
              :x1="pt.x"
              :y1="PLOT_TOP"
              :x2="pt.x"
              :y2="PLOT_BOTTOM"
              class="fin-vertical-guide"
              :class="{ active: hoveredMonth?.key === pt.key }"
            />

            <!-- Área bajo la curva -->
            <polygon v-if="linePoints.length" :points="svgAreaString" :fill="`url(#${gradientId})`" />

            <!-- Curva principal -->
            <polyline
              v-if="linePoints.length"
              :points="svgPolylineString"
              fill="none"
              stroke="#6366f1"
              stroke-width="3"
              stroke-linecap="round"
              stroke-linejoin="round"
            />

            <!-- Nodos + zonas de interacción + etiquetas X en el mismo pt.x -->
            <g
              v-for="pt in linePoints"
              :key="pt.key"
              class="fin-month-group"
              @mouseenter="hoveredMonth = pt"
            >
              <!-- Área de captura amplia por columna para tooltip cómodo -->
              <rect
                :x="pt.x - 22"
                :y="PLOT_TOP - 8"
                width="44"
                :height="SVG_HEIGHT - PLOT_TOP"
                fill="transparent"
                class="fin-hit-zone"
              />

              <circle
                :cx="pt.x"
                :cy="pt.y"
                :r="hoveredMonth?.key === pt.key ? 7 : 5"
                class="fin-data-circle"
                :class="{ active: hoveredMonth?.key === pt.key }"
                :data-month-key="pt.key"
                tabindex="0"
                @focus="hoveredMonth = pt"
                @blur="hoveredMonth = null"
              />

              <text
                :x="pt.x"
                y="212"
                text-anchor="middle"
                class="fin-axis-label"
                :class="{ active: hoveredMonth?.key === pt.key }"
                :data-axis-key="pt.key"
              >
                {{ pt.axisLabel }}
              </text>

              <text
                v-if="pt.yearTag"
                :x="pt.x"
                y="228"
                text-anchor="middle"
                class="fin-axis-year-tag"
              >
                '{{ pt.yearTag }}
              </text>
            </g>
          </svg>
        </div>
      </div>

      <!-- 3. DONA: ESTADO DE COBROS -->
      <div class="fin-panel fin-donut-panel" data-testid="chart-estado-cobros">
        <div class="fin-panel-header">
          <div>
            <h3>Estado de Cobros</h3>
            <p>Distribución del periodo ({{ paymentDistribution.total }} mov.)</p>
          </div>
        </div>

        <div class="fin-donut-section">
          <div
            class="fin-donut"
            :style="{ background: paymentDistribution.conicGradient }"
          >
            <div class="fin-donut-center">
              <strong>{{ paymentDistribution.pagadosPct }}%</strong>
              <small>Al corriente</small>
            </div>
          </div>

          <div class="fin-legend">
            <div class="fin-legend-row">
              <span class="fin-dot green"></span>
              <span>Pagados</span>
              <strong>{{ paymentDistribution.pagados }} ({{ paymentDistribution.pagadosPct }}%)</strong>
            </div>

            <div class="fin-legend-row">
              <span class="fin-dot yellow"></span>
              <span>Pendientes</span>
              <strong>{{ paymentDistribution.pendientes }} ({{ paymentDistribution.pendientesPct }}%)</strong>
            </div>

            <div class="fin-legend-row">
              <span class="fin-dot red"></span>
              <span>Vencidos</span>
              <strong>{{ paymentDistribution.vencidos }} ({{ paymentDistribution.vencidosPct }}%)</strong>
            </div>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.financial-charts-wrapper {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.financial-period-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  padding: 10px 14px;
  border-radius: 12px;
  background: var(--surface-bg, #ffffff);
  border: 1px solid var(--border-color, #e2e8f0);
}

.period-segmented {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px;
  border-radius: 9px;
  background: var(--surface-subtle, #f1f5f9);
  border: 1px solid var(--border-color, #e2e8f0);
}

.period-seg-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border: none;
  border-radius: 7px;
  background: transparent;
  color: var(--text-secondary, #475569);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 0.16s ease, color 0.16s ease;
}

.period-seg-btn.active {
  background: var(--accent-primary, #4f46e5);
  color: #ffffff;
}

.period-meta-right {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.historical-year-picker {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-secondary, #475569);
}

.historical-year-picker select {
  padding: 5px 10px;
  border-radius: 8px;
  border: 1px solid var(--border-color, #cbd5e1);
  background: var(--surface-bg, #ffffff);
  color: var(--text-primary, #0f172a);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
}

.period-range-pill {
  display: inline-flex;
  align-items: center;
  padding: 4px 10px;
  border-radius: 999px;
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #3730a3);
  border: 1px solid var(--accent-soft-border, rgba(99, 102, 241, 0.2));
  font-size: 12px;
  font-weight: 700;
}

.fin-charts-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(0, 1.35fr) minmax(0, 0.85fr);
  gap: 16px;
}

.fin-panel {
  background: var(--surface-bg, #ffffff);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 14px;
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  min-width: 0;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.04);
}

.fin-panel-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 12px;
}

.fin-panel-header h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.fin-panel-header p {
  margin: 3px 0 0;
  font-size: 12px;
  color: var(--text-secondary, #64748b);
}

.fin-metric-select {
  padding: 5px 10px;
  border-radius: 8px;
  border: 1px solid var(--border-color, #cbd5e1);
  background: var(--surface-subtle, #f8fafc);
  color: var(--text-primary, #1e293b);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.fin-chart-tag {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 9px;
  border-radius: 999px;
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #3730a3);
  font-size: 11.5px;
  font-weight: 700;
  white-space: nowrap;
}

/* 1. Bar Chart */
.fin-bar-chart {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  height: 196px;
  padding-top: 22px;
  overflow-x: auto;
}

.fin-bar-column {
  flex: 1 0 42px;
  display: flex;
  flex-direction: column;
  align-items: center;
  height: 100%;
  position: relative;
}

.fin-bar-track {
  flex: 1;
  width: 100%;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  padding: 0 4px;
}

.fin-bar-fill {
  width: min(32px, 100%);
  border-radius: 6px 6px 2px 2px;
  transition: height 0.25s ease, opacity 0.16s ease;
}

.fin-bar-column:hover .fin-bar-fill {
  opacity: 0.88;
}

.fin-bar-label {
  margin-top: 8px;
  font-size: 11px;
  color: var(--text-secondary, #64748b);
  text-align: center;
  white-space: nowrap;
  max-width: 72px;
  overflow: hidden;
  text-overflow: ellipsis;
}

.fin-bar-tooltip {
  position: absolute;
  top: -4px;
  left: 50%;
  transform: translateX(-50%);
  z-index: 10;
  background: #0f172a;
  color: #ffffff;
  padding: 5px 9px;
  border-radius: 7px;
  font-size: 11px;
  white-space: nowrap;
  pointer-events: none;
  display: flex;
  flex-direction: column;
  align-items: center;
  box-shadow: 0 6px 16px rgba(15, 23, 42, 0.25);
}

.fin-empty-chart {
  flex: 1;
  min-height: 160px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: var(--text-muted, #94a3b8);
  text-align: center;
  font-size: 12.5px;
}

/* 2. Line Chart (Unified SVG) */
.fin-line-chart-container {
  position: relative;
  width: 100%;
  padding-top: 8px;
}

.fin-line-svg {
  display: block;
  width: 100%;
  height: auto;
  overflow: visible;
}

.fin-grid-line {
  stroke: var(--border-color, #e2e8f0);
  stroke-width: 1;
}

.fin-axis-baseline {
  stroke: var(--border-color, #cbd5e1);
  stroke-width: 1.25;
}

.fin-vertical-guide {
  stroke: transparent;
  stroke-width: 1;
  stroke-dasharray: 3 3;
  transition: stroke 0.14s ease;
}

.fin-vertical-guide.active {
  stroke: rgba(99, 102, 241, 0.45);
}

.fin-hit-zone {
  cursor: pointer;
}

.fin-data-circle {
  fill: #6366f1;
  stroke: var(--surface-bg, #ffffff);
  stroke-width: 2.5;
  cursor: pointer;
  transition: r 0.14s ease, fill 0.14s ease;
}

.fin-data-circle.active {
  fill: #4338ca;
}

.fin-axis-label {
  font-size: 12.5px;
  font-weight: 600;
  fill: var(--text-secondary, #64748b);
  user-select: none;
}

.fin-axis-label.active {
  fill: var(--accent-primary, #4f46e5);
  font-weight: 700;
}

.fin-axis-year-tag {
  font-size: 10px;
  font-weight: 700;
  fill: var(--text-muted, #94a3b8);
  user-select: none;
}

.fin-month-tooltip {
  position: absolute;
  top: 2px;
  transform: translateX(-50%);
  z-index: 12;
  background: #0f172a;
  color: #ffffff;
  padding: 6px 10px;
  border-radius: 8px;
  font-size: 11.5px;
  pointer-events: none;
  white-space: nowrap;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  box-shadow: 0 8px 20px rgba(15, 23, 42, 0.28);
}

/* 3. Donut Chart */
.fin-donut-section {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  margin-top: 6px;
}

.fin-donut {
  width: 136px;
  height: 136px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
}

.fin-donut-center {
  width: 92px;
  height: 92px;
  border-radius: 50%;
  background: var(--surface-bg, #ffffff);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
}

.fin-donut-center strong {
  font-size: 20px;
  line-height: 1.1;
  color: var(--text-primary, #0f172a);
}

.fin-donut-center small {
  font-size: 10.5px;
  color: var(--text-secondary, #64748b);
}

.fin-legend {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.fin-legend-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--text-secondary, #475569);
}

.fin-legend-row strong {
  margin-left: auto;
  color: var(--text-primary, #0f172a);
  font-weight: 700;
}

.fin-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  flex-shrink: 0;
}

.fin-dot.green { background: #16a34a; }
.fin-dot.yellow { background: #f59e0b; }
.fin-dot.red { background: #ef4444; }

@media (max-width: 1180px) {
  .fin-charts-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .fin-donut-panel {
    grid-column: 1 / -1;
  }
  .fin-donut-section {
    flex-direction: row;
    justify-content: center;
    gap: 28px;
  }
  .fin-legend {
    max-width: 260px;
  }
}

@media (max-width: 760px) {
  .fin-charts-grid {
    grid-template-columns: 1fr;
  }
  .fin-donut-section {
    flex-direction: column;
    gap: 14px;
  }
}
</style>
