<script setup>
import { ref } from 'vue'
import {
  MoreVertical,
  Trash2,
  UserMinus,
  BookOpen,
  Users,
  Eye
} from 'lucide-vue-next'
import { resolveMediaUrl } from '../../../utils/mediaUrl.js'

const props = defineProps({
  inscripciones: {
    type: Array,
    required: true
  }
})

const emit = defineEmits(['deactivate', 'delete', 'view-group'])

const activeActionMenu = ref(null)

function toggleActionMenu(id) {
  activeActionMenu.value = activeActionMenu.value === id ? null : id
}
</script>

<template>
  <div class="table-container">
    <table class="modern-table">
      <thead>
        <tr>
          <th>Alumno</th>
          <th>Dónde está inscrito (Grupo y Taller)</th>
          <th>Fecha Inscripción</th>
          <th>Estado</th>
          <th style="text-align: right; padding-right: 20px;">Acciones</th>
        </tr>
      </thead>

      <tbody>
        <tr
          v-for="item in inscripciones"
          :key="item.id"
        >
          <td>
            <div class="user-cell">
              <div class="avatar">
                <img
                  v-if="item.fotoUrl"
                  :src="resolveMediaUrl(item.fotoUrl)"
                  alt="Foto del alumno"
                  class="avatar-img-table"
                />
                <span v-else>{{ item.alumno ? item.alumno.charAt(0).toUpperCase() : 'A' }}</span>
              </div>
              <div>
                <strong>{{ item.alumno || 'Alumno del Centro' }}</strong>
                <span v-if="item.matricula" class="cell-sub">Mat: {{ item.matricula }}</span>
              </div>
            </div>
          </td>

          <td>
            <div class="enrollment-location-card">
              <div class="enrollment-narrative">
                <span class="narrative-prefix">Está en:</span>
                <span class="group-name-highlight">{{ item.grupo || 'Grupo' }}</span>
                <span class="narrative-connector">de</span>
                <span class="taller-name-highlight">{{ item.taller || 'Taller Cultural' }}</span>
              </div>
              <div class="enrollment-badges-row">
                <span class="pill-badge workshop-pill">
                  <BookOpen :size="12" />
                  {{ item.taller || 'Taller Cultural' }}
                </span>
                <span class="pill-badge group-pill">
                  <Users :size="12" />
                  {{ item.grupo || 'Grupo' }}
                </span>
                <button
                  v-if="item.grupoId"
                  type="button"
                  class="pill-badge view-group-pill"
                  title="Ver detalle del grupo, docentes a cargo y alumnos inscritos"
                  @click="emit('view-group', item)"
                >
                  <Eye :size="12" />
                  Ver Grupo
                </button>
              </div>
            </div>
          </td>

          <td>{{ item.fechaInscripcion || '-' }}</td>

          <td>
            <span
              class="status"
              :class="{
                inactive: item.estado === 'BAJA'
              }"
            >
              {{ item.estado || 'ACTIVA' }}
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
              <button
                v-if="item.grupoId"
                type="button"
                class="action-opt-item"
                @click="emit('view-group', item); activeActionMenu = null"
              >
                <Eye :size="15" /> Ver Grupo
              </button>

              <!-- Option: Dar de baja (Only available if status is ACTIVA) -->
              <button
                v-if="item.estado === 'ACTIVA' || !item.estado"
                type="button"
                class="action-opt-item"
                @click="emit('deactivate', item.id); activeActionMenu = null"
              >
                <UserMinus :size="15" /> Dar de baja
              </button>

              <!-- Option: Eliminar inscripción (Always available, and if BAJA, it's the only option) -->
              <button
                type="button"
                class="delete-opt"
                @click="emit('delete', item); activeActionMenu = null"
              >
                <Trash2 :size="15" /> Eliminar inscripción
              </button>
            </div>
          </td>
        </tr>

        <tr v-if="inscripciones.length === 0">
          <td colspan="5" class="empty-table-cell">
            No se encontraron inscripciones registradas.
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.enrollment-location-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.enrollment-narrative {
  font-size: 13.5px;
  color: #1e293b;
  line-height: 1.4;
}

.narrative-prefix {
  font-size: 12px;
  color: #64748b;
  font-weight: 500;
  margin-right: 4px;
}

.group-name-highlight {
  font-weight: 700;
  color: #0f172a;
}

.narrative-connector {
  font-size: 12px;
  color: #64748b;
  margin: 0 4px;
  font-style: italic;
}

.taller-name-highlight {
  font-weight: 700;
  color: #4051a3;
}

.enrollment-badges-row {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  margin-top: 2px;
}

.pill-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  font-weight: 600;
  padding: 2px 7px;
  border-radius: 4px;
}

.pill-badge.workshop-pill {
  background: #eef2ff;
  color: #4338ca;
  border: 1px solid #c7d2fe;
}

.pill-badge.group-pill {
  background: #f1f5f9;
  color: #475569;
  border: 1px solid #e2e8f0;
}

.pill-badge.view-group-pill {
  background: rgba(155, 34, 66, 0.09);
  color: var(--accent-primary, #9b2242);
  border: 1px solid rgba(155, 34, 66, 0.28);
  cursor: pointer;
  transition: all 0.15s ease;
}

.pill-badge.view-group-pill:hover {
  background: var(--accent-primary, #9b2242);
  color: #ffffff;
  border-color: var(--accent-primary, #9b2242);
}

:global([data-theme="dark"]) .pill-badge.view-group-pill {
  background: rgba(244, 63, 94, 0.18);
  color: #fda4af;
  border-color: rgba(244, 63, 94, 0.35);
}

:global([data-theme="dark"]) .pill-badge.view-group-pill:hover {
  background: #e11d48;
  color: #ffffff;
  border-color: #e11d48;
}

.action-opt-item {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 8px 12px;
  background: transparent;
  border: none;
  font-size: 13px;
  font-weight: 500;
  color: #475569;
  cursor: pointer;
  border-radius: 6px;
  transition: all 0.15s ease;
  text-align: left;
}

.action-opt-item:hover {
  background: #f1f5f9;
  color: #0f172a;
}
</style>
