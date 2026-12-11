<script setup>
import { ref, computed, watch } from 'vue'
import {
  Users,
  GraduationCap,
  BookOpen,
  UserPlus,
  X,
  Search,
  CheckCircle2,
  AlertCircle
} from 'lucide-vue-next'
import {
  fetchUnprovisionedUsers,
  generateStudentUser,
  generateTeacherUser
} from '../../../services/superAdminService.js'
import { formatStudentUsername, formatTeacherUsername } from '../../../utils/matriculaGenerator.js'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  onlyAlumnos: {
    type: Boolean,
    default: false
  },
  initialAlumno: {
    type: Object,
    default: null
  }
})

const emit = defineEmits(['close', 'user-created'])

const activeTab = ref('ALUMNOS') // 'ALUMNOS' | 'DOCENTES'
const search = ref('')
const isLoading = ref(false)
const isSubmitting = ref(false)
const errorMessage = ref('')
const successMessage = ref('')

const data = ref({
  total: 0,
  alumnos: [],
  docentes: []
})

// Inline create state
const targetPerson = ref(null) // selected person to provision
const formUsername = ref('')
const formPassword = ref('')
const inlineError = ref('')

async function loadData() {
  isLoading.value = true
  errorMessage.value = ''
  try {
    const res = await fetchUnprovisionedUsers()
    data.value = res || { total: 0, alumnos: [], docentes: [] }
  } catch (err) {
    errorMessage.value = err.message || 'Error al obtener personas sin usuario'
  } finally {
    isLoading.value = false
  }
}

watch(
  () => props.show,
  (val) => {
    if (val) {
      search.value = ''
      targetPerson.value = null
      inlineError.value = ''
      successMessage.value = ''
      if (props.onlyAlumnos) {
        activeTab.value = 'ALUMNOS'
      }
      if (props.initialAlumno && props.initialAlumno.id) {
        activeTab.value = 'ALUMNOS'
        startProvision(props.initialAlumno, 'ALUMNO')
      }
      loadData()
    }
  }
)

const filteredAlumnos = computed(() => {
  const q = search.value.trim().toLowerCase()
  const list = data.value.alumnos || []
  if (!q) return list
  return list.filter((a) => {
    const name = `${a.nombre} ${a.apellidoPaterno} ${a.apellidoMaterno || ''}`.toLowerCase()
    const mat = (a.matricula || '').toLowerCase()
    const email = (a.correo || '').toLowerCase()
    return name.includes(q) || mat.includes(q) || email.includes(q)
  })
})

const filteredDocentes = computed(() => {
  const q = search.value.trim().toLowerCase()
  const list = data.value.docentes || []
  if (!q) return list
  return list.filter((d) => {
    const name = `${d.nombre} ${d.apellidoPaterno} ${d.apellidoMaterno || ''}`.toLowerCase()
    const esp = (d.especialidad || '').toLowerCase()
    const cod = (d.codigo || ('doc-' + d.id)).toLowerCase()
    const email = (d.correo || '').toLowerCase()
    return name.includes(q) || esp.includes(q) || cod.includes(q) || email.includes(q)
  })
})

function startProvision(person, type) {
  targetPerson.value = { ...person, tipo: type }
  inlineError.value = ''
  successMessage.value = ''
  if (type === 'ALUMNO') {
    formUsername.value = formatStudentUsername(person)
  } else {
    formUsername.value = formatTeacherUsername(person)
  }
  formPassword.value = ''
}

function cancelProvision() {
  targetPerson.value = null
  inlineError.value = ''
}

async function handleConfirmProvision() {
  if (!formUsername.value.trim()) {
    inlineError.value = 'El nombre de usuario es obligatorio.'
    return
  }
  if (!formPassword.value || formPassword.value.trim().length < 8) {
    inlineError.value = 'La contraseña debe contener al menos 8 caracteres.'
    return
  }

  isSubmitting.value = true
  inlineError.value = ''

  try {
    const payload = {
      nombreUsuario: formUsername.value.trim(),
      password: formPassword.value.trim()
    }

    if (targetPerson.value.tipo === 'ALUMNO') {
      await generateStudentUser(targetPerson.value.id, payload)
      successMessage.value = `Usuario creado exitosamente para el alumno ${targetPerson.value.nombre} ${targetPerson.value.apellidoPaterno}.`
    } else {
      await generateTeacherUser(targetPerson.value.id, payload)
      successMessage.value = `Usuario creado exitosamente para el docente ${targetPerson.value.nombre} ${targetPerson.value.apellidoPaterno}.`
    }

    targetPerson.value = null
    await loadData()
    emit('user-created')
  } catch (err) {
    inlineError.value = err.message || 'Error al crear la cuenta de usuario'
  } finally {
    isSubmitting.value = false
  }
}
</script>

