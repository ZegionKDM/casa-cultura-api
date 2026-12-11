<script setup>
import { computed, ref, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Bell,
  CheckCheck,
  CreditCard,
  UserPlus,
  BarChart3,
  ExternalLink,
  CheckCircle2,
  Clock,
  AlertTriangle,
  Mail,
  BookOpen,
  GraduationCap,
  X
} from 'lucide-vue-next'
import AppTopbar from '../common/AppTopbar.vue'
import { apiRequest, clearStoredSession } from '../../services/apiService'
import { notifyAllAutomaticPayments } from '../../services/superAdminService.js'
import { useRealtimeSync } from '../../composables/useRealtimeSync.js'
import { toggleAdminSidebar } from './adminNavState.js'

const route = useRoute()
const router = useRouter()
const { subscribe: subscribeRealtime } = useRealtimeSync()

const topbarRef = ref(null)
const showNotifications = ref(false)
const storedUser = ref(null)
const notificationWrapperRef = ref(null)

const notifications = ref([])
const isLoadingNotifications = ref(false)

const showLoginPaymentReminder = ref(false)
const isSendingEmails = ref(false)
const emailFeedback = ref('')

const paymentNotifications = computed(() => {
  return (notifications.value || []).filter(n =>
    n.tipo === 'PAGO_RETRASADO' ||
    n.tipo === 'PAGO_PROXIMO_VENCER' ||
    n.tipo === 'PAGO_INSCRIPCION_PENDIENTE' ||
    n.tipo === 'PAGO_FALTANTE'
  )
})

const paymentOverdueCount = computed(() => {
  return paymentNotifications.value.filter(n => n.tipo === 'PAGO_RETRASADO').length
})

const paymentUpcomingCount = computed(() => {
  return paymentNotifications.value.filter(n => n.tipo === 'PAGO_PROXIMO_VENCER').length
})

const paymentPendingEnrollmentCount = computed(() => {
  return paymentNotifications.value.filter(n => n.tipo === 'PAGO_INSCRIPCION_PENDIENTE').length
})

const docentesSinUsuarioCount = computed(() => {
  return (notifications.value || []).filter(n => n.tipo === 'DOCENTE_SIN_USUARIO').length
})

const alumnosSinUsuarioCount = computed(() => {
  return (notifications.value || []).filter(n => n.tipo === 'ALUMNO_SIN_USUARIO').length
})

const checkLoginReminder = () => {
  const role = String(storedUser.value?.rol || storedUser.value?.nombreRol || '').toUpperCase()
  const isSuperAdmin = role.includes('SUPER_ADMIN') || role.includes('SUPERVISOR')
  const alreadySeen = typeof window !== 'undefined' && window.sessionStorage?.getItem('casa-cultura-login-reminder-seen')

  if (isSuperAdmin && !alreadySeen && (notifications.value || []).length > 0) {
    showLoginPaymentReminder.value = true
  }
}

const dismissLoginReminder = () => {
  showLoginPaymentReminder.value = false
  if (typeof window !== 'undefined') {
    window.sessionStorage?.setItem('casa-cultura-login-reminder-seen', 'true')
  }
}

const handleSendPaymentEmails = async () => {
  try {
    isSendingEmails.value = true
    emailFeedback.value = ''
    const res = await notifyAllAutomaticPayments(7)
    const count = res?.totalNotificacionesEnviadas ?? res?.data?.totalNotificacionesEnviadas ?? 0
    emailFeedback.value = `¡Notificaciones enviadas! Se enviaron ${count} correos a los alumnos.`
    setTimeout(() => {
      emailFeedback.value = ''
    }, 6000)
  } catch (err) {
    emailFeedback.value = 'Error al enviar notificaciones: ' + (err.message || err)
  } finally {
    isSendingEmails.value = false
  }
}

const loadNotifications = async ({ silent = false } = {}) => {
  try {
    if (!silent) {
      isLoadingNotifications.value = true
    }
    const data = await apiRequest('/api/v1/notificaciones')
    if (Array.isArray(data)) {
      notifications.value = data
      if (!silent) {
        checkLoginReminder()
      }
    } else {
      notifications.value = []
    }
  } catch (err) {
    if (!silent) {
      console.error('Error al cargar notificaciones:', err)
    }
  } finally {
    if (!silent) {
      isLoadingNotifications.value = false
    }
  }
}

