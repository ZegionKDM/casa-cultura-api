<script setup>
import { ref, computed, onMounted } from 'vue'
import { useUnsavedChangesModal } from '../../../composables/useUnsavedChangesModal.js'
import {
  Settings,
  Building,
  KeyRound,
  Eye,
  EyeOff,
  Save,
  CheckCircle2,
  AlertTriangle,
  Loader2,
  Edit2,
  Calendar,
  Phone,
  Mail,
  MapPin,
  UserCheck,
  Clock,
  X,
  Palette,
  Check
} from 'lucide-vue-next'
import { useAdminData } from '../../admin/composables/useAdminData.js'
import { useRealtimeSync } from '../../../composables/useRealtimeSync.js'
import { useTheme } from '../../../composables/useTheme.js'
import { getAutoCicloActivo } from '../../../utils/academicCycle.js'
import {
  getInstitutionConfig,
  updateInstitutionConfig,
  changeMyPassword
} from '../../../services/superAdminService.js'
import EmailTemplateConfigSection from '../../configuracion/components/EmailTemplateConfigSection.vue'
import PwaInstallButton from '../../../components/common/PwaInstallButton.vue'

const { showToast } = useAdminData()
const { subscribe: subscribeRealtime } = useRealtimeSync()
const { themes, currentTheme, applyTheme } = useTheme()

const isSuperAdmin = computed(() => {
  if (typeof window === 'undefined') return false
  try {
    const raw =
      window.localStorage?.getItem?.('casa-cultura-user') ||
      window.sessionStorage?.getItem?.('casa-cultura-user')
    if (!raw) return false
    const parsed = JSON.parse(raw)
    return String(parsed?.rol || '').replace(/^ROLE_/, '').toUpperCase() === 'SUPER_ADMIN'
  } catch {
    return false
  }
})

function selectTheme(themeId) {
  applyTheme(themeId)
  const found = themes.find(t => t.id === themeId)
  showToast(`Tema visual cambiado a: ${found ? found.name : themeId}`, 'success')
}


// --- INSTITUTION DATA ---
const institution = ref({
  nombreInstitucion: 'Casa de la Cultura del H. Ayuntamiento de la Heroica Ciudad de Tlaxiaco',
  nombreCorto: 'Casa de la Cultura de Tlaxiaco',
  direccion: 'Fray Lucero #1, Barrio San Diego, Heroica Ciudad de Tlaxiaco, Oax.',
  telefono: '953 552 0214',
  correo: 'casacultura@tlaxiaco.gob.mx',
  director: 'Dirección de Cultura y Recreación',
  horarioAtencion: 'Lunes a Viernes de 8:00 AM a 6:00 PM, Sábados de 9:00 AM a 2:00 PM',
  cicloActivo: getAutoCicloActivo()
})

const isLoadingInstitution = ref(false)
const showInstitutionModal = ref(false)
const isSavingInstitution = ref(false)
const editInstitutionForm = ref({ ...institution.value })

async function loadInstitutionData() {
  isLoadingInstitution.value = true
  try {
    const res = await getInstitutionConfig()
    const data = res?.data || res
    if (data) {
      institution.value = {
        nombreInstitucion: data.nombreInstitucion || institution.value.nombreInstitucion,
        nombreCorto: data.nombreCorto || institution.value.nombreCorto,
        direccion: data.direccion || institution.value.direccion,
        telefono: data.telefono || institution.value.telefono,
        correo: data.correo || institution.value.correo,
        director: data.director || institution.value.director,
        horarioAtencion: data.horarioAtencion || institution.value.horarioAtencion,
        cicloActivo: data.cicloActivo || getAutoCicloActivo()
      }
    }
  } catch (err) {
    console.error('Error cargando configuración institucional', err)
  } finally {
    isLoadingInstitution.value = false
  }
}

function openEditInstitutionModal() {
  editInstitutionForm.value = { ...institution.value, cicloActivo: getAutoCicloActivo() }
  showInstitutionModal.value = true
}

