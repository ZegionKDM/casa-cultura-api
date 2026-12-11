<script setup>
import { onMounted } from 'vue'
import { useAdminData } from '../composables/useAdminData.js'
import SupervisorDiplomasTab from '../../supervisor/components/SupervisorDiplomasTab.vue'

const { data, loadAllData } = useAdminData()

onMounted(() => {
  loadAllData()
})
</script>

<template>
  <div class="admin-diplomas-view">
    <SupervisorDiplomasTab
      :alumnos="data.alumnos || []"
      :cursos="data.cursos || []"
      :inscripciones="data.inscripciones || []"
      :grupos="data.grupos || []"
      :can-manage-design="true"
    />
  </div>
</template>
