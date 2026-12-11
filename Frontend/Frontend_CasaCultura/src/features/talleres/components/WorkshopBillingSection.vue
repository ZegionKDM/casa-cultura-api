<script setup>
import { computed } from 'vue'
import { DollarSign, CheckCircle2, Ban, Calculator } from 'lucide-vue-next'
import {
  DEFAULT_COSTO_INSCRIPCION,
  DEFAULT_COSTO_MENSUALIDAD,
  buildBillingSummary,
  formatMxn
} from '../../../utils/workshopBilling.js'

const props = defineProps({
  cobraInscripcion: {
    type: Boolean,
    default: true
  },
  costoInscripcion: {
    type: [Number, String],
    default: DEFAULT_COSTO_INSCRIPCION
  },
  costoMensualidad: {
    type: [Number, String],
    default: DEFAULT_COSTO_MENSUALIDAD
  },
  fechaInicio: {
    type: String,
    default: ''
  },
  fechaFin: {
    type: String,
    default: ''
  },
  errors: {
    type: Object,
    default: () => ({})
  }
})

const emit = defineEmits([
  'update:cobraInscripcion',
  'update:costoInscripcion',
  'update:costoMensualidad'
])

function selectCobraInscripcion(val) {
  emit('update:cobraInscripcion', val)
  if (val) {
    const current = Number(props.costoInscripcion)
    if (!Number.isFinite(current) || current <= 0) {
      emit('update:costoInscripcion', DEFAULT_COSTO_INSCRIPCION)
    }
  }
  const currentMens = Number(props.costoMensualidad)
  if (!Number.isFinite(currentMens) || props.costoMensualidad === '' || props.costoMensualidad === null) {
    emit('update:costoMensualidad', DEFAULT_COSTO_MENSUALIDAD)
  }
}

function blockInvalidNumberKeys(event) {
  if (['e', 'E', '+', '-'].includes(event.key)) {
    event.preventDefault()
  }
}

const summary = computed(() =>
  buildBillingSummary({
    fechaInicio: props.fechaInicio,
    fechaFin: props.fechaFin,
    cobraInscripcion: props.cobraInscripcion,
    costoInscripcion: props.costoInscripcion,
    costoMensualidad: props.costoMensualidad
  })
)
</script>

