<script setup>
import { onUnmounted, watch } from 'vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import GlobalConfirmModal from './components/common/GlobalConfirmModal.vue'
import PwaOfflineBanner from './components/common/PwaOfflineBanner.vue'
import ForcePasswordChangeModal from './components/common/ForcePasswordChangeModal.vue'
import { stopSessionActivity, syncSessionActivity } from './services/sessionActivity.js'

const route = useRoute()
const router = useRouter()

watch(() => route.fullPath, () => {
  syncSessionActivity(router)
}, { immediate: true })

onUnmounted(() => {
  stopSessionActivity()
})
</script>

<template>
  <RouterView />
  <ForcePasswordChangeModal />
  <GlobalConfirmModal />
  <PwaOfflineBanner />
</template>