const toggleNotifications = () => {
  showNotifications.value = !showNotifications.value
  if (showNotifications.value) {
    topbarRef.value?.closeUserMenu?.()
    loadNotifications()
  }
}

const handleClickOutside = (event) => {
  if (
    showNotifications.value &&
    notificationWrapperRef.value &&
    !notificationWrapperRef.value.contains(event.target)
  ) {
    showNotifications.value = false
  }
}

const handleLiberarNotificacion = async (id) => {
  try {
    notifications.value = notifications.value.filter((n) => n.id !== id)
    await apiRequest(`/api/v1/notificaciones/${encodeURIComponent(id)}/liberar`, {
      method: 'POST'
    })
  } catch (err) {
    console.error('Error al liberar notificación:', err)
    await loadNotifications()
  }
}

const handleLiberarTodas = async () => {
  try {
    notifications.value = []
    await apiRequest('/api/v1/notificaciones/liberar-todas', {
      method: 'POST'
    })
  } catch (err) {
    console.error('Error al liberar todas las notificaciones:', err)
    await loadNotifications()
  }
}

const handleNavigate = (ruta) => {
  if (ruta) {
    showNotifications.value = false
    router.push(ruta)
  }
}

onMounted(() => {
  const serialized =
    (typeof window !== 'undefined' && window.localStorage?.getItem('casa-cultura-user')) ||
    (typeof window !== 'undefined' && window.sessionStorage?.getItem('casa-cultura-user')) ||
    null
  if (serialized) {
    try {
      storedUser.value = JSON.parse(serialized)
    } catch {
      storedUser.value = null
    }
  }

  if (typeof document !== 'undefined') {
    document.addEventListener('click', handleClickOutside)
  }
  loadNotifications()
  subscribeRealtime(
    () => {
      loadNotifications({ silent: true })
    },
    { modules: ['ALUMNOS', 'DOCENTES', 'USUARIOS', 'PAGOS', 'INSCRIPCIONES'], debounceMs: 350 }
  )
})

onBeforeUnmount(() => {
  if (typeof document !== 'undefined') {
    document.removeEventListener('click', handleClickOutside)
  }
})

const headerTitle = computed(() => route.meta?.title || 'Dashboard')
const headerSubtitle = computed(() => route.meta?.subtitle || 'Casa de la Cultura de Tlaxiaco')

const userName = computed(() => {
  if (storedUser.value?.persona) {
    return `${storedUser.value.persona.nombre} ${storedUser.value.persona.apellidoPaterno || ''}`.trim()
  }
  return storedUser.value?.nombreUsuario || 'Super Admin'
})

const userRole = computed(() => {
  const rawRole = storedUser.value?.rol || 'SUPER_ADMIN'
  const cleanRole = String(rawRole).replace('ROLE_', '')
  if (cleanRole === 'SUPER_ADMIN') return 'Super Administrador'
  if (cleanRole === 'SUPERVISOR') return 'Supervisor'
  if (cleanRole === 'DOCENTE') return 'Docente'
  if (cleanRole === 'ALUMNO') return 'Alumno'
  return cleanRole
})

const userPhotoUrl = computed(() => {
  return storedUser.value?.persona?.fotoUrl || storedUser.value?.fotoUrl || ''
})

const userInitials = computed(() => {
  if (userName.value) {
    const parts = userName.value.trim().split(' ')
    if (parts.length >= 2) return `${parts[0][0]}${parts[1][0]}`.toUpperCase()
    return parts[0].slice(0, 2).toUpperCase()
  }
  return 'SA'
})

const handleLogout = async () => {
  clearStoredSession()
  await router.push('/')
}
</script>

