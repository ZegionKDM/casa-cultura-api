<script setup>
import {
  CreditCard,
  CheckCircle2,
  Clock,
  AlertTriangle,
  Users
} from 'lucide-vue-next'

defineProps({
  stats: {
    type: Object,
    required: true
  }
})
</script>

<template>
  <div class="registrations-stats-banner payments-banner">
    <div class="reg-stat-card">
      <div class="stat-icon-wrapper total">
        <Users :size="20" />
      </div>
      <div class="stat-meta">
        <span class="stat-num">{{ stats.totalInscritos ?? stats.totalCount }}</span>
        <span class="stat-label">Alumnos Inscritos</span>
      </div>
    </div>

    <div class="reg-stat-card">
      <div class="stat-icon-wrapper bajas">
        <Clock :size="20" />
      </div>
      <div class="stat-meta">
        <span class="stat-num">${{ (stats.totalPendingAmt || 0).toLocaleString() }}</span>
        <span class="stat-label">{{ stats.pendingStudentsCount ?? stats.pendingCount }} Con Adeudos / Pendientes</span>
      </div>
    </div>

    <div class="reg-stat-card">
      <div class="stat-icon-wrapper retardos" style="background: #fef08a; color: #854d0e;">
        <AlertTriangle :size="20" />
      </div>
      <div class="stat-meta">
        <span class="stat-num" style="color: #a16207;">{{ stats.dueSoonCount ?? 0 }}</span>
        <span class="stat-label">Próximos a Vencer (≤ 7 días)</span>
      </div>
    </div>

    <div class="reg-stat-card">
      <div class="stat-icon-wrapper active">
        <CheckCircle2 :size="20" />
      </div>
      <div class="stat-meta">
        <span class="stat-num">${{ (stats.totalPaidAmt || 0).toLocaleString() }}</span>
        <span class="stat-label">{{ stats.upToDateStudentsCount ?? stats.paidCount }} Al Corriente / Pagados</span>
      </div>
    </div>
  </div>
</template>
