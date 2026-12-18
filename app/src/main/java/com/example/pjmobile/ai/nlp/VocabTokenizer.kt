package com.example.pjmobile.ai.nlp

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

data class VocabSpec(
    @SerializedName("max_len") val maxLen: Int = 32,
    @SerializedName("pad_token") val padToken: String = "<PAD>",
    @SerializedName("unk_token") val unkToken: String = "<UNK>",
    @SerializedName("word2idx") val word2idx: Map<String, Int> = emptyMap(),
    @SerializedName("intent_labels") val intentLabels: List<String> = DEFAULT_INTENT_LABELS,
    @SerializedName("category_labels") val categoryLabels: List<String> = DEFAULT_CATEGORY_LABELS,
) {
    companion object {
        val DEFAULT_INTENT_LABELS = listOf(
            "LOG_EXPENSE",
            "LOG_INCOME",
            "QUERY_SUMMARY",
            "ADVICE_REQUEST",
        )
        val DEFAULT_CATEGORY_LABELS = listOf(
            "AN_UONG",
            "DI_CHUYEN",
            "MUA_SAM",
            "HOA_DON",
            "GIAI_TRI",
            "HOC_TAP",
            "SUC_KHOE",
            "THU_NHAP",
            "KHAC",
        )
    }
}

/**
 * Word-level vocabulary tokenizer matching `ml/dataset_generator.py` and `ml/finmate_kd_train.ipynb`.
 * Produces fixed-length `IntArray(maxLen)` for direct TextCNN `.tflite` input.
 */
class VocabTokenizer(val spec: VocabSpec) {
    private val padId: Int = spec.word2idx[spec.padToken] ?: 0
    private val unkId: Int = spec.word2idx[spec.unkToken] ?: 1

    val vocabSize: Int get() = spec.word2idx.size
    val maxLen: Int get() = spec.maxLen.coerceAtLeast(1)

    fun encode(rawText: String): IntArray {
        val normalized = VietnameseAmountParser.normalizeForModel(rawText)
        val tokens = if (normalized.isEmpty()) emptyList() else normalized.split(' ')
        val ids = IntArray(maxLen) { padId }
        val limit = minOf(tokens.size, maxLen)
        for (i in 0 until limit) {
            val token = tokens[i]
            ids[i] = spec.word2idx[token] ?: unkId
        }
        return ids
    }

    companion object {
        fun fromJson(json: String, gson: Gson = Gson()): VocabTokenizer {
            val parsed = gson.fromJson(json, VocabSpec::class.java) ?: VocabSpec()
            return VocabTokenizer(parsed)
        }
    }
}