function isInstitutionFormDirty() {
  const cur = editInstitutionForm.value || {}
  const init = institution.value || {}
  return (
    cur.nombreInstitucion !== init.nombreInstitucion ||
    cur.nombreCorto !== init.nombreCorto ||
    cur.cicloActivo !== init.cicloActivo ||
    cur.direccion !== init.direccion ||
    cur.telefono !== init.telefono ||
    cur.correo !== init.correo ||
    cur.director !== init.director ||
    cur.horarioAtencion !== init.horarioAtencion
  )
}

const {
  handleBackdropMouseDown: handleInstBackdropMouseDown,
  handleBackdropMouseUp: handleInstBackdropMouseUp,
  handleCloseAttempt: handleInstCloseAttempt
} = useUnsavedChangesModal(
  isInstitutionFormDirty,
  () => { showInstitutionModal.value = false }
)

async function handleSaveInstitution() {
  if (!editInstitutionForm.value.nombreInstitucion?.trim()) {
    showToast('El nombre de la institución es obligatorio', 'warning')
    return
  }

  isSavingInstitution.value = true
  try {
    const res = await updateInstitutionConfig(editInstitutionForm.value)
    const updated = res?.data || res
    if (updated) {
      institution.value = { ...editInstitutionForm.value }
    }
    showToast('Información institucional actualizada exitosamente.', 'success')
    showInstitutionModal.value = false
  } catch (err) {
    showToast(err.message || 'Error al actualizar los datos de la institución', 'error')
  } finally {
    isSavingInstitution.value = false
  }
}

// --- PASSWORD CHANGE ---
const passwordForm = ref({
  passwordActual: '',
  passwordNueva: '',
  passwordConfirmar: ''
})

const showPasswordActual = ref(false)
const showPasswordNueva = ref(false)
const showPasswordConfirmar = ref(false)
const isSavingPassword = ref(false)
const passwordErrorMessage = ref('')
const passwordSuccessMessage = ref('')

async function handleChangePassword() {
  passwordErrorMessage.value = ''
  passwordSuccessMessage.value = ''

  if (!passwordForm.value.passwordActual) {
    passwordErrorMessage.value = 'Debes ingresar tu contraseña original / actual.'
    return
  }
  if (!passwordForm.value.passwordNueva || passwordForm.value.passwordNueva.length < 8) {
    passwordErrorMessage.value = 'La nueva contraseña debe tener al menos 8 caracteres.'
    return
  }
  if (passwordForm.value.passwordNueva !== passwordForm.value.passwordConfirmar) {
    passwordErrorMessage.value = 'La nueva contraseña y su confirmación no coinciden.'
    return
  }
  if (passwordForm.value.passwordActual === passwordForm.value.passwordNueva) {
    passwordErrorMessage.value = 'La nueva contraseña debe ser diferente a la contraseña actual.'
    return
  }

  isSavingPassword.value = true
  try {
    await changeMyPassword(passwordForm.value.passwordActual, passwordForm.value.passwordNueva)
    passwordSuccessMessage.value = '¡Contraseña actualizada con éxito! Utiliza tu nueva clave en tu próximo inicio de sesión.'
    showToast('Contraseña actualizada correctamente.', 'success')
    passwordForm.value = {
      passwordActual: '',
      passwordNueva: '',
      passwordConfirmar: ''
    }
  } catch (err) {
    const msg = err.message || 'Error al cambiar la contraseña'
    if (msg.toLowerCase().includes('actual') || msg.toLowerCase().includes('incorrecta')) {
      passwordErrorMessage.value = 'La contraseña original / actual ingresada es incorrecta.'
    } else {
      passwordErrorMessage.value = msg
    }
    showToast(passwordErrorMessage.value, 'error')
  } finally {
    isSavingPassword.value = false
  }
}

onMounted(() => {
  loadInstitutionData()
  subscribeRealtime(
    () => {
      if (!showInstitutionModal.value) {
        loadInstitutionData()
      }
    },
    { modules: ['PLANTILLAS'], debounceMs: 300, deferWhenModalOpen: true }
  )
})
</script>

