<template>
  <div v-if="show" class="camera-modal-backdrop" @mousedown="onBackdropMouseDown" @mouseup="onBackdropMouseUp">
    <div class="camera-modal-card">
      <!-- Modal Header -->
      <div class="modal-header">
        <div class="header-info">
          <div class="icon-circle">
            <Camera :size="20" />
          </div>
          <div>
            <h3>{{ title }}</h3>
            <p class="subtitle">Alinea el rostro dentro del marco guía (se optimiza a WebP ultra ligero)</p>
          </div>
        </div>

        <div class="header-actions">
          <!-- Flip Camera button (if multiple video devices exist) -->
          <button
            v-if="!capturedImage && videoDevices.length > 1"
            type="button"
            class="btn-icon"
            title="Alternar cámara frontal / trasera"
            @click="toggleCamera"
          >
            <RefreshCw :size="18" />
          </button>

          <button
            type="button"
            class="btn-icon btn-close"
            title="Cerrar"
            @click="handleClose"
          >
            <X :size="20" />
          </button>
        </div>
      </div>

      <!-- Main Stage -->
      <div class="modal-body">
        <!-- Error Banner if camera failed -->
        <div v-if="cameraError" class="camera-error-banner">
          <AlertCircle :size="20" class="error-icon flex-shrink-0" />
          <div class="error-text">
            <strong>No se pudo acceder a la cámara</strong>
            <span>{{ cameraError }}</span>
          </div>
        </div>

        <!-- Camera Selector (when multiple cameras are available) -->
        <div v-if="!capturedImage && videoDevices.length > 1" class="camera-device-bar">
          <label for="camera-device-select" class="camera-device-label">Cámara:</label>
          <select
            id="camera-device-select"
            v-model="selectedDeviceId"
            class="camera-device-select"
            :disabled="isLoadingCamera"
            @change="handleDeviceChange"
          >
            <option
              v-for="device in videoDevices"
              :key="device.deviceId || device.label"
              :value="device.deviceId"
            >
              {{ device.label }}{{ device.isVirtual ? ' (Virtual)' : '' }}
            </option>
          </select>
        </div>

        <!-- CAMERA LIVE VIEW -->
        <div v-show="!capturedImage" class="viewport-wrapper">
          <video
            ref="videoElement"
            autoplay
            playsinline
            muted
            class="camera-video"
            :class="{ 'mirror-mode': isFrontCamera }"
          ></video>

          <!-- Framing Guide Overlay (Oval for Credential Photo) -->
          <div class="framing-overlay">
            <div class="oval-guide">
              <span class="guide-text">Centra aquí el rostro</span>
            </div>
          </div>

          <!-- Flash Effect -->
          <div v-if="isFlashing" class="camera-flash"></div>

          <!-- Loading Spinner while camera connects -->
          <div v-if="isLoadingCamera && !cameraError" class="camera-loading">
            <div class="spinner"></div>
            <span>Conectando cámara...</span>
          </div>
        </div>

        <!-- PREVIEW MODE (Photo snapped) -->
        <div v-if="capturedImage" class="viewport-wrapper preview-mode">
          <img :src="capturedImage" alt="Vista previa de foto" class="preview-image" />
          <div class="preview-badge">
            <Sparkles :size="14" />
            <span>Formato WebP ligero{{ optimizedFileSizeText ? ' · ' + optimizedFileSizeText : '' }}</span>
          </div>
        </div>

        <!-- Hidden canvas for rendering image -->
        <canvas ref="canvasElement" class="hidden-canvas"></canvas>

        <!-- Hidden file input for gallery/disk selection or native mobile capture -->
        <input
          ref="fileInputRef"
          type="file"
          accept="image/jpeg,image/png,image/webp,image/*"
          class="hidden-input"
          @change="onFileSelected"
        />
        <input
          ref="nativeCameraInputRef"
          type="file"
          accept="image/*"
          capture="user"
          class="hidden-input"
          @change="onFileSelected"
        />
      </div>

      <!-- Modal Footer Controls -->
      <div class="modal-footer">
        <!-- Controls during Camera Mode -->
        <template v-if="!capturedImage">
          <div class="footer-left">
            <button
              type="button"
              class="btn-secondary"
              @click="triggerFileInput"
            >
              <Upload :size="16" />
              <span>Subir de mis archivos</span>
            </button>
          </div>

          <div class="footer-center">
            <!-- Shutter Trigger Button -->
            <button
              type="button"
              class="shutter-button"
              title="Tomar fotografía"
              :disabled="isLoadingCamera || !!cameraError"
              @click="captureSnapshot"
            >
              <div class="shutter-inner">
                <Camera :size="22" />
              </div>
            </button>
          </div>

          <div class="footer-right">
            <button
              type="button"
              class="btn-text"
              @click="handleClose"
            >
              Cancelar
            </button>
          </div>
        </template>

        <!-- Controls during Preview Mode (Photo snapped) -->
        <template v-else>
          <div class="footer-left">
            <button
              type="button"
              class="btn-secondary"
              :disabled="isUploading"
              @click="retakePhoto"
            >
              <RotateCcw :size="16" />
              <span>Volver a tomar</span>
            </button>
          </div>

          <div class="footer-right actions-right">
            <button
              type="button"
              class="btn-text"
              :disabled="isUploading"
              @click="handleClose"
            >
              Cancelar
            </button>
            <button
              type="button"
              class="btn-confirm"
              :disabled="isUploading"
              @click="confirmPhoto"
            >
              <div v-if="isUploading" class="spinner-small"></div>
              <Check v-else :size="18" />
              <span>{{ isUploading ? 'Guardando foto...' : 'Aceptar y usar foto' }}</span>
            </button>
          </div>
        </template>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted, onBeforeUnmount, nextTick } from 'vue'
