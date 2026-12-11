<script setup>
import { ref } from 'vue'
import { resolveMediaUrl } from '../../../utils/mediaUrl.js'
import {
  MoreVertical,
  UserPlus,
  KeyRound,
  Pencil,
  Trash2,
  UserMinus,
  UserCheck
} from 'lucide-vue-next'

const props = defineProps({
  docentes: {
    type: Array,
    required: true
  },
  usuarios: {
    type: Array,
    default: () => []
  }
})

const emit = defineEmits(['edit', 'deactivate', 'activate', 'assign', 'create-user', 'delete'])

const activeActionMenu = ref(null)
const brokenPhotoIds = ref(new Set())

function getTeacherPhotoSrc(item) {
  if (!item || brokenPhotoIds.value.has(item.id)) return ''
  return resolveMediaUrl(item.fotoUrl)
}

function markPhotoBroken(id) {
  const next = new Set(brokenPhotoIds.value)
  next.add(id)
  brokenPhotoIds.value = next
}

function toggleActionMenu(id) {
  activeActionMenu.value = activeActionMenu.value === id ? null : id
}

function hasUserAccount(item) {
  if (!props.usuarios || props.usuarios.length === 0) return true
  return props.usuarios.some(u => u.estado !== 'INACTIVO' && (u.personaId || u.persona?.id) === item.personaId)
}
</script>

<template>
  <div class="table-container">
    <table class="modern-table">
      <thead>
        <tr>
          <th>Docente</th>
          <th>Identificación</th>
          <th>Especialidad</th>
          <th>Contacto</th>
          <th>Estado</th>
          <th style="text-align: right; padding-right: 20px;">Acciones</th>
        </tr>
      </thead>

      <tbody>
        <tr
          v-for="item in docentes"
          :key="item.id"
        >
          <td>
            <div class="user-cell">
              <div class="avatar">
                <img
                  v-if="getTeacherPhotoSrc(item)"
                  :src="getTeacherPhotoSrc(item)"
                  alt="Foto del docente"
                  class="avatar-img-table"
                  @error="markPhotoBroken(item.id)"
                />
                <span v-else>{{ item.nombre ? item.nombre.charAt(0).toUpperCase() : 'D' }}</span>
              </div>
              <div>
                <strong>{{ item.nombre }} {{ item.apellidoPaterno }} {{ item.apellidoMaterno || '' }}</strong>
                <span class="cell-sub">{{ item.codigo || ('DOC-' + String(item.id).padStart(3, '0')) }} • {{ item.especialidad || 'General' }}</span>
              </div>
            </div>
          </td>

          <td>
            <div style="display: flex; align-items: center; gap: 6px;">
              <span class="doc-badge">
                {{ item.codigo || ('DOC-' + String(item.id).padStart(3, '0')) }}
              </span>
              <span
                v-if="!hasUserAccount(item)"
                class="status inactive"
                style="font-size: 11px; padding: 2px 6px;"
                title="Este docente no tiene cuenta de usuario creada"
              >
                Sin usuario
              </span>
            </div>
          </td>

          <td>{{ item.especialidad || 'Instructor' }}</td>

          <td>{{ item.correo || item.telefono || 'Sin contacto directo' }}</td>

          <td>
            <span
              class="status"
              :class="{
                inactive: ['INACTIVO', 'BAJA'].includes(item.estado)
              }"
            >
              {{ item.estado || 'ACTIVO' }}
            </span>
          </td>

          <td style="text-align: right; position: relative;">
            <button
              class="action-button"
              aria-label="Acciones"
              @click="toggleActionMenu(item.id)"
            >
              <MoreVertical :size="19" />
            </button>

            <!-- Kebab Popover Menu -->
            <div
              v-if="activeActionMenu === item.id"
              class="row-menu"
            >
              <button @click="emit('create-user', item); activeActionMenu = null">
                <KeyRound :size="15" />
                <span :style="!hasUserAccount(item) ? 'font-weight: 700; color: #4f46e5;' : ''">
                  {{ !hasUserAccount(item) ? 'Crear Acceso Usuario (Pendiente)' : 'Crear Acceso Usuario' }}
                </span>
              </button>

              <button @click="emit('assign', item); activeActionMenu = null">
                <UserPlus :size="15" /> Asignar a Grupo
              </button>

              <button @click="emit('edit', item); activeActionMenu = null">
                <Pencil :size="15" /> Editar
              </button>

              <button
                v-if="item.estado !== 'INACTIVO' && item.estado !== 'BAJA'"
                class="deactivate-opt"
                @click="emit('deactivate', item.id); activeActionMenu = null"
              >
                <UserMinus :size="15" /> Dar de baja
              </button>
              <button
                v-else
                class="activate-opt"
                @click="emit('activate', item.id); activeActionMenu = null"
              >
                <UserCheck :size="15" /> Activar
              </button>

              <div class="menu-divider"></div>

              <button
                class="delete-opt"
                @click="emit('delete', item); activeActionMenu = null"
              >
                <Trash2 :size="15" /> Eliminar docente
              </button>
            </div>
          </td>
        </tr>

        <tr v-if="docentes.length === 0">
          <td colspan="6" class="empty-table-cell">
            No se encontraron docentes registrados que coincidan con la búsqueda.
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.table-container {
  overflow-x: auto;
}

