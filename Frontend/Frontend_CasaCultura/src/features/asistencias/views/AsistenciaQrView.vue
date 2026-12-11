<script setup>
import { ref, reactive, onMounted, onBeforeUnmount, computed, nextTick, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  QrCode,
  Usb,
  ScanLine,
  Keyboard,
  Play,
  Pause,
  Volume2,
  VolumeX,
  ArrowLeft,
  CheckCircle2,
  AlertTriangle,
  XCircle,
  Clock,
  BookOpen,
  User,
  Trash2,
  Sparkles,
  RefreshCw,
  Info,
  Send,
  ChevronDown,
  ChevronUp,
  Camera,
  SwitchCamera,
  VideoOff
} from 'lucide-vue-next'
import { registrarAsistenciaQr } from '../../../services/asistenciaService.js'
import { useAsistenciaQrStore } from '../../../stores/asistenciaQrStore.js'
import { normalizeQrPayload } from '../../../utils/qrPayloadNormalizer.js'

const props = defineProps({
  allowCamera: {
    type: Boolean,
    default: false
  }
})

const router = useRouter()
const store = useAsistenciaQrStore()

// --- MODO DE ESCANEO (EXCLUSIVO USB-HID EN RUTA PÚBLICA; USB + CÁMARA EN RUTA PROTEGIDA) ---
const scanMode = ref('usb') // 'usb' | 'camera'
const isCameraMode = computed(() => props.allowCamera && scanMode.value === 'camera')

// --- ESTADOS DE CÁMARA DE RESPALDO (SOLO CUANDO allowCamera === true) ---
const cameraStatus = ref('idle') // 'idle' | 'starting' | 'active' | 'error'
const cameraError = ref('')
const availableCameras = ref([])
const activeCameraId = ref(null)
const cameraContainerRef = ref(null)
const cameraReaderId = 'qr-camera-backup-reader'
let html5QrInstance = null
let cameraOperationToken = 0

function mapCameraError(err) {
  const name = String(err?.name || '')
  const msg = String(err?.message || err || '').toLowerCase()

  if (
    name === 'NotAllowedError' ||
    name === 'PermissionDeniedError' ||
    msg.includes('permission') ||
    msg.includes('denied') ||
    msg.includes('notallowed')
  ) {
    return 'Permiso de cámara denegado. Autoriza el acceso a la cámara en la configuración del navegador e intenta nuevamente.'
  }
  if (
    name === 'NotFoundError' ||
    name === 'DevicesNotFoundError' ||
    msg.includes('notfound') ||
    msg.includes('no camera') ||
    msg.includes('no video') ||
    msg.includes('device not found')
  ) {
    return 'No se detectó ninguna cámara disponible en este dispositivo.'
  }
  if (
    name === 'NotReadableError' ||
    name === 'TrackStartError' ||
    msg.includes('in use') ||
    msg.includes('notreadable') ||
    msg.includes('could not start video')
  ) {
    return 'La cámara está siendo utilizada por otra aplicación o pestaña. Ciérrala e intenta de nuevo.'
  }
  if (name === 'OverconstrainedError' || msg.includes('overconstrained')) {
    return 'No se pudo inicializar la cámara con la configuración solicitada. Intenta cambiar de cámara.'
  }
  if (name === 'SecurityError' || msg.includes('secure context') || msg.includes('https')) {
    return 'El navegador bloqueó el acceso a la cámara porque requiere un contexto seguro (HTTPS o localhost).'
  }
  return 'No se pudo activar la cámara de respaldo. Verifica los permisos del navegador o usa el lector óptico USB.'
}

function releaseResidualMediaTracks() {
  if (typeof document === 'undefined') return
  const containers = [cameraContainerRef.value, document.getElementById(cameraReaderId)].filter(Boolean)
  const visited = new Set()
  for (const container of containers) {
    const videos = container.querySelectorAll ? container.querySelectorAll('video') : []
    for (const video of videos) {
      if (visited.has(video)) continue
      visited.add(video)
      const stream = video.srcObject
      if (stream && typeof stream.getTracks === 'function') {
        stream.getTracks().forEach((track) => {
          try {
            track.stop()
          } catch {}
        })
      }
      try {
        video.srcObject = null
      } catch {}
    }
  }
}

async function cleanupCameraInstanceOnly() {
  const instance = html5QrInstance
  html5QrInstance = null
  if (instance) {
    try {
      if (instance.isScanning) {
        await instance.stop()
      }
    } catch {}
    try {
      await instance.clear()
    } catch {}
  }
  releaseResidualMediaTracks()
}

async function stopCameraScanner() {
  cameraOperationToken += 1
  await cleanupCameraInstanceOnly()
  cameraStatus.value = 'idle'
}

function onCameraDecoded(decodedText) {
  if (!isCameraMode.value || isPaused.value) return
  if (!decodedText || typeof decodedText !== 'string') return
  const normalized = normalizeQrPayload(decodedText)
  onScanSuccess(normalized)
}

async function startCameraScanner(preferredCameraId = null) {
  if (!props.allowCamera || !isCameraMode.value || isPaused.value) return

  const opToken = ++cameraOperationToken
  await cleanupCameraInstanceOnly()
  if (opToken !== cameraOperationToken) return

  if (typeof navigator === 'undefined' || !navigator.mediaDevices || typeof navigator.mediaDevices.getUserMedia !== 'function') {
    cameraStatus.value = 'error'
    cameraError.value = 'Tu navegador o contexto actual no permite acceder a la cámara (requiere HTTPS o localhost).'
    showLiveToast('Cámara No Disponible', cameraError.value, 'error')
    return
  }

  cameraStatus.value = 'starting'
  cameraError.value = ''
  await nextTick()
  if (opToken !== cameraOperationToken) return

  try {
    // Importación dinámica estricta: la ruta pública nunca carga ni inicializa html5-qrcode
    const { Html5Qrcode } = await import('html5-qrcode')
    if (opToken !== cameraOperationToken) return

    try {
      const devices = await Html5Qrcode.getCameras()
      if (opToken !== cameraOperationToken) return
      availableCameras.value = Array.isArray(devices) ? devices : []
    } catch {
      // Algunos navegadores solo listan cámaras tras conceder permisos en start()
    }

    let cameraConfig = { facingMode: 'environment' }
    if (preferredCameraId) {
      cameraConfig = preferredCameraId
    } else if (availableCameras.value.length > 0) {
      const rearCamera = availableCameras.value.find((cam) =>
        /back|rear|trasera|environment|posterior/i.test(String(cam.label || ''))
      )
      if (rearCamera) {
        cameraConfig = rearCamera.id
      } else if (availableCameras.value.length === 1) {
        cameraConfig = availableCameras.value[0].id
      }
    }

    const instance = new Html5Qrcode(cameraReaderId)
    html5QrInstance = instance

    await instance.start(
      cameraConfig,
      {
        fps: 10,
        qrbox: { width: 220, height: 220 },
        aspectRatio: 1.0
      },
      onCameraDecoded,
      () => {}
    )

    if (opToken !== cameraOperationToken) {
      await cleanupCameraInstanceOnly()
      return
    }

    if (availableCameras.value.length === 0) {
      try {
        const refreshed = await Html5Qrcode.getCameras()
        if (opToken === cameraOperationToken && Array.isArray(refreshed)) {
          availableCameras.value = refreshed
        }
      } catch {}
    }

    if (typeof cameraConfig === 'string') {
      activeCameraId.value = cameraConfig
    } else if (availableCameras.value.length > 0) {
      const rearCamera = availableCameras.value.find((cam) =>
        /back|rear|trasera|environment|posterior/i.test(String(cam.label || ''))
      )
      activeCameraId.value = rearCamera ? rearCamera.id : availableCameras.value[0].id
    }

    cameraStatus.value = 'active'
    scanFeedbackMessage.value = 'Enfoca el código QR de la credencial frente a la cámara'
  } catch (err) {
    if (opToken !== cameraOperationToken) return
    await cleanupCameraInstanceOnly()
    cameraStatus.value = 'error'
    cameraError.value = mapCameraError(err)
    showLiveToast('Error de Cámara', cameraError.value, 'error')
  }
}

async function switchCamera() {
  if (!isCameraMode.value || availableCameras.value.length < 2) return
  const currentIdx = availableCameras.value.findIndex((cam) => cam.id === activeCameraId.value)
  const nextIdx = currentIdx >= 0 ? (currentIdx + 1) % availableCameras.value.length : 0
  const nextCam = availableCameras.value[nextIdx]
  if (!nextCam) return
  activeCameraId.value = nextCam.id
  await startCameraScanner(nextCam.id)
  if (cameraStatus.value === 'active') {
    showLiveToast('Cámara Cambiada', nextCam.label || 'Cámara alterna activada.', 'info')
  }
}

async function setScanMode(mode) {
  if (mode === 'camera' && !props.allowCamera) return
  if (scanMode.value === mode) return

  scanMode.value = mode
  if (mode === 'usb') {
    await stopCameraScanner()
    cameraError.value = ''
    scanFeedbackMessage.value = isPaused.value
      ? 'Escaneo en pausa. Haz clic en "Reanudar Escaneo" para continuar.'
      : 'Pasa el código QR frente al lector óptico USB'
    showLiveToast('Modo Lector USB-HID', 'Cámara liberada. Lector óptico USB activo.', 'info')
    focusHiddenScanner()
  } else {
    showManualInput.value = false
    scanFeedbackMessage.value = isPaused.value
      ? 'Escaneo en pausa. Haz clic en "Reanudar Escaneo" para continuar.'
      : 'Iniciando cámara de respaldo...'
    if (!isPaused.value) {
      await startCameraScanner(activeCameraId.value)
    }
  }
}

