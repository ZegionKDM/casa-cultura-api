/**
 * Utilidad para optimización y compresión de imágenes al formato WebP.
 * Convierte imágenes pesadas (JPG, PNG, etc.) a WebP manteniendo una excelente calidad visual
 * y reduciendo el peso del archivo hasta en un 80-90% para acelerar la carga en la plataforma.
 */

/**
 * Convierte un Canvas o File/Blob a formato WebP optimizado.
 * @param {HTMLCanvasElement|File|Blob} source Elemento canvas o archivo de imagen
 * @param {Object} options Opciones de configuración
 * @param {number} [options.targetSize=600] Dimensión cuadrada máxima en píxeles (ancho y alto)
 * @param {number} [options.quality=0.85] Calidad de compresión WebP (0 a 1)
 * @param {string} [options.fileName='foto'] Prefijo para el nombre de archivo
 * @returns {Promise<{ blob: Blob, file: File, previewUrl: string, originalSize: number, compressedSize: number }>}
 */
export async function convertToWebP(source, options = {}) {
  const {
    targetSize = 600,
    quality = 0.85,
    fileName = 'foto'
  } = options

  // Caso 1: La fuente ya es un Canvas
  if (source instanceof HTMLCanvasElement) {
    return canvasToWebPBlob(source, quality, fileName)
  }

  // Caso 2: La fuente es un File o Blob
  return new Promise((resolve, reject) => {
    const originalSize = source?.size || 0
    const reader = new FileReader()

    reader.onerror = () => reject(new Error('No fue posible leer el archivo de imagen.'))

    reader.onload = (e) => {
      const img = new Image()
      img.onerror = () => reject(new Error('El archivo seleccionado no es una imagen válida o está dañado.'))

      img.onload = () => {
        try {
          const canvas = document.createElement('canvas')
          canvas.width = targetSize
          canvas.height = targetSize

          const ctx = canvas.getContext('2d')
          if (!ctx) {
            throw new Error('No fue posible inicializar el contexto 2D para procesar la imagen.')
          }

          // Recorte cuadrado centrado inteligente (evita deformación de rostros)
          const minDim = Math.min(img.width, img.height)
          const startX = (img.width - minDim) / 2
          const startY = (img.height - minDim) / 2

          // Suavizado de imagen de alta calidad
          ctx.imageSmoothingEnabled = true
          ctx.imageSmoothingQuality = 'high'

          ctx.drawImage(
            img,
            startX,
            startY,
            minDim,
            minDim,
            0,
            0,
            targetSize,
            targetSize
          )

          canvasToWebPBlob(canvas, quality, fileName, originalSize)
            .then(resolve)
            .catch(reject)
        } catch (err) {
          reject(err)
        }
      }

      img.src = e.target.result
    }

    reader.readAsDataURL(source)
  })
}

/**
 * Convierte un elemento Canvas a Blob/File en formato WebP con fallback a JPEG.
 */
function canvasToWebPBlob(canvas, quality, prefix, originalSize = 0) {
  return new Promise((resolve, reject) => {
    // Intentar exportar como WebP
    canvas.toBlob(
      (blob) => {
        if (!blob) {
          return reject(new Error('Error al generar la imagen comprimida.'))
        }

        // Si el navegador no soporta webp y devolvió png/jpeg, respetamos el tipo generado
        const isWebP = blob.type === 'image/webp'
        const extension = isWebP ? '.webp' : '.jpg'
        const cleanPrefix = (prefix || 'foto').replace(/\.[^/.]+$/, '')
        const fullFileName = `${cleanPrefix}_${Date.now()}${extension}`

        const file = new File([blob], fullFileName, {
          type: blob.type || 'image/webp',
          lastModified: Date.now()
        })

        const previewUrl = URL.createObjectURL(blob)

        resolve({
          blob,
          file,
          previewUrl,
          originalSize,
          compressedSize: blob.size,
          isWebP
        })
      },
      'image/webp',
      quality
    )
  })
}
