<script setup>
import { reactive, ref, computed, watch } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import {
  calculateNextMatricula,
  calculateNextDocenteCodigo,
  formatTeacherUsername
} from '../../../utils/matriculaGenerator.js'
import { getNextStudentMatricula, getNextTeacherCode } from '../../../services/superAdminService.js'
import { extractMediaUrl, resolveMediaUrl } from '../../../utils/mediaUrl.js'
import {
  X,
  ShieldCheck,
  UserCheck,
  Search,
  Check,
  AlertCircle,
  Camera,
  User,
  Trash2,
  Lock,
  Key,
  Sparkles,
  GraduationCap,
  BookOpen
} from 'lucide-vue-next'
import { useEspecialidades, formatSpecialty } from '../../docentes/composables/useEspecialidades.js'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  mode: {
    type: String,
    default: 'create' // 'create' | 'edit'
  },
  initialData: {
    type: Object,
    default: () => ({})
  },
  isSaving: {
    type: Boolean,
    default: false
  },
  roles: {
    type: Array,
    default: () => []
  },
  alumnos: {
    type: Array,
    default: () => []
  },
  docentes: {
    type: Array,
    default: () => []
  },
  usuarios: {
    type: Array,
    default: () => []
  },
  photoUrl: {
    type: String,
    default: ''
  },
  categoryFilter: {
    type: String,
    default: 'ALL' // 'ADMIN' | 'DOCENTE' | 'ALUMNO' | 'ALL'
  }
})

const emit = defineEmits(['close', 'save', 'open-camera', 'clear-photo'])

function isFormDirty() {
  if (props.mode === 'edit') {
    return Boolean(formUser.email || formUser.password)
  }
  return Boolean(
    formUser.nombreUsuario ||
    formUser.email ||
    formAdminPerson.nombre ||
    formStudent.nombre ||
    formTeacher.nombre ||
    selectedPerson.value
  )
}

const { handleBackdropMouseDown, handleBackdropMouseUp, handleCloseAttempt } = useUnsavedChangesModal(
  isFormDirty,
  () => emit('close')
)

const todayDate = new Date().toISOString().slice(0, 10)

const userCreationType = ref('admin') // 'admin' (nuevo registro) | 'existing' (vincular existente)
const personSearch = ref('')
const personTypeFilter = ref('ALL') // 'ALL' | 'ALUMNO' | 'DOCENTE'
const selectedPerson = ref(null)

// Datos personales para Admin / Docente
const formAdminPerson = reactive({
  nombre: '',
  apellidoPaterno: '',
  apellidoMaterno: '',
  correo: '',
  telefono: '',
  fotoUrl: ''
})

const { especialidadesList } = useEspecialidades()

// Datos completos de Docente (idénticos a DocenteFormModal)
const formTeacher = reactive({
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
})

// Datos completos de Alumno (idénticos a AlumnoFormModal)
const formStudent = reactive({
  nombre: '',
  apellidoPaterno: '',
  apellidoMaterno: '',
  matricula: '',
  fechaNacimiento: '',
  telefono: '',
  direccion: '',
  correo: '',
  fotoUrl: ''
})

// Datos de la cuenta de usuario en el sistema
const formUser = reactive({
  personaId: '',
  rolId: '',
  nombreUsuario: '',
  password: '',
  estado: 'ACTIVO'
})

const errors = ref({})

async function syncNextStudentMatricula() {
  if (!props.show || props.mode !== 'create' || props.categoryFilter !== 'ALUMNO' || userCreationType.value !== 'admin') {
    return
  }
  try {
    const res = await getNextStudentMatricula()
    const serverMatricula = res?.matricula || res?.data?.matricula
    if (
      props.show &&
      props.mode === 'create' &&
      props.categoryFilter === 'ALUMNO' &&
      userCreationType.value === 'admin' &&
      typeof serverMatricula === 'string' &&
      serverMatricula.trim()
    ) {
      const normalized = serverMatricula.trim().toUpperCase()
      formStudent.matricula = normalized
      formUser.nombreUsuario = normalized
    }
  } catch {
    // Respaldo silencioso con cálculo local basado en props.alumnos
  }
}

async function syncNextTeacherCode() {
  if (!props.show || props.mode !== 'create' || props.categoryFilter !== 'DOCENTE' || userCreationType.value !== 'admin') {
    return
  }
  try {
    const res = await getNextTeacherCode()
    const serverCode = res?.codigo || res?.data?.codigo
    if (
      props.show &&
      props.mode === 'create' &&
      props.categoryFilter === 'DOCENTE' &&
      userCreationType.value === 'admin' &&
      typeof serverCode === 'string' &&
      serverCode.trim()
    ) {
      formTeacher.codigo = serverCode.trim().toUpperCase()
    }
  } catch {
    // Respaldo silencioso con cálculo local basado en props.docentes
  }
}

const isTeacherCreation = computed(() => {
  return props.mode === 'create' && props.categoryFilter === 'DOCENTE' && userCreationType.value === 'admin'
})

const isStudentCreation = computed(() => {
  return props.mode === 'create' && props.categoryFilter === 'ALUMNO' && userCreationType.value === 'admin'
})

const modalTitle = computed(() => {
  if (props.mode === 'edit') {
    if (props.categoryFilter === 'ADMIN') return 'Editar Usuario Administrador / Supervisor'
    if (props.categoryFilter === 'DOCENTE') return 'Editar Usuario Docente'
    if (props.categoryFilter === 'ALUMNO') return 'Editar Usuario Alumno'
    return 'Editar Usuario del Sistema'
  }
  if (props.categoryFilter === 'ADMIN') return 'Nuevo Usuario Administrador / Supervisor'
  if (props.categoryFilter === 'DOCENTE') return 'Nuevo Docente con Usuario'
  if (props.categoryFilter === 'ALUMNO') return 'Nuevo Alumno con Usuario'
  return 'Nuevo Usuario del Sistema'
})

const availableRoles = computed(() => {
  let list = props.roles || []

  if (props.categoryFilter === 'ADMIN') {
    list = list.filter(r => {
      const name = (r.nombre || '').toUpperCase()
      return name.includes('SUPER_ADMIN') || name.includes('SUPERVISOR')
    })
  } else if (props.categoryFilter === 'DOCENTE') {
    list = list.filter(r => (r.nombre || '').toUpperCase().includes('DOCENTE'))
  } else if (props.categoryFilter === 'ALUMNO') {
    list = list.filter(r => (r.nombre || '').toUpperCase().includes('ALUMNO'))
  }

  if (props.mode === 'create' && userCreationType.value === 'existing') {
    if (selectedPerson.value) {
      const target = selectedPerson.value.tipo === 'ALUMNO' ? 'ALUMNO' : 'DOCENTE'
      return list.filter(r => (r.nombre || '').toUpperCase().includes(target))
    }
    return list.filter(r => {
      const name = (r.nombre || '').toUpperCase()
      return name.includes('ALUMNO') || name.includes('DOCENTE')
    })
  }

  return list
})

function applyDefaultRole() {
  const rList = availableRoles.value
  if (!rList.length) return
  if (props.categoryFilter === 'ADMIN') {
    const supervisor = rList.find(r => r.nombre.toUpperCase().includes('SUPERVISOR'))
    formUser.rolId = supervisor ? supervisor.id : rList[0].id
  } else {
    formUser.rolId = rList[0].id
  }
}

watch(
  () => props.photoUrl,
  (url) => {
    if (url) {
      formAdminPerson.fotoUrl = url
      formStudent.fotoUrl = url
      formTeacher.fotoUrl = url
    }
  }
)

