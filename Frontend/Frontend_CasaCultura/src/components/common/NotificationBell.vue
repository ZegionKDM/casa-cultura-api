<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import {
  AlertTriangle,
  Bell,
  CheckCheck,
  CheckCircle2,
  Clock,
  CreditCard,
  ExternalLink,
  UserPlus,
} from 'lucide-vue-next'
import { apiRequest } from '../../services/apiService'
import { useRealtimeSync } from '../../composables/useRealtimeSync.js'

const SUPERVISOR_ALLOWED_TYPES = new Set([
  'PAGO_RETRASADO',
  'PAGO_PROXIMO_VENCER',
  'PAGO_FALTANTE',
  'PAGO_INSCRIPCION_PENDIENTE',
  'ALUMNO_SIN_USUARIO',
])

const props = defineProps({
  role: {
    type: String,
    default: 'SUPERVISOR',
  },
  sseModules: {
    type: Array,
    default: () => ['PAGOS', 'ALUMNOS', 'INSCRIPCIONES', 'USUARIOS'],
  },
})

const emit = defineEmits(['navigate', 'open'])

const { subscribe: subscribeRealtime } = useRealtimeSync()

const wrapperRef = ref(null)
const showPanel = ref(false)
const rawNotifications = ref([])
const isLoading = ref(false)

const isSupervisorRole = computed(() => String(props.role || '').toUpperCase().replace('ROLE_', '') === 'SUPERVISOR')

const visibleNotifications = computed(() => {
  const list = Array.isArray(rawNotifications.value) ? rawNotifications.value : []
  if (!isSupervisorRole.value) return list
  return list.filter((item) => item && SUPERVISOR_ALLOWED_TYPES.has(String(item.tipo || '').toUpperCase()))
})

const totalCount = computed(() => visibleNotifications.value.length)

function resolveTargetTab(notification) {
  const tipo = String(notification?.tipo || '').toUpperCase()
  const modulo = String(notification?.metadata?.modulo || '').toLowerCase()
  if (tipo === 'ALUMNO_SIN_USUARIO' || modulo === 'alumnos') {
    return 'alumnos'
  }
  return 'pagos'
}

function resolveActionLabel(notification) {
  if (isSupervisorRole.value) {
    return resolveTargetTab(notification) === 'alumnos' ? 'Ir a Alumnos' : 'Ir a Pagos'
  }
  return 'Ir al módulo'
}

async function loadNotifications({ silent = false } = {}) {
  try {
    if (!silent) {
      isLoading.value = true
    }
    const data = await apiRequest('/api/v1/notificaciones')
    rawNotifications.value = Array.isArray(data) ? data : []
  } catch (err) {
    if (!silent) {
      console.error('Error al cargar notificaciones:', err)
    }
  } finally {
    if (!silent) {
      isLoading.value = false
    }
  }
}

function togglePanel() {
  showPanel.value = !showPanel.value
  if (showPanel.value) {
    emit('open')
    loadNotifications()
  }
}

function closePanel() {
  showPanel.value = false
}

function handleClickOutside(event) {
  if (showPanel.value && wrapperRef.value && !wrapperRef.value.contains(event.target)) {
    showPanel.value = false
  }
}

function handleKeydown(event) {
  if (event.key === 'Escape' && showPanel.value) {
    showPanel.value = false
  }
}

async function handleLiberarNotificacion(id) {
  if (!id) return
  try {
    rawNotifications.value = rawNotifications.value.filter((n) => n.id !== id)
    await apiRequest(`/api/v1/notificaciones/${encodeURIComponent(id)}/liberar`, {
      method: 'POST',
    })
  } catch (err) {
    console.error('Error al liberar notificación:', err)
    await loadNotifications({ silent: true })
  }
}

async function handleLiberarTodas() {
  if (totalCount.value === 0) return
  try {
    rawNotifications.value = []
    await apiRequest('/api/v1/notificaciones/liberar-todas', {
      method: 'POST',
    })
  } catch (err) {
    console.error('Error al liberar todas las notificaciones:', err)
    await loadNotifications({ silent: true })
  }
}

function handleNotificationClick(notification) {
  showPanel.value = false
  const tab = resolveTargetTab(notification)
  const safeRuta = isSupervisorRole.value
    ? `/supervisor?tab=${tab}`
    : (notification?.ruta || '')
  emit('navigate', {
    tab,
    ruta: safeRuta,
    notification,
  })
}

onMounted(() => {
  if (typeof document !== 'undefined') {
    document.addEventListener('click', handleClickOutside)
    document.addEventListener('keydown', handleKeydown)
  }
  loadNotifications()
  subscribeRealtime(
    () => {
      loadNotifications({ silent: true })
    },
    { modules: props.sseModules, debounceMs: 300 }
  )
})

