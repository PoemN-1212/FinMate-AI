package com.example.pjmobile.ai.nlp

import com.example.pjmobile.data.local.dao.NlpCorrectionDao
import com.example.pjmobile.data.local.entity.NlpCorrectionEntity
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.PersonalNlpRule
import com.example.pjmobile.domain.model.SyncStatus
import com.example.pjmobile.domain.model.newUuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

data class PersonalMatchResult(
    val rule: PersonalNlpRule,
    val confidence: Float,
)

/**
 * Pure Kotlin matcher for On-Device Personalization (100% Offline, <0.2ms, JVM-testable).
 * Learns user-specific merchants, slang, or recurring descriptions (e.g., "quán cô Ba" -> AN_UONG,
 * "tiền clb" -> HOC_TAP) whenever the user edits an AI-classified transaction.
 */
object PersonalNlpMatcher {

    private val stopWords = setOf(
        "<num>", "sang", "trua", "chieu", "toi", "dem", "nay", "hom", "qua",
        "tuan", "thang", "nam", "vua", "moi", "het", "mat", "ton", "gia",
        "toi", "minh", "bang", "tien", "vnd", "dong", "d", "k",
        "momo", "zalopay", "vcb", "ck", "chuyen", "khoan", "quet", "the", "mat",
        "o", "tai", "voi", "cung", "cho", "di", "ghe", "mua",
    )

    fun extractCanonicalKey(rawText: String): String {
        val modelNorm = VietnameseAmountParser.normalizeForModel(rawText)
        val ascii = stripAccents(modelNorm)
        val tokens = ascii.split(' ').filter { it.isNotBlank() && it != "<num>" }
        if (tokens.isEmpty()) return ""
        val filtered = tokens.filterNot { it in stopWords }
        val chosen = if (filtered.isNotEmpty()) filtered else tokens
        return chosen.joinToString(" ").trim()
    }

    fun buildDisplayPhrase(rawText: String): String {
        val cleaned = VietnameseAmountParser.parse(rawText).cleanNote
            .replace(Regex("""\s+"""), " ")
            .trim()
        return cleaned.take(48).ifBlank { rawText.trim().take(48) }
    }

