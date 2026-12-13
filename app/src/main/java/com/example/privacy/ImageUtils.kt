package com.example.privacy

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

data class AttachedImage(
    val previewBitmap: Bitmap,
    val jpegBytes: ByteArray
)

object ImageUtils {
    private const val MAX_DIMENSION_PX = 1280

    fun createCameraOutputUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "jarvis_capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun loadAndDownscale(context: Context, uri: Uri): AttachedImage? =
        withContext(Dispatchers.IO) {
            runCatching {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                val rawW = boundsOpts.outWidth
                val rawH = boundsOpts.outHeight
                if (rawW <= 0 || rawH <= 0) return@runCatching null

                var sampleSize = 1
                while ((rawW / sampleSize) > MAX_DIMENSION_PX * 2 ||
                    (rawH / sampleSize) > MAX_DIMENSION_PX * 2
                ) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@runCatching null

                val maxSide = max(decoded.width, decoded.height)
                val scaled = if (maxSide > MAX_DIMENSION_PX) {
                    val ratio = MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()
                    val newW = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
                    val newH = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(decoded, newW, newH, true).also {
                        if (it !== decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }

                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                AttachedImage(previewBitmap = scaled, jpegBytes = out.toByteArray())
            }.getOrNull()
        }
}
