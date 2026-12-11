<script setup>
import { reactive, ref, computed, watch } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import { calculateNextPaymentFolio } from '../../../utils/matriculaGenerator.js'
import { getNextPaymentFolio } from '../../../services/superAdminService.js'
import {
  DEFAULT_COSTO_MENSUALIDAD,
  analyzeEnrollmentPayments,
  formatMxn,
  getMonthName
} from '../../../utils/workshopBilling.js'
import {
  X,
  Search,
  Check,
  CheckCircle2,
  Lock,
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
const selectedConceptKey = ref('')

const form = reactive({
  inscripcionId: '',
  referencia: '',
  tipoPago: 'MENSUALIDAD',
  periodo: '',
  fechaVencimiento: '',
  fechaPago: new Date().toISOString().slice(0, 10),
  estado: 'PAGADO',
  monto: DEFAULT_COSTO_MENSUALIDAD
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
  return Boolean(form.inscripcionId || form.periodo)
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => emit('close')
)

const allEnrollments = computed(() => {
  const list = props.inscripciones.filter(i => i.estado === 'ACTIVA' || !i.estado)
  const allPagos = props.pagos || []
  const allGrupos = props.grupos || []
  const allOfertas = props.ofertas || []
  const allCursos = props.cursos || []
  const now = new Date()

  return list.map(i => {
    const al = props.alumnos.find(a => a.id === i.alumnoId)
    const per = al?.persona
    const grp = allGrupos.find(g => g.id === i.grupoId)
    const ofr = grp ? allOfertas.find(o => o.id === grp.ofertaId) : null
    const crs = ofr ? allCursos.find(c => c.id === ofr.cursoId) : null

    const analyzed = analyzeEnrollmentPayments({
      inscripcion: i,
      alumno: al,
      grupo: grp,
      oferta: ofr,
      curso: crs,
      pagos: allPagos,
      now
    })

    return {
      ...i,
      ...analyzed,
      grupo: i.grupo || grp?.nombreGrupo || analyzed.nombreGrupo || 'Grupo Cultural',
      _searchStr: `${al?.nombre || ''} ${al?.apellidoPaterno || ''} ${al?.apellidoMaterno || ''} ${per?.nombre || ''} ${analyzed.alumno || ''} ${analyzed.matricula || ''} ${analyzed.nombreGrupo || ''} ${analyzed.taller || ''} ${(al?.telefono || per?.telefono || '').replace(/\D/g, '')} ${al?.correo || per?.correo || ''}`.toLowerCase()
    }
  })
})

const filteredEnrollments = computed(() => {
  const q = searchStudent.value.trim().toLowerCase()
  if (!q) return allEnrollments.value.slice(0, 15)
  return allEnrollments.value.filter(i => i._searchStr.includes(q)).slice(0, 25)
})

const conceptOptions = computed(() => {
  const sel = selectedEnrollment.value
  if (!sel) return []

  if (sel.isVerano) {
    return [
      {
        key: 'CURSO_VERANO',
        tipoPago: 'CURSO_VERANO',
        label: 'CURSO DE VERANO (Pago Único - Monto Libre)',
        monto: '',
        periodo: sel.suggestedPeriodo || `Verano ${new Date().getFullYear()}`,
        fechaVencimiento: sel.startDateStr || '',
        disabled: false
      }
    ]
  }

  const options = []

  // Solo ofrecer INSCRIPCIÓN si el taller cobra inscripción y aún no está cubierta
  if (sel.cobraInscripcion && !sel.hasPaidInscripcion) {
    const inscPeriodo = getMonthName(sel.startDate, 0)
    options.push({
      key: 'INSCRIPCION',
      tipoPago: 'INSCRIPCION',
      label: `INSCRIPCIÓN — ${inscPeriodo} (${formatMxn(sel.costoInscripcion)})`,
      monto: sel.costoInscripcion,
      periodo: inscPeriodo,
      fechaVencimiento: sel.startDateStr || '',
      disabled: false
    })
  }

  // Mensualidades generadas según la duración y si cobra o no inscripción (N o N-1)
  for (const m of (sel.schedule || [])) {
    options.push({
      key: `MENSUALIDAD:${m.index}`,
      tipoPago: 'MENSUALIDAD',
      label: `Mensualidad ${m.numero} de ${m.total} — ${m.periodo} (${formatMxn(sel.costoMensualidad)})${m.isPaid ? ' ✓ Pagada' : ''}`,
      monto: sel.costoMensualidad,
      periodo: m.periodo,
      fechaVencimiento: m.fechaVencimiento,
      disabled: Boolean(m.isPaid)
    })
  }

  return options
})

const allConceptsPaid = computed(() => {
  const sel = selectedEnrollment.value
  if (!sel || sel.isVerano) return false
  return conceptOptions.value.length > 0 && conceptOptions.value.every(opt => opt.disabled)
})

function applyConceptOption(option) {
  if (!option) return
  selectedConceptKey.value = option.key
  form.tipoPago = option.tipoPago
  form.monto = option.monto
  form.periodo = option.periodo
  form.fechaVencimiento = option.fechaVencimiento || ''
}

function selectDefaultConceptForEnrollment(preferred = null) {
  const options = conceptOptions.value
  if (options.length === 0) {
    selectedConceptKey.value = ''
    form.tipoPago = ''
    form.monto = ''
    form.periodo = ''
    form.fechaVencimiento = ''
    return
  }

  let match = null
  if (preferred) {
    if (preferred.tipoPago === 'INSCRIPCION') {
      match = options.find(o => o.key === 'INSCRIPCION' && !o.disabled)
    } else if (preferred.tipoPago === 'CURSO_VERANO') {
      match = options.find(o => o.key === 'CURSO_VERANO' && !o.disabled)
    } else if (preferred.tipoPago === 'MENSUALIDAD' && preferred.periodo) {
      match = options.find(
        o => o.tipoPago === 'MENSUALIDAD' && !o.disabled && o.periodo.toLowerCase() === String(preferred.periodo).toLowerCase()
      )
    }
  }

  const chosen = match || options.find(o => !o.disabled) || options[0]
  applyConceptOption(chosen)
}

function applyInitialData() {
  errors.value = {}
  searchStudent.value = ''

  if (props.initialData) {
    const init = props.initialData
    const found =
      allEnrollments.value.find(i => i.id === init.inscripcionId) ||
      init.enrollment ||
      null

    selectedEnrollment.value = found
    form.inscripcionId = init.inscripcionId || found?.id || ''
    form.fechaPago = new Date().toISOString().slice(0, 10)
    form.estado = 'PAGADO'

    if (found) {
      selectDefaultConceptForEnrollment({
        tipoPago: init.tipoPago,
        periodo: init.periodo
      })
      if (init.tipoPago === 'CURSO_VERANO' && init.monto !== undefined && init.monto !== null && init.monto !== '') {
        form.monto = init.monto
      }
      if (init.fechaVencimiento && !form.fechaVencimiento) {
        form.fechaVencimiento = init.fechaVencimiento
      }
    } else {
      form.tipoPago = init.tipoPago || 'MENSUALIDAD'
      form.periodo = init.periodo || ''
      form.fechaVencimiento = init.fechaVencimiento || ''
      form.monto = init.monto !== undefined && init.monto !== null && init.monto !== ''
        ? init.monto
        : (form.tipoPago === 'CURSO_VERANO' ? '' : DEFAULT_COSTO_MENSUALIDAD)
    }
  } else {
    selectedEnrollment.value = null
    selectedConceptKey.value = ''
    Object.assign(form, {
      inscripcionId: '',
      referencia: '',
      tipoPago: 'MENSUALIDAD',
      periodo: '',
      fechaVencimiento: '',
      fechaPago: new Date().toISOString().slice(0, 10),
      estado: 'PAGADO',
      monto: DEFAULT_COSTO_MENSUALIDAD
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
  },
  { immediate: true }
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

  form.estado = 'PAGADO'
  form.fechaPago = new Date().toISOString().slice(0, 10)
  selectDefaultConceptForEnrollment()
}

function clearEnrollment() {
  selectedEnrollment.value = null
  selectedConceptKey.value = ''
  form.inscripcionId = ''
  form.periodo = ''
  form.fechaVencimiento = ''
  form.monto = DEFAULT_COSTO_MENSUALIDAD
  searchStudent.value = ''
}

function onPaymentConceptChange() {
  const chosen = conceptOptions.value.find(o => o.key === selectedConceptKey.value)
  if (chosen && !chosen.disabled) {
    applyConceptOption(chosen)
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
  if (allConceptsPaid.value) {
    errors.value.tipoPago = 'Todas las cuotas configuradas para este taller ya fueron cubiertas.'
  }
  if (!form.tipoPago) errors.value.tipoPago = 'Selecciona un concepto de pago.'
  if (selectedEnrollment.value && !selectedEnrollment.value.isVerano && !selectedEnrollment.value.cobraInscripcion && form.tipoPago === 'INSCRIPCION') {
    errors.value.tipoPago = 'Este taller no cobra cuota de inscripción.'
  }
  if (!form.periodo?.trim()) errors.value.periodo = 'El periodo del taller no puede estar vacío.'

  if (form.tipoPago === 'CURSO_VERANO') {
    if (!form.monto || Number(form.monto) <= 0) {
      errors.value.monto = 'Ingresa el monto acordado para el curso de verano (mayor a 0).'
    }
  } else if (form.monto === '' || form.monto === null || form.monto === undefined || Number(form.monto) < 0) {
    errors.value.monto = 'Ingresa un monto válido.'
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
                  <span v-else-if="!selectedEnrollment.cobraInscripcion" class="tag-badge" data-testid="badge-sin-inscripcion" style="background:#e0f2fe; color:#0369a1;">Sin Inscripción</span>
                  <span v-else-if="selectedEnrollment.hasPaidInscripcion" class="tag-badge" style="background:#dcfce7; color:#15803d;">Inscripción Cubierta</span>
                  <span v-else class="tag-badge" data-testid="badge-falta-inscripcion" style="background:#fee2e2; color:#b91c1c;">Falta Inscripción</span>
                </div>
                <span>
                  {{ selectedEnrollment.grupo }} · {{ selectedEnrollment.taller || 'Taller Cultural' }}
                  <template v-if="!selectedEnrollment.isVerano">
                    · {{ selectedEnrollment.paidMonthsCount }}/{{ selectedEnrollment.totalMensualidades }} mensualidades pagadas
                  </template>
                </span>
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
                      <span v-else-if="!item.cobraInscripcion" class="tag-badge" style="background:#e0f2fe; color:#0369a1; font-size:10px;">Sin Inscripción</span>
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

          <div
            v-if="allConceptsPaid"
            data-testid="all-concepts-paid-banner"
            style="margin-bottom: 14px; padding: 10px 14px; border-radius: 10px; background: #ecfdf5; border: 1px solid #a7f3d0; color: #065f46; font-size: 13px; font-weight: 600; display: flex; align-items: center; gap: 8px;"
          >
            <CheckCircle2 :size="16" />
            <span>Todas las cuotas configuradas para este taller ya fueron cubiertas al 100%.</span>
          </div>

          <div class="form-grid-3">
            <!-- CONCEPTO DE PAGO -->
            <div class="field">
              <label>Concepto de Pago *</label>
              <select
                v-if="selectedEnrollment"
                v-model="selectedConceptKey"
                data-testid="concept-select"
                :disabled="allConceptsPaid"
                @change="onPaymentConceptChange"
              >
                <option
                  v-for="opt in conceptOptions"
                  :key="opt.key"
                  :value="opt.key"
                  :disabled="opt.disabled"
                >
                  {{ opt.label }}
                </option>
              </select>
              <select
                v-else
                disabled
                data-testid="concept-select"
              >
                <option value="">Selecciona primero un alumno...</option>
              </select>
              <span v-if="errors.tipoPago" class="error-text">{{ errors.tipoPago }}</span>
            </div>

            <!-- MONTO -->
            <div class="field">
              <label>
                Monto a Cobrar ($ MXN) *
                <span v-if="form.tipoPago === 'INSCRIPCION' || form.tipoPago === 'MENSUALIDAD'" class="badge-tag-fixed">Tarifa del Taller</span>
                <span v-else-if="form.tipoPago === 'CURSO_VERANO'" class="badge-tag-free">Monto Libre</span>
              </label>
              <input
                v-model="form.monto"
                data-testid="monto-input"
                type="number"
                :min="form.tipoPago === 'CURSO_VERANO' ? 1 : 0"
                max="100000"
                step="0.01"
                :readonly="form.tipoPago === 'INSCRIPCION' || form.tipoPago === 'MENSUALIDAD'"
                :style="(form.tipoPago === 'INSCRIPCION' || form.tipoPago === 'MENSUALIDAD') ? 'background: #f8fafc;' : ''"
                :placeholder="form.tipoPago === 'CURSO_VERANO' ? 'Ingresa monto libre...' : '200'"
                :class="{ 'has-error': errors.monto }"
                @keydown="blockInvalidNumberKeys"
              />
              <span v-if="errors.monto" class="error-text">{{ errors.monto }}</span>
              <small v-if="form.tipoPago === 'CURSO_VERANO'" style="color: #64748b; font-size: 11px; margin-top: 2px;">
                Define el monto libre acordado por la duración total del curso de verano.
              </small>
              <small v-else-if="form.tipoPago === 'INSCRIPCION' && selectedEnrollment" style="color: #64748b; font-size: 11px; margin-top: 2px;">
                Cuota de inscripción configurada en este taller ({{ formatMxn(selectedEnrollment.costoInscripcion) }}).
              </small>
              <small v-else-if="form.tipoPago === 'MENSUALIDAD' && selectedEnrollment" style="color: #64748b; font-size: 11px; margin-top: 2px;">
                Cuota mensual configurada en este taller ({{ formatMxn(selectedEnrollment.costoMensualidad) }} · {{ selectedEnrollment.totalMensualidades }} mensualidades en el ciclo).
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
                data-testid="periodo-input"
                type="text"
                readonly
                placeholder="Se calcula según el inicio del taller..."
                style="background: #f1f5f9; cursor: not-allowed; color: #334155; font-weight: 600;"
                :class="{ 'has-error': errors.periodo }"
              />
              <span v-if="errors.periodo" class="error-text">{{ errors.periodo }}</span>
              <small style="color: #64748b; font-size: 11px; margin-top: 2px; display: inline-flex; align-items: center; gap: 4px;">
                <Lock :size="11" style="flex-shrink: 0;" />
                <span>Asignado según el inicio y configuración del taller.</span>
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
            :disabled="isSaving || allConceptsPaid"
          >
            {{ isSaving ? 'Guardando...' : 'Registrar Pago' }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>