watch(
  () => props.show,
  (val) => {
    if (val) {
      errors.value = {}
      selectedPerson.value = null
      personSearch.value = ''

      if (props.mode === 'edit') {
        const u = props.initialData || {}
        formUser.personaId = u.personaId || u.persona?.id || ''
        formUser.rolId = u.rolId || (u.rol && props.roles.find(r => r.nombre === u.rol)?.id) || ''
        formUser.nombreUsuario = u.nombreUsuario || ''
        formUser.password = ''
        formUser.estado = u.estado || 'ACTIVO'

        formAdminPerson.nombre = u.persona?.nombre || u.nombre || ''
        formAdminPerson.apellidoPaterno = u.persona?.apellidoPaterno || u.apellidoPaterno || ''
        formAdminPerson.apellidoMaterno = u.persona?.apellidoMaterno || u.apellidoMaterno || ''
        formAdminPerson.correo = u.persona?.correo || u.correo || ''
        formAdminPerson.telefono = u.persona?.telefono || u.telefono || ''
        formAdminPerson.fotoUrl = u.persona?.fotoUrl || u.fotoUrl || props.photoUrl || ''

        // Datos complementarios si es alumno
        const alumnoMatch = props.alumnos.find(a => a.personaId === formUser.personaId)
        formStudent.matricula = u.matricula || (alumnoMatch ? alumnoMatch.matricula : '') || u.nombreUsuario || ''
        formStudent.fechaNacimiento = u.persona?.fechaNacimiento || (alumnoMatch ? alumnoMatch.fechaNacimiento : '') || ''
        formStudent.direccion = u.persona?.direccion || (alumnoMatch ? alumnoMatch.direccion : '') || ''
      } else {
        // Modo Creación
        userCreationType.value = 'admin' // Por defecto crear registro directo

        if (props.categoryFilter === 'DOCENTE') {
          personTypeFilter.value = 'DOCENTE'
          Object.assign(formTeacher, {
            codigo: calculateNextDocenteCodigo(props.docentes),
            nombre: '',
            apellidoPaterno: '',
            apellidoMaterno: '',
            especialidad: '',
            fechaNacimiento: '',
            telefono: '',
            direccion: '',
            correo: '',
            fotoUrl: props.photoUrl || ''
          })
          formUser.nombreUsuario = ''
          formUser.password = ''
          syncNextTeacherCode()
        } else if (props.categoryFilter === 'ALUMNO') {
          personTypeFilter.value = 'ALUMNO'
        } else {
          personTypeFilter.value = 'ALL'
        }

        Object.assign(formUser, { personaId: '', rolId: '', nombreUsuario: '', password: '', estado: 'ACTIVO' })
        Object.assign(formAdminPerson, { nombre: '', apellidoPaterno: '', apellidoMaterno: '', correo: '', telefono: '', fotoUrl: props.photoUrl || '' })

        // Si es ALUMNO, autocompletar matrícula y usuario al mismo tiempo por defecto
        if (props.categoryFilter === 'ALUMNO') {
          const nextMat = calculateNextMatricula(props.alumnos)
          Object.assign(formStudent, {
            nombre: '',
            apellidoPaterno: '',
            apellidoMaterno: '',
            matricula: nextMat,
            fechaNacimiento: '',
            telefono: '',
            direccion: '',
            correo: '',
            fotoUrl: props.photoUrl || ''
          })
          formUser.nombreUsuario = nextMat
          syncNextStudentMatricula()
        } else {
          Object.assign(formStudent, {
            nombre: '',
            apellidoPaterno: '',
            apellidoMaterno: '',
            matricula: '',
            fechaNacimiento: '',
            telefono: '',
            direccion: '',
            correo: '',
            fotoUrl: ''
          })
        }

        applyDefaultRole()
      }
    }
  }
)

watch(
  () => [props.alumnos, props.alumnos.length],
  ([list]) => {
    if (props.show && props.mode === 'create' && props.categoryFilter === 'ALUMNO' && userCreationType.value === 'admin') {
      const nextMat = calculateNextMatricula(list)
      formStudent.matricula = nextMat
      formUser.nombreUsuario = nextMat
    }
  }
)

watch(
  () => [props.docentes, props.docentes.length],
  ([list]) => {
    if (props.show && props.mode === 'create' && props.categoryFilter === 'DOCENTE' && userCreationType.value === 'admin') {
      formTeacher.codigo = calculateNextDocenteCodigo(list)
      syncNextTeacherCode()
    }
  }
)

const allPersons = computed(() => {
  if (!props.show) return []
  const result = []
  const userPersonaIds = new Set(
    (props.usuarios || [])
      .filter(u => u.estado !== 'INACTIVO')
      .map(u => u.personaId || u.persona?.id)
      .filter(Boolean)
  )

  ;(props.alumnos || []).forEach(a => {
    result.push({
      id: a.personaId || a.id,
      alumnoId: a.id,
      tipo: 'ALUMNO',
      nombreCompleto: `${a.nombre} ${a.apellidoPaterno} ${a.apellidoMaterno || ''}`.trim(),
      matricula: a.matricula,
      detalle: `Matrícula: ${a.matricula}`,
      correo: a.correo || 'Sin correo',
      telefono: a.telefono || 'Sin teléfono',
      fotoUrl: a.fotoUrl,
      hasUser: userPersonaIds.has(a.personaId)
    })
  })

  ;(props.docentes || []).forEach(d => {
    result.push({
      id: d.personaId || d.id,
      docenteId: d.id,
      tipo: 'DOCENTE',
      nombreCompleto: `${d.nombre} ${d.apellidoPaterno} ${d.apellidoMaterno || ''}`.trim(),
      matricula: null,
      codigo: d.codigo,
      detalle: `ID: ${d.codigo || ('DOC-' + String(d.id).padStart(3, '0'))} • Especialidad: ${d.especialidad || 'General'}`,
      correo: d.correo || 'Sin correo',
      telefono: d.telefono || 'Sin teléfono',
      fotoUrl: d.fotoUrl,
      hasUser: userPersonaIds.has(d.personaId)
    })
  })

  return result
})

const filteredPersons = computed(() => {
  let list = allPersons.value.filter(p => !p.hasUser)

  if (props.categoryFilter === 'DOCENTE') {
    list = list.filter(p => p.tipo === 'DOCENTE')
  } else if (props.categoryFilter === 'ALUMNO') {
    list = list.filter(p => p.tipo === 'ALUMNO')
  } else if (personTypeFilter.value !== 'ALL') {
    list = list.filter(p => p.tipo === personTypeFilter.value)
  }

  const q = personSearch.value.trim().toLowerCase()
  if (!q) return list.slice(0, 15)
  return list.filter(p =>
    p.nombreCompleto.toLowerCase().includes(q) ||
    p.detalle.toLowerCase().includes(q) ||
    (p.codigo && p.codigo.toLowerCase().includes(q)) ||
    p.correo.toLowerCase().includes(q) ||
    p.telefono.includes(q)
  ).slice(0, 25)
})

function selectPersonForUser(p) {
  selectedPerson.value = p
  formUser.personaId = p.id
  errors.value.personaId = null

  if (p.tipo === 'ALUMNO' && p.matricula) {
    formUser.nombreUsuario = p.matricula.trim()
  } else {
    const parts = p.nombreCompleto.trim().split(/\s+/)
    formUser.nombreUsuario = formatTeacherUsername({ nombre: parts[0] || '', apellidoPaterno: parts[1] || '' })
  }

  const targetRoleName = p.tipo === 'ALUMNO' ? 'ALUMNO' : 'DOCENTE'
  const foundRole = (props.roles || []).find(r => r.nombre.toUpperCase().includes(targetRoleName))
  if (foundRole) formUser.rolId = foundRole.id
}

function clearSelectedPerson() {
  selectedPerson.value = null
  formUser.personaId = ''
  applyDefaultRole()
}

function setUserCreationType(type) {
  userCreationType.value = type
  errors.value = {}
  if (type === 'admin') {
    selectedPerson.value = null
    formUser.personaId = ''
    applyDefaultRole()
    if (props.categoryFilter === 'ALUMNO') {
      if (!formStudent.matricula) {
        formStudent.matricula = calculateNextMatricula(props.alumnos)
      }
      formUser.nombreUsuario = formStudent.matricula
    } else if (props.categoryFilter === 'DOCENTE') {
      formTeacher.codigo = calculateNextDocenteCodigo(props.docentes)
      syncNextTeacherCode()
      if (formTeacher.nombre && formTeacher.apellidoPaterno) {
        formUser.nombreUsuario = formatTeacherUsername(formTeacher)
      } else {
        formUser.nombreUsuario = ''
      }
    }
  } else {
    formUser.rolId = ''
    if (selectedPerson.value) {
      const targetRoleName = selectedPerson.value.tipo === 'ALUMNO' ? 'ALUMNO' : 'DOCENTE'
      const foundRole = (props.roles || []).find(r => r.nombre.toUpperCase().includes(targetRoleName))
      if (foundRole) formUser.rolId = foundRole.id
    } else if (availableRoles.value.length === 1) {
      formUser.rolId = availableRoles.value[0].id
    }
  }
}

function onStudentMatriculaInput(event) {
  const clean = event.target.value.toUpperCase().replace(/[^A-Z0-9-]/g, '').slice(0, 30)
  formStudent.matricula = clean
  // Mantiene sincronizado el nombre de usuario con la matrícula
  formUser.nombreUsuario = clean
  if (errors.value.matricula) delete errors.value.matricula
  if (errors.value.nombreUsuario) delete errors.value.nombreUsuario
}

