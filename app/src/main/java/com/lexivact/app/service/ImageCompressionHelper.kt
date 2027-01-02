package com.lexivact.app.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

data class CompressedExamImage(
    val base64: String,
    val mimeType: String,
    val byteSize: Int,
    val width: Int,
    val height: Int
)

/**
 * Downsamples and compresses paper-exam photos from Camera or Gallery to compact JPEG
 * base64 payloads suitable for Gemini Vision without adding third-party imaging libraries.
 */
object ImageCompressionHelper {

    private const val CAMERA_SUBDIR = "camera_scans"
    private const val DEFAULT_MAX_DIMENSION_PX = 1600
    private const val DEFAULT_MAX_BYTES = 1_200_000

    fun createTempCameraImageUri(context: Context): Uri {
        val dir = File(context.cacheDir, CAMERA_SUBDIR).apply { mkdirs() }
        // Clean stale scans older than 24h so cache stays tidy.
        val cutoff = System.currentTimeMillis() - 86_400_000L
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                file.delete()
            }
        }
        val imageFile = File(dir, "exam_scan_${System.currentTimeMillis()}.jpg")
        val authority = "${context.packageName}.fileprovider"
        return FileProvider.getUriForFile(context, authority, imageFile)
    }

    fun compressUriToBase64Jpeg(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = DEFAULT_MAX_DIMENSION_PX,
        maxBytes: Int = DEFAULT_MAX_BYTES
    ): Result<CompressedExamImage> {
        val resolver = context.contentResolver
        return try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            } ?: return Result.failure(IllegalArgumentException("Không thể mở ảnh đã chọn."))

            val srcWidth = boundsOptions.outWidth
            val srcHeight = boundsOptions.outHeight
            if (srcWidth <= 0 || srcHeight <= 0) {
                return Result.failure(IllegalArgumentException("Tệp đã chọn không phải ảnh hợp lệ."))
            }

            var inSampleSize = 1
            while (max(srcWidth / inSampleSize, srcHeight / inSampleSize) > maxDimensionPx * 2) {
                inSampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return Result.failure(IllegalArgumentException("Không thể giải mã ảnh đã chọn."))

            var working = decoded
            val maxSide = max(working.width, working.height)
            if (maxSide > maxDimensionPx) {
                val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
                val targetW = (working.width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (working.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(working, targetW, targetH, true)
                if (scaled !== working) {
                    working.recycle()
                    working = scaled
                }
            }

            val finalWidth = working.width
            val finalHeight = working.height
            var bytes: ByteArray
            val qualities = intArrayOf(85, 72, 60, 48, 36)
            val baos = ByteArrayOutputStream()
            bytes = ByteArray(0)
            for (q in qualities) {
                baos.reset()
                working.compress(Bitmap.CompressFormat.JPEG, q, baos)
                bytes = baos.toByteArray()
                if (bytes.size <= maxBytes) break
            }
            working.recycle()

            if (bytes.isEmpty()) {
                return Result.failure(IllegalArgumentException("Không thể nén ảnh sang JPEG."))
            }
            if (bytes.size > maxBytes * 2) {
                return Result.failure(
                    IllegalArgumentException("Ảnh quá lớn sau khi nén (${bytes.size / 1024} KB). Hãy chụp gần hơn hoặc cắt bớt viền.")
                )
            }

            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            Result.success(
                CompressedExamImage(
                    base64 = base64,
                    mimeType = "image/jpeg",
                    byteSize = bytes.size,
                    width = finalWidth,
                    height = finalHeight
                )
            )
        } catch (e: OutOfMemoryError) {
            Result.failure(IllegalArgumentException("Ảnh có độ phân giải quá cao, không đủ bộ nhớ để xử lý."))
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Lỗi đọc/nén ảnh: ${e.message ?: "không xác định"}"))
        }
    }
}
