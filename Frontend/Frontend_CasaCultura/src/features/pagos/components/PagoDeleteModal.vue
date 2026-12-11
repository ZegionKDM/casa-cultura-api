<script setup>
import { X, Trash2, AlertTriangle } from 'lucide-vue-next'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  isDeleting: {
    type: Boolean,
    default: false
  },
  pago: {
    type: Object,
    default: null
  }
})

const emit = defineEmits(['close', 'confirm'])
</script>

<template>
  <div
    v-if="show && pago"
    class="modal-backdrop"
    @click.self="emit('close')"
  >
    <div class="modal-card modal-delete-card">
      <div class="modal-header">
        <div style="display: flex; align-items: center; gap: 8px; color: #b91c1c;">
          <AlertTriangle :size="22" />
          <h3 style="margin: 0; color: #b91c1c;">Eliminar Pago Erróneo</h3>
        </div>
        <button
          class="modal-close"
          @click="emit('close')"
        >
          <X :size="20" />
        </button>
      </div>

      <div class="modal-body">
        <p style="color: #334155; font-size: 14px; margin-bottom: 14px;">
          ¿Estás seguro de que deseas eliminar permanentemente este pago registrado por error?
        </p>

        <!-- Payment preview details card -->
        <div class="selected-person-card" style="border-color: #fca5a5; background: #fff5f5; margin-bottom: 14px;">
          <div class="person-details">
            <div class="name-row">
              <strong style="color: #1e293b;">{{ pago.alumno || 'Alumno' }}</strong>
              <span v-if="pago.matricula" class="tag-badge tag-student">{{ pago.matricula }}</span>
            </div>
            <div style="margin-top: 4px; display: flex; flex-direction: column; gap: 2px; font-size: 13px;">
              <span><strong>Taller:</strong> {{ pago.taller || pago.grupo || 'Taller Cultural' }}</span>
              <span><strong>Concepto:</strong> {{ pago.tipoPago }} · Periodo: {{ pago.periodo || '-' }}</span>
              <span style="color: #b91c1c;"><strong>Monto Registrado:</strong> ${{ Number(pago.monto || 0).toLocaleString() }} MXN</span>
              <span v-if="pago.fechaPago"><strong>Fecha Pagada:</strong> {{ pago.fechaPago }}</span>
            </div>
          </div>
        </div>

        <div style="background: #fef2f2; border: 1px solid #fecaca; border-radius: 6px; padding: 10px 14px; font-size: 12.5px; color: #991b1b;">
          <strong>Nota importante:</strong> Al eliminar este pago, el saldo o cuota correspondiente volverá a aparecer como <em>Pendiente / Atrasada</em> en la lista de inscripciones del alumno.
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
          type="button"
          class="btn-primary"
          style="background: #dc2626; border-color: #dc2626;"
          :disabled="isDeleting"
          @click="emit('confirm', pago.id)"
        >
          <Trash2 :size="16" />
          {{ isDeleting ? 'Eliminando...' : 'Sí, Eliminar Pago' }}
        </button>
      </div>
    </div>
  </div>
</template>
