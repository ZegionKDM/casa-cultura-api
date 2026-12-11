import { describe, it, expect, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import WorkshopBillingSection from '../../talleres/components/WorkshopBillingSection.vue'
import PagoFormModal from '../components/PagoFormModal.vue'
import CursoEditModal from '../../talleres/components/CursoEditModal.vue'

vi.mock('../../../services/superAdminService.js', () => ({
  getNextPaymentFolio: vi.fn().mockResolvedValue({ folio: 'PAG-2026-0001' })
}))

describe('Configuración de Costos en Talleres y Cobro Dinámico en Pagos', () => {
  it('WorkshopBillingSection muestra defaults ($300/$200) y alterna correctamente entre Sí y No cobra inscripción', async () => {
    const wrapper = mount(WorkshopBillingSection, {
      props: {
        cobraInscripcion: true,
        costoInscripcion: 300,
        costoMensualidad: 200,
        fechaInicio: '2026-01-01',
        fechaFin: '2026-06-30'
      }
    })

    expect(wrapper.find('#billing-costo-inscripcion').exists()).toBe(true)
    expect(wrapper.find('#billing-costo-mensualidad').exists()).toBe(true)
    expect(wrapper.find('[data-testid="billing-summary"]').text()).toContain('1 Inscripción ($300.00) + 5 mensualidades ($200.00)')

    // Cambiar a NO cobra inscripción
    await wrapper.find('[data-testid="toggle-cobra-no"]').trigger('click')
    expect(wrapper.emitted('update:cobraInscripcion')?.[0]).toEqual([false])

    await wrapper.setProps({ cobraInscripcion: false })
    expect(wrapper.find('#billing-costo-inscripcion').exists()).toBe(false)
    expect(wrapper.find('[data-testid="billing-summary"]').text()).toContain('6 mensualidades de $200.00 MXN')
  })

  it('CursoEditModal carga costos existentes de la oferta y emite los cambios configurados', async () => {
    const wrapper = mount(CursoEditModal, {
      props: {
        show: true,
        course: {
          id: 7,
          nombre: 'Guitarra Clásica',
          ofertas: [
            {
              id: 99,
              cursoId: 7,
              tipo: 'SEMESTRAL',
              fechaInicio: '2026-01-01',
              fechaFin: '2026-06-30',
              cobraInscripcion: false,
              costoInscripcion: 0,
              costoMensualidad: 250
            }
          ]
        }
      }
    })

    expect(wrapper.find('#billing-costo-inscripcion').exists()).toBe(false)
    expect(wrapper.find('[data-testid="billing-summary"]').text()).toContain('6 mensualidades de $250.00 MXN')

    await wrapper.find('form').trigger('submit.prevent')
    const emitted = wrapper.emitted('save')
    expect(emitted).toBeTruthy()
    expect(emitted[0][0]).toMatchObject({
      id: 7,
      ofertaId: 99,
      cobraInscripcion: false,
      costoInscripcion: 0,
      costoMensualidad: 250
    })
  })

  it('PagoFormModal oculta INSCRIPCIÓN y etiqueta Falta Inscripción cuando el taller NO cobra inscripción', async () => {
    const alumnos = [
      { id: 1, nombre: 'Ana', apellidoPaterno: 'García', apellidoMaterno: 'Ruiz', matricula: 'ALU-2026-0001' }
    ]
    const cursos = [{ id: 10, nombre: 'Ajedrez' }]
    const ofertas = [
      {
        id: 20,
        cursoId: 10,
        tipo: 'SEMESTRAL',
        fechaInicio: '2026-01-01',
        fechaFin: '2026-06-30',
        cobraInscripcion: false,
        costoInscripcion: 0,
        costoMensualidad: 200
      }
    ]
    const grupos = [{ id: 30, ofertaId: 20, nombreGrupo: 'Grupo Matutino' }]
    const inscripciones = [{ id: 40, alumnoId: 1, grupoId: 30, estado: 'ACTIVA', fechaInscripcion: '2026-01-01' }]

    const wrapper = mount(PagoFormModal, {
      props: {
        show: true,
        alumnos,
        cursos,
        ofertas,
        grupos,
        inscripciones,
        pagos: []
      }
    })

    // En la lista del selector NO debe aparecer "Falta Inscripción", sí "Sin Inscripción"
    expect(wrapper.text()).toContain('Sin Inscripción')
    expect(wrapper.text()).not.toContain('Falta Inscripción')

    // Seleccionar al alumno
    await wrapper.find('.picker-item').trigger('click')

    expect(wrapper.find('[data-testid="badge-sin-inscripcion"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="badge-falta-inscripcion"]').exists()).toBe(false)

    // El select de conceptos debe tener 6 mensualidades y ninguna opción INSCRIPCIÓN
    const options = wrapper.findAll('[data-testid="concept-select"] option')
    expect(options).toHaveLength(6)
    expect(options.every(o => !o.text().includes('INSCRIPCIÓN'))).toBe(true)
    expect(options[0].text()).toContain('Mensualidad 1 de 6')
    expect(options[0].text()).toContain('$200.00 MXN')

    // El monto se autocompleta con $200
    expect(Number(wrapper.find('[data-testid="monto-input"]').element.value)).toBe(200)

    await wrapper.find('form').trigger('submit.prevent')
    const saved = wrapper.emitted('save')
    expect(saved).toBeTruthy()
    expect(saved[0][0]).toMatchObject({
      inscripcionId: 40,
      tipoPago: 'MENSUALIDAD',
      monto: 200
    })
  })

  it('PagoFormModal muestra INSCRIPCIÓN ($300) + 5 mensualidades ($200) cuando el taller SÍ cobra inscripción', async () => {
    const alumnos = [
      { id: 2, nombre: 'Luis', apellidoPaterno: 'Pérez', apellidoMaterno: 'Díaz', matricula: 'ALU-2026-0002' }
    ]
    const cursos = [{ id: 11, nombre: 'Danza' }]
    const ofertas = [
      {
        id: 21,
        cursoId: 11,
        tipo: 'SEMESTRAL',
        fechaInicio: '2026-01-01',
        fechaFin: '2026-06-30',
        cobraInscripcion: true,
        costoInscripcion: 300,
        costoMensualidad: 200
      }
    ]
    const grupos = [{ id: 31, ofertaId: 21, nombreGrupo: 'Grupo Vespertino' }]
    const inscripciones = [{ id: 41, alumnoId: 2, grupoId: 31, estado: 'ACTIVA', fechaInscripcion: '2026-01-01' }]

    const wrapper = mount(PagoFormModal, {
      props: {
        show: true,
        alumnos,
        cursos,
        ofertas,
        grupos,
        inscripciones,
        pagos: []
      }
    })

    expect(wrapper.text()).toContain('Falta Inscripción')

    await wrapper.find('.picker-item').trigger('click')

    expect(wrapper.find('[data-testid="badge-falta-inscripcion"]').exists()).toBe(true)
    const options = wrapper.findAll('[data-testid="concept-select"] option')
    // 1 INSCRIPCIÓN + 5 mensualidades = 6 opciones
    expect(options).toHaveLength(6)
    expect(options[0].text()).toContain('INSCRIPCIÓN')
    expect(options[0].text()).toContain('$300.00 MXN')
    expect(options[1].text()).toContain('Mensualidad 1 de 5')
    expect(Number(wrapper.find('[data-testid="monto-input"]').element.value)).toBe(300)
  })
})