import {
  Camera,
  X,
  RefreshCw,
  Upload,
  AlertCircle,
  Sparkles,
  RotateCcw,
  Check
} from 'lucide-vue-next'
import { uploadStudentPhoto, uploadTeacherPhoto, uploadUserPhoto } from '@/services/archivoService'
import { convertToWebP } from '@/utils/imageCompressor.js'
import {
  prioritizeVideoDevices,
  isVirtualCameraLabel,
  shouldMirrorCamera
} from '@/utils/cameraSelector.js'
import { extractMediaUrl } from '@/utils/mediaUrl.js'

const props = defineProps({
  show: {
    type: Boolean,
    default: true
  },
  title: {
    type: String,
    default: 'Tomar Fotografía'
  },
  entityType: {
    type: String,
    default: 'alumno' // 'alumno' | 'docente' | 'usuario'
  },
  studentId: {
    type: [Number, String],
    default: null
  }
})

const emit = defineEmits(['close', 'photo-saved', 'saved', 'error'])

// Element refs
const videoElement = ref(null)
const canvasElement = ref(null)
const fileInputRef = ref(null)
const nativeCameraInputRef = ref(null)

// State
const mediaStream = ref(null)
const isLoadingCamera = ref(false)
const cameraError = ref('')
const isFlashing = ref(false)
const isUploading = ref(false)
const capturedImage = ref(null)
const capturedBlob = ref(null)
const optimizedFileSize = ref(0)

const optimizedFileSizeText = computed(() => {
  if (!optimizedFileSize.value) return ''
  const kb = Math.round(optimizedFileSize.value / 1024)
  return `${kb} KB`
})

// Camera devices & selection
const videoDevices = ref([])
const selectedDeviceId = ref('')
const currentFacingMode = ref('user') // 'user' (front) or 'environment' (rear)
const isFrontCamera = ref(true)

// Lifecycle: Start camera on mount if visible
onMounted(() => {
  if (props.show) {
    resetState()
    nextTick(() => {
      startCamera()
    })
  }
})

