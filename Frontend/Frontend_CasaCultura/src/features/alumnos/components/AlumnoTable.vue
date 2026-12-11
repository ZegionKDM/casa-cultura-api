<script setup>
import { ref } from 'vue'
import { resolveMediaUrl } from '../../../utils/mediaUrl.js'
import {
  MoreVertical,
  QrCode,
  KeyRound,
  Pencil,
  UserMinus,
  UserCheck,
  Trash2
} from 'lucide-vue-next'

const props = defineProps({
  alumnos: {
    type: Array,
    required: true
  },
  searchQuery: {
    type: String,
    default: ''
  },
  usuarios: {
    type: Array,
    default: () => []
  }
})

const emit = defineEmits([
  'edit',
  'deactivate',
  'activate',
  'delete',
  'view-credential',
  'create-user'
])

const activeActionMenu = ref(null)
const brokenPhotoIds = ref(new Set())

function getStudentPhotoSrc(item) {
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

function isInactive(item) {
  return ['INACTIVO', 'BAJA'].includes(item?.estado)
}

function hasUserAccount(item) {
  if (!props.usuarios || props.usuarios.length === 0) return true
  const targetPersonaId = item?.personaId != null ? Number(item.personaId) : null
  const targetMatricula = (item?.matricula || '').trim().toLowerCase()
  return props.usuarios.some((u) => {
    if (u?.estado === 'INACTIVO') return false
    const uPersonaId = u?.personaId ?? u?.persona?.id
    if (targetPersonaId != null && uPersonaId != null && Number(uPersonaId) === targetPersonaId) {
      return true
    }
    if (targetMatricula && (u?.nombreUsuario || '').trim().toLowerCase() === targetMatricula) {
      return true
    }
    return false
  })
}
</script>

<template>
  <div class="table-container">
    <table class="modern-table">
      <thead>
        <tr>
          <th>Alumno</th>
          <th>Matrícula</th>
          <th>Contacto</th>
          <th>Estado</th>
          <th style="text-align: right; padding-right: 20px;">Acciones</th>
        </tr>
      </thead>

      <tbody>
        <tr
          v-for="item in alumnos"
          :key="item.id"
        >
          <td>
            <div class="user-cell">
              <div class="avatar">
                <img
                  v-if="getStudentPhotoSrc(item)"
                  :src="getStudentPhotoSrc(item)"
                  alt="Foto del alumno"
                  class="avatar-img-table"
                  @error="markPhotoBroken(item.id)"
                />
                <span v-else>{{ item.nombre ? item.nombre.charAt(0).toUpperCase() : 'A' }}</span>
              </div>
              <div>
                <strong>{{ item.nombre }} {{ item.apellidoPaterno }} {{ item.apellidoMaterno || '' }}</strong>
                <span class="cell-sub">Mat: {{ item.matricula }}</span>
              </div>
            </div>
          </td>

          <td>
            <div style="display: flex; align-items: center; gap: 6px; flex-wrap: wrap;">
              <span>{{ item.matricula }}</span>
              <span
                v-if="!hasUserAccount(item)"
                class="status inactive"
                style="font-size: 11px; padding: 2px 6px;"
                title="Este alumno aún no cuenta con usuario de acceso"
              >
                Sin usuario
              </span>
              <span
                v-else-if="props.usuarios && props.usuarios.length > 0"
                class="status"
                style="font-size: 11px; padding: 2px 6px;"
                title="Este alumno ya cuenta con acceso al portal estudiantil"
              >
                Con acceso
              </span>
            </div>
          </td>

          <td>{{ item.correo || item.telefono || 'Sin contacto directo' }}</td>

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
              <button @click="emit('view-credential', item); activeActionMenu = null">
                <QrCode :size="15" /> Ver Credencial QR
              </button>

              <button
                :class="{ 'highlight-opt': !hasUserAccount(item) }"
                @click="emit('create-user', item); activeActionMenu = null"
              >
                <KeyRound :size="15" /> {{ !hasUserAccount(item) ? 'Crear Acceso Usuario (Pendiente)' : 'Crear Acceso Usuario' }}
              </button>

              <button @click="emit('edit', item); activeActionMenu = null">
                <Pencil :size="15" /> Editar
              </button>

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
                <Trash2 :size="15" /> Eliminar alumno
              </button>
            </div>
          </td>
        </tr>

        <tr v-if="alumnos.length === 0">
          <td colspan="5" class="empty-table-cell">
            No se encontraron alumnos registrados que coincidan con la búsqueda.
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