onBeforeUnmount(() => {
  if (typeof document !== 'undefined') {
    document.removeEventListener('click', handleClickOutside)
    document.removeEventListener('keydown', handleKeydown)
  }
})

defineExpose({
  refresh: loadNotifications,
  close: closePanel,
})
</script>

<template>
  <div ref="wrapperRef" class="notification-wrapper">
    <button
      class="icon-button notification"
      type="button"
      aria-label="Ver notificaciones"
      :aria-expanded="showPanel"
      data-testid="notification-bell-btn"
      @click.stop="togglePanel"
    >
      <Bell :size="19" />
      <span
        v-if="totalCount > 0"
        class="notification-badge"
        data-testid="notification-badge"
      >
        {{ totalCount }}
      </span>
    </button>

    <div
      v-if="showPanel"
      class="notifications-panel"
      role="region"
      aria-label="Panel de notificaciones"
      data-testid="notifications-panel"
      @click.stop
    >
      <div class="notifications-header">
        <div class="notif-header-title">
          <h3>Notificaciones</h3>
          <span v-if="totalCount > 0" class="notif-count-badge">
            {{ totalCount }}
          </span>
        </div>
        <button
          v-if="totalCount > 0"
          class="liberar-todas-btn"
          type="button"
          title="Liberar todas las notificaciones"
          @click.stop="handleLiberarTodas"
        >
          <CheckCheck :size="15" />
          <span>Liberar todas</span>
        </button>
      </div>

      <div v-if="isLoading" class="notifications-loading">
        Cargando notificaciones...
      </div>

      <div
        v-else-if="totalCount === 0"
        class="notifications-empty"
        data-testid="notifications-empty"
      >
        <CheckCircle2 :size="34" class="empty-icon" />
        <p><strong>Sin notificaciones pendientes</strong></p>
        <span>
          {{
            isSupervisorRole
              ? 'Todos los pagos y cuentas de alumnos están al día.'
              : 'No hay notificaciones pendientes por atender.'
          }}
        </span>
      </div>

      <div v-else class="notifications-list">
        <div
          v-for="notification in visibleNotifications"
          :key="notification.id"
          class="notification-item"
          :class="`severidad-${notification.severidad || 'info'}`"
          :data-notification-type="notification.tipo"
        >
          <div class="notif-icon-box">
            <AlertTriangle v-if="notification.tipo === 'PAGO_RETRASADO'" :size="18" />
            <Clock v-else-if="notification.tipo === 'PAGO_PROXIMO_VENCER'" :size="18" />
            <CreditCard
              v-else-if="notification.tipo === 'PAGO_FALTANTE' || notification.tipo === 'PAGO_INSCRIPCION_PENDIENTE'"
              :size="18"
            />
            <UserPlus v-else :size="18" />
          </div>

          <div class="notif-body">
            <div class="notif-title-row" @click="handleNotificationClick(notification)">
              <strong>{{ notification.titulo }}</strong>
              <span v-if="notification.fecha" class="notif-date">{{ notification.fecha }}</span>
            </div>
            <p class="notif-detail" @click="handleNotificationClick(notification)">
              {{ notification.detalle }}
            </p>
            <div class="notif-action-row">
              <button
                type="button"
                class="notif-link-btn"
                @click="handleNotificationClick(notification)"
              >
                <span>{{ resolveActionLabel(notification) }}</span>
                <ExternalLink :size="12" />
              </button>
              <button
                v-if="notification.liberable !== false"
                type="button"
                class="liberar-single-btn"
                title="Marcar como atendida y liberar"
                @click.stop="handleLiberarNotificacion(notification.id)"
              >
                Liberar
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.notification-wrapper {
  position: relative;
  flex-shrink: 0;
}

