package com.example.pjmobile.domain.usecase

import android.net.Uri
import com.example.pjmobile.ai.nlp.HybridNlpEngine
import com.example.pjmobile.ai.nlp.NlpEngineType
import com.example.pjmobile.ai.ocr.ParsedReceipt
import com.example.pjmobile.ai.ocr.ReceiptImageStore
import com.example.pjmobile.ai.ocr.ReceiptLineItem
import com.example.pjmobile.ai.ocr.ReceiptOcrEngine
import com.example.pjmobile.ai.ocr.ReceiptParser
import com.example.pjmobile.domain.model.Category
import java.io.File

data class CategorizedReceiptItem(
    val item: ReceiptLineItem,
    val suggestedCategory: Category,
)

data class ReceiptScanResult(
    val tempImageFile: File?,
    val parsedReceipt: ParsedReceipt,
    val suggestedCategory: Category,
    val suggestedNote: String,
    val ocrLatencyMs: Long,
    val nlpLatencyMs: Float,
    val nlpEngine: NlpEngineType,
    val nlpConfidence: Float,
    val isSampleDemo: Boolean = false,
    val categorizedItems: List<CategorizedReceiptItem> = emptyList(),
)

/**
 * Full Module 1 -> Module 2 Offline Edge AI pipeline:
 *  1) Compress image locally (`ReceiptImageStore`).
 *  2) Run Google ML Kit Text Recognition v2 offline (`ReceiptOcrEngine`).
 *  3) Extract total amount, date, merchant & items (`ReceiptParser`).
 *  4) Classify expense category via Module 2 (`HybridNlpEngine` — TextCNN `.tflite` / Fallback).
 */
class ScanReceiptUseCase(
    private val imageStore: ReceiptImageStore,
    private val ocrEngine: ReceiptOcrEngine,
    private val hybridNlpEngine: HybridNlpEngine,
) {
    suspend fun scanFromGalleryUri(uri: Uri): ReceiptScanResult {
        val compressed = imageStore.compressUriToTempFile(uri)
        val ocr = ocrEngine.recognizeFile(compressed)
        return buildScanResult(
            tempFile = compressed,
            rawText = ocr.structuredText,
            ocrLatencyMs = ocr.latencyMs,
            isSampleDemo = false,
        )
    }

    suspend fun scanFromCapturedFile(rawCameraFile: File): ReceiptScanResult {
        val compressed = imageStore.compressFileInPlace(rawCameraFile)
        runCatching { rawCameraFile.delete() }
        val ocr = ocrEngine.recognizeFile(compressed)
        return buildScanResult(
            tempFile = compressed,
            rawText = ocr.structuredText,
            ocrLatencyMs = ocr.latencyMs,
            isSampleDemo = false,
        )
    }

    /** Offline sample receipt helper for quick verification on emulators without camera/photos. */
    fun analyzeSampleReceiptText(rawReceiptText: String): ReceiptScanResult =
        buildScanResult(
            tempFile = null,
            rawText = rawReceiptText,
            ocrLatencyMs = 0L,
            isSampleDemo = true,
        )

    private fun buildScanResult(
        tempFile: File?,
        rawText: String,
        ocrLatencyMs: Long,
        isSampleDemo: Boolean,
    ): ReceiptScanResult {
        val parsed = ReceiptParser.parse(rawText)
        val queryForNlp = parsed.buildClassificationQuery()
        val nlp = hybridNlpEngine.analyze(queryForNlp)

        val resolvedCategory = when {
            nlp.classification.category == Category.THU_NHAP -> Category.KHAC
            else -> nlp.classification.category
        }

        val note = buildString {
            if (!parsed.merchantName.isNullOrBlank()) {
                append(parsed.merchantName)
            } else if (parsed.itemHints.isNotEmpty()) {
                append(parsed.itemHints.first())
            } else {
                append("Hóa đơn quét OCR")
            }
        }.take(80)

        val categorizedItems = parsed.lineItems.map { lineItem ->
            val itemNlp = hybridNlpEngine.analyze("${lineItem.name} ${lineItem.lineTotal}đ")
            val itemCat = when {
                itemNlp.classification.category == Category.THU_NHAP -> resolvedCategory
                else -> itemNlp.classification.category
            }
            CategorizedReceiptItem(item = lineItem, suggestedCategory = itemCat)
        }

        return ReceiptScanResult(
            tempImageFile = tempFile,
            parsedReceipt = parsed,
            suggestedCategory = resolvedCategory,
            suggestedNote = note,
            ocrLatencyMs = ocrLatencyMs,
            nlpLatencyMs = nlp.classification.latencyMs,
            nlpEngine = nlp.classification.engine,
            nlpConfidence = nlp.classification.categoryConfidence,
            isSampleDemo = isSampleDemo,
            categorizedItems = categorizedItems,
        )
    }
}