    fun findBestMatch(rawText: String, rules: List<PersonalNlpRule>): PersonalMatchResult? {
        if (rules.isEmpty()) return null
        val inputKey = extractCanonicalKey(rawText)
        val inputFullAscii = stripAccents(VietnameseAmountParser.normalizeForModel(rawText))
            .replace("<num>", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (inputKey.length < 2 && inputFullAscii.length < 2) return null

        val inputTokens = inputKey.split(' ').filter { it.isNotBlank() }.toSet()
        val paddedFull = " $inputFullAscii "

        var bestRule: PersonalNlpRule? = null
        var bestScore = 0f

        for (rule in rules) {
            val ruleKey = rule.normalizedPhrase.trim()
            if (ruleKey.length < 2) continue

            val score = when {
                // 1. Exact canonical phrase match ("sáng nay quán cô ba 45k" == "quán cô ba")
                inputKey == ruleKey || inputFullAscii == ruleKey -> 0.99f

                // 2. Whole-word span containment ("ghé quán cô ba ăn trưa 55k" contains "quan co ba")
                (ruleKey.length >= 4 || ruleKey.contains(' ')) && paddedFull.contains(" $ruleKey ") -> {
                    val coverage = (ruleKey.length.toFloat() / inputFullAscii.length.coerceAtLeast(1)).coerceIn(0.2f, 1f)
                    0.94f + 0.04f * coverage
                }

                // 3. High token Jaccard overlap (>= 75%)
                else -> {
                    val ruleTokens = ruleKey.split(' ').filter { it.isNotBlank() }.toSet()
                    if (ruleTokens.isEmpty() || inputTokens.isEmpty()) {
                        0f
                    } else {
                        val intersection = inputTokens.intersect(ruleTokens).size
                        val union = inputTokens.union(ruleTokens).size
                        val jaccard = intersection.toFloat() / union.toFloat()
                        if (jaccard >= 0.75f) 0.91f + 0.05f * jaccard else 0f
                    }
                }
            }

            if (score > bestScore || (score == bestScore && score > 0f && rule.hitCount > (bestRule?.hitCount ?: 0))) {
                bestScore = score
                bestRule = rule
            }
        }

        return bestRule?.let { PersonalMatchResult(it, bestScore.coerceAtMost(0.99f)) }
    }

    internal fun stripAccents(input: String): String {
        val lowered = input.lowercase(Locale.forLanguageTag("vi-VN")).replace('đ', 'd')
        val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}

/**
 * Room-backed in-memory cache of the active user's learned NLP corrections.
 * Keeps `HybridNlpEngine.analyze()` completely synchronous (<0.2ms) while persisting 100% offline.
 */
class PersonalNlpMemoryStore(
    private val dao: NlpCorrectionDao,
    private val onDataChanged: ((userId: String) -> Unit)? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val activeUserIdRef = AtomicReference<String?>(null)
    private val cachedRulesRef = AtomicReference<List<PersonalNlpRule>>(emptyList())

    suspend fun loadForUser(userId: String) {
        activeUserIdRef.set(userId)
        val rows = dao.getAllOnce(userId).map { it.toDomain() }
        cachedRulesRef.set(rows)
    }

    fun clearActiveCache() {
        activeUserIdRef.set(null)
        cachedRulesRef.set(emptyList())
    }

    fun observeRules(userId: String): Flow<List<PersonalNlpRule>> =
        dao.observeAll(userId).map { list ->
            val domain = list.map { it.toDomain() }
            if (activeUserIdRef.get() == userId) {
                cachedRulesRef.set(domain)
            }
            domain
        }

    fun currentRulesSnapshot(): List<PersonalNlpRule> = cachedRulesRef.get()

    fun matchSynchronous(rawText: String): PersonalMatchResult? {
        val match = PersonalNlpMatcher.findBestMatch(rawText, cachedRulesRef.get()) ?: return null
        // Record hit asynchronously without blocking fast-path inference
        scope.launch {
            runCatching { dao.incrementHit(match.rule.id, System.currentTimeMillis()) }
        }
        return match
    }

    suspend fun learnCorrection(
        userId: String,
        phraseText: String,
        intent: NlpIntent,
        category: Category,
    ): PersonalNlpRule? {
        val key = PersonalNlpMatcher.extractCanonicalKey(phraseText)
        if (key.length < 2) return null
        val display = PersonalNlpMatcher.buildDisplayPhrase(phraseText)
        val now = System.currentTimeMillis()
        val existing = dao.findExact(userId, key)
        val entity = NlpCorrectionEntity(
            id = existing?.id ?: newUuid(),
            userId = userId,
            normalizedPhrase = key,
            displayPhrase = display,
            intent = intent.name,
            category = category.name,
            hitCount = (existing?.hitCount ?: 0) + 1,
            updatedAt = now,
            deletedAt = null,
            syncStatus = SyncStatus.PENDING.name,
        )
        dao.upsert(entity)
        if (activeUserIdRef.get() == userId) {
            cachedRulesRef.set(dao.getAllOnce(userId).map { it.toDomain() })
        }
        onDataChanged?.invoke(userId)
        return entity.toDomain()
    }

    suspend fun deleteRule(userId: String, ruleId: String) {
        dao.softDeleteById(ruleId, System.currentTimeMillis())
        if (activeUserIdRef.get() == userId) {
            cachedRulesRef.set(dao.getAllOnce(userId).map { it.toDomain() })
        }
        onDataChanged?.invoke(userId)
    }

    suspend fun clearAllForUser(userId: String) {
        dao.softDeleteAllForUser(userId, System.currentTimeMillis())
        if (activeUserIdRef.get() == userId) {
            cachedRulesRef.set(emptyList())
        }
        onDataChanged?.invoke(userId)
    }
}
