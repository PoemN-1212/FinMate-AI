package com.example.pjmobile.ai.slm

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.pjmobile.data.local.PreferencesManager
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class SlmModelStatus(
    val isModelConfigured: Boolean,
    val isFilePresent: Boolean,
    val modelPath: String?,
    val fileName: String?,
    val fileSizeBytes: Long?,
    val isRuntimeLoaded: Boolean,
    val detailMessage: String,
)

/**
 * Slow-Path On-Device Local SLM Engine powered by Google MediaPipe `tasks-genai`.
 *
 * Strictly obeys the APK-size constraint:
 *  - NEVER bundles any ~500MB-1GB SLM model inside `assets/`.
 *  - Side-loads external `.task` / `.bin` / `.litertlm` files chosen by the user via Android SAF,
 *    storing a single active model under `filesDir/slm/` for direct native POSIX `mmap` access.
 *  - Lazily initializes `LlmInference`, releases native RAM safely on `OutOfMemoryError`, and
 *    falls back cleanly without crashing low-RAM devices.
 */
class LocalSlmEngine(
    context: Context,
    private val preferencesManager: PreferencesManager,
) {
    private val appContext = context.applicationContext
    private val slmDir: File = File(appContext.filesDir, "slm").apply { mkdirs() }
    private val mutex = Mutex()

    @Volatile
    private var llmInference: LlmInference? = null

    @Volatile
    private var loadedModelPath: String? = null

    fun status(): SlmModelStatus {
        val path = preferencesManager.state.value.slmModelPath
        if (path.isNullOrBlank()) {
            return SlmModelStatus(
                isModelConfigured = false,
                isFilePresent = false,
                modelPath = null,
                fileName = null,
                fileSizeBytes = null,
                isRuntimeLoaded = false,
                detailMessage = "Chưa nạp file model ngoài (đang dùng On-Device RAG Fallback)",
            )
        }
        val file = File(path)
        val exists = file.exists() && file.isFile && file.length() > 0L
        val sizeBytes = if (exists) file.length() else null
        return SlmModelStatus(
            isModelConfigured = true,
            isFilePresent = exists,
            modelPath = path,
            fileName = file.name,
            fileSizeBytes = sizeBytes,
            isRuntimeLoaded = llmInference != null && loadedModelPath == path,
            detailMessage = if (exists) {
                "${file.name} (${formatSizeMb(sizeBytes)}) · Sẵn sàng Offline"
            } else {
                "Không tìm thấy tệp ${file.name} — chọn lại model hoặc dùng Fallback"
            },
        )
    }

    /**
     * Copies a user-selected external SLM file (`.task`, `.bin`, `.litertlm`) into app-private
     * `files/slm/` so MediaPipe native C++ can `mmap` it directly without Scoped Storage issues.
     */
    suspend fun importModelFromUri(uri: Uri): Result<SlmModelStatus> = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val displayName = resolveDisplayName(uri) ?: "finmate_local_slm.task"
                val lower = displayName.lowercase(Locale.US)
                val validExt = SUPPORTED_EXTENSIONS.any { lower.endsWith(it) }
                if (!validExt) {
                    return@withContext Result.failure(
                        IllegalArgumentException(
                            "Định dạng chưa hỗ trợ ($displayName). Vui lòng chọn tệp MediaPipe SLM (.task, .bin hoặc .litertlm).",
                        ),
                    )
                }

                // Release any active native runtime and remove old side-loaded files first
                releaseRuntimeUnlocked()
                slmDir.listFiles()?.forEach { runCatching { it.delete() } }

                val safeName = displayName.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
                val destFile = File(slmDir, safeName)
                val inputStream = appContext.contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(IllegalStateException("Không thể mở tệp model đã chọn."))

                inputStream.use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buffer = ByteArray(COPY_BUFFER_BYTES)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }

                if (!destFile.exists() || destFile.length() < MIN_MODEL_BYTES) {
                    runCatching { destFile.delete() }
                    return@withContext Result.failure(
                        IllegalArgumentException("Tệp model quá nhỏ hoặc bị hỏng (${destFile.length()} bytes)."),
                    )
                }

                preferencesManager.setSlmModelPath(destFile.absolutePath)
                Result.success(status())
            } catch (e: Throwable) {
                Result.failure(Exception(e.message ?: "Không thể nhập tệp model SLM."))
            }
        }
    }

    suspend fun removeModel(): SlmModelStatus = withContext(Dispatchers.IO) {
        mutex.withLock {
            releaseRuntimeUnlocked()
            slmDir.listFiles()?.forEach { runCatching { it.delete() } }
            preferencesManager.setSlmModelPath(null)
            status()
        }
    }

    /**
     * Generates an offline Vietnamese RAG response using the side-loaded 4-bit SLM.
     * Returns `Result.failure` cleanly (never crashes) when model isn't loaded or RAM is insufficient.
     */
    suspend fun generateResponse(prompt: String): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val currentPath = preferencesManager.state.value.slmModelPath
            if (currentPath.isNullOrBlank()) {
                return@withContext Result.failure(IllegalStateException("SLM_NOT_CONFIGURED"))
            }
            val modelFile = File(currentPath)
            if (!modelFile.exists() || modelFile.length() < MIN_MODEL_BYTES) {
                return@withContext Result.failure(IllegalStateException("SLM_FILE_MISSING"))
            }

            val startMs = System.currentTimeMillis()
            try {
                val inference = getOrCreateInferenceUnlocked(currentPath)
                val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                    .setTemperature(0.6f)
                    .setTopK(40)
                    .build()

                val rawOutput = LlmInferenceSession.createFromOptions(inference, sessionOptions).use { session ->
                    session.addQueryChunk(prompt)
                    session.generateResponse().orEmpty().trim()
                }
                val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                if (rawOutput.isBlank()) {
                    Result.failure(IllegalStateException("SLM_EMPTY_RESPONSE"))
                } else {
                    Result.success(rawOutput to elapsedMs)
                }
            } catch (oom: OutOfMemoryError) {
                releaseRuntimeUnlocked()
                Result.failure(IllegalStateException("Thiết bị không đủ RAM cho Local SLM — tự chuyển sang On-Device RAG Fallback.", oom))
            } catch (e: Throwable) {
                releaseRuntimeUnlocked()
                Result.failure(Exception(e.message ?: "Lỗi suy luận Local SLM", e))
            }
        }
    }

    fun releaseRuntime() {
        runCatching { releaseRuntimeUnlocked() }
    }

    private fun getOrCreateInferenceUnlocked(modelPath: String): LlmInference {
        val existing = llmInference
        if (existing != null && loadedModelPath == modelPath) {
            return existing
        }
        releaseRuntimeUnlocked()
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelPath)
            .setMaxTokens(MAX_TOKENS)
            .build()
        val created = LlmInference.createFromOptions(appContext, options)
        llmInference = created
        loadedModelPath = modelPath
        return created
    }

    private fun releaseRuntimeUnlocked() {
        runCatching { llmInference?.close() }
        llmInference = null
        loadedModelPath = null
    }

    private fun resolveDisplayName(uri: Uri): String? {
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun formatSizeMb(bytes: Long?): String {
        if (bytes == null) return "?"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.0f MB", mb)
        }
    }

    companion object {
        private val SUPPORTED_EXTENSIONS = listOf(".task", ".bin", ".litertlm", ".tflite")
        private const val COPY_BUFFER_BYTES = 64 * 1024
        private const val MIN_MODEL_BYTES = 1024L * 1024L // >= 1 MB sanity threshold
        private const val MAX_TOKENS = 512
    }
}
