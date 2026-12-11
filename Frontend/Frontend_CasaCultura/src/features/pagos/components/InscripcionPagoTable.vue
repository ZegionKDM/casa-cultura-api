<script setup>
import {
  CreditCard,
  AlertTriangle,
  CheckCircle2,
  Calendar,
  Sun,
  Clock,
  Mail,
  Loader2
} from 'lucide-vue-next'
import { formatCurrency } from '../../../utils/workshopBilling.js'

const props = defineProps({
  items: {
    type: Array,
    required: true
  },
  apartado: {
    type: String, // 'PENDIENTES' | 'AL_CORRIENTE'
    default: 'PENDIENTES'
  },
  notifyingId: {
    type: [Number, String],
    default: null
  }
})

const emit = defineEmits(['open-cobro', 'view-history', 'send-notification'])

function canNotify(item) {
  // Solo con los que están próximos a vencer, los que ya vencieron y los que aún no han pagado la inscripción
  return (
    item.statusCode === 'PROXIMO_A_VENCER' ||
    item.statusCode === 'MENSUALIDAD_ATRASADA' ||
    item.statusCode === 'INSCRIPCION_PENDIENTE' ||
    item.statusCode === 'PENDIENTE_VERANO'
  )
}

function getNotifyTooltip(item) {
  if (item.statusCode === 'INSCRIPCION_PENDIENTE') {
    return 'Enviar recordatorio por correo de cuota de inscripción pendiente'
  }
  if (item.statusCode === 'MENSUALIDAD_ATRASADA') {
    return 'Enviar aviso urgente por correo de mensualidad(es) retrasada(s)'
  }
  if (item.statusCode === 'PROXIMO_A_VENCER') {
    return 'Enviar recordatorio por correo de cuota mensual próxima a vencer'
  }
  if (item.statusCode === 'PENDIENTE_VERANO') {
    return 'Enviar recordatorio por correo de cuota de verano pendiente'
  }
  return 'Enviar notificación por correo al alumno'
}
</script>

