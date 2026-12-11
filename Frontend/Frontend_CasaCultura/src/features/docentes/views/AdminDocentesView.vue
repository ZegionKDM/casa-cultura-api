<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import {
  UserCheck,
  Plus,
  Search,
  Download,
  ArrowUpDown,
  Sparkles,
  AlertCircle,
  KeyRound
} from 'lucide-vue-next'
import EspecialidadModal from '../components/EspecialidadModal.vue'
import { useEspecialidades } from '../composables/useEspecialidades.js'
import { useAdminData } from '../../admin/composables/useAdminData.js'
import { confirmAction } from '../../../composables/useConfirmDialog.js'
import DocenteTable from '../components/DocenteTable.vue'
import DocenteFormModal from '../components/DocenteFormModal.vue'
import DocenteAssignModal from '../components/DocenteAssignModal.vue'
import DocenteUserModal from '../components/DocenteUserModal.vue'
import CameraCaptureModal from '../../../components/common/CameraCaptureModal.vue'
import { formatTeacherUsername } from '../../../utils/matriculaGenerator.js'
import { extractMediaUrl } from '../../../utils/mediaUrl.js'
import {
  createTeacher,
  updateTeacher,
  deactivateTeacher,
  activateTeacher,
  deleteTeacher,
  assignTeacherToGroup,
  generateTeacherUser
} from '../../../services/superAdminService.js'

const { data, showToast, loadAllData, exportToCsv } = useAdminData()
const showSpecialtiesModal = ref(false)
const { syncWithCatalog } = useEspecialidades()

onMounted(() => {
  if (!data.docentes || data.docentes.length === 0) {
    loadAllData()
  }
})

watch(
  () => [data.cursos, data.docentes],
  ([cursos, docentes]) => {
    if (cursos || docentes) {
      syncWithCatalog(cursos || [], docentes || [])
    }
  },
  { immediate: true, deep: true }
)

const search = ref('')
const sortBy = ref('RECIENTES') // 'RECIENTES' | 'ANTIGUOS' | 'NOMBRE_ASC' | 'NOMBRE_DESC'
const isSaving = ref(false)

// Modals
const showFormModal = ref(false)
const modalMode = ref('create') // 'create' | 'edit'
const editingId = ref(null)
const editingData = ref({})
const showCameraModal = ref(false)
const capturedPhotoUrl = ref('')

const showAssignModal = ref(false)
const selectedDocente = ref(null)

// User Account Modal
const showUserModal = ref(false)
const userDocenteId = ref(null)
const userDocenteCode = ref('')
const userDocenteDefaultUsername = ref('')
const userDocenteName = ref('')
const userErrorMessage = ref('')

const docentesSinUsuario = computed(() => {
  const userPersonaIds = new Set(
    (data.usuarios || [])
      .filter(u => u.estado !== 'INACTIVO')
      .map(u => u.personaId || u.persona?.id)
      .filter(Boolean)
  )
  return (data.docentes || []).filter(
    d => d.estado !== 'INACTIVO' && !userPersonaIds.has(d.personaId)
  )
})