<template>
  <div class="feature-view">
    <!-- Header Row -->
    <div class="page-title">
      <div class="title-with-icon">
        <div class="title-icon">
          <Settings :size="24" :stroke-width="2" />
        </div>
        <div>
          <h1>Configuración</h1>
          <p v-if="isSuperAdmin">
            Gestión de datos institucionales, apariencia visual, correos electrónicos y seguridad de tu cuenta
          </p>
          <p v-else>
            Gestión de datos institucionales, apariencia visual y seguridad de tu cuenta
          </p>
        </div>
      </div>
    </div>

    <!-- MAIN GRID: Datos Institucionales & Cambio de Contraseña -->
    <div class="config-layout-grid">
      <!-- PANEL 1: DATOS DE LA INSTITUCIÓN -->
      <section class="config-card">
        <div class="card-head">
          <div class="head-left">
            <div class="icon-circle">
              <Building :size="22" />
            </div>
            <div>
              <h2>Datos de la Institución</h2>
              <p>Información oficial para membresías, credenciales y recibos</p>
            </div>
          </div>
          <button
            type="button"
            class="edit-btn"
            :disabled="isLoadingInstitution"
            @click="openEditInstitutionModal"
          >
            <Edit2 :size="16" />
            <span>Editar Información</span>
          </button>
        </div>

        <div v-if="isLoadingInstitution" class="loading-state">
          <Loader2 :size="24" class="spin" />
          <span>Cargando datos institucionales...</span>
        </div>

        <div v-else class="info-list">
          <div class="info-item full">
            <span class="label">Razón Social / Nombre Completo:</span>
            <strong class="value">{{ institution.nombreInstitucion }}</strong>
          </div>

          <div class="info-row-2col">
            <div class="info-item">
              <span class="label">Nombre Corto:</span>
              <strong class="value">{{ institution.nombreCorto }}</strong>
            </div>

            <div class="info-item">
              <span class="label">Ciclo Escolar Activo:</span>
              <span class="cycle-badge">
                <Calendar :size="14" />
                Ciclo {{ institution.cicloActivo || getAutoCicloActivo() }}
              </span>
              <small class="auto-subtext">Sincronizado automáticamente (Ene-Jun: A / Jul-Dic: B)</small>
            </div>
          </div>

          <div class="info-item full">
            <span class="label">Dirección Oficial:</span>
            <div class="value-with-icon">
              <MapPin :size="16" class="icon-muted" />
              <span>{{ institution.direccion }}</span>
            </div>
          </div>

          <div class="info-row-2col">
            <div class="info-item">
              <span class="label">Teléfono de Atención:</span>
              <div class="value-with-icon">
                <Phone :size="16" class="icon-muted" />
                <span>{{ institution.telefono }}</span>
              </div>
            </div>

            <div class="info-item">
              <span class="label">Correo Electrónico:</span>
              <div class="value-with-icon">
                <Mail :size="16" class="icon-muted" />
                <span>{{ institution.correo }}</span>
              </div>
            </div>
          </div>

          <div class="info-row-2col">
            <div class="info-item">
              <span class="label">Titular o Responsable:</span>
              <div class="value-with-icon">
                <UserCheck :size="16" class="icon-muted" />
                <span>{{ institution.director }}</span>
              </div>
            </div>

            <div class="info-item">
              <span class="label">Horario de Servicio:</span>
              <div class="value-with-icon">
                <Clock :size="16" class="icon-muted" />
                <span>{{ institution.horarioAtencion }}</span>
              </div>
            </div>
          </div>
        </div>
      </section>

      <!-- PANEL 2: CAMBIO DE CONTRASEÑA -->
      <section class="config-card">
        <div class="card-head">
          <div class="head-left">
            <div class="icon-circle accent">
              <KeyRound :size="22" />
            </div>
            <div>
              <h2>Seguridad de Acceso</h2>
              <p>Cambia tu contraseña ingresando tu clave original y confirmándola dos veces</p>
            </div>
          </div>
        </div>

        <form class="password-form" @submit.prevent="handleChangePassword">
          <div v-if="passwordErrorMessage" class="alert-box error">
            <AlertTriangle :size="18" />
            <span>{{ passwordErrorMessage }}</span>
          </div>

          <div v-if="passwordSuccessMessage" class="alert-box success">
            <CheckCircle2 :size="18" />
            <span>{{ passwordSuccessMessage }}</span>
          </div>

          <!-- Contraseña actual -->
          <div class="form-group">
            <label for="pwd-actual">Contraseña original / actual:</label>
            <div class="input-password-wrapper">
              <input
                id="pwd-actual"
                v-model="passwordForm.passwordActual"
                :type="showPasswordActual ? 'text' : 'password'"
                placeholder="Ingresa tu contraseña actual"
                required
                autocomplete="current-password"
                class="form-control"
              />
              <button
                type="button"
                class="toggle-eye-btn"
                tabindex="-1"
                @click="showPasswordActual = !showPasswordActual"
              >
                <EyeOff v-if="showPasswordActual" :size="18" />
                <Eye v-else :size="18" />
              </button>
            </div>
          </div>

          <!-- Nueva contraseña -->
          <div class="form-group">
            <label for="pwd-nueva">Nueva contraseña (mínimo 8 caracteres):</label>
            <div class="input-password-wrapper">
              <input
                id="pwd-nueva"
                v-model="passwordForm.passwordNueva"
                :type="showPasswordNueva ? 'text' : 'password'"
                placeholder="Escribe la nueva contraseña"
                required
                minlength="8"
                autocomplete="new-password"
                class="form-control"
              />
              <button
                type="button"
                class="toggle-eye-btn"
                tabindex="-1"
                @click="showPasswordNueva = !showPasswordNueva"
              >
                <EyeOff v-if="showPasswordNueva" :size="18" />
                <Eye v-else :size="18" />
              </button>
            </div>
            <small class="hint-text">Utiliza una combinación segura de letras, números o símbolos.</small>
          </div>

          <!-- Confirmar nueva contraseña -->
          <div class="form-group">
            <label for="pwd-confirmar">Confirmar nueva contraseña:</label>
            <div class="input-password-wrapper">
              <input
                id="pwd-confirmar"
                v-model="passwordForm.passwordConfirmar"
                :type="showPasswordConfirmar ? 'text' : 'password'"
                placeholder="Vuelve a escribir la nueva contraseña"
                required
                autocomplete="new-password"
                class="form-control"
                :class="{
                  'input-match': passwordForm.passwordNueva && passwordForm.passwordConfirmar && passwordForm.passwordNueva === passwordForm.passwordConfirmar,
                  'input-mismatch': passwordForm.passwordConfirmar && passwordForm.passwordNueva !== passwordForm.passwordConfirmar
                }"
              />
              <button
                type="button"
                class="toggle-eye-btn"
                tabindex="-1"
                @click="showPasswordConfirmar = !showPasswordConfirmar"
              >
                <EyeOff v-if="showPasswordConfirmar" :size="18" />
                <Eye v-else :size="18" />
              </button>
            </div>

            <!-- Indicador en vivo de coincidencia -->
            <div v-if="passwordForm.passwordConfirmar" class="match-indicator">
              <span v-if="passwordForm.passwordNueva === passwordForm.passwordConfirmar" class="text-success">
                <CheckCircle2 :size="14" /> Las contraseñas coinciden correctamente
              </span>
              <span v-else class="text-danger">
                <AlertTriangle :size="14" /> Las contraseñas no coinciden
              </span>
            </div>
          </div>

          <!-- Botón de guardar contraseña -->
          <div class="form-actions-bar">
            <button
              type="submit"
              class="primary-btn-action"
              :disabled="isSavingPassword || !passwordForm.passwordActual || !passwordForm.passwordNueva || passwordForm.passwordNueva !== passwordForm.passwordConfirmar"
            >
              <Loader2 v-if="isSavingPassword" :size="17" class="spin" />
              <Save v-else :size="17" />
              <span>{{ isSavingPassword ? 'Actualizando...' : 'Actualizar Contraseña' }}</span>
            </button>
          </div>
        </form>
      </section>
    </div>

    <!-- SECCIÓN 3: PERSONALIZACIÓN Y APARIENCIA VISUAL -->
    <section class="config-card theme-section" style="margin-top: 24px;">
      <div class="card-head">
        <div class="head-left">
          <div class="icon-circle" style="background: #fef3c7; color: #d97706;">
            <Palette :size="22" />
          </div>
          <div>
            <h2>Personalización de Tema y Color</h2>
            <p>Selecciona el estilo visual que prefieras para toda la plataforma (Predeterminado, Modo Claro, Modo Oscuro o Salmón)</p>
          </div>
        </div>
      </div>

      <div class="themes-grid">
        <div
          v-for="t in themes"
          :key="t.id"
          class="theme-card"
          :class="{ active: currentTheme === t.id }"
          @click="selectTheme(t.id)"
        >
          <div class="theme-preview-box" :style="{ background: t.bgPreview }">
            <div class="preview-sidebar" :style="{ background: t.sidebarBg }"></div>
            <div class="preview-content">
              <div class="preview-header" :style="{ background: t.headerBg }">
                <span class="preview-dot" :style="{ background: t.primaryColor }"></span>
              </div>
              <div class="preview-body">
                <div class="preview-bar" :style="{ background: t.primaryColor }"></div>
                <div class="preview-line"></div>
                <div class="preview-line short"></div>
              </div>
            </div>
          </div>

          <div class="theme-card-info">
            <div class="theme-card-title-row">
              <strong>{{ t.name }}</strong>
              <span v-if="currentTheme === t.id" class="active-pill">
                <Check :size="12" /> Activo
              </span>
            </div>
            <p>{{ t.subtitle }}</p>
          </div>
        </div>
      </div>
    </section>

    <!-- SECCIÓN 4: PERSONALIZACIÓN DE CORREOS ELECTRÓNICOS (EXCLUSIVO SUPER ADMIN) -->
    <EmailTemplateConfigSection
      v-if="isSuperAdmin"
      @notify="showToast"
    />

    <!-- SECCIÓN OPCIONAL: INSTALACIÓN PWA (SOLO SI EL NAVEGADOR LO SOPORTA Y NO ESTÁ INSTALADA) -->
    <PwaInstallButton variant="card" style="margin-top: 24px;" />

    <!-- MODAL EDITAR INFORMACIÓN DE LA INSTITUCIÓN -->
    <div
      v-if="showInstitutionModal"
      class="modal-backdrop"
      @mousedown="handleInstBackdropMouseDown"
      @mouseup="handleInstBackdropMouseUp"
    >
      <div class="modal-card">
        <div class="modal-header">
          <div class="modal-title-group">
            <Building :size="22" class="title-icon-svg" />
            <h3>Editar Datos de la Institución</h3>
          </div>
          <button
            type="button"
            class="close-btn"
            @click="handleInstCloseAttempt"
          >
            <X :size="18" />
          </button>
        </div>

        <form class="modal-body-form" @submit.prevent="handleSaveInstitution">
          <div class="form-group">
            <label>Nombre Oficial de la Institución:</label>
            <input
              v-model="editInstitutionForm.nombreInstitucion"
              type="text"
              required
              class="form-control"
              placeholder="Ej. Casa de la Cultura de Tlaxiaco"
            />
          </div>

          <div class="form-row-2">
            <div class="form-group">
              <label>Nombre Corto / Siglas:</label>
              <input
                v-model="editInstitutionForm.nombreCorto"
                type="text"
                class="form-control"
                placeholder="Ej. Casa de la Cultura de Tlaxiaco"
              />
            </div>

            <div class="form-group">
              <div class="label-with-auto">
                <label>Ciclo Escolar Activo:</label>
                <span class="auto-badge" title="Asignado automáticamente según año y semestre">
                  <Calendar :size="12" /> Automático
                </span>
              </div>
              <div class="auto-cycle-input-wrapper">
                <input
                  v-model="editInstitutionForm.cicloActivo"
                  type="text"
                  readonly
                  class="form-control readonly-input"
                  placeholder="Calculado automáticamente"
                />
                <button
                  type="button"
                  class="btn-recalc-cycle"
                  title="Recalcular según año y semestre en curso"
                  @click="editInstitutionForm.cicloActivo = getAutoCicloActivo()"
                >
                  <Clock :size="14" />
                  <span>Sincronizar</span>
                </button>
              </div>
              <small class="field-hint">
                Asignado automáticamente como <strong>Ciclo {{ getAutoCicloActivo() }}</strong> según el calendario oficial (A: Ene-Jun, B: Jul-Dic).
              </small>
            </div>
          </div>

          <div class="form-group">
            <label>Dirección Oficial:</label>
            <input
              v-model="editInstitutionForm.direccion"
              type="text"
              class="form-control"
              placeholder="Calle, número, colonia, municipio, estado"
            />
          </div>

          <div class="form-row-2">
            <div class="form-group">
              <label>Teléfono Institucional:</label>
              <input
                v-model="editInstitutionForm.telefono"
                type="text"
                class="form-control"
                placeholder="Ej. 953 552 0214"
              />
            </div>

            <div class="form-group">
              <label>Correo Electrónico:</label>
              <input
                v-model="editInstitutionForm.correo"
                type="email"
                class="form-control"
                placeholder="ejemplo@tlaxiaco.gob.mx"
              />
            </div>
          </div>

          <div class="form-row-2">
            <div class="form-group">
              <label>Titular / Director(a):</label>
              <input
                v-model="editInstitutionForm.director"
                type="text"
                class="form-control"
                placeholder="Nombre del director o titular de cultura"
              />
            </div>

            <div class="form-group">
              <label>Horario de Atención:</label>
              <input
                v-model="editInstitutionForm.horarioAtencion"
                type="text"
                class="form-control"
                placeholder="Ej. Lun a Vie 8:00 a 18:00 hrs"
              />
            </div>
          </div>

          <div class="modal-footer-actions">
            <button
              type="button"
              class="btn-cancel"
              @click="handleInstCloseAttempt"
            >
              Cancelar
            </button>
            <button
              type="submit"
              class="btn-submit"
              :disabled="isSavingInstitution"
            >
              <Loader2 v-if="isSavingInstitution" :size="16" class="spin" />
              <Save v-else :size="16" />
              <span>{{ isSavingInstitution ? 'Guardando...' : 'Guardar Información' }}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  </div>
