<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { clearStoredSession } from '../services/apiService'
import { syncRealtimeConnection } from '../services/realtimeSyncService.js'
import AppSidebar from './common/AppSidebar.vue'
import AppTopbar from './common/AppTopbar.vue'

const props = defineProps({
  role: {
    type: String,
    required: true,
  },
  username: {
    type: String,
    default: 'Usuario',
  },
  fullName: {
    type: String,
    default: '',
  },
  fotoUrl: {
    type: String,
    default: '',
  },
  badge: {
    type: String,
    default: '',
  },
  items: {
    type: Array,
    required: true,
  },
  active: {
    type: String,
    required: true,
  },
})

const emit = defineEmits(['navigate'])
const router = useRouter()
const menuOpen = ref(false)
const sidebarCollapsed = ref(false)

const roleLabel = computed(() => ({
  ALUMNO: 'Portal del Alumno',
  SUPERVISOR: 'Panel del Supervisor',
  SUPER_ADMIN: 'Super Administrador',
  DOCENTE: 'Portal del Docente',
}[props.role] || props.role))

const displayName = computed(() => props.fullName || props.username || 'Estudiante')

const userInitials = computed(() => {
  if (props.fullName) {
    const parts = props.fullName.trim().split(' ')
    if (parts.length >= 2) return `${parts[0][0]}${parts[1][0]}`.toUpperCase()
    return parts[0].slice(0, 2).toUpperCase()
  }
  return props.username ? props.username.slice(0, 2).toUpperCase() : 'AL'
})

const normalizedSections = computed(() => {
  const list = Array.isArray(props.items) ? props.items : []
  if (list.length === 0) return []
  const isGrouped = list.every((entry) => entry && Array.isArray(entry.items))
  if (isGrouped) return list
  return [{ title: 'MENÚ PRINCIPAL', items: list }]
})

const flatItems = computed(() =>
  normalizedSections.value.flatMap((section) => section.items || [])
)

const activeItem = computed(() => flatItems.value.find((item) => item.id === props.active))

function logout() {
  clearStoredSession()
  router.push('/')
}

function navigate(item) {
  emit('navigate', item.id)
  menuOpen.value = false
}

function toggleMenu() {
  if (window.innerWidth <= 1024) {
    menuOpen.value = !menuOpen.value
    return
  }
  menuOpen.value = false
  sidebarCollapsed.value = !sidebarCollapsed.value
}

onMounted(() => {
  syncRealtimeConnection()
})
</script>

<template>
  <div class="dashboard-shell" :class="{ 'sidebar-collapsed': sidebarCollapsed }">
    <!-- UNIVERSAL SIDEBAR -->
    <AppSidebar
      :role-label="roleLabel"
      :sections="normalizedSections"
      :active-id="active"
      :collapsed="sidebarCollapsed"
      :mobile-open="menuOpen"
      aria-label="Navegación principal"
      logout-label="Cerrar sesión"
      @select="navigate"
      @close-mobile="menuOpen = false"
      @logout="logout"
    />

    <!-- MAIN CONTENT SHELL -->
    <section class="dashboard-main">
      <!-- UNIVERSAL TOPBAR -->
      <AppTopbar
        :title="activeItem?.label || 'Dashboard'"
        subtitle="Sistema Escolar y Cultural • Heroica Ciudad de Tlaxiaco"
        home-title="Ir al Inicio / Dashboard"
        :user-name="displayName"
        :user-badge="badge || username"
        :user-photo-url="fotoUrl"
        :user-initials="userInitials"
        :show-cycle-badge="true"
        :show-fullscreen="true"
        :show-quick-logout="true"
        @toggle-menu="toggleMenu"
        @go-home="emit('navigate', 'resumen')"
        @logout="logout"
      >
        <template v-if="$slots['topbar-actions']" #actions>
          <slot name="topbar-actions" />
        </template>
      </AppTopbar>

      <!-- VIEW SLOT -->
      <main class="dashboard-content">
        <slot />
      </main>
    </section>
  </div>
</template>

<style scoped>
.dashboard-shell {
  height: 100vh;
  height: 100dvh;
  max-height: 100vh;
  max-height: 100dvh;
  width: 100%;
  max-width: 100%;
  overflow: hidden;
  display: flex;
  color: var(--app-text, #1e293b);
  background: var(--app-bg, #f5f6fa);
  position: relative;
}

/* ==========================================================
   MAIN VIEW SHELL (Fixed Topbar + Independently Scrolling Content)
   ========================================================== */
.dashboard-main {
  min-width: 0;
  flex: 1;
  height: 100vh;
  height: 100dvh;
  max-height: 100vh;
  max-height: 100dvh;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  position: relative;
  background: var(--app-bg, #f5f6fa);
}

.dashboard-content {
  padding: 28px max(32px, env(safe-area-inset-right, 0px)) calc(40px + env(safe-area-inset-bottom, 0px)) max(32px, env(safe-area-inset-left, 0px));
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  background: var(--app-bg, #f5f6fa);
}

@media (max-width: 1024px) {
  .dashboard-content {
    padding: 20px max(16px, env(safe-area-inset-right, 0px)) calc(28px + env(safe-area-inset-bottom, 0px)) max(16px, env(safe-area-inset-left, 0px));
  }
}

/* ==========================================================
   PRINT MEDIA RULES FOR LAYOUT
   ========================================================== */
@media print {
  .dashboard-shell {
    background: transparent !important;
    height: auto !important;
    max-height: none !important;
    overflow: visible !important;
    display: block !important;
    padding: 0 !important;
    margin: 0 !important;
  }

  .dashboard-main {
    display: block !important;
    height: auto !important;
    max-height: none !important;
    overflow: visible !important;
    padding: 0 !important;
    margin: 0 !important;
    min-width: auto !important;
    background: transparent !important;
  }

  .dashboard-content {
    display: block !important;
    padding: 0 !important;
    margin: 0 !important;
    overflow: visible !important;
    background: transparent !important;
  }
}
</style>
