<script setup>
import { ref, computed, onMounted } from 'vue'
import {
  CreditCard,
  Plus,
  Search,
  Download,
  Filter,
  BookOpen,
  Clock,
  CheckCircle2,
  AlertTriangle,
  Receipt,
  Sun,
  Mail,
  Loader2,
  ShieldCheck,
  BarChart3,
  ChevronDown,
  ChevronUp
} from 'lucide-vue-next'
import { useAdminData } from '../../admin/composables/useAdminData.js'
import { confirmAction } from '../../../composables/useConfirmDialog.js'
import FinancialChartsSection from '../../../components/common/FinancialChartsSection.vue'
import PagoStatsBanner from '../components/PagoStatsBanner.vue'
import PagoTable from '../components/PagoTable.vue'
import InscripcionPagoTable from '../components/InscripcionPagoTable.vue'
import PagoFormModal from '../components/PagoFormModal.vue'
import PagoEditModal from '../components/PagoEditModal.vue'
import PagoDeleteModal from '../components/PagoDeleteModal.vue'
import {
  createPayment,
  updatePayment,
  deletePayment,
  updatePaymentStatus,
  notifyAllAutomaticPayments,
  notifyIndividualPayment,
  notifyIndividualEnrollment
} from '../../../services/superAdminService.js'
import {
  analyzeEnrollmentPayments,
  getOfferBillingConfig,
  resolvePaymentAmount
} from '../../../utils/workshopBilling.js'

const props = defineProps({
  allowModifications: {
    type: Boolean,
    default: true
  }
})

const { data, showToast, loadAllData, exportToCsv } = useAdminData()

onMounted(() => {
  if (!data.pagos || data.pagos.length === 0) {
    loadAllData()
  }
})

const search = ref('')
const showFinancialCharts = ref(true)
const isNotifying = ref(false)
const notifyingEnrollmentId = ref(null)
const notifyingPaymentId = ref(null)

async function handleSendEmailNotifications() {
  const confirmed = await confirmAction({
    title: 'Avisos de Pago por Correo',
    message: '¿Deseas enviar por correo electrónico los avisos de pagos retrasados y recordatorios de vencimiento (con 1 semana de anticipación) a todos los alumnos registrados?',
    confirmText: 'Enviar avisos por correo',
    cancelText: 'Cancelar',
    variant: 'info'
  })
  if (!confirmed) {
    return
  }
  isNotifying.value = true
  try {
    const res = await notifyAllAutomaticPayments(7)
    const count = res?.totalNotificacionesEnviadas ?? res?.data?.totalNotificacionesEnviadas ?? 0
    const retrasados = res?.pagosRetrasadosNotificados ?? res?.data?.pagosRetrasadosNotificados ?? 0
    const porVencer = res?.pagosPorVencerNotificados ?? res?.data?.pagosPorVencerNotificados ?? 0
    showToast(`Se enviaron ${count} avisos por correo (${retrasados} retrasados, ${porVencer} próximos a vencer).`, 'success')
  } catch (err) {
    showToast(err.message || 'Error al enviar notificaciones por correo', 'error')
  } finally {
    isNotifying.value = false
  }
}

async function handleNotifyIndividualEnrollment(item) {
  if (!item?.id) return
  notifyingEnrollmentId.value = item.id
  try {
    const res = await notifyIndividualEnrollment(item.id)
    const enviado = res?.enviado ?? res?.data?.enviado ?? true
    if (enviado) {
      showToast(`Notificación enviada por correo a ${item.alumno} exitosamente.`, 'success')
    } else {
      showToast(res?.message || 'No se pudo enviar el correo al alumno. Verifique si tiene un correo válido registrado.', 'warning')
    }
  } catch (err) {
    showToast(err.message || 'Error al enviar la notificación manual', 'error')
  } finally {
    notifyingEnrollmentId.value = null
  }
}

