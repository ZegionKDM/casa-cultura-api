import { describe, it, expect, vi } from 'vitest'
import { convertToWebP } from '../imageCompressor.js'

describe('imageCompressor utility', () => {
  it('converts canvas to webp blob and file', async () => {
    const canvas = document.createElement('canvas')
    canvas.width = 600
    canvas.height = 600

    // Mock toBlob if not implemented by jsdom
    canvas.toBlob = vi.fn((callback, type, quality) => {
      const mockBlob = new Blob(['mock-webp-data'], { type: 'image/webp' })
      callback(mockBlob)
    })

    const result = await convertToWebP(canvas, {
      targetSize: 600,
      quality: 0.85,
      fileName: 'foto_prueba'
    })

    expect(result).toBeDefined()
    expect(result.isWebP).toBe(true)
    expect(result.file.name).toMatch(/^foto_prueba_\d+\.webp$/)
    expect(result.file.type).toBe('image/webp')
    expect(canvas.toBlob).toHaveBeenCalledWith(expect.any(Function), 'image/webp', 0.85)
  })

  it('handles fallback extension when browser outputs jpeg', async () => {
    const canvas = document.createElement('canvas')
    canvas.toBlob = vi.fn((callback) => {
      const mockBlob = new Blob(['mock-jpg-data'], { type: 'image/jpeg' })
      callback(mockBlob)
    })

    const result = await convertToWebP(canvas, {
      fileName: 'foto_fallback'
    })

    expect(result.isWebP).toBe(false)
    expect(result.file.name).toMatch(/^foto_fallback_\d+\.jpg$/)
  })
})
