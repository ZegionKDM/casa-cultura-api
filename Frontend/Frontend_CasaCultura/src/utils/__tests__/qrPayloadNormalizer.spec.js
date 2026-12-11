import { describe, it, expect } from 'vitest'
import { normalizeQrPayload } from '../qrPayloadNormalizer'

describe('normalizeQrPayload', () => {
  it('retorna string vacío si la entrada es nula o vacía', () => {
    expect(normalizeQrPayload(null)).toBe('')
    expect(normalizeQrPayload(undefined)).toBe('')
    expect(normalizeQrPayload('')).toBe('')
    expect(normalizeQrPayload('   ')).toBe('')
  })

  it('mantiene intacto un UUID v4 bien formado', () => {
    const uuid = 'c7b39a3f-1d4e-4e6a-9b1b-91d4e5192842'
    expect(normalizeQrPayload(uuid)).toBe(uuid)
  })

  it('corrige UUID con apóstrofes generados por desajuste de layout US a Español', () => {
    const raw = "c7b39a3f'1d4e'4e6a'9b1b'91d4e5192842"
    expect(normalizeQrPayload(raw)).toBe('c7b39a3f-1d4e-4e6a-9b1b-91d4e5192842')
  })

  it('corrige UUID con barras o mayúsculas a minúsculas con guiones estándar', () => {
    const raw = 'C7B39A3F/1D4E/4E6A/9B1B/91D4E5192842'
    expect(normalizeQrPayload(raw)).toBe('c7b39a3f-1d4e-4e6a-9b1b-91d4e5192842')
  })

  it('corrige matrículas con apóstrofe en lugar de guión', () => {
    expect(normalizeQrPayload("ALU'2026'0001")).toBe('ALU-2026-0001')
    expect(normalizeQrPayload('ALU/2026/0002')).toBe('ALU-2026-0002')
  })

  it('elimina caracteres de control y espacios en blanco extremos', () => {
    const raw = "\x02 c7b39a3f-1d4e-4e6a-9b1b-91d4e5192842 \r\n"
    expect(normalizeQrPayload(raw)).toBe('c7b39a3f-1d4e-4e6a-9b1b-91d4e5192842')
  })
})
