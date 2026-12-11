<script setup>
import { reactive, ref, computed, watch } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import { calculateNextPaymentFolio } from '../../../utils/matriculaGenerator.js'
import { getNextPaymentFolio } from '../../../services/superAdminService.js'
import {
  X,
  Search,
  Check,
  CheckCircle2,
  Lock,
  Calendar,
  Sparkles
} from 'lucide-vue-next'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  isSaving: {
    type: Boolean,
    default: false
  },
  inscripciones: {
    type: Array,
    default: () => []
  },
  alumnos: {
    type: Array,
    default: () => []
  },
  pagos: {
    type: Array,
    default: () => []
  },
  grupos: {
    type: Array,
    default: () => []
  },
  ofertas: {
    type: Array,
    default: () => []
  },
  cursos: {
    type: Array,
    default: () => []
  },
  initialData: {
    type: Object,
    default: () => null
  }
})

const emit = defineEmits(['close', 'save'])

const searchStudent = ref('')
const selectedEnrollment = ref(null)

const form = reactive({
  inscripcionId: '',
  referencia: '',
  tipoPago: 'INSCRIPCION',
  periodo: '',
  fechaVencimiento: '',
  fechaPago: new Date().toISOString().slice(0, 10),
  estado: 'PAGADO',
  monto: 500
})

const errors = ref({})

async function syncNextPaymentFolio() {
  if (!props.show) return
  form.referencia = calculateNextPaymentFolio(props.pagos)
  try {
    const res = await getNextPaymentFolio()
    const serverFolio = res?.folio || res?.data?.folio
    if (props.show && typeof serverFolio === 'string' && serverFolio.trim()) {
      form.referencia = serverFolio.trim().toUpperCase()
    }
  } catch {
    // Respaldo silencioso con cálculo local basado en props.pagos
  }
}

function isFormDirty() {
  return Boolean(form.inscripcionId || (form.periodo && form.periodo !== 'Inscripción Semestral') || form.monto !== 500)
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => emit('close')
)

function getMonthName(baseDate, offsetMonths) {
  const d = new Date(baseDate.getFullYear(), baseDate.getMonth() + offsetMonths, 1)
  const monthName = d.toLocaleDateString('es-MX', { month: 'long', year: 'numeric' })
  return monthName.charAt(0).toUpperCase() + monthName.slice(1)
}

const filteredEnrollments = computed(() => {
  const q = searchStudent.value.trim().toLowerCase()
  const list = props.inscripciones.filter(i => i.estado === 'ACTIVA' || !i.estado)
  const allPagos = props.pagos || []
  const allGrupos = props.grupos || []
  const allOfertas = props.ofertas || []
  const allCursos = props.cursos || []
  const now = new Date()

  const mapped = list.map(i => {
    const al = props.alumnos.find(a => a.id === i.alumnoId)
    const per = al?.persona
    const grp = allGrupos.find(g => g.id === i.grupoId)
    const ofr = grp ? allOfertas.find(o => o.id === grp.ofertaId) : null
    const crs = ofr ? allCursos.find(c => c.id === ofr.cursoId) : null

    const isVerano = Boolean(
      /verano/i.test(ofr?.tipo || '') ||
      /verano/i.test(crs?.nombre || '') ||
      /verano/i.test(grp?.nombreGrupo || '') ||
      /verano/i.test(i.grupo || '')
    )

    const enrollmentPagos = allPagos.filter(p => p.inscripcionId === i.id && p.estado === 'PAGADO')
    const hasPaidInscripcion = enrollmentPagos.some(p => p.tipoPago === 'INSCRIPCION')
    const paidMonthsCount = enrollmentPagos.filter(p => p.tipoPago === 'MENSUALIDAD').length

    // Dates
    const startDate = ofr?.fechaInicio
      ? new Date(ofr.fechaInicio + 'T00:00:00')
      : (i.fechaInscripcion ? new Date(i.fechaInscripcion + 'T00:00:00') : new Date(now.getFullYear(), now.getMonth(), 1))
    const startDateStr = startDate.toISOString().slice(0, 10)

    let autoTipoPago = 'INSCRIPCION'
    let autoMonto = 500
    let autoPeriodo = ''
    let autoFechaVencimiento = startDateStr

    if (isVerano) {
      autoTipoPago = 'CURSO_VERANO'
      autoMonto = ''
      autoPeriodo = ofr?.tipo || `Verano ${now.getFullYear()}`
      autoFechaVencimiento = startDateStr
    } else if (!hasPaidInscripcion) {
      autoTipoPago = 'INSCRIPCION'
      autoMonto = 500
      autoPeriodo = getMonthName(startDate, 0)
      autoFechaVencimiento = startDateStr
    } else {
      // Inscription already paid! Next is Mensualidad
      autoTipoPago = 'MENSUALIDAD'
      autoMonto = 400
      const nextMonthIndex = 1 + paidMonthsCount
      autoPeriodo = getMonthName(startDate, nextMonthIndex)
      const nextDue = new Date(startDate.getFullYear(), startDate.getMonth() + nextMonthIndex, 1)
      autoFechaVencimiento = nextDue.toISOString().slice(0, 10)
    }

    return {
      ...i,
      fotoUrl: al?.fotoUrl || i.fotoUrl || '',
      alumno: i.alumno || (al ? `${al.nombre} ${al.apellidoPaterno} ${al.apellidoMaterno || ''}`.trim() : 'Alumno'),
      matricula: i.matricula || al?.matricula || '',
      grupo: i.grupo || grp?.nombreGrupo || 'Grupo Cultural',
      taller: crs?.nombre || 'Taller Cultural',
      isVerano,
      hasPaidInscripcion,
      paidMonthsCount,
      startDate,
      startDateStr,
      autoTipoPago,
      autoMonto,
      autoPeriodo,
      autoFechaVencimiento,
      _searchStr: `${al?.nombre || ''} ${al?.apellidoPaterno || ''} ${al?.apellidoMaterno || ''} ${per?.nombre || ''} ${i.alumno || ''} ${i.matricula || al?.matricula || ''} ${i.grupo || ''} ${(al?.telefono || per?.telefono || '').replace(/\D/g, '')} ${al?.correo || per?.correo || ''}`.toLowerCase()
    }
  })

  if (!q) return mapped.slice(0, 15)
  return mapped.filter(i => i._searchStr.includes(q)).slice(0, 25)
})

