package com.example.pjmobile.ai.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

data class OcrRawOutput(
    val structuredText: String,
    val lineCount: Int,
    val latencyMs: Long,
)

/**
 * 100% Offline Google ML Kit Text Recognition v2 (Bundled) wrapper.
 *
 * Reconstructs visual horizontal receipt rows by grouping ML Kit `Text.Line` bounding boxes
 * along the Y-axis and sorting left-to-right, fixing the classic thermal-receipt 2-column split.
 */
class ReceiptOcrEngine(context: Context) {
    private val appContext = context.applicationContext
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognizeFile(file: File): OcrRawOutput = withContext(Dispatchers.Default) {
        val inputImage = InputImage.fromFilePath(appContext, Uri.fromFile(file))
        processInputImage(inputImage)
    }

    suspend fun recognizeUri(uri: Uri): OcrRawOutput = withContext(Dispatchers.Default) {
        val inputImage = InputImage.fromFilePath(appContext, uri)
        processInputImage(inputImage)
    }

    private suspend fun processInputImage(image: InputImage): OcrRawOutput {
        val startMs = System.currentTimeMillis()
        val visionText: Text = suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { ex ->
                    if (cont.isActive) cont.resumeWithException(ex)
                }
        }
        val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val reconstructed = reconstructReceiptRows(visionText)
        val lineCount = reconstructed.lines().count { it.isNotBlank() }
        return OcrRawOutput(
            structuredText = reconstructed,
            lineCount = lineCount,
            latencyMs = elapsedMs,
        )
    }

    /**
     * Groups ML Kit lines sharing roughly the same Y center into a single visual row
     * sorted left-to-right so two-column receipts (`TỔNG CỘNG` ... `185.000`) reunite cleanly.
     */
    private fun reconstructReceiptRows(visionText: Text): String {
        val allLines = visionText.textBlocks.flatMap { it.lines }
        if (allLines.isEmpty()) return visionText.text.trim()

        val positioned = allLines.mapNotNull { line ->
            val box = line.boundingBox ?: return@mapNotNull null
            Triple(line.text.trim(), box, (box.top + box.bottom) / 2f)
        }.filter { it.first.isNotEmpty() }

        if (positioned.isEmpty()) return visionText.text.trim()

        val sortedByY = positioned.sortedBy { it.third }
        val avgHeight = positioned.map { (it.second.bottom - it.second.top).coerceAtLeast(10) }
            .average()
            .toFloat()
            .coerceAtLeast(12f)
        val yTolerance = avgHeight * 0.58f

        val rows = mutableListOf<MutableList<Triple<String, android.graphics.Rect, Float>>>()
        for (item in sortedByY) {
            val matchingRow = rows.lastOrNull()?.let { row ->
                val rowCenterY = row.map { it.third }.average().toFloat()
                if (abs(item.third - rowCenterY) <= yTolerance) row else null
            }
            if (matchingRow != null) {
                matchingRow.add(item)
            } else {
                rows.add(mutableListOf(item))
            }
        }

        return rows.joinToString("\n") { row ->
            row.sortedBy { it.second.left }.joinToString("  ") { it.first }
        }
    }

    fun close() {
        runCatching { recognizer.close() }
    }
}