<template>
  <div v-if="show" class="modal-backdrop" @click.self="emit('close')">
    <div class="modal-card">
      <div class="modal-header">
        <div class="header-title">
          <div class="header-icon-box">
            <Users :size="20" />
          </div>
          <div>
            <h3>{{ onlyAlumnos ? 'Alumnos sin Usuario en el Sistema' : 'Personas sin Usuario en el Sistema' }}</h3>
            <p class="header-sub">
              {{ onlyAlumnos ? 'Alumnos registrados que aún no tienen credenciales de acceso al portal' : 'Alumnos y docentes registrados que aún no tienen credenciales de acceso al portal' }}
            </p>
          </div>
        </div>
        <button
          class="close-btn"
          type="button"
          aria-label="Cerrar modal"
          @click="emit('close')"
        >
          <X :size="18" />
        </button>
      </div>

      <!-- Navigation Tabs (Only if not restricted to onlyAlumnos) -->
      <div v-if="!onlyAlumnos" class="tabs-bar">
        <button
          class="tab-btn"
          :class="{ active: activeTab === 'ALUMNOS' }"
          @click="activeTab = 'ALUMNOS'; targetPerson = null"
        >
          <GraduationCap :size="16" />
          Alumnos sin Usuario
          <span class="tab-badge">{{ data.alumnos.length }}</span>
        </button>

        <button
          class="tab-btn"
          :class="{ active: activeTab === 'DOCENTES' }"
          @click="activeTab = 'DOCENTES'; targetPerson = null"
        >
          <BookOpen :size="16" />
          Docentes sin Usuario
          <span class="tab-badge">{{ data.docentes.length }}</span>
        </button>
      </div>

      <!-- Search & Filters -->
      <div class="modal-filter-bar">
        <div class="search-box">
          <Search :size="15" class="search-icon" />
          <input
            v-model="search"
            type="text"
            :placeholder="activeTab === 'ALUMNOS' || onlyAlumnos ? 'Buscar alumno por nombre, matrícula o correo...' : 'Buscar docente por nombre o especialidad...'"
            class="filter-input"
          />
        </div>
        <span class="count-pill">
          {{ (activeTab === 'ALUMNOS' || onlyAlumnos ? filteredAlumnos.length : filteredDocentes.length) }} encontrados
        </span>
      </div>

      <!-- Messages Feedback -->
      <div v-if="successMessage" class="feedback-banner success">
        <CheckCircle2 :size="16" />
        <span>{{ successMessage }}</span>
      </div>
      <div v-if="errorMessage" class="feedback-banner error">
        <AlertCircle :size="16" />
        <span>{{ errorMessage }}</span>
      </div>

      <!-- Modal Body List -->
      <div class="modal-body-content">
        <!-- Loading -->
        <div v-if="isLoading" class="state-container">
          <div class="spinner"></div>
          <p>Cargando padrón sin usuario...</p>
        </div>

        <!-- Inline Provision Form Drawer -->
        <div v-else-if="targetPerson" class="inline-provision-panel">
          <div class="provision-header">
            <div>
              <h4>Crear Cuenta de Acceso</h4>
              <p>
                Para: <strong>{{ targetPerson.nombre }} {{ targetPerson.apellidoPaterno }} {{ targetPerson.apellidoMaterno || '' }}</strong>
                ({{ targetPerson.tipo === 'ALUMNO' ? 'Matrícula: ' + targetPerson.matricula : 'Docente' }})
              </p>
            </div>
            <button class="btn-cancel-provision" type="button" @click="cancelProvision">
              <X :size="16" />
            </button>
          </div>

          <div class="provision-fields">
            <div class="form-group">
              <label>Nombre de Usuario <span class="req">*</span></label>
              <input
                v-model="formUsername"
                type="text"
                class="input-field"
                placeholder="ej. 2026A001"
              />
              <small class="hint">Para alumnos se recomienda su matrícula escolar oficial.</small>
            </div>

            <div class="form-group">
              <label>Contraseña Temporal <span class="req">*</span></label>
              <input
                v-model="formPassword"
                type="password"
                class="input-field"
                placeholder="Mínimo 8 caracteres"
              />
              <small class="hint">El estudiante podrá cambiarla en su primer inicio de sesión.</small>
            </div>
          </div>

          <div v-if="inlineError" class="provision-error">
            <AlertCircle :size="15" />
            <span>{{ inlineError }}</span>
          </div>

          <div class="provision-actions">
            <button
              type="button"
              class="btn-cancel"
              :disabled="isSubmitting"
              @click="cancelProvision"
            >
              Cancelar
            </button>
            <button
              type="button"
              class="btn-confirm-save"
              :disabled="isSubmitting"
              @click="handleConfirmProvision"
            >
              {{ isSubmitting ? 'Creando cuenta...' : 'Confirmar y Activar Usuario' }}
            </button>
          </div>
        </div>

        <!-- TAB ALUMNOS -->
        <div v-else-if="activeTab === 'ALUMNOS' || onlyAlumnos" class="unprovisioned-list">
          <div
            v-for="alumno in filteredAlumnos"
            :key="alumno.id"
            class="unprovisioned-item"
          >
            <div class="item-avatar">
              <img v-if="alumno.fotoUrl" :src="alumno.fotoUrl" alt="Foto" class="avatar-img" />
              <div v-else class="avatar-placeholder">
                <GraduationCap :size="18" />
              </div>
            </div>

            <div class="item-info">
              <div class="name-row">
                <strong>{{ alumno.nombre }} {{ alumno.apellidoPaterno }} {{ alumno.apellidoMaterno || '' }}</strong>
                <span class="badge-matricula">{{ alumno.matricula || 'Sin Matrícula' }}</span>
              </div>
              <div class="meta-row">
                <span>{{ alumno.correo || 'Sin correo electrónico' }}</span>
                &bull;
                <span>Tel: {{ alumno.telefono || 'Sin teléfono' }}</span>
              </div>
            </div>

            <div class="item-actions">
              <button
                type="button"
                class="btn-action-provision"
                title="Crear cuenta de acceso para este alumno"
                @click="startProvision(alumno, 'ALUMNO')"
              >
                <UserPlus :size="15" />
                <span>Crear Usuario</span>
              </button>
            </div>
          </div>

          <div v-if="filteredAlumnos.length === 0" class="state-container">
            <CheckCircle2 :size="40" class="empty-icon success" />
            <h4>¡Todo al corriente!</h4>
            <p>No se encontraron alumnos pendientes de cuenta de usuario.</p>
          </div>
        </div>

        <!-- TAB DOCENTES -->
        <div v-else class="unprovisioned-list">
          <div
            v-for="docente in filteredDocentes"
            :key="docente.id"
            class="unprovisioned-item"
          >
            <div class="item-avatar">
              <img v-if="docente.fotoUrl" :src="docente.fotoUrl" alt="Foto" class="avatar-img" />
              <div v-else class="avatar-placeholder">
                <BookOpen :size="18" />
              </div>
            </div>

            <div class="item-info">
              <div class="name-row">
                <strong>{{ docente.nombre }} {{ docente.apellidoPaterno }} {{ docente.apellidoMaterno || '' }}</strong>
                <span class="badge-role">DOCENTE</span>
              </div>
              <div class="meta-row">
                <span>Especialidad: {{ docente.especialidad || 'General' }}</span>
                &bull;
                <span>{{ docente.correo || 'Sin correo' }}</span>
              </div>
            </div>

            <div class="item-actions">
              <button
                type="button"
                class="btn-action-provision"
                title="Crear cuenta de acceso para este docente"
                @click="startProvision(docente, 'DOCENTE')"
              >
                <UserPlus :size="15" />
                <span>Crear Usuario</span>
              </button>
            </div>
          </div>

          <div v-if="filteredDocentes.length === 0" class="state-container">
            <CheckCircle2 :size="40" class="empty-icon success" />
            <h4>¡Docentes al corriente!</h4>
            <p>No se encontraron docentes pendientes de cuenta de usuario.</p>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.modal-backdrop {
  position: fixed;
  inset: 0;
  background-color: rgba(15, 23, 42, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1200;
  padding: 16px;
  overscroll-behavior: contain;
}

.modal-card {
  width: 100%;
  max-width: 860px;
  max-height: 90vh;
  background: #ffffff;
  border-radius: 16px;
  box-shadow: 0 20px 45px rgba(0, 0, 0, 0.25);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.modal-header {
  padding: 18px 24px;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #f8fafc;
}

.header-title {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-icon-box {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  background: #e0e7ff;
  color: #4051a3;
  display: flex;
  align-items: center;
  justify-content: center;
}

.header-title h3 {
  font-size: 17px;
  font-weight: 700;
  color: #0f172a;
  margin: 0;
}

.header-sub {
  font-size: 12px;
  color: #64748b;
  margin: 2px 0 0;
}

.close-btn {
  background: none;
  border: none;
  color: #64748b;
  cursor: pointer;
  padding: 6px;
  border-radius: 6px;
}

.close-btn:hover {
  background: #e2e8f0;
  color: #0f172a;
}

.tabs-bar {
  display: flex;
  border-bottom: 1px solid #e2e8f0;
  padding: 0 24px;
  background: #ffffff;
  gap: 12px;
}

.tab-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 12px 16px;
  border: none;
  background: transparent;
  font-size: 13px;
  font-weight: 600;
  color: #64748b;
  cursor: pointer;
  border-bottom: 2px solid transparent;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.tab-btn:hover {
  color: #0f172a;
}

.tab-btn.active {
  color: #4051a3;
  border-bottom-color: #4051a3;
}

.tab-badge {
  background: #f1f5f9;
  color: #475569;
  padding: 2px 8px;
  border-radius: 10px;
  font-size: 11px;
}

.tab-btn.active .tab-badge {
  background: #e0e7ff;
  color: #3730a3;
}

.modal-filter-bar {
  padding: 12px 24px;
  background: #f8fafc;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.search-box {
  display: flex;
  align-items: center;
  gap: 8px;
  background: #ffffff;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  padding: 6px 12px;
  flex: 1;
}

.search-icon {
  color: #94a3b8;
}

.filter-input {
  border: none;
  outline: none;
  width: 100%;
  font-size: 13px;
  background: transparent;
}

.count-pill {
  font-size: 12px;
  font-weight: 600;
  color: #64748b;
  white-space: nowrap;
}

.feedback-banner {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 24px;
  font-size: 13px;
}

.feedback-banner.success {
  background: #ecfdf5;
  color: #065f46;
  border-bottom: 1px solid #a7f3d0;
}

.feedback-banner.error {
  background: #fef2f2;
  color: #991b1b;
  border-bottom: 1px solid #fecaca;
}

.modal-body-content {
  flex: 1;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 16px 24px;
}

.unprovisioned-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.unprovisioned-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  border-radius: 10px;
  border: 1px solid #e2e8f0;
  background: #ffffff;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.unprovisioned-item:hover {
  border-color: #cbd5e1;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
}

.item-avatar {
  width: 38px;
  height: 38px;
  border-radius: 50%;
  overflow: hidden;
  margin-right: 12px;
  flex-shrink: 0;
}

.avatar-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.avatar-placeholder {
  width: 100%;
  height: 100%;
  background: #e0e7ff;
  color: #4051a3;
  display: flex;
  align-items: center;
  justify-content: center;
}

.item-info {
  flex: 1;
  min-width: 0;
}

.name-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.name-row strong {
  font-size: 14px;
  color: #0f172a;
}

.badge-matricula {
  background: #e0e7ff;
  color: #3730a3;
  font-size: 11px;
  font-weight: 700;
  padding: 2px 8px;
  border-radius: 6px;
  font-family: monospace;
}

.badge-role {
  background: #fef3c7;
  color: #92400e;
  font-size: 10px;
  font-weight: 800;
  padding: 2px 6px;
  border-radius: 6px;
}

.meta-row {
  font-size: 12px;
  color: #64748b;
  margin-top: 2px;
}

.btn-action-provision {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 14px;
  background: #4051a3;
  color: #ffffff;
  border: none;
  border-radius: 8px;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.btn-action-provision:hover {
  background: #334182;
}

.state-container {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 20px;
  color: #64748b;
  gap: 8px;
  text-align: center;
}

.state-container h4 {
  font-size: 16px;
  color: #0f172a;
  margin: 0;
}

.state-container p {
  font-size: 13px;
  margin: 0;
}

.empty-icon.success {
  color: #10b981;
}

.spinner {
  width: 28px;
  height: 28px;
  border: 3px solid #e2e8f0;
  border-top-color: #4051a3;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

/* Inline Provision Panel */
.inline-provision-panel {
  background: #f8fafc;
  border: 1px solid #cbd5e1;
  border-radius: 12px;
  padding: 18px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.provision-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
}

.provision-header h4 {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: #0f172a;
}

.provision-header p {
  margin: 3px 0 0;
  font-size: 12.5px;
  color: #475569;
}

.btn-cancel-provision {
  background: none;
  border: none;
  color: #64748b;
  cursor: pointer;
  padding: 4px;
}

.provision-fields {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}

.form-group label {
  display: block;
  font-size: 12px;
  font-weight: 600;
  color: #334155;
  margin-bottom: 4px;
}

.req {
  color: #ef4444;
}

.input-field {
  width: 100%;
  padding: 8px 12px;
  font-size: 13px;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  outline: none;
  background: #ffffff;
}

.input-field:focus {
  border-color: #4051a3;
}

.hint {
  font-size: 11px;
  color: #64748b;
  margin-top: 3px;
  display: block;
}

.provision-error {
  display: flex;
  align-items: center;
  gap: 8px;
  color: #dc2626;
  font-size: 12px;
  background: #fee2e2;
  padding: 8px 12px;
  border-radius: 6px;
}

.provision-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.btn-cancel {
  padding: 8px 16px;
  background: #ffffff;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  color: #475569;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.btn-confirm-save {
  padding: 8px 18px;
  background: #059669;
  color: #ffffff;
  border: none;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.btn-confirm-save:hover {
  background: #047857;
}
</style>
