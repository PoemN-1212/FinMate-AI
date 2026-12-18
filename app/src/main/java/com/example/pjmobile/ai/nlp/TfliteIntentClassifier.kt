package com.example.pjmobile.ai.nlp

import android.content.Context
import com.example.pjmobile.domain.model.Category
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.exp

/**
 * LiteRT / TensorFlow Lite runtime for the distilled multi-task TextCNN Student (~3 MB).
 *
 * Asset contract:
 *  - `assets/models/finmate_textcnn.tflite`
 *  - `assets/models/vocab.json`
 *
 * Input tensor: `Int32[1, max_len]`
 * Output tensors: `Float32[1, 4]` (intent) and `Float32[1, 9]` (category), resolved automatically
 * by tensor shape/name regardless of Keras/TFLite output ordering.
 */
class TfliteIntentClassifier(
    context: Context,
    private val fallbackHelper: KeywordFallbackClassifier = KeywordFallbackClassifier(),
    val modelAssetPath: String = DEFAULT_MODEL_ASSET_PATH,
    val vocabAssetPath: String = DEFAULT_VOCAB_ASSET_PATH,
) : IntentCategoryClassifier {

    override val engineType: NlpEngineType = NlpEngineType.TFLITE

    private var interpreter: Interpreter? = null
    private var tokenizer: VocabTokenizer? = null
    private var intentOutputIndex: Int = 0
    private var categoryOutputIndex: Int = 1

    var modelSizeBytes: Long? = null
        private set
    var loadDetailMessage: String = "Chưa kiểm tra"
        private set

    override val isReady: Boolean
        get() = interpreter != null && tokenizer != null

    val vocabSize: Int?
        get() = tokenizer?.vocabSize

    init {
        loadFromAssets(context.applicationContext)
    }

    private fun loadFromAssets(appContext: Context) {
        try {
            val assets = appContext.assets
            val vocabJson = assets.open(vocabAssetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsedTokenizer = VocabTokenizer.fromJson(vocabJson)

            val modelBuffer = loadModelBuffer(appContext, modelAssetPath)
            val options = Interpreter.Options().apply {
                setNumThreads(2)
            }
            val tflite = Interpreter(modelBuffer, options)

            // Resolve intent vs category output indices defensively (TFLite can reorder multi-head outputs).
            val outputCount = tflite.outputTensorCount
            var resolvedIntentIdx = 0
            var resolvedCategoryIdx = if (outputCount > 1) 1 else 0
            val intentSize = parsedTokenizer.spec.intentLabels.size
            val categorySize = parsedTokenizer.spec.categoryLabels.size

            for (i in 0 until outputCount) {
                val tensor = tflite.getOutputTensor(i)
                val name = tensor.name().lowercase()
                val lastDim = tensor.shape().lastOrNull() ?: -1
                when {
                    name.contains("intent") || lastDim == intentSize -> resolvedIntentIdx = i
                    name.contains("cat") || lastDim == categorySize -> resolvedCategoryIdx = i
                }
            }

            tokenizer = parsedTokenizer
            interpreter = tflite
            intentOutputIndex = resolvedIntentIdx
            categoryOutputIndex = resolvedCategoryIdx
            loadDetailMessage = "Đã nạp TextCNN .tflite (${formatSizeKb(modelSizeBytes)}, vocab=${parsedTokenizer.vocabSize})"
        } catch (e: Exception) {
            interpreter?.close()
            interpreter = null
            tokenizer = null
            loadDetailMessage = "Chưa có file $modelAssetPath — đang tự động dùng Keyword Fallback"
        }
    }

    override fun classify(rawText: String, parsedAmount: Long?): NlpClassificationResult {
        val tflite = interpreter ?: return fallbackHelper.classify(rawText, parsedAmount)
        val tok = tokenizer ?: return fallbackHelper.classify(rawText, parsedAmount)

        val startNs = System.nanoTime()
        val inputIds = tok.encode(rawText)
        val inputBatch = arrayOf(inputIds)

        val intentCount = tok.spec.intentLabels.size
        val categoryCount = tok.spec.categoryLabels.size
        val intentBuf = Array(1) { FloatArray(intentCount) }
        val categoryBuf = Array(1) { FloatArray(categoryCount) }

        val outputs = HashMap<Int, Any>(2).apply {
            put(intentOutputIndex, intentBuf)
            put(categoryOutputIndex, categoryBuf)
        }

        synchronized(tflite) {
            tflite.runForMultipleInputsOutputs(arrayOf<Any>(inputBatch), outputs)
        }

        val intentProbs = ensureProbabilities(intentBuf[0])
        val categoryProbs = ensureProbabilities(categoryBuf[0])

        val (bestIntentIdx, bestIntentConf) = argMax(intentProbs)
        val (bestCatIdx, bestCatConf) = argMax(categoryProbs)

        val intentCode = tok.spec.intentLabels.getOrNull(bestIntentIdx)
        val categoryCode = tok.spec.categoryLabels.getOrNull(bestCatIdx)

        var intent = NlpIntent.fromCode(intentCode)
        var category = Category.fromCode(categoryCode)

        // Ensure LOG_INCOME uses THU_NHAP if model returned a non-income category.
        if (intent == NlpIntent.LOG_INCOME && !category.isIncome && category != Category.KHAC) {
            category = Category.THU_NHAP
        }

        // Guard: if text has no amount and strong query/advice cue wasn't picked with high confidence.
        val explicitCat = fallbackHelper.detectExplicitCategory(rawText)
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000.0).toFloat()

        return NlpClassificationResult(
            intent = intent,
            category = category,
            intentConfidence = bestIntentConf,
            categoryConfidence = bestCatConf,
            latencyMs = elapsedMs,
            engine = NlpEngineType.TFLITE,
            hasExplicitCategoryMention = explicitCat != null ||
                (intent != NlpIntent.QUERY_SUMMARY && category != Category.KHAC),
        )
    }

    override fun close() {
        interpreter?.close()
        interpreter = null
    }

    private fun loadModelBuffer(appContext: Context, assetPath: String): ByteBuffer {
        return try {
            appContext.assets.openFd(assetPath).use { afd ->
                modelSizeBytes = afd.declaredLength
                FileInputStream(afd.fileDescriptor).use { fis ->
                    fis.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
                }
            }
        } catch (_: Exception) {
            val bytes = appContext.assets.open(assetPath).use { it.readBytes() }
            modelSizeBytes = bytes.size.toLong()
            ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply {
                put(bytes)
                rewind()
            }
        }
    }

    private fun ensureProbabilities(raw: FloatArray): FloatArray {
        if (raw.isEmpty()) return raw
        var sum = 0f
        var allNonNeg = true
        for (v in raw) {
            if (v < 0f) allNonNeg = false
            sum += v
        }
        if (allNonNeg && sum in 0.95f..1.05f) return raw

        val maxVal = raw.maxOrNull() ?: 0f
        val exps = FloatArray(raw.size)
        var expSum = 0.0
        for (i in raw.indices) {
            val e = exp((raw[i] - maxVal).toDouble())
            exps[i] = e.toFloat()
            expSum += e
        }
        if (expSum <= 0.0) return raw
        for (i in exps.indices) {
            exps[i] = (exps[i] / expSum).toFloat()
        }
        return exps
    }

    private fun argMax(probs: FloatArray): Pair<Int, Float> {
        var bestIdx = 0
        var bestVal = Float.NEGATIVE_INFINITY
        for (i in probs.indices) {
            if (probs[i] > bestVal) {
                bestVal = probs[i]
                bestIdx = i
            }
        }
        return bestIdx to bestVal.coerceIn(0f, 1f)
    }

    private fun formatSizeKb(bytes: Long?): String {
        if (bytes == null) return "?"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(java.util.Locale.US, "%.2f MB", mb)
        else "${bytes / 1024L} KB"
    }

    companion object {
        const val DEFAULT_MODEL_ASSET_PATH = "models/finmate_textcnn.tflite"
        const val DEFAULT_VOCAB_ASSET_PATH = "models/vocab.json"
    }
}