function filterNameInput(event, target, key) {
  const clean = event.target.value.replace(/[^a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\s.'-]/g, '')
  target[key] = clean
  if (errors.value[key]) delete errors.value[key]
  if (errors.value[`student${key.charAt(0).toUpperCase() + key.slice(1)}`]) {
    delete errors.value[`student${key.charAt(0).toUpperCase() + key.slice(1)}`]
  }
}

function filterPhoneInput(event, target) {
  const clean = event.target.value.replace(/\D/g, '').slice(0, 10)
  target.telefono = clean
  if (errors.value.telefono) delete errors.value.telefono
}

function onTeacherNameInput(event, key) {
  filterNameInput(event, formTeacher, key)
  if (props.mode === 'create' && isTeacherCreation.value && formTeacher.nombre && formTeacher.apellidoPaterno && (!formUser.nombreUsuario || formUser.nombreUsuario.startsWith('docente.'))) {
    formUser.nombreUsuario = formatTeacherUsername(formTeacher)
    if (errors.value.nombreUsuario) delete errors.value.nombreUsuario
  }
}

function onAdminPersonNameInput() {
  if (props.mode === 'create' && props.categoryFilter !== 'ALUMNO' && formAdminPerson.nombre && formAdminPerson.apellidoPaterno && (!formUser.nombreUsuario || formUser.nombreUsuario.includes('.'))) {
    const p1 = formAdminPerson.nombre.trim().toLowerCase().split(' ')[0]
    const p2 = formAdminPerson.apellidoPaterno.trim().toLowerCase()
    formUser.nombreUsuario = `${p1}.${p2}`.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[^a-z0-9.]/g, '')
  }
}

function filterUsernameInput(event) {
  const clean = event.target.value.toLowerCase().replace(/[^a-z0-9._-]/g, '').slice(0, 80)
  formUser.nombreUsuario = clean
  if (errors.value.nombreUsuario) delete errors.value.nombreUsuario
}

function validate() {
  errors.value = {}

  if (props.mode === 'edit') {
    if (!formAdminPerson.nombre?.trim()) errors.value.adminNombre = 'El nombre es obligatorio.'
    if (!formAdminPerson.apellidoPaterno?.trim()) errors.value.adminApellidoPaterno = 'El apellido paterno es obligatorio.'
    if (!formUser.rolId) errors.value.rolId = 'Selecciona un rol.'
    if (formUser.password && formUser.password.length < 8) {
      errors.value.password = 'La nueva contraseña debe tener al menos 8 caracteres.'
    }
    return Object.keys(errors.value).length === 0
  }

  // Create Mode: Docente nuevo con usuario
  if (isTeacherCreation.value) {
    if (!formTeacher.nombre?.trim()) {
      errors.value.teacherNombre = 'El nombre es obligatorio.'
    } else if (formTeacher.nombre.trim().length < 2) {
      errors.value.teacherNombre = 'Debe tener al menos 2 caracteres.'
    }

    if (!formTeacher.apellidoPaterno?.trim()) {
      errors.value.teacherApellidoPaterno = 'El apellido paterno es obligatorio.'
    } else if (formTeacher.apellidoPaterno.trim().length < 2) {
      errors.value.teacherApellidoPaterno = 'Debe tener al menos 2 caracteres.'
    }

    if (!formTeacher.especialidad?.trim()) {
      errors.value.especialidad = 'La especialidad cultural es obligatoria.'
    }

    if (!formTeacher.fechaNacimiento) {
      errors.value.fechaNacimiento = 'La fecha de nacimiento es obligatoria.'
    } else if (formTeacher.fechaNacimiento > todayDate) {
      errors.value.fechaNacimiento = 'La fecha de nacimiento no puede ser futura.'
    }

    if (!formTeacher.telefono?.trim()) {
      errors.value.telefono = 'El teléfono es obligatorio.'
    } else if (formTeacher.telefono.length !== 10) {
      errors.value.telefono = 'Debe tener exactamente 10 dígitos.'
    }

    if (!formTeacher.direccion?.trim()) {
      errors.value.direccion = 'El domicilio es obligatorio.'
    } else if (formTeacher.direccion.trim().length < 5) {
      errors.value.direccion = 'Debe contener al menos 5 caracteres.'
    }

    if (!formTeacher.correo?.trim()) {
      errors.value.correo = 'El correo electrónico es obligatorio.'
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(formTeacher.correo.trim())) {
      errors.value.correo = 'Ingresa un correo electrónico válido.'
    }

    if (!formUser.nombreUsuario?.trim()) {
      errors.value.nombreUsuario = 'El nombre de usuario es obligatorio.'
    }

    if (!formUser.password) {
      errors.value.password = 'La contraseña es obligatoria.'
    } else if (formUser.password.length < 8) {
      errors.value.password = 'La contraseña debe tener al menos 8 caracteres.'
    }

    return Object.keys(errors.value).length === 0
  }

  // Create Mode: Alumno nuevo con usuario
  if (isStudentCreation.value) {
    if (!formStudent.nombre?.trim()) {
      errors.value.studentNombre = 'El nombre es obligatorio.'
    } else if (formStudent.nombre.trim().length < 2) {
      errors.value.studentNombre = 'Debe tener al menos 2 caracteres.'
    }

    if (!formStudent.apellidoPaterno?.trim()) {
      errors.value.studentApellidoPaterno = 'El apellido paterno es obligatorio.'
    } else if (formStudent.apellidoPaterno.trim().length < 2) {
      errors.value.studentApellidoPaterno = 'Debe tener al menos 2 caracteres.'
    }

    if (!formStudent.matricula?.trim()) {
      errors.value.matricula = 'La matrícula es obligatoria.'
    }

    if (!formStudent.fechaNacimiento) {
      errors.value.fechaNacimiento = 'La fecha de nacimiento es obligatoria.'
    } else if (formStudent.fechaNacimiento > todayDate) {
      errors.value.fechaNacimiento = 'La fecha de nacimiento no puede ser futura.'
    }

    if (!formStudent.telefono?.trim()) {
      errors.value.telefono = 'El teléfono es obligatorio.'
    } else if (formStudent.telefono.length !== 10) {
      errors.value.telefono = 'Debe tener exactamente 10 dígitos.'
    }

    if (!formStudent.direccion?.trim()) {
      errors.value.direccion = 'El domicilio es obligatorio.'
    } else if (formStudent.direccion.trim().length < 5) {
      errors.value.direccion = 'Debe contener al menos 5 caracteres.'
    }

    if (!formStudent.correo?.trim()) {
      errors.value.correo = 'El correo electrónico es obligatorio.'
    } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(formStudent.correo.trim())) {
      errors.value.correo = 'Ingresa un correo electrónico válido.'
    }

    if (!formUser.password) {
      errors.value.password = 'La contraseña es obligatoria.'
    } else if (formUser.password.length < 8) {
      errors.value.password = 'La contraseña debe tener al menos 8 caracteres.'
    }

    return Object.keys(errors.value).length === 0
  }

  // Create Mode: Vinculando existente
  if (userCreationType.value === 'existing') {
    if (!formUser.personaId) errors.value.personaId = 'Debes seleccionar a una persona de la lista.'
  } else {
    // Admin o Docente directo
    if (!formAdminPerson.nombre?.trim()) errors.value.adminNombre = 'El nombre es obligatorio.'
    if (!formAdminPerson.apellidoPaterno?.trim()) errors.value.adminApellidoPaterno = 'El apellido paterno es obligatorio.'
  }

  if (!formUser.rolId) errors.value.rolId = 'Selecciona un rol de acceso.'
  if (!formUser.nombreUsuario?.trim()) errors.value.nombreUsuario = 'El nombre de usuario es obligatorio.'
  if (!formUser.password) {
    errors.value.password = 'La contraseña es obligatoria.'
  } else if (formUser.password.length < 8) {
    errors.value.password = 'La contraseña debe tener al menos 8 caracteres.'
  }

  return Object.keys(errors.value).length === 0
}

