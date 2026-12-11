import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount } from '@vue/test-utils'

const mockApiRequest = vi.fn().mockResolvedValue({ success: true })

vi.mock('../../services/apiService', () => ({
  apiRequest: (...args) => mockApiRequest(...args),
  apiUpload: vi.fn(),
  apiDownload: vi.fn()
}))

vi.mock('../../services/apiService.js', () => ({
  apiRequest: (...args) => mockApiRequest(...args),
  apiUpload: vi.fn(),
  apiDownload: vi.fn()
}))

import {
  deactivateStudent,
  activateStudent,
  deleteStudent,
  deactivateTeacher,
  activateTeacher,
  deleteTeacher,
  deactivateUser,
  activateUser,
  deleteUser
} from '../../services/superAdminService.js'

import {
  deactivateStudent as supervisorDeactivateStudent,
  activateStudent as supervisorActivateStudent,
  deleteStudent as supervisorDeleteStudent
} from '../../services/supervisorService.js'

import AlumnoTable from '../alumnos/components/AlumnoTable.vue'
import DocenteTable from '../docentes/components/DocenteTable.vue'
import UsuarioTable from '../usuarios/components/UsuarioTable.vue'

describe('Estandarización de Dar de baja, Activar y Eliminar (Alumnos, Docentes y Usuarios)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('usa endpoints PATCH /desactivar, PATCH /activar y DELETE en superAdminService y supervisorService', async () => {
    await deactivateTeacher(12)
    expect(mockApiRequest).toHaveBeenLastCalledWith('/api/v1/docentes/12/desactivar', { method: 'PATCH' })

    await activateTeacher(12)
    expect(mockApiRequest).toHaveBeenLastCalledWith('/api/v1/docentes/12/activar', { method: 'PATCH' })

    await deleteTeacher(12)
    expect(mockApiRequest).toHaveBeenLastCalledWith('/api/v1/docentes/12', { method: 'DELETE' })

    await deactivateStudent(7)
    expect(mockApiRequest).toHaveBeenLastCalledWith('/api/v1/alumnos/7/desactivar', { method: 'PATCH' })

    await activateStudent(7)
    expect(mockApiRequest).toHaveBeenLastCalledWith('/api/v1/alumnos/7/activar', { method: 'PATCH' })

    await deleteStudent(7)
    expect(mockApiRequest).toHaveBeenLastCalledWith('/api/v1/alumnos/7', { method: 'DELETE' })

    await supervisorDeactivateStudent(8)
    expect(mockApiRequest).toHaveBeenLastCalledWith('/api/v1/alumnos/8/desactivar', { method: 'PATCH' })

    await supervisorActivateStudent(8)
    expect(mockApiRequest).toHaveBeenLastCalledWith('/api/v1/alumnos/8/activar', { method: 'PATCH' })

    await supervisorDeleteStudent(8)
    expect(mockApiRequest).toHaveBeenLastCalledWith('/api/v1/alumnos/8', { method: 'DELETE' })

    await deactivateUser(15)
    expect(mockApiRequest).toHaveBeenLastCalledWith('/api/v1/auth/usuarios/15/desactivar', { method: 'PATCH' })

    await activateUser(15)
    expect(mockApiRequest).toHaveBeenLastCalledWith('/api/v1/auth/usuarios/15/activar', { method: 'PATCH' })

    await deleteUser(15)
    expect(mockApiRequest).toHaveBeenLastCalledWith('/api/v1/auth/usuarios/15', { method: 'DELETE' })
  })

  it('AlumnoTable alterna Dar de baja / Activar según estado y muestra Eliminar alumno al final', async () => {
    const alumnos = [
      { id: 1, personaId: 101, nombre: 'María', apellidoPaterno: 'López', matricula: 'ALU-2026-0001', estado: 'ACTIVO' },
      { id: 2, personaId: 102, nombre: 'Juan', apellidoPaterno: 'Pérez', matricula: 'ALU-2026-0002', estado: 'INACTIVO' }
    ]
    const wrapper = mount(AlumnoTable, { props: { alumnos, usuarios: [] } })
    const actionButtons = wrapper.findAll('button.action-button')

    // Fila ACTIVO
    await actionButtons[0].trigger('click')
    let menuText = wrapper.find('.row-menu').text()
    expect(menuText).toContain('Dar de baja')
    expect(menuText).not.toContain('Activar')
    expect(menuText).toContain('Eliminar alumno')

    await wrapper.find('.row-menu button.deactivate-opt').trigger('click')
    expect(wrapper.emitted('deactivate')[0]).toEqual([1])

    // Fila INACTIVO
    await actionButtons[1].trigger('click')
    menuText = wrapper.find('.row-menu').text()
    expect(menuText).not.toContain('Dar de baja')
    expect(menuText).toContain('Activar')
    expect(menuText).toContain('Eliminar alumno')

    await wrapper.find('.row-menu button.activate-opt').trigger('click')
    expect(wrapper.emitted('activate')[0]).toEqual([2])

    // Eliminar alumno
    await actionButtons[1].trigger('click')
    await wrapper.find('.row-menu button.delete-opt').trigger('click')
    expect(wrapper.emitted('delete')[0][0]).toMatchObject({ id: 2, matricula: 'ALU-2026-0002' })
  })

  it('DocenteTable alterna Dar de baja / Activar según estado y mantiene Eliminar docente separado', async () => {
    const docentes = [
      { id: 10, personaId: 201, nombre: 'Carlos', apellidoPaterno: 'Ruiz', codigo: 'DOC-001', estado: 'ACTIVO' },
      { id: 11, personaId: 202, nombre: 'Sofía', apellidoPaterno: 'Díaz', codigo: 'DOC-002', estado: 'INACTIVO' }
    ]
    const wrapper = mount(DocenteTable, { props: { docentes, usuarios: [] } })
    const actionButtons = wrapper.findAll('button.action-button')

    // Fila ACTIVO
    await actionButtons[0].trigger('click')
    expect(wrapper.find('.row-menu').text()).toContain('Dar de baja')
    expect(wrapper.find('.row-menu').text()).not.toContain('Activar')
    await wrapper.find('.row-menu button.deactivate-opt').trigger('click')
    expect(wrapper.emitted('deactivate')[0]).toEqual([10])

    // Fila INACTIVO
    await actionButtons[1].trigger('click')
    expect(wrapper.find('.row-menu').text()).not.toContain('Dar de baja')
    expect(wrapper.find('.row-menu').text()).toContain('Activar')
    await wrapper.find('.row-menu button.activate-opt').trigger('click')
    expect(wrapper.emitted('activate')[0]).toEqual([11])

    // Eliminar docente
    await actionButtons[1].trigger('click')
    await wrapper.find('.row-menu button.delete-opt').trigger('click')
    expect(wrapper.emitted('delete')[0][0]).toMatchObject({ id: 11, codigo: 'DOC-002' })
  })

  it('UsuarioTable alterna Dar de baja / Activar, muestra Eliminar usuario y protege la sesión actual', async () => {
    const usuarios = [
      { id: 1, nombreUsuario: 'superadmin', rol: 'SUPER_ADMIN', estado: 'ACTIVO' },
      { id: 2, nombreUsuario: 'alu_activo', rol: 'ALUMNO', estado: 'ACTIVO' },
      { id: 3, nombreUsuario: 'alu_inactivo', rol: 'ALUMNO', estado: 'INACTIVO' }
    ]
    const wrapper = mount(UsuarioTable, {
      props: { usuarios, currentUsername: 'superadmin' }
    })
    const actionButtons = wrapper.findAll('button.action-button')

    // Sesión actual: oculta Dar de baja / Eliminar
    expect(wrapper.text()).toContain('Sesión actual')
    await actionButtons[0].trigger('click')
    let menuText = wrapper.find('.row-menu').text()
    expect(menuText).not.toContain('Dar de baja')
    expect(menuText).not.toContain('Activar')
    expect(menuText).not.toContain('Eliminar usuario')

    // Usuario ACTIVO (tercero)
    await actionButtons[1].trigger('click')
    menuText = wrapper.find('.row-menu').text()
    expect(menuText).toContain('Dar de baja')
    expect(menuText).not.toContain('Activar')
    expect(menuText).toContain('Eliminar usuario')
    await wrapper.find('.row-menu button.deactivate-opt').trigger('click')
    expect(wrapper.emitted('deactivate')[0]).toEqual([2])

    // Usuario INACTIVO (tercero)
    await actionButtons[2].trigger('click')
    menuText = wrapper.find('.row-menu').text()
    expect(menuText).not.toContain('Dar de baja')
    expect(menuText).toContain('Activar')
    expect(menuText).toContain('Eliminar usuario')
    await wrapper.find('.row-menu button.activate-opt').trigger('click')
    expect(wrapper.emitted('activate')[0]).toEqual([3])

    await actionButtons[2].trigger('click')
    await wrapper.find('.row-menu button.delete-opt').trigger('click')
    expect(wrapper.emitted('delete')[0][0]).toMatchObject({ id: 3, nombreUsuario: 'alu_inactivo' })
  })
})