async function handleNotifyIndividualPayment(payment) {
  if (!payment?.id) return
  notifyingPaymentId.value = payment.id
  try {
    const res = await notifyIndividualPayment(payment.id)
    const enviado = res?.enviado ?? res?.data?.enviado ?? true
    if (enviado) {
      showToast(`Notificación enviada a ${payment.alumno || 'alumno'} exitosamente.`, 'success')
    } else {
      showToast(res?.message || 'No se pudo enviar la notificación por correo.', 'warning')
    }
  } catch (err) {
    showToast(err.message || 'Error al enviar la notificación manual', 'error')
  } finally {
    notifyingPaymentId.value = null
  }
}
const isSaving = ref(false)
const showModal = ref(false)
const initialModalData = ref(null)

// Edit & Delete Payment Modals
const showEditModal = ref(false)
const paymentToEdit = ref(null)
const isEditing = ref(false)

const showDeleteModal = ref(false)
const paymentToDelete = ref(null)
const isDeleting = ref(false)

// Navigation Apartados
const activeApartado = ref('PENDIENTES') // 'PENDIENTES' | 'AL_CORRIENTE' | 'HISTORIAL'

// Filters
const paymentCourseFilter = ref('ALL')
const modalityFilter = ref('ALL') // 'ALL' | 'REGULAR' | 'VERANO'
const onlyDueSoon = ref(false) // Toggle for <= 7 days in AL_CORRIENTE

// Historial Filters
const paymentStatusFilter = ref('ALL')
const paymentConceptFilter = ref('ALL')

// Master Enrollment Payment Analysis (dinámico según configuración de costos del taller)
const allAnalyzedEnrollments = computed(() => {
  const inscripciones = (data.inscripciones || []).filter(i => i.estado === 'ACTIVA' || !i.estado)
  const allPagos = data.pagos || []
  const now = new Date()

  return inscripciones.map(i => {
    const al = (data.alumnos || []).find(a => a.id === i.alumnoId)
    const grp = (data.grupos || []).find(g => g.id === i.grupoId)
    const ofr = grp ? (data.ofertas || []).find(o => o.id === grp.ofertaId) : null
    const crs = ofr ? (data.cursos || []).find(c => c.id === ofr.cursoId) : null

    return analyzeEnrollmentPayments({
      inscripcion: i,
      alumno: al,
      grupo: grp,
      oferta: ofr,
      curso: crs,
      pagos: allPagos,
      now
    })
  })
})

// Counts & Stats
const pendingStudents = computed(() => {
  return allAnalyzedEnrollments.value.filter(e => e.apartado === 'PENDIENTES')
})

const upToDateStudents = computed(() => {
  return allAnalyzedEnrollments.value.filter(e => e.apartado === 'AL_CORRIENTE')
})

const dueSoonCount = computed(() => {
  return upToDateStudents.value.filter(e => e.statusCode === 'PROXIMO_A_VENCER').length
})

const paymentsStats = computed(() => {
  const allPagos = data.pagos || []
  const paidPagos = allPagos.filter(p => p.estado === 'PAGADO')
  const totalPaidAmt = paidPagos.reduce(
    (acc, p) => acc + resolvePaymentAmount(p, data.ofertas, data.grupos, data.inscripciones),
    0
  )
  const totalPendingAmt = pendingStudents.value.reduce((acc, e) => acc + (e.montoCalculado || 0), 0)

  return {
    totalInscritos: allAnalyzedEnrollments.value.length,
    pendingStudentsCount: pendingStudents.value.length,
    totalPendingAmt,
    dueSoonCount: dueSoonCount.value,
    upToDateStudentsCount: upToDateStudents.value.length,
    totalPaidAmt,
    totalCount: allPagos.length,
    paidCount: paidPagos.length,
    pendingCount: pendingStudents.value.length,
    overdueCount: pendingStudents.value.filter(e => e.statusCode === 'MENSUALIDAD_ATRASADA').length,
    totalOverdueAmt: totalPendingAmt
  }
})