<template>
  <div class="table-container">
    <table class="modern-table">
      <thead>
        <tr>
          <th>Alumno</th>
          <th>Taller / Modalidad</th>
          <th>
            {{ apartado === 'PENDIENTES' ? 'Concepto de Adeudo' : 'Estatus de Cuota' }}
          </th>
          <th>
            {{ apartado === 'PENDIENTES' ? 'Monto Adeudado' : 'Siguiente Cuota / Monto' }}
          </th>
          <th>Estado</th>
          <th style="text-align: right; padding-right: 20px;">Acciones</th>
        </tr>
      </thead>

      <tbody>
        <tr
          v-for="item in items"
          :key="item.id"
          :class="{ 'row-warning-yellow': item.isHighlightedYellow }"
        >
          <!-- Alumno info -->
          <td>
            <div class="user-cell">
              <div class="avatar">
                <img
                  v-if="item.fotoUrl"
                  :src="item.fotoUrl"
                  alt="Foto"
                  class="avatar-img-table"
                />
                <span v-else>{{ item.alumno ? item.alumno.charAt(0).toUpperCase() : 'A' }}</span>
              </div>
              <div>
                <strong>{{ item.alumno || 'Alumno' }}</strong>
                <span v-if="item.matricula" class="cell-sub">Mat: {{ item.matricula }}</span>
              </div>
            </div>
          </td>

          <!-- Taller / Modalidad -->
          <td>
            <div style="display: flex; flex-direction: column; gap: 3px;">
              <strong>{{ item.taller }}</strong>
              <div style="display: flex; align-items: center; gap: 6px; flex-wrap: wrap;">
                <span class="cell-sub">{{ item.nombreGrupo }}</span>
                <span v-if="item.isVerano" class="status verano" style="padding: 2px 7px; font-size: 10px;">
                  <Sun :size="11" style="margin-right: 2px;" /> Curso de Verano
                </span>
                <template v-else>
                  <span class="cell-sub" style="font-size: 10px; color: #475569; font-weight: 600;">
                    Regular
                  </span>
                  <span
                    v-if="item.cobraInscripcion === false"
                    class="tag-badge"
                    style="background: #e0f2fe; color: #0369a1; font-size: 10px; padding: 1px 6px;"
                  >
                    Sin Inscripción
                  </span>
                </template>
              </div>
            </div>
          </td>

          <!-- Concepto -->
          <td>
            <div style="display: flex; flex-direction: column; gap: 2px;">
              <strong>{{ item.conceptoDetalle }}</strong>
              <small class="cell-sub">{{ item.infoSubtexto }}</small>
              <div v-if="item.isHighlightedYellow" class="alert-yellow-inline">
                <AlertTriangle :size="12" />
                <span>{{ item.alertNotice }}</span>
              </div>
            </div>
          </td>

          <!-- Monto -->
          <td>
            <div v-if="item.isVerano && apartado === 'PENDIENTES'">
              <strong style="color: #0284c7;">Monto Libre</strong>
              <span class="badge-tag-free">A definir</span>
            </div>
            <div v-else-if="item.montoTexto">
              <strong :class="apartado === 'PENDIENTES' ? 'text-danger' : 'text-success'">
                {{ item.montoTexto }}
              </strong>
              <span v-if="item.esCuotaFija" class="badge-tag-fixed">Taller</span>
            </div>
            <div v-else>
              <span class="cell-sub">-</span>
            </div>
          </td>

          <!-- Estado Badge -->
          <td>
            <span
              class="status"
              :class="{
                warning: item.statusCode === 'PROXIMO_A_VENCER',
                adeudo: item.statusCode === 'INSCRIPCION_PENDIENTE' || item.statusCode === 'MENSUALIDAD_ATRASADA' || item.statusCode === 'PENDIENTE_VERANO',
                paid: item.statusCode === 'AL_CORRIENTE' || item.statusCode === 'PAGADO_COMPLETO'
              }"
            >
              <AlertTriangle v-if="item.statusCode === 'PROXIMO_A_VENCER'" :size="12" />
              <CheckCircle2 v-else-if="item.statusCode === 'AL_CORRIENTE' || item.statusCode === 'PAGADO_COMPLETO'" :size="12" />
              <Clock v-else :size="12" />
              {{ item.statusLabel }}
            </span>
          </td>

          <!-- Action buttons -->
          <td style="text-align: right; padding-right: 16px;">
            <div style="display: flex; justify-content: flex-end; align-items: center; gap: 6px;">
              <!-- Botón Manual de Notificación Individual -->
              <button
                v-if="canNotify(item)"
                type="button"
                class="quick-notify-btn"
                :class="{
                  warning: item.statusCode === 'PROXIMO_A_VENCER',
                  danger: item.statusCode === 'INSCRIPCION_PENDIENTE' || item.statusCode === 'MENSUALIDAD_ATRASADA'
                }"
                :disabled="notifyingId === item.id"
                :title="getNotifyTooltip(item)"
                @click="emit('send-notification', item)"
              >
                <Loader2 v-if="notifyingId === item.id" :size="13" class="spin" />
                <Mail v-else :size="13" />
                <span>{{ notifyingId === item.id ? 'Enviando...' : 'Notificar' }}</span>
              </button>

              <!-- Acciones de Cobro -->
              <button
                v-if="apartado === 'PENDIENTES'"
                type="button"
                class="quick-pay-btn"
                @click="emit('open-cobro', item)"
              >
                <CreditCard :size="14" />
                <span>
                  Cobrar {{ item.isVerano ? 'Verano' : (item.suggestedTipoPago === 'INSCRIPCION' ? `Inscripción (${formatCurrency(item.suggestedMonto)})` : `Mensualidad (${formatCurrency(item.suggestedMonto)})`) }}
                </span>
              </button>

              <template v-else>
                <button
                  v-if="item.statusCode === 'PROXIMO_A_VENCER'"
                  type="button"
                  class="quick-pay-btn warning"
                  title="Registrar cobro de la mensualidad próxima a vencer"
                  @click="emit('open-cobro', item)"
                >
                  <AlertTriangle :size="14" />
                  <span>Cobrar Próx. Mes ({{ formatCurrency(item.suggestedMonto) }})</span>
                </button>

                <button
                  v-else-if="item.statusCode === 'AL_CORRIENTE'"
                  type="button"
                  class="quick-pay-btn"
                  style="background: #4f46e5;"
                  title="Adelantar cobro del siguiente mes"
                  @click="emit('open-cobro', item)"
                >
                  <Calendar :size="14" />
                  <span>Adelantar Mes ({{ formatCurrency(item.suggestedMonto) }})</span>
                </button>

                <span
                  v-else
                  class="status paid"
                  style="padding: 6px 10px; font-size: 12px;"
                >
                  <CheckCircle2 :size="14" />
                  <span>Ciclo Cubierto</span>
                </span>
              </template>
            </div>
          </td>
        </tr>

        <tr v-if="items.length === 0">
          <td colspan="6" class="empty-table-cell" style="padding: 35px 20px; text-align: center;">
            <div style="display: inline-flex; flex-direction: column; align-items: center; gap: 8px;">
              <CheckCircle2 v-if="apartado === 'PENDIENTES'" :size="32" style="color: #16a34a;" />
              <Calendar v-else :size="32" style="color: #64748b;" />
              <strong>
                {{ apartado === 'PENDIENTES' ? '¡Excelente! No hay alumnos con adeudos pendientes.' : 'No se encontraron alumnos en este apartado.' }}
              </strong>
              <span class="cell-sub">
                {{ apartado === 'PENDIENTES' ? 'Todos los alumnos inscritos van al corriente con sus inscripciones y cuotas.' : 'No hay registros que coincidan con los filtros aplicados.' }}
              </span>
            </div>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
