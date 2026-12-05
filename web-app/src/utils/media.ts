import { env } from '@/utils/env'

/**
 * Resolves a backend-returned relative image/upload path into a browser-usable URL.
 */
export function resolveAssetUrl(path?: string | null): string | null {
  if (!path) return null
  const trimmed = path.trim()
  if (!trimmed) return null
  if (/^https?:\/\//i.test(trimmed) || trimmed.startsWith('data:')) {
    return trimmed
  }
  const normalized = trimmed.startsWith('/') ? trimmed : `/${trimmed}`
  return `${env.assetBaseUrl}${normalized}`
}

/**
 * Reads a File as a base64 data URL (or raw base64 without prefix when stripPrefix is true).
 */
export function fileToBase64(file: File, stripPrefix = true): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => {
      const result = String(reader.result ?? '')
      if (!stripPrefix) {
        resolve(result)
        return
      }
      const commaIdx = result.indexOf(',')
      resolve(commaIdx >= 0 ? result.slice(commaIdx + 1) : result)
    }
    reader.onerror = () => reject(new Error('Failed to read selected file'))
    reader.readAsDataURL(file)
  })
}

/**
 * Resizes an image file on an offscreen canvas and encodes it as JPEG base64.
 */
export async function resizeImageToBase64(file: File, maxDimension = 512, quality = 0.82): Promise<string> {
  const dataUrl = await fileToBase64(file, false)
  return new Promise((resolve, reject) => {
    const img = new Image()
    img.onload = () => {
      const scale = Math.min(1, maxDimension / Math.max(img.width, img.height))
      const width = Math.max(1, Math.round(img.width * scale))
      const height = Math.max(1, Math.round(img.height * scale))
      const canvas = document.createElement('canvas')
      canvas.width = width
      canvas.height = height
      const ctx = canvas.getContext('2d')
      if (!ctx) {
        reject(new Error('Canvas 2D context unavailable'))
        return
      }
      ctx.drawImage(img, 0, 0, width, height)
      const encoded = canvas.toDataURL('image/jpeg', quality)
      const commaIdx = encoded.indexOf(',')
      resolve(commaIdx >= 0 ? encoded.slice(commaIdx + 1) : encoded)
    }
    img.onerror = () => reject(new Error('Failed to decode image file'))
    img.src = dataUrl
  })
}
