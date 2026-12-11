import { describe, it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import AlumnoFormModal from '../components/AlumnoFormModal.vue'

describe('AlumnoFormModal.vue - Identificador Inmutable (Matrícula)', () => {
  const mountModal = (props = {}) => {
    return mount(AlumnoFormModal, {
      props: {
        show: true,
        alumnos: [
          { id: 1, matricula: 'ALU-2026-0001' },
          { id: 2, matricula: 'ALU-2026-0002' }
        ],
        ...props
      }
    })
  }

  it('autogenera la matrícula y bloquea el campo como disabled y readonly en modo creación', () => {
    const wrapper = mountModal()
    const matriculaInput = wrapper.find('input[placeholder="ALU-2026-0001"]')
    expect(matriculaInput.exists()).toBe(true)
    expect(matriculaInput.attributes('disabled')).toBeDefined()
    expect(matriculaInput.attributes('readonly')).toBeDefined()
    expect(matriculaInput.classes()).toContain('input-readonly')
    expect(matriculaInput.element.value).toBe('ALU-2026-0003')
  })

  it('mantiene la matrícula existente bloqueada como disabled y readonly en modo edición', () => {
    const wrapper = mountModal({
      editingId: 2,
      initialData: {
        id: 2,
        nombre: 'María',
        apellidoPaterno: 'López',
        matricula: 'ALU-2026-0002'
      }
    })
    const matriculaInput = wrapper.find('input[placeholder="ALU-2026-0001"]')
    expect(matriculaInput.exists()).toBe(true)
    expect(matriculaInput.attributes('disabled')).toBeDefined()
    expect(matriculaInput.attributes('readonly')).toBeDefined()
    expect(matriculaInput.classes()).toContain('input-readonly')
    expect(matriculaInput.element.value).toBe('ALU-2026-0002')
    expect(wrapper.text()).toContain('Clave inmutable')
  })
})
