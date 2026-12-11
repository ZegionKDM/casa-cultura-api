<script setup>
import { LogOut, X } from 'lucide-vue-next'

defineProps({
  roleLabel: {
    type: String,
    required: true
  },
  sections: {
    type: Array,
    required: true
  },
  activeId: {
    type: String,
    default: ''
  },
  collapsed: {
    type: Boolean,
    default: false
  },
  mobileOpen: {
    type: Boolean,
    default: false
  },
  ariaLabel: {
    type: String,
    default: 'Navegación principal'
  },
  logoutLabel: {
    type: String,
    default: 'Cerrar sesión'
  }
})

const emit = defineEmits(['select', 'close-mobile', 'logout'])
</script>

<template>
  <div class="sidebar-wrapper app-sidebar-wrapper" :class="{ 'is-collapsed': collapsed }">
    <!-- Backdrop for mobile/tablet drawer -->
    <div
      v-if="mobileOpen"
      class="sidebar-backdrop"
      @click="emit('close-mobile')"
    ></div>

    <aside
      class="sidebar app-sidebar"
      :class="{
        'is-collapsed': collapsed,
        'is-open': mobileOpen,
        'is-mobile-open': mobileOpen
      }"
    >
      <div class="sidebar-inner">
        <!-- Institutional Logo & Branding Header -->
        <div class="sidebar-brand">
          <button
            class="mobile-close-btn"
            type="button"
            aria-label="Cerrar menú lateral"
            @click="emit('close-mobile')"
          >
            <X :size="18" />
          </button>

          <div class="logo-card">
            <img
              src="../../assets/logo-casa-cultura.png"
              alt="Casa de la Cultura de Tlaxiaco"
              class="brand-logo-img"
            />
          </div>

          <div class="brand-text">
            <h1 class="brand-title">Casa de la Cultura</h1>
            <span class="brand-subtitle">Heroica Ciudad de Tlaxiaco</span>
            <div class="sidebar-role-pill role-pill">
              <span>{{ roleLabel }}</span>
            </div>
          </div>
        </div>

        <!-- Categorized Navigation Menu -->
        <nav class="menu sidebar-menu-wrapper" :aria-label="ariaLabel">
          <div
            v-for="section in sections"
            :key="section.title"
            class="menu-section"
          >
            <p class="menu-title">
              {{ section.title }}
            </p>

            <div class="sidebar-nav">
              <template
                v-for="item in section.items"
                :key="item.route || item.id || item.name || item.label"
              >
                <RouterLink
                  v-if="item.route"
                  :to="item.route"
                  class="sidebar-nav-item menu-item"
                  exact-active-class="active"
                  @click="emit('select', item)"
                >
                  <component
                    :is="item.icon"
                    v-if="item.icon && typeof item.icon !== 'string'"
                    :size="18"
                    class="nav-icon menu-item-icon"
                  />
                  <span
                    v-else-if="item.icon"
                    class="nav-icon nav-icon-text"
                  >{{ item.icon }}</span>
                  <span class="nav-label">{{ item.label || item.name }}</span>
                </RouterLink>

                <button
                  v-else
                  type="button"
                  class="sidebar-nav-item nav-btn"
                  :class="{ active: activeId === item.id }"
                  @click="emit('select', item)"
                >
                  <component
                    :is="item.icon"
                    v-if="item.icon && typeof item.icon !== 'string'"
                    :size="18"
                    class="nav-icon"
                  />
                  <span
                    v-else-if="item.icon"
                    class="nav-icon nav-icon-text"
                  >{{ item.icon }}</span>
                  <span class="nav-label">{{ item.label || item.name }}</span>
                </button>
              </template>
            </div>
          </div>
        </nav>

        <!-- Fixed Sidebar Footer / Logout -->
        <div class="sidebar-footer">
          <button
            class="sidebar-logout sidebar-logout-btn"
            type="button"
            title="Cerrar sesión segura"
            @click="emit('logout')"
          >
            <LogOut class="nav-icon" :size="17" />
            <span>{{ logoutLabel }}</span>
          </button>
        </div>
      </div>
    </aside>
  </div>
</template>

<style scoped>
/* ==========================================================
   UNIVERSAL SIDEBAR (Strictly Uniform Proportions & Tokens)
   ========================================================== */
.sidebar-wrapper {
  width: var(--sidebar-width, 260px);
  min-width: var(--sidebar-width, 260px);
  max-width: var(--sidebar-width, 260px);
  height: 100vh;
  max-height: 100vh;
  position: sticky;
  top: 0;
  flex-shrink: 0;
  z-index: 40;
  transition: width 0.26s cubic-bezier(0.4, 0, 0.2, 1),
              min-width 0.26s cubic-bezier(0.4, 0, 0.2, 1),
              max-width 0.26s cubic-bezier(0.4, 0, 0.2, 1);
}