<template>
  <AppTopbar
    ref="topbarRef"
    :title="headerTitle"
    :subtitle="headerSubtitle"
    home-to="/admin/dashboard"
    home-title="Panel Principal / Inicio"
    :user-name="userName"
    :user-badge="userRole"
    :user-photo-url="userPhotoUrl"
    :user-initials="userInitials"
    :show-cycle-badge="true"
    :show-fullscreen="true"
    :use-user-dropdown="true"
    @toggle-menu="toggleAdminSidebar"
    @logout="handleLogout"
  >
    <template #actions>
      <!-- Notificaciones con panel interactivo y cierre al hacer clic fuera -->
      <div ref="notificationWrapperRef" class="notification-wrapper">
        <button
          class="icon-button notification"
          type="button"
          aria-label="Ver notificaciones"
          :aria-expanded="showNotifications"
          @click.stop="toggleNotifications"
        >
          <Bell :size="19" />
          <span v-if="notifications.length > 0" class="notification-badge">
            {{ notifications.length }}
          </span>
        </button>

        <div
          v-if="showNotifications"
          class="notifications-panel"
          @click.stop
        >
          <div class="notifications-header">
            <div class="notif-header-title">
              <h3>Notificaciones</h3>
              <span v-if="notifications.length > 0" class="notif-count-badge">
                {{ notifications.length }}
              </span>
            </div>
            <button
              v-if="notifications.length > 0"
              class="liberar-todas-btn"
              type="button"
              title="Liberar todas las notificaciones"
              @click.stop="handleLiberarTodas"
            >
              <CheckCheck :size="15" />
              Liberar todas
            </button>
          </div>

          <div v-if="isLoadingNotifications" class="notifications-loading">
            Cargando notificaciones...
          </div>

          <div v-else-if="notifications.length === 0" class="notifications-empty">
            <CheckCircle2 :size="34" class="empty-icon" />
            <p><strong>¡Todo al día!</strong></p>
            <span>No hay notificaciones pendientes por atender.</span>
          </div>

          <div v-else class="notifications-list">
            <div
              v-for="notification in notifications"
              :key="notification.id"
              class="notification-item"
              :class="`severidad-${notification.severidad}`"
            >
              <div class="notif-icon-box">
                <CreditCard v-if="notification.tipo === 'PAGO_FALTANTE' || notification.tipo === 'PAGO_INSCRIPCION_PENDIENTE'" :size="18" />
                <AlertTriangle v-else-if="notification.tipo === 'PAGO_RETRASADO'" :size="18" />
                <Clock v-else-if="notification.tipo === 'PAGO_PROXIMO_VENCER'" :size="18" />
                <BookOpen v-else-if="notification.tipo === 'DOCENTE_SIN_USUARIO'" :size="18" />
                <GraduationCap v-else-if="notification.tipo === 'ALUMNO_SIN_USUARIO'" :size="18" />
                <BarChart3 v-else :size="18" />
              </div>

              <div class="notif-body">
                <div class="notif-title-row" @click="handleNavigate(notification.ruta)">
                  <strong>{{ notification.titulo }}</strong>
                  <span class="notif-date">{{ notification.fecha }}</span>
                </div>
                <p class="notif-detail" @click="handleNavigate(notification.ruta)">
                  {{ notification.detalle }}
                </p>

                <div class="notif-action-row">
                  <button
                    v-if="notification.ruta"
                    type="button"
                    class="notif-link-btn"
                    @click.stop="handleNavigate(notification.ruta)"
                  >
                    Ir al módulo <ExternalLink :size="12" />
                  </button>
                  <button
                    type="button"
                    class="liberar-single-btn"
                    title="Liberar esta notificación"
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
  </AppTopbar>

  <!-- Modal de Alertas y Pendientes al Iniciar Sesión para Super Admin -->
  <Teleport to="body">
    <div
      v-if="showLoginPaymentReminder"
      class="payment-reminder-modal-overlay"
      @click.self="dismissLoginReminder"
    >
      <div class="payment-reminder-card">
        <div class="reminder-card-header">
          <div class="reminder-title-box">
            <div class="reminder-icon-circle">
              <Bell :size="24" />
            </div>
            <div>
              <h3>Alertas y Pendientes al Iniciar Sesión</h3>
              <p>Casa de la Cultura de Tlaxiaco • Alertas Administrativas</p>
            </div>
          </div>
          <button
            class="reminder-close-btn"
            type="button"
            title="Cerrar recordatorio"
            @click="dismissLoginReminder"
          >
            <X :size="20" />
          </button>
        </div>

        <div class="reminder-stats-row">
          <div v-if="docentesSinUsuarioCount > 0" class="reminder-stat-pill orange">
            <span class="stat-number">{{ docentesSinUsuarioCount }}</span>
            <span class="stat-label">Docentes sin Usuario</span>
          </div>
          <div v-if="alumnosSinUsuarioCount > 0" class="reminder-stat-pill orange">
            <span class="stat-number">{{ alumnosSinUsuarioCount }}</span>
            <span class="stat-label">Alumnos sin Usuario</span>
          </div>
          <div v-if="paymentOverdueCount > 0" class="reminder-stat-pill danger">
            <span class="stat-number">{{ paymentOverdueCount }}</span>
            <span class="stat-label">Pagos Retrasados</span>
          </div>
          <div v-if="paymentUpcomingCount > 0" class="reminder-stat-pill warning">
            <span class="stat-number">{{ paymentUpcomingCount }}</span>
            <span class="stat-label">Próximos a Vencer (1 sem.)</span>
          </div>
          <div v-if="paymentPendingEnrollmentCount > 0" class="reminder-stat-pill orange">
            <span class="stat-number">{{ paymentPendingEnrollmentCount }}</span>
            <span class="stat-label">Inscripciones Pendientes</span>
          </div>
        </div>

        <p class="reminder-intro-text">
          Se han detectado alertas operativas en el sistema (docentes o alumnos sin usuario de acceso, pagos pendientes o próximos a vencer). Revisa el resumen a continuación para atenderlos a la brevedad.
        </p>

        <div class="reminder-items-list">
          <div
            v-for="item in notifications.slice(0, 6)"
            :key="item.id"
            class="reminder-item-row"
            :class="`severidad-${item.severidad}`"
          >
            <div class="reminder-item-icon">
              <AlertTriangle v-if="item.tipo === 'PAGO_RETRASADO'" :size="16" />
              <Clock v-else-if="item.tipo === 'PAGO_PROXIMO_VENCER'" :size="16" />
              <BookOpen v-else-if="item.tipo === 'DOCENTE_SIN_USUARIO'" :size="16" />
              <GraduationCap v-else-if="item.tipo === 'ALUMNO_SIN_USUARIO'" :size="16" />
              <CreditCard v-else :size="16" />
            </div>
            <div class="reminder-item-info">
              <strong>{{ item.titulo }}</strong>
              <span>{{ item.detalle }}</span>
            </div>
          </div>
          <div v-if="notifications.length > 6" class="reminder-more-count">
            Y {{ notifications.length - 6 }} notificación(es) pendiente(s) más...
          </div>
        </div>

        <div v-if="emailFeedback" class="reminder-email-feedback">
          {{ emailFeedback }}
        </div>

        <div class="reminder-card-footer">
          <button
            v-if="docentesSinUsuarioCount > 0 || alumnosSinUsuarioCount > 0"
            type="button"
            class="reminder-action-btn secondary-btn"
            @click="handleNavigate('/admin/usuarios'); dismissLoginReminder()"
          >
            <UserPlus :size="16" />
            <span>Gestionar Usuarios sin Acceso</span>
          </button>
          <button
            v-if="paymentNotifications.length > 0"
            type="button"
            class="reminder-action-btn email-btn"
            :disabled="isSendingEmails"
            @click="handleSendPaymentEmails"
          >
            <Mail :size="16" />
            <span>{{ isSendingEmails ? 'Enviando...' : 'Enviar Recordatorios de Pago' }}</span>
          </button>

          <div class="reminder-footer-right">
            <button
              type="button"
              class="reminder-action-btn secondary-btn"
              @click="dismissLoginReminder"
            >
              Entendido
            </button>
            <button
              type="button"
              class="reminder-action-btn primary-btn"
              @click="handleNavigate('/admin/pagos'); dismissLoginReminder()"
            >
              <span>Ir al Módulo de Pagos</span>
              <ExternalLink :size="15" />
            </button>
          </div>
        </div>
      </div>
    </div>
  </Teleport>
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
}