// Watch open/close state
watch(
  () => props.show,
  (newVal) => {
    if (newVal) {
      resetState()
      nextTick(() => {
        startCamera()
      })
    } else {
      stopCamera()
    }
  }
)

onBeforeUnmount(() => {
  stopCamera()
})

function resetState() {
  capturedImage.value = null
  capturedBlob.value = null
  optimizedFileSize.value = 0
  cameraError.value = ''
  isUploading.value = false
}

async function refreshVideoDevices() {
  if (!navigator?.mediaDevices?.enumerateDevices) {
    videoDevices.value = []
    return []
  }
  try {
    const devices = await navigator.mediaDevices.enumerateDevices()
    const prioritized = prioritizeVideoDevices(devices)
    videoDevices.value = prioritized
    return prioritized
  } catch {
    videoDevices.value = []
    return []
  }
}

async function openStreamForDevice(deviceId) {
  const videoConstraints = deviceId
    ? {
        deviceId: { exact: deviceId },
        width: { ideal: 1280, max: 1920 },
        height: { ideal: 720, max: 1080 }
      }
    : {
        facingMode: { ideal: currentFacingMode.value },
        width: { ideal: 1280, max: 1920 },
        height: { ideal: 720, max: 1080 }
      }

  return navigator.mediaDevices.getUserMedia({
    video: videoConstraints,
    audio: false
  })
}

async function startCamera(explicitDeviceId = '') {
  isLoadingCamera.value = true
  cameraError.value = ''

  // Stop any previous active track
  stopCameraTracks()

  try {
    // Check if navigator.mediaDevices is supported
    if (!navigator?.mediaDevices?.getUserMedia) {
      throw new Error('Tu navegador o dispositivo no soporta captura de video en vivo en este contexto. Puedes seleccionar una foto desde tus archivos.')
    }

    // 1. Enumerar cámaras disponibles y priorizar cámaras físicas/integradas sobre virtuales (Phone Link)
    const initialDevices = await refreshVideoDevices()
    const hasKnownLabels = initialDevices.some((d) => Boolean(d.rawLabel))

    let stream = null
    let chosenDevice = null

    if (explicitDeviceId) {
      chosenDevice = initialDevices.find((d) => d.deviceId === explicitDeviceId) || null
      stream = await openStreamForDevice(explicitDeviceId)
    } else if (hasKnownLabels && initialDevices.length > 0) {
      // Intentar en orden de prioridad: físicas/integradas primero, virtuales al final como fallback
      let lastErr = null
      for (const candidate of initialDevices) {
        if (!candidate.deviceId) continue
        try {
          stream = await openStreamForDevice(candidate.deviceId)
          chosenDevice = candidate
          break
        } catch (err) {
          lastErr = err
          if (err.name === 'NotAllowedError' || err.name === 'PermissionDeniedError') {
            throw err
          }
        }
      }
      if (!stream) {
        if (lastErr) throw lastErr
        stream = await openStreamForDevice('')
      }
    } else {
      // Sin etiquetas visibles aún (primer permiso): solicitar permiso inicial y re-evaluar dispositivos reales
      stream = await openStreamForDevice('')
    }

    // 2. Re-enumerar ahora con etiquetas reales visibles tras conceder permiso
    const updatedDevices = await refreshVideoDevices()
    const activeTrack = stream.getVideoTracks?.()[0]
    const activeSettings = activeTrack?.getSettings?.() || {}
    const activeDeviceId = activeSettings.deviceId || chosenDevice?.deviceId || ''
    const activeLabel = activeTrack?.label || chosenDevice?.label || ''

    // 3. Si el navegador abrió por defecto una cámara virtual (p. ej. "Enlace a Windows / Phone Link")
    //    y existe una cámara física disponible, cambiar automáticamente a la cámara física
    if (!explicitDeviceId && isVirtualCameraLabel(activeLabel)) {
      const physicalCandidate = updatedDevices.find(
        (d) => !d.isVirtual && d.deviceId && d.deviceId !== activeDeviceId
      )
      if (physicalCandidate) {
        stream.getTracks().forEach((track) => track.stop())
        try {
          stream = await openStreamForDevice(physicalCandidate.deviceId)
          chosenDevice = physicalCandidate
        } catch {
          // Si la cámara física está ocupada o falla, hacer fallback seguro a la cámara virtual disponible
          stream = await openStreamForDevice(activeDeviceId || '')
        }
      }
    }

    const finalTrack = stream.getVideoTracks?.()[0]
    const finalDeviceId = finalTrack?.getSettings?.()?.deviceId || chosenDevice?.deviceId || ''
    const finalLabel = finalTrack?.label || chosenDevice?.label || ''

    mediaStream.value = stream
    selectedDeviceId.value = finalDeviceId || updatedDevices[0]?.deviceId || ''
    isFrontCamera.value = shouldMirrorCamera(finalLabel, currentFacingMode.value)

    if (videoElement.value) {
      videoElement.value.srcObject = stream
      await videoElement.value.play()
    }
  } catch (err) {
    console.warn('Error al acceder a la cámara:', err)
    if (err.name === 'NotAllowedError' || err.name === 'PermissionDeniedError') {
      cameraError.value = 'Permiso denegado para usar la cámara. Permite el acceso a la cámara en tu navegador o selecciona una imagen desde tus archivos.'
    } else if (err.name === 'NotFoundError' || err.name === 'DevicesNotFoundError') {
      cameraError.value = 'No se encontró ninguna cámara conectada a este equipo. Puedes seleccionar una foto desde tus archivos.'
    } else if (err.name === 'NotReadableError') {
      cameraError.value = 'La cámara está siendo utilizada por otra aplicación. Ciérrala e intenta de nuevo.'
    } else {
      cameraError.value = err.message || 'No fue posible inicializar la cámara.'
    }
  } finally {
    isLoadingCamera.value = false
  }
}