// Filtered Lists for Each Apartado
const filteredPendientes = computed(() => {
  const q = search.value.trim().toLowerCase()
  const courseF = paymentCourseFilter.value
  const modalF = modalityFilter.value

  return pendingStudents.value.filter(i => {
    if (courseF !== 'ALL' && String(i.cursoId) !== String(courseF)) return false
    if (modalF === 'REGULAR' && i.isVerano) return false
    if (modalF === 'VERANO' && !i.isVerano) return false
    if (q) {
      const match =
        i.alumno.toLowerCase().includes(q) ||
        i.matricula.toLowerCase().includes(q) ||
        i.nombreGrupo.toLowerCase().includes(q) ||
        i.taller.toLowerCase().includes(q) ||
        i.conceptoDetalle.toLowerCase().includes(q)
      if (!match) return false
    }
    return true
  })
})

const filteredAlCorriente = computed(() => {
  const q = search.value.trim().toLowerCase()
  const courseF = paymentCourseFilter.value
  const modalF = modalityFilter.value

  return upToDateStudents.value.filter(i => {
    if (onlyDueSoon.value && i.statusCode !== 'PROXIMO_A_VENCER') return false
    if (courseF !== 'ALL' && String(i.cursoId) !== String(courseF)) return false
    if (modalF === 'REGULAR' && i.isVerano) return false
    if (modalF === 'VERANO' && !i.isVerano) return false
    if (q) {
      const match =
        i.alumno.toLowerCase().includes(q) ||
        i.matricula.toLowerCase().includes(q) ||
        i.nombreGrupo.toLowerCase().includes(q) ||
        i.taller.toLowerCase().includes(q) ||
        i.conceptoDetalle.toLowerCase().includes(q)
      if (!match) return false
    }
    return true
  })
})

// Tab 3: Historical Payments
const filteredPagos = computed(() => {
  const q = search.value.trim().toLowerCase()
  const statusF = paymentStatusFilter.value
  const conceptF = paymentConceptFilter.value
  const courseF = paymentCourseFilter.value

  let list = (data.pagos || []).map(p => {
    const insc = (data.inscripciones || []).find(i => i.id === p.inscripcionId)
    const al = insc ? (data.alumnos || []).find(x => x.id === insc.alumnoId) : null
    const grp = insc ? (data.grupos || []).find(g => g.id === insc.grupoId) : null
    const ofr = grp ? (data.ofertas || []).find(o => o.id === grp.ofertaId) : null
    const crs = ofr ? (data.cursos || []).find(c => c.id === ofr.cursoId) : null
    const billing = getOfferBillingConfig(ofr)

    return {
      ...p,
      alumno: p.alumno || (al ? `${al.nombre} ${al.apellidoPaterno} ${al.apellidoMaterno || ''}`.trim() : 'Alumno'),
      matricula: p.matricula || al?.matricula || '',
      fotoUrl: al?.fotoUrl || p.fotoUrl || '',
      grupo: p.grupo || grp?.nombreGrupo || 'Grupo Cultural',
      taller: crs?.nombre || grp?.curso || '',
      cursoId: crs?.id || ofr?.cursoId || '',
      cobraInscripcion: billing.cobraInscripcion,
      costoInscripcion: billing.costoInscripcion,
      costoMensualidad: billing.costoMensualidad,
      monto: resolvePaymentAmount(p, data.ofertas, data.grupos, data.inscripciones),
      fechaPago: p.fechaPago ? p.fechaPago.slice(0, 10) : '',
      fechaVencimiento: p.fechaVencimiento ? p.fechaVencimiento.slice(0, 10) : ''
    }
  })

  if (statusF !== 'ALL') list = list.filter(p => p.estado === statusF)
  if (conceptF !== 'ALL') list = list.filter(p => p.tipoPago === conceptF)
  if (courseF !== 'ALL') list = list.filter(p => String(p.cursoId) === String(courseF))

  if (q) {
    list = list.filter(p =>
      p.alumno.toLowerCase().includes(q) ||
      (p.referencia && p.referencia.toLowerCase().includes(q)) ||
      p.matricula.toLowerCase().includes(q) ||
      p.grupo.toLowerCase().includes(q) ||
      (p.taller && p.taller.toLowerCase().includes(q)) ||
      (p.periodo && p.periodo.toLowerCase().includes(q))
    )
  }

  return list
})

