import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'

const mockRegistrarAsistenciaQr = vi.fn()
const mockQrToDataUrl = vi.fn().mockResolvedValue('data:image/png;base64,MOCK_QR')
const mockGetStudentDashboard = vi.fn()

vi.mock('qrcode', () => ({
  default: {
    toDataURL: (...args) => mockQrToDataUrl(...args)
  }
}))

vi.mock('../../../services/studentService', () => ({
  getStudentDashboard: (...args) => mockGetStudentDashboard(...args)
}))

vi.mock('../../../services/asistenciaService.js', () => ({
  registrarAsistenciaQr: (...args) => mockRegistrarAsistenciaQr(...args)
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({
    push: vi.fn(),
    back: vi.fn()
  })
}))

import AsistenciaQrView from '../views/AsistenciaQrView.vue'
import StudentPortalView from '../../alumnos/views/StudentPortalView.vue'
import StudentCredentialModal from '../../alumnos/components/StudentCredentialModal.vue'
import { useAsistenciaQrStore } from '../../../stores/asistenciaQrStore.js'

describe('Escáner QR (AsistenciaQrView) -> Estados, Retardo, Alumno INACTIVO y Cooldown 2.5s', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    vi.setSystemTime(new Date('2026-04-15T16:00:00'))
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  async function submitManualCode(wrapper, code) {
    const toggleBtn = wrapper.findAll('button').find(b => b.text().includes('Ingreso Manual') || b.text().includes('Manual'))
    if (toggleBtn && !wrapper.find('input[placeholder*="matrícula"], input[placeholder*="Matrícula"], input[placeholder*="código"]').exists()) {
      await toggleBtn.trigger('click')
      await flushPromises()
    }
    const input = wrapper.find('input[type="text"]:not([aria-hidden="true"])')
    await input.setValue(code)
    await input.trigger('keydown.enter')
    const form = input.element.closest('form')
    if (form) {
      await wrapper.find('form').trigger('submit')
    }
    await flushPromises()
  }

  it('aplica cooldown de 2.5s ante lecturas duplicadas inmediatas y permite reintentar después de 2.5s', async () => {
    mockRegistrarAsistenciaQr
      .mockResolvedValueOnce({
        id: 1,
        alumno: 'Ana Torres',
        matricula: 'ALU-2026-0001',
        grupo: 'Danza A',
        estado: 'PRESENTE',
        yaRegistrado: false,
        mensaje: '¡Asistencia puntual registrada exitosamente para Ana Torres!'
      })
      .mockResolvedValueOnce({
        id: 1,
        alumno: 'Ana Torres',
        matricula: 'ALU-2026-0001',
        grupo: 'Danza A',
        estado: 'PRESENTE',
        yaRegistrado: true,
        mensaje: 'El alumno(a) Ana Torres ya cuenta con asistencia registrada hoy en Danza A.'
      })

    const wrapper = mount(AsistenciaQrView, {
      props: { allowCamera: false },
      global: { stubs: { Teleport: true } }
    })

    // 1er escaneo vía teclado USB-HID
    for (const ch of 'ALU-2026-0001') {
      window.dispatchEvent(new KeyboardEvent('keydown', { key: ch }))
    }
    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }))
    await flushPromises()
    expect(mockRegistrarAsistenciaQr).toHaveBeenCalledTimes(1)

    // 2do escaneo idéntico 1 segundo después -> bloqueado por cooldown local de 2.5s (NO llama backend)
    vi.advanceTimersByTime(1000)
    for (const ch of 'ALU-2026-0001') {
      window.dispatchEvent(new KeyboardEvent('keydown', { key: ch }))
    }
    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }))
    await flushPromises()
    expect(mockRegistrarAsistenciaQr).toHaveBeenCalledTimes(1)

    // 3er escaneo 2.6 segundos después -> pasa cooldown, backend responde yaRegistrado=true
    vi.advanceTimersByTime(2600)
    for (const ch of 'ALU-2026-0001') {
      window.dispatchEvent(new KeyboardEvent('keydown', { key: ch }))
    }
    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }))
    await flushPromises()
    expect(mockRegistrarAsistenciaQr).toHaveBeenCalledTimes(2)

    const store = useAsistenciaQrStore()
    expect(store.scanHistory[0].badgeStatus).toBe('already')
    expect(store.scanHistory[0].badgeLabel).toBe('Ya registrado hoy')
    wrapper.unmount()
  })

  it('muestra correctamente RETARDO y bloqueo de alumno INACTIVO en el historial del escáner', async () => {
    mockRegistrarAsistenciaQr
      .mockResolvedValueOnce({
        id: 2,
        alumno: 'Luis Pérez',
        matricula: 'ALU-2026-0002',
        grupo: 'Danza A',
        estado: 'RETARDO',
        yaRegistrado: false,
        mensaje: 'Retardo registrado para Luis Pérez (llegada después de 15 min de tolerancia).'
      })
      .mockRejectedValueOnce(
        new Error('Asistencia bloqueada: el alumno Pedro Baja se encuentra dado de baja (INACTIVO).')
      )

    const wrapper = mount(AsistenciaQrView, {
      props: { allowCamera: false },
      global: { stubs: { Teleport: true } }
    })

    // Escaneo con RETARDO (30 min después)
    for (const ch of 'ALU-2026-0002') {
      window.dispatchEvent(new KeyboardEvent('keydown', { key: ch }))
    }
    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }))
    await flushPromises()

    // Escaneo de alumno INACTIVO
    vi.advanceTimersByTime(3000)
    for (const ch of 'ALU-2026-0003') {
      window.dispatchEvent(new KeyboardEvent('keydown', { key: ch }))
    }
    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }))
    await flushPromises()

    const store = useAsistenciaQrStore()
    expect(store.scanHistory).toHaveLength(2)
    expect(store.scanHistory[1].badgeLabel).toBe('Retardo registrado')
    expect(store.scanHistory[0].badgeStatus).toBe('error')
    expect(store.scanHistory[0].badgeLabel).toBe('Alumno INACTIVO')
    expect(store.scanHistory[0].detail).toContain('Asistencia bloqueada')
    wrapper.unmount()
  })

  it('StudentPortalView y StudentCredentialModal codifican exactamente el qrCredential sincronizado sin inventar IDs falsos', async () => {
    mockGetStudentDashboard.mockResolvedValue({
      alumno: {
        id: 15,
        nombre: 'Valeria',
        apellidoPaterno: 'Mendoza',
        matricula: 'ALU-2026-0001',
        qrCredential: 'ALU-2026-0001',
        estado: 'ACTIVO'
      },
      inscripciones: [],
      horarios: [],
      pagos: [],
      asistencias: []
    })

    const portalWrapper = mount(StudentPortalView, {
      global: {
        stubs: {
          DashboardLayout: { template: '<div><slot /></div>' },
          UserConfigSettings: true
        }
      }
    })
    await flushPromises()

    // Nunca debe haber codificado 'ALU-2026' ni 'ALU-15'
    const encodedPayloads = mockQrToDataUrl.mock.calls.map(c => c[0])
    expect(encodedPayloads).not.toContain('ALU-2026')
    expect(encodedPayloads).not.toContain('ALU-15')
    expect(encodedPayloads).toContain('ALU-2026-0001')
    portalWrapper.unmount()

    mockQrToDataUrl.mockClear()
    const modalWrapper = mount(StudentCredentialModal, {
      props: {
        show: true,
        credentialInfo: {
          id: 15,
          nombreCompleto: 'Valeria Mendoza',
          matricula: 'ALU-2026-0001',
          qrCredential: 'ALU-2026-0001',
          estado: 'ACTIVO'
        }
      }
    })
    await flushPromises()

    expect(mockQrToDataUrl).toHaveBeenCalledWith('ALU-2026-0001', expect.any(Object))
    modalWrapper.unmount()
  })
})
