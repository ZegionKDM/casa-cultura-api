<script setup>
import { ref, onMounted, onBeforeUnmount, watch, nextTick } from 'vue'
import { ChevronLeft, ChevronRight } from 'lucide-vue-next'

const props = defineProps({
  tabs: {
    type: Array,
    required: true
  },
  modelValue: {
    type: String,
    required: true
  },
  ariaLabel: {
    type: String,
    default: 'Acceso rápido a módulos'
  }
})

const emit = defineEmits(['update:modelValue'])

const trackRef = ref(null)
const canScrollLeft = ref(false)
const canScrollRight = ref(false)
let resizeObserver = null

function updateScrollState() {
  const el = trackRef.value
  if (!el) {
    canScrollLeft.value = false
    canScrollRight.value = false
    return
  }
  const maxScroll = el.scrollWidth - el.clientWidth
  canScrollLeft.value = el.scrollLeft > 4
  canScrollRight.value = maxScroll > 4 && el.scrollLeft < maxScroll - 4
}

function scrollTrack(direction) {
  const el = trackRef.value
  if (!el) return
  const step = Math.max(220, Math.round(el.clientWidth * 0.55))
  if (typeof el.scrollBy === 'function') {
    el.scrollBy({ left: direction * step, behavior: 'smooth' })
  } else {
    el.scrollLeft += direction * step
  }
  setTimeout(updateScrollState, 220)
}

function selectTab(tabId) {
  if (tabId !== props.modelValue) {
    emit('update:modelValue', tabId)
  }
}

function handleKeydown(event, index) {
  if (!props.tabs.length) return
  let nextIndex = null
  if (event.key === 'ArrowRight') {
    nextIndex = (index + 1) % props.tabs.length
  } else if (event.key === 'ArrowLeft') {
    nextIndex = (index - 1 + props.tabs.length) % props.tabs.length
  } else if (event.key === 'Home') {
    nextIndex = 0
  } else if (event.key === 'End') {
    nextIndex = props.tabs.length - 1
  }

  if (nextIndex !== null) {
    event.preventDefault()
    const targetTab = props.tabs[nextIndex]
    if (targetTab) {
      selectTab(targetTab.id)
      nextTick(() => {
        const btn = trackRef.value?.querySelector(`[data-tab-id="${targetTab.id}"]`)
        btn?.focus()
        btn?.scrollIntoView?.({ behavior: 'smooth', inline: 'nearest', block: 'nearest' })
      })
    }
  }
}

watch(
  () => props.modelValue,
  () => {
    nextTick(() => {
      const activeBtn = trackRef.value?.querySelector('.dashboard-tab-item.active')
      activeBtn?.scrollIntoView?.({ behavior: 'smooth', inline: 'nearest', block: 'nearest' })
      updateScrollState()
    })
  }
)

watch(
  () => props.tabs.length,
  () => {
    nextTick(updateScrollState)
  }
)

onMounted(() => {
  updateScrollState()
  if (typeof window !== 'undefined') {
    window.addEventListener('resize', updateScrollState)
    if (typeof ResizeObserver !== 'undefined' && trackRef.value) {
      resizeObserver = new ResizeObserver(updateScrollState)
      resizeObserver.observe(trackRef.value)
    }
  }
})

onBeforeUnmount(() => {
  if (typeof window !== 'undefined') {
    window.removeEventListener('resize', updateScrollState)
  }
  resizeObserver?.disconnect()
})
</script>

<template>
  <div class="dashboard-tabs-shell">
    <button
      v-show="canScrollLeft"
      type="button"
      class="tabs-scroll-btn left"
      aria-label="Desplazar pestañas a la izquierda"
      @click="scrollTrack(-1)"
    >
      <ChevronLeft :size="16" />
    </button>

    <div
      ref="trackRef"
      class="dashboard-tabs-track"
      role="tablist"
      :aria-label="ariaLabel"
      @scroll="updateScrollState"
    >
      <button
        v-for="(tab, index) in tabs"
        :key="tab.id"
        type="button"
        role="tab"
        :data-tab-id="tab.id"
        :aria-selected="modelValue === tab.id"
        :tabindex="modelValue === tab.id ? 0 : -1"
        class="dashboard-tab-item"
        :class="{ active: modelValue === tab.id }"
        @click="selectTab(tab.id)"
        @keydown="handleKeydown($event, index)"
      >
        <component
          :is="tab.icon"
          v-if="tab.icon"
          :size="16"
          class="dashboard-tab-icon"
        />
        <span class="dashboard-tab-label">{{ tab.label }}</span>
        <span
          v-if="tab.badge !== undefined && tab.badge !== null"
          class="dashboard-tab-badge"
          :class="tab.badgeTone || 'neutral'"
        >
          {{ tab.badge }}
        </span>
      </button>
    </div>

    <button
      v-show="canScrollRight"
      type="button"
      class="tabs-scroll-btn right"
      aria-label="Desplazar pestañas a la derecha"
      @click="scrollTrack(1)"
    >
      <ChevronRight :size="16" />
    </button>
  </div>
