export const MAX_VIDEO_SIZE_BYTES = 50 * 1024 * 1024 // 50 MB limit enforced by ChatController

export interface ExtractedVideoStoryboard {
  storyboardBase64: string
  previewDataUrl: string
  frameCount: number
  durationSeconds: number
  videoSizeBytes: number
  fileName: string
}

const SUPPORTED_VIDEO_EXTENSIONS = new Set(['mp4', 'mov', 'webm', 'm4v', 'avi', 'mkv', '3gp'])

/**
 * Validates and samples up to 4 evenly distributed keyframes from a local video file
 * into a 768x576 2x2 storyboard JPEG suitable for `/api/chat/video/stream`.
 */
export async function extractVideoStoryboard(file: File): Promise<ExtractedVideoStoryboard> {
  const ext = file.name.split('.').pop()?.toLowerCase() ?? ''
  if (!file.type.startsWith('video/') && !SUPPORTED_VIDEO_EXTENSIONS.has(ext)) {
    throw new Error('Please choose a valid video file (MP4, WebM, MOV, or MKV).')
  }
  if (file.size <= 0) {
    throw new Error('The selected video file is empty.')
  }
  if (file.size > MAX_VIDEO_SIZE_BYTES) {
    throw new Error('Video exceeds the 50 MB size limit. Please upload a shorter clip.')
  }

  const objectUrl = URL.createObjectURL(file)
  const video = document.createElement('video')
  video.preload = 'auto'
  video.muted = true
  video.playsInline = true

  try {
    await new Promise<void>((resolve, reject) => {
      video.onloadedmetadata = () => resolve()
      video.onerror = () => reject(new Error('Could not decode this video format in the browser.'))
      video.src = objectUrl
    })

    const duration = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : 1
    const srcW = video.videoWidth || 640
    const srcH = video.videoHeight || 480

    const fractions = [0.15, 0.4, 0.65, 0.88]
    const timestamps = fractions.map((f) => Math.min(Math.max(0.05, duration * f), Math.max(0.05, duration - 0.05)))

    const canvas = document.createElement('canvas')
    const totalW = 768
    const totalH = 576
    const cellW = totalW / 2
    const cellH = totalH / 2
    canvas.width = totalW
    canvas.height = totalH

    const ctx = canvas.getContext('2d')
    if (!ctx) {
      throw new Error('Canvas rendering context unavailable.')
    }
    ctx.fillStyle = '#0F172A'
    ctx.fillRect(0, 0, totalW, totalH)

    let captured = 0
    for (let i = 0; i < timestamps.length; i++) {
      const targetTime = timestamps[i]
      await new Promise<void>((resolve, reject) => {
        const onSeeked = () => {
          cleanup()
          resolve()
        }
        const onErr = () => {
          cleanup()
          reject(new Error('Failed to seek video frame for storyboard extraction.'))
        }
        const cleanup = () => {
          video.removeEventListener('seeked', onSeeked)
          video.removeEventListener('error', onErr)
        }
        video.addEventListener('seeked', onSeeked, { once: true })
        video.addEventListener('error', onErr, { once: true })
        video.currentTime = targetTime
      })

      const col = i % 2
      const row = Math.floor(i / 2)
      const dx = col * cellW
      const dy = row * cellH

      // Center-crop / cover fit into 384x288 cell
      const scale = Math.min(cellW / srcW, cellH / srcH)
      const drawW = srcW * scale
      const drawH = srcH * scale
      const offsetX = dx + (cellW - drawW) / 2
      const offsetY = dy + (cellH - drawH) / 2

      ctx.fillStyle = '#090D16'
      ctx.fillRect(dx, dy, cellW, cellH)
      ctx.drawImage(video, offsetX, offsetY, drawW, drawH)

      // Timestamp pill badge matching backend prompt convention ("Frame 1 (0.8s)")
      const label = `Frame ${i + 1} (${targetTime.toFixed(1)}s)`
      ctx.fillStyle = 'rgba(15, 23, 42, 0.78)'
      ctx.fillRect(dx + 10, dy + 10, 126, 24)
      ctx.fillStyle = '#F8FAFC'
      ctx.font = 'bold 12px sans-serif'
      ctx.fillText(label, dx + 18, dy + 26)
      captured++
    }

    const previewDataUrl = canvas.toDataURL('image/jpeg', 0.84)
    const storyboardBase64 = previewDataUrl.replace(/^data:image\/jpeg;base64,/, '')

    return {
      storyboardBase64,
      previewDataUrl,
      frameCount: captured,
      durationSeconds: Number(duration.toFixed(1)),
      videoSizeBytes: file.size,
      fileName: file.name,
    }
  } finally {
    video.removeAttribute('src')
    video.load()
    URL.revokeObjectURL(objectUrl)
  }
}