function applyInitialData() {
  errors.value = {}
  searchStudent.value = ''

  if (props.initialData) {
    const init = props.initialData
    const found = filteredEnrollments.value.find(i => i.id === init.inscripcionId) || init.enrollment || null
    selectedEnrollment.value = found
    form.inscripcionId = init.inscripcionId || found?.id || ''
    form.tipoPago = init.tipoPago || found?.autoTipoPago || 'INSCRIPCION'
    form.periodo = init.periodo || found?.autoPeriodo || `${new Date().getFullYear()}-1`
    form.fechaVencimiento = init.fechaVencimiento || found?.autoFechaVencimiento || ''
    form.fechaPago = new Date().toISOString().slice(0, 10)
    form.estado = 'PAGADO'

    if (init.monto !== undefined && init.monto !== null && init.monto !== '') {
      form.monto = init.monto
    } else {
      if (form.tipoPago === 'INSCRIPCION') form.monto = 500
      else if (form.tipoPago === 'MENSUALIDAD') form.monto = 400
      else if (form.tipoPago === 'RECARGO') form.monto = 150
      else if (form.tipoPago === 'CURSO_VERANO') form.monto = ''
    }
  } else {
    selectedEnrollment.value = null
    Object.assign(form, {
      inscripcionId: '',
      referencia: '',
      tipoPago: 'INSCRIPCION',
      periodo: '',
      fechaVencimiento: '',
      fechaPago: new Date().toISOString().slice(0, 10),
      estado: 'PAGADO',
      monto: 500
    })
  }
  syncNextPaymentFolio()
}

watch(
  () => props.show,
  (val) => {
    if (val) {
      applyInitialData()
    }
  }
)

watch(
  () => props.initialData,
  () => {
    if (props.show) {
      applyInitialData()
    }
  }
)

watch(
  () => [props.pagos, props.pagos.length],
  () => {
    if (props.show) {
      syncNextPaymentFolio()
    }
  }
)

function selectEnrollment(item) {
  selectedEnrollment.value = item
  form.inscripcionId = item.id
  if (errors.value.inscripcionId) delete errors.value.inscripcionId

  form.tipoPago = item.autoTipoPago
  form.monto = item.autoMonto
  form.periodo = item.autoPeriodo
  form.fechaVencimiento = item.autoFechaVencimiento
  form.estado = 'PAGADO'
  form.fechaPago = new Date().toISOString().slice(0, 10)
}

function clearEnrollment() {
  selectedEnrollment.value = null
  form.inscripcionId = ''
  form.periodo = ''
  form.fechaVencimiento = ''
  searchStudent.value = ''
}