// Actions
function handleOpenCobro(item) {
  initialModalData.value = {
    enrollment: item,
    inscripcionId: item.id,
    tipoPago: item.suggestedTipoPago,
    monto: item.suggestedMonto,
    periodo: item.suggestedPeriodo,
    fechaVencimiento: item.nextDueDateString || ''
  }
  showModal.value = true
}

function handleNewPayment() {
  initialModalData.value = null
  showModal.value = true
}

async function handleCreatePayment(payload) {
  isSaving.value = true
  try {
    const created = await createPayment(payload)
    const assignedFolio = created?.referencia || created?.data?.referencia
    showToast(assignedFolio ? `Pago registrado correctamente (${assignedFolio}).` : 'Pago registrado correctamente.')
    showModal.value = false
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al registrar el pago', 'error')
  } finally {
    isSaving.value = false
  }
}

// Edit Payment handlers
function handleOpenEditPayment(payment) {
  if (!props.allowModifications) return
  paymentToEdit.value = payment
  showEditModal.value = true
}

async function handleSaveEditPayment(payload) {
  isEditing.value = true
  try {
    await updatePayment(payload.id, payload)
    showToast('Pago modificado correctamente.')
    showEditModal.value = false
    paymentToEdit.value = null
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al modificar el pago', 'error')
  } finally {
    isEditing.value = false
  }
}

// Delete Payment handlers
function handleOpenDeletePayment(payment) {
  if (!props.allowModifications) return
  paymentToDelete.value = payment
  showDeleteModal.value = true
}

async function handleConfirmDeletePayment(id) {
  isDeleting.value = true
  try {
    await deletePayment(id)
    showToast('Pago erróneo eliminado correctamente.')
    showDeleteModal.value = false
    paymentToDelete.value = null
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al eliminar el pago', 'error')
  } finally {
    isDeleting.value = false
  }
}

async function handleQuickMarkAsPaid(pagoId) {
  try {
    await updatePaymentStatus(pagoId, 'PAGADO')
    showToast('Pago registrado como PAGADO exitosamente.')
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al actualizar estado del pago', 'error')
  }
}

function handleExport() {
  if (activeApartado.value === 'PENDIENTES') {
    const rows = filteredPendientes.value.map(p => ({
      ID_Inscripcion: p.id,
      Alumno: p.alumno,
      Matricula: p.matricula,
      Taller: p.taller,
      Grupo: p.nombreGrupo,
      Modalidad: p.isVerano ? 'Curso de Verano' : 'Regular',
      Concepto_Adeudo: p.conceptoDetalle,
      Monto_Estimado: p.montoTexto,
      Estado: p.statusLabel
    }))
    exportToCsv('alumnos_pagos_pendientes', rows)
  } else if (activeApartado.value === 'AL_CORRIENTE') {
    const rows = filteredAlCorriente.value.map(p => ({
      ID_Inscripcion: p.id,
      Alumno: p.alumno,
      Matricula: p.matricula,
      Taller: p.taller,
      Grupo: p.nombreGrupo,
      Modalidad: p.isVerano ? 'Curso de Verano' : 'Regular',
      Situacion: p.conceptoDetalle,
      Proximo_Vencimiento: p.alertNotice || p.infoSubtexto,
      Monto_Siguiente: p.montoTexto,
      Estado: p.statusLabel
    }))
    exportToCsv('alumnos_al_corriente', rows)
  } else {
    const rows = filteredPagos.value.map(p => ({
      ID: p.id,
      Folio: p.referencia || '',
      Alumno: p.alumno,
      Matricula: p.matricula,
      Concepto: p.tipoPago,
      Monto: p.monto,
      Periodo: p.periodo || '',
      Estado: p.estado,
      FechaPago: p.fechaPago || '',
      FechaVencimiento: p.fechaVencimiento || ''
    }))
    exportToCsv('historial_recibos_pagos', rows)
  }
}
</script>