watch(
  () => props.allowCamera,
  async (allowed) => {
    if (!allowed && scanMode.value === 'camera') {
      scanMode.value = 'usb'
      await stopCameraScanner()
    }
  }
)

// --- ESTADOS DEL ESCÁNER ÓPTICO USB-HID ---
const isPaused = ref(false)
const scanState = ref('idle') // 'idle' | 'processing' | 'success' | 'already' | 'error'
const scanFeedbackMessage = ref('Pasa el código QR frente al lector óptico USB')
const lastScanDetail = ref(null)
let feedbackResetTimeout = null

// --- TOAST VISUAL INMEDIATO PARA CADA ESCANEO ---
const liveToast = reactive({
  show: false,
  title: '',
  message: '',
  type: 'info' // 'success' | 'already' | 'error' | 'info'
})
let toastTimeout = null

function showLiveToast(title, message, type = 'info') {
  if (toastTimeout) clearTimeout(toastTimeout)
  liveToast.title = title
  liveToast.message = message
  liveToast.type = type
  liveToast.show = true
  toastTimeout = setTimeout(() => {
    liveToast.show = false
  }, 4500)
}

// --- AUDITORÍA DE ESTADO HONESTO DEL RECEPTOR USB-HID ---
const isWindowFocused = ref(typeof document !== 'undefined' ? document.hasFocus() : true)

function handleWindowFocus() {
  isWindowFocused.value = true
  focusHiddenScanner()
}

function handleWindowBlur() {
  isWindowFocused.value = false
}

function handleVisibilityChange() {
  if (typeof document !== 'undefined') {
    isWindowFocused.value = document.visibilityState === 'visible'
    if (isWindowFocused.value) {
      focusHiddenScanner()
    }
  }
}

const scannerStatus = computed(() => {
  if (isPaused.value) {
    return {
      statusClass: 'status-paused',
      dotClass: 'dot-paused',
      label: 'Captura Pausada',
      sublabel: isCameraMode.value
        ? 'La cámara de respaldo está detenida temporalmente. Haz clic para reanudar.'
        : 'Las lecturas del lector óptico USB están suspendidas temporalmente. Haz clic para reanudar.',
      isReady: false
    }
  }
  if (isCameraMode.value) {
    if (cameraStatus.value === 'active') {
      return {
        statusClass: 'status-ready',
        dotClass: 'dot-ready',
        label: 'Cámara de Respaldo Activa',
        sublabel: 'Enfoca el código QR de la credencial frente a la lente.',
        isReady: true
      }
    }
    if (cameraStatus.value === 'starting') {
      return {
        statusClass: 'status-unfocused',
        dotClass: 'dot-unfocused',
        label: 'Iniciando cámara...',
        sublabel: 'Solicitando acceso a la cámara del dispositivo.',
        isReady: false
      }
    }
    if (cameraStatus.value === 'error') {
      return {
        statusClass: 'status-paused',
        dotClass: 'dot-paused',
        label: 'Cámara no disponible',
        sublabel: cameraError.value || 'Verifica los permisos de cámara del navegador.',
        isReady: false
      }
    }
    return {
      statusClass: 'status-unfocused',
      dotClass: 'dot-unfocused',
      label: 'Cámara en espera',
      sublabel: 'Cámara de respaldo lista para activarse.',
      isReady: false
    }
  }
  if (!isWindowFocused.value) {
    return {
      statusClass: 'status-unfocused',
      dotClass: 'dot-unfocused',
      label: 'Ventana sin foco (Haz clic para activar)',
      sublabel: 'El navegador no puede capturar las teclas del lector si la ventana no está activa. Toca aquí para enfocar.',
      isReady: false
    }
  }
  return {
    statusClass: 'status-ready',
    dotClass: 'dot-ready',
    label: 'Escáner en espera (Listo para recibir lectura)',
    sublabel: 'Lector USB-HID en modo emulación de teclado. Ventana activa y lista para capturar lecturas.',
    isReady: true
  }
})

// --- CAPTURA GLOBAL DE TECLADO (USB-HID EMULATION) ---
let barcodeBuffer = ''
let lastKeyTime = 0
const COOLDOWN_MS = 2500 // 2.5s de enfriamiento por código idéntico
const recentScans = new Map()

// Input invisible auto-enfocado para soporte multi-navegador en modo HID
const hiddenScannerRef = ref(null)
const hiddenBuffer = ref('')

// --- INGRESO MANUAL ALTERNATIVO ---
const showManualInput = ref(false)
const manualCodeInput = ref('')
const manualInputRef = ref(null)

const IGNORED_KEYS = new Set([
  'Shift',
  'Control',
  'Alt',
  'Meta',
  'CapsLock',
  'Tab',
  'Escape',
  'ArrowUp',
  'ArrowDown',
  'ArrowLeft',
  'ArrowRight',
  'Home',
  'End',
  'PageUp',
  'PageDown',
  'Insert',
  'Delete',
  'F1',
  'F2',
  'F3',
  'F4',
  'F5',
  'F6',
  'F7',
  'F8',
  'F9',
  'F10',
  'F11',
  'F12'
])

function focusHiddenScanner() {
  if (!isCameraMode.value && !showManualInput.value && !isPaused.value) {
    hiddenScannerRef.value?.focus()
  }
}

function onGlobalKeydown(e) {
  if (isCameraMode.value) return
  if (IGNORED_KEYS.has(e.key)) return

  // Si el usuario está escribiendo en el campo de ingreso manual, no interceptar
  const activeTag = document.activeElement?.tagName?.toLowerCase()
  if (document.activeElement === manualInputRef.value || (activeTag === 'textarea' || (activeTag === 'input' && document.activeElement !== hiddenScannerRef.value))) {
    return
  }

  // Si el escaneo está en pausa por el operador, ignorar
  if (isPaused.value) {
    return
  }

  const now = Date.now()

  // Al detectar 'Enter' (o scancode 13), el lector USB-HID ha finalizado la transmisión
  if (e.key === 'Enter' || e.keyCode === 13) {
    const raw = (barcodeBuffer.trim() || hiddenBuffer.value.trim())
    barcodeBuffer = ''
    hiddenBuffer.value = ''

    if (raw.length >= 2) {
      e.preventDefault()
      const normalized = normalizeQrPayload(raw)
      onScanSuccess(normalized)
    }
    return
  }

  // Umbral entre teclas (600ms para admitir lectores USB con ráfagas más espaciadas o buffering)
  if (now - lastKeyTime > 600) {
    barcodeBuffer = ''
  }
  lastKeyTime = now

  // Acumular caracteres imprimibles de 1 carácter
  if (e.key && e.key.length === 1) {
    barcodeBuffer += e.key
  }
}

function onHiddenInputEnter() {
  const raw = (hiddenBuffer.value.trim() || barcodeBuffer.trim())
  hiddenBuffer.value = ''
  barcodeBuffer = ''
  if (raw.length >= 2) {
    const normalized = normalizeQrPayload(raw)
    onScanSuccess(normalized)
  }
}

function toggleManualInput() {
  showManualInput.value = !showManualInput.value
  if (showManualInput.value) {
    setTimeout(() => {
      manualInputRef.value?.focus()
    }, 100)
  } else {
    focusHiddenScanner()
  }
}

function onManualSubmit() {
  const raw = manualCodeInput.value.trim()
  if (!raw) return
  manualCodeInput.value = ''
  if (manualInputRef.value) manualInputRef.value.blur()
  const normalized = normalizeQrPayload(raw)
  onScanSuccess(normalized)
  focusHiddenScanner()
}

async function togglePauseScan() {
  isPaused.value = !isPaused.value
  store.isPaused = isPaused.value
  if (isPaused.value) {
    scanState.value = 'idle'
    if (isCameraMode.value) {
      await stopCameraScanner()
      scanFeedbackMessage.value = 'Cámara pausada y liberada. Haz clic en "Reanudar Escaneo" para continuar.'
      showLiveToast('Cámara Pausada', 'La cámara de respaldo se detuvo y liberó temporalmente.', 'info')
    } else {
      scanFeedbackMessage.value = 'Escaneo en pausa. Haz clic en "Reanudar Escaneo" para continuar.'
      showLiveToast('Terminal Pausada', 'Las lecturas del lector óptico USB están suspendidas temporalmente.', 'info')
    }
  } else {
    if (isCameraMode.value) {
      scanFeedbackMessage.value = 'Reactivando cámara de respaldo...'
      showLiveToast('Terminal Activa', 'Reactivando cámara de respaldo para capturar asistencias.', 'success')
      await startCameraScanner(activeCameraId.value)
    } else {
      scanFeedbackMessage.value = 'Listo para escanear credencial oficial'
      showLiveToast('Terminal Activa', 'Lector USB listo para capturar asistencias.', 'success')
      focusHiddenScanner()
    }
  }
}