function onPaymentConceptChange() {
  if (form.tipoPago === 'INSCRIPCION') {
    form.monto = 500
    if (selectedEnrollment.value?.startDateStr) {
      form.fechaVencimiento = selectedEnrollment.value.startDateStr
      form.periodo = getMonthName(selectedEnrollment.value.startDate, 0)
    }
  } else if (form.tipoPago === 'MENSUALIDAD') {
    form.monto = 400
    if (selectedEnrollment.value?.startDate) {
      const nextIdx = 1 + (selectedEnrollment.value.paidMonthsCount || 0)
      form.periodo = getMonthName(selectedEnrollment.value.startDate, nextIdx)
      const nextDue = new Date(selectedEnrollment.value.startDate.getFullYear(), selectedEnrollment.value.startDate.getMonth() + nextIdx, 1)
      form.fechaVencimiento = nextDue.toISOString().slice(0, 10)
    }
  } else if (form.tipoPago === 'CURSO_VERANO') {
    form.monto = ''
  } else if (form.tipoPago === 'RECARGO') {
    form.monto = 150
  }
}

function blockInvalidNumberKeys(event) {
  if (['e', 'E', '+', '-'].includes(event.key)) {
    event.preventDefault()
  }
}

function validate() {
  errors.value = {}
  if (!form.inscripcionId) errors.value.inscripcionId = 'Debes buscar y seleccionar un alumno inscrito de la lista.'
  if (!form.tipoPago) errors.value.tipoPago = 'Selecciona un tipo de pago.'
  if (!form.periodo?.trim()) errors.value.periodo = 'El periodo del taller no puede estar vacío.'
  if (!form.monto || Number(form.monto) <= 0) {
    errors.value.monto = form.tipoPago === 'CURSO_VERANO'
      ? 'Ingresa el monto acordado para el curso de verano (mayor a 0).'
      : 'Ingresa un monto válido mayor a 0.'
  }
  return Object.keys(errors.value).length === 0
}

function handleSubmit() {
  if (!validate()) return
  emit('save', {
    inscripcionId: Number(form.inscripcionId),
    referencia: form.referencia || calculateNextPaymentFolio(props.pagos),
    tipoPago: form.tipoPago,
    periodo: form.periodo.trim(),
    fechaVencimiento: form.fechaVencimiento || null,
    fechaPago: form.fechaPago || new Date().toISOString().slice(0, 10),
    estado: 'PAGADO',
    monto: Number(form.monto)
  })
}
</script>