function stopCameraTracks() {
  if (mediaStream.value) {
    mediaStream.value.getTracks().forEach((track) => track.stop())
    mediaStream.value = null
  }
  if (videoElement.value) {
    videoElement.value.srcObject = null
  }
}

function stopCamera() {
  stopCameraTracks()
  resetState()
}

function handleDeviceChange() {
  if (selectedDeviceId.value) {
    startCamera(selectedDeviceId.value)
  }
}

function toggleCamera() {
  if (videoDevices.value.length > 1) {
    const currentIndex = videoDevices.value.findIndex((d) => d.deviceId === selectedDeviceId.value)
    const nextIndex = (currentIndex + 1) % videoDevices.value.length
    const nextDevice = videoDevices.value[nextIndex]
    if (nextDevice?.deviceId) {
      selectedDeviceId.value = nextDevice.deviceId
      startCamera(nextDevice.deviceId)
      return
    }
  }
  currentFacingMode.value = currentFacingMode.value === 'user' ? 'environment' : 'user'
  startCamera()
}

function captureSnapshot() {
  if (!videoElement.value || !canvasElement.value) return

  const video = videoElement.value
  const canvas = canvasElement.value

  // Visual flash effect
  isFlashing.value = true
  setTimeout(() => {
    isFlashing.value = false
  }, 200)

  // Target output size: 600x600 px (square credential format)
  const targetSize = 600
  canvas.width = targetSize
  canvas.height = targetSize

  const ctx = canvas.getContext('2d')
  if (!ctx) return

  // Calculate center square crop from video feed
  const videoWidth = video.videoWidth || 640
  const videoHeight = video.videoHeight || 480
  const minDim = Math.min(videoWidth, videoHeight)

  const startX = (videoWidth - minDim) / 2
  const startY = (videoHeight - minDim) / 2

  // If front camera, flip horizontally on canvas so it matches what user saw (mirror)
  ctx.save()
  if (isFrontCamera.value) {
    ctx.translate(targetSize, 0)
    ctx.scale(-1, 1)
  }

  ctx.imageSmoothingEnabled = true
  ctx.imageSmoothingQuality = 'high'

  ctx.drawImage(
    video,
    startX,
    startY,
    minDim,
    minDim,
    0,
    0,
    targetSize,
    targetSize
  )
  ctx.restore()

  // Convert canvas to WebP Blob (ultra lightweight, high fidelity)
  canvas.toBlob(
    (blob) => {
      if (blob) {
        const isWebP = blob.type === 'image/webp'
        const ext = isWebP ? '.webp' : '.jpg'
        const file = new File([blob], `foto_${props.entityType}_${Date.now()}${ext}`, {
          type: blob.type || 'image/webp',
          lastModified: Date.now()
        })
        capturedBlob.value = file
        optimizedFileSize.value = blob.size
        capturedImage.value = URL.createObjectURL(blob)
        // Stop camera while previewing to save battery/resources
        stopCameraTracks()
      }
    },
    'image/webp',
    0.85
  )
}