.notifications-panel {
  position: absolute;
  top: calc(100% + 10px);
  right: 0;
  z-index: 100;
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
  gap: 6px;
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
  padding: 1px 7px;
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
  line-height: 1.35;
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

/* Payment Reminder Modal Overlay */
.payment-reminder-modal-overlay {
  position: fixed;
  inset: 0;
  z-index: 9999;
  background-color: rgba(15, 23, 42, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  overscroll-behavior: contain;
  animation: fadeIn 150ms ease-out;
}

.payment-reminder-card {
  background: #ffffff;
  border-radius: 16px;
  max-width: 620px;
  width: 100%;
  box-shadow: 0 20px 50px rgba(15, 23, 42, 0.25);
  overflow: hidden;
  border: 1px solid #e2e8f0;
  display: flex;
  flex-direction: column;
}

.reminder-card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 20px 24px;
  background: #f8fafc;
  border-bottom: 1px solid #e2e8f0;
}

.reminder-title-box {
  display: flex;
  align-items: center;
  gap: 14px;
}

.reminder-icon-circle {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: #eff6ff;
  color: #2563eb;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.reminder-title-box h3 {
  margin: 0;
  font-size: 17px;
  font-weight: 700;
  color: #0f172a;
}

.reminder-title-box p {
  margin: 2px 0 0;
  font-size: 12px;
  color: #64748b;
}

.reminder-close-btn {
  border: none;
  background: transparent;
  color: #94a3b8;
  cursor: pointer;
  padding: 6px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.2s;
}

.reminder-close-btn:hover {
  background: #e2e8f0;
  color: #334155;
}

.reminder-stats-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  padding: 16px 24px 8px;
}