function handleSubmit() {
  if (!validate()) return

  if (props.mode === 'edit') {
    emit('save', {
      type: 'edit',
      id: props.initialData.id,
      payload: {
        rolId: Number(formUser.rolId),
        estado: formUser.estado,
        password: formUser.password ? formUser.password.trim() : null,
        nombre: formAdminPerson.nombre.trim(),
        apellidoPaterno: formAdminPerson.apellidoPaterno.trim(),
        apellidoMaterno: formAdminPerson.apellidoMaterno?.trim() || null,
        fechaNacimiento: formStudent.fechaNacimiento || null,
        direccion: formStudent.direccion?.trim() || null,
        matricula: formStudent.matricula?.trim() || null,
        correo: formAdminPerson.correo?.trim() || null,
        telefono: formAdminPerson.telefono ? formAdminPerson.telefono.replace(/[\s-]/g, '') : null,
        fotoUrl: formAdminPerson.fotoUrl?.trim() || null
      }
    })
    return
  }

  // Create Mode: Docente nuevo con usuario de una vez
  if (isTeacherCreation.value) {
    emit('save', {
      type: 'new-teacher-user',
      payload: {
        teacher: {
          nombre: formTeacher.nombre.trim(),
          apellidoPaterno: formTeacher.apellidoPaterno.trim(),
          apellidoMaterno: formTeacher.apellidoMaterno?.trim() || null,
          especialidad: formTeacher.especialidad.trim(),
          fechaNacimiento: formTeacher.fechaNacimiento,
          telefono: formTeacher.telefono.replace(/[\s-]/g, ''),
          direccion: formTeacher.direccion.trim(),
          correo: formTeacher.correo.trim(),
          fotoUrl: formTeacher.fotoUrl?.trim() || null
        },
        user: {
          rolId: Number(formUser.rolId),
          nombreUsuario: formUser.nombreUsuario.trim(),
          password: formUser.password
        }
      }
    })
    return
  }

  // Create Mode: Alumno nuevo con usuario de una vez
  if (isStudentCreation.value) {
    emit('save', {
      type: 'new-student-user',
      payload: {
        student: {
          nombre: formStudent.nombre.trim(),
          apellidoPaterno: formStudent.apellidoPaterno.trim(),
          apellidoMaterno: formStudent.apellidoMaterno?.trim() || null,
          matricula: formStudent.matricula.trim(),
          fechaNacimiento: formStudent.fechaNacimiento,
          telefono: formStudent.telefono.replace(/[\s-]/g, ''),
          direccion: formStudent.direccion.trim(),
          correo: formStudent.correo.trim(),
          fotoUrl: formStudent.fotoUrl?.trim() || null
        },
        user: {
          rolId: Number(formUser.rolId),
          nombreUsuario: formStudent.matricula.trim(),
          password: formUser.password
        }
      }
    })
    return
  }

  // Create Mode: Admin o Docente directo
  if (userCreationType.value === 'admin') {
    emit('save', {
      type: 'admin',
      payload: {
        nombre: formAdminPerson.nombre.trim(),
        apellidoPaterno: formAdminPerson.apellidoPaterno.trim(),
        apellidoMaterno: formAdminPerson.apellidoMaterno?.trim() || null,
        correo: formAdminPerson.correo?.trim() || null,
        telefono: formAdminPerson.telefono ? formAdminPerson.telefono.replace(/[\s-]/g, '') : null,
        fotoUrl: formAdminPerson.fotoUrl?.trim() || null,
        rolId: Number(formUser.rolId),
        nombreUsuario: formUser.nombreUsuario.trim(),
        password: formUser.password
      }
    })
  } else {
    emit('save', {
      type: 'existing',
      payload: {
        personaId: Number(formUser.personaId),
        alumnoId: selectedPerson.value?.tipo === 'ALUMNO' ? selectedPerson.value.alumnoId : null,
        docenteId: selectedPerson.value?.tipo === 'DOCENTE' ? selectedPerson.value.docenteId : null,
        rolId: Number(formUser.rolId),
        nombreUsuario: formUser.nombreUsuario.trim(),
        password: formUser.password
      }
    })
  }
}
</script>

