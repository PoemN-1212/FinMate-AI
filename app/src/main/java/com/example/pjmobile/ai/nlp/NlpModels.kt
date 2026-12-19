package com.example.pjmobile.ai.nlp

import com.example.pjmobile.domain.model.Category

enum class NlpIntent(val displayName: String) {
    LOG_EXPENSE("Ghi chi tiêu"),
    LOG_INCOME("Ghi thu nhập"),
    QUERY_SUMMARY("Hỏi thống kê"),
    ADVICE_REQUEST("Yêu cầu tư vấn");

    companion object {
        fun fromCode(code: String?): NlpIntent =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: LOG_EXPENSE
    }
}

enum class NlpEngineType(val shortLabel: String) {
    TFLITE("TextCNN"),
    KEYWORD_FALLBACK("Fallback"),
}

data class NlpClassificationResult(
    val intent: NlpIntent,
    val category: Category,
    val intentConfidence: Float,
    val categoryConfidence: Float,
    val latencyMs: Float,
    val engine: NlpEngineType,
    val hasExplicitCategoryMention: Boolean,
    val isPersonalized: Boolean = false,
    val matchedPersonalPhrase: String? = null,
)

data class HybridNlpResult(
    val parsed: ParsedInputMetadata,
    val classification: NlpClassificationResult,
)

data class EdgeNlpStatus(
    val isTfliteLoaded: Boolean,
    val activeEngine: NlpEngineType,
    val modelAssetPath: String,
    val modelSizeBytes: Long?,
    val vocabSize: Int?,
    val detailMessage: String,
)

data class NlpBenchmarkReport(
    val engine: NlpEngineType,
    val sampleCount: Int,
    val avgLatencyMs: Float,
    val minLatencyMs: Float,
    val maxLatencyMs: Float,
)

interface IntentCategoryClassifier {
    val engineType: NlpEngineType
    val isReady: Boolean
    fun classify(rawText: String, parsedAmount: Long?): NlpClassificationResult
    fun close() {}
}
