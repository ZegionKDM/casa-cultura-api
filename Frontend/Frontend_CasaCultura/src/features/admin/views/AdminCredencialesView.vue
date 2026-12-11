<script setup>
import { onMounted } from 'vue'
import { useAdminData } from '../composables/useAdminData.js'
import SupervisorCredentialsTab from '../../supervisor/components/SupervisorCredentialsTab.vue'

const { data, loadAllData } = useAdminData()

onMounted(() => {
  loadAllData()
})
</script>

<template>
  <div class="admin-credentials-view">
    <SupervisorCredentialsTab :alumnos="data.alumnos || []" :can-manage-design="true" />
  </div>
</template>