<template>
  <div
    v-if="show"
    class="modal-backdrop"
    @mousedown="handleBackdropMouseDown"
    @mouseup="handleBackdropMouseUp"
  >
    <div class="modal-card">
      <div class="modal-header">
        <h3>{{ modalTitle }}</h3>
        <button
          class="modal-close"
          type="button"
          @click="handleCloseAttempt"
        >
          <X :size="20" />
        </button>
      </div>

      <form @submit.prevent="handleSubmit">
        <div class="modal-body">
          <!-- MODO EDICIÓN DE USUARIO -->
          <template v-if="mode === 'edit'">
            <!-- Identificador / Usuario (Solo lectura) -->
            <div class="readonly-user-banner">
              <div class="user-badge-display">
                <span class="user-badge-label">Usuario del Sistema:</span>
                <strong class="user-badge-value">{{ formUser.nombreUsuario }}</strong>
              </div>
              <span class="lock-indicator">
                <Lock :size="13" /> Identificador institucional
              </span>
            </div>

            <!-- Fotografía de Perfil -->
            <div class="student-photo-section">
              <div class="photo-avatar-box">
                <img
                  v-if="formAdminPerson.fotoUrl"
                  :src="resolveMediaUrl(formAdminPerson.fotoUrl)"
                  alt="Foto del usuario"
                  class="photo-preview-img"
                />
                <div v-else class="photo-placeholder">
                  <User :size="32" />
                  <span>Sin foto</span>
                </div>
              </div>

              <div class="photo-info-box">
                <div class="photo-title">Fotografía de Perfil</div>
                <p class="photo-desc">
                  Actualiza la fotografía oficial con la cámara web o del dispositivo.
                </p>
                <div class="photo-action-buttons">
                  <button
                    type="button"
                    class="btn-photo-capture"
                    @click="emit('open-camera')"
                  >
                    <Camera :size="15" />
                    <span>{{ formAdminPerson.fotoUrl ? 'Cambiar Foto con Cámara' : 'Tomar Foto con Cámara' }}</span>
                  </button>

                  <button
                    v-if="formAdminPerson.fotoUrl"
                    type="button"
                    class="btn-photo-remove"
                    title="Quitar foto"
                    @click="formAdminPerson.fotoUrl = ''; emit('clear-photo')"
                  >
                    <Trash2 :size="14" />
                    <span>Quitar</span>
                  </button>
                </div>
              </div>
            </div>

            <!-- Datos Personales -->
            <div class="form-grid-3">
              <div class="field">
                <label>Nombre(s) *</label>
                <input
                  v-model="formAdminPerson.nombre"
                  type="text"
                  maxlength="80"
                  placeholder="Nombre(s)"
                  :class="{ 'has-error': errors.adminNombre }"
                />
                <span v-if="errors.adminNombre" class="error-text">{{ errors.adminNombre }}</span>
              </div>
              <div class="field">
                <label>Apellido Paterno *</label>
                <input
                  v-model="formAdminPerson.apellidoPaterno"
                  type="text"
                  maxlength="80"
                  placeholder="Primer apellido"
                  :class="{ 'has-error': errors.adminApellidoPaterno }"
                />
                <span v-if="errors.adminApellidoPaterno" class="error-text">{{ errors.adminApellidoPaterno }}</span>
              </div>
              <div class="field">
                <label>Apellido Materno</label>
                <input
                  v-model="formAdminPerson.apellidoMaterno"
                  type="text"
                  maxlength="80"
                  placeholder="Segundo apellido (opcional)"
                />
              </div>
            </div>

            <div class="form-grid-2">
              <div class="field">
                <label>Teléfono (10 dígitos)</label>
                <input
                  v-model="formAdminPerson.telefono"
                  type="tel"
                  maxlength="10"
                  placeholder="10 dígitos"
                />
              </div>
              <div class="field">
                <label>Correo Electrónico</label>
                <input
                  v-model="formAdminPerson.correo"
                  type="email"
                  maxlength="160"
                  placeholder="ejemplo@correo.com"
                />
              </div>
            </div>

            <div class="form-grid-3">
              <div class="field">
                <label>Rol Asignado *</label>
                <select v-model="formUser.rolId" :class="{ 'has-error': errors.rolId }">
                  <option v-for="r in availableRoles" :key="r.id" :value="r.id">
                    {{ r.nombre }}
                  </option>
                </select>
                <span v-if="errors.rolId" class="error-text">{{ errors.rolId }}</span>
              </div>

              <div class="field">
                <label>Estado de la Cuenta</label>
                <select v-model="formUser.estado">
                  <option value="ACTIVO">ACTIVO</option>
                  <option value="INACTIVO">INACTIVO</option>
                </select>
              </div>

              <div class="field">
                <label>Nueva Contraseña (Opcional)</label>
                <input
                  v-model="formUser.password"
                  type="password"
                  placeholder="Dejar vacío para conservar"
                  :class="{ 'has-error': errors.password }"
                />
                <span v-if="errors.password" class="error-text">{{ errors.password }}</span>
                <span class="field-hint">Mínimo 8 caracteres solo si deseas cambiarla.</span>
              </div>
            </div>
          </template>

          <!-- MODO CREACIÓN DE USUARIO -->
          <template v-else>
            <!-- Tipo de Creación: Nuevo Registro vs Vincular Existente -->
            <div
              v-if="categoryFilter !== 'ADMIN'"
              class="user-creation-type-toggle"
            >
              <button
                type="button"
                class="type-toggle-btn"
                :class="{ active: userCreationType === 'admin' }"
                @click="setUserCreationType('admin')"
              >
                <BookOpen v-if="categoryFilter === 'DOCENTE'" :size="16" />
                <GraduationCap v-else-if="categoryFilter === 'ALUMNO'" :size="16" />
                <ShieldCheck v-else :size="16" />
                <div class="toggle-btn-text">
                  <strong>{{ categoryFilter === 'ALUMNO' ? 'Nuevo Alumno' : categoryFilter === 'DOCENTE' ? 'Nuevo Docente' : 'Nuevo Registro' }}</strong>
                  <small>{{ categoryFilter === 'ALUMNO' ? 'Registrar alumno y usuario de una vez' : categoryFilter === 'DOCENTE' ? 'Registrar docente y usuario de una vez' : 'Crear persona y usuario' }}</small>
                </div>
              </button>
              <button
                type="button"
                class="type-toggle-btn"
                :class="{ active: userCreationType === 'existing' }"
                @click="setUserCreationType('existing')"
              >
                <UserCheck :size="16" />
                <div class="toggle-btn-text">
                  <strong>Vincular Existente</strong>
                  <small>{{ categoryFilter === 'DOCENTE' ? 'Docente Registrado' : categoryFilter === 'ALUMNO' ? 'Alumno Registrado' : 'Alumno o Docente' }}</small>
                </div>
              </button>
            </div>

            <!-- 1. CASO ESPECIAL: NUEVO ALUMNO CON USUARIO DE UNA VEZ (CAMPOS IDÉNTICOS A ALUMNOFORM) -->
            <div
              v-if="isStudentCreation"
              class="student-registration-section"
            >
              <!-- Fotografía del Alumno -->
              <div class="student-photo-section">
                <div class="photo-avatar-box">
                  <img
                    v-if="resolveMediaUrl(formStudent.fotoUrl)"
                    :src="resolveMediaUrl(formStudent.fotoUrl)"
                    alt="Foto del alumno"
                    class="photo-preview-img"
                  />
                  <div v-else class="photo-placeholder">
                    <User :size="32" />
                    <span>Sin foto</span>
                  </div>
                </div>

                <div class="photo-info-box">
                  <div class="photo-title">Fotografía del Alumno</div>
                  <p class="photo-desc">
                    Captura la foto oficial para identificación, credencial QR y expediente escolar.
                  </p>
                  <div class="photo-action-buttons">
                    <button
                      type="button"
                      class="btn-photo-capture"
                      @click="emit('open-camera')"
                    >
                      <Camera :size="15" />
                      <span>{{ formStudent.fotoUrl ? 'Cambiar Foto con Cámara' : 'Tomar Foto con Cámara' }}</span>
                    </button>

                    <button
                      v-if="formStudent.fotoUrl"
                      type="button"
                      class="btn-photo-remove"
                      title="Quitar foto"
                      @click="formStudent.fotoUrl = ''; emit('clear-photo')"
                    >
                      <Trash2 :size="14" />
                      <span>Quitar</span>
                    </button>
                  </div>
                </div>
              </div>

              <!-- Nombres y Apellidos -->
              <div class="form-grid-3">
                <div class="field">
                  <label>Nombre(s) *</label>
                  <input
                    v-model="formStudent.nombre"
                    type="text"
                    maxlength="80"
                    placeholder="Nombre(s)"
                    :class="{ 'has-error': errors.studentNombre }"
                    @input="filterNameInput($event, formStudent, 'nombre')"
                  />
                  <span v-if="errors.studentNombre" class="error-text">{{ errors.studentNombre }}</span>
                </div>
                <div class="field">
                  <label>Apellido Paterno *</label>
                  <input
                    v-model="formStudent.apellidoPaterno"
                    type="text"
                    maxlength="80"
                    placeholder="Primer apellido"
                    :class="{ 'has-error': errors.studentApellidoPaterno }"
                    @input="filterNameInput($event, formStudent, 'apellidoPaterno')"
                  />
                  <span v-if="errors.studentApellidoPaterno" class="error-text">{{ errors.studentApellidoPaterno }}</span>
                </div>
                <div class="field">
                  <label>Apellido Materno</label>
                  <input
                    v-model="formStudent.apellidoMaterno"
                    type="text"
                    maxlength="80"
                    placeholder="Segundo apellido (opcional)"
                    @input="filterNameInput($event, formStudent, 'apellidoMaterno')"
                  />
                </div>
              </div>

              <div class="form-grid-3">
                <!-- Matrícula Autogenerada Predefinida -->
                <div class="field">
                  <div class="field-label-row">
                    <label>Matrícula Oficial *</label>
                    <span class="badge-autogen">
                      <Sparkles :size="12" /> Autogenerada
                    </span>
                  </div>
                  <input
                    :value="formStudent.matricula"
                    type="text"
                    disabled
                    readonly
                    class="input-readonly"
                    placeholder="ej. ALU-2026-0001"
                  />
                  <span class="field-hint">Formato ALU-AÑO-NUM (inmutable).</span>
                </div>

                <div class="field">
                  <label>Fecha de Nacimiento *</label>
                  <input
                    v-model="formStudent.fechaNacimiento"
                    type="date"
                    :max="todayDate"
                    :class="{ 'has-error': errors.fechaNacimiento }"
                  />
                  <span v-if="errors.fechaNacimiento" class="error-text">{{ errors.fechaNacimiento }}</span>
                </div>

                <div class="field">
                  <label>Teléfono (10 dígitos) *</label>
                  <input
                    v-model="formStudent.telefono"
                    type="tel"
                    maxlength="10"
                    placeholder="10 dígitos numéricos"
                    :class="{ 'has-error': errors.telefono }"
                    @input="filterPhoneInput($event, formStudent)"
                  />
                  <span v-if="errors.telefono" class="error-text">{{ errors.telefono }}</span>
                </div>
              </div>

              <div class="form-grid-2">
                <div class="field">
                  <label>Correo Electrónico *</label>
                  <input
                    v-model="formStudent.correo"
                    type="email"
                    maxlength="160"
                    placeholder="alumno@ejemplo.com"
                    :class="{ 'has-error': errors.correo }"
                  />
                  <span v-if="errors.correo" class="error-text">{{ errors.correo }}</span>
                </div>

                <div class="field">
                  <label>Dirección / Domicilio *</label>
                  <input
                    v-model="formStudent.direccion"
                    type="text"
                    maxlength="255"
                    placeholder="Calle, número, colonia, municipio..."
                    :class="{ 'has-error': errors.direccion }"
                  />
                  <span v-if="errors.direccion" class="error-text">{{ errors.direccion }}</span>
                </div>
              </div>

              <!-- SECCIÓN DE ACCESO DE USUARIO EN LA PARTE DE ABAJO -->
              <div class="user-account-box-section">
                <div class="account-box-header">
                  <div class="account-box-title">
                    <Key :size="16" />
                    <strong>Cuenta de Acceso al Sistema</strong>
                  </div>
                  <span class="account-box-sub">Se creará el usuario de una vez junto con el alumno</span>
                </div>

                <div class="form-grid-3">
                  <div class="field">
                    <label>Rol de Acceso Asignado</label>
                    <div class="readonly-badge-box">
                      <span class="user-matricula-text">ALUMNO</span>
                      <span class="badge-role-tag">Rol Predefinido</span>
                    </div>
                  </div>

                  <!-- Nombre de Usuario: Autocompletado al mismo tiempo con la matrícula -->
                  <div class="field">
                    <label>Nombre de Usuario *</label>
                    <div class="readonly-badge-box">
                      <span class="user-matricula-text">{{ formStudent.matricula || 'ALU-2026-0001' }}</span>
                      <span class="lock-indicator">
                        <Lock :size="11" /> Matrícula
                      </span>
                    </div>
                    <span class="field-hint">Usa la matrícula oficial.</span>
                  </div>

                  <div class="field">
                    <label>Contraseña * (Mín. 8 caract.)</label>
                    <input
                      v-model="formUser.password"
                      type="password"
                      placeholder="••••••••"
                      :class="{ 'has-error': errors.password }"
                    />
                    <span v-if="errors.password" class="error-text">{{ errors.password }}</span>
                  </div>
                </div>
              </div>
            </div>

            <!-- 2. CASO ESPECIAL: NUEVO DOCENTE CON USUARIO DE UNA VEZ (CAMPOS COMPLETOS DE DOCENTE) -->
            <div
              v-else-if="isTeacherCreation"
              class="student-registration-section"
            >
              <!-- Fotografía del Docente -->
              <div class="student-photo-section">
                <div class="photo-avatar-box">
                  <img
                    v-if="resolveMediaUrl(formTeacher.fotoUrl)"
                    :src="resolveMediaUrl(formTeacher.fotoUrl)"
                    alt="Foto del docente"
                    class="photo-preview-img"
                  />
                  <div v-else class="photo-placeholder">
                    <User :size="32" />
                    <span>Sin foto</span>
                  </div>
                </div>

                <div class="photo-info-box">
                  <div class="photo-title">Fotografía del Docente</div>
                  <p class="photo-desc">
                    Captura la foto oficial para identificación institucional y expediente docente.
                  </p>
                  <div class="photo-action-buttons">
                    <button
                      type="button"
                      class="btn-photo-capture"
                      @click="emit('open-camera')"
                    >
                      <Camera :size="15" />
                      <span>{{ formTeacher.fotoUrl ? 'Cambiar Foto con Cámara' : 'Tomar Foto con Cámara' }}</span>
                    </button>

                    <button
                      v-if="formTeacher.fotoUrl"
                      type="button"
                      class="btn-photo-remove"
                      title="Quitar foto"
                      @click="formTeacher.fotoUrl = ''; emit('clear-photo')"
                    >
                      <Trash2 :size="14" />
                      <span>Quitar</span>
                    </button>
                  </div>
                </div>
              </div>

              <!-- Nombres y Apellidos -->
              <div class="form-grid-3">
                <div class="field">
                  <label>Nombre(s) *</label>
                  <input
                    v-model="formTeacher.nombre"
                    type="text"
                    maxlength="80"
                    placeholder="Nombre(s)"
                    :class="{ 'has-error': errors.teacherNombre }"
                    @input="onTeacherNameInput($event, 'nombre')"
                  />
                  <span v-if="errors.teacherNombre" class="error-text">{{ errors.teacherNombre }}</span>
                </div>
                <div class="field">
                  <label>Apellido Paterno *</label>
                  <input
                    v-model="formTeacher.apellidoPaterno"
                    type="text"
                    maxlength="80"
                    placeholder="Primer apellido"
                    :class="{ 'has-error': errors.teacherApellidoPaterno }"
                    @input="onTeacherNameInput($event, 'apellidoPaterno')"
                  />
                  <span v-if="errors.teacherApellidoPaterno" class="error-text">{{ errors.teacherApellidoPaterno }}</span>
                </div>
                <div class="field">
                  <label>Apellido Materno</label>
                  <input
                    v-model="formTeacher.apellidoMaterno"
                    type="text"
                    maxlength="80"
                    placeholder="Segundo apellido (opcional)"
                    @input="filterNameInput($event, formTeacher, 'apellidoMaterno')"
                  />
                </div>
              </div>

              <div class="form-grid-3">
                <!-- Identificación Docente Autogenerada e Inmutable -->
                <div class="field">
                  <div class="field-label-row">
                    <label>Clave Docente</label>
                    <span class="badge-autogen">
                      <Sparkles :size="12" /> Automática
                    </span>
                  </div>
                  <input
                    type="text"
                    disabled
                    readonly
                    :value="formTeacher.codigo || calculateNextDocenteCodigo(docentes)"
                    class="input-readonly"
                  />
                </div>

                <div class="field">
                  <label>Especialidad Cultural *</label>
                  <select
                    v-model="formTeacher.especialidad"
                    :class="{ 'has-error': errors.especialidad }"
                    @change="delete errors.especialidad"
                  >
                    <option value="" disabled>-- Seleccionar Especialidad --</option>
                    <option
                      v-if="formTeacher.especialidad && !especialidadesList.includes(formTeacher.especialidad)"
                      :value="formTeacher.especialidad"
                    >
                      {{ formTeacher.especialidad }}
                    </option>
                    <option
                      v-for="esp in especialidadesList"
                      :key="esp"
                      :value="esp"
                    >
                      {{ esp }}
                    </option>
                  </select>
                  <span v-if="errors.especialidad" class="error-text">{{ errors.especialidad }}</span>
                </div>

                <div class="field">
                  <label>Fecha de Nacimiento *</label>
                  <input
                    v-model="formTeacher.fechaNacimiento"
                    type="date"
                    :max="todayDate"
                    min="1920-01-01"
                    :class="{ 'has-error': errors.fechaNacimiento }"
                    @change="delete errors.fechaNacimiento"
                  />
                  <span v-if="errors.fechaNacimiento" class="error-text">{{ errors.fechaNacimiento }}</span>
                </div>
              </div>

              <div class="form-grid-3">
                <div class="field">
                  <label>Correo Electrónico *</label>
                  <input
                    v-model="formTeacher.correo"
                    type="email"
                    maxlength="160"
                    placeholder="docente@ejemplo.com"
                    :class="{ 'has-error': errors.correo }"
                    @input="delete errors.correo"
                  />
                  <span v-if="errors.correo" class="error-text">{{ errors.correo }}</span>
                </div>

                <div class="field">
                  <label>Teléfono (10 dígitos) *</label>
                  <input
                    v-model="formTeacher.telefono"
                    type="tel"
                    maxlength="10"
                    placeholder="10 dígitos numéricos"
                    :class="{ 'has-error': errors.telefono }"
                    @input="filterPhoneInput($event, formTeacher)"
                  />
                  <span v-if="errors.telefono" class="error-text">{{ errors.telefono }}</span>
                </div>

                <div class="field">
                  <label>Dirección / Domicilio *</label>
                  <input
                    v-model="formTeacher.direccion"
                    type="text"
                    maxlength="255"
                    placeholder="Calle, número, colonia, municipio..."
                    :class="{ 'has-error': errors.direccion }"
                    @input="delete errors.direccion"
                  />
                  <span v-if="errors.direccion" class="error-text">{{ errors.direccion }}</span>
                </div>
              </div>

              <!-- SECCIÓN DE ACCESO DE USUARIO EN LA PARTE DE ABAJO -->
              <div class="user-account-box-section">
                <div class="account-box-header">
                  <div class="account-box-title">
                    <Key :size="16" />
                    <strong>Cuenta de Acceso al Sistema</strong>
                  </div>
                  <span class="account-box-sub">Se creará el usuario de una vez junto con el docente</span>
                </div>

                <div class="form-grid-3">
                  <div class="field">
                    <label>Rol de Acceso Asignado</label>
                    <div class="readonly-badge-box">
                      <span class="user-matricula-text">DOCENTE</span>
                      <span class="badge-role-tag">Rol Predefinido</span>
                    </div>
                  </div>

                  <div class="field">
                    <label>Nombre de Usuario *</label>
                    <input
                      :value="formUser.nombreUsuario"
                      type="text"
                      maxlength="80"
                      placeholder="ej. docente.nombre.apellido"
                      :class="{ 'has-error': errors.nombreUsuario }"
                      @input="filterUsernameInput"
                    />
                    <span v-if="errors.nombreUsuario" class="error-text">{{ errors.nombreUsuario }}</span>
                  </div>

                  <div class="field">
                    <label>Contraseña * (Mín. 8 caract.)</label>
                    <input
                      v-model="formUser.password"
                      type="password"
                      placeholder="••••••••"
                      :class="{ 'has-error': errors.password }"
                    />
                    <span v-if="errors.password" class="error-text">{{ errors.password }}</span>
                  </div>
                </div>
              </div>
            </div>

            <!-- 3. REGISTRO DIRECTO PARA ADMIN -->
            <div
              v-else-if="userCreationType === 'admin'"
              class="admin-person-section"
            >
              <!-- Fotografía -->
              <div class="student-photo-section">
                <div class="photo-avatar-box">
                  <img
                    v-if="formAdminPerson.fotoUrl"
                    :src="resolveMediaUrl(formAdminPerson.fotoUrl)"
                    alt="Foto del usuario"
                    class="photo-preview-img"
                  />
                  <div v-else class="photo-placeholder">
                    <User :size="32" />
                    <span>Sin foto</span>
                  </div>
                </div>

                <div class="photo-info-box">
                  <div class="photo-title">Fotografía del Usuario</div>
                  <p class="photo-desc">
                    Captura con la cámara web o del celular para identificación oficial.
                  </p>
                  <div class="photo-action-buttons">
                    <button
                      type="button"
                      class="btn-photo-capture"
                      @click="emit('open-camera')"
                    >
                      <Camera :size="15" />
                      <span>{{ formAdminPerson.fotoUrl ? 'Cambiar / Tomar Nueva Foto' : 'Tomar Foto con Cámara' }}</span>
                    </button>

                    <button
                      v-if="formAdminPerson.fotoUrl"
                      type="button"
                      class="btn-photo-remove"
                      title="Quitar foto"
                      @click="formAdminPerson.fotoUrl = ''; emit('clear-photo')"
                    >
                      <Trash2 :size="14" />
                      <span>Quitar</span>
                    </button>
                  </div>
                </div>
              </div>

              <div class="form-grid-3">
                <div class="field">
                  <label>Nombre(s) *</label>
                  <input
                    v-model="formAdminPerson.nombre"
                    type="text"
                    maxlength="80"
                    placeholder="Nombre(s)"
                    :class="{ 'has-error': errors.adminNombre }"
                    @input="onAdminPersonNameInput"
                  />
                  <span v-if="errors.adminNombre" class="error-text">{{ errors.adminNombre }}</span>
                </div>
                <div class="field">
                  <label>Apellido Paterno *</label>
                  <input
                    v-model="formAdminPerson.apellidoPaterno"
                    type="text"
                    maxlength="80"
                    placeholder="Primer apellido"
                    :class="{ 'has-error': errors.adminApellidoPaterno }"
                    @input="onAdminPersonNameInput"
                  />
                  <span v-if="errors.adminApellidoPaterno" class="error-text">{{ errors.adminApellidoPaterno }}</span>
                </div>
                <div class="field">
                  <label>Apellido Materno</label>
                  <input
                    v-model="formAdminPerson.apellidoMaterno"
                    type="text"
                    maxlength="80"
                    placeholder="Segundo apellido (opcional)"
                  />
                </div>
              </div>

              <div class="form-grid-2">
                <div class="field">
                  <label>Teléfono (10 dígitos)</label>
                  <input
                    v-model="formAdminPerson.telefono"
                    type="tel"
                    maxlength="10"
                    placeholder="10 dígitos numéricos"
                  />
                </div>
                <div class="field">
                  <label>Correo Electrónico</label>
                  <input
                    v-model="formAdminPerson.correo"
                    type="email"
                    maxlength="160"
                    placeholder="usuario@casacultura.gob.mx"
                  />
                </div>
              </div>

              <!-- ROL Y USUARIO PARA ADMIN / DOCENTE -->
              <div class="form-grid-3">
                <div class="field">
                  <label>Rol Asignado *</label>
                  <select
                    v-model="formUser.rolId"
                    :class="{ 'has-error': errors.rolId }"
                    :disabled="availableRoles.length <= 1"
                  >
                    <option value="" disabled>Selecciona un rol</option>
                    <option
                      v-for="r in availableRoles"
                      :key="r.id"
                      :value="r.id"
                    >
                      {{ r.nombre }}
                    </option>
                  </select>
                  <span v-if="errors.rolId" class="error-text">{{ errors.rolId }}</span>
                </div>

                <div class="field">
                  <label>Nombre de Usuario *</label>
                  <input
                    :value="formUser.nombreUsuario"
                    type="text"
                    maxlength="80"
                    placeholder="ej. roberto.gomez"
                    :class="{ 'has-error': errors.nombreUsuario }"
                    @input="filterUsernameInput"
                  />
                  <span v-if="errors.nombreUsuario" class="error-text">{{ errors.nombreUsuario }}</span>
                </div>

                <div class="field">
                  <label>Contraseña * (Mín. 8 caract.)</label>
                  <input
                    v-model="formUser.password"
                    type="password"
                    placeholder="••••••••"
                    :class="{ 'has-error': errors.password }"
                  />
                  <span v-if="errors.password" class="error-text">{{ errors.password }}</span>
                </div>
              </div>
            </div>

            <!-- 3. VINCULAR REGISTRO EXISTENTE -->
            <div
              v-else
              class="existing-person-section"
            >
              <div v-if="selectedPerson" class="selected-person-card">
                <div class="person-avatar">
                  <img
                    v-if="selectedPerson.fotoUrl"
                    :src="selectedPerson.fotoUrl"
                    alt="Foto"
                    class="avatar-img-table"
                  />
                  <span v-else>{{ selectedPerson.nombreCompleto.charAt(0) }}</span>
                </div>
                <div class="selected-person-info">
                  <div class="name-row">
                    <strong>{{ selectedPerson.nombreCompleto }}</strong>
                    <span class="tag-badge" :class="selectedPerson.tipo === 'ALUMNO' ? 'tag-student' : 'tag-teacher'">
                      {{ selectedPerson.tipo }}
                    </span>
                  </div>
                  <small>{{ selectedPerson.detalle }} &bull; {{ selectedPerson.correo }}</small>
                </div>
                <button
                  type="button"
                  class="btn-remove-selected"
                  title="Cambiar persona"
                  @click="clearSelectedPerson"
                >
                  <X :size="16" />
                </button>
              </div>

              <div v-else class="person-picker-box">
                <div class="picker-search-bar">
                  <div class="search-wrapper">
                    <Search :size="14" class="search-icon" />
                    <input
                      v-model="personSearch"
                      type="text"
                      placeholder="Buscar persona por nombre, matrícula o correo..."
                      class="picker-search-input"
                    />
                  </div>
                  <div v-if="categoryFilter === 'ALL'" class="filter-tabs">
                    <button
                      type="button"
                      class="tab-btn"
                      :class="{ active: personTypeFilter === 'ALL' }"
                      @click="personTypeFilter = 'ALL'"
                    >
                      Todos
                    </button>
                    <button
                      type="button"
                      class="tab-btn"
                      :class="{ active: personTypeFilter === 'ALUMNO' }"
                      @click="personTypeFilter = 'ALUMNO'"
                    >
                      Alumnos
                    </button>
                    <button
                      type="button"
                      class="tab-btn"
                      :class="{ active: personTypeFilter === 'DOCENTE' }"
                      @click="personTypeFilter = 'DOCENTE'"
                    >
                      Docentes
                    </button>
                  </div>
                </div>

                <div class="picker-results-list">
                  <div
                    v-for="p in filteredPersons"
                    :key="`${p.tipo}-${p.id}`"
                    class="picker-item"
                    @click="selectPersonForUser(p)"
                  >
                    <div class="person-avatar small">
                      <img
                        v-if="p.fotoUrl"
                        :src="p.fotoUrl"
                        alt="Foto"
                        class="avatar-img-table"
                      />
                      <span v-else>{{ p.nombreCompleto.charAt(0) }}</span>
                    </div>
                    <div class="picker-item-info">
                      <div class="name-row">
                        <strong>{{ p.nombreCompleto }}</strong>
                        <span class="tag-badge" :class="p.tipo === 'ALUMNO' ? 'tag-student' : 'tag-teacher'">{{ p.tipo }}</span>
                      </div>
                      <small>{{ p.detalle }} &bull; {{ p.correo }}</small>
                    </div>
                    <Check :size="16" class="picker-select-icon" />
                  </div>
                  <div v-if="filteredPersons.length === 0" class="picker-no-results">
                    <AlertCircle :size="16" /> No se encontraron personas disponibles sin usuario.
                  </div>
                </div>
              </div>
              <span v-if="errors.personaId" class="error-text">{{ errors.personaId }}</span>

              <!-- ROL Y CONTRASEÑA PARA EXISTENTE -->
              <div class="form-grid-3">
                <div class="field">
                  <label>Rol Asignado *</label>
                  <select
                    v-model="formUser.rolId"
                    :class="{ 'has-error': errors.rolId }"
                    :disabled="availableRoles.length <= 1 || !!selectedPerson"
                  >
                    <option value="" disabled>Selecciona un rol</option>
                    <option
                      v-for="r in availableRoles"
                      :key="r.id"
                      :value="r.id"
                    >
                      {{ r.nombre }}
                    </option>
                  </select>
                  <span v-if="errors.rolId" class="error-text">{{ errors.rolId }}</span>
                </div>

                <div class="field">
                  <label>Nombre de Usuario *</label>
                  <div v-if="selectedPerson" class="readonly-badge-box">
                    <span class="user-matricula-text">{{ formUser.nombreUsuario }}</span>
                    <span class="badge-role-tag">{{ selectedPerson.tipo === 'ALUMNO' ? 'Matrícula' : 'Docente' }}</span>
                  </div>
                  <input
                    v-else
                    :value="formUser.nombreUsuario"
                    type="text"
                    maxlength="80"
                    placeholder="ej. roberto.gomez"
                    :class="{ 'has-error': errors.nombreUsuario }"
                    @input="filterUsernameInput"
                  />
                  <span v-if="errors.nombreUsuario" class="error-text">{{ errors.nombreUsuario }}</span>
                </div>

                <div class="field">
                  <label>Contraseña * (Mín. 8 caract.)</label>
                  <input
                    v-model="formUser.password"
                    type="password"
                    placeholder="••••••••"
                    :class="{ 'has-error': errors.password }"
                  />
                  <span v-if="errors.password" class="error-text">{{ errors.password }}</span>
                </div>
              </div>
            </div>
          </template>
        </div>

        <div class="modal-footer">
          <button
            type="button"
            class="btn-cancel"
            @click="handleCloseAttempt"
          >
            Cancelar
          </button>
          <button
            type="submit"
            class="btn-primary"
            :disabled="isSaving"
          >
            {{ isSaving ? 'Guardando...' : (mode === 'edit' ? 'Guardar Cambios' : (isStudentCreation ? 'Crear Alumno y Usuario' : 'Crear Usuario')) }}
          </button>
        </div>
      </form>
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
  z-index: 1050;
  padding: 16px;
  overscroll-behavior: contain;
}