// --- PROCESAMIENTO AUTOMÁTICO DE LECTURA QR ---
function onScanSuccess(credentialText) {
  if (isPaused.value) return
  if (!credentialText || typeof credentialText !== 'string') return

  const cleanText = credentialText.trim()
  if (!cleanText) return

  const now = Date.now()
  const lastScanTime = recentScans.get(cleanText) || 0

  // 1. Verificación de Cooldown (evitar re-envíos inmediatos en bucle por el lente físico)
  if (now - lastScanTime < COOLDOWN_MS) {
    scanFeedbackMessage.value = `Lectura reciente detectada (${cleanText.slice(0, 10)}...). Enfriamiento activo de 2.5s.`
    showLiveToast('Lectura Repetida', 'Este código fue escaneado hace un instante.', 'already')
    playTone('already')
    return
  }

  // Registrar timestamp para el debounce
  recentScans.set(cleanText, now)

  // Ejecutar proceso automático de registro
  processQrAttendance(cleanText)
}

async function processQrAttendance(credentialText) {
  scanState.value = 'processing'
  scanFeedbackMessage.value = 'Validando credencial con el servidor...'
  lastScanDetail.value = null

  if (feedbackResetTimeout) clearTimeout(feedbackResetTimeout)

  const currentTimeStr = new Date().toLocaleTimeString('es-MX', { hour12: false })

  try {
    const data = await registrarAsistenciaQr(credentialText)

    // Detectar si la asistencia ya existía previamente hoy
    const isAlready = data.yaRegistrado === true || store.scanHistory.some(
      s => s.matricula && s.matricula === data.matricula && s.grupo === data.grupo && s.badgeStatus !== 'error'
    )

    let badgeStatus = 'success'
    let badgeLabel = 'Asistencia registrada'

    if (data.estado === 'RETARDO') {
      badgeLabel = 'Retardo registrado'
    }

    if (isAlready) {
      badgeStatus = 'already'
      badgeLabel = 'Ya registrado hoy'
      scanState.value = 'already'
      const feedbackMsg = data.mensaje || `El alumno(a) ${data.alumno} ya cuenta con asistencia hoy en ${data.grupo}.`
      scanFeedbackMessage.value = feedbackMsg
      showLiveToast('Ya Registrado Hoy', feedbackMsg, 'already')
      playTone('already')
    } else {
      scanState.value = 'success'
      const feedbackMsg = data.mensaje || (data.estado === 'RETARDO'
        ? `¡Retardo registrado para ${data.alumno} (${data.grupo})!`
        : `¡Asistencia confirmada para ${data.alumno} (${data.grupo})!`)
      scanFeedbackMessage.value = feedbackMsg
      showLiveToast(data.estado === 'RETARDO' ? 'Retardo Registrado' : '¡Asistencia Registrada!', feedbackMsg, 'success')
      playTone('success')
    }

    lastScanDetail.value = {
      alumno: data.alumno || 'Estudiante',
      matricula: data.matricula || 'ALU-REG',
      grupo: data.grupo || 'Taller General',
      fotoUrl: data.fotoUrl || '',
      hora: currentTimeStr,
      badgeStatus,
      badgeLabel,
      detail: data.mensaje || (data.estado ? `Estado: ${data.estado}` : 'Registro validado en sistema')
    }

    // Agregar registro al historial de Pinia
    store.addScan({
      alumno: data.alumno || 'Estudiante',
      matricula: data.matricula || 'ALU-REG',
      grupo: data.grupo || 'Taller General',
      fotoUrl: data.fotoUrl || '',
      hora: currentTimeStr,
      badgeStatus,
      badgeLabel,
      detail: data.mensaje || (data.estado ? `Estado: ${data.estado}` : 'Registro validado'),
      rawCode: credentialText
    })

  } catch (err) {
    const errorMsg = err.message || 'Error al validar credencial con el servidor'
    const isInactiveBlocked =
      errorMsg.includes('Asistencia bloqueada') ||
      errorMsg.includes('dado de baja') ||
      errorMsg.includes('INACTIVO')

    scanState.value = 'error'
    scanFeedbackMessage.value = errorMsg
    showLiveToast(isInactiveBlocked ? 'Asistencia Bloqueada' : 'Registro No Válido', errorMsg, 'error')
    playTone('error')

    let badgeLabel = 'Rechazado'
    if (isInactiveBlocked) {
      badgeLabel = 'Alumno INACTIVO'
    } else if (errorMsg.includes('Fuera de horario')) {
      badgeLabel = 'Fuera de Horario'
    } else if (errorMsg.includes('Sin clase programada hoy') || errorMsg.includes('Sin clase hoy')) {
      badgeLabel = 'Sin Clase Hoy'
    } else if (errorMsg.includes('no cuenta con inscripciones')) {
      badgeLabel = 'Sin Inscripción'
    } else if (errorMsg.includes('no encontrada') || errorMsg.includes('inválida')) {
      badgeLabel = 'QR no Encontrado'
    }

    const rejectedTitle = isInactiveBlocked ? 'Alumno Dado de Baja (INACTIVO)' : 'Credencial Rechazada'

    lastScanDetail.value = {
      alumno: rejectedTitle,
      matricula: credentialText.length <= 18 ? credentialText : credentialText.slice(0, 18) + '...',
      grupo: isInactiveBlocked ? 'Asistencia bloqueada por estatus INACTIVO' : 'Validación no completada',
      hora: currentTimeStr,
      badgeStatus: 'error',
      badgeLabel,
      detail: errorMsg
    }

    store.addScan({
      alumno: rejectedTitle,
      matricula: credentialText.length <= 18 ? credentialText : credentialText.slice(0, 18) + '...',
      grupo: isInactiveBlocked ? 'Asistencia bloqueada por estatus INACTIVO' : 'Validación no completada',
      hora: currentTimeStr,
      badgeStatus: 'error',
      badgeLabel,
      detail: errorMsg,
      rawCode: credentialText
    })
  } finally {
    // Restaurar el visor a estado 'idle' después de 5 segundos
    feedbackResetTimeout = setTimeout(() => {
      if (scanState.value !== 'idle' && !isPaused.value) {
        scanState.value = 'idle'
        scanFeedbackMessage.value = 'Listo para el siguiente alumno...'
        lastScanDetail.value = null
      }
    }, 5000)
    focusHiddenScanner()
  }
}

// --- WEB AUDIO API: GENERACIÓN DE TONOS DE CONFIRMACIÓN ---
function playTone(type = 'success') {
  if (!store.soundEnabled) return
  try {
    const AudioContext = window.AudioContext || window.webkitAudioContext
    if (!AudioContext) return
    const ctx = new AudioContext()

    if (type === 'success') {
      const osc = ctx.createOscillator()
      const gain = ctx.createGain()
      osc.type = 'sine'
      osc.frequency.setValueAtTime(880, ctx.currentTime)
      osc.frequency.exponentialRampToValueAtTime(1320, ctx.currentTime + 0.12)
      gain.gain.setValueAtTime(0.18, ctx.currentTime)
      gain.gain.exponentialRampToValueAtTime(0.01, ctx.currentTime + 0.16)
      osc.connect(gain)
      gain.connect(ctx.destination)
      osc.start()
      osc.stop(ctx.currentTime + 0.16)
    } else if (type === 'already') {
      const osc = ctx.createOscillator()
      const gain = ctx.createGain()
      osc.type = 'triangle'
      osc.frequency.setValueAtTime(659.25, ctx.currentTime)
      gain.gain.setValueAtTime(0.12, ctx.currentTime)
      gain.gain.exponentialRampToValueAtTime(0.01, ctx.currentTime + 0.14)
      osc.connect(gain)
      gain.connect(ctx.destination)
      osc.start()
      osc.stop(ctx.currentTime + 0.14)
    } else {
      const osc = ctx.createOscillator()
      const gain = ctx.createGain()
      osc.type = 'sawtooth'
      osc.frequency.setValueAtTime(440, ctx.currentTime)
      osc.frequency.linearRampToValueAtTime(311, ctx.currentTime + 0.2)
      gain.gain.setValueAtTime(0.14, ctx.currentTime)
      gain.gain.exponentialRampToValueAtTime(0.01, ctx.currentTime + 0.22)
      osc.connect(gain)
      gain.connect(ctx.destination)
      osc.start()
      osc.stop(ctx.currentTime + 0.22)
    }
  } catch (err) {
    console.debug('Web Audio API no disponible:', err)
  }
}

// Rol del usuario activo para el botón de regreso
const currentUser = computed(() => {
  try {
    const raw = localStorage.getItem('casa-cultura-user') || sessionStorage.getItem('casa-cultura-user')
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
})

function goBackHome() {
  const role = String(currentUser.value?.rol || '').replace('ROLE_', '')
  if (role === 'SUPER_ADMIN') {
    router.push('/admin/dashboard')
  } else if (role === 'SUPERVISOR') {
    router.push('/supervisor')
  } else if (role === 'DOCENTE') {
    router.push('/docente')
  } else {
    router.push('/')
  }
}

// --- CICLO DE VIDA ---
onMounted(() => {
  window.addEventListener('keydown', onGlobalKeydown)
  window.addEventListener('focus', handleWindowFocus)
  window.addEventListener('blur', handleWindowBlur)
  if (typeof document !== 'undefined') {
    document.addEventListener('visibilitychange', handleVisibilityChange)
  }
  focusHiddenScanner()
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onGlobalKeydown)
  window.removeEventListener('focus', handleWindowFocus)
  window.removeEventListener('blur', handleWindowBlur)
  if (typeof document !== 'undefined') {
    document.removeEventListener('visibilitychange', handleVisibilityChange)
  }
  if (feedbackResetTimeout) clearTimeout(feedbackResetTimeout)
  if (toastTimeout) clearTimeout(toastTimeout)
  stopCameraScanner()
})
</script>

