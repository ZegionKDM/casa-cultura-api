<script setup>
import { computed, ref, watch } from 'vue'
import { QrCode as QrIcon, Info, X, User, Calendar } from 'lucide-vue-next'
import QRCode from 'qrcode'
import { resolveMediaUrl } from '../../../utils/mediaUrl.js'

const props = defineProps({
  show: {
    type: Boolean,
    default: false
  },
  credentialInfo: {
    type: Object,
    default: null
  }
})

const emit = defineEmits(['close'])

let isBackdropMouseDown = false
function onBackdropMouseDown(e) {
  isBackdropMouseDown = (e.target === e.currentTarget)
}
function onBackdropMouseUp(e) {
  if (isBackdropMouseDown && e.target === e.currentTarget) {
    emit('close')
  }
  isBackdropMouseDown = false
}

const qrDataUrl = ref('')
const selectedVigencia = ref('Ciclo 2026-A')
const photoLoadError = ref(false)
const resolvedPhotoSrc = computed(() => resolveMediaUrl(props.credentialInfo?.fotoUrl))
const isInactive = computed(() => ['INACTIVO', 'BAJA'].includes(props.credentialInfo?.estado))

function calculateDefaultVigencia(info) {
  if (info?.vigencia) return info.vigencia
  const now = new Date()
  const year = now.getFullYear()
  const isA = now.getMonth() < 6
  return `Ciclo ${year}-${isA ? 'A' : 'B'}`
}

watch(
  () => props.credentialInfo,
  async (newInfo) => {
    photoLoadError.value = false
    if (!newInfo) {
      qrDataUrl.value = ''
      return
    }
    selectedVigencia.value = calculateDefaultVigencia(newInfo)
    const payload = String(newInfo.qrCredential || newInfo.matricula || '').trim()
    if (!payload) {
      qrDataUrl.value = ''
      return
    }
    try {
      qrDataUrl.value = await QRCode.toDataURL(payload, {
        width: 140,
        margin: 1,
        color: {
          dark: '#0f172a',
          light: '#ffffff'
        }
      })
    } catch (err) {
      console.error('Error generando QR para credencial:', err)
      qrDataUrl.value = ''
    }
  },
  { immediate: true, deep: true }
)

</script>

<template>
  <div v-if="show && credentialInfo" class="modal-backdrop" @mousedown="onBackdropMouseDown" @mouseup="onBackdropMouseUp">
    <div class="modal-card">
      <div class="modal-header">
        <h3>Credencial Digital Estudiantil Oficial</h3>
        <button
          class="close-btn"
          type="button"
          aria-label="Cerrar modal"
          @click="emit('close')"
        >
          <X :size="18" />
        </button>
      </div>

      <div class="modal-body">
        <!-- Selector interactivo de Vigencia -->
        <div class="vigencia-selector-bar">
          <label for="vigencia-select">
            <Calendar :size="14" />
            <span>Periodo de Vigencia Oficial:</span>
          </label>
          <select id="vigencia-select" v-model="selectedVigencia" class="vigencia-select">
            <option value="Ciclo 2026-A">Ciclo 2026-A (Primer Semestre)</option>
            <option value="Ciclo 2026-B">Ciclo 2026-B (Segundo Semestre)</option>
            <option value="Ciclo 2027-A">Ciclo 2027-A</option>
            <option value="Ciclo 2027-B">Ciclo 2027-B</option>
          </select>
        </div>

        <div class="credential-preview printable-card" :class="{ 'is-inactive': isInactive }">
          <div class="cred-header">
            <h4>CASA DE LA CULTURA DE TLAXIACO</h4>
            <span>Credencial Digital Estudiantil</span>
          </div>

          <div class="cred-body">
            <div class="cred-photo-box">
              <img
                v-if="resolvedPhotoSrc && !photoLoadError"
                :src="resolvedPhotoSrc"
                alt="Fotografía del alumno"
                class="cred-photo-img"
                @load="photoLoadError = false"
                @error="photoLoadError = true"
              />
              <div v-else class="cred-photo-placeholder">
                <User :size="36" />
              </div>
            </div>

            <div class="cred-qr">
              <div class="qr-box">
                <img
                  v-if="qrDataUrl"
                  :src="qrDataUrl"
                  alt="Código QR Único"
                  class="qr-code-img"
                />
                <QrIcon v-else :size="110" />
              </div>
              <small>{{ credentialInfo.matricula }}</small>
            </div>

            <div class="cred-info">
              <strong class="student-name-title">{{ credentialInfo.nombreCompleto || credentialInfo.alumno || (credentialInfo.nombre + ' ' + (credentialInfo.apellidoPaterno || '')) }}</strong>
              <p><strong>Matrícula:</strong> {{ credentialInfo.matricula }}</p>
              <p><strong>Vigencia:</strong> {{ selectedVigencia }}</p>
              <span class="cred-badge" :class="{ inactive: isInactive }">
                {{ isInactive ? 'INACTIVO / BAJA' : 'ESTUDIANTE ACTIVO' }}
              </span>
            </div>
          </div>
        </div>

        <div v-if="isInactive" class="cred-inactive-alert">
          <Info :size="18" class="inactive-alert-icon" />
          <div class="notice-content">
            <strong>Credencial Inactiva (Alumno dado de baja)</strong>
            <p>Este alumno se encuentra actualmente en estatus <strong>INACTIVO / BAJA</strong>. El registro de asistencia mediante escáner QR o pase manual está bloqueado hasta que sea reactivado.</p>
          </div>
        </div>

        <div class="cred-notice-box">
          <Info :size="18" class="notice-icon" />
          <div class="notice-content">
            <strong>Visor Digital de Solo Lectura</strong>
            <p>Esta vista es exclusiva para consulta de datos y visualización del código QR en pantalla. Para la impresión masiva oficial en plantilla (tamaño Carta u Oficio), utiliza el módulo <strong>Credencial QR</strong> en el menú lateral.</p>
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
  z-index: 1100;
  padding: 16px;
  overscroll-behavior: contain;
}

