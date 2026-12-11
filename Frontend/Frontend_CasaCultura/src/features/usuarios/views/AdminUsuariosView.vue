<script setup>
import { ref, computed, onMounted } from 'vue'
import {
  Users,
  Plus,
  Search,
  Download,
  UserCheck,
  ShieldCheck,
  BookOpen,
  GraduationCap,
  ArrowUpDown,
  CheckCircle2
} from 'lucide-vue-next'
import { useAdminData } from '../../admin/composables/useAdminData.js'
import { useRealtimeSync } from '../../../composables/useRealtimeSync.js'
import { confirmAction } from '../../../composables/useConfirmDialog.js'
import UsuarioTable from '../components/UsuarioTable.vue'
import UsuarioFormModal from '../components/UsuarioFormModal.vue'
import ResetPasswordModal from '../components/ResetPasswordModal.vue'
import UnprovisionedUsersModal from '../components/UnprovisionedUsersModal.vue'
import CameraCaptureModal from '../../../components/common/CameraCaptureModal.vue'
import { extractMediaUrl, resolveMediaUrl } from '../../../utils/mediaUrl.js'
import {
  createUser,
  updateUser,
  deactivateUser,
  activateUser,
  deleteUser,
  resetUserPassword,
  createStudent,
  generateStudentUser,
  createTeacher,
  generateTeacherUser,
  fetchUnprovisionedUsers
} from '../../../services/superAdminService.js'