.reminder-stat-pill {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 10px 8px;
  border-radius: 10px;
  text-align: center;
}

.reminder-stat-pill.danger {
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #dc2626;
}

.reminder-stat-pill.warning {
  background: #fffbeb;
  border: 1px solid #fde68a;
  color: #d97706;
}

.reminder-stat-pill.orange {
  background: #fff7ed;
  border: 1px solid #fed7aa;
  color: #ea580c;
}

.stat-number {
  font-size: 22px;
  font-weight: 800;
  line-height: 1;
}

.stat-label {
  font-size: 11px;
  font-weight: 600;
  margin-top: 4px;
}

.reminder-intro-text {
  font-size: 13px;
  color: #475569;
  padding: 8px 24px;
  margin: 0;
  line-height: 1.45;
}

.reminder-items-list {
  padding: 0 24px;
  max-height: 220px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 8px 0;
}

.reminder-item-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 8px;
  font-size: 12px;
  border: 1px solid #e2e8f0;
}

.reminder-item-row.severidad-danger {
  background: #fef2f2;
  border-color: #fee2e2;
  color: #991b1b;
}

.reminder-item-row.severidad-warning {
  background: #fffbeb;
  border-color: #fef3c7;
  color: #92400e;
}

.reminder-item-icon {
  margin-top: 2px;
  flex-shrink: 0;
}

.reminder-item-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.reminder-item-info strong {
  font-size: 12px;
  font-weight: 700;
}

.reminder-item-info span {
  font-size: 11px;
  color: #475569;
  line-height: 1.35;
}

.reminder-more-count {
  text-align: center;
  font-size: 12px;
  font-weight: 600;
  color: #64748b;
  padding: 4px;
}

.reminder-email-feedback {
  margin: 0 24px 8px;
  padding: 8px 12px;
  background: #f0fdf4;
  border: 1px solid #bbf7d0;
  color: #166534;
  font-size: 12px;
  font-weight: 600;
  border-radius: 8px;
}

.reminder-card-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 24px;
  background: #f8fafc;
  border-top: 1px solid #e2e8f0;
  gap: 12px;
  flex-wrap: wrap;
}

.reminder-footer-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.reminder-action-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 9px 16px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  border: none;
  transition: all 0.2s ease;
}

.reminder-action-btn.email-btn {
  background: #0284c7;
  color: #ffffff;
}

.reminder-action-btn.email-btn:hover:not(:disabled) {
  background: #0369a1;
}

.reminder-action-btn.secondary-btn {
  background: #e2e8f0;
  color: #334155;
}

.reminder-action-btn.secondary-btn:hover {
  background: #cbd5e1;
}

.reminder-action-btn.primary-btn {
  background: #2563eb;
  color: #ffffff;
}

.reminder-action-btn.primary-btn:hover {
  background: #1d4ed8;
}

@keyframes fadeIn {
  from { opacity: 0; }
  to { opacity: 1; }
}
</style>
