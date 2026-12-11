<script setup>
import { onMounted, onUnmounted, watch } from 'vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import GlobalConfirmModal from './components/common/GlobalConfirmModal.vue'
import PwaOfflineBanner from './components/common/PwaOfflineBanner.vue'
import ForcePasswordChangeModal from './components/common/ForcePasswordChangeModal.vue'
import AppVersionUpdateBanner from './components/common/AppVersionUpdateBanner.vue'
import { stopSessionActivity, syncSessionActivity } from './services/sessionActivity.js'
import { stopRealtimeSync, syncRealtimeConnection } from './services/realtimeSyncService.js'
import { useAppVersionUpdater } from './composables/useAppVersionUpdater.js'

const route = useRoute()
const router = useRouter()
const appVersionUpdater = useAppVersionUpdater()

watch(() => route.fullPath, () => {
  syncSessionActivity(router)
  syncRealtimeConnection()
}, { immediate: true })

onMounted(() => {
  appVersionUpdater.start()
  appVersionUpdater.checkForUpdate()
})

onUnmounted(() => {
  stopSessionActivity()
  stopRealtimeSync()
  appVersionUpdater.stop()
})
</script>

<template>
  <RouterView />
  <ForcePasswordChangeModal />
  <GlobalConfirmModal />
  <PwaOfflineBanner />
  <AppVersionUpdateBanner />
</template>