<template>
  <div
    v-if="show"
    class="modal-backdrop"
    @mousedown="handleBackdropMouseDown"
    @mouseup="handleBackdropMouseUp"
  >
    <div class="modal-card modal-card-wide">
      <div class="modal-header">
        <h3>Registrar Cobro / Pago de Alumno</h3>
        <button
          class="modal-close"
          type="button"
          @click="handleCloseAttempt"
        >
          <X :size="20" />
        </button>
      </div>

      <form @submit.prevent="handleSubmit">
        <div class="modal-body">
          <!-- Folio Consecutivo de Pago (Autogenerado y sincronizado con backend) -->
          <div class="field" style="margin-bottom: 14px;">
            <div style="display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap;">
              <label>Folio / Referencia de Recibo</label>
              <span style="font-size: 11px; color: #4f46e5; font-weight: 600; display: inline-flex; align-items: center; gap: 4px;">
                <Sparkles :size="12" /> Consecutivo automático
              </span>
            </div>
            <input
              type="text"
              readonly
              disabled
              :value="form.referencia || calculateNextPaymentFolio(pagos)"
              style="background: #f1f5f9; cursor: not-allowed; color: #0f172a; font-family: monospace; font-weight: 700; letter-spacing: 0.03em;"
            />
            <small style="color: #64748b; font-size: 11px; margin-top: 2px; display: inline-flex; align-items: center; gap: 4px;">
              <Lock :size="11" style="flex-shrink: 0;" />
              <span>Se asigna y garantiza de forma única desde el servidor en el comprobante y correo de confirmación.</span>
            </small>
          </div>

          <div class="field">
            <label>Alumno y Taller a Cobrar *</label>

            <!-- Selected Student Preview Card -->
            <div
              v-if="selectedEnrollment"
              class="selected-person-card"
            >
              <div class="person-avatar">
                <img
                  v-if="selectedEnrollment.fotoUrl"
                  :src="selectedEnrollment.fotoUrl"
                  alt="Foto del alumno"
                  class="avatar-img-table"
                />
                <span v-else>{{ selectedEnrollment.alumno ? selectedEnrollment.alumno.charAt(0).toUpperCase() : 'A' }}</span>
              </div>
              <div class="person-details">
                <div class="name-row">
                  <strong>{{ selectedEnrollment.alumno }}</strong>
                  <span v-if="selectedEnrollment.matricula" class="tag-badge tag-student">{{ selectedEnrollment.matricula }}</span>
                  <span v-if="selectedEnrollment.isVerano" class="tag-badge" style="background:#e0f2fe; color:#0369a1;">Curso Verano</span>
                  <span v-else-if="selectedEnrollment.hasPaidInscripcion" class="tag-badge" style="background:#dcfce7; color:#15803d;">Inscripción Pagada</span>
                </div>
                <span>{{ selectedEnrollment.grupo }} · {{ selectedEnrollment.taller || 'Taller Cultural' }}</span>
              </div>
              <button
                type="button"
                class="clear-person-btn"
                @click="clearEnrollment"
              >
                <X :size="14" /> Cambiar Alumno
              </button>
            </div>

            <!-- Searchable Student Picker -->
            <div
              v-else
              class="searchable-picker-container"
            >
              <div class="picker-search-bar">
                <div class="picker-search-input">
                  <Search :size="15" />
                  <input
                    v-model="searchStudent"
                    type="text"
                    placeholder="Buscar por nombre, matrícula o taller cultural..."
                  />
                  <button
                    v-if="searchStudent"
                    type="button"
                    class="input-clear"
                    @click="searchStudent = ''"
                  >
                    <X :size="13" />
                  </button>
                </div>
              </div>

              <div class="picker-results-list">
                <div
                  v-for="item in filteredEnrollments"
                  :key="item.id"
                  class="picker-item"
                  @click="selectEnrollment(item)"
                >
                  <div class="person-avatar small">
                    <img
                      v-if="item.fotoUrl"
                      :src="item.fotoUrl"
                      alt="Foto"
                      class="avatar-img-table"
                    />
                    <span v-else>{{ item.alumno ? item.alumno.charAt(0).toUpperCase() : 'A' }}</span>
                  </div>
                  <div class="picker-item-info">
                    <div class="name-row">
                      <strong>{{ item.alumno }}</strong>
                      <span v-if="item.matricula" class="tag-badge tag-student">{{ item.matricula }}</span>
                      <span v-if="item.isVerano" class="tag-badge" style="background:#e0f2fe; color:#0369a1; font-size:10px;">Verano</span>
                      <span v-else-if="item.hasPaidInscripcion" class="tag-badge" style="background:#dcfce7; color:#15803d; font-size:10px;">Inscripción Cubierta</span>
                      <span v-else class="tag-badge" style="background:#fee2e2; color:#b91c1c; font-size:10px;">Falta Inscripción</span>
                    </div>
                    <small>{{ item.grupo }} · {{ item.taller }}</small>
                  </div>
                  <Check :size="16" class="picker-select-icon" />
                </div>

                <div
                  v-if="filteredEnrollments.length === 0"
                  class="picker-no-results"
                >
                  <span>No se encontraron inscripciones activas que coincidan con la búsqueda.</span>
                </div>
              </div>
            </div>

            <span v-if="errors.inscripcionId" class="error-text">{{ errors.inscripcionId }}</span>
          </div>

          <div class="form-grid-3">
            <!-- CONCEPTO DE PAGO -->
            <div class="field">
              <label>Concepto de Pago *</label>

              <!-- If student already paid inscription: automatically Mensualidad -->
              <select
                v-if="selectedEnrollment?.hasPaidInscripcion"
                v-model="form.tipoPago"
                @change="onPaymentConceptChange"
              >
                <option value="MENSUALIDAD">MENSUALIDAD ($400.00 MXN - Cuota Fija)</option>
              </select>

              <!-- If summer course: automatically Curso de Verano -->
              <select
                v-else-if="selectedEnrollment?.isVerano"
                v-model="form.tipoPago"
                @change="onPaymentConceptChange"
              >
                <option value="CURSO_VERANO">CURSO DE VERANO (Pago Único - Monto Libre)</option>
              </select>

              <!-- If inscription is not paid: only Inscripción / Verano -->
              <select
                v-else
                v-model="form.tipoPago"
                @change="onPaymentConceptChange"
              >
                <option value="INSCRIPCION">INSCRIPCIÓN ($500.00 MXN - Cuota Fija)</option>
                <option v-if="selectedEnrollment?.isVerano" value="CURSO_VERANO">CURSO DE VERANO (Monto Libre)</option>
              </select>
            </div>

            <!-- MONTO -->
            <div class="field">
              <label>
                Monto a Cobrar ($ MXN) *
                <span v-if="form.tipoPago === 'INSCRIPCION' || form.tipoPago === 'MENSUALIDAD'" class="badge-tag-fixed">Cuota Fija</span>
                <span v-else-if="form.tipoPago === 'CURSO_VERANO'" class="badge-tag-free">Monto Libre</span>
              </label>
              <input
                v-model="form.monto"
                type="number"
                min="1"
                max="100000"
                step="0.01"
                :readonly="form.tipoPago === 'INSCRIPCION' || form.tipoPago === 'MENSUALIDAD'"
                :style="(form.tipoPago === 'INSCRIPCION' || form.tipoPago === 'MENSUALIDAD') ? 'background: #f8fafc;' : ''"
                :placeholder="form.tipoPago === 'CURSO_VERANO' ? 'Ingresa monto libre...' : '500'"
                :class="{ 'has-error': errors.monto }"
                @keydown="blockInvalidNumberKeys"
              />
              <span v-if="errors.monto" class="error-text">{{ errors.monto }}</span>
              <small v-if="form.tipoPago === 'CURSO_VERANO'" style="color: #64748b; font-size: 11px; margin-top: 2px;">
                Define el monto libre acordado por la duración total del curso de verano.
              </small>
              <small v-else-if="form.tipoPago === 'INSCRIPCION'" style="color: #64748b; font-size: 11px; margin-top: 2px;">
                Cuota oficial fija de $500.00 MXN para inscripciones regulares.
              </small>
              <small v-else-if="form.tipoPago === 'MENSUALIDAD'" style="color: #64748b; font-size: 11px; margin-top: 2px;">
                Cuota oficial fija de $400.00 MXN por mes de taller cultural.
              </small>
            </div>

            <!-- PERIODO DEL TALLER (READONLY) -->
            <div class="field">
              <label>
                Periodo Escolar del Taller *
                <Lock :size="12" style="margin-left: 4px; color: #64748b;" />
              </label>
              <input
                v-model="form.periodo"
                type="text"
                readonly
                placeholder="Se calcula según el inicio del taller..."
                style="background: #f1f5f9; cursor: not-allowed; color: #334155; font-weight: 600;"
                :class="{ 'has-error': errors.periodo }"
              />
              <span v-if="errors.periodo" class="error-text">{{ errors.periodo }}</span>
              <small style="color: #64748b; font-size: 11px; margin-top: 2px; display: inline-flex; align-items: center; gap: 4px;">
                <Lock :size="11" style="flex-shrink: 0;" />
                <span>Asignado según el inicio del taller.</span>
              </small>
            </div>
          </div>

          <div class="form-grid-3">
            <!-- ESTADO DEL PAGO (AUTOMÁTICO / NO SELECCIONABLE) -->
            <div class="field">
              <label>Estado del Registro</label>
              <div style="padding: 9px 12px; background: #f0fdf4; border: 1px solid #bbf7d0; border-radius: 6px; display: flex; align-items: center; gap: 6px; font-weight: 600; font-size: 13px; color: #166534;">
                <CheckCircle2 :size="16" /> PAGADO (Completado)
              </div>
              <small style="color: #64748b; font-size: 11px; margin-top: 2px;">
                Asignado automáticamente al efectuar el cobro.
              </small>
            </div>

            <div class="field">
              <label>Fecha en que se Realizó el Pago *</label>
              <input
                v-model="form.fechaPago"
                type="date"
              />
              <small style="color: #64748b; font-size: 11px; margin-top: 2px;">
                Día en que se recibió el cobro.
              </small>
            </div>
            <div class="field">
              <label>Fecha de Vencimiento de este Concepto</label>
              <input
                v-model="form.fechaVencimiento"
                type="date"
              />
              <small style="color: #64748b; font-size: 11px; margin-top: 2px;">
                Calculada automáticamente según el concepto de pago.
              </small>
            </div>
          </div>
        </div>

        <div class="modal-footer">
          <button
            type="button"
            class="btn-cancel"
            @click="handleCloseAttempt"
          >
            Cancelar
          </button>
          <button
            type="submit"
            class="btn-primary"
            :disabled="isSaving"
          >
            {{ isSaving ? 'Guardando...' : 'Registrar Pago' }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>