<template>
  <div class="feature-view">
    <!-- Header Row -->
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <CreditCard :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Pagos</h1>
          <p>Control de inscripciones, mensualidades y cuotas de talleres</p>
        </div>
      </div>

      <div class="header-actions-group">
        <button
          class="export-button"
          style="color: #4338ca; border-color: #c7d2fe; background: #eef2ff;"
          :disabled="isNotifying"
          title="Enviar notificaciones por correo a todos los alumnos con adeudos o pagos por vencer"
          @click="handleSendEmailNotifications"
        >
          <Loader2 v-if="isNotifying" :size="16" class="spin" />
          <Mail v-else :size="16" />
          <span>{{ isNotifying ? 'Enviando...' : 'Notificar Todo Automático' }}</span>
        </button>
        <button class="primary-button" @click="handleNewPayment">
          <Plus :size="18" />
          Registrar Pago
        </button>
      </div>
    </div>

    <!-- Payments Stats Banner -->
    <PagoStatsBanner :stats="paymentsStats" />

    <!-- Gráficas Financieras Reutilizadas (Últimos 12 meses + Histórico por Año) -->
    <section class="pagos-analytics-section" aria-label="Análisis gráfico de cobros">
      <div class="pagos-analytics-header">
        <div class="pagos-analytics-title">
          <BarChart3 :size="17" />
          <div>
            <h2>Análisis Financiero de Cobros</h2>
            <p>Ingresos por taller, recaudación mensual y estado de cobros.</p>
          </div>
        </div>
        <button
          type="button"
          class="pagos-analytics-toggle"
          @click="showFinancialCharts = !showFinancialCharts"
        >
          <ChevronUp v-if="showFinancialCharts" :size="15" />
          <ChevronDown v-else :size="15" />
          <span>{{ showFinancialCharts ? 'Ocultar gráficas' : 'Mostrar gráficas' }}</span>
        </button>
      </div>

      <FinancialChartsSection
        v-if="showFinancialCharts"
        :cursos="data.cursos || []"
        :ofertas="data.ofertas || []"
        :grupos="data.grupos || []"
        :inscripciones="data.inscripciones || []"
        :pagos="data.pagos || []"
        compact
      />
    </section>

    <!-- 3 APARTADOS NAVIGATION TABS -->
    <div class="payments-tabs-nav">
      <!-- Apartado 1: Pendientes y Adeudos -->
      <button
        class="payment-tab-item"
        :class="{ active: activeApartado === 'PENDIENTES' }"
        @click="activeApartado = 'PENDIENTES'"
      >
        <Clock :size="17" />
        <span>Pendientes y Adeudos</span>
        <span class="tab-counter-badge danger">{{ pendingStudents.length }}</span>
      </button>

      <!-- Apartado 2: Al Día y Próximos a Vencer -->
      <button
        class="payment-tab-item"
        :class="{ active: activeApartado === 'AL_CORRIENTE' }"
        @click="activeApartado = 'AL_CORRIENTE'"
      >
        <CheckCircle2 :size="17" />
        <span>Al Día y Próximos a Vencer</span>
        <span class="tab-counter-badge success">{{ upToDateStudents.length }}</span>
        <span v-if="dueSoonCount > 0" class="tab-counter-badge warning" title="Alumnos con pago por vencer en 1 semana o menos">
          <AlertTriangle :size="11" style="margin-right: 2px;" /> {{ dueSoonCount }} por vencer
        </span>
      </button>

      <!-- Apartado 3: Gestión y Modificación de Pagos -->
      <button
        class="payment-tab-item"
        :class="{ active: activeApartado === 'HISTORIAL' }"
        @click="activeApartado = 'HISTORIAL'"
      >
        <Receipt :size="17" />
        <span>Gestión y Modificación de Pagos</span>
        <span class="tab-counter-badge neutral">{{ data.pagos?.length || 0 }}</span>
      </button>
    </div>

    <!-- Controls Bar -->
    <div class="module-content-wrapper">
      <!-- Descriptive intro banner for current section -->
      <div
        v-if="activeApartado === 'PENDIENTES'"
        class="tab-intro-banner danger"
      >
        <div>
          <strong>Apartado de Pagos Pendientes y Atrasados:</strong>
          <span> Alumnos que adeudan inscripción (si el taller la cobra), mensualidades atrasadas según la cuota configurada por taller o curso de verano con cuota libre pendiente.</span>
        </div>
      </div>

      <div
        v-else-if="activeApartado === 'AL_CORRIENTE'"
        class="tab-intro-banner warning"
      >
        <div>
          <strong>Apartado de Alumnos al Corriente:</strong>
          <span> Alumnos con cuotas al día según la configuración de su taller. Las mensualidades con fecha de pago a <strong>1 semana o menos (≤ 7 días) se resaltan en amarillo</strong> para registrar oportunamente su siguiente cuota mensual.</span>
        </div>
      </div>

      <div
        v-else-if="activeApartado === 'HISTORIAL'"
        class="tab-intro-banner"
        style="border-left-color: #0284c7; background: #f0f9ff; color: #0369a1;"
      >
        <div>
          <strong>Gestión y Modificación de Pagos Registrados:</strong>
          <span> Consulta el historial de pagos, modifica datos como la fecha pagada, o elimina registros erróneos para recalcular los adeudos del alumno.</span>
        </div>
      </div>

      <!-- Filter actions bar -->
      <div class="filter-actions-bar">
        <div class="search-input-wrapper">
          <Search class="search-icon" :size="18" />
          <input
            v-model="search"
            type="text"
            placeholder="Buscar por alumno, matrícula o taller cultural..."
            class="search-input"
          />
        </div>

        <div class="filters-group-right">
          <!-- Course Filter -->
          <div class="filter-pill-select">
            <BookOpen :size="15" />
            <select v-model="paymentCourseFilter">
              <option value="ALL">Todos los Talleres</option>
              <option v-for="c in data.cursos" :key="c.id" :value="c.id">
                {{ c.nombre }}
              </option>
            </select>
          </div>

          <!-- Modality Filter (for Apartado 1 and 2) -->
          <div v-if="activeApartado !== 'HISTORIAL'" class="filter-pill-select">
            <Sun :size="15" />
            <select v-model="modalityFilter">
              <option value="ALL">Todas las Modalidades</option>
              <option value="REGULAR">Talleres Regulares (Por Taller)</option>
              <option value="VERANO">Cursos de Verano (Monto Libre)</option>
            </select>
          </div>

          <!-- Toggle Due Soon (for Apartado 2) -->
          <button
            v-if="activeApartado === 'AL_CORRIENTE'"
            class="export-button"
            :style="onlyDueSoon ? 'background: #fef08a; color: #854d0e; border-color: #facc15; font-weight: 700;' : ''"
            @click="onlyDueSoon = !onlyDueSoon"
          >
            <AlertTriangle :size="15" />
            {{ onlyDueSoon ? 'Ver Todos los Alumnos' : 'Filtrar Solo Próximos (≤ 7 días)' }}
          </button>

          <!-- Historial-specific filters -->
          <template v-if="activeApartado === 'HISTORIAL'">
            <div class="filter-pill-select">
              <Filter :size="15" />
              <select v-model="paymentConceptFilter">
                <option value="ALL">Todos los Conceptos</option>
                <option value="INSCRIPCION">Inscripciones</option>
                <option value="MENSUALIDAD">Mensualidades</option>
                <option value="CURSO_VERANO">Curso de Verano</option>
                <option value="RECARGO">Recargos</option>
              </select>
            </div>

            <div class="filter-pill-select">
              <Filter :size="15" />
              <select v-model="paymentStatusFilter">
                <option value="ALL">Todos los Estados</option>
                <option value="PAGADO">Pagado</option>
                <option value="PENDIENTE">Pendiente</option>
                <option value="VENCIDO">Vencido</option>
              </select>
            </div>
          </template>

          <button class="export-button" @click="handleExport">
            <Download :size="16" />
            Exportar Lista
          </button>
        </div>
      </div>

      <!-- VIEW 1: PENDIENTES Y ADEUDOS -->
      <InscripcionPagoTable
        v-if="activeApartado === 'PENDIENTES'"
        :items="filteredPendientes"
        apartado="PENDIENTES"
        :notifying-id="notifyingEnrollmentId"
        @open-cobro="handleOpenCobro"
        @send-notification="handleNotifyIndividualEnrollment"
      />

      <!-- VIEW 2: AL CORRIENTE Y PRÓXIMOS A VENCER (con filas amarillas) -->
      <InscripcionPagoTable
        v-else-if="activeApartado === 'AL_CORRIENTE'"
        :items="filteredAlCorriente"
        apartado="AL_CORRIENTE"
        :notifying-id="notifyingEnrollmentId"
        @open-cobro="handleOpenCobro"
        @send-notification="handleNotifyIndividualEnrollment"
      />

      <!-- VIEW 3: GESTIÓN Y MODIFICACIÓN DE PAGOS -->
      <PagoTable
        v-else-if="activeApartado === 'HISTORIAL'"
        :pagos="filteredPagos"
        :notifying-payment-id="notifyingPaymentId"
        :allow-modifications="allowModifications"
        @mark-as-paid="handleQuickMarkAsPaid"
        @edit-payment="handleOpenEditPayment"
        @delete-payment="handleOpenDeletePayment"
        @notify-payment="handleNotifyIndividualPayment"
      />
    </div>

    <!-- Modal para Cobro y Registro de Pago -->
    <PagoFormModal
      :show="showModal"
      :is-saving="isSaving"
      :inscripciones="data.inscripciones || []"
      :alumnos="data.alumnos || []"
      :pagos="data.pagos || []"
      :grupos="data.grupos || []"
      :ofertas="data.ofertas || []"
      :cursos="data.cursos || []"
      :initial-data="initialModalData"
      @close="showModal = false"
      @save="handleCreatePayment"
    />

    <!-- Modal para Modificar Pago / Fecha Pagada -->
    <PagoEditModal
      :show="showEditModal"
      :is-saving="isEditing"
      :pago="paymentToEdit"
      @close="showEditModal = false"
      @save="handleSaveEditPayment"
    />

    <!-- Modal de Confirmación para Eliminar Pago Erróneo -->
    <PagoDeleteModal
      :show="showDeleteModal"
      :is-deleting="isDeleting"
      :pago="paymentToDelete"
      @close="showDeleteModal = false"
      @confirm="handleConfirmDeletePayment"
    />
  </div>
</template>

<style scoped>
.pagos-analytics-section {
  margin: 16px 0 18px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.pagos-analytics-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.pagos-analytics-title {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--app-accent, #6366f1);
}

.pagos-analytics-title h2 {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: var(--app-text, #0f172a);
}

.pagos-analytics-title p {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--app-muted, #64748b);
}

.pagos-analytics-toggle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: 9px;
  border: 1px solid var(--app-border, #e2e8f0);
  background: var(--app-surface, #ffffff);
  color: var(--app-text, #334155);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: border-color 0.16s ease, color 0.16s ease;
}

.pagos-analytics-toggle:hover {
  border-color: var(--app-accent, #6366f1);
  color: var(--app-accent, #6366f1);
}
</style>
