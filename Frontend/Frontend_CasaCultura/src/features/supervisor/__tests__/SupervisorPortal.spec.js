import { describe, it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import PagoTable from '../../pagos/components/PagoTable.vue'
import BatchCredentialsPrintModal from '../components/BatchCredentialsPrintModal.vue'
import DiplomaPrintModal from '../components/DiplomaPrintModal.vue'

describe('Supervisor Portal Features & Restrictions', () => {
  const dummyPagos = [
    {
      id: 1,
      alumno: 'Hector Alumno',
      matricula: 'ALU-2026-0001',
      monto: 500,
      tipoPago: 'INSCRIPCION',
      taller: 'Danza',
      periodo: 'Ciclo 2026-A',
      fechaPago: '2026-02-01',
      estado: 'PAGADO'
    }
  ]

  it('restricts edit and delete options in PagoTable when allowModifications is false', async () => {
    const wrapper = mount(PagoTable, {
      props: {
        pagos: dummyPagos,
        allowModifications: false
      }
    })

    // Click kebab menu
    const kebabBtn = wrapper.find('.action-button[aria-label="Acciones"]')
    expect(kebabBtn.exists()).toBe(true)
    await kebabBtn.trigger('click')

    const menu = wrapper.find('.row-menu')
    expect(menu.exists()).toBe(true)

    // Should NOT contain Modificar Pago or Eliminar Pago Erróneo
    expect(menu.text()).not.toContain('Modificar Pago / Fecha')
    expect(menu.text()).not.toContain('Eliminar Pago Erróneo')

    // Should contain the notice indicating to consult the Super Administrator
    expect(menu.text()).toContain('Para correcciones o cancelar recibos, acuda con el Super Administrador')
  })

  it('shows edit and delete in PagoTable when allowModifications is true (Super Admin)', async () => {
    const wrapper = mount(PagoTable, {
      props: {
        pagos: dummyPagos,
        allowModifications: true
      }
    })

    const kebabBtn = wrapper.find('.action-button[aria-label="Acciones"]')
    await kebabBtn.trigger('click')

    const menu = wrapper.find('.row-menu')
    expect(menu.text()).toContain('Modificar Pago / Fecha')
    expect(menu.text()).toContain('Eliminar Pago Erróneo')
  })

  it('BatchCredentialsPrintModal divides 12 students into exactly 2 pages for Letter (8 per page) and 2 pages for Legal (10 per page)', async () => {
    const dummyStudents = Array.from({ length: 12 }, (_, i) => ({
      id: i + 1,
      nombre: `Alumno ${i + 1}`,
      apellidoPaterno: 'Prueba',
      matricula: `ALU-2026-${String(i + 1).padStart(4, '0')}`,
      fotoUrl: ''
    }))

    const wrapper = mount(BatchCredentialsPrintModal, {
      props: {
        show: true,
        alumnos: dummyStudents
      }
    })

    // Default is letter: 8 cards per page => 12 students = 2 sheets (page 1: 8, page 2: 4)
    expect(wrapper.vm.paperSize).toBe('letter')
    expect(wrapper.vm.cardsPerPage).toBe(8)
    expect(wrapper.vm.pages.length).toBe(2)
    expect(wrapper.vm.pages[0].length).toBe(8)
    expect(wrapper.vm.pages[1].length).toBe(4)

    // Switch to legal (oficio): 10 cards per page => 12 students = 2 sheets (page 1: 10, page 2: 2)
    wrapper.vm.paperSize = 'legal'
    await wrapper.vm.$nextTick()
    expect(wrapper.vm.cardsPerPage).toBe(10)
    expect(wrapper.vm.pages.length).toBe(2)
    expect(wrapper.vm.pages[0].length).toBe(10)
    expect(wrapper.vm.pages[1].length).toBe(2)
  })

  it('DiplomaPrintModal initializes with institutional default template and handles student selection', async () => {
    const wrapper = mount(DiplomaPrintModal, {
      props: {
        show: true,
        alumnos: [
          { id: 10, nombre: 'Ana', apellidoPaterno: 'Lopez', matricula: 'ALU-2026-0010' }
        ],
        cursos: [
          { id: 5, nombre: 'Pintura y Artes Plásticas' }
        ]
      }
    })

    expect(wrapper.vm.form.tipoDocumento).toBe('DIPLOMA')
    wrapper.vm.selectedAlumnoId = '10'
    wrapper.vm.onStudentSelected()
    expect(wrapper.vm.form.nombreAlumno).toBe('Ana Lopez')

    wrapper.vm.selectedCursoId = '5'
    wrapper.vm.onCourseSelected()
    expect(wrapper.vm.form.nombreCurso).toBe('Pintura y Artes Plásticas')
  })
})