</template>

<style scoped>
.config-layout-grid {
  display: grid;
  grid-template-columns: 1.15fr 0.85fr;
  gap: 24px;
  margin-top: 10px;
}

@media (max-width: 1024px) {
  .config-layout-grid {
    grid-template-columns: 1fr;
  }
}

.config-card {
  background: white;
  border-radius: 16px;
  border: 1px solid #e2e8f0;
  box-shadow: 0 4px 12px rgba(15, 23, 42, 0.04);
  padding: 24px;
  display: flex;
  flex-direction: column;
}

.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-bottom: 18px;
  border-bottom: 1px solid #f1f5f9;
  margin-bottom: 20px;
}

.head-left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.icon-circle {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: #eff6ff;
  color: #2563eb;
  display: flex;
  align-items: center;
  justify-content: center;
}

.icon-circle.accent {
  background: #fdf4ff;
  color: #c026d3;
}

.card-head h2 {
  font-size: 17px;
  font-weight: 700;
  color: #0f172a;
  margin: 0;
}

.card-head p {
  font-size: 13px;
  color: #64748b;
  margin: 2px 0 0 0;
}

.edit-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 8px 14px;
  font-size: 13px;
  font-weight: 600;
  color: #4f46e5;
  background: #eef2ff;
  border: 1px solid #c7d2fe;
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.edit-btn:hover:not(:disabled) {
  background: #e0e7ff;
  color: #4338ca;
}