function retakePhoto() {
  if (capturedImage.value) {
    URL.revokeObjectURL(capturedImage.value)
  }
  capturedImage.value = null
  capturedBlob.value = null
  optimizedFileSize.value = 0
  startCamera()
}

function triggerFileInput() {
  if (fileInputRef.value) {
    fileInputRef.value.click()
  }
}

async function onFileSelected(event) {
  const file = event.target.files?.[0]
  if (!file) return

  // Validate type
  if (!file.type.startsWith('image/')) {
    cameraError.value = 'Por favor selecciona un archivo de imagen válido (JPG, PNG o WEBP).'
    return
  }

  try {
    // Automatically convert any source image (JPG, PNG, WEBP) to highly compressed WebP 600x600
    const result = await convertToWebP(file, {
      targetSize: 600,
      quality: 0.85,
      fileName: `foto_${props.entityType}`
    })
    capturedBlob.value = result.file
    optimizedFileSize.value = result.compressedSize
    capturedImage.value = result.previewUrl
    stopCameraTracks()
  } catch (err) {
    cameraError.value = err.message || 'Error al procesar y convertir la fotografía a formato ligero WebP.'
  } finally {
    event.target.value = ''
  }
}

async function confirmPhoto() {
  if (!capturedBlob.value) return

  isUploading.value = true
  try {
    let uploadFn = uploadStudentPhoto
    if (props.entityType === 'docente') {
      uploadFn = uploadTeacherPhoto
    } else if (props.entityType === 'usuario') {
      uploadFn = uploadUserPhoto
    }
    const result = await uploadFn(capturedBlob.value)
    const normalizedUrl = extractMediaUrl(result)
    if (!normalizedUrl) {
      throw new Error('El servidor no devolvió una URL válida para la fotografía.')
    }
    const eventPayload = {
      url: normalizedUrl,
      preview: capturedImage.value
    }
    emit('photo-saved', eventPayload)
    emit('saved', eventPayload)
    handleClose()
  } catch (err) {
    cameraError.value = err.message || 'No fue posible guardar la fotografía en el servidor.'
    emit('error', cameraError.value)
  } finally {
    isUploading.value = false
  }
}

let isBackdropMouseDown = false
function onBackdropMouseDown(e) {
  isBackdropMouseDown = (e.target === e.currentTarget)
}
function onBackdropMouseUp(e) {
  if (isBackdropMouseDown && e.target === e.currentTarget) {
    handleClose()
  }
  isBackdropMouseDown = false
}

function handleClose() {
  stopCamera()
  emit('close')
}
</script>

<style scoped>
.camera-modal-backdrop {
  position: fixed;
  inset: 0;
  background-color: rgba(15, 23, 42, 0.65);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1250;
  padding: 1rem;
  overscroll-behavior: contain;
  animation: fadeIn 150ms ease-out;
}

