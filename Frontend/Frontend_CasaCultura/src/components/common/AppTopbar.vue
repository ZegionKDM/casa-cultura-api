<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue'
import { Menu, Home, Maximize, Minimize, Sparkles, LogOut } from 'lucide-vue-next'
import { getDynamicCicloEscolarLabel } from '../../utils/academicCycle.js'

const props = defineProps({
  title: {
    type: String,
    default: 'Dashboard'
  },
  subtitle: {
    type: String,
    default: 'Casa de la Cultura de Tlaxiaco'
  },
  homeTo: {
    type: String,
    default: ''
  },
  homeTitle: {
    type: String,
    default: 'Ir al Inicio / Dashboard'
  },
  userName: {
    type: String,
    default: 'Usuario'
  },
  userBadge: {
    type: String,
    default: ''
  },
  userPhotoUrl: {
    type: String,
    default: ''
  },
  userInitials: {
    type: String,
    default: 'US'
  },
  showCycleBadge: {
    type: Boolean,
    default: true
  },
  cycleLabel: {
    type: String,
    default: () => getDynamicCicloEscolarLabel()
  },
  showFullscreen: {
    type: Boolean,
    default: true
  },
  showQuickLogout: {
    type: Boolean,
    default: false
  },
  useUserDropdown: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['toggle-menu', 'go-home', 'logout'])

const isFullscreen = ref(false)
const showUserMenu = ref(false)
const userMenuWrapperRef = ref(null)

const syncFullscreenState = () => {
  if (typeof document !== 'undefined') {
    isFullscreen.value = Boolean(document.fullscreenElement)
  }
}

const toggleFullscreen = async () => {
  if (typeof document === 'undefined') return
  if (!document.fullscreenElement) {
    if (document.documentElement.requestFullscreen) {
      await document.documentElement.requestFullscreen()
      isFullscreen.value = true
    }
  } else if (document.exitFullscreen) {
    await document.exitFullscreen()
    isFullscreen.value = false
  }
}

const toggleUserMenu = () => {
  if (!props.useUserDropdown) return
  showUserMenu.value = !showUserMenu.value
}

const closeUserMenu = () => {
  showUserMenu.value = false
}

const handleClickOutside = (event) => {
  if (
    showUserMenu.value &&
    userMenuWrapperRef.value &&
    !userMenuWrapperRef.value.contains(event.target)
  ) {
    showUserMenu.value = false
  }
}

onMounted(() => {
  if (typeof document !== 'undefined') {
    document.addEventListener('click', handleClickOutside)
    document.addEventListener('fullscreenchange', syncFullscreenState)
    syncFullscreenState()
  }
})

onBeforeUnmount(() => {
  if (typeof document !== 'undefined') {
    document.removeEventListener('click', handleClickOutside)
    document.removeEventListener('fullscreenchange', syncFullscreenState)
  }
})

defineExpose({ closeUserMenu })
</script>

<template>
  <header class="app-topbar topbar header">
    <div class="topbar-left">
      <button
        class="topbar-icon-btn menu-button menu-toggle-btn"
        type="button"
        aria-label="Mostrar u ocultar menú"
        title="Mostrar u ocultar menú lateral"
        @click="emit('toggle-menu')"
      >
        <Menu :size="19" />
      </button>

      <RouterLink
        v-if="homeTo"
        :to="homeTo"
        class="topbar-icon-btn home-button"
        aria-label="Inicio"
        :title="homeTitle"
      >
        <Home :size="18" />
      </RouterLink>
      <button
        v-else
        class="topbar-icon-btn home-button"
        type="button"
        aria-label="Inicio"
        :title="homeTitle"
        @click="emit('go-home')"
      >
        <Home :size="18" />
      </button>

      <div class="topbar-title">
        <strong class="topbar-heading" :title="title">{{ title }}</strong>
        <small v-if="subtitle" class="topbar-sub" :title="subtitle">{{ subtitle }}</small>
      </div>
    </div>

    <div class="topbar-right">
      <div v-if="showCycleBadge" class="cycle-badge">
        <Sparkles :size="13" class="sparkle-icon" />
        <span>{{ cycleLabel }}</span>
      </div>

      <!-- Slot opcional para acciones específicas del rol (p. ej. Notificaciones Super Admin) -->
      <slot name="actions" />

      <button
        v-if="showFullscreen"
        class="topbar-icon-btn fullscreen-button"
        type="button"
        aria-label="Pantalla completa"
        title="Pantalla completa"
        @click="toggleFullscreen"
      >
        <Minimize v-if="isFullscreen" :size="18" />
        <Maximize v-else :size="18" />
      </button>

      <div ref="userMenuWrapperRef" class="user-menu-wrapper">
        <div
          class="topbar-user"
          :class="{ 'is-interactive': useUserDropdown }"
          @click.stop="toggleUserMenu"
        >
          <div class="avatar-capsule">
            <img
              v-if="userPhotoUrl"
              :src="userPhotoUrl"
              alt="Foto de perfil"
              class="avatar-capsule-img"
            />
            <span v-else class="avatar-initials">{{ userInitials }}</span>
          </div>

          <div class="user-meta">
            <strong class="user-name" :title="userName">{{ userName }}</strong>
            <div v-if="userBadge" class="user-sub-row">
              <span class="matricula-tag" :title="userBadge">{{ userBadge }}</span>
            </div>
          </div>

          <button
            v-if="showQuickLogout"
            class="quick-logout-btn"
            type="button"
            aria-label="Cerrar sesión"
            title="Cerrar sesión"
            @click.stop="emit('logout')"
          >
            <LogOut :size="16" />
          </button>
        </div>

        <div
          v-if="useUserDropdown && showUserMenu"
          class="user-dropdown"
          @click.stop
        >
          <div class="user-dropdown-header">
            <div class="user-dropdown-top">
              <div class="avatar-capsule small">
                <img
                  v-if="userPhotoUrl"
                  :src="userPhotoUrl"
                  alt="Foto"
                  class="avatar-capsule-img"
                />
                <span v-else class="avatar-initials">{{ userInitials }}</span>
              </div>
              <div class="user-dropdown-meta">
                <strong>{{ userName }}</strong>
                <span v-if="userBadge">{{ userBadge }}</span>
              </div>
            </div>
          </div>
          <button
            class="logout-btn"
            type="button"
            @click="emit('logout')"
          >
            <LogOut :size="16" />
            Cerrar Sesión
          </button>
        </div>
      </div>
    </div>
  </header>
</template>

<style scoped>
/* ==========================================================
   UNIVERSAL NAVBAR (Strictly Uniform Height & Theme Tokens)
   ========================================================== */
.app-topbar {
  height: calc(68px + env(safe-area-inset-top, 0px));
  min-height: calc(68px + env(safe-area-inset-top, 0px));
  max-height: calc(68px + env(safe-area-inset-top, 0px));
  width: 100%;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: env(safe-area-inset-top, 0px) max(28px, env(safe-area-inset-right, 0px)) 0 max(28px, env(safe-area-inset-left, 0px));
  margin: 0;
  border-bottom: 1px solid var(--topbar-border, #e2e8f0);
  background: var(--topbar-bg, #ffffff);
  position: sticky;
  top: 0;
  z-index: 30;
  box-shadow: var(--topbar-shadow, 0 1px 3px rgba(15, 23, 42, 0.04));
  flex-wrap: nowrap;
  box-sizing: border-box;
  line-height: 1.25;
}

.topbar-left {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
  flex: 1 1 auto;
  overflow: hidden;
}

.topbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
  min-width: 0;
}

/* Uniform 38x38 Action Icon Buttons */
.topbar-icon-btn {
  width: 38px;
  height: 38px;
  min-width: 38px;
  min-height: 38px;
  padding: 0;
  margin: 0;
  border: 1px solid var(--topbar-btn-border, #e2e8f0);
  border-radius: 9px;
  color: var(--topbar-btn-text, #475569);
  background: var(--topbar-btn-bg, #f8fafc);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  text-decoration: none;
  cursor: pointer;
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
  flex-shrink: 0;
  box-sizing: border-box;
}

.topbar-icon-btn:hover {
  background: var(--topbar-btn-hover-bg, #eef2f6);
  border-color: var(--topbar-btn-hover-border, #cbd5e1);
  color: var(--topbar-btn-hover-text, #0f172a);
}

.topbar-icon-btn.router-link-active {
  background: var(--topbar-btn-active-bg, #eef2ff);
  border-color: var(--topbar-btn-active-border, #c7d2fe);
  color: var(--topbar-btn-active-text, #3156b8);
}

/* Dynamic Title & Subtitle */
.topbar-title {
  display: flex;
  flex-direction: column;
  justify-content: center;
  min-width: 0;
  overflow: hidden;
  gap: 2px;
}

.topbar-heading {
  display: block;
  margin: 0;
  font-size: var(--navbar-title-size, 17px);
  font-weight: var(--navbar-title-weight, 700);
  line-height: 1.2;
  color: var(--topbar-title, #0f172a);
  letter-spacing: -0.01em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.topbar-sub {
  display: block;
  margin: 0;
  font-size: var(--navbar-sub-size, 11.5px);
  line-height: 1.2;
  color: var(--topbar-subtitle, #64748b);
  font-weight: var(--navbar-sub-weight, 500);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* Cycle Chip */
.cycle-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  padding: 0 12px;
  background: var(--topbar-cycle-bg, #f0fdf4);
  border: 1px solid var(--topbar-cycle-border, #bbf7d0);
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  color: var(--topbar-cycle-text, #166534);
  white-space: nowrap;
  flex-shrink: 0;
  box-sizing: border-box;
}

.sparkle-icon {
  color: var(--topbar-cycle-icon, #16a34a);
  flex-shrink: 0;
}

/* User Capsule & Dropdown */
.user-menu-wrapper {
  position: relative;
  flex-shrink: 0;
}

.topbar-user {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 44px;
  max-height: 44px;
  padding: 4px 10px 4px 5px;
  border-radius: 999px;
  border: 1px solid var(--topbar-user-border, #e2e8f0);
  background: var(--topbar-user-bg, #f8fafc);
  flex-shrink: 0;
  box-sizing: border-box;
  transition: background-color 0.16s ease, border-color 0.16s ease;
}

.topbar-user.is-interactive {
  cursor: pointer;
}

.topbar-user.is-interactive:hover {
  background: var(--topbar-btn-hover-bg, #f1f5f9);
  border-color: var(--topbar-btn-hover-border, #cbd5e1);
}

.avatar-capsule {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  overflow: hidden;
  background: var(--topbar-avatar-bg, linear-gradient(135deg, #4051a3 0%, #6366f1 100%));
  color: #ffffff;
  display: grid;
  place-items: center;
  font-weight: 700;
  font-size: 12px;
  flex-shrink: 0;
}

.avatar-capsule.small {
  width: 32px;
  height: 32px;
  font-size: 11px;
}

.avatar-capsule-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.avatar-initials {
  letter-spacing: 0.04em;
}

.user-meta {
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding-right: 2px;
  min-width: 0;
  max-width: 175px;
  overflow: hidden;
  gap: 1px;
}

.user-name {
  font-size: 12.5px;
  font-weight: 700;
  color: var(--topbar-title, #0f172a);
  line-height: 1.2;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  display: block;
  max-width: 170px;
}

.user-sub-row {
  display: flex;
  align-items: center;
  min-width: 0;
  white-space: nowrap;
}

.matricula-tag {
  font-size: 10px;
  font-weight: 700;
  color: var(--topbar-badge-text, #4051a3);
  background: var(--topbar-badge-bg, #e0e7ff);
  padding: 1px 6px;
  border-radius: 4px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 140px;
  display: inline-block;
  line-height: 1.25;
}

.quick-logout-btn {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  border: none;
  background: transparent;
  color: var(--topbar-subtitle, #94a3b8);
  display: grid;
  place-items: center;
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease;
  margin-left: 2px;
  flex-shrink: 0;
}

.quick-logout-btn:hover {
  background: var(--topbar-logout-hover-bg, #fee2e2);
  color: var(--topbar-logout-hover-text, #dc2626);
}

.user-dropdown {
  position: absolute;
  top: calc(100% + 10px);
  right: 0;
  z-index: 100;
  width: 230px;
  padding: 12px;
  background: var(--topbar-dropdown-bg, #ffffff);
  border: 1px solid var(--topbar-border, #e1e5ec);
  border-radius: 12px;
  box-shadow: 0 16px 36px rgb(25 35 55 / 18%);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.user-dropdown-header {
  padding-bottom: 8px;
  border-bottom: 1px solid var(--topbar-border, #edf0f4);
}

.user-dropdown-top {
  display: flex;
  align-items: center;
  gap: 10px;
}

.user-dropdown-meta {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.user-dropdown-meta strong {
  font-size: 13px;
  color: var(--topbar-title, #202838);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.user-dropdown-meta span {
  font-size: 11px;
  color: var(--topbar-subtitle, #64748b);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.logout-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  width: 100%;
  padding: 8px 10px;
  border: none;
  background: #fee2e2;
  color: #dc2626;
  border-radius: 8px;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 0.2s ease;
}

.logout-btn:hover {
  background: #fecaca;
}

/* ==========================================================
   RESPONSIVE BREAKPOINTS (Strict Uniform Heights)
   ========================================================== */
@media (max-width: 1280px) {
  .app-topbar {
    height: 68px;
    min-height: 68px;
    max-height: 68px;
    padding: 0 20px;
  }

  .topbar-right {
    gap: 10px;
  }

  .cycle-badge,
  .topbar-sub {
    display: none !important;
  }

  .user-meta {
    max-width: 135px;
  }

  .user-name {
    max-width: 128px;
  }

  .matricula-tag {
    max-width: 105px;
  }
}

@media (max-width: 1024px) {
  .app-topbar {
    height: calc(68px + env(safe-area-inset-top, 0px));
    min-height: calc(68px + env(safe-area-inset-top, 0px));
    max-height: calc(68px + env(safe-area-inset-top, 0px));
    padding: env(safe-area-inset-top, 0px) max(16px, env(safe-area-inset-right, 0px)) 0 max(16px, env(safe-area-inset-left, 0px));
  }
}

@media (max-width: 768px) {
  .app-topbar {
    height: calc(60px + env(safe-area-inset-top, 0px));
    min-height: calc(60px + env(safe-area-inset-top, 0px));
    max-height: calc(60px + env(safe-area-inset-top, 0px));
    padding: env(safe-area-inset-top, 0px) max(12px, env(safe-area-inset-right, 0px)) 0 max(12px, env(safe-area-inset-left, 0px));
    gap: 10px;
  }

  .topbar-left,
  .topbar-right {
    gap: 8px;
  }

  .topbar-icon-btn {
    width: 36px;
    height: 36px;
    min-width: 36px;
    min-height: 36px;
  }

  .topbar-heading {
    font-size: 15px;
  }

  .fullscreen-button {
    display: none;
  }

  .user-meta {
    display: none !important;
  }

  .topbar-user {
    height: 40px;
    max-height: 40px;
    padding: 3px 6px 3px 3px;
    gap: 4px;
  }

  .avatar-capsule {
    width: 32px;
    height: 32px;
    font-size: 11px;
  }
}

@media print {
  .app-topbar {
    display: none !important;
  }
}
</style>