.sidebar-backdrop {
  position: fixed;
  inset: 0;
  background-color: rgba(15, 23, 42, 0.55);
  z-index: 998;
  overscroll-behavior: contain;
}

@media (min-width: 1025px) {
  .sidebar-backdrop {
    display: none !important;
    pointer-events: none !important;
  }
}

.sidebar {
  width: var(--sidebar-width, 260px);
  min-width: var(--sidebar-width, 260px);
  max-width: var(--sidebar-width, 260px);
  height: 100vh;
  max-height: 100vh;
  display: flex;
  flex-direction: column;
  padding: 20px 14px 16px;
  background: var(--sidebar-bg, #172033);
  color: var(--sidebar-brand-title, #ffffff);
  border-right: 1px solid var(--sidebar-border, rgba(255, 255, 255, 0.08));
  box-shadow: var(--sidebar-shadow, 3px 0 12px rgba(15, 23, 42, 0.16));
  flex-shrink: 0;
  overflow: hidden;
  box-sizing: border-box;
  z-index: 40;
  transition: width 0.26s cubic-bezier(0.4, 0, 0.2, 1),
              min-width 0.26s cubic-bezier(0.4, 0, 0.2, 1),
              padding 0.26s cubic-bezier(0.4, 0, 0.2, 1),
              opacity 0.2s ease,
              left 0.26s cubic-bezier(0.4, 0, 0.2, 1);
}

.sidebar-inner {
  width: 100%;
  display: flex;
  flex-direction: column;
  min-height: 0;
  height: 100%;
  flex: 1;
  overflow: hidden;
}

/* Desktop Collapsed State */
.sidebar-wrapper.is-collapsed,
.sidebar.is-collapsed {
  width: 0 !important;
  min-width: 0 !important;
  max-width: 0 !important;
  padding: 0 !important;
  margin: 0 !important;
  border-right: none !important;
  opacity: 0 !important;
  visibility: hidden !important;
  pointer-events: none !important;
  overflow: hidden !important;
}

/* Institutional Logo Header */
.sidebar-brand {
  position: relative;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 11px;
  padding: 8px 8px 18px;
  border-bottom: 1px solid var(--sidebar-divider, rgba(255, 255, 255, 0.09));
  margin-bottom: 14px;
  text-align: center;
}

.mobile-close-btn {
  display: none;
  position: absolute;
  top: 2px;
  right: 2px;
  width: 32px;
  height: 32px;
  border-radius: 8px;
  border: 1px solid var(--sidebar-divider, rgba(255, 255, 255, 0.12));
  background: var(--sidebar-close-bg, rgba(255, 255, 255, 0.1));
  color: var(--sidebar-close-text, #e2e8f0);
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: background-color 0.2s ease, color 0.2s ease;
}

.mobile-close-btn:hover {
  background: var(--sidebar-item-hover-bg, rgba(255, 255, 255, 0.18));
  color: var(--sidebar-item-hover-text, #ffffff);
}

.logo-card {
  width: 100%;
  max-width: 224px;
  min-height: 68px;
  background: var(--sidebar-logo-bg, #ffffff);
  border-radius: 12px;
  padding: 10px 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: var(--sidebar-logo-shadow, 0 4px 14px rgba(0, 0, 0, 0.24));
  border: 1px solid var(--sidebar-logo-border, rgba(255, 255, 255, 0.2));
  box-sizing: border-box;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.logo-card:hover {
  transform: translateY(-1px);
}

.brand-logo-img {
  width: 100%;
  height: auto;
  max-height: 52px;
  object-fit: contain;
  object-position: center;
  display: block;
}

.brand-text {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  width: 100%;
}

.brand-title {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  line-height: 1.25;
  color: var(--sidebar-brand-title, #ffffff);
  letter-spacing: -0.01em;
}

.brand-subtitle {
  font-size: 11px;
  font-weight: 500;
  line-height: 1.25;
  color: var(--sidebar-brand-subtitle, #94a3b8);
  letter-spacing: 0.02em;
}

.sidebar-role-pill {
  margin-top: 6px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: fit-content;
  max-width: 100%;
  padding: 4px 12px;
  background: var(--sidebar-role-bg, rgba(99, 102, 241, 0.18));
  border: 1px solid var(--sidebar-role-border, rgba(129, 140, 248, 0.38));
  color: var(--sidebar-role-text, #c7d2fe);
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  line-height: 1.25;
  text-transform: none;
  letter-spacing: 0.01em;
  text-align: center;
}

/* Scrollable Categorized Navigation */
.menu {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  padding-right: 2px;
}

.menu::-webkit-scrollbar {
  width: 4px;
}

.menu::-webkit-scrollbar-thumb {
  background: var(--sidebar-scrollbar-thumb, rgba(255, 255, 255, 0.18));
  border-radius: 4px;
}

.menu-section {
  margin-bottom: 18px;
}

.menu-section:last-child {
  margin-bottom: 6px;
}

.menu-title {
  font-size: 10.5px;
  letter-spacing: 0.9px;
  line-height: 1.3;
  color: var(--sidebar-section-title, #7b88a0);
  margin: 0 0 6px 10px;
  font-weight: 700;
  text-transform: uppercase;
}

.sidebar-nav {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.sidebar-nav-item {
  display: flex;
  align-items: center;
  gap: 11px;
  width: 100%;
  min-height: 40px;
  padding: 9px 12px;
  border-radius: 9px;
  border: none;
  background: transparent;
  color: var(--sidebar-item-text, #cbd5e1);
  text-decoration: none;
  font-family: inherit;
  font-size: 13px;
  font-weight: 500;
  line-height: 1.3;
  text-align: left;
  cursor: pointer;
  box-sizing: border-box;
  transition: background-color 0.18s ease, color 0.18s ease, box-shadow 0.18s ease;
}

.sidebar-nav-item:hover {
  background: var(--sidebar-item-hover-bg, rgba(255, 255, 255, 0.08));
  color: var(--sidebar-item-hover-text, #ffffff);
}

.sidebar-nav-item.active {
  background: var(--sidebar-item-active-bg, #4051a3);
  color: var(--sidebar-item-active-text, #ffffff);
  font-weight: 600;
  box-shadow: var(--sidebar-item-active-shadow, 0 3px 10px rgba(64, 81, 163, 0.4));
}

.nav-icon {
  flex-shrink: 0;
}

.nav-icon-text {
  font-size: 16px;
  width: 18px;
  text-align: center;
}

.nav-label {
  flex: 1;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* Fixed Footer / Logout Button */
.sidebar-footer {
  flex-shrink: 0;
  padding-top: 12px;
  border-top: 1px solid var(--sidebar-divider, rgba(255, 255, 255, 0.09));
  margin-top: 8px;
}

.sidebar-logout-btn {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  min-height: 40px;
  padding: 9px 12px;
  border-radius: 9px;
  border: 1px solid var(--sidebar-logout-border, rgba(239, 68, 68, 0.28));
  background: var(--sidebar-logout-bg, rgba(239, 68, 68, 0.1));
  color: var(--sidebar-logout-text, #fca5a5);
  font-family: inherit;
  font-size: 12.5px;
  font-weight: 600;
  line-height: 1.25;
  cursor: pointer;
  box-sizing: border-box;
  transition: background-color 0.2s ease, color 0.2s ease, border-color 0.2s ease;
}

.sidebar-logout-btn:hover {
  background: var(--sidebar-logout-hover-bg, #dc2626);
  color: var(--sidebar-logout-hover-text, #ffffff);
  border-color: var(--sidebar-logout-hover-border, #dc2626);
}

/* ==========================================================
   MOBILE & TABLET DRAWER (<= 1024px)
   ========================================================== */
@media (max-width: 1024px) {
  .sidebar-wrapper {
    position: static;
    width: 0 !important;
    min-width: 0 !important;
    max-width: 0 !important;
    height: auto;
    max-height: none;
  }

  .sidebar {
    position: fixed;
    top: 0;
    bottom: 0;
    left: calc(-1 * var(--sidebar-width, 260px) - 16px);
    width: var(--sidebar-width, 260px) !important;
    min-width: var(--sidebar-width, 260px) !important;
    max-width: var(--sidebar-width, 260px) !important;
    height: 100vh;
    height: 100dvh;
    max-height: 100vh;
    max-height: 100dvh;
    z-index: 999;
    opacity: 1 !important;
    visibility: visible !important;
    pointer-events: auto !important;
    padding: calc(20px + env(safe-area-inset-top, 0px)) 14px calc(16px + env(safe-area-inset-bottom, 0px)) max(14px, env(safe-area-inset-left, 0px)) !important;
    box-shadow: 6px 0 24px rgba(0, 0, 0, 0.35);
    transition: left 0.26s cubic-bezier(0.4, 0, 0.2, 1);
  }

  .sidebar.is-open,
  .sidebar.is-mobile-open {
    left: 0;
  }

  .mobile-close-btn {
    display: inline-flex;
  }
}

@media print {
  .sidebar-wrapper,
  .sidebar,
  .sidebar-backdrop {
    display: none !important;
  }
}
</style>