<template>
  <div class="billing-config-card">
    <div class="billing-card-header">
      <div class="billing-header-icon">
        <DollarSign :size="18" />
      </div>
      <div>
        <strong>Configuración de Costos / Cuotas</strong>
        <p>Define si este taller cobra inscripción y las tarifas aplicables para el módulo de Pagos.</p>
      </div>
    </div>

    <!-- Switch / Selector ¿Este taller cobra inscripción? -->
    <div class="field billing-toggle-field">
      <label>¿Este taller cobra inscripción? *</label>
      <div class="billing-toggle-group" role="radiogroup" aria-label="¿Este taller cobra inscripción?">
        <button
          type="button"
          class="billing-toggle-btn"
          :class="{ active: cobraInscripcion === true }"
          :aria-pressed="cobraInscripcion === true"
          data-testid="toggle-cobra-si"
          @click="selectCobraInscripcion(true)"
        >
          <CheckCircle2 :size="16" />
          <div class="billing-toggle-text">
            <strong>Sí, cobra inscripción</strong>
            <small>El 1.er mes corresponde a la inscripción + mensualidades restantes</small>
          </div>
        </button>

        <button
          type="button"
          class="billing-toggle-btn"
          :class="{ active: cobraInscripcion === false }"
          :aria-pressed="cobraInscripcion === false"
          data-testid="toggle-cobra-no"
          @click="selectCobraInscripcion(false)"
        >
          <Ban :size="16" />
          <div class="billing-toggle-text">
            <strong>No cobra inscripción</strong>
            <small>Inscripción exenta; se cobran todas las mensualidades del ciclo</small>
          </div>
        </button>
      </div>
    </div>

    <!-- Campos de tarifas -->
    <div class="billing-inputs-stack">
      <div v-if="cobraInscripcion" class="field">
        <label for="billing-costo-inscripcion">Costo de Inscripción ($ MXN) *</label>
        <div class="currency-input-wrap">
          <span class="currency-prefix">$</span>
          <input
            id="billing-costo-inscripcion"
            :value="costoInscripcion"
            type="number"
            min="0"
            max="100000"
            step="0.01"
            placeholder="300.00"
            :class="{ 'has-error': errors.costoInscripcion }"
            @keydown="blockInvalidNumberKeys"
            @input="emit('update:costoInscripcion', $event.target.value === '' ? '' : Number($event.target.value))"
          />
          <span class="currency-suffix">MXN</span>
        </div>
        <span v-if="errors.costoInscripcion" class="error-text">{{ errors.costoInscripcion }}</span>
      </div>

      <div v-else class="exempt-inscription-pill">
        <Ban :size="14" />
        <span>Inscripción exenta / liberada (no se cobrará cuota de inscripción a los alumnos de este taller).</span>
      </div>

      <div class="field" style="margin-bottom: 0;">
        <label for="billing-costo-mensualidad">Costo de Mensualidad ($ MXN) *</label>
        <div class="currency-input-wrap">
          <span class="currency-prefix">$</span>
          <input
            id="billing-costo-mensualidad"
            :value="costoMensualidad"
            type="number"
            min="0"
            max="100000"
            step="0.01"
            placeholder="200.00"
            :class="{ 'has-error': errors.costoMensualidad }"
            @keydown="blockInvalidNumberKeys"
            @input="emit('update:costoMensualidad', $event.target.value === '' ? '' : Number($event.target.value))"
          />
          <span class="currency-suffix">MXN</span>
        </div>
        <span v-if="errors.costoMensualidad" class="error-text">{{ errors.costoMensualidad }}</span>
      </div>
    </div>

    <!-- Resumen automático de cobros del ciclo -->
    <div class="billing-summary-banner" data-testid="billing-summary">
      <Calculator :size="18" class="billing-summary-icon" />
      <div class="billing-summary-content">
        <div class="billing-summary-main">{{ summary.text }}</div>
        <div class="billing-summary-sub">
          Total estimado del ciclo por alumno: <strong>{{ formatMxn(summary.totalCiclo) }}</strong>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.billing-config-card {
  background: var(--bg-soft, #f8fafc);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 12px;
  padding: 16px 18px;
  margin-top: 14px;
  margin-bottom: 16px;
}

.billing-card-header {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}

.billing-header-icon {
  width: 34px;
  height: 34px;
  border-radius: 9px;
  background: rgba(79, 70, 229, 0.12);
  color: var(--primary, #4f46e5);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.billing-card-header strong {
  display: block;
  font-size: 14px;
  color: var(--text-primary, #0f172a);
}

.billing-card-header p {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--text-secondary, #64748b);
}

.billing-toggle-field {
  margin-bottom: 14px;
}

.billing-toggle-group {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.billing-toggle-btn {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 11px 13px;
  border-radius: 10px;
  border: 1.5px solid var(--border-color, #cbd5e1);
  background: var(--bg-card, #ffffff);
  color: var(--text-secondary, #475569);
  cursor: pointer;
  text-align: left;
  transition: all 0.18s ease;
}

.billing-toggle-btn:hover {
  border-color: var(--primary, #4f46e5);
}

.billing-toggle-btn.active {
  border-color: var(--primary, #4f46e5);
  background: rgba(79, 70, 229, 0.08);
  color: var(--primary, #3730a3);
  box-shadow: 0 0 0 3px rgba(79, 70, 229, 0.12);
}

.billing-toggle-btn svg {
  flex-shrink: 0;
  margin-top: 2px;
}

.billing-toggle-text strong {
  display: block;
  font-size: 13px;
  color: var(--text-primary, #0f172a);
}

.billing-toggle-btn.active .billing-toggle-text strong {
  color: var(--primary, #3730a3);
}

.billing-toggle-text small {
  display: block;
  margin-top: 2px;
  font-size: 11px;
  line-height: 1.35;
  color: var(--text-secondary, #64748b);
}

.billing-inputs-stack {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-bottom: 14px;
}

.currency-input-wrap {
  position: relative;
  display: flex;
  align-items: center;
}

.currency-prefix {
  position: absolute;
  left: 12px;
  font-weight: 700;
  font-size: 13px;
  color: var(--text-secondary, #64748b);
  pointer-events: none;
}

.currency-suffix {
  position: absolute;
  right: 12px;
  font-weight: 600;
  font-size: 11px;
  color: var(--text-secondary, #64748b);
  pointer-events: none;
}

.currency-input-wrap input {
  width: 100%;
  padding-left: 28px !important;
  padding-right: 48px !important;
  height: 40px;
  border-radius: 8px;
  font-weight: 600;
}

.exempt-inscription-pill {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 12px;
  border-radius: 8px;
  background: rgba(14, 165, 233, 0.1);
  border: 1px dashed rgba(14, 165, 233, 0.45);
  color: #0369a1;
  font-size: 12px;
  font-weight: 500;
}

.billing-summary-banner {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 11px 14px;
  border-radius: 10px;
  background: rgba(16, 185, 129, 0.1);
  border: 1px solid rgba(16, 185, 129, 0.32);
  color: #065f46;
}

.billing-summary-icon {
  flex-shrink: 0;
  margin-top: 2px;
  color: #059669;
}

.billing-summary-main {
  font-size: 13px;
  font-weight: 700;
  line-height: 1.4;
}

.billing-summary-sub {
  font-size: 11.5px;
  margin-top: 2px;
  opacity: 0.9;
}

:global([data-theme='dark']) .exempt-inscription-pill {
  background: rgba(56, 189, 248, 0.12);
  border-color: rgba(56, 189, 248, 0.35);
  color: #7dd3fc;
}

:global([data-theme='dark']) .billing-summary-banner {
  background: rgba(16, 185, 129, 0.14);
  border-color: rgba(52, 211, 153, 0.35);
  color: #a7f3d0;
}

:global([data-theme='dark']) .billing-toggle-btn.active {
  background: rgba(129, 140, 248, 0.16);
  color: #c7d2fe;
}

:global([data-theme='dark']) .billing-toggle-btn.active .billing-toggle-text strong {
  color: #e0e7ff;
}

@media (max-width: 640px) {
  .billing-toggle-group {
    grid-template-columns: 1fr;
  }
}
</style>
