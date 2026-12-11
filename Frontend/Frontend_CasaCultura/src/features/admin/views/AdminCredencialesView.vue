<script setup>
import { computed, onMounted } from 'vue'
import { useAdminData } from '../composables/useAdminData.js'
import SupervisorCredentialsTab from '../../supervisor/components/SupervisorCredentialsTab.vue'
import { isCurrentUserSuperAdmin } from '../../supervisor/composables/useDocumentTemplates.js'

const { data, loadAllData } = useAdminData()
const canManageDesign = computed(() => isCurrentUserSuperAdmin())

onMounted(() => {
  loadAllData()
})
</script>

<template>
  <div class="admin-credentials-view">
    <SupervisorCredentialsTab :alumnos="data.alumnos || []" :can-manage-design="canManageDesign" />
  </div>
</template>
