<script setup>
import { reactive, ref, computed, watch } from 'vue'
import { X, Clock, AlertTriangle, CheckCircle2, Lock } from 'lucide-vue-next'
import {
  DEFAULT_COSTO_INSCRIPCION,
  DEFAULT_COSTO_MENSUALIDAD,
  DEFAULT_COSTO_RECARGO,
  formatMxn
} from '../../../utils/workshopBilling.js'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  isSaving: {
    type: Boolean,
    default: false
  },
  pago: {
    type: Object,
    default: null
  }
})

const emit = defineEmits(['close', 'save'])

const workshopBilling = computed(() => {
  const cobraInscripcion =
    props.pago?.cobraInscripcion !== undefined && props.pago?.cobraInscripcion !== null
      ? Boolean(props.pago.cobraInscripcion)
      : true
  const costoInscripcion =
    props.pago?.costoInscripcion !== undefined && props.pago?.costoInscripcion !== null
      ? Number(props.pago.costoInscripcion)
      : DEFAULT_COSTO_INSCRIPCION
  const costoMensualidad =
    props.pago?.costoMensualidad !== undefined && props.pago?.costoMensualidad !== null
      ? Number(props.pago.costoMensualidad)
      : DEFAULT_COSTO_MENSUALIDAD
  return { cobraInscripcion, costoInscripcion, costoMensualidad }
})

const form = reactive({
  id: null,
  inscripcionId: null,
  referencia: '',
  tipoPago: 'MENSUALIDAD',
  periodo: '',
  monto: DEFAULT_COSTO_MENSUALIDAD,
  estado: 'PAGADO',
  fechaPago: '',
  fechaVencimiento: ''
})

const errors = ref({})

function computeAutomaticStatus() {
  if (form.fechaPago) {
    form.estado = 'PAGADO'
  } else if (form.fechaVencimiento) {
    const today = new Date().toISOString().slice(0, 10)
    form.estado = form.fechaVencimiento < today ? 'VENCIDO' : 'PENDIENTE'
  } else {
    form.estado = 'PENDIENTE'
  }
}

watch(
  () => props.pago,
  (val) => {
    if (val) {
      form.id = val.id
      form.inscripcionId = val.inscripcionId
      form.referencia = val.referencia || ''
      form.tipoPago = val.tipoPago || 'MENSUALIDAD'
      form.periodo = val.periodo || ''
      form.monto = val.monto !== undefined && val.monto !== null
        ? Number(val.monto)
        : (val.tipoPago === 'INSCRIPCION' ? workshopBilling.value.costoInscripcion : workshopBilling.value.costoMensualidad)
      form.fechaPago = val.fechaPago ? val.fechaPago.slice(0, 10) : ''
      form.fechaVencimiento = val.fechaVencimiento ? val.fechaVencimiento.slice(0, 10) : ''
      computeAutomaticStatus()
      errors.value = {}
    }
  },
  { immediate: true }
)

watch(
  () => [form.fechaPago, form.fechaVencimiento],
  () => {
    computeAutomaticStatus()
  }
)

function onPaymentConceptChange() {
  if (form.tipoPago === 'INSCRIPCION') {
    form.monto = workshopBilling.value.costoInscripcion
  } else if (form.tipoPago === 'MENSUALIDAD') {
    form.monto = workshopBilling.value.costoMensualidad
  } else if (form.tipoPago === 'RECARGO') {
    form.monto = DEFAULT_COSTO_RECARGO
  }
}

function blockInvalidNumberKeys(event) {
  if (['e', 'E', '+', '-'].includes(event.key)) {
    event.preventDefault()
  }
}

function validate() {
  errors.value = {}
  if (!form.periodo?.trim()) errors.value.periodo = 'El periodo es obligatorio.'
  if (form.monto === '' || form.monto === null || form.monto === undefined || Number(form.monto) < 0) {
    errors.value.monto = 'El monto debe ser válido.'
  }
  if (form.estado === 'PAGADO' && !form.fechaPago) {
    errors.value.fechaPago = 'Indica la fecha en que se realizó el pago.'
  }
  return Object.keys(errors.value).length === 0
}

function handleSubmit() {
  if (!validate()) return
  emit('save', {
    id: form.id,
    inscripcionId: form.inscripcionId,
    referencia: form.referencia || null,
    tipoPago: form.tipoPago,
    periodo: form.periodo.trim(),
    monto: Number(form.monto),
    estado: form.estado,
    fechaPago: form.fechaPago || null,
    fechaVencimiento: form.fechaVencimiento || null
  })
}
</script>

