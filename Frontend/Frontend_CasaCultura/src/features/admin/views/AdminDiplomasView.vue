<script setup>
import { computed, onMounted } from 'vue'
import { useAdminData } from '../composables/useAdminData.js'
import SupervisorDiplomasTab from '../../supervisor/components/SupervisorDiplomasTab.vue'
import { isCurrentUserSuperAdmin } from '../../supervisor/composables/useDocumentTemplates.js'

const { data, loadAllData } = useAdminData()
const canManageDesign = computed(() => isCurrentUserSuperAdmin())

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
      :can-manage-design="canManageDesign"
    />
  </div>
</template>
