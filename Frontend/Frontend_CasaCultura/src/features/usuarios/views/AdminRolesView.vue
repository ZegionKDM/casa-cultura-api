<script setup>
import { computed } from 'vue'
import {
  ShieldCheck,
  Download,
  Info
} from 'lucide-vue-next'
import { useAdminData } from '../../admin/composables/useAdminData.js'
import RolTable from '../components/RolTable.vue'

const { data, exportToCsv } = useAdminData()

const rolesList = computed(() => data.roles || [])

function handleExport() {
  const rows = rolesList.value.map(r => ({
    ID: r.id,
    Rol: r.nombre,
    Descripcion: r.descripcion || '',
    Tipo: 'Persistente (Sistema)',
    Estado: 'ACTIVO'
  }))
  exportToCsv('roles', rows)
}
</script>

<template>
  <div class="feature-view">
    <!-- Header Row -->
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <ShieldCheck :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Roles</h1>
          <p>Roles oficiales y persistentes del sistema</p>
        </div>
      </div>
    </div>

    <!-- Informative Alert about Immutability -->
    <div class="info-notice">
      <Info :size="20" class="info-icon" />
      <div>
        <strong>Roles Estructurales Persistentes:</strong>
        Los roles están predefinidos para la arquitectura de la Casa de la Cultura y cada uno cuenta con su layout y portal dedicado. No pueden ser creados, modificados ni eliminados.
      </div>
    </div>

    <!-- Actions Bar (Export Only - Búsqueda eliminada por ser roles fijos) -->
    <div class="module-content-wrapper">
      <div class="filter-actions-bar">
        <div class="roles-count-label">
          <span>Roles del sistema: <strong>{{ rolesList.length }}</strong></span>
        </div>

        <button class="export-button" @click="handleExport">
          <Download :size="16" />
          Exportar Lista
        </button>
      </div>

      <!-- Rol Table Component (Read-Only) -->
      <RolTable :roles="rolesList" />
    </div>
  </div>
</template>

<style scoped>
.info-notice {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  background: #eff6ff;
  border: 1px solid #bfdbfe;
  color: #1e40af;
  border-radius: 10px;
  padding: 14px 18px;
  margin-bottom: 20px;
  font-size: 13.5px;
  line-height: 1.5;
}

.info-icon {
  flex-shrink: 0;
  margin-top: 1px;
  color: #3b82f6;
}

.roles-count-label {
  font-size: 13px;
  color: #64748b;
}

.roles-count-label strong {
  color: #1e293b;
}

.filter-actions-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid #edf0f4;
}

.export-button {
  padding: 8px 14px;
  background: white;
  border: 1px solid #dde1e9;
  border-radius: 8px;
  color: #4d5667;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 6px;
  transition: all 0.2s ease;
}

.export-button:hover {
  background: #f8fafc;
  border-color: #cbd5e1;
}
</style>