const filteredDocentes = computed(() => {
  const q = search.value.trim().toLowerCase()
  let list = [...(data.docentes || [])]

  if (q) {
    list = list.filter(d => {
      const fullName = `${d.nombre} ${d.apellidoPaterno} ${d.apellidoMaterno || ''}`.toLowerCase()
      const codigo = (d.codigo || `doc-${String(d.id).padStart(3, '0')}`).toLowerCase()
      const especialidad = (d.especialidad || '').toLowerCase()
      const correo = (d.correo || '').toLowerCase()
      const telefono = (d.telefono || '')
      return fullName.includes(q) || codigo.includes(q) || especialidad.includes(q) || correo.includes(q) || telefono.includes(q)
    })
  }

  list.sort((a, b) => {
    if (sortBy.value === 'NOMBRE_ASC') {
      const nameA = `${a.nombre} ${a.apellidoPaterno || ''} ${a.apellidoMaterno || ''}`.trim().toLowerCase()
      const nameB = `${b.nombre} ${b.apellidoPaterno || ''} ${b.apellidoMaterno || ''}`.trim().toLowerCase()
      return nameA.localeCompare(nameB)
    }
    if (sortBy.value === 'NOMBRE_DESC') {
      const nameA = `${a.nombre} ${a.apellidoPaterno || ''} ${a.apellidoMaterno || ''}`.trim().toLowerCase()
      const nameB = `${b.nombre} ${b.apellidoPaterno || ''} ${b.apellidoMaterno || ''}`.trim().toLowerCase()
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

function openCreateModal() {
  editingId.value = null
  capturedPhotoUrl.value = ''
  editingData.value = {
    codigo: '',
    nombre: '',
    apellidoPaterno: '',
    apellidoMaterno: '',
    especialidad: '',
    fechaNacimiento: '',
    telefono: '',
    direccion: '',
    correo: '',
    fotoUrl: ''
  }
  modalMode.value = 'create'
  showFormModal.value = true
}

function openEditModal(docente) {
  editingId.value = docente.id
  capturedPhotoUrl.value = docente.fotoUrl || ''
  editingData.value = {
    ...docente,
    codigo: docente.codigo || `DOC-${String(docente.id).padStart(3, '0')}`
  }
  modalMode.value = 'edit'
  showFormModal.value = true
}

function openAssignModal(docente) {
  selectedDocente.value = docente
  showAssignModal.value = true
}

function handleOpenUserModal(docente) {
  userDocenteId.value = docente.id
  userDocenteCode.value = docente.codigo || ('DOC-' + String(docente.id).padStart(3, '0'))
  userDocenteDefaultUsername.value = formatTeacherUsername(docente)
  userDocenteName.value = `${docente.nombre} ${docente.apellidoPaterno || ''}`.trim()
  userErrorMessage.value = ''
  showUserModal.value = true
}

async function handleConfirmDocenteUser(payload) {
  isSaving.value = true
  try {
    const request = typeof payload === 'object' ? payload : { password: payload }
    await generateTeacherUser(userDocenteId.value, request)
    showToast('Acceso y usuario creados exitosamente para el docente.')
    showUserModal.value = false
    await loadAllData(true)
  } catch (err) {
    userErrorMessage.value = err.message || 'Error al generar acceso de docente'
    showToast(err.message || 'Error al generar acceso de docente', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleSaveTeacher(payload) {
  isSaving.value = true
  try {
    if (modalMode.value === 'edit') {
      await updateTeacher(editingId.value, payload)
      showToast('Docente actualizado correctamente.')
    } else {
      const created = await createTeacher(payload)
      const assignedCode = created?.codigo || created?.data?.codigo
      showToast(assignedCode ? `Docente registrado exitosamente (${assignedCode}).` : 'Docente registrado exitosamente.')
    }
    showFormModal.value = false
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al guardar el docente', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleAssignTeacher(payload) {
  isSaving.value = true
  try {
    await assignTeacherToGroup(payload)
    showToast('Docente asignado al grupo exitosamente.')
    showAssignModal.value = false
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al asignar el docente', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleDeactivateTeacher(id) {
  const confirmed = await confirmAction({
    title: 'Dar de Baja a Docente',
    message: 'El docente pasará a estado INACTIVO y seguirá apareciendo en la tabla para poder reactivarlo después. ¿Deseas continuar?',
    confirmText: 'Dar de baja',
    cancelText: 'Cancelar',
    variant: 'warning'
  })
  if (!confirmed) return
  try {
    await deactivateTeacher(id)
    showToast('Docente dado de baja (INACTIVO). Puedes reactivarlo en cualquier momento.')
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al dar de baja al docente', 'error')
  }
}

async function handleActivateTeacher(id) {
  try {
    await activateTeacher(id)
    showToast('Docente activado exitosamente.')
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al activar el docente', 'error')
  }
}

async function handleDeleteTeacher(docente) {
  const code = docente.codigo || `DOC-${String(docente.id).padStart(3, '0')}`
  const name = `${docente.nombre} ${docente.apellidoPaterno}`.trim()
  const confirmed = await confirmAction({
    title: 'Eliminación Permanente de Docente',
    message: `¿Estás seguro de eliminar permanentemente al docente "${name}"?\n\nAl eliminarlo, su clave institucional (${code}) quedará libre y podrá ser asignada automáticamente a un nuevo docente.`,
    confirmText: 'Eliminar permanentemente',
    cancelText: 'Cancelar',
    variant: 'danger'
  })
  if (!confirmed) return

  try {
    await deleteTeacher(docente.id)
    showToast(`Docente eliminado exitosamente. Clave ${code} liberada para un nuevo docente.`)
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al eliminar el docente', 'error')
  }
}

function onTeacherPhotoSaved(payload) {
  const normalizedUrl = extractMediaUrl(payload)
  if (!normalizedUrl) return
  capturedPhotoUrl.value = normalizedUrl
  editingData.value = { ...(editingData.value || {}), fotoUrl: normalizedUrl }
  showCameraModal.value = false
  showToast('Fotografía capturada y asignada al docente.', 'success')
}

function onTeacherPhotoUploaded(uploadedUrl) {
  const normalizedUrl = extractMediaUrl(uploadedUrl)
  if (!normalizedUrl) return
  capturedPhotoUrl.value = normalizedUrl
  editingData.value = { ...(editingData.value || {}), fotoUrl: normalizedUrl }
  showToast('Fotografía subida y asignada al docente.', 'success')
}

function handleExport() {
  const rows = filteredDocentes.value.map(d => ({
    ID: d.id,
    Identificación: d.codigo || `DOC-${String(d.id).padStart(3, '0')}`,
    Nombre: `${d.nombre} ${d.apellidoPaterno} ${d.apellidoMaterno || ''}`.trim(),
    Especialidad: d.especialidad || '',
    Correo: d.correo || '',
    Telefono: d.telefono || '',
    Estado: d.estado || 'ACTIVO'
  }))
  exportToCsv('docentes', rows)
}
</script>

<template>
  <div class="feature-view">
    <!-- Header Row -->
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <UserCheck :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Docentes</h1>
          <p>Plantilla de instructores y talleristas</p>
        </div>
      </div>

      <div class="header-actions-group">
        <button class="secondary-button" @click="showSpecialtiesModal = true">
          <Sparkles :size="16" />
          Especialidades Culturales
        </button>
        <button class="primary-button" @click="openCreateModal">
          <Plus :size="18" />
          Nuevo Docente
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
              placeholder="Buscar por nombre, especialidad o contacto..."
              class="search-input"
            />
          </div>

          <div class="filter-pill-select">
            <ArrowUpDown :size="15" class="filter-icon" />
            <select v-model="sortBy" aria-label="Ordenar docentes">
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

      <!-- Banner de alerta para docentes sin usuario de acceso -->
      <div v-if="docentesSinUsuario.length > 0" class="unprovisioned-banner">
        <div class="unprovisioned-banner-info">
          <AlertCircle :size="18" class="banner-icon" />
          <span>
            <strong>Atención:</strong> Hay <strong>{{ docentesSinUsuario.length }}</strong> docente(s) registrado(s) sin credenciales de usuario. No podrán acceder al portal docente hasta que se les genere una cuenta.
          </span>
        </div>
        <button
          type="button"
          class="banner-action-btn"
          @click="handleOpenUserModal(docentesSinUsuario[0])"
        >
          <KeyRound :size="14" />
          <span>Crear Acceso Ahora</span>
        </button>
      </div>

      <!-- Docente Table Component -->
      <DocenteTable
        :docentes="filteredDocentes"
        :usuarios="data.usuarios || []"
        @edit="openEditModal"
        @assign="openAssignModal"
        @deactivate="handleDeactivateTeacher"
        @activate="handleActivateTeacher"
        @delete="handleDeleteTeacher"
        @create-user="handleOpenUserModal"
      />
    </div>

    <!-- Docente Form Modal Component -->
    <DocenteFormModal
      :show="showFormModal"
      :is-saving="isSaving"
      :editing-id="editingId"
      :initial-data="editingData"
      :photo-url="capturedPhotoUrl"
      :docentes="data.docentes || []"
      @close="showFormModal = false"
      @save="handleSaveTeacher"
      @open-camera="showCameraModal = true"
      @photo-uploaded="onTeacherPhotoUploaded"
      @clear-photo="capturedPhotoUrl = ''; editingData.fotoUrl = ''"
    />

    <!-- Assign Modal Component -->
    <DocenteAssignModal
      :show="showAssignModal"
      :is-saving="isSaving"
      :docente="selectedDocente"
      :grupos="data.grupos || []"
      :cursos="data.cursos || []"
      :asignaciones="data.asignacionesDocentes || []"
      @close="showAssignModal = false"
      @save="handleAssignTeacher"
    />

    <!-- Docente User Account Modal Component -->
    <DocenteUserModal
      :show="showUserModal"
      :is-saving="isSaving"
      :error-message="userErrorMessage"
      :default-username="userDocenteDefaultUsername"
      :target-name="userDocenteName"
      :target-code="userDocenteCode"
      @close="showUserModal = false"
      @confirm="handleConfirmDocenteUser"
    />

    <!-- Especialidades Culturales Modal -->
    <EspecialidadModal
      :show="showSpecialtiesModal"
      @close="showSpecialtiesModal = false"
    />

    <!-- Camera Modal Reusable Component -->
    <CameraCaptureModal
      v-if="showCameraModal"
      :show="showCameraModal"
      entity-type="docente"
      title="Tomar Foto del Docente"
      @close="showCameraModal = false"
      @photo-saved="onTeacherPhotoSaved"
    />
  </div>
</template>

<style scoped>
.feature-view {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

/* Encabezado estándar (.page-title, .title-with-icon, .title-icon, h1, p) heredado de main.css y themes.css */

.header-actions-group {
  display: flex;
  gap: 12px;
}

.module-content-wrapper {
  background: white;
  border-radius: 14px;
  border: 1px solid #e6e8ee;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.02);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.filter-actions-bar {
  padding: 16px 20px;
  border-bottom: 1px solid #edf0f4;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.filter-left-group {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  flex: 1;
}

.search-input-wrapper {
  display: flex;
  align-items: center;
  gap: 10px;
  background: #fbfbfc;
  border: 1px solid #dde1e9;
  border-radius: 8px;
  padding: 0 12px;
  height: 38px;
  width: 100%;
  max-width: 340px;
  box-sizing: border-box;
  transition: all 0.2s ease;
}

.search-input-wrapper:focus-within {
  border-color: #4051a3;
  background: white;
  box-shadow: 0 0 0 3px rgba(64, 81, 163, 0.1);
}

.search-icon {
  color: #9aa2b1;
  flex-shrink: 0;
}

.search-input {
  width: 100%;
  border: none !important;
  background: transparent !important;
  outline: none !important;
  box-shadow: none !important;
  color: #202838;
  font-size: 13px;
  padding: 0 !important;
}

.filter-pill-select {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  background: #fbfbfc;
  border: 1px solid #dde1e9;
  border-radius: 8px;
  padding: 0 12px;
  height: 38px;
  color: #4d5667;
  transition: all 0.2s ease;
  box-sizing: border-box;
}

.filter-pill-select:focus-within {
  border-color: #4051a3;
  background: white;
  box-shadow: 0 0 0 3px rgba(64, 81, 163, 0.1);
}

.filter-icon {
  color: #9aa2b1;
  flex-shrink: 0;
}

.filter-pill-select select {
  border: none;
  background: transparent;
  outline: none;
  font-size: 13px;
  font-weight: 500;
  color: #202838;
  cursor: pointer;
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

.secondary-button {
  padding: 10px 16px;
  background: white;
  border: 1px solid #c7d2fe;
  border-radius: 10px;
  color: #4338ca;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 8px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);
  transition: all 0.2s ease;
}

.secondary-button:hover {
  background: #eef2ff;
  border-color: #a5b4fc;
}

.primary-button {
  padding: 10px 18px;
  background: #4051a3;
  border: none;
  border-radius: 10px;
  color: white;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 8px;
  box-shadow: 0 3px 8px rgba(64, 81, 163, 0.2);
  transition: background 0.2s ease, transform 0.1s ease;
}

.primary-button:hover {
  background: #334182;
  transform: translateY(-1px);
}
</style>
