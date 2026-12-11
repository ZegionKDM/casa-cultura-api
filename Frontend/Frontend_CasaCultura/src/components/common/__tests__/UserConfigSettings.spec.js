import { describe, it, expect, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import UserConfigSettings from '../UserConfigSettings.vue'

describe('UserConfigSettings.vue', () => {
  it('renderiza la personalización de temas y cambio de contraseña sin datos institucionales', () => {
    const wrapper = mount(UserConfigSettings, {
      props: {
        roleTitle: 'Configuración de Estudiante',
        roleSubtitle: 'Personaliza tu tema y cambia tu contraseña'
      }
    })

    const text = wrapper.text()

    // 1. Debe incluir títulos de contraseña y temas
    expect(text).toContain('Cambio de Contraseña')
    expect(text).toContain('Personalización de Tema y Color')
    expect(text).toContain('Configuración de Estudiante')

    // 2. No debe incluir el apartado de "Datos de la Institución" ni campos institucionales
    expect(text).not.toContain('Datos de la Institución')
    expect(text).not.toContain('Horario de Atención')
    expect(text).not.toContain('Titular / Director')
    expect(text).not.toContain('Ciclo Escolar Activo')
  })

  it('valida visualmente la coincidencia de contraseñas', async () => {
    const wrapper = mount(UserConfigSettings)

    const inputs = wrapper.findAll('input')
    const pwdNueva = inputs[1]
    const pwdConfirmar = inputs[2]

    await pwdNueva.setValue('secreto123')
    await pwdConfirmar.setValue('diferente123')

    expect(wrapper.text()).toContain('Las contraseñas no coinciden')

    await pwdConfirmar.setValue('secreto123')
    expect(wrapper.text()).toContain('Las contraseñas coinciden correctamente')
  })
})
