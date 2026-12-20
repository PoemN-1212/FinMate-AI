package com.example.pjmobile.ai.nlp

import java.util.TimeZone

/**
 * Facade for Fast-Path On-Device NLP:
 * 1) Extracts structured amount, time range, and clean note via `VietnameseAmountParser`.
 * 2) Classifies `intent` + `category` using `TfliteIntentClassifier` when bundled in assets,
 *    seamlessly falling back to `KeywordFallbackClassifier` otherwise.
 */
class HybridNlpEngine(
    private val tfliteClassifier: TfliteIntentClassifier? = null,
    private val fallbackClassifier: KeywordFallbackClassifier = KeywordFallbackClassifier(),
    private val personalMatchProvider: ((String) -> PersonalMatchResult?)? = null,
) {
    private val activeClassifier: IntentCategoryClassifier
        get() = if (tfliteClassifier != null && tfliteClassifier.isReady) {
            tfliteClassifier
        } else {
            fallbackClassifier
        }

    fun analyze(
        rawText: String,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): HybridNlpResult {
        val parsed = VietnameseAmountParser.parse(rawText, nowMs, timeZone)
        val rawClass = activeClassifier.classify(rawText, parsed.amount)
        val personalMatch = personalMatchProvider?.invoke(rawText)

        // For QUERY_SUMMARY, use explicit category detection (or personal learned phrase) so general
        // queries like "hôm nay tiêu bao nhiêu?" summarize ALL categories instead of filtering to KHAC.
        val explicitCat = fallbackClassifier.detectExplicitCategory(rawText)
            ?: personalMatch?.rule?.category
        val refinedClass = when {
            rawClass.intent == NlpIntent.QUERY_SUMMARY -> {
                rawClass.copy(
                    category = explicitCat ?: rawClass.category,
                    hasExplicitCategoryMention = explicitCat != null,
                    isPersonalized = personalMatch != null && fallbackClassifier.detectExplicitCategory(rawText) == null,
                    matchedPersonalPhrase = personalMatch?.rule?.displayPhrase,
                )
            }
            rawClass.intent == NlpIntent.ADVICE_REQUEST -> rawClass
            personalMatch != null -> {
                val learnedIntent = NlpIntent.fromCode(personalMatch.rule.intent)
                val resolvedIntent = if (learnedIntent == NlpIntent.LOG_INCOME || learnedIntent == NlpIntent.LOG_EXPENSE) {
                    learnedIntent
                } else {
                    rawClass.intent
                }
                rawClass.copy(
                    intent = resolvedIntent,
                    category = personalMatch.rule.category,
                    intentConfidence = maxOf(rawClass.intentConfidence, personalMatch.confidence),
                    categoryConfidence = personalMatch.confidence,
                    isPersonalized = true,
                    matchedPersonalPhrase = personalMatch.rule.displayPhrase,
                )
            }
            else -> rawClass
        }

        return HybridNlpResult(
            parsed = parsed,
            classification = refinedClass,
        )
    }

    fun status(): EdgeNlpStatus {
        val loaded = tfliteClassifier != null && tfliteClassifier.isReady
        return EdgeNlpStatus(
            isTfliteLoaded = loaded,
            activeEngine = if (loaded) NlpEngineType.TFLITE else NlpEngineType.KEYWORD_FALLBACK,
            modelAssetPath = tfliteClassifier?.modelAssetPath ?: TfliteIntentClassifier.DEFAULT_MODEL_ASSET_PATH,
            modelSizeBytes = tfliteClassifier?.modelSizeBytes,
            vocabSize = tfliteClassifier?.vocabSize,
            detailMessage = tfliteClassifier?.loadDetailMessage
                ?: "Đang chạy bộ phân loại Keyword Fallback (chưa nạp file .tflite)",
        )
    }

    fun runLatencyBenchmark(): NlpBenchmarkReport {
        val samples = listOf(
            "sáng ăn bún bò 45k",
            "đổ xăng 60k",
            "mua áo trên shopee 250k",
            "đóng tiền điện tháng này 1tr2",
            "nhận lương tháng 12 15tr",
            "cf sữa đá 29k",
            "hôm nay tiêu bao nhiêu?",
            "tháng này ăn uống hết bao nhiêu?",
            "tháng này tôi tiêu hoang mục nào? lập kế hoạch tiết kiệm",
            "khám răng nha khoa 350k",
        )
        // Warm up 1 run to stabilize JIT / TFLite buffers
        analyze(samples.first())

        val latencies = samples.map { analyze(it).classification.latencyMs }
        val avg = latencies.average().toFloat()
        return NlpBenchmarkReport(
            engine = activeClassifier.engineType,
            sampleCount = samples.size,
            avgLatencyMs = avg,
            minLatencyMs = latencies.minOrNull() ?: 0f,
            maxLatencyMs = latencies.maxOrNull() ?: 0f,
        )
    }

    fun close() {
        tfliteClassifier?.close()
        fallbackClassifier.close()
    }
}