<template>
  <div class="asistencia-qr-page">
    <!-- Notificación Toast Flotante Inmediata -->
    <transition name="toast-pop">
      <div v-if="liveToast.show" class="live-scan-toast" :class="'toast-' + liveToast.type">
        <div class="toast-icon-box">
          <CheckCircle2 v-if="liveToast.type === 'success'" :size="20" />
          <Info v-else-if="liveToast.type === 'already'" :size="20" />
          <AlertTriangle v-else :size="20" />
        </div>
        <div class="toast-body">
          <strong>{{ liveToast.title }}</strong>
          <span>{{ liveToast.message }}</span>
        </div>
      </div>
    </transition>

    <!-- Top Bar de Navegación y Encabezado Institucional -->
    <header class="scanner-top-bar">
      <div class="top-bar-left">
        <button
          type="button"
          class="btn-back-home"
          title="Regresar al panel principal"
          @click="goBackHome"
        >
          <ArrowLeft :size="18" />
          <span>Volver al Inicio</span>
        </button>

        <div class="title-branding">
          <div class="brand-icon-box">
            <QrCode :size="22" />
          </div>
          <div>
            <h1>Control de Asistencia QR</h1>
            <p>{{ allowCamera ? 'Terminal protegida de asistencia • Lector USB-HID y Cámara de Respaldo' : 'Terminal de escaneo institucional • Lector Óptico USB-HID' }}</p>
          </div>
        </div>
      </div>

      <div class="top-bar-actions">
        <!-- Alternador de sonido Web Audio API -->
        <button
          type="button"
          class="audio-toggle-btn"
          :class="{ 'muted': !store.soundEnabled }"
          :title="store.soundEnabled ? 'Silenciar pitido' : 'Activar pitido'"
          @click="store.toggleSound"
        >
          <Volume2 v-if="store.soundEnabled" :size="18" />
          <VolumeX v-else :size="18" />
          <span>{{ store.soundEnabled ? 'Audio Activado' : 'Silenciado' }}</span>
        </button>

        <span class="live-pill">
          <span class="live-dot" :class="{ 'paused-dot': isPaused }"></span>
          {{ isPaused ? 'Escáner en Pausa' : 'Terminal en Vivo' }}
        </span>
      </div>
    </header>

    <!-- Layout Principal: 2 Columnas (Lector Óptico Izquierda + Historial Derecha) -->
    <main class="scanner-layout-grid">
      <!-- ======================================================== -->
      <!-- COLUMNA IZQUIERDA: LECTOR ÓPTICO USB-HID                 -->
      <!-- ======================================================== -->
      <section class="usb-reader-card">
        <!-- Input invisible auto-enfocado para captura USB-HID -->
        <input
          ref="hiddenScannerRef"
          v-model="hiddenBuffer"
          type="text"
          class="sr-only-scanner-input"
          tabindex="-1"
          aria-hidden="true"
          autocomplete="off"
          @keydown.enter.prevent="onHiddenInputEnter"
        />

        <!-- Selector de Modo (EXCLUSIVO para roles autorizados: Super Admin y Supervisor) -->
        <div
          v-if="allowCamera"
          class="scanner-mode-switcher"
          role="tablist"
          aria-label="Selector de modo de escaneo"
          data-testid="scanner-mode-switcher"
        >
          <button
            type="button"
            role="tab"
            :aria-selected="scanMode === 'usb'"
            class="mode-tab-btn"
            :class="{ 'is-active': scanMode === 'usb' }"
            data-testid="mode-btn-usb"
            @click="setScanMode('usb')"
          >
            <Usb :size="16" />
            <span>Lector Óptico USB-HID</span>
          </button>

          <button
            type="button"
            role="tab"
            :aria-selected="scanMode === 'camera'"
            class="mode-tab-btn"
            :class="{ 'is-active': scanMode === 'camera' }"
            data-testid="mode-btn-camera"
            @click="setScanMode('camera')"
          >
            <Camera :size="16" />
            <span>Cámara (Respaldo)</span>
          </button>
        </div>

        <div class="card-header-row">
          <div class="section-badge">
            <Camera v-if="isCameraMode" :size="16" />
            <Usb v-else :size="16" />
            <span>{{ isCameraMode ? 'Cámara (Respaldo)' : 'Lector Óptico USB-HID' }}</span>
          </div>

          <div
            class="connection-status-pill"
            :class="scannerStatus.statusClass"
            :title="scannerStatus.sublabel"
            role="status"
            tabindex="0"
            @click="focusHiddenScanner"
            @keydown.enter="focusHiddenScanner"
          >
            <span class="status-pulse-dot" :class="scannerStatus.dotClass"></span>
            <span>{{ scannerStatus.label }}</span>
          </div>
        </div>

        <!-- Visor / Escenario Visual del Lector Óptico o Cámara de Respaldo -->
        <div
          class="optical-stage"
          :class="[
            'state-' + scanState,
            { 'is-paused': isPaused, 'is-camera-mode': isCameraMode }
          ]"
          @click="focusHiddenScanner"
        >
          <!-- MODO CÁMARA DE RESPALDO (SOLO RUTA PROTEGIDA) -->
          <template v-if="isCameraMode">
            <!-- Contenedor del stream de video de html5-qrcode -->
            <div
              v-show="!isPaused && cameraStatus !== 'error'"
              :id="cameraReaderId"
              ref="cameraContainerRef"
              class="camera-reader-viewport"
              data-testid="camera-reader-viewport"
            ></div>

            <!-- Barra flotante para cambiar de cámara cuando hay más de una -->
            <div
              v-if="!isPaused && cameraStatus === 'active' && availableCameras.length > 1"
              class="camera-controls-bar"
            >
              <button
                type="button"
                class="btn-switch-camera"
                data-testid="btn-switch-camera"
                @click.stop="switchCamera"
              >
                <SwitchCamera :size="15" />
                <span>Cambiar Cámara</span>
              </button>
            </div>

            <!-- ESTADO EN PAUSA (Cámara liberada) -->
            <div v-if="isPaused" class="stage-overlay stage-paused">
              <div class="paused-icon-circle">
                <Pause :size="42" />
              </div>
              <h3>Escaneo en Pausa</h3>
              <p>La cámara de respaldo está detenida y liberada temporalmente.</p>
              <button type="button" class="btn-resume-inline" @click.stop="togglePauseScan">
                <Play :size="15" />
                <span>Reanudar Escaneo</span>
              </button>
            </div>

            <!-- ESTADO ERROR DE CÁMARA -->
            <div v-else-if="cameraStatus === 'error'" class="stage-overlay camera-error-stage" data-testid="camera-error-box">
              <div class="feedback-badge-circle badge-error">
                <VideoOff :size="38" />
              </div>
              <h3 class="feedback-title">Cámara No Disponible</h3>
              <p class="feedback-detail-text">{{ cameraError }}</p>
              <div class="camera-error-actions">
                <button
                  type="button"
                  class="btn-resume-inline"
                  data-testid="btn-retry-camera"
                  @click.stop="startCameraScanner(activeCameraId)"
                >
                  <RefreshCw :size="15" />
                  <span>Reintentar Cámara</span>
                </button>
                <button
                  type="button"
                  class="btn-fallback-usb"
                  @click.stop="setScanMode('usb')"
                >
                  <Usb :size="15" />
                  <span>Usar Lector USB-HID</span>
                </button>
              </div>
            </div>

            <!-- ESTADO INICIANDO CÁMARA -->
            <div v-else-if="cameraStatus === 'starting'" class="stage-overlay camera-loading-overlay">
              <RefreshCw :size="44" class="spin-icon text-amber" />
              <h3>Iniciando Cámara de Respaldo</h3>
              <p>Solicitando permiso del navegador y priorizando cámara trasera...</p>
            </div>

            <!-- OVERLAY DE FEEDBACK INMEDIATO SOBRE LA CÁMARA -->
            <div
              v-else-if="scanState === 'processing'"
              class="camera-feedback-overlay overlay-processing"
            >
              <RefreshCw :size="42" class="spin-icon text-amber" />
              <h3>Validando Credencial</h3>
              <p>Consultando base de datos y horarios de clase...</p>
            </div>

            <div
              v-else-if="scanState !== 'idle' && lastScanDetail"
              class="camera-feedback-overlay"
              :class="'stage-' + scanState"
            >
              <div class="feedback-badge-circle" :class="'badge-' + scanState">
                <CheckCircle2 v-if="scanState === 'success'" :size="36" />
                <Info v-else-if="scanState === 'already'" :size="36" />
                <XCircle v-else :size="36" />
              </div>

              <h3 class="feedback-title">
                {{ scanState === 'success' ? (lastScanDetail.badgeLabel.includes('Retardo') ? '¡Retardo Registrado!' : '¡Asistencia Registrada!') : scanState === 'already' ? 'Ya Registrado Hoy' : 'Registro No Permitido' }}
              </h3>

              <div class="student-scan-preview">
                <div class="preview-avatar">
                  <img v-if="lastScanDetail.fotoUrl" :src="lastScanDetail.fotoUrl" alt="Foto alumno" class="avatar-img" />
                  <div v-else class="avatar-fallback">
                    <User :size="24" />
                  </div>
                </div>
                <div class="preview-info">
                  <strong>{{ lastScanDetail.alumno }}</strong>
                  <span class="preview-sub">{{ lastScanDetail.matricula }} &bull; {{ lastScanDetail.grupo }}</span>
                  <span class="preview-time"><Clock :size="12" /> {{ lastScanDetail.hora }}</span>
                </div>
              </div>

              <p class="feedback-detail-text">{{ lastScanDetail.detail }}</p>
            </div>
          </template>

          <!-- MODO LECTOR ÓPTICO USB-HID (POR DEFECTO / ÚNICO EN RUTA PÚBLICA) -->
          <template v-else>
            <!-- ESTADO EN PAUSA -->
            <div v-if="isPaused" class="stage-overlay stage-paused">
              <div class="paused-icon-circle">
                <Pause :size="42" />
              </div>
              <h3>Escaneo en Pausa</h3>
              <p>Las lecturas del escáner óptico USB están siendo ignoradas temporalmente.</p>
              <button type="button" class="btn-resume-inline" @click.stop="togglePauseScan">
                <Play :size="15" />
                <span>Reanudar Escaneo</span>
              </button>
            </div>

            <!-- ESTADO PROCESANDO -->
            <div v-else-if="scanState === 'processing'" class="stage-overlay stage-processing">
              <RefreshCw :size="52" class="spin-icon text-amber" />
              <h3>Validando Credencial</h3>
              <p>Consultando base de datos y horarios de clase...</p>
            </div>

            <!-- ESTADO ÉXITO / REPETIDO / ERROR (FEEDBACK VISUAL DESTACADO) -->
            <div v-else-if="scanState !== 'idle' && lastScanDetail" class="stage-overlay" :class="'stage-' + scanState">
              <div class="feedback-badge-circle" :class="'badge-' + scanState">
                <CheckCircle2 v-if="scanState === 'success'" :size="42" />
                <Info v-else-if="scanState === 'already'" :size="42" />
                <XCircle v-else :size="42" />
              </div>

              <h3 class="feedback-title">
                {{ scanState === 'success' ? (lastScanDetail.badgeLabel.includes('Retardo') ? '¡Retardo Registrado!' : '¡Asistencia Registrada!') : scanState === 'already' ? 'Ya Registrado Hoy' : 'Registro No Permitido' }}
              </h3>

              <div class="student-scan-preview">
                <div class="preview-avatar">
                  <img v-if="lastScanDetail.fotoUrl" :src="lastScanDetail.fotoUrl" alt="Foto alumno" class="avatar-img" />
                  <div v-else class="avatar-fallback">
                    <User :size="24" />
                  </div>
                </div>
                <div class="preview-info">
                  <strong>{{ lastScanDetail.alumno }}</strong>
                  <span class="preview-sub">{{ lastScanDetail.matricula }} &bull; {{ lastScanDetail.grupo }}</span>
                  <span class="preview-time"><Clock :size="12" /> {{ lastScanDetail.hora }}</span>
                </div>
              </div>

              <p class="feedback-detail-text">{{ lastScanDetail.detail }}</p>
            </div>

            <!-- ESTADO REPOSO / LISTO PARA ESCANEAR -->
            <div v-else class="stage-idle-content">
              <div class="scanner-optical-target">
                <div class="target-corners">
                  <span class="corner top-left"></span>
                  <span class="corner top-right"></span>
                  <span class="corner bottom-left"></span>
                  <span class="corner bottom-right"></span>
                </div>

                <!-- Haz de luz óptico simulado -->
                <div class="optical-beam"></div>

                <div class="qr-target-center">
                  <ScanLine :size="58" class="scan-icon-ambient" />
                </div>
              </div>

              <div class="idle-text-block">
                <h3>Listo para Escanear</h3>
                <p>Pasa el código QR de la credencial oficial frente al lector óptico USB.</p>
                <div class="keyboard-mode-indicator">
                  <span class="key-tag">Plug &amp; Play</span>
                  <span>Captura automática de alta velocidad</span>
                </div>
              </div>
            </div>
          </template>
        </div>

        <!-- Barra de Estado y Mensaje en Tiempo Real -->
        <div class="scanner-status-strip" :class="'status-' + scanState">
          <div class="status-icon-wrap">
            <CheckCircle2 v-if="scanState === 'success'" :size="20" />
            <Info v-else-if="scanState === 'already'" :size="20" />
            <XCircle v-else-if="scanState === 'error'" :size="20" />
            <RefreshCw v-else-if="scanState === 'processing'" :size="20" class="spin-icon" />
            <Camera v-else-if="isCameraMode" :size="20" />
            <Sparkles v-else :size="20" />
          </div>
          <div class="status-text-wrap">
            <strong v-if="scanState === 'success'">¡Lectura Exitosa!</strong>
            <strong v-else-if="scanState === 'already'">Aviso de Registro</strong>
            <strong v-else-if="scanState === 'error'">Atención / Rechazo</strong>
            <strong v-else-if="scanState === 'processing'">Verificando en Sistema...</strong>
            <template v-else-if="isCameraMode">
              <strong v-if="cameraStatus === 'error'" class="text-amber">Error en cámara de respaldo</strong>
              <strong v-else-if="isPaused">Cámara en pausa</strong>
              <strong v-else-if="cameraStatus === 'starting'">Iniciando cámara de respaldo...</strong>
              <strong v-else>Cámara de respaldo lista</strong>
              <span>{{ cameraStatus === 'error' ? cameraError : scanFeedbackMessage }}</span>
            </template>
            <template v-else>
              <strong v-if="!isWindowFocused && !isPaused" class="text-amber">Ventana sin foco — Haz clic para activar</strong>
              <strong v-else>Listo para escanear</strong>
              <span>{{ !isWindowFocused && !isPaused ? 'Haz clic en cualquier área de la pantalla para que el lector USB envíe los datos a la terminal' : scanFeedbackMessage }}</span>
            </template>
          </div>
        </div>

        <!-- Controles de Operación del Lector -->
        <div class="reader-action-controls">
          <button
            type="button"
            class="control-btn"
            :class="isPaused ? 'btn-resume' : 'btn-pause'"
            @click="togglePauseScan"
          >
            <Play v-if="isPaused" :size="16" />
            <Pause v-else :size="16" />
            <span>{{ isPaused ? 'Reanudar Escaneo' : 'Pausar Escaneo' }}</span>
          </button>

          <button
            type="button"
            class="control-btn btn-manual-toggle"
            :class="{ 'is-active': showManualInput }"
            @click="toggleManualInput"
          >
            <Keyboard :size="16" />
            <span>Ingreso Manual</span>
            <ChevronUp v-if="showManualInput" :size="14" />
            <ChevronDown v-else :size="14" />
          </button>
        </div>

        <!-- Panel Desplegable de Ingreso Manual Opcional -->
        <transition name="fade-slide">
          <div v-if="showManualInput" class="manual-input-panel">
            <div class="manual-panel-header">
              <span class="manual-title">
                <Keyboard :size="14" />
                Ingreso por teclado / credencial dañada:
              </span>
              <small class="manual-hint">Escribe la matrícula o código y presiona Enter o Registrar</small>
            </div>
            <form @submit.prevent="onManualSubmit" class="manual-form-row">
              <input
                ref="manualInputRef"
                v-model="manualCodeInput"
                type="text"
                class="manual-text-input"
                placeholder="Escribe o pega UUID o matrícula (ej. ALU-2026-0001)..."
              />
              <button
                type="submit"
                class="btn-manual-submit"
                :disabled="!manualCodeInput.trim() || scanState === 'processing'"
              >
                <Send :size="14" />
                <span>Registrar</span>
              </button>
            </form>
          </div>
        </transition>
      </section>

      <!-- ======================================================== -->
      <!-- COLUMNA DERECHA: HISTORIAL EN TIEMPO REAL               -->
      <!-- ======================================================== -->
      <section class="history-card">
        <div class="history-header">
          <div class="history-title-box">
            <div class="badge-total-scans">
              <span>{{ store.totalScans }}</span>
            </div>
            <div>
              <h2>Historial de la Sesión</h2>
              <p>Registro de lecturas capturadas en esta jornada</p>
            </div>
          </div>

          <div class="history-actions" v-if="store.scanHistory.length > 0">
            <button
              type="button"
              class="btn-clear-history"
              title="Limpiar lista de la sesión"
              @click="store.clearHistory"
            >
              <Trash2 :size="15" />
              <span>Limpiar</span>
            </button>
          </div>
        </div>

        <!-- Métricas Rápidas del Historial -->
        <div class="quick-metrics-row">
          <div class="metric-chip chip-success">
            <strong>{{ store.successScans }}</strong>
            <span>Registrados</span>
          </div>
          <div class="metric-chip chip-already">
            <strong>{{ store.alreadyScans }}</strong>
            <span>Repetidos</span>
          </div>
          <div class="metric-chip chip-error">
            <strong>{{ store.errorScans }}</strong>
            <span>Incidentes</span>
          </div>
        </div>

        <!-- Lista / Tabla Dinámica del Historial -->
        <div class="history-list-wrapper">
          <!-- Estado vacío -->
          <div v-if="store.scanHistory.length === 0" class="empty-history-state">
            <div class="empty-qr-icon">
              <QrCode :size="48" />
            </div>
            <h4>Esperando lecturas de códigos QR</h4>
            <p>Pasa el código QR impreso o digital de la credencial frente al lector óptico USB para registrar la asistencia automáticamente.</p>
          </div>

          <!-- Elementos del historial -->
          <transition-group name="list-stagger" tag="ul" class="history-items-list" v-else>
            <li
              v-for="item in store.scanHistory"
              :key="item.id"
              class="history-item-row"
              :class="'row-' + item.badgeStatus"
            >
              <!-- Avatar / Foto -->
              <div class="item-avatar">
                <img
                  v-if="item.fotoUrl"
                  :src="item.fotoUrl"
                  alt="Foto del alumno"
                  class="avatar-img"
                />
                <div v-else class="avatar-fallback">
                  <User :size="18" />
                </div>
              </div>

              <!-- Información del Alumno y Taller -->
              <div class="item-details">
                <div class="item-primary-line">
                  <strong class="student-name">{{ item.alumno }}</strong>
                  <span class="student-matricula">{{ item.matricula }}</span>
                </div>

                <div class="item-secondary-line">
                  <span class="group-name">
                    <BookOpen :size="13" />
                    <span>{{ item.grupo }}</span>
                  </span>
                  <span class="time-stamp">
                    <Clock :size="13" />
                    <span>{{ item.hora }}</span>
                  </span>
                </div>

                <div v-if="item.detail" class="item-extra-detail">
                  <small>{{ item.detail }}</small>
                </div>
              </div>

              <!-- Badge de Estado de Registro -->
              <div class="item-badge-wrap">
                <span
                  class="status-pill"
                  :class="'pill-' + item.badgeStatus"
                >
                  <CheckCircle2 v-if="item.badgeStatus === 'success'" :size="12" />
                  <Info v-else-if="item.badgeStatus === 'already'" :size="12" />
                  <XCircle v-else :size="12" />
                  <span>{{ item.badgeLabel }}</span>
                </span>
              </div>
            </li>
          </transition-group>
        </div>
      </section>
    </main>
  </div>