.icon-button {
  position: relative;
  width: 38px;
  height: 38px;
  min-width: 38px;
  min-height: 38px;
  padding: 0;
  border: 1px solid var(--topbar-btn-border, #e2e8f0);
  background: var(--topbar-btn-bg, #f8fafc);
  border-radius: 9px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: var(--topbar-btn-text, #475569);
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
  box-sizing: border-box;
}

.icon-button:hover {
  background: var(--topbar-btn-hover-bg, #eef2f6);
  border-color: var(--topbar-btn-hover-border, #cbd5e1);
  color: var(--topbar-btn-hover-text, #0f172a);
}

.notification-badge {
  position: absolute;
  top: 4px;
  right: 4px;
  background: #e23b3b;
  color: #ffffff;
  border-radius: 10px;
  font-size: 10px;
  font-weight: 700;
  min-width: 17px;
  height: 17px;
  padding: 0 4px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 2px solid var(--topbar-bg, #ffffff);
  line-height: 1;
}

.notifications-panel {
  position: absolute;
  top: calc(100% + 10px);
  right: 0;
  z-index: 120;
  background: var(--topbar-dropdown-bg, var(--surface-bg, #ffffff));
  border: 1px solid var(--border-color, #e1e5ec);
  border-radius: 12px;
  box-shadow: 0 16px 36px rgba(15, 23, 42, 0.22);
  width: min(390px, calc(100vw - 32px));
  max-height: 520px;
  display: flex;
  flex-direction: column;
  padding: 0;
  overflow: hidden;
  color: var(--text-primary, #1e293b);
}

.notifications-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px;
  background: var(--surface-subtle, #f8fafc);
  border-bottom: 1px solid var(--border-color, #edf0f4);
}

.notif-header-title {
  display: flex;
  align-items: center;
  gap: 8px;
}

.notifications-header h3 {
  margin: 0;
  color: var(--text-primary, #1e293b);
  font-size: 15px;
  font-weight: 700;
}

.notif-count-badge {
  font-size: 11px;
  background: var(--accent-soft-bg, #e0e7ff);
  color: var(--accent-soft-text, #3730a3);
  border: 1px solid var(--accent-soft-border, transparent);
  padding: 1px 8px;
  border-radius: 12px;
  font-weight: 700;
}

.liberar-todas-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  background: transparent;
  border: 1px solid transparent;
  color: var(--accent-primary, #4338ca);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  padding: 4px 8px;
  border-radius: 6px;
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.liberar-todas-btn:hover {
  background: var(--accent-soft-bg, #eef2ff);
  border-color: var(--accent-soft-border, transparent);
  color: var(--accent-soft-text, #312e81);
}

.notifications-loading {
  padding: 28px;
  text-align: center;
  font-size: 13px;
  color: var(--text-muted, #94a3b8);
}

.notifications-empty {
  padding: 36px 20px;
  text-align: center;
  color: var(--text-secondary, #64748b);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}

.empty-icon {
  color: #10b981;
}

.notifications-empty p {
  margin: 0;
  font-size: 14px;
  color: var(--text-primary, #1e293b);
}

.notifications-empty span {
  font-size: 12px;
  color: var(--text-muted, #94a3b8);
}

.notifications-list {
  overflow-y: auto;
  max-height: 420px;
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  overscroll-behavior: contain;
}

.notification-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px;
  border-radius: 8px;
  background: var(--surface-bg, #ffffff);
  border: 1px solid var(--border-color, #edf0f4);
  border-left-width: 4px;
  transition: background-color 0.16s ease, border-color 0.16s ease;
}

.notification-item:hover {
  background: var(--surface-subtle, #f8fafc);
}

.notification-item.severidad-danger {
  border-left-color: #ef4444;
}

.notification-item.severidad-warning {
  border-left-color: #f59e0b;
}

.notification-item.severidad-info {
  border-left-color: #3b82f6;
}

.notif-icon-box {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.severidad-danger .notif-icon-box {
  background: rgba(239, 68, 68, 0.14);
  color: #ef4444;
}

.severidad-warning .notif-icon-box {
  background: rgba(245, 158, 11, 0.15);
  color: #d97706;
}

.severidad-info .notif-icon-box {
  background: rgba(59, 130, 246, 0.15);
  color: #3b82f6;
}

.notif-body {
  flex: 1;
  min-width: 0;
}

.notif-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  cursor: pointer;
  margin-bottom: 2px;
}

.notif-title-row strong {
  font-size: 13px;
  color: var(--text-primary, #1e293b);
  font-weight: 600;
  line-height: 1.3;
}

.notif-date {
  font-size: 10px;
  color: var(--text-muted, #94a3b8);
  white-space: nowrap;
}

.notif-detail {
  font-size: 12px;
  color: var(--text-secondary, #64748b);
  margin: 0;
  line-height: 1.38;
  cursor: pointer;
}

.notif-action-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
  padding-top: 6px;
  border-top: 1px dashed var(--border-color, #e2e8f0);
}

.notif-link-btn {
  font-size: 11px;
  color: var(--accent-primary, #4338ca);
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  gap: 3px;
  background: none;
  border: none;
  padding: 0;
  cursor: pointer;
}

.notif-link-btn:hover {
  text-decoration: underline;
}

.liberar-single-btn {
  font-size: 11px;
  color: var(--text-secondary, #64748b);
  background: var(--surface-subtle, #f1f5f9);
  border: 1px solid var(--border-color, transparent);
  border-radius: 4px;
  padding: 3px 8px;
  font-weight: 500;
  cursor: pointer;
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.liberar-single-btn:hover {
  background: rgba(239, 68, 68, 0.14);
  border-color: rgba(239, 68, 68, 0.3);
  color: #ef4444;
}

@media (max-width: 768px) {
  .icon-button {
    width: 36px;
    height: 36px;
    min-width: 36px;
    min-height: 36px;
  }

  .notifications-panel {
    position: fixed;
    top: 66px;
    right: 12px;
    width: min(350px, calc(100vw - 24px));
  }
}
</style>
