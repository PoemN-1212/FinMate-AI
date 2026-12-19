package com.example.pjmobile.ai.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Local Offline-First storage & JPEG compressor for receipt photos (`<= 1280px`, ~150-300 KB).
 *
 * `receiptUrl` format conventions:
 *  - Pending upload (offline-ready): `"local:<txId>.jpg"`
 *  - Synced to Supabase private bucket `receipts`: `"receipts/<userId>/<txId>.jpg"`
 * In both cases, the local cached file lives at `filesDir/receipts/<txId>.jpg` for instant offline viewing.
 */
class ReceiptImageStore(context: Context) {
    private val appContext = context.applicationContext
    private val receiptsDir: File = File(appContext.filesDir, "receipts").apply { mkdirs() }

    suspend fun compressUriToTempFile(uri: Uri): File = withContext(Dispatchers.IO) {
        val rawBytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Không thể đọc ảnh đã chọn.")
        val orientation = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val compressed = decodeRotateAndCompress(rawBytes, orientation)
        val tempFile = File(receiptsDir, "scan_preview_${System.currentTimeMillis()}.jpg")
        FileOutputStream(tempFile).use { it.write(compressed) }
        tempFile
    }

    suspend fun compressFileInPlace(sourceFile: File): File = withContext(Dispatchers.IO) {
        val rawBytes = sourceFile.readBytes()
        val orientation = runCatching {
            ExifInterface(sourceFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val compressed = decodeRotateAndCompress(rawBytes, orientation)
        val outFile = File(receiptsDir, "scan_preview_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { it.write(compressed) }
        outFile
    }

    /** Promotes a temporary scanned image into permanent local receipt storage for `transactionId`. */
    suspend fun promoteTempToTransaction(tempFile: File, transactionId: String): String = withContext(Dispatchers.IO) {
        val target = File(receiptsDir, "$transactionId.jpg")
        if (tempFile.absolutePath != target.absolutePath && tempFile.exists()) {
            tempFile.copyTo(target, overwrite = true)
            tempFile.delete()
        }
        "$LOCAL_PREFIX$transactionId.jpg"
    }

    fun resolveLocalFile(receiptUrl: String?): File? {
        if (receiptUrl.isNullOrBlank()) return null
        val fileName = when {
            receiptUrl.startsWith(LOCAL_PREFIX) -> receiptUrl.removePrefix(LOCAL_PREFIX)
            receiptUrl.startsWith(REMOTE_PREFIX) -> receiptUrl.substringAfterLast('/')
            else -> return null
        }
        if (fileName.isBlank() || fileName.contains("..")) return null
        val f = File(receiptsDir, fileName)
        return if (f.exists() && f.length() > 0L) f else null
    }

    fun saveRemoteBytesToCache(receiptUrl: String, bytes: ByteArray): File {
        val fileName = receiptUrl.substringAfterLast('/').ifBlank { "${System.currentTimeMillis()}.jpg" }
        val target = File(receiptsDir, fileName)
        FileOutputStream(target).use { it.write(bytes) }
        return target
    }

    fun createCameraTempFile(): File = File(receiptsDir, "camera_raw_${System.currentTimeMillis()}.jpg")

    fun cleanupTempFiles() {
        receiptsDir.listFiles()
            ?.filter { it.name.startsWith("camera_raw_") || it.name.startsWith("scan_preview_") }
            ?.forEach { runCatching { it.delete() } }
    }

    private fun decodeRotateAndCompress(rawBytes: ByteArray, exifOrientation: Int): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxSide / (sample * 2) >= MAX_DIMENSION_PX) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: error("Không thể giải mã tệp ảnh.")

        val rotated = applyExifRotation(decoded, exifOrientation)
        val scaled = scaleDownIfNeeded(rotated, MAX_DIMENSION_PX)

        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
        if (scaled !== rotated) scaled.recycle()
        if (rotated !== decoded) rotated.recycle()
        decoded.recycle()
        return baos.toByteArray()
    }

    private fun applyExifRotation(bmp: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bmp
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private fun scaleDownIfNeeded(bmp: Bitmap, maxDim: Int): Bitmap {
        val w = bmp.width
        val h = bmp.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bmp
        val ratio = maxDim.toFloat() / longest.toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bmp, newW, newH, true)
    }

    companion object {
        const val LOCAL_PREFIX = "local:"
        const val REMOTE_PREFIX = "receipts/"
        private const val MAX_DIMENSION_PX = 1280
        private const val JPEG_QUALITY = 80
    }
}
