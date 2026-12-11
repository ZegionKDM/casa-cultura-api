<script setup>
import { ref, computed } from 'vue'
import {
  GraduationCap,
  Plus,
  Search,
  Download,
  ArrowUpDown,
  FileSpreadsheet
} from 'lucide-vue-next'
import { useAdminData } from '../../admin/composables/useAdminData.js'
import { confirmAction } from '../../../composables/useConfirmDialog.js'
import { formatStudentUsername } from '../../../utils/matriculaGenerator.js'
import { extractMediaUrl } from '../../../utils/mediaUrl.js'
import AlumnoTable from '../components/AlumnoTable.vue'
import AlumnoFormModal from '../components/AlumnoFormModal.vue'
import AlumnoImportModal from '../components/AlumnoImportModal.vue'
import StudentCredentialModal from '../components/StudentCredentialModal.vue'
import StudentUserModal from '../components/StudentUserModal.vue'
import CameraCaptureModal from '../../../components/common/CameraCaptureModal.vue'
import {
  createStudent,
  updateStudent,
  deactivateStudent,
  activateStudent,
  deleteStudent,
  generateStudentCredential,
  generateStudentUser
} from '../../../services/superAdminService.js'

const { data, showToast, loadAllData, exportToCsv } = useAdminData()

const search = ref('')
const sortBy = ref('RECIENTES') // 'RECIENTES' | 'ANTIGUOS' | 'NOMBRE_ASC' | 'NOMBRE_DESC'
const isSaving = ref(false)
const showModal = ref(false)
const showImportModal = ref(false)
const modalMode = ref('create') // 'create' | 'edit'
const editingId = ref(null)
const editingData = ref({})

// Modals
const showCredentialModal = ref(false)
const credentialInfo = ref(null)

const showUserModal = ref(false)
const userStudentId = ref(null)
const userStudentDefaultUsername = ref('')
const userStudentName = ref('')
const userStudentPhoto = ref('')
const userTargetStudent = ref(null)
const userErrorMessage = ref('')

const showCameraModal = ref(false)
const capturedPhotoUrl = ref('')