<template>
  <div
    v-if="show"
    class="modal-backdrop"
    @click.self="emit('close')"
  >
    <div class="modal-card modal-card-wide">
      <div class="modal-header">
        <h3>Modificar Registro de Pago</h3>
        <button
          class="modal-close"
          @click="emit('close')"
        >
          <X :size="20" />
        </button>
      </div>

      <form @submit.prevent="handleSubmit">
        <div class="modal-body">
          <!-- Info preview of student -->
          <div v-if="pago" class="selected-person-card" style="margin-bottom: 16px;">
            <div class="person-avatar">
              <img
                v-if="pago.fotoUrl"
                :src="pago.fotoUrl"
                alt="Foto"
                class="avatar-img-table"
              />
              <span v-else>{{ pago.alumno ? pago.alumno.charAt(0).toUpperCase() : 'A' }}</span>
            </div>
            <div class="person-details">
              <div class="name-row">
                <strong>{{ pago.alumno || 'Alumno' }}</strong>
                <span v-if="pago.matricula" class="tag-badge tag-student">{{ pago.matricula }}</span>
                <span
                  v-if="form.referencia"
                  class="tag-badge"
                  style="background: #eef2ff; color: #3730a3; font-family: monospace; font-weight: 700;"
                >
                  {{ form.referencia }}
                </span>
              </div>
              <span>{{ pago.taller || pago.grupo || 'Taller Cultural' }}</span>
            </div>
          </div>

          <div class="form-grid-3">
            <div class="field">
              <label>Concepto de Pago *</label>
              <select v-model="form.tipoPago" @change="onPaymentConceptChange">
                <option
                  v-if="workshopBilling.cobraInscripcion || form.tipoPago === 'INSCRIPCION'"
                  value="INSCRIPCION"
                >
                  INSCRIPCIÓN ({{ formatMxn(workshopBilling.costoInscripcion) }})
                </option>
                <option value="MENSUALIDAD">MENSUALIDAD ({{ formatMxn(workshopBilling.costoMensualidad) }})</option>
                <option value="CURSO_VERANO">CURSO DE VERANO (Monto Libre)</option>
                <option value="RECARGO">RECARGO / TRÁMITE ({{ formatMxn(DEFAULT_COSTO_RECARGO) }})</option>
              </select>
            </div>

            <div class="field">
              <label>
                Monto Pagado ($ MXN) *
                <span v-if="form.tipoPago === 'INSCRIPCION' || form.tipoPago === 'MENSUALIDAD'" class="badge-tag-fixed">Tarifa del Taller</span>
                <span v-else-if="form.tipoPago === 'CURSO_VERANO'" class="badge-tag-free">Libre</span>
              </label>
              <input
                v-model="form.monto"
                type="number"
                min="0"
                max="100000"
                step="0.01"
                :readonly="form.tipoPago === 'INSCRIPCION' || form.tipoPago === 'MENSUALIDAD'"
                :style="(form.tipoPago === 'INSCRIPCION' || form.tipoPago === 'MENSUALIDAD') ? 'background: #f8fafc;' : ''"
                :class="{ 'has-error': errors.monto }"
                @keydown="blockInvalidNumberKeys"
              />
              <span v-if="errors.monto" class="error-text">{{ errors.monto }}</span>
            </div>

            <!-- PERIODO DEL TALLER (BLOQUEADO / READONLY) -->
            <div class="field">
              <label>
                Periodo Escolar del Taller *
                <Lock :size="12" style="margin-left: 4px; color: #64748b;" />
              </label>
              <input
                v-model="form.periodo"
                type="text"
                readonly
                style="background: #f1f5f9; cursor: not-allowed; color: #334155; font-weight: 600;"
                :class="{ 'has-error': errors.periodo }"
              />
              <span v-if="errors.periodo" class="error-text">{{ errors.periodo }}</span>
              <small style="color: #64748b; font-size: 11px; margin-top: 2px; display: inline-flex; align-items: center; gap: 4px;">
                <Lock :size="11" style="flex-shrink: 0;" />
                <span>Según fecha de inicio del taller.</span>
              </small>
            </div>
          </div>

          <div class="form-grid-3">
            <!-- ESTADO DEL PAGO (AUTOMÁTICO / NO SELECCIONABLE) -->
            <div class="field">
              <label>Estado del Registro</label>
              <div
                v-if="form.estado === 'PAGADO'"
                style="padding: 9px 12px; background: #f0fdf4; border: 1px solid #bbf7d0; border-radius: 6px; display: flex; align-items: center; gap: 6px; font-weight: 600; font-size: 13px; color: #166534;"
              >
                <CheckCircle2 :size="16" /> PAGADO (Completado)
              </div>
              <div
                v-else-if="form.estado === 'VENCIDO'"
                style="padding: 9px 12px; background: #fef2f2; border: 1px solid #fecaca; border-radius: 6px; display: flex; align-items: center; gap: 6px; font-weight: 600; font-size: 13px; color: #b91c1c;"
              >
                <AlertTriangle :size="16" /> VENCIDO (En Mora)
              </div>
              <div
                v-else
                style="padding: 9px 12px; background: #fefce8; border: 1px solid #fef08a; border-radius: 6px; display: flex; align-items: center; gap: 6px; font-weight: 600; font-size: 13px; color: #854d0e;"
              >
                <Clock :size="16" /> PENDIENTE (Por Cobrar)
              </div>
              <small style="color: #64748b; font-size: 11px; margin-top: 2px;">
                Asignado automáticamente según la fecha pagada.
              </small>
            </div>

            <div class="field">
              <label>
                Fecha Pagada (Modificar Fecha de Pago) *
              </label>
              <input
                v-model="form.fechaPago"
                type="date"
                :class="{ 'has-error': errors.fechaPago }"
              />
              <span v-if="errors.fechaPago" class="error-text">{{ errors.fechaPago }}</span>
              <small style="color: #64748b; font-size: 11px; margin-top: 2px;">
                Permite rectificar la fecha exacta en que se recibió el cobro.
              </small>
            </div>

            <div class="field">
              <label>Fecha de Vencimiento de este Concepto</label>
              <input
                v-model="form.fechaVencimiento"
                type="date"
              />
              <small style="color: #64748b; font-size: 11px; margin-top: 2px;">
                Fecha límite asignada según el concepto de pago.
              </small>
            </div>
          </div>
        </div>

        <div class="modal-footer">
          <button
            type="button"
            class="btn-cancel"
            @click="emit('close')"
          >
            Cancelar
          </button>
          <button
            type="submit"
            class="btn-primary"
            :disabled="isSaving"
          >
            {{ isSaving ? 'Guardando...' : 'Guardar Cambios' }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>