.modal-card {
  background: #ffffff;
  border-radius: 16px;
  width: 100%;
  max-width: 920px;
  max-height: 90vh;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  box-shadow: 0 20px 25px -5px rgba(0, 0, 0, 0.1), 0 10px 10px -5px rgba(0, 0, 0, 0.04);
}

.modal-card > form {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.modal-header {
  padding: 18px 24px;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.modal-header h3 {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
  color: #1e293b;
}

.modal-close {
  background: none;
  border: none;
  color: #64748b;
  cursor: pointer;
  padding: 4px;
  border-radius: 6px;
  transition: background-color 150ms ease-out, color 150ms ease-out;
}

.modal-close:hover {
  background: #f1f5f9;
  color: #0f172a;
}

.modal-body {
  flex: 1;
  min-height: 0;
  padding: 22px 26px;
  overflow-y: auto;
  overflow-x: hidden;
  overscroll-behavior: contain;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.modal-footer {
  padding: 16px 24px;
  border-top: 1px solid #e2e8f0;
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}

.btn-cancel {
  padding: 9px 18px;
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #475569;
  font-size: 14px;
  font-weight: 500;
  border-radius: 8px;
  cursor: pointer;
}

.btn-cancel:hover {
  background: #f8fafc;
}

.btn-primary {
  padding: 9px 20px;
  background: #4051a3;
  color: #ffffff;
  font-size: 14px;
  font-weight: 600;
  border: none;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.2s;
}

.btn-primary:hover:not(:disabled) {
  background: #334182;
}

.btn-primary:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.readonly-user-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  margin-bottom: 4px;
}

.user-badge-display {
  display: flex;
  align-items: center;
  gap: 8px;
}

.user-badge-label {
  font-size: 12.5px;
  color: #64748b;
}

.user-badge-value {
  font-size: 14px;
  color: #1e293b;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.lock-indicator {
  font-size: 11px;
  color: #4338ca;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  background: #eef2ff;
  border: 1px solid #c7d2fe;
  padding: 2px 8px;
  border-radius: 6px;
}

.readonly-badge-box {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 9px 12px;
  background: #f8fafc;
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  height: 40px;
  box-sizing: border-box;
}

.user-matricula-text {
  font-size: 13.5px;
  font-weight: 700;
  color: #1e293b;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.badge-role-tag {
  font-size: 10.5px;
  font-weight: 600;
  color: #4338ca;
  background: #eef2ff;
  border: 1px solid #c7d2fe;
  padding: 1px 6px;
  border-radius: 4px;
}

.input-readonly {
  background-color: #f1f5f9 !important;
  color: #64748b !important;
  cursor: not-allowed !important;
  border-color: #cbd5e1 !important;
}

.badge-autogen {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  font-size: 11px;
  font-weight: 600;
  color: #047857;
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
  padding: 1px 7px;
  border-radius: 12px;
}

.field-label-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.student-registration-section {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.admin-person-section {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.form-grid-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.form-grid-3 {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.field label {
  font-size: 13px;
  font-weight: 600;
  color: #334155;
}

.field input,
.field select {
  width: 100%;
  max-width: 100%;
  min-width: 0;
  padding: 9px 12px;
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  font-size: 14px;
  color: #1e293b;
  background: #ffffff;
  outline: none;
  transition: border-color 0.2s;
  height: 40px;
  box-sizing: border-box;
}

.field input:focus,
.field select:focus {
  border-color: #4051a3;
  box-shadow: 0 0 0 3px rgba(64, 81, 163, 0.1);
}

.field input.has-error,
.field select.has-error {
  border-color: #ef4444;
}

.field input:disabled,
.field select:disabled {
  background: #f1f5f9;
  color: #94a3b8;
  cursor: not-allowed;
}

.error-text {
  font-size: 12px;
  color: #ef4444;
}

.field-hint {
  font-size: 11.5px;
  color: #64748b;
  line-height: 1.4;
}

/* User Account Box (en la parte de abajo de registro de alumno) */
.user-account-box-section {
  background: #f8fafc;
  border: 1.5px solid #c7d2fe;
  border-radius: 10px;
  padding: 16px;
  margin-top: 6px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.account-box-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid #e2e8f0;
  padding-bottom: 8px;
}

.account-box-title {
  display: flex;
  align-items: center;
  gap: 8px;
  color: #3730a3;
  font-size: 14px;
}

.account-box-sub {
  font-size: 11.5px;
  color: #64748b;
}

.user-creation-type-toggle {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.type-toggle-btn {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 14px;
  border: 1px solid #e2e8f0;
  background: #f8fafc;
  border-radius: 8px;
  cursor: pointer;
  text-align: left;
  transition: background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.type-toggle-btn.active {
  border-color: #4051a3;
  background: #eef2ff;
  color: #3730a3;
}

.toggle-btn-text strong {
  display: block;
  font-size: 13px;
}

.toggle-btn-text small {
  font-size: 11px;
  color: #64748b;
}

.type-toggle-btn.active .toggle-btn-text small {
  color: #4051a3;
}

.student-photo-section {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 12px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
}

.photo-avatar-box {
  width: 72px;
  height: 72px;
  border-radius: 50%;
  overflow: hidden;
  border: 2px solid #cbd5e1;
  background: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.photo-preview-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.photo-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #94a3b8;
  font-size: 10px;
  gap: 2px;
}

.photo-info-box {
  flex: 1;
}

.photo-title {
  font-size: 13px;
  font-weight: 600;
  color: #1e293b;
  margin-bottom: 2px;
}

.photo-desc {
  font-size: 11.5px;
  color: #64748b;
  margin: 0 0 8px 0;
}

.photo-action-buttons {
  display: flex;
  gap: 8px;
}

.btn-photo-capture {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  font-size: 12px;
  font-weight: 500;
  background: #ffffff;
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  color: #334155;
  cursor: pointer;
  transition: background-color 150ms ease-out, border-color 150ms ease-out;
}

.btn-photo-capture:hover {
  background: #f1f5f9;
  border-color: #94a3b8;
}

.btn-photo-remove {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 10px;
  font-size: 12px;
  font-weight: 500;
  background: #fff1f2;
  border: 1px solid #fecdd3;
  border-radius: 6px;
  color: #e11d48;
  cursor: pointer;
}

.btn-photo-remove:hover {
  background: #ffe4e6;
}

.existing-person-section {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.selected-person-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 14px;
  background: #f0fdf4;
  border: 1px solid #bbf7d0;
  border-radius: 8px;
}

.person-avatar {
  width: 38px;
  height: 38px;
  border-radius: 50%;
  background: #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  color: #475569;
  overflow: hidden;
}

.person-avatar.small {
  width: 32px;
  height: 32px;
  font-size: 12px;
}

.avatar-img-table {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.selected-person-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.selected-person-info strong {
  font-size: 13.5px;
  color: #1e293b;
}

.selected-person-info small {
  font-size: 11.5px;
  color: #64748b;
}

.name-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.tag-badge {
  font-size: 10px;
  font-weight: 600;
  padding: 1px 6px;
  border-radius: 4px;
}

.tag-student {
  background: #e0f2fe;
  color: #0369a1;
}

.tag-teacher {
  background: #fef3c7;
  color: #b45309;
}

.btn-remove-selected {
  background: none;
  border: none;
  color: #94a3b8;
  cursor: pointer;
  padding: 4px;
  border-radius: 4px;
}

.btn-remove-selected:hover {
  color: #ef4444;
  background: #fee2e2;
}

.person-picker-box {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  overflow: hidden;
  background: #ffffff;
}

.picker-search-bar {
  padding: 8px 10px;
  background: #f8fafc;
  border-bottom: 1px solid #e2e8f0;
  display: flex;
  gap: 8px;
  align-items: center;
}

.search-wrapper {
  position: relative;
  flex: 1;
  display: flex;
  align-items: center;
}

.search-icon {
  position: absolute;
  left: 9px;
  color: #94a3b8;
}

.picker-search-input {
  width: 100%;
  padding: 6px 10px 6px 28px !important;
  font-size: 12.5px !important;
  height: 32px !important;
}

.filter-tabs {
  display: flex;
  gap: 4px;
}

.tab-btn {
  padding: 4px 8px;
  font-size: 11px;
  font-weight: 600;
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #64748b;
  border-radius: 4px;
  cursor: pointer;
}

.tab-btn.active {
  background: #4051a3;
  color: #ffffff;
  border-color: #4051a3;
}

.picker-results-list {
  max-height: 180px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
}

.picker-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border-bottom: 1px solid #f1f5f9;
  cursor: pointer;
  transition: background 0.15s;
}

.picker-item:hover {
  background: #f8fafc;
}

.picker-item-info {
  flex: 1;
}

.picker-item-info small {
  font-size: 11px;
  color: #64748b;
}

.picker-select-icon {
  color: #cbd5e1;
}

.picker-item:hover .picker-select-icon {
  color: #4051a3;
}

.picker-no-results {
  padding: 16px;
  font-size: 12px;
  color: #64748b;
  text-align: center;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
}

@media (max-width: 900px) {
  .form-grid-3 {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .modal-card {
    max-width: 96vw;
    max-height: 92vh;
  }

  .modal-header,
  .modal-footer {
    padding: 14px 16px;
  }

  .modal-body {
    padding: 16px;
  }

  .form-grid-2,
  .form-grid-3,
  .user-creation-type-toggle {
    grid-template-columns: 1fr;
  }

  .readonly-user-banner,
  .account-box-header,
  .student-photo-section,
  .picker-search-bar,
  .photo-action-buttons {
    flex-wrap: wrap;
  }
}
</style>
