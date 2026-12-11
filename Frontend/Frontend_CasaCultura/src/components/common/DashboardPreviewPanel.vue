<script setup>
import { ArrowRight } from 'lucide-vue-next'

defineProps({
  title: {
    type: String,
    required: true
  },
  subtitle: {
    type: String,
    default: ''
  },
  icon: {
    type: [Object, Function],
    required: true
  },
  actionLabel: {
    type: String,
    default: 'Abrir módulo completo'
  },
  secondaryActionLabel: {
    type: String,
    default: ''
  },
  secondaryActionIcon: {
    type: [Object, Function],
    default: null
  },
  secondaryDisabled: {
    type: Boolean,
    default: false
  },
  highlights: {
    type: Array,
    default: () => []
  }
})

defineEmits(['open-module', 'secondary-action'])
</script>

<template>
  <section class="preview-shell-card" role="tabpanel">
    <div class="preview-shell-header">
      <div class="preview-shell-title-group">
        <div class="preview-shell-icon">
          <component :is="icon" :size="20" :stroke-width="2" />
        </div>
        <div class="preview-shell-headings">
          <h3>{{ title }}</h3>
          <p v-if="subtitle">{{ subtitle }}</p>
        </div>
      </div>

      <div class="preview-shell-actions">
        <button
          v-if="secondaryActionLabel"
          type="button"
          class="preview-secondary-btn"
          :disabled="secondaryDisabled"
          @click="$emit('secondary-action')"
        >
          <component
            :is="secondaryActionIcon"
            v-if="secondaryActionIcon"
            :size="15"
          />
          <span>{{ secondaryActionLabel }}</span>
        </button>

        <button
          type="button"
          class="preview-primary-btn"
          @click="$emit('open-module')"
        >
          <span>{{ actionLabel }}</span>
          <ArrowRight :size="15" />
        </button>
      </div>
    </div>

    <div v-if="highlights.length" class="preview-highlights-strip">
      <div
        v-for="item in highlights"
        :key="item.label"
        class="preview-highlight-pill"
        :class="item.tone || 'neutral'"
      >
        <span class="highlight-label">{{ item.label }}</span>
        <strong class="highlight-value">{{ item.value }}</strong>
      </div>
    </div>

    <div class="preview-shell-body">
      <slot />
    </div>
  </section>
</template>

<style scoped>
.preview-shell-card {
  background: var(--surface-bg, #ffffff);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 14px;
  padding: 18px 20px;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.04);
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.preview-shell-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}

.preview-shell-title-group {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.preview-shell-icon {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  background: var(--module-icon-bg, linear-gradient(135deg, #eef2ff 0%, #e0e7ff 100%));
  border: 1px solid var(--module-icon-border, #c7d2fe);
  color: var(--module-icon-color, #4051a3);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.preview-shell-headings h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
  line-height: 1.25;
}

.preview-shell-headings p {
  margin: 3px 0 0;
  font-size: 12.5px;
  color: var(--text-secondary, #64748b);
  line-height: 1.35;
}

.preview-shell-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.preview-primary-btn {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 9px 15px;
  border-radius: 9px;
  border: none;
  background: var(--accent-gradient, linear-gradient(135deg, #4051a3 0%, #5b6cd9 100%));
  color: #ffffff;
  font-family: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: var(--accent-shadow, 0 4px 12px rgba(64, 81, 163, 0.22));
  transition: transform 0.16s ease, filter 0.16s ease;
}

.preview-primary-btn:hover {
  transform: translateY(-1px);
  filter: brightness(1.04);
}

.preview-secondary-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 13px;
  border-radius: 9px;
  border: 1px solid var(--accent-soft-border, #c7d2fe);
  background: var(--accent-soft-bg, #eef2ff);
  color: var(--accent-soft-text, #4051a3);
  font-family: inherit;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 0.16s ease, border-color 0.16s ease, opacity 0.16s ease;
}

.preview-secondary-btn:hover:not(:disabled) {
  border-color: var(--accent-primary, #4051a3);
}

.preview-secondary-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.preview-highlights-strip {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 10px;
}

.preview-highlight-pill {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 10px 13px;
  border-radius: 10px;
  background: var(--surface-subtle, #f8fafc);
  border: 1px solid var(--border-color, #e2e8f0);
}

.preview-highlight-pill.accent {
  background: var(--accent-soft-bg, #eef2ff);
  border-color: var(--accent-soft-border, #c7d2fe);
}

.preview-highlight-pill.success {
  border-left: 3px solid #16a34a;
}

.preview-highlight-pill.warning {
  border-left: 3px solid #d97706;
}

.preview-highlight-pill.danger {
  border-left: 3px solid #dc2626;
}

.highlight-label {
  font-size: 11.5px;
  font-weight: 600;
  color: var(--text-secondary, #64748b);
}

.highlight-value {
  font-size: 16px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.preview-highlight-pill.accent .highlight-value {
  color: var(--accent-soft-text, #4051a3);
}

.preview-shell-body {
  min-width: 0;
}

@media (max-width: 640px) {
  .preview-shell-card {
    padding: 14px;
  }

  .preview-shell-actions {
    width: 100%;
  }

  .preview-primary-btn,
  .preview-secondary-btn {
    flex: 1;
    justify-content: center;
  }
}
</style>