.modern-table {
  width: 100%;
  border-collapse: collapse;
  text-align: left;
}

.modern-table th {
  padding: 14px 20px;
  background: #fbfbfc;
  color: #6a7282;
  font-size: 12px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.5px;
  border-bottom: 1px solid #edf0f4;
}

.modern-table td {
  padding: 14px 20px;
  border-bottom: 1px solid #edf0f4;
  color: #31394a;
  font-size: 13px;
}

.user-cell {
  display: flex;
  align-items: center;
  gap: 12px;
}

.avatar {
  width: 38px;
  height: 38px;
  border-radius: 50%;
  background: #eef2ff;
  color: #4051a3;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 14px;
  overflow: hidden;
}

.avatar-img-table {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.cell-sub {
  display: block;
  font-size: 11px;
  color: #858c9a;
}

.doc-badge {
  display: inline-flex;
  align-items: center;
  padding: 3px 8px;
  background: #f1f5f9;
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  font-family: monospace;
  font-size: 12px;
  font-weight: 700;
  color: #334155;
  letter-spacing: 0.5px;
}

.status {
  display: inline-block;
  padding: 3px 8px;
  border-radius: 6px;
  font-size: 11px;
  font-weight: 700;
  background: #dcfce7;
  color: #15803d;
}

.status.inactive {
  background: #fee2e2;
  color: #b91c1c;
}

.action-button {
  border: none;
  background: transparent;
  color: #858c9a;
  cursor: pointer;
  padding: 6px;
  border-radius: 6px;
}

.action-button:hover {
  background: #f1f4f8;
  color: #202838;
}

.row-menu {
  position: absolute;
  right: 20px;
  top: 40px;
  background: white;
  border: 1px solid #e1e5ec;
  border-radius: 8px;
  box-shadow: 0 10px 25px rgba(0, 0, 0, 0.1);
  display: flex;
  flex-direction: column;
  z-index: 50;
  min-width: 170px;
  padding: 4px;
}

.row-menu button {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  background: none;
  border: none;
  font-size: 12px;
  font-weight: 600;
  color: #31394a;
  cursor: pointer;
  border-radius: 4px;
  text-align: left;
}

.row-menu button:hover {
  background: #f5f6f9;
}

.row-menu button.activate-opt {
  color: #15803d;
}

.row-menu button.activate-opt:hover {
  background: #dcfce7;
}

.row-menu button.deactivate-opt {
  color: #b45309;
}

.row-menu button.deactivate-opt:hover {
  background: #fef3c7;
}

.row-menu .menu-divider {
  height: 1px;
  background: #e5e7eb;
  margin: 4px 0;
}

.row-menu button.delete-opt {
  color: #dc2626;
}

.row-menu button.delete-opt:hover {
  background: #fee2e2;
}

.empty-table-cell {
  text-align: center;
  padding: 30px !important;
  color: #858c9a;
  font-style: italic;
}
</style>
