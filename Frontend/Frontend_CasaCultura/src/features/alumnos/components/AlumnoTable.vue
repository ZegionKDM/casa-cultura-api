<script setup>
import { ref } from 'vue'
import {
  MoreVertical,
  QrCode,
  KeyRound,
  Pencil,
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
  'view-credential',
  'create-user'
])

const activeActionMenu = ref(null)

function toggleActionMenu(id) {
  activeActionMenu.value = activeActionMenu.value === id ? null : id
}

function hasUserAccount(item) {
  if (!props.usuarios || props.usuarios.length === 0) return true
  return props.usuarios.some(u => (u.personaId || u.persona?.id) === item.personaId)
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
                  v-if="item.fotoUrl"
                  :src="item.fotoUrl"
                  alt="Foto del alumno"
                  class="avatar-img-table"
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
            <div style="display: flex; align-items: center; gap: 6px;">
              <span>{{ item.matricula }}</span>
              <span
                v-if="!hasUserAccount(item)"
                class="status inactive"
                style="font-size: 11px; padding: 2px 6px;"
                title="Este alumno aún no cuenta con usuario de acceso"
              >
                Sin usuario
              </span>
            </div>
          </td>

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
              <button @click="emit('view-credential', item); activeActionMenu = null">
                <QrCode :size="15" /> Ver Credencial QR
              </button>

              <button @click="emit('create-user', item); activeActionMenu = null">
                <KeyRound :size="15" /> Crear Acceso Usuario
              </button>

              <button @click="emit('edit', item); activeActionMenu = null">
                <Pencil :size="15" /> Editar
              </button>

              <button
                class="delete-opt"
                @click="emit('deactivate', item.id); activeActionMenu = null"
              >
                <Trash2 :size="15" /> Dar de baja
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