const props = defineProps({
  onlyAlumnos: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['users-updated'])

const { data, showToast, loadAllData, exportToCsv } = useAdminData()
const { subscribe: subscribeRealtime } = useRealtimeSync()

const search = ref('')
const sortBy = ref('RECIENTES') // 'RECIENTES' | 'ANTIGUOS' | 'NOMBRE_ASC' | 'NOMBRE_DESC'
const isSaving = ref(false)
const showCreateModal = ref(false)
const showCameraModal = ref(false)
const showUnprovisionedModal = ref(false)
const selectedUnprovisionedAlumno = ref(null)
const capturedPhotoUrl = ref('')
const unprovisionedCount = ref(0)
const unprovisionedAlumnos = ref([])
const alumnoSubTab = ref('CON_CUENTA') // 'CON_CUENTA' | 'SIN_CUENTA'

async function loadUnprovisionedCount() {
  try {
    const res = await fetchUnprovisionedUsers()
    const alumnosSin = Array.isArray(res?.alumnos) ? res.alumnos : []
    const docentesSin = Array.isArray(res?.docentes) ? res.docentes : []
    unprovisionedAlumnos.value = alumnosSin
    unprovisionedCount.value = props.onlyAlumnos
      ? alumnosSin.length
      : (res?.total ?? (alumnosSin.length + docentesSin.length))
  } catch (err) {
    unprovisionedCount.value = 0
    unprovisionedAlumnos.value = []
  }
}

function openUnprovisionedModal(alumno = null) {
  selectedUnprovisionedAlumno.value = alumno
  showUnprovisionedModal.value = true
}

async function handleUnprovisionedUserCreated() {
  selectedUnprovisionedAlumno.value = null
  await loadAllData(true, { silent: true })
  await loadUnprovisionedCount()
  emit('users-updated')
}

onMounted(async () => {
  subscribeRealtime(
    () => {
      loadUnprovisionedCount()
    },
    { modules: ['ALUMNOS', 'DOCENTES', 'USUARIOS'], debounceMs: 300, deferWhenModalOpen: true }
  )
  if (!data.usuarios?.length || !data.alumnos?.length || !data.roles?.length) {
    await loadAllData()
  }
  await loadUnprovisionedCount()
})

const filteredUnprovisionedAlumnos = computed(() => {
  const q = search.value.trim().toLowerCase()
  if (!q) return unprovisionedAlumnos.value
  return unprovisionedAlumnos.value.filter(a => {
    const name = `${a.nombre} ${a.apellidoPaterno} ${a.apellidoMaterno || ''}`.toLowerCase()
    const mat = (a.matricula || '').toLowerCase()
    const correo = (a.correo || '').toLowerCase()
    return name.includes(q) || mat.includes(q) || correo.includes(q)
  })
})

const modalMode = ref('create') // 'create' | 'edit'
const editingUserData = ref({})

const activeCategory = ref(props.onlyAlumnos ? 'ALUMNO' : 'ADMIN') // 'ADMIN' | 'DOCENTE' | 'ALUMNO'
const modalCategory = ref('ADMIN')

function getCategoryForUser(u) {
  const r = (u.rol || u.nombreRol || (u.roles && u.roles[0]?.nombre) || '').toUpperCase().replace(/^ROLE_/, '')
  if (r.includes('ADMIN') || r.includes('SUPERVISOR')) return 'ADMIN'
  if (r.includes('DOCENTE')) return 'DOCENTE'
  if (r.includes('ALUMNO')) return 'ALUMNO'
  return 'ADMIN'
}

const adminCount = computed(() => (data.usuarios || []).filter(u => getCategoryForUser(u) === 'ADMIN').length)
const docenteCount = computed(() => (data.usuarios || []).filter(u => getCategoryForUser(u) === 'DOCENTE').length)
const alumnoCount = computed(() => (data.usuarios || []).filter(u => getCategoryForUser(u) === 'ALUMNO').length)

function openCreateUserModal(category = activeCategory.value) {
  modalMode.value = 'create'
  editingUserData.value = {}
  modalCategory.value = category
  capturedPhotoUrl.value = ''
  showCreateModal.value = true
}

function handleEditUser(user) {
  modalMode.value = 'edit'
  editingUserData.value = { ...user }
  modalCategory.value = getCategoryForUser(user)
  capturedPhotoUrl.value = extractMediaUrl(user.persona?.fotoUrl || user.fotoUrl)
  showCreateModal.value = true
}

function onUserPhotoSaved(eventData) {
  const normalizedUrl = extractMediaUrl(eventData)
  if (!normalizedUrl) return
  capturedPhotoUrl.value = normalizedUrl
  showCameraModal.value = false
  showToast('Fotografía capturada y asignada al usuario.', 'success')
}

const showPasswordModal = ref(false)
const targetUserId = ref(null)
const passwordErrorMessage = ref('')

function getUserDisplayName(u) {
  if (u.persona) {
    return `${u.persona.nombre} ${u.persona.apellidoPaterno || ''} ${u.persona.apellidoMaterno || ''}`.trim()
  }
  if (u.nombre) {
    return `${u.nombre} ${u.apellidoPaterno || ''} ${u.apellidoMaterno || ''}`.trim()
  }
  return u.nombreUsuario || ''
}

const filteredUsuarios = computed(() => {
  const q = search.value.trim().toLowerCase()
  let list = (data.usuarios || []).filter(u => getCategoryForUser(u) === activeCategory.value)

  if (q) {
    list = list.filter(u => {
      const username = (u.nombreUsuario || '').toLowerCase()
      const personaName = getUserDisplayName(u).toLowerCase()
      const correo = (u.correo || (u.persona && u.persona.correo) || '').toLowerCase()
      return username.includes(q) || personaName.includes(q) || correo.includes(q)
    })
  }

  list.sort((a, b) => {
    if (sortBy.value === 'NOMBRE_ASC') {
      const nameA = getUserDisplayName(a).toLowerCase()
      const nameB = getUserDisplayName(b).toLowerCase()
      return nameA.localeCompare(nameB)
    }
    if (sortBy.value === 'NOMBRE_DESC') {
      const nameA = getUserDisplayName(a).toLowerCase()
      const nameB = getUserDisplayName(b).toLowerCase()
      return nameB.localeCompare(nameA)
    }
    if (sortBy.value === 'ANTIGUOS') {
      const dateA = a.fechaCreacion || a.createdAt ? new Date(a.fechaCreacion || a.createdAt).getTime() : a.id
      const dateB = b.fechaCreacion || b.createdAt ? new Date(b.fechaCreacion || b.createdAt).getTime() : b.id
      return dateA - dateB
    }
    // RECIENTES (default)
    const dateA = a.fechaCreacion || a.createdAt ? new Date(a.fechaCreacion || a.createdAt).getTime() : a.id
    const dateB = b.fechaCreacion || b.createdAt ? new Date(b.fechaCreacion || b.createdAt).getTime() : b.id
    return dateB - dateA
  })

  return list
})

function openPasswordModal(user) {
  targetUserId.value = user.id
  passwordErrorMessage.value = ''
  showPasswordModal.value = true
}

async function handleConfirmResetPassword(newPassword) {
  isSaving.value = true
  try {
    await resetUserPassword(targetUserId.value, newPassword)
    showToast('Contraseña restablecida correctamente.')
    showPasswordModal.value = false
    await loadAllData(true)
  } catch (err) {
    passwordErrorMessage.value = err.message || 'Error al restablecer la contraseña'
    showToast(err.message || 'Error al restablecer la contraseña', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleSaveUser({ type, id, payload }) {
  isSaving.value = true
  try {
    if (type === 'edit') {
      await updateUser(id, payload)
      showToast('Usuario actualizado exitosamente.')
    } else if (type === 'new-student-user') {
      const studentRes = await createStudent(payload.student)
      const studentId = studentRes?.alumno?.id || studentRes?.id
      if (!studentId) {
        throw new Error('No se pudo obtener el identificador del alumno creado.')
      }
      const assignedMatricula = studentRes?.alumno?.matricula || payload.student.matricula
      await generateStudentUser(studentId, {
        password: payload.user.password,
        nombreUsuario: assignedMatricula
      })
      showToast('Alumno registrado y cuenta de usuario creada exitosamente.')
    } else if (type === 'new-teacher-user') {
      const teacherRes = await createTeacher(payload.teacher)
      const teacherId = teacherRes?.data?.id || teacherRes?.id || teacherRes?.docente?.id
      if (!teacherId) {
        throw new Error('No se pudo obtener el identificador del docente creado.')
      }
      await generateTeacherUser(teacherId, {
        password: payload.user.password,
        nombreUsuario: payload.user.nombreUsuario
      })
      showToast('Docente registrado y cuenta de usuario creada exitosamente.')
    } else if (type === 'existing' && payload.alumnoId) {
      await generateStudentUser(payload.alumnoId, {
        nombreUsuario: payload.nombreUsuario,
        password: payload.password
      })
      showToast('Usuario de alumno vinculado y creado exitosamente.')
    } else if (type === 'existing' && payload.docenteId) {
      await generateTeacherUser(payload.docenteId, {
        nombreUsuario: payload.nombreUsuario,
        password: payload.password
      })
      showToast('Usuario de docente vinculado y creado exitosamente.')
    } else {
      await createUser(payload)
      showToast('Usuario creado exitosamente.')
    }
    showCreateModal.value = false
    await loadAllData(true)
    await loadUnprovisionedCount()
    emit('users-updated')
  } catch (err) {
    showToast(err.message || 'Error al procesar usuario', 'error')
  } finally {
    isSaving.value = false
  }
}

const currentUsername = computed(() => {
  try {
    const raw = window.localStorage?.getItem('casa-cultura-user') || window.sessionStorage?.getItem('casa-cultura-user')
    if (!raw) return ''
    const parsed = JSON.parse(raw)
    return parsed?.nombreUsuario || parsed?.username || ''
  } catch {
    return ''
  }
})

async function handleDeactivateUser(id) {
  const confirmed = await confirmAction({
    title: 'Dar de Baja a Usuario',
    message: 'La cuenta pasará a estado INACTIVO y ya no podrá iniciar sesión, pero seguirá visible para poder reactivarla después. ¿Deseas continuar?',
    confirmText: 'Dar de baja',
    cancelText: 'Cancelar',
    variant: 'warning'
  })
  if (!confirmed) return
  try {
    await deactivateUser(id)
    showToast('Usuario dado de baja (INACTIVO). Puedes activarlo nuevamente en cualquier momento.')
    await loadAllData(true)
    await loadUnprovisionedCount()
    emit('users-updated')
  } catch (err) {
    showToast(err.message || 'Error al dar de baja al usuario', 'error')
  }
}

async function handleActivateUser(id) {
  try {
    await activateUser(id)
    showToast('Usuario activado exitosamente.')
    await loadAllData(true)
    await loadUnprovisionedCount()
    emit('users-updated')
  } catch (err) {
    showToast(err.message || 'Error al activar el usuario', 'error')
  }
}

async function handleDeleteUser(user) {
  const username = user.nombreUsuario || `ID #${user.id}`
  const confirmed = await confirmAction({
    title: 'Eliminación Permanente de Usuario',
    message: `¿Estás seguro de eliminar permanentemente la cuenta de acceso "@${username}"?\n\nEsta acción es irreversible. Si la cuenta pertenece a un alumno o docente, su expediente académico se conservará sin usuario de acceso.`,
    confirmText: 'Eliminar permanentemente',
    cancelText: 'Cancelar',
    variant: 'danger'
  })
  if (!confirmed) return
  try {
    await deleteUser(user.id)
    showToast(`Cuenta de usuario "@${username}" eliminada permanentemente.`)
    await loadAllData(true)
    await loadUnprovisionedCount()
    emit('users-updated')
  } catch (err) {
    showToast(err.message || 'No se pudo eliminar el usuario', 'error')
  }
}

function handleExport() {
  if (props.onlyAlumnos && alumnoSubTab.value === 'SIN_CUENTA') {
    const rows = filteredUnprovisionedAlumnos.value.map(a => ({
      ID: a.id,
      Matricula: a.matricula,
      Nombre: `${a.nombre} ${a.apellidoPaterno} ${a.apellidoMaterno || ''}`.trim(),
      Correo: a.correo || '',
      Telefono: a.telefono || '',
      EstadoUsuario: 'SIN_CUENTA'
    }))
    exportToCsv('alumnos_sin_usuario', rows)
    return
  }

  const rows = filteredUsuarios.value.map(u => ({
    ID: u.id,
    Usuario: u.nombreUsuario,
    Persona: getUserDisplayName(u),
    Rol: u.rol || u.nombreRol || 'SUPER_ADMIN',
    Categoria: getCategoryForUser(u),
    Estado: u.estado || 'ACTIVO'
  }))
  exportToCsv(`usuarios_${activeCategory.value.toLowerCase()}`, rows)
}
</script>

<template>
  <div class="feature-view">
    <!-- Header Row -->
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <Users :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>{{ onlyAlumnos ? 'Usuarios de Alumnos' : 'Usuarios' }}</h1>
          <p>Administración de cuentas con acceso al sistema</p>
        </div>
      </div>

      <!-- Action Buttons Group -->
      <div class="header-actions-group">
        <button
          type="button"
          class="secondary-button"
          title="Ver personas registradas sin usuario"
          @click="openUnprovisionedModal(null)"
        >
          <UserCheck :size="17" />
          <span>{{ onlyAlumnos ? 'Alumnos sin Usuario' : 'Alumnos / Docentes sin Usuario' }} ({{ unprovisionedCount }})</span>
        </button>

        <button
          class="primary-button"
          @click="openCreateUserModal(activeCategory)"
        >
          <Plus :size="18" />
          <span>
            {{
              activeCategory === 'ADMIN'
                ? 'Nuevo Admin / Supervisor'
                : activeCategory === 'DOCENTE'
                ? 'Nuevo Docente con Usuario'
                : 'Nuevo Alumno con Usuario'
            }}
          </span>
        </button>
      </div>
    </div>

    <!-- Category Tabs Navigation (SUPER ADMIN MODE) -->
    <div v-if="!onlyAlumnos" class="category-tabs-container">
      <div class="category-tabs">
        <button
          type="button"
          class="category-tab-btn"
          :class="{ active: activeCategory === 'ADMIN' }"
          @click="activeCategory = 'ADMIN'"
        >
          <ShieldCheck :size="16" />
          <span>Administradores y Supervisores</span>
          <span class="tab-count-badge">{{ adminCount }}</span>
        </button>

        <button
          type="button"
          class="category-tab-btn"
          :class="{ active: activeCategory === 'DOCENTE' }"
          @click="activeCategory = 'DOCENTE'"
        >
          <BookOpen :size="16" />
          <span>Docentes</span>
          <span class="tab-count-badge">{{ docenteCount }}</span>
        </button>

        <button
          type="button"
          class="category-tab-btn"
          :class="{ active: activeCategory === 'ALUMNO' }"
          @click="activeCategory = 'ALUMNO'"
        >
          <GraduationCap :size="16" />
          <span>Alumnos</span>
          <span class="tab-count-badge">{{ alumnoCount }}</span>
        </button>
      </div>

      <!-- Quick Category Buttons -->
      <div class="category-quick-actions">
        <button
          type="button"
          class="quick-new-btn"
          :class="{ 'highlight-btn': activeCategory === 'ADMIN' }"
          title="Crear usuario administrativo (SUPER_ADMIN o SUPERVISOR)"
          @click="openCreateUserModal('ADMIN')"
        >
          <ShieldCheck :size="15" />
          <span>+ Nuevo Admin</span>
        </button>

        <button
          type="button"
          class="quick-new-btn"
          :class="{ 'highlight-btn': activeCategory === 'DOCENTE' }"
          title="Crear usuario docente con rol fijado en DOCENTE"
          @click="openCreateUserModal('DOCENTE')"
        >
          <BookOpen :size="15" />
          <span>+ Nuevo Docente</span>
        </button>

        <button
          type="button"
          class="quick-new-btn"
          :class="{ 'highlight-btn': activeCategory === 'ALUMNO' }"
          title="Crear usuario alumno con rol fijado en ALUMNO"
          @click="openCreateUserModal('ALUMNO')"
        >
          <GraduationCap :size="15" />
          <span>+ Nuevo Alumno</span>
        </button>
      </div>
    </div>

    <!-- Category Tabs Navigation (ONLY ALUMNOS MODE FOR SUPERVISOR) -->
    <div v-else class="category-tabs-container">
      <div class="category-tabs">
        <button
          type="button"
          class="category-tab-btn"
          :class="{ active: alumnoSubTab === 'CON_CUENTA' }"
          @click="alumnoSubTab = 'CON_CUENTA'"
        >
          <UserCheck :size="16" />
          <span>Alumnos con Cuenta de Usuario</span>
          <span class="tab-count-badge">{{ alumnoCount }}</span>
        </button>

        <button
          type="button"
          class="category-tab-btn"
          :class="{ active: alumnoSubTab === 'SIN_CUENTA' }"
          @click="alumnoSubTab = 'SIN_CUENTA'"
        >
          <GraduationCap :size="16" />
          <span>Alumnos sin Usuario Creado</span>
          <span class="tab-count-badge" style="background: #fee2e2; color: #dc2626; font-weight: 800;">
            {{ unprovisionedCount }}
          </span>
        </button>
      </div>

      <div class="category-quick-actions">
        <button
          type="button"
          class="quick-new-btn highlight-btn"
          title="Abrir panel completo de gestión de alumnos sin usuario"
          @click="openUnprovisionedModal(null)"
        >
          <UserCheck :size="15" />
          <span>Gestionar Alumnos sin Usuario ({{ unprovisionedCount }})</span>
        </button>
      </div>
    </div>

    <!-- Actions & Filter Bar -->
    <div class="module-content-wrapper">
      <div class="filter-actions-bar">
        <div class="filter-left-group">
          <div class="search-input-wrapper">
            <Search class="search-icon" :size="16" />
            <input
              v-model="search"
              type="text"
              :placeholder="
                onlyAlumnos && alumnoSubTab === 'SIN_CUENTA'
                  ? 'Buscar alumno sin usuario por nombre, matrícula o correo...'
                  : activeCategory === 'ADMIN'
                  ? 'Buscar administrador por nombre, usuario o correo...'
                  : activeCategory === 'DOCENTE'
                  ? 'Buscar docente por nombre, usuario o correo...'
                  : 'Buscar alumno por nombre, usuario o correo...'
              "
              class="search-input"
            />
          </div>

          <div v-if="!onlyAlumnos || alumnoSubTab === 'CON_CUENTA'" class="filter-pill-select">
            <ArrowUpDown :size="15" class="filter-icon" />
            <select v-model="sortBy" aria-label="Ordenar usuarios">
              <option value="RECIENTES">Más recientes</option>
              <option value="ANTIGUOS">Más antiguos</option>
              <option value="NOMBRE_ASC">Nombre (A - Z)</option>
              <option value="NOMBRE_DESC">Nombre (Z - A)</option>
            </select>
          </div>
        </div>

        <button class="export-button" @click="handleExport">
          <Download :size="16" />
          Exportar Lista
        </button>
      </div>

      <!-- TABLA 1: Si estamos en modo Alumnos y pestaña SIN_CUENTA -->
      <div v-if="onlyAlumnos && alumnoSubTab === 'SIN_CUENTA'" class="unprovisioned-table-container">
        <table class="modern-table">
          <thead>
            <tr>
              <th>Alumno</th>
              <th>Matrícula</th>
              <th>Contacto</th>
              <th>Estado de Usuario</th>
              <th style="text-align: right;">Acciones</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="alumno in filteredUnprovisionedAlumnos" :key="alumno.id">
              <td>
                <div class="user-profile-cell">
                  <div class="avatar-cell">
                    <img v-if="resolveMediaUrl(alumno.fotoUrl)" :src="resolveMediaUrl(alumno.fotoUrl)" alt="Foto" class="avatar-img-sm" />
                    <div v-else class="avatar-placeholder-sm">
                      <GraduationCap :size="16" />
                    </div>
                  </div>
                  <div class="user-names">
                    <strong>{{ alumno.nombre }} {{ alumno.apellidoPaterno }} {{ alumno.apellidoMaterno || '' }}</strong>
                    <span class="cell-sub">{{ alumno.correo || 'Sin correo registrado' }}</span>
                  </div>
                </div>
              </td>
              <td>
                <span class="code-chip">{{ alumno.matricula || 'Sin matrícula' }}</span>
              </td>
              <td>
                <span class="cell-sub">{{ alumno.telefono ? 'Tel: ' + alumno.telefono : 'Sin teléfono' }}</span>
              </td>
              <td>
                <span class="status-pill status-warning">Sin Cuenta de Usuario</span>
              </td>
              <td style="text-align: right;">
                <button
                  type="button"
                  class="btn-table-action"
                  title="Crear cuenta de acceso para este alumno"
                  @click="openUnprovisionedModal(alumno)"
                >
                  <Plus :size="14" />
                  <span>Crear Usuario</span>
                </button>
              </td>
            </tr>
            <tr v-if="filteredUnprovisionedAlumnos.length === 0">
              <td colspan="5" class="empty-table-cell">
                <CheckCircle2 :size="28" style="color: #10b981; margin-bottom: 6px; display: inline-block;" />
                <div>¡Excelente! Todos los alumnos registrados cuentan con su usuario activo.</div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- TABLA 2: Usuario Table Component Regular -->
      <UsuarioTable
        v-else
        :usuarios="filteredUsuarios"
        :current-username="currentUsername"
        @edit="handleEditUser"
        @change-password="openPasswordModal"
        @deactivate="handleDeactivateUser"
        @activate="handleActivateUser"
        @delete="handleDeleteUser"
      />
    </div>

    <!-- User Form Modal (Create and Edit Modes) -->
    <UsuarioFormModal
      :show="showCreateModal"
      :mode="modalMode"
      :initial-data="editingUserData"
      :is-saving="isSaving"
      :roles="data.roles || []"
      :alumnos="data.alumnos || []"
      :docentes="data.docentes || []"
      :usuarios="data.usuarios || []"
      :photo-url="capturedPhotoUrl"
      :category-filter="modalCategory"
      @close="showCreateModal = false"
      @save="handleSaveUser"
      @open-camera="showCameraModal = true"
      @clear-photo="capturedPhotoUrl = ''"
    />

    <!-- Unprovisioned Users Modal (Revisar Alumnos y Docentes sin Usuario) -->
    <UnprovisionedUsersModal
      :show="showUnprovisionedModal"
      :only-alumnos="onlyAlumnos"
      :initial-alumno="selectedUnprovisionedAlumno"
      @close="showUnprovisionedModal = false; selectedUnprovisionedAlumno = null; loadUnprovisionedCount()"
      @user-created="handleUnprovisionedUserCreated"
    />

    <!-- Camera Modal Reusable Component for Usuario -->
    <CameraCaptureModal
      v-if="showCameraModal"
      :show="showCameraModal"
      entity-type="usuario"
      title="Tomar Foto del Usuario"
      @close="showCameraModal = false"
      @photo-saved="onUserPhotoSaved"
    />

    <!-- Reset Password Modal -->
    <ResetPasswordModal
      :show="showPasswordModal"
      :is-saving="isSaving"
      :error-message="passwordErrorMessage"
      @close="showPasswordModal = false"
      @confirm="handleConfirmResetPassword"
    />
  </div>
</template>

<style scoped>
.feature-view {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

/* Encabezado estándar (.page-title, .title-with-icon, .title-icon, h1, p) heredado de main.css y themes.css */

.header-actions-group {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.secondary-button {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 9px 16px;
  background: #f8fafc;
  color: #334155;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
}

.secondary-button:hover {
  background: #f1f5f9;
  border-color: #94a3b8;
  color: #1e293b;
}

.primary-button {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 9px 18px;
  background: #4051a3;
  color: white;
  border: none;
  border-radius: 8px;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(64, 81, 163, 0.2);
  transition: all 0.2s ease;
}

.primary-button:hover {
  background: #334182;
  transform: translateY(-1px);
}

/* Category Tabs */
.category-tabs-container {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  border-bottom: 2px solid #e2e8f0;
  padding-bottom: 2px;
}

.category-tabs {
  display: flex;
  gap: 6px;
}

.category-tab-btn {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 18px;
  background: transparent;
  border: none;
  border-bottom: 3px solid transparent;
  color: #64748b;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
}

.category-tab-btn:hover {
  color: #1e293b;
}

.category-tab-btn.active {
  color: #4051a3;
  border-bottom-color: #4051a3;
  font-weight: 700;
}

.tab-count-badge {
  font-size: 11px;
  background: #f1f5f9;
  color: #475569;
  padding: 2px 7px;
  border-radius: 12px;
  font-weight: 700;
}

.category-tab-btn.active .tab-count-badge {
  background: #e0e7ff;
  color: #3730a3;
}

.category-quick-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.quick-new-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 12px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
  color: #64748b;
  cursor: pointer;
  transition: all 0.2s ease;
}

.quick-new-btn:hover {
  background: #f1f5f9;
  border-color: #cbd5e1;
  color: #1e293b;
}

.quick-new-btn.highlight-btn {
  background: #eef2ff;
  border-color: #c7d2fe;
  color: #4051a3;
}

.module-content-wrapper {
  background: white;
  border-radius: 12px;
  border: 1px solid #e2e8f0;
  overflow: hidden;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
}

.filter-actions-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 16px 20px;
  border-bottom: 1px solid #f1f5f9;
  flex-wrap: wrap;
}

.filter-left-group {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.search-input-wrapper {
  position: relative;
  display: flex;
  align-items: center;
  background: #fbfbfc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 0 12px;
  width: 320px;
  height: 40px;
  transition: all 0.2s;
}

.search-input-wrapper:focus-within {
  border-color: #4051a3;
  background: #ffffff;
  box-shadow: 0 0 0 3px rgba(64, 81, 163, 0.08);
}

.search-input-wrapper .search-icon {
  color: #94a3b8;
  margin-right: 8px;
  flex-shrink: 0;
}

.search-input {
  border: none !important;
  background: transparent !important;
  width: 100% !important;
  height: 100% !important;
  font-size: 13.5px !important;
  color: #1e293b !important;
  outline: none !important;
  padding: 0 !important;
  box-shadow: none !important;
}

.filter-pill-select {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  background: #fbfbfc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 0 12px;
  height: 40px;
  position: relative;
  transition: all 0.2s;
}

.filter-pill-select:hover {
  border-color: #cbd5e1;
  background: #ffffff;
}

.filter-pill-select:focus-within {
  border-color: #4051a3;
  background: #ffffff;
  box-shadow: 0 0 0 3px rgba(64, 81, 163, 0.08);
}

.filter-pill-select .filter-icon {
  color: #64748b;
  flex-shrink: 0;
}

.filter-pill-select select {
  border: none !important;
  background: transparent !important;
  outline: none !important;
  font-size: 13px !important;
  font-weight: 500 !important;
  color: #334155 !important;
  cursor: pointer !important;
  padding-right: 8px !important;
}

.export-button {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 14px;
  background: #f8fafc;
  color: #475569;
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s;
}

.export-button:hover {
  background: #f1f5f9;
  color: #1e293b;
}

.unprovisioned-table-container {
  overflow-x: auto;
}

.user-profile-cell {
  display: flex;
  align-items: center;
  gap: 12px;
}

.avatar-cell {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  overflow: hidden;
  flex-shrink: 0;
}

.avatar-img-sm {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.avatar-placeholder-sm {
  width: 100%;
  height: 100%;
  background: #e0e7ff;
  color: #4051a3;
  display: flex;
  align-items: center;
  justify-content: center;
}

.user-names {
  display: flex;
  flex-direction: column;
}

.user-names strong {
  font-size: 13.5px;
  color: #0f172a;
}

.cell-sub {
  font-size: 12px;
  color: #64748b;
}

.code-chip {
  background: #f1f5f9;
  color: #334155;
  font-size: 12px;
  font-family: monospace;
  font-weight: 700;
  padding: 2px 8px;
  border-radius: 6px;
  border: 1px solid #e2e8f0;
}

.status-pill.status-warning {
  background: #fef3c7;
  color: #b45309;
  font-size: 11px;
  font-weight: 700;
  padding: 3px 8px;
  border-radius: 12px;
}

.btn-table-action {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 12px;
  background: #4051a3;
  color: #ffffff;
  border: none;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s;
}

.btn-table-action:hover {
  background: #334182;
}

.empty-table-cell {
  padding: 40px 20px;
  text-align: center;
  color: #64748b;
  font-size: 13.5px;
}
</style>