</template>

<style scoped>
.dashboard-tabs-shell {
  position: relative;
  display: flex;
  align-items: stretch;
  margin-bottom: 18px;
  border-bottom: 2px solid var(--border-color, #e2e8f0);
  background: transparent;
  min-width: 0;
  max-width: 100%;
}

.dashboard-tabs-track {
  display: flex;
  align-items: stretch;
  gap: 6px;
  overflow-x: auto;
  overflow-y: hidden;
  white-space: nowrap;
  scroll-behavior: smooth;
  -webkit-overflow-scrolling: touch;
  scrollbar-width: none;
  -ms-overflow-style: none;
  flex: 1;
  min-width: 0;
  margin-bottom: -2px;
  padding-bottom: 0;
}

.dashboard-tabs-track::-webkit-scrollbar {
  display: none;
}

.dashboard-tab-item {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 11px 15px;
  background: transparent;
  border: none;
  border-bottom: 3px solid transparent;
  border-radius: 8px 8px 0 0;
  color: var(--text-secondary, #64748b);
  font-family: inherit;
  font-size: 13.5px;
  font-weight: 600;
  line-height: 1.25;
  cursor: pointer;
  white-space: nowrap;
  flex-shrink: 0;
  transition: color 0.18s ease, background-color 0.18s ease, border-color 0.18s ease;
}

.dashboard-tab-item:hover {
  color: var(--text-primary, #0f172a);
  background: var(--surface-subtle, #f8fafc);
}

.dashboard-tab-item:focus-visible {
  outline: 2px solid var(--accent-primary, #4051a3);
  outline-offset: -2px;
}

.dashboard-tab-item.active {
  color: var(--accent-soft-text, #4051a3);
  border-bottom-color: var(--accent-primary, #4051a3);
  background: var(--accent-soft-bg, #eef2ff);
}

.dashboard-tab-icon {
  flex-shrink: 0;
}

.dashboard-tab-label {
  display: inline-block;
}

.dashboard-tab-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 7px;
  border-radius: 12px;
  font-size: 11px;
  font-weight: 700;
  line-height: 1;
}

.dashboard-tab-badge.neutral {
  background: var(--surface-subtle, #f1f5f9);
  color: var(--text-secondary, #475569);
  border: 1px solid var(--border-color, #e2e8f0);
}

.dashboard-tab-item.active .dashboard-tab-badge.neutral {
  background: var(--surface-bg, #ffffff);
  color: var(--accent-soft-text, #4051a3);
  border-color: var(--accent-soft-border, #c7d2fe);
}

.dashboard-tab-badge.accent {
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #4051a3);
  border: 1px solid var(--accent-soft-border, #c7d2fe);
}

.dashboard-tab-badge.danger {
  background: #fee2e2;
  color: #b91c1c;
}

.dashboard-tab-badge.success {
  background: #dcfce7;
  color: #15803d;
}

.dashboard-tab-badge.warning {
  background: #fef08a;
  color: #854d0e;
}

.tabs-scroll-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  align-self: center;
  border-radius: 8px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface-bg, #ffffff);
  color: var(--text-secondary, #475569);
  cursor: pointer;
  flex-shrink: 0;
  z-index: 2;
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.08);
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.tabs-scroll-btn.left {
  margin-right: 6px;
}

.tabs-scroll-btn.right {
  margin-left: 6px;
}

.tabs-scroll-btn:hover {
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #4051a3);
  border-color: var(--accent-soft-border, #c7d2fe);
}

:global([data-theme="dark"]) .dashboard-tab-badge.danger {
  background: rgba(153, 27, 27, 0.4);
  color: #fca5a5;
}

:global([data-theme="dark"]) .dashboard-tab-badge.success {
  background: rgba(20, 83, 45, 0.45);
  color: #86efac;
}

:global([data-theme="dark"]) .dashboard-tab-badge.warning {
  background: rgba(133, 77, 14, 0.45);
  color: #fde047;
}

@media (max-width: 640px) {
  .dashboard-tab-item {
    padding: 10px 12px;
    font-size: 13px;
    gap: 6px;
  }
}
</style>