.modal-card {
  background: white;
  border-radius: 16px;
  width: 100%;
  max-width: 530px;
  box-shadow: 0 20px 45px rgba(0, 0, 0, 0.25);
  overflow: hidden;
}

.modal-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 18px 24px;
  border-bottom: 1px solid #e2e8f0;
}

.modal-header h3 {
  margin: 0;
  font-size: 17px;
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

.modal-body {
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.vigencia-selector-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #f8fafc;
  padding: 8px 12px;
  border-radius: 10px;
  border: 1px solid #e2e8f0;
  font-size: 13px;
}

.vigencia-selector-bar label {
  display: flex;
  align-items: center;
  gap: 6px;
  font-weight: 600;
  color: #475569;
}

.vigencia-select {
  padding: 6px 10px;
  border-radius: 8px;
  border: 1px solid #cbd5e1;
  background: white;
  font-size: 13px;
  font-weight: 600;
  color: #0f172a;
  cursor: pointer;
}

.vigencia-select:focus {
  outline: none;
  border-color: #6366f1;
}

/* CREDENCIAL ESTUDIANTIL: Fondo Blanco en el centro y alto contraste */
.credential-preview {
  background: #ffffff !important;
  color: #0f172a !important;
  border-radius: 14px;
  overflow: hidden;
  box-shadow: 0 8px 25px rgba(0, 0, 0, 0.12);
  border: 2px solid #2563eb;
  position: relative;
}

.cred-header {
  background: linear-gradient(135deg, #1e40af 0%, #3b82f6 100%) !important;
  color: #ffffff !important;
  padding: 13px 16px;
  text-align: center;
}

.cred-header h4 {
  margin: 0;
  font-size: 14px;
  letter-spacing: 0.8px;
  font-weight: 800;
  color: #ffffff !important;
  text-shadow: 0 1px 2px rgba(0, 0, 0, 0.2);
}

.cred-header span {
  font-size: 11px;
  font-weight: 600;
  color: #dbeafe !important;
  text-transform: uppercase;
  letter-spacing: 0.6px;
  display: block;
  margin-top: 2px;
}

.cred-body {
  display: grid;
  grid-template-columns: 105px 105px 1fr;
  gap: 16px;
  padding: 20px;
  align-items: center;
  background: #ffffff !important;
  color: #0f172a !important;
}

.cred-photo-box {
  width: 105px;
  height: 120px;
  border-radius: 10px;
  overflow: hidden;
  background: #f8fafc !important;
  border: 2px solid #cbd5e1 !important;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 5px rgba(0, 0, 0, 0.05);
}

.cred-photo-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.cred-photo-placeholder {
  color: #94a3b8 !important;
}

.cred-qr {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}

.qr-box {
  width: 105px;
  height: 105px;
  background: #ffffff !important;
  border-radius: 10px;
  border: 1.5px solid #e2e8f0 !important;
  padding: 5px;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 5px rgba(0, 0, 0, 0.05);
}

.qr-code-img {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.cred-qr small {
  font-size: 10.5px;
  font-family: monospace;
  color: #475569 !important;
  font-weight: 700;
}

.cred-info {
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.cred-info strong,
.cred-info .student-name-title {
  font-size: 15px;
  font-weight: 800;
  color: #0f172a !important;
  line-height: 1.35;
  display: block;
  letter-spacing: -0.01em;
}

.cred-info p {
  margin: 0;
  font-size: 12.5px;
  color: #475569 !important;
}

.cred-info p strong {
  color: #0f172a !important;
  font-weight: 700;
}

.cred-badge {
  display: inline-block;
  background: #dcfce7 !important;
  color: #15803d !important;
  border: 1px solid #86efac !important;
  font-size: 9.5px;
  font-weight: 800;
  padding: 3px 10px;
  border-radius: 12px;
  margin-top: 6px;
  width: fit-content;
  letter-spacing: 0.5px;
}

.cred-badge.inactive {
  background: #fee2e2 !important;
  color: #b91c1c !important;
  border: 1px solid #fca5a5 !important;
}

.credential-preview.is-inactive {
  border-color: #fca5a5;
  box-shadow: 0 4px 14px rgba(185, 28, 28, 0.12);
}

.cred-inactive-alert {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px 14px;
  border-radius: 10px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #991b1b;
  font-size: 12.5px;
}

.cred-inactive-alert .inactive-alert-icon {
  color: #dc2626;
  flex-shrink: 0;
  margin-top: 2px;
}

.cred-inactive-alert strong {
  display: block;
  margin-bottom: 2px;
  color: #991b1b;
}

.cred-inactive-alert p {
  margin: 0;
  color: #7f1d1d;
  line-height: 1.4;
}

.cred-actions {
  display: flex;
  justify-content: flex-end;
}

.secondary-button {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 10px 18px;
  border-radius: 10px;
  border: 1px solid #cbd5e1;
  background: #f8fafc;
  color: #334155;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.secondary-button:hover {
  background: #e2e8f0;
}

.cred-notice-box {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 12px 16px;
  color: #475569;
}

.notice-icon {
  color: #2563eb;
  flex-shrink: 0;
  margin-top: 2px;
}

.notice-content strong {
  display: block;
  font-size: 13px;
  color: #1e293b;
  margin-bottom: 2px;
}

.notice-content p {
  margin: 0;
  font-size: 12px;
  line-height: 1.45;
  color: #64748b;
}

.notice-content strong b,
.notice-content p strong {
  color: #0f172a;
}

.cred-info {
  min-width: 0;
  word-break: break-word;
}

@media (max-width: 600px) {
  .modal-card {
    max-width: 100% !important;
    margin: 10px;
  }

  .cred-body {
    grid-template-columns: auto auto !important;
    grid-template-areas:
      "photo qr"
      "info info" !important;
    justify-content: center !important;
    gap: 16px !important;
    padding: 16px !important;
  }

  .cred-photo-box {
    grid-area: photo !important;
    justify-self: center !important;
  }

  .cred-qr {
    grid-area: qr !important;
    justify-self: center !important;
  }

  .cred-info {
    grid-area: info !important;
    text-align: center !important;
    width: 100% !important;
  }

  .cred-badge {
    margin-left: auto !important;
    margin-right: auto !important;
  }
}

@media (max-width: 380px) {
  .cred-body {
    grid-template-columns: 1fr !important;
    grid-template-areas:
      "photo"
      "qr"
      "info" !important;
    gap: 12px !important;
    padding: 12px !important;
  }
}
</style>