.camera-modal-card {
  background: #ffffff;
  border-radius: 1.25rem;
  width: 100%;
  max-width: 520px;
  box-shadow: 0 25px 50px -12px rgba(0, 0, 0, 0.25);
  border: 1px solid #e2e8f0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

/* Header */
.modal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 1.25rem 1.5rem;
  border-bottom: 1px solid #e2e8f0;
  background: #f8fafc;
}

.header-info {
  display: flex;
  align-items: center;
  gap: 0.875rem;
}

.icon-circle {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  background: #e0e7ff;
  color: #4f46e5;
  display: flex;
  align-items: center;
  justify-content: center;
}

.header-info h3 {
  margin: 0;
  font-size: 1.1rem;
  font-weight: 700;
  color: #0f172a;
}

.subtitle {
  margin: 0.15rem 0 0;
  font-size: 0.82rem;
  color: #64748b;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.btn-icon {
  width: 36px;
  height: 36px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
  background: #ffffff;
  color: #475569;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.btn-icon:hover {
  background: #f1f5f9;
  color: #0f172a;
  border-color: #cbd5e1;
}

.btn-close:hover {
  background: #fee2e2;
  color: #dc2626;
  border-color: #fca5a5;
}

/* Body / Viewport */
.modal-body {
  padding: 1.25rem 1.5rem;
  background: #0f172a;
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.camera-error-banner {
  width: 100%;
  margin-bottom: 1rem;
  padding: 0.875rem 1rem;
  background: #fef2f2;
  border: 1px solid #fecaca;
  border-radius: 0.75rem;
  color: #991b1b;
  display: flex;
  align-items: flex-start;
  gap: 0.75rem;
  font-size: 0.85rem;
}

.error-text {
  display: flex;
  flex-direction: column;
  gap: 0.2rem;
}

.camera-device-bar {
  width: 100%;
  max-width: 380px;
  display: flex;
  align-items: center;
  gap: 0.6rem;
  margin-bottom: 0.75rem;
}

.camera-device-label {
  font-size: 0.78rem;
  font-weight: 600;
  color: #cbd5e1;
  white-space: nowrap;
}

.camera-device-select {
  flex: 1;
  min-width: 0;
  background: #1e293b;
  color: #f8fafc;
  border: 1px solid #334155;
  border-radius: 0.5rem;
  padding: 0.42rem 0.65rem;
  font-size: 0.8rem;
  outline: none;
  cursor: pointer;
}

.camera-device-select:focus {
  border-color: #6366f1;
}

.viewport-wrapper {
  position: relative;
  width: 100%;
  max-width: 380px;
  aspect-ratio: 1 / 1;
  border-radius: 1rem;
  overflow: hidden;
  background: #000000;
  box-shadow: 0 10px 25px rgba(0, 0, 0, 0.4);
  display: flex;
  align-items: center;
  justify-content: center;
}

.camera-video {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.camera-video.mirror-mode {
  transform: scaleX(-1);
}

/* Credential Oval Guide Overlay */
.framing-overlay {
  position: absolute;
  inset: 0;
  pointer-events: none;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: inset 0 0 40px rgba(0, 0, 0, 0.6);
}

.oval-guide {
  width: 70%;
  height: 80%;
  border: 2px dashed rgba(255, 255, 255, 0.85);
  border-radius: 50%;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  padding-bottom: 1rem;
  box-shadow: 0 0 0 9999px rgba(15, 23, 42, 0.4);
}

.guide-text {
  font-size: 0.75rem;
  font-weight: 600;
  color: #ffffff;
  background: rgba(15, 23, 42, 0.65);
  padding: 0.25rem 0.6rem;
  border-radius: 9999px;
  letter-spacing: 0.02em;
}

/* Flash Effect */
.camera-flash {
  position: absolute;
  inset: 0;
  background: #ffffff;
  animation: flashAnim 0.2s ease-out;
  pointer-events: none;
  z-index: 20;
}

@keyframes flashAnim {
  from { opacity: 0.95; }
  to { opacity: 0; }
}

.camera-loading {
  position: absolute;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.75rem;
  color: #cbd5e1;
  font-size: 0.9rem;
  z-index: 10;
}

.spinner {
  width: 32px;
  height: 32px;
  border: 3px solid rgba(255, 255, 255, 0.2);
  border-top-color: #6366f1;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

/* Preview Mode */
.preview-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.preview-badge {
  position: absolute;
  top: 1rem;
  left: 1rem;
  background-color: rgba(15, 23, 42, 0.85);
  color: #38bdf8;
  padding: 0.35rem 0.75rem;
  border-radius: 9999px;
  font-size: 0.8rem;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 0.4rem;
  box-shadow: 0 4px 10px rgba(0, 0, 0, 0.2);
}

.hidden-canvas,
.hidden-input {
  display: none !important;
}

/* Footer */
.modal-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 1.25rem 1.5rem;
  background: #ffffff;
  border-top: 1px solid #e2e8f0;
}

.footer-left {
  flex: 1;
  display: flex;
  justify-content: flex-start;
}

.footer-center {
  flex: 0 0 auto;
}

.footer-right {
  flex: 1;
  display: flex;
  justify-content: flex-end;
}

.actions-right {
  gap: 0.75rem;
}

/* Shutter Trigger Button */
.shutter-button {
  width: 68px;
  height: 68px;
  border-radius: 50%;
  background: #ffffff;
  border: 4px solid #4f46e5;
  padding: 4px;
  cursor: pointer;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 4px 14px rgba(79, 70, 229, 0.35);
}

.shutter-button:hover:not(:disabled) {
  transform: scale(1.06);
  box-shadow: 0 6px 20px rgba(79, 70, 229, 0.45);
}

.shutter-button:active:not(:disabled) {
  transform: scale(0.96);
}

.shutter-button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
  border-color: #cbd5e1;
}

.shutter-inner {
  width: 100%;
  height: 100%;
  border-radius: 50%;
  background: #4f46e5;
  color: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: background-color 0.15s ease;
}

.shutter-button:disabled .shutter-inner {
  background: #cbd5e1;
}

/* General Buttons */
.btn-secondary {
  display: inline-flex;
  align-items: center;
  gap: 0.5rem;
  padding: 0.6rem 1rem;
  border-radius: 0.625rem;
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #334155;
  font-size: 0.85rem;
  font-weight: 600;
  cursor: pointer;
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.btn-secondary:hover:not(:disabled) {
  background: #f8fafc;
  border-color: #94a3b8;
  color: #0f172a;
}

.btn-text {
  background: transparent;
  border: none;
  color: #64748b;
  font-size: 0.875rem;
  font-weight: 600;
  padding: 0.6rem 1rem;
  border-radius: 0.625rem;
  cursor: pointer;
  transition: color 0.15s ease;
}

.btn-text:hover:not(:disabled) {
  color: #0f172a;
}

.btn-confirm {
  display: inline-flex;
  align-items: center;
  gap: 0.5rem;
  padding: 0.65rem 1.25rem;
  border-radius: 0.625rem;
  border: none;
  background: #4f46e5;
  color: #ffffff;
  font-size: 0.875rem;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(79, 70, 229, 0.25);
  transition: opacity 150ms ease-out, transform 150ms ease-out, background-color 150ms ease-out, border-color 150ms ease-out, color 150ms ease-out;
}

.btn-confirm:hover:not(:disabled) {
  background: #4338ca;
  transform: translateY(-1px);
  box-shadow: 0 6px 16px rgba(79, 70, 229, 0.35);
}

.btn-confirm:disabled,
.btn-secondary:disabled,
.btn-text:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.spinner-small {
  width: 16px;
  height: 16px;
  border: 2px solid rgba(255, 255, 255, 0.3);
  border-top-color: #ffffff;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

@keyframes fadeIn {
  from { opacity: 0; transform: scale(0.98); }
  to { opacity: 1; transform: scale(1); }
}
</style>
