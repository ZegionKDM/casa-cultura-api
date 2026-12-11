<script setup>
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
    default: null
  }
})
</script>

<template>
  <div class="page-title module-header">
    <div class="title-with-icon">
      <div v-if="icon" class="title-icon" aria-hidden="true">
        <component :is="icon" :size="24" :stroke-width="2" />
      </div>
      <div class="module-header-text">
        <div class="module-header-title-row">
          <h1>{{ title }}</h1>
          <slot name="badge" />
        </div>
        <p v-if="subtitle">{{ subtitle }}</p>
      </div>
    </div>

    <div v-if="$slots.actions" class="module-header-actions">
      <slot name="actions" />
    </div>
  </div>
</template>
