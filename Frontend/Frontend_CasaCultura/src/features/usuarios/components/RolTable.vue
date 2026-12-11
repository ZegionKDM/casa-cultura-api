<script setup>
import { ShieldCheck, Lock } from 'lucide-vue-next'

const props = defineProps({
  roles: {
    type: Array,
    required: true
  }
})

function getPortalName(roleName) {
  switch (roleName) {
    case 'SUPER_ADMIN':
      return 'Panel de Administración (/admin)'
    case 'SUPERVISOR':
      return 'Portal de Supervisión (/supervisor)'
    case 'DOCENTE':
      return 'Portal del Docente (/docente)'
    case 'ALUMNO':
      return 'Portal del Alumno (/alumno)'
    default:
      return 'Acceso al Sistema'
  }
}
</script>

<template>
  <div class="table-container">
    <table class="modern-table">
      <thead>
        <tr>
          <th>Rol</th>
          <th>Descripción</th>
          <th>Portal Asignado</th>
          <th>Tipo</th>
          <th style="text-align: right; padding-right: 20px;">Estado</th>
        </tr>
      </thead>

      <tbody>
        <tr
          v-for="item in roles"
          :key="item.id"
        >
          <td>
            <div class="user-cell">
              <div class="avatar">
                <ShieldCheck :size="18" class="role-icon" />
              </div>
              <div>
                <strong>{{ item.nombre }}</strong>
                <span class="cell-sub">ID: #{{ item.id }}</span>
              </div>
            </div>
          </td>

          <td>{{ item.descripcion || 'Sin descripción detallada' }}</td>

          <td>
            <span class="portal-tag">
              {{ getPortalName(item.nombre) }}
            </span>
          </td>

          <td>
            <span class="persistent-badge" title="Este rol es fundamental para la estructura del sistema y no puede eliminarse ni modificarse">
              <Lock :size="12" />
              Persistente
            </span>
          </td>

          <td style="text-align: right; padding-right: 20px;">
            <span class="status">
              ACTIVO
            </span>
          </td>
        </tr>

        <tr v-if="roles.length === 0">
          <td colspan="5" class="empty-table-cell">
            No se encontraron roles registrados.
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.role-icon {
  color: #3b82f6;
}

.portal-tag {
  display: inline-block;
  padding: 4px 10px;
  background: #f1f5f9;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  font-size: 12.5px;
  font-weight: 500;
  color: #334155;
}

.persistent-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 9px;
  background: rgba(14, 165, 233, 0.1);
  border: 1px solid rgba(14, 165, 233, 0.3);
  color: #0284c7;
  border-radius: 14px;
  font-size: 11.5px;
  font-weight: 600;
}
</style>