.loading-state {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 40px;
  color: #64748b;
  font-size: 14px;
}

.info-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.info-row-2col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

@media (max-width: 640px) {
  .info-row-2col {
    grid-template-columns: 1fr;
  }
}

.info-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.info-item.full {
  width: 100%;
}

.info-item .label {
  font-size: 12px;
  font-weight: 600;
  color: #64748b;
  text-transform: uppercase;
  letter-spacing: 0.4px;
}

.info-item .value {
  font-size: 14px;
  color: #1e293b;
  font-weight: 600;
  line-height: 1.4;
}

.value-with-icon {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  color: #1e293b;
  font-weight: 500;
}

.icon-muted {
  color: #64748b;
  flex-shrink: 0;
}

.cycle-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: 20px;
  background: #dcfce7;
  color: #15803d;
  font-size: 12px;
  font-weight: 700;
  width: fit-content;
}

/* THEMES GRID */
.themes-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  gap: 18px;
}

.theme-card {
  border: 2px solid #e2e8f0;
  border-radius: 14px;
  overflow: hidden;
  cursor: pointer;
  background: #f8fafc;
  transition: all 0.2s ease;
  display: flex;
  flex-direction: column;
}

.theme-card:hover {
  transform: translateY(-2px);
  border-color: #cbd5e1;
  box-shadow: 0 8px 16px rgba(15, 23, 42, 0.08);
}