</template>

<style scoped>
.asistencia-qr-page {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 20px;
  min-height: 100vh;
  padding: 24px;
  background: #f1f5f9;
  color: #0f172a;
}

/* NOTIFICACIÓN FLOTANTE (LIVE TOAST) */
.live-scan-toast {
  position: fixed;
  top: 24px;
  right: 24px;
  z-index: 9999;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 20px;
  border-radius: 14px;
  box-shadow: 0 10px 30px rgba(15, 23, 42, 0.18);
  font-size: 13.5px;
  max-width: 420px;
  backdrop-filter: blur(8px);
}

.toast-success {
  background: #065f46;
  color: #ffffff;
  border: 1px solid #10b981;
}

.toast-already {
  background: #0369a1;
  color: #ffffff;
  border: 1px solid #0284c7;
}

.toast-error {
  background: #991b1b;
  color: #ffffff;
  border: 1px solid #ef4444;
}

.toast-info {
  background: #1e293b;
  color: #ffffff;
  border: 1px solid #334155;
}

.toast-icon-box {
  flex-shrink: 0;
  display: flex;
  align-items: center;
}

.toast-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.toast-body strong {
  font-size: 14px;
  font-weight: 700;
}

.toast-body span {
  font-size: 12px;
  opacity: 0.92;
  line-height: 1.35;
}

