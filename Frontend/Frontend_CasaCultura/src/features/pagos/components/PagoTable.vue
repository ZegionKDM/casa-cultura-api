<script setup>
import { ref } from 'vue'
import { formatPaymentFolio } from '../../../utils/matriculaGenerator.js'
import {
  MoreVertical,
  Check,
  Edit2,
  Trash2,
  Calendar,
  Mail,
  Loader2,
  ShieldAlert
} from 'lucide-vue-next'

const props = defineProps({
  pagos: {
    type: Array,
    required: true
  },
  notifyingPaymentId: {
    type: [Number, String],
    default: null
  },
  allowModifications: {
    type: Boolean,
    default: true
  }
})

const emit = defineEmits(['mark-as-paid', 'edit-payment', 'delete-payment', 'notify-payment'])

const activeActionMenu = ref(null)

function toggleActionMenu(id) {
  activeActionMenu.value = activeActionMenu.value === id ? null : id
}
</script>

<template>
  <div class="table-container">
    <table class="modern-table">
      <thead>
        <tr>
          <th>Folio</th>
          <th>Alumno</th>
          <th>Concepto y Monto</th>
          <th>Taller / Periodo</th>
          <th>Fecha de Pago</th>
          <th>Estado</th>
          <th style="text-align: right; padding-right: 20px;">Acciones</th>
        </tr>
      </thead>

      <tbody>
        <tr
          v-for="item in pagos"
          :key="item.id"
        >
          <!-- Folio -->
          <td>
            <span class="folio-badge">
              {{ formatPaymentFolio(item) }}
            </span>
          </td>

          <!-- Alumno -->
          <td>
            <div class="user-cell">
              <div class="avatar">
                <img
                  v-if="item.fotoUrl"
                  :src="item.fotoUrl"
                  alt="Foto del alumno"
                  class="avatar-img-table"
                />
                <span v-else>{{ item.alumno ? item.alumno.charAt(0).toUpperCase() : 'A' }}</span>
              </div>
              <div>
                <strong>{{ item.alumno || 'Alumno del Centro' }}</strong>
                <span v-if="item.matricula" class="cell-sub">Mat: {{ item.matricula }}</span>
              </div>
            </div>
          </td>

          <!-- Concepto y Monto -->
          <td>
            <strong class="text-success">${{ item.monto?.toLocaleString() || '0' }} MXN</strong>
            <span class="cell-sub-block">{{ item.tipoPago || 'PAGO' }}</span>
          </td>

          <!-- Taller / Periodo -->
          <td>
            <strong>{{ item.taller || item.grupo || 'Taller Cultural' }}</strong>
            <span class="cell-sub-block">Periodo: {{ item.periodo || 'General' }}</span>
          </td>

          <!-- Fecha de Pago / Vencimiento -->
          <td>
            <div style="display: flex; flex-direction: column; gap: 2px;">
              <span style="display: inline-flex; align-items: center; gap: 4px; font-weight: 600; font-size: 13px; color: #1e293b;">
                <Calendar :size="13" style="color: #64748b;" />
                {{ item.fechaPago || 'Sin registrar' }}
              </span>
              <span v-if="item.fechaVencimiento" class="cell-sub" style="font-size: 11px;">
                Vence: {{ item.fechaVencimiento }}
              </span>
            </div>
          </td>

          <!-- Estado -->
          <td>
            <span
              class="status"
              :class="{
                paid: item.estado === 'PAGADO',
                inactive: item.estado === 'VENCIDO',
                pending: item.estado === 'PENDIENTE'
              }"
            >
              {{ item.estado }}
            </span>
          </td>

          <!-- Acciones Kebab y Botón Rápido -->
          <td style="text-align: right; position: relative;">
            <div style="display: inline-flex; align-items: center; justify-content: flex-end; gap: 4px;">
              <button
                v-if="item.estado !== 'PAGADO'"
                type="button"
                class="action-button"
                style="color: #4338ca;"
                :disabled="notifyingPaymentId === item.id"
                :title="item.estado === 'VENCIDO' ? 'Enviar aviso de pago retrasado por correo' : 'Enviar recordatorio de pago pendiente por correo'"
                @click="emit('notify-payment', item)"
              >
                <Loader2 v-if="notifyingPaymentId === item.id" :size="16" class="spin" />
                <Mail v-else :size="16" />
              </button>

              <button
                class="action-button"
                aria-label="Acciones"
                @click="toggleActionMenu(item.id)"
              >
                <MoreVertical :size="19" />
              </button>
            </div>

            <!-- Kebab Popover Menu -->
            <div
              v-if="activeActionMenu === item.id"
              class="row-menu"
              style="right: 10px; min-width: 220px;"
            >
              <button
                v-if="item.estado !== 'PAGADO'"
                :disabled="notifyingPaymentId === item.id"
                @click="emit('notify-payment', item); activeActionMenu = null"
              >
                <Mail :size="14" /> Notificar por Correo
              </button>

              <button
                v-if="allowModifications"
                @click="emit('edit-payment', item); activeActionMenu = null"
              >
                <Edit2 :size="14" /> Modificar Pago / Fecha
              </button>

              <button
                v-if="item.estado !== 'PAGADO'"
                @click="emit('mark-as-paid', item.id); activeActionMenu = null"
              >
                <Check :size="14" /> Marcar como Pagado
              </button>

              <button
                v-if="allowModifications"
                style="color: #dc2626;"
                @click="emit('delete-payment', item); activeActionMenu = null"
              >
                <Trash2 :size="14" /> Eliminar Pago Erróneo
              </button>

              <div
                v-if="!allowModifications"
                style="padding: 8px 10px; font-size: 11px; color: #64748b; line-height: 1.35; background: #f8fafc; border-radius: 6px; margin: 4px; border: 1px dashed #cbd5e1; display: flex; align-items: flex-start; gap: 6px;"
              >
                <ShieldAlert :size="14" style="color: #f59e0b; flex-shrink: 0; margin-top: 1px;" />
                <span>Para correcciones o cancelar recibos, acuda con el Super Administrador.</span>
              </div>
            </div>
          </td>
        </tr>

        <tr v-if="pagos.length === 0">
          <td colspan="7" class="empty-table-cell">
            No se encontraron cobros registrados.
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.folio-badge {
  display: inline-block;
  font-family: monospace;
  font-size: 12px;
  font-weight: 700;
  color: var(--color-primary, #4051a3);
  background: var(--bg-soft, #eef2ff);
  border: 1px solid var(--border-color, #c7d2fe);
  padding: 3px 8px;
  border-radius: 6px;
  white-space: nowrap;
}
</style>