.theme-card.active {
  border-color: #4f46e5;
  background: #ffffff;
  box-shadow: 0 0 0 3px rgba(79, 70, 229, 0.15);
}

.theme-preview-box {
  height: 90px;
  display: flex;
  padding: 8px;
  gap: 6px;
  border-bottom: 1px solid #e2e8f0;
}

.preview-sidebar {
  width: 28px;
  height: 100%;
  border-radius: 6px;
  flex-shrink: 0;
}

.preview-content {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.preview-header {
  height: 18px;
  border-radius: 4px;
  display: flex;
  align-items: center;
  padding: 0 6px;
  border: 1px solid rgba(0, 0, 0, 0.05);
}

.preview-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.preview-body {
  flex: 1;
  background: rgba(255, 255, 255, 0.6);
  border-radius: 6px;
  padding: 6px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.preview-bar {
  height: 6px;
  width: 60%;
  border-radius: 3px;
}

.preview-line {
  height: 4px;
  background: rgba(100, 116, 139, 0.2);
  border-radius: 2px;
  width: 90%;
}

.preview-line.short {
  width: 45%;
}

.theme-card-info {
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.theme-card-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.theme-card-title-row strong {
  font-size: 14px;
  color: #0f172a;
}

.active-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  background: #dcfce7;
  color: #15803d;
  font-size: 11px;
  font-weight: 700;
  border-radius: 12px;
}

.theme-card-info p {
  margin: 0;
  font-size: 12px;
  color: #64748b;
  line-height: 1.4;
}

/* PASSWORD FORM */
.password-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.form-group {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.form-group label {
  font-size: 13px;
  font-weight: 600;
  color: #334155;
}

.input-password-wrapper {
  position: relative;
  display: flex;
  align-items: center;
}

.form-control {
  width: 100%;
  padding: 10px 14px;
  padding-right: 42px;
  font-size: 14px;
  border-radius: 10px;
  border: 1px solid #cbd5e1;
  background: #f8fafc;
  color: #0f172a;
  transition: all 0.2s ease;
}

.form-control:focus {
  outline: none;
  border-color: #6366f1;
  background: #ffffff;
  box-shadow: 0 0 0 3px rgba(99, 102, 241, 0.15);
}

.toggle-eye-btn {
  position: absolute;
  right: 10px;
  background: none;
  border: none;
  color: #64748b;
  cursor: pointer;
  display: flex;
  align-items: center;
  padding: 4px;
}

.toggle-eye-btn:hover {
  color: #1e293b;
}

.hint-text {
  font-size: 11px;
  color: #64748b;
}

.input-match {
  border-color: #10b981 !important;
  background: #f0fdf4 !important;
}

.input-mismatch {
  border-color: #ef4444 !important;
  background: #fef2f2 !important;
}

.match-indicator {
  font-size: 12px;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 6px;
}

.text-success {
  color: #16a34a;
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.text-danger {
  color: #dc2626;
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.alert-box {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 500;
}

.alert-box.error {
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #b91c1c;
}

.alert-box.success {
  background: #f0fdf4;
  border: 1px solid #bbf7d0;
  color: #15803d;
}

.form-actions-bar {
  margin-top: 8px;
  display: flex;
  justify-content: flex-end;
}

.primary-btn-action {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 10px 20px;
  font-size: 14px;
  font-weight: 600;
  color: white;
  background: #4f46e5;
  border: none;
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.primary-btn-action:hover:not(:disabled) {
  background: #4338ca;
}

.primary-btn-action:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

/* MODAL STYLES */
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
  background: white;
  border-radius: 16px;
  width: 100%;
  max-width: 860px;
  max-height: 90vh;
  display: flex;
  flex-direction: column;
  box-shadow: 0 20px 40px rgba(0, 0, 0, 0.2);
  overflow: hidden;
}

.modal-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 20px 24px;
  border-bottom: 1px solid #e2e8f0;
}

.modal-title-group {
  display: flex;
  align-items: center;
  gap: 10px;
}

.title-icon-svg {
  color: var(--accent-primary, #4051a3);
}

.modal-header h3 {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
  color: #0f172a;
}

.close-btn {
  background: none;
  border: none;
  color: #64748b;
  cursor: pointer;
  padding: 4px;
  border-radius: 6px;
}

.close-btn:hover {
  background: #f1f5f9;
  color: #0f172a;
}

.modal-body-form {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 22px 26px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.form-row-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.form-row-2 > * {
  min-width: 0;
}

@media (max-width: 768px) {
  .form-row-2 {
    grid-template-columns: 1fr;
  }
}

.modal-footer-actions {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: 10px;
  padding-top: 16px;
  border-top: 1px solid #f1f5f9;
}

.btn-cancel {
  padding: 9px 18px;
  font-size: 14px;
  font-weight: 600;
  color: #475569;
  background: #f1f5f9;
  border: 1px solid #cbd5e1;
  border-radius: 10px;
  cursor: pointer;
}

.btn-cancel:hover {
  background: #e2e8f0;
}

.btn-submit {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 9px 20px;
  font-size: 14px;
  font-weight: 600;
  color: white;
  background: #4f46e5;
  border: none;
  border-radius: 10px;
  cursor: pointer;
}

.btn-submit:hover:not(:disabled) {
  background: #4338ca;
}

.btn-submit:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.spin {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

.label-with-auto {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.auto-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 7px;
  background: #ecfdf5;
  color: #047857;
  border: 1px solid #a7f3d0;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.3px;
}

.auto-cycle-input-wrapper {
  display: flex;
  align-items: center;
  gap: 8px;
}

.readonly-input {
  background: #f8fafc !important;
  color: #1e293b !important;
  cursor: default !important;
  font-weight: 700 !important;
  letter-spacing: 0.5px !important;
}

.btn-recalc-cycle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 9px 12px;
  background: #f1f5f9;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  font-size: 12px;
  font-weight: 600;
  color: #475569;
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.2s ease;
}

.btn-recalc-cycle:hover {
  background: #e2e8f0;
  color: #1e293b;
}

.auto-subtext {
  display: block;
  font-size: 11px;
  color: #64748b;
  margin-top: 4px;
}

.field-hint {
  display: block;
  font-size: 11.5px;
  color: #64748b;
  margin-top: 5px;
}
</style>