.toast-pop-enter-active,
.toast-pop-leave-active {
  transition: all 0.3s cubic-bezier(0.16, 1, 0.3, 1);
}

.toast-pop-enter-from,
.toast-pop-leave-to {
  opacity: 0;
  transform: translateY(-16px) scale(0.95);
}

/* INPUT INVISIBLE DE CAPTURA USB */
.sr-only-scanner-input {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border-width: 0;
  opacity: 0;
}

/* TOP BAR */
.scanner-top-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: #ffffff;
  padding: 16px 24px;
  border-radius: 16px;
  border: 1px solid #e2e8f0;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.04);
}

.top-bar-left {
  display: flex;
  align-items: center;
  gap: 20px;
}

.btn-back-home {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 8px 16px;
  border-radius: 10px;
  background: #f8fafc;
  color: #334155;
  border: 1px solid #cbd5e1;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
}

.btn-back-home:hover {
  background: #e2e8f0;
  color: #0f172a;
  transform: translateX(-2px);
}

.title-branding {
  display: flex;
  align-items: center;
  gap: 12px;
}

.brand-icon-box {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: linear-gradient(135deg, #1e40af 0%, #3b82f6 100%);
  color: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.25);
}

.title-branding h1 {
  margin: 0;
  font-size: 20px;
  font-weight: 800;
  letter-spacing: -0.02em;
  color: #0f172a;
}

.title-branding p {
  margin: 2px 0 0;
  font-size: 12.5px;
  color: #64748b;
}

.top-bar-actions {
  display: flex;
  align-items: center;
  gap: 14px;
}

.audio-toggle-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 8px 14px;
  border-radius: 10px;
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #334155;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
}

.audio-toggle-btn:hover {
  background: #f8fafc;
  border-color: #94a3b8;
}

.audio-toggle-btn.muted {
  background: #fef2f2;
  color: #b91c1c;
  border-color: #fecaca;
}

.live-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 14px;
  border-radius: 20px;
  background: #ecfdf5;
  color: #065f46;
  border: 1px solid #a7f3d0;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.3px;
}

.live-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #10b981;
  box-shadow: 0 0 0 0 rgba(16, 185, 129, 0.7);
  animation: live-pulse 2s infinite;
}

.live-dot.paused-dot {
  background: #f59e0b;
  box-shadow: none;
  animation: none;
}

@keyframes live-pulse {
  0% { transform: scale(0.95); box-shadow: 0 0 0 0 rgba(16, 185, 129, 0.7); }
  70% { transform: scale(1); box-shadow: 0 0 0 6px rgba(16, 185, 129, 0); }
  100% { transform: scale(0.95); box-shadow: 0 0 0 0 rgba(16, 185, 129, 0); }
}

/* GRID PRINCIPAL */
.scanner-layout-grid {
  display: grid;
  grid-template-columns: 460px 1fr;
  gap: 24px;
  align-items: start;
}

@media (max-width: 1080px) {
  .scanner-layout-grid {
    grid-template-columns: 1fr;
  }
}

/* TARJETA LECTOR ÓPTICO USB (IZQUIERDA) */
.usb-reader-card {
  background: #ffffff;
  border-radius: 18px;
  border: 1px solid #e2e8f0;
  padding: 22px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  box-shadow: 0 4px 16px rgba(15, 23, 42, 0.04);
}

.card-header-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.section-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 700;
  color: #1e40af;
  background: #eff6ff;
  padding: 5px 12px;
  border-radius: 8px;
}

.connection-status-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 12px;
  border-radius: 20px;
  font-size: 11.5px;
  font-weight: 600;
  transition: all 0.2s ease;
  user-select: none;
}

.connection-status-pill.status-ready {
  background: #ecfdf5;
  color: #065f46;
  border: 1px solid #a7f3d0;
  cursor: default;
}

.connection-status-pill.status-unfocused {
  background: #fffbeb;
  color: #92400e;
  border: 1px solid #fde68a;
  cursor: pointer;
  box-shadow: 0 0 10px rgba(245, 158, 11, 0.25);
}

.connection-status-pill.status-paused {
  background: #f1f5f9;
  color: #475569;
  border: 1px solid #cbd5e1;
  cursor: pointer;
}

.status-pulse-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.status-pulse-dot.dot-ready {
  background: #10b981;
  box-shadow: 0 0 8px rgba(16, 185, 129, 0.7);
}

.status-pulse-dot.dot-unfocused {
  background: #f59e0b;
  box-shadow: 0 0 8px rgba(245, 158, 11, 0.7);
  animation: pulseDot 1.5s infinite;
}

.status-pulse-dot.dot-paused {
  background: #94a3b8;
}

@keyframes pulseDot {
  0% { transform: scale(0.95); opacity: 0.8; }
  50% { transform: scale(1.2); opacity: 1; }
  100% { transform: scale(0.95); opacity: 0.8; }
}

/* ESCENARIO DEL LECTOR ÓPTICO */
.optical-stage {
  position: relative;
  width: 100%;
  aspect-ratio: 1.15;
  background: #090d16;
  border-radius: 16px;
  overflow: hidden;
  border: 3px solid #cbd5e1;
  transition: all 0.3s ease;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: inset 0 2px 10px rgba(0, 0, 0, 0.4);
  cursor: pointer;
}

.optical-stage.state-idle {
  border-color: #3b82f6;
  box-shadow: 0 0 16px rgba(59, 130, 246, 0.2);
}

.optical-stage.state-processing {
  border-color: #f59e0b;
  box-shadow: 0 0 24px rgba(245, 158, 11, 0.4);
}

.optical-stage.state-success {
  border-color: #10b981;
  box-shadow: 0 0 28px rgba(16, 185, 129, 0.5);
}

.optical-stage.state-already {
  border-color: #0284c7;
  box-shadow: 0 0 24px rgba(2, 132, 199, 0.4);
}

.optical-stage.state-error {
  border-color: #ef4444;
  box-shadow: 0 0 28px rgba(239, 68, 68, 0.5);
  animation: shake 0.4s ease;
}

@keyframes shake {
  0%, 100% { transform: translateX(0); }
  25% { transform: translateX(-6px); }
  75% { transform: translateX(6px); }
}

/* CONTENIDO EN ESTADO IDLE */
.stage-idle-content {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: 24px;
  color: #ffffff;
  width: 100%;
}

