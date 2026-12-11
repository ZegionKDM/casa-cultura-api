<script setup>
import { ref } from 'vue'
import { resolveMediaUrl } from '../../../utils/mediaUrl.js'
import {
  MoreVertical,
  KeyRound,
  UserMinus,
  UserCheck,
  Trash2,
  Pencil
} from 'lucide-vue-next'

const props = defineProps({
  usuarios: {
    type: Array,
    required: true
  },
  currentUsername: {
    type: String,
    default: ''
  }
})

const emit = defineEmits(['change-password', 'deactivate', 'activate', 'delete', 'edit'])

const activeActionMenu = ref(null)
const brokenPhotoIds = ref(new Set())

function getUserPhotoSrc(item) {
  if (!item || brokenPhotoIds.value.has(item.id)) return ''
  return resolveMediaUrl(item.persona?.fotoUrl || item.fotoUrl)
}

function markPhotoBroken(id) {
  const next = new Set(brokenPhotoIds.value)
  next.add(id)
  brokenPhotoIds.value = next
}

function toggleActionMenu(id) {
  activeActionMenu.value = activeActionMenu.value === id ? null : id
}

function isInactive(item) {
  return ['INACTIVO', 'BAJA'].includes(item?.estado)
}

function isCurrentUser(item) {
  return Boolean(
    props.currentUsername
    && item?.nombreUsuario
    && item.nombreUsuario.toLowerCase() === props.currentUsername.toLowerCase()
  )
}
</script>

<template>
  <div class="table-container">
    <table class="modern-table">
      <thead>
        <tr>
          <th>Usuario</th>
          <th>Persona Asociada</th>
          <th>Rol Asignado</th>
          <th>Estado</th>
          <th style="text-align: right; padding-right: 20px;">Acciones</th>
        </tr>
      </thead>

      <tbody>
        <tr
          v-for="item in usuarios"
          :key="item.id"
        >
          <td>
            <div class="user-cell">
              <div class="avatar">
                <img
                  v-if="getUserPhotoSrc(item)"
                  :src="getUserPhotoSrc(item)"
                  alt="Foto del usuario"
                  class="avatar-img-table"
                  @error="markPhotoBroken(item.id)"
                />
                <span v-else>{{ item.nombreUsuario ? item.nombreUsuario.charAt(0).toUpperCase() : 'U' }}</span>
              </div>
              <div>
                <strong>
                  {{ item.nombreUsuario }}
                  <span
                    v-if="isCurrentUser(item)"
                    style="font-size: 10px; font-weight: 700; color: #4f46e5; background: #eef2ff; padding: 2px 6px; border-radius: 999px; margin-left: 6px;"
                  >
                    Sesión actual
                  </span>
                </strong>
                <span class="cell-sub">{{ item.nombreRol || item.rol || 'SUPER_ADMIN' }}</span>
              </div>
            </div>
          </td>

          <td>
            {{ (item.persona?.nombre ? `${item.persona.nombre} ${item.persona.apellidoPaterno || ''}` : null) || (item.nombre ? `${item.nombre} ${item.apellidoPaterno || ''}` : null) || (item.correo || 'Usuario del Sistema') }}
          </td>

          <td>{{ item.rol || item.nombreRol || 'SUPER_ADMIN' }}</td>

          <td>
            <span
              class="status"
              :class="{
                inactive: isInactive(item)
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
              <button @click="emit('edit', item); activeActionMenu = null">
                <Pencil :size="15" /> Editar Usuario
              </button>

              <button @click="emit('change-password', item); activeActionMenu = null">
                <KeyRound :size="15" /> Cambiar Contraseña
              </button>

              <template v-if="!isCurrentUser(item)">
                <button
                  v-if="!isInactive(item)"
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
                  <Trash2 :size="15" /> Eliminar usuario
                </button>
              </template>
            </div>
          </td>
        </tr>

        <tr v-if="usuarios.length === 0">
          <td colspan="5" class="empty-table-cell">
            No se encontraron usuarios registrados.
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