// Filtered and sorted students list
const filteredAlumnos = computed(() => {
  let list = [...data.alumnos]
  const q = search.value.trim().toLowerCase()
  if (q) {
    list = list.filter((alumno) => {
      const fullName = `${alumno.nombre} ${alumno.apellidoPaterno} ${alumno.apellidoMaterno || ''}`.toLowerCase()
      const mat = (alumno.matricula || '').toLowerCase()
      const curp = (alumno.curp || '').toLowerCase()
      const correo = (alumno.correo || '').toLowerCase()
      const tel = alumno.telefono || ''
      return fullName.includes(q) || mat.includes(q) || curp.includes(q) || correo.includes(q) || tel.includes(q)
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
  modalMode.value = 'create'
  editingId.value = null
  editingData.value = {
    nombre: '',
    apellidoPaterno: '',
    apellidoMaterno: '',
    fechaNacimiento: '',
    curp: '',
    telefono: '',
    direccion: '',
    correo: '',
    matricula: '',
    fotoUrl: ''
  }
  capturedPhotoUrl.value = ''
  showModal.value = true
}

function handleEdit(alumno) {
  modalMode.value = 'edit'
  editingId.value = alumno.id
  editingData.value = {
    id: alumno.id,
    nombre: alumno.nombre || '',
    apellidoPaterno: alumno.apellidoPaterno || '',
    apellidoMaterno: alumno.apellidoMaterno || '',
    fechaNacimiento: alumno.fechaNacimiento ? alumno.fechaNacimiento.substring(0, 10) : '',
    curp: alumno.curp || '',
    telefono: alumno.telefono || '',
    direccion: alumno.direccion || '',
    correo: alumno.correo || '',
    matricula: alumno.matricula || '',
    fotoUrl: alumno.fotoUrl || ''
  }
  capturedPhotoUrl.value = alumno.fotoUrl || ''
  showModal.value = true
}

async function handleSave(payload) {
  isSaving.value = true
  try {
    const studentData = {
      ...payload,
      fotoUrl: capturedPhotoUrl.value || payload.fotoUrl || ''
    }

    if (modalMode.value === 'create') {
      await createStudent(studentData)
      showToast('Alumno registrado exitosamente.')
    } else {
      await updateStudent(editingId.value, studentData)
      showToast('Alumno actualizado exitosamente.')
    }
    showModal.value = false
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al guardar alumno', 'error')
  } finally {
    isSaving.value = false
  }
}

async function handleDeactivate(id) {
  const confirmed = await confirmAction({
    title: 'Dar de Baja a Alumno',
    message: 'El alumno pasará a estado INACTIVO y seguirá visible en el listado para poder reactivarlo después. ¿Deseas continuar?',
    confirmText: 'Dar de baja',
    cancelText: 'Cancelar',
    variant: 'warning'
  })
  if (!confirmed) return
  try {
    await deactivateStudent(id)
    showToast('Alumno dado de baja (INACTIVO). Puedes activarlo nuevamente en cualquier momento.')
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al dar de baja al alumno', 'error')
  }
}

async function handleActivate(id) {
  try {
    await activateStudent(id)
    showToast('Alumno activado exitosamente.')
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'Error al activar al alumno', 'error')
  }
}

async function handleDelete(alumno) {
  const fullName = `${alumno.nombre || ''} ${alumno.apellidoPaterno || ''} ${alumno.apellidoMaterno || ''}`.trim()
  const mat = alumno.matricula || `ID #${alumno.id}`
  const confirmed = await confirmAction({
    title: 'Eliminación Permanente de Alumno',
    message: `¿Estás seguro de eliminar definitivamente al alumno "${fullName}" (${mat})?\n\nEsta acción es irreversible y borrará el expediente y su cuenta de usuario vinculada (si existe). Si el alumno tiene inscripciones activas o pagos registrados, no podrá eliminarse.`,
    confirmText: 'Eliminar permanentemente',
    cancelText: 'Cancelar',
    variant: 'danger'
  })
  if (!confirmed) return
  try {
    await deleteStudent(alumno.id)
    showToast(`Alumno "${fullName}" eliminado permanentemente.`)
    await loadAllData(true)
  } catch (err) {
    showToast(err.message || 'No se pudo eliminar al alumno', 'error')
  }
}

async function handleViewCredential(alumno) {
  try {
    const res = await generateStudentCredential(alumno.id)
    const freshAlumno = res?.alumno || res?.data?.alumno || null
    const qrCode = res?.data?.qrCredential || res?.qrCredential || alumno.qrCredential || alumno.matricula
    credentialInfo.value = {
      nombre: `${alumno.nombre} ${alumno.apellidoPaterno} ${alumno.apellidoMaterno || ''}`.trim(),
      matricula: freshAlumno?.matricula || alumno.matricula || 'SIN-MATRICULA',
      correo: freshAlumno?.correo || alumno.correo || 'N/A',
      qrCredential: qrCode,
      fotoUrl: freshAlumno?.fotoUrl || alumno.fotoUrl || '',
      estado: freshAlumno?.estado || alumno.estado || 'ACTIVO'
    }
    showCredentialModal.value = true
  } catch (err) {
    showToast(err.message || 'Error al generar credencial', 'error')
  }
}

function handleOpenUserModal(alumno) {
  userTargetStudent.value = alumno
  userStudentId.value = alumno.id
  userStudentDefaultUsername.value = formatStudentUsername(alumno)
  userStudentName.value = `${alumno.nombre} ${alumno.apellidoPaterno} ${alumno.apellidoMaterno || ''}`.trim()
  userStudentPhoto.value = alumno.fotoUrl || ''
  userErrorMessage.value = ''
  showUserModal.value = true
}

async function handleConfirmStudentUser(payload) {
  isSaving.value = true
  userErrorMessage.value = ''
  try {
    const res = await generateStudentUser(userStudentId.value, payload)
    if (payload?.fotoUrl && payload.fotoUrl !== (userTargetStudent.value?.fotoUrl || '') && userTargetStudent.value) {
      await updateStudent(userStudentId.value, {
        ...userTargetStudent.value,
        fotoUrl: payload.fotoUrl
      })
    }
    showToast(res?.message || 'Cuenta de usuario creada exitosamente para el alumno.')
    showUserModal.value = false
    await loadAllData(true)
  } catch (err) {
    const msg = err.message || 'Error al crear la cuenta de usuario.'
    userErrorMessage.value = msg
    showToast(msg, 'error')
  } finally {
    isSaving.value = false
  }
}

function handleExport() {
  const rows = filteredAlumnos.value.map(a => ({
    ID: a.id,
    Matrícula: a.matricula,
    Nombre: a.nombre,
    'Apellido Paterno': a.apellidoPaterno,
    'Apellido Materno': a.apellidoMaterno,
    CURP: a.curp || '',
    Teléfono: a.telefono,
    Correo: a.correo,
    Estado: a.estado,
    'Fecha Nacimiento': a.fechaNacimiento
  }))
  exportToCsv(rows, 'alumnos')
}

async function handleStudentsImported(summary) {
  await loadAllData(true)
  const imported = summary?.importados || 0
  const failed = summary?.erroresCount || 0
  if (imported > 0) {
    showToast(`Se importaron ${imported} alumno(s) correctamente${failed > 0 ? ` (${failed} fila(s) con observaciones)` : ''}.`)
  }
}

function onPhotoSaved(savedPayload) {
  const normalizedUrl = extractMediaUrl(savedPayload)
  if (!normalizedUrl) return
  capturedPhotoUrl.value = normalizedUrl
  if (showModal.value) {
    editingData.value = { ...(editingData.value || {}), fotoUrl: normalizedUrl }
  }
  if (showUserModal.value) {
    userStudentPhoto.value = normalizedUrl
  }
  showCameraModal.value = false
  showToast('Fotografía capturada y asignada con éxito.')
}

function onPhotoUploaded(uploadedUrl) {
  const normalizedUrl = extractMediaUrl(uploadedUrl)
  if (!normalizedUrl) return
  capturedPhotoUrl.value = normalizedUrl
  if (showModal.value) {
    editingData.value = { ...(editingData.value || {}), fotoUrl: normalizedUrl }
  }
  if (showUserModal.value) {
    userStudentPhoto.value = normalizedUrl
  }
  showToast('Fotografía subida y asignada con éxito.')
}
</script>

<template>
  <div class="feature-view">
    <!-- Header -->
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <GraduationCap :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Gestión de Alumnos</h1>
          <p>Padrón estudiantil, credenciales digitales y cuentas de acceso</p>
        </div>
      </div>

      <div class="header-actions">
        <button
          class="export-button"
          @click="handleExport"
        >
          <Download :size="18" />
          Exportar CSV
        </button>
        <button
          class="secondary-button import-excel-btn"
          @click="showImportModal = true"
        >
          <FileSpreadsheet :size="18" />
          Importar Excel / CSV
        </button>
        <button
          class="primary-button"
          @click="openCreateModal"
        >
          <Plus :size="18" />
          Nuevo Alumno
        </button>
      </div>
    </div>

    <!-- Actions & Filter Bar -->
    <div class="filter-actions-bar">
      <div class="filter-left-group">
        <div class="search-input-wrapper">
          <Search class="search-icon" :size="16" />
          <input
            v-model="search"
            type="text"
            placeholder="Buscar por nombre, matrícula, CURP o correo..."
            class="search-input"
          />
        </div>

        <div class="filter-pill-select">
          <ArrowUpDown :size="15" />
          <select v-model="sortBy">
            <option value="RECIENTES">Más recientes</option>
            <option value="ANTIGUOS">Más antiguos</option>
            <option value="NOMBRE_ASC">Nombre (A - Z)</option>
            <option value="NOMBRE_DESC">Nombre (Z - A)</option>
          </select>
        </div>
      </div>

      <span class="total-count-pill">{{ filteredAlumnos.length }} alumnos</span>
    </div>

    <!-- Table -->
    <AlumnoTable
      :alumnos="filteredAlumnos"
      :usuarios="data.usuarios || []"
      @edit="handleEdit"
      @deactivate="handleDeactivate"
      @activate="handleActivate"
      @delete="handleDelete"
      @view-credential="handleViewCredential"
      @create-user="handleOpenUserModal"
    />

    <!-- Modal Formulario Alumno (Crear / Editar) -->
    <AlumnoFormModal
      :show="showModal"
      :editing-id="editingId"
      :mode="modalMode"
      :initial-data="editingData"
      :alumnos="data.alumnos"
      :is-saving="isSaving"
      :photo-url="capturedPhotoUrl"
      @close="showModal = false"
      @save="handleSave"
      @open-camera="showCameraModal = true"
      @photo-uploaded="onPhotoUploaded"
      @clear-photo="capturedPhotoUrl = ''; editingData.fotoUrl = ''"
    />

    <!-- Modal Credencial QR -->
    <StudentCredentialModal
      :show="showCredentialModal"
      :credential-info="credentialInfo"
      @close="showCredentialModal = false"
    />

    <!-- Modal Crear Usuario para Alumno -->
    <StudentUserModal
      :show="showUserModal"
      :is-saving="isSaving"
      :error-message="userErrorMessage"
      :default-username="userStudentDefaultUsername"
      :target-name="userStudentName"
      :initial-photo-url="userStudentPhoto"
      @close="showUserModal = false"
      @confirm="handleConfirmStudentUser"
      @open-camera="showCameraModal = true"
      @photo-uploaded="onPhotoUploaded"
    />

    <!-- Modal Captura de Foto con Cámara -->
    <CameraCaptureModal
      v-if="showCameraModal"
      :show="showCameraModal"
      entity-type="alumno"
      title="Tomar Foto del Alumno"
      @close="showCameraModal = false"
      @photo-saved="onPhotoSaved"
    />

    <!-- Modal Importación Masiva Excel / CSV -->
    <AlumnoImportModal
      :show="showImportModal"
      @close="showImportModal = false"
      @imported="handleStudentsImported"
    />
  </div>
</template>

<style scoped>
/* Encabezado estándar (.title-with-icon y .title-icon) heredado de main.css y themes.css */

.filter-actions-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin-bottom: 20px;
  background: white;
  padding: 12px 16px;
  border-radius: 12px;
  border: 1px solid #e2e8f0;
}

.filter-left-group {
  display: flex;
  align-items: center;
  gap: 12px;
  flex: 1;
}

.search-input-wrapper {
  position: relative;
  flex: 1;
  max-width: 380px;
}

.search-icon {
  position: absolute;
  left: 12px;
  top: 50%;
  transform: translateY(-50%);
  color: #94a3b8;
  pointer-events: none;
}

.search-input {
  width: 100%;
  padding: 8px 12px 8px 36px;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  font-size: 13.5px;
  outline: none;
  background: #f8fafc;
  transition: all 0.2s;
  box-sizing: border-box;
}

.search-input:focus {
  border-color: #4f46e5;
  background: white;
  box-shadow: 0 0 0 3px rgba(79, 70, 229, 0.1);
}

.filter-pill-select {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: #f8fafc;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  padding: 4px 10px;
  color: #64748b;
  font-size: 13px;
}

.filter-pill-select select {
  border: none;
  background: transparent;
  outline: none;
  color: #1e293b;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
}

.total-count-pill {
  font-size: 12px;
  font-weight: 700;
  color: #4f46e5;
  background: #eef2ff;
  padding: 4px 12px;
  border-radius: 20px;
}
</style>