.scanner-optical-target {
  position: relative;
  width: 130px;
  height: 130px;
  margin-bottom: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.target-corners {
  position: absolute;
  inset: 0;
}

.corner {
  position: absolute;
  width: 20px;
  height: 20px;
  border-color: #60a5fa;
  border-style: solid;
}

.corner.top-left {
  top: 0;
  left: 0;
  border-width: 3px 0 0 3px;
  border-top-left-radius: 6px;
}

.corner.top-right {
  top: 0;
  right: 0;
  border-width: 3px 3px 0 0;
  border-top-right-radius: 6px;
}

.corner.bottom-left {
  bottom: 0;
  left: 0;
  border-width: 0 0 3px 3px;
  border-bottom-left-radius: 6px;
}

.corner.bottom-right {
  bottom: 0;
  right: 0;
  border-width: 0 3px 3px 0;
  border-bottom-right-radius: 6px;
}

.optical-beam {
  position: absolute;
  left: 6px;
  right: 6px;
  height: 2.5px;
  background: linear-gradient(90deg, transparent, #38bdf8, #60a5fa, transparent);
  box-shadow: 0 0 10px #38bdf8;
  border-radius: 2px;
  animation: optical-sweep 2.4s infinite ease-in-out;
}

@keyframes optical-sweep {
  0% { top: 6px; opacity: 0.6; }
  50% { top: calc(100% - 8px); opacity: 1; }
  100% { top: 6px; opacity: 0.6; }
}

.scan-icon-ambient {
  color: #38bdf8;
  opacity: 0.85;
}

.idle-text-block h3 {
  margin: 0 0 6px;
  font-size: 17px;
  font-weight: 700;
  color: #f8fafc;
}

.idle-text-block p {
  margin: 0 0 12px;
  font-size: 12.5px;
  color: #94a3b8;
  max-width: 290px;
  line-height: 1.4;
}

.keyboard-mode-indicator {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 11px;
  color: #64748b;
  background: rgba(30, 41, 59, 0.6);
  padding: 4px 10px;
  border-radius: 20px;
  border: 1px solid rgba(255, 255, 255, 0.08);
}

.key-tag {
  background: #2563eb;
  color: #ffffff;
  font-weight: 700;
  padding: 2px 6px;
  border-radius: 4px;
  font-size: 10px;
}

/* OVERLAYS DE ESTADO */
.stage-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 24px;
  text-align: center;
  color: #ffffff;
}

.stage-paused {
  background: rgba(15, 23, 42, 0.92);
}

.paused-icon-circle {
  width: 64px;
  height: 64px;
  border-radius: 50%;
  background: #334155;
  color: #cbd5e1;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 12px;
}

.stage-paused h3 {
  margin: 0 0 6px;
  font-size: 18px;
  font-weight: 700;
}

.stage-paused p {
  margin: 0 0 16px;
  font-size: 12.5px;
  color: #cbd5e1;
  max-width: 260px;
}

.btn-resume-inline {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 16px;
  border-radius: 8px;
  background: #10b981;
  color: #ffffff;
  border: none;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
}

.btn-resume-inline:hover {
  background: #059669;
}

.stage-processing {
  background: rgba(15, 23, 42, 0.88);
}

.stage-processing h3 {
  margin: 14px 0 6px;
  font-size: 18px;
  font-weight: 700;
  color: #fef3c7;
}

.stage-processing p {
  margin: 0;
  font-size: 12.5px;
  color: #cbd5e1;
}

.stage-success {
  background: radial-gradient(circle at center, rgba(6, 78, 59, 0.9) 0%, rgba(9, 13, 22, 0.96) 100%);
}

.stage-already {
  background: radial-gradient(circle at center, rgba(12, 74, 110, 0.9) 0%, rgba(9, 13, 22, 0.96) 100%);
}

.stage-error {
  background: radial-gradient(circle at center, rgba(127, 29, 29, 0.9) 0%, rgba(9, 13, 22, 0.96) 100%);
}

.feedback-badge-circle {
  width: 60px;
  height: 60px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 10px;
}

.badge-success {
  background: #dcfce7;
  color: #15803d;
}

.badge-already {
  background: #e0f2fe;
  color: #0284c7;
}

.badge-error {
  background: #fee2e2;
  color: #b91c1c;
}

.feedback-title {
  margin: 0 0 12px;
  font-size: 18px;
  font-weight: 800;
  letter-spacing: -0.01em;
}

.student-scan-preview {
  display: flex;
  align-items: center;
  gap: 12px;
  background: rgba(255, 255, 255, 0.1);
  backdrop-filter: blur(8px);
  padding: 10px 14px;
  border-radius: 12px;
  border: 1px solid rgba(255, 255, 255, 0.15);
  max-width: 340px;
  width: 100%;
  text-align: left;
}

.preview-avatar {
  width: 42px;
  height: 42px;
  border-radius: 10px;
  overflow: hidden;
  background: rgba(255, 255, 255, 0.2);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.preview-avatar .avatar-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.preview-avatar .avatar-fallback {
  color: #ffffff;
}

.preview-info {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.preview-info strong {
  font-size: 13.5px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  color: #ffffff;
}

.preview-sub {
  font-size: 11.5px;
  color: #cbd5e1;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.preview-time {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  color: #94a3b8;
  margin-top: 2px;
}

.feedback-detail-text {
  margin: 10px 0 0;
  font-size: 12px;
  color: #e2e8f0;
  max-width: 320px;
}

/* STRIP DE ESTADO DEL ESCÁNER */
.scanner-status-strip {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 16px;
  border-radius: 12px;
  border: 1px solid #e2e8f0;
  background: #f8fafc;
  transition: all 0.25s ease;
}

.status-icon-wrap {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.status-text-wrap {
  display: flex;
  flex-direction: column;
}

.status-text-wrap strong {
  font-size: 13.5px;
  line-height: 1.2;
}

.status-text-wrap span {
  font-size: 12px;
  color: #64748b;
  margin-top: 2px;
}

.status-idle .status-icon-wrap {
  background: #eff6ff;
  color: #2563eb;
}

.status-processing .status-icon-wrap {
  background: #fef3c7;
  color: #d97706;
}

.status-success {
  background: #ecfdf5;
  border-color: #a7f3d0;
}

.status-success .status-icon-wrap {
  background: #dcfce7;
  color: #15803d;
}

.status-success .status-text-wrap strong {
  color: #15803d;
}

.status-already {
  background: #f0f9ff;
  border-color: #bae6fd;
}

.status-already .status-icon-wrap {
  background: #e0f2fe;
  color: #0284c7;
}

.status-already .status-text-wrap strong {
  color: #0284c7;
}

.status-error {
  background: #fef2f2;
  border-color: #fecaca;
}

.status-error .status-icon-wrap {
  background: #fee2e2;
  color: #b91c1c;
}

.status-error .status-text-wrap strong {
  color: #b91c1c;
}

.spin-icon {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

/* BOTONES DE ACCIÓN */
.reader-action-controls {
  display: flex;
  gap: 10px;
  justify-content: stretch;
}

.control-btn {
  flex: 1;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 10px 16px;
  border-radius: 10px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
  border: 1px solid #cbd5e1;
}

.btn-pause {
  background: #f8fafc;
  color: #334155;
}

.btn-pause:hover {
  background: #e2e8f0;
  color: #0f172a;
}

.btn-resume {
  background: #10b981;
  color: #ffffff;
  border-color: #10b981;
}

.btn-resume:hover {
  background: #059669;
}

.btn-manual-toggle {
  background: #ffffff;
  color: #1e40af;
  border-color: #bfdbfe;
}

.btn-manual-toggle:hover {
  background: #eff6ff;
}

.btn-manual-toggle.is-active {
  background: #dbeafe;
  border-color: #3b82f6;
  color: #1d4ed8;
}

/* PANEL INGRESO MANUAL */
.manual-input-panel {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.manual-panel-header {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.manual-title {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 700;
  color: #1e293b;
}

.manual-hint {
  font-size: 11px;
  color: #64748b;
}

.manual-form-row {
  display: flex;
  gap: 8px;
}

.manual-text-input {
  flex: 1;
  padding: 8px 12px;
  border-radius: 8px;
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #0f172a;
  font-size: 13px;
  transition: border-color 0.2s ease;
}

.manual-text-input:focus {
  outline: none;
  border-color: #2563eb;
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.15);
}

.btn-manual-submit {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 14px;
  border-radius: 8px;
  background: #2563eb;
  color: #ffffff;
  border: none;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
}

.btn-manual-submit:hover:not(:disabled) {
  background: #1d4ed8;
}

.btn-manual-submit:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.fade-slide-enter-active,
.fade-slide-leave-active {
  transition: all 0.25s ease;
}

.fade-slide-enter-from,
.fade-slide-leave-to {
  opacity: 0;
  transform: translateY(-8px);
}

/* TARJETA HISTORIAL (DERECHA) */
.history-card {
  background: #ffffff;
  border-radius: 18px;
  border: 1px solid #e2e8f0;
  padding: 22px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  box-shadow: 0 4px 16px rgba(15, 23, 42, 0.04);
  min-height: 540px;
}

.history-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-bottom: 14px;
  border-bottom: 1px solid #f1f5f9;
}

.history-title-box {
  display: flex;
  align-items: center;
  gap: 14px;
}

.badge-total-scans {
  width: 40px;
  height: 40px;
  border-radius: 12px;
  background: #eff6ff;
  color: #1d4ed8;
  font-size: 18px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1.5px solid #bfdbfe;
}

.history-title-box h2 {
  margin: 0;
  font-size: 17px;
  font-weight: 800;
  color: #0f172a;
}

.history-title-box p {
  margin: 2px 0 0;
  font-size: 12px;
  color: #64748b;
}

.btn-clear-history {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  background: #f8fafc;
  color: #64748b;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
}

.btn-clear-history:hover {
  background: #fee2e2;
  color: #b91c1c;
  border-color: #fecaca;
}

/* MÉTRICAS RÁPIDAS */
.quick-metrics-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
}

.metric-chip {
  padding: 10px 14px;
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  gap: 2px;
  border: 1px solid transparent;
}

.metric-chip strong {
  font-size: 18px;
  font-weight: 800;
  line-height: 1;
}

.metric-chip span {
  font-size: 11px;
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.3px;
}

.chip-success {
  background: #ecfdf5;
  border-color: #a7f3d0;
  color: #065f46;
}

.chip-already {
  background: #f0f9ff;
  border-color: #bae6fd;
  color: #0284c7;
}

.chip-error {
  background: #fef2f2;
  border-color: #fecaca;
  color: #991b1b;
}

/* WRAPPER DEL HISTORIAL */
.history-list-wrapper {
  flex: 1;
  max-height: 480px;
  overflow-y: auto;
  padding-right: 4px;
}

.empty-history-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: 60px 20px;
  color: #64748b;
}

.empty-qr-icon {
  width: 72px;
  height: 72px;
  border-radius: 18px;
  background: #f1f5f9;
  color: #94a3b8;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 14px;
}

.empty-history-state h4 {
  margin: 0 0 6px;
  font-size: 15px;
  font-weight: 700;
  color: #1e293b;
}

.empty-history-state p {
  margin: 0;
  font-size: 12.5px;
  max-width: 320px;
  line-height: 1.5;
}

/* LISTA DE ITEMS */
.history-items-list {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.history-item-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 14px;
  border-radius: 12px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  transition: all 0.2s ease;
}

.history-item-row:hover {
  background: #ffffff;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.05);
}

.history-item-row.row-success {
  border-left: 4px solid #10b981;
}

.history-item-row.row-already {
  border-left: 4px solid #0284c7;
}

.history-item-row.row-error {
  border-left: 4px solid #ef4444;
}

.item-avatar {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  overflow: hidden;
  background: #e2e8f0;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.item-avatar .avatar-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.item-avatar .avatar-fallback {
  color: #64748b;
}

.item-details {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.item-primary-line {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex-wrap: wrap;
}

.student-name {
  font-size: 13.5px;
  font-weight: 700;
  color: #0f172a;
}

.student-matricula {
  font-size: 11.5px;
  font-weight: 600;
  color: #64748b;
}

.item-secondary-line {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12px;
  color: #64748b;
  flex-wrap: wrap;
}

.group-name,
.time-stamp {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.item-extra-detail {
  font-size: 11px;
  color: #94a3b8;
  margin-top: 1px;
}

.item-badge-wrap {
  flex-shrink: 0;
}

.status-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 10px;
  border-radius: 20px;
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
}

.pill-success {
  background: #ecfdf5;
  color: #065f46;
  border: 1px solid #a7f3d0;
}

.pill-already {
  background: #f0f9ff;
  color: #0369a1;
  border: 1px solid #bae6fd;
}

.pill-error {
  background: #fef2f2;
  color: #b91c1c;
  border: 1px solid #fecaca;
}

/* ANIMACIONES */
.list-stagger-enter-active {
  transition: all 0.3s ease;
}

.list-stagger-enter-from {
  opacity: 0;
  transform: translateY(-10px);
}

/* ==========================================================
   RESPONSIVE DESIGN (Mobile & Tablet)
   ========================================================== */
@media (max-width: 1080px) {
  .scanner-layout-grid {
    grid-template-columns: 1fr;
    gap: 20px;
  }
}

@media (max-width: 768px) {
  .asistencia-qr-page {
    padding: 12px 10px 28px;
  }

  .scanner-top-bar {
    flex-direction: column;
    align-items: stretch;
    gap: 12px;
    padding: 14px;
  }

  .top-bar-left {
    flex-direction: column;
    align-items: flex-start;
    gap: 10px;
  }

  .btn-back-home {
    width: 100%;
    justify-content: center;
  }

  .title-branding {
    width: 100%;
  }

  .title-branding h1 {
    font-size: 19px;
  }

  .title-branding p {
    font-size: 11.5px;
  }

  .top-bar-actions {
    display: flex;
    justify-content: space-between;
    align-items: center;
    width: 100%;
  }

  .usb-reader-card,
  .history-panel-card {
    padding: 16px;
    border-radius: 14px;
  }

  .card-header-row {
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
  }

  .connection-status-pill {
    width: 100%;
    justify-content: center;
    text-align: center;
  }

  .optical-stage {
    min-height: 220px;
    padding: 20px 14px;
  }

  .reader-action-controls {
    flex-direction: column;
    gap: 8px;
  }

  .control-btn {
    width: 100%;
    justify-content: center;
  }

  .quick-metrics-row {
    grid-template-columns: repeat(3, 1fr);
    gap: 8px;
  }

  .metric-chip {
    padding: 8px 10px;
  }

  .metric-chip strong {
    font-size: 18px;
  }
}

@media (max-width: 480px) {
  .quick-metrics-row {
    grid-template-columns: 1fr;
  }

  .history-item-row {
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
  }

  .item-badge-wrap {
    align-self: flex-start;
  }
}

/* ==========================================================
   SELECTOR DE MODO Y CÁMARA DE RESPALDO (RUTA PROTEGIDA)
   ========================================================== */
.scanner-mode-switcher {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  padding: 6px;
  border-radius: 14px;
  background: #f1f5f9;
  border: 1px solid #e2e8f0;
  margin-bottom: 14px;
}

.mode-tab-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 10px 14px;
  border-radius: 10px;
  border: 1px solid transparent;
  background: transparent;
  color: #475569;
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  transition: all 0.2s ease;
}

.mode-tab-btn:hover {
  color: #0f172a;
  background: rgba(255, 255, 255, 0.7);
}

.mode-tab-btn.is-active {
  background: linear-gradient(135deg, #1e40af 0%, #2563eb 100%);
  color: #ffffff;
  border-color: #1d4ed8;
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.25);
}

.optical-stage.is-camera-mode {
  padding: 0;
  min-height: 320px;
  overflow: hidden;
  background: #0f172a;
  position: relative;
}

.camera-reader-viewport {
  width: 100%;
  min-height: 320px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #0f172a;
}

.camera-reader-viewport :deep(video) {
  width: 100% !important;
  max-height: 380px;
  object-fit: cover;
  border-radius: 12px;
}

.camera-controls-bar {
  position: absolute;
  top: 12px;
  right: 12px;
  z-index: 6;
  display: flex;
  gap: 8px;
}

.btn-switch-camera {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 12px;
  border-radius: 10px;
  border: 1px solid rgba(255, 255, 255, 0.28);
  background: rgba(15, 23, 42, 0.78);
  color: #f8fafc;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  backdrop-filter: blur(6px);
  transition: all 0.2s ease;
}

.btn-switch-camera:hover {
  background: rgba(30, 64, 175, 0.92);
  border-color: rgba(147, 197, 253, 0.6);
}

.camera-loading-overlay,
.camera-error-stage {
  padding: 28px 20px;
  width: 100%;
  min-height: 320px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  text-align: center;
  background: #f8fafc;
}

.camera-error-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
  margin-top: 8px;
}

.btn-fallback-usb {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 9px 16px;
  border-radius: 10px;
  border: 1px solid #cbd5e1;
  background: #ffffff;
  color: #1e293b;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s ease;
}

.btn-fallback-usb:hover {
  background: #f1f5f9;
  border-color: #94a3b8;
}

.camera-feedback-overlay {
  position: absolute;
  inset: 0;
  z-index: 8;
  padding: 20px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  text-align: center;
  background: rgba(255, 255, 255, 0.94);
  backdrop-filter: blur(6px);
}

.camera-feedback-overlay.overlay-processing {
  background: rgba(255, 251, 235, 0.94);
}

:global([data-theme="dark"]) .scanner-mode-switcher {
  background: #0f172a;
  border-color: #334155;
}

:global([data-theme="dark"]) .mode-tab-btn {
  color: #cbd5e1;
}

:global([data-theme="dark"]) .mode-tab-btn:hover {
  background: rgba(30, 41, 59, 0.9);
  color: #f8fafc;
}

:global([data-theme="dark"]) .camera-loading-overlay,
:global([data-theme="dark"]) .camera-error-stage,
:global([data-theme="dark"]) .camera-feedback-overlay {
  background: rgba(15, 23, 42, 0.94);
  color: #f8fafc;
}

:global([data-theme="dark"]) .btn-fallback-usb {
  background: #1e293b;
  border-color: #475569;
  color: #f8fafc;
}

@media (max-width: 600px) {
  .scanner-mode-switcher {
    grid-template-columns: 1fr;
  }

  .optical-stage.is-camera-mode,
  .camera-reader-viewport,
  .camera-loading-overlay,
  .camera-error-stage {
    min-height: 260px;
  }
}

</style>
