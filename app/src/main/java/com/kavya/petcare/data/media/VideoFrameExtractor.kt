package com.kavya.petcare.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class ExtractedVideoFrames(
    val previewBitmap: Bitmap,
    val storyboardBase64: String,
    val frameCount: Int,
    val durationSeconds: Float,
    val videoSizeBytes: Long,
    val fileName: String
)

object VideoFrameExtractor {
    const val MAX_VIDEO_SIZE_BYTES = 50L * 1024L * 1024L // 50 MB limit
    private const val STORYBOARD_WIDTH = 768
    private const val STORYBOARD_HEIGHT = 576

    private val ALLOWED_MIME_PREFIXES = listOf("video/")
    private val ALLOWED_EXTENSIONS = setOf("mp4", "mov", "mkv", "avi", "webm", "3gp", "m4v")

    /**
     * Validates format and size (<= 50 MB), extracts 4 chronological keyframes
     * (at 15%, 40%, 65%, 88% duration), and composes them into a labeled 2x2 storyboard JPEG.
     */
    suspend fun extractForAnalysis(context: Context, videoUri: Uri): Result<ExtractedVideoFrames> =
        withContext(Dispatchers.IO) {
            var retriever: MediaMetadataRetriever? = null
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(videoUri)?.lowercase().orEmpty()
                var displayName = "pet_video.mp4"
                var fileSizeBytes = 0L

                resolver.query(
                    videoUri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx)
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            fileSizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                }

                if (fileSizeBytes <= 0L) {
                    resolver.openAssetFileDescriptor(videoUri, "r")?.use { afd ->
                        if (afd.length > 0L) fileSizeBytes = afd.length
                    }
                }

                val ext = displayName.substringAfterLast('.', "").lowercase()
                val mimeOk = ALLOWED_MIME_PREFIXES.any { mimeType.startsWith(it) } || ext in ALLOWED_EXTENSIONS
                if (!mimeOk && mimeType.isNotEmpty()) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Unsupported video format ($mimeType). Please choose an MP4, MOV, MKV, or WebM pet video.")
                    )
                }

                if (fileSizeBytes > MAX_VIDEO_SIZE_BYTES) {
                    val mb = String.format("%.1f", fileSizeBytes / (1024f * 1024f))
                    return@withContext Result.failure(
                        IllegalArgumentException("Video size (${mb} MB) exceeds the 50 MB maximum limit. Please select a shorter clip.")
                    )
                }

                retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, videoUri)

                val durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val durationSeconds = durationMs / 1000f

                val fractions = if (durationMs > 1200L) {
                    listOf(0.15f, 0.40f, 0.65f, 0.88f)
                } else {
                    listOf(0.10f, 0.50f)
                }

                val frames = mutableListOf<Bitmap>()
                for (f in fractions) {
                    val timeUs = (durationMs * 1000L * f).toLong().coerceAtLeast(0L)
                    val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    if (frame != null) {
                        frames.add(frame)
                    }
                }

                if (frames.isEmpty()) {
                    val fallbackFrame = retriever.frameAtTime
                    if (fallbackFrame != null) {
                        frames.add(fallbackFrame)
                    }
                }

                if (frames.isEmpty()) {
                    return@withContext Result.failure(
                        IllegalStateException("Could not read frames from the selected video. Try another MP4 clip.")
                    )
                }

                val storyboard = composeStoryboardGrid(frames, durationSeconds)
                val outStream = ByteArrayOutputStream()
                storyboard.compress(Bitmap.CompressFormat.JPEG, 82, outStream)
                val encodedBase64 = Base64.encodeToString(outStream.toByteArray(), Base64.NO_WRAP)

                // Keep first crisp frame scaled down as UI card preview thumbnail, or storyboard itself
                val preview = Bitmap.createScaledBitmap(storyboard, 512, 384, true)
                frames.forEach { if (!it.isRecycled) it.recycle() }

                Result.success(
                    ExtractedVideoFrames(
                        previewBitmap = preview,
                        storyboardBase64 = encodedBase64,
                        frameCount = fractions.size.coerceAtMost(frames.size.coerceAtLeast(1)),
                        durationSeconds = durationSeconds,
                        videoSizeBytes = fileSizeBytes,
                        fileName = displayName
                    )
                )
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException("Unable to inspect video frames: ${e.localizedMessage ?: "Invalid clip"}")
                )
            } finally {
                try {
                    retriever?.release()
                } catch (_: Exception) {
                }
            }
        }

    private fun composeStoryboardGrid(frames: List<Bitmap>, durationSeconds: Float): Bitmap {
        val cols = if (frames.size <= 1) 1 else 2
        val rows = if (frames.size <= 2) 1 else 2
        val cellW = STORYBOARD_WIDTH / cols
        val cellH = STORYBOARD_HEIGHT / rows

        val canvasBitmap = Bitmap.createBitmap(STORYBOARD_WIDTH, STORYBOARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)
        canvas.drawColor(Color.BLACK)

        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 15, 23, 42)
            style = Paint.Style.FILL
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 22f
            isFakeBoldText = true
        }

        val count = frames.size.coerceAtMost(cols * rows)
        for (i in 0 until count) {
            val col = i % cols
            val row = i / cols
            val left = col * cellW
            val top = row * cellH
            val destRect = Rect(left, top, left + cellW, top + cellH)
            val frame = frames[i]
            canvas.drawBitmap(frame, null, destRect, null)

            // Draw chronological label pill so Qwen3-VL tracks sequence accurately
            val label = if (durationSeconds > 0f) {
                val sec = (durationSeconds * (i + 0.5f) / count)
                "Frame ${i + 1} (${String.format("%.1fs", sec)})"
            } else {
                "Frame ${i + 1}"
            }
            val textW = textPaint.measureText(label)
            canvas.drawRoundRect(
                (left + 8).toFloat(),
                (top + 8).toFloat(),
                (left + 22 + textW),
                (top + 38).toFloat(),
                8f,
                8f,
                badgePaint
            )
            canvas.drawText(label, (left + 15).toFloat(), (top + 31).toFloat(), textPaint)
        }

        return canvasBitmap
    }
}
