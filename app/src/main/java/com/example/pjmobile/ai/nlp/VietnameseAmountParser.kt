package com.example.pjmobile.ai.nlp

import com.example.pjmobile.domain.model.TimeBounds
import com.example.pjmobile.domain.model.TimeRange
import com.example.pjmobile.domain.model.YearMonthKey
import com.example.pjmobile.domain.util.DateTimeUtils
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.pow
import kotlin.math.roundToLong

data class ParsedTimeWindow(
    val range: TimeRange,
    val label: String,
    val bounds: TimeBounds,
    val suggestedTimestampMs: Long,
    val hasExplicitTime: Boolean,
    val explicitYearMonth: YearMonthKey? = null,
)

data class ParsedInputMetadata(
    val originalText: String,
    val amount: Long?,
    val matchedAmountRaw: String?,
    val timeWindow: ParsedTimeWindow,
    val cleanNote: String,
)

/**
 * Fast-Path Kotlin Regex extractor for Vietnamese currency expressions,
 * relative time ranges, and clean transaction notes (< 1 ms on CPU).
 */
object VietnameseAmountParser {
    private val viLocale = Locale.forLanguageTag("vi-VN")

    // 1) Compact million shorthand: "1tr2", "1tr25", "1tr250", "1m2", "1 triệu 2"
    private val millionCompoundRegex = Regex(
        """(?i)(?<!\p{L})(\d{1,3})\s*(?:triệu|trieu|tr|củ|cu|m)\s*(\d{1,3})(?!\p{L}|\d)(?!\s*(?:k|nghìn|nghin|ngàn|ngan|cành|canh|đ|d|vnd|ngày|ngay|tháng|thang|tuần|tuan|năm|nam)(?!\p{L}))"""
    )

    // 2) Million + "rưỡi": "1tr rưỡi", "2 củ rưỡi", "1 triệu rưỡi"
    private val millionHalfRegex = Regex(
        """(?i)(?<!\p{L})(\d{1,3})\s*(?:triệu|trieu|tr|củ|cu)\s*(?:rưỡi|ruoi)(?!\p{L})"""
    )

    // 3) Decimal or integer million: "1.5tr", "1,5 triệu", "12tr", "2 củ", "2m"
    private val millionSimpleRegex = Regex(
        """(?i)(?<!\p{L})(\d{1,3}(?:[.,]\d{1,3})?)\s*(?:triệu|trieu|tr|củ|cu|m)(?!\p{L})"""
    )

    // 4) Compact thousand shorthand: "45k5", "45k50"
    private val thousandCompoundRegex = Regex(
        """(?i)(?<!\p{L})(\d{1,5})\s*k\s*(\d{1,2})(?!\p{L}|\d)"""
    )

    // 5) Thousand + "rưỡi": "45k rưỡi", "30 nghìn rưỡi", "50 cành rưỡi"
    private val thousandHalfRegex = Regex(
        """(?i)(?<!\p{L})(\d{1,5})\s*(?:k|nghìn|nghin|ngàn|ngan|cành|canh)\s*(?:rưỡi|ruoi)(?!\p{L})"""
    )

    // 6) Standard thousand: "45k", "45.5k", "45,5 nghìn", "500 ngàn", "50 cành"
    private val thousandSimpleRegex = Regex(
        """(?i)(?<!\p{L})(\d{1,5}(?:[.,]\d{1,3})?)\s*(?:k|nghìn|nghin|ngàn|ngan|cành|canh)(?!\p{L})"""
    )

    // 7) Hundreds of thousands: "2 trăm rưỡi", "3 trăm 5", "2 trăm", "3 xị"
    private val hundredHalfRegex = Regex(
        """(?i)(?<!\p{L})(\d{1,2})\s*(?:trăm|tram)\s*(?:rưỡi|ruoi)(?!\p{L})"""
    )
    private val hundredCompoundRegex = Regex(
        """(?i)(?<!\p{L})(\d{1,2})\s*(?:trăm|tram)\s*(\d{1,2})(?!\p{L}|\d)"""
    )
    private val hundredSimpleRegex = Regex(
        """(?i)(?<!\p{L})(\d{1,2})\s*(?:trăm|tram|xị|xi)(?!\p{L})"""
    )

    // 8) Explicit VND currency / grouped thousands: "250.000đ", "250,000 vnd", "1.200.000", "45000đ"
    private val groupedVndRegex = Regex(
        """(?i)(?<!\d)(\d{1,3}(?:[.,]\d{3})+)\s*(?:vnđ|vnd|đồng|dong|đ|d)?(?!\p{L}|\d)"""
    )
    private val suffixedVndRegex = Regex(
        """(?i)(?<!\d)(\d{3,10})\s*(?:vnđ|vnd|đồng|dong|đ)(?!\p{L})"""
    )

    // 9) Plain integer >= 1000 not prefixed by year/date words (e.g. "ăn phở 50000")
    private val plainLargeIntRegex = Regex(
        """(?i)(?<!(?:năm|nam|tháng|thang|ngày|ngay|lúc|luc|số|so)\s)(?<!\d)(\d{4,10})(?!\d|\p{L})"""
    )

    // Time patterns
    private val yesterdayRegex = Regex("""(?i)(?<!\p{L})(?:hôm\s*qua|hom\s*qua|tối\s*qua|toi\s*qua|sáng\s*qua|sang\s*qua|chiều\s*qua|chieu\s*qua|trưa\s*qua|trua\s*qua|hqua)(?!\p{L})""")
    private val todayRegex = Regex("""(?i)(?<!\p{L})(?:hôm\s*nay|hom\s*nay|sáng\s*nay|sang\s*nay|trưa\s*nay|trua\s*nay|chiều\s*nay|chieu\s*nay|tối\s*nay|toi\s*nay|hnay)(?!\p{L})""")
    private val thisWeekRegex = Regex("""(?i)(?<!\p{L})(?:tuần\s*này|tuan\s*nay|7\s*ngày\s*(?:qua|gần\s*đây))(?!\p{L})""")
    private val lastMonthRegex = Regex("""(?i)(?<!\p{L})(?:tháng\s*trước|thang\s*truoc|tháng\s*rồi|thang\s*roi)(?!\p{L})""")
    private val thisMonthRegex = Regex("""(?i)(?<!\p{L})(?:tháng\s*này|thang\s*nay)(?!\p{L})""")
    private val explicitMonthRegex = Regex("""(?i)(?<!\p{L})(?:tháng|thang|t)\s*(1[0-2]|0?[1-9])(?!\d|\p{L})""")

    private val leadingTimeNoteRegex = Regex(
        """(?i)^(?:(?:sáng|sang|trưa|trua|chiều|chieu|tối|toi|đêm|dem|hôm|hom)\s*(?:nay|qua)?|hqua|hnay|vừa|vua|mới|moi|tôi|toi|mình|minh|em)\b[\s,:-]*"""
    )
    private val trailingCurrencyNoiseRegex = Regex("""(?i)\b(?:hết|het|mất|mat|tốn|ton|giá|gia|khoảng|khoang|tầm|tam|là|la|được|duoc|với|voi)\s*$""")

    fun parse(
        rawText: String,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): ParsedInputMetadata {
        val prepared = normalizeSpokenVietnameseNumbers(rawText.trim())
        val (amount, matchedRaw) = extractAmount(prepared)
        val timeWindow = extractTimeWindow(prepared, nowMs, timeZone)
        val cleanNote = buildCleanNote(prepared, matchedRaw)
        return ParsedInputMetadata(
            originalText = rawText,
            amount = amount,
            matchedAmountRaw = matchedRaw,
            timeWindow = timeWindow,
            cleanNote = cleanNote,
        )
    }

    /**
     * Normalizes raw Vietnamese text for TextCNN/vocab lookup,
     * replacing currency expressions with "<num>" so model generalizes across any amount.
     */
    fun normalizeForModel(rawText: String): String {
        var text = normalizeSpokenVietnameseNumbers(rawText.trim().lowercase(viLocale))
        val amountRegexes = listOf(
            millionCompoundRegex,
            millionHalfRegex,
            millionSimpleRegex,
            thousandCompoundRegex,
            thousandHalfRegex,
            thousandSimpleRegex,
            hundredHalfRegex,
            hundredCompoundRegex,
            hundredSimpleRegex,
            groupedVndRegex,
            suffixedVndRegex,
            plainLargeIntRegex,
        )
        for (rx in amountRegexes) {
            text = rx.replace(text, " <num> ")
        }
        text = text.replace(Regex("""[.,!?;:()\[\]"'/\\+\-_*]+"""), " ")
        text = text.replace(Regex("""\s+"""), " ").trim()
        return text
    }

    internal fun extractAmount(text: String): Pair<Long?, String?> {
        // 1. Compound millions: "1tr2" -> 1_200_000, "1tr25" -> 1_250_000
        millionCompoundRegex.find(text)?.let { m ->
            val whole = m.groupValues[1].toLongOrNull() ?: return@let
            val fracStr = m.groupValues[2]
            val fracVal = fracStr.toLongOrNull() ?: return@let
            val scale = 1_000_000L / 10.0.pow(fracStr.length).toLong().coerceAtLeast(1L)
            val total = whole * 1_000_000L + fracVal * scale
            if (total > 0L) return total to m.value
        }

        // 2. Million + half: "2 củ rưỡi" -> 2_500_000
        millionHalfRegex.find(text)?.let { m ->
            val whole = m.groupValues[1].toLongOrNull() ?: return@let
            val total = whole * 1_000_000L + 500_000L
            if (total > 0L) return total to m.value
        }

        // 3. Decimal/integer millions: "1.5tr" -> 1_500_000
        millionSimpleRegex.find(text)?.let { m ->
            val number = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@let
            val total = (number * 1_000_000.0).roundToLong()
            if (total > 0L) return total to m.value
        }

        // 4. Compound thousands: "45k5" -> 45_500
        thousandCompoundRegex.find(text)?.let { m ->
            val whole = m.groupValues[1].toLongOrNull() ?: return@let
            val fracStr = m.groupValues[2]
            val fracVal = fracStr.toLongOrNull() ?: return@let
            val scale = 1_000L / 10.0.pow(fracStr.length).toLong().coerceAtLeast(1L)
            val total = whole * 1_000L + fracVal * scale
            if (total > 0L) return total to m.value
        }

        // 5. Thousand + half: "30 nghìn rưỡi" -> 30_500
        thousandHalfRegex.find(text)?.let { m ->
            val whole = m.groupValues[1].toLongOrNull() ?: return@let
            val total = whole * 1_000L + 500L
            if (total > 0L) return total to m.value
        }

        // 6. Standard thousands: "45k", "45.5k", "50 nghìn"
        thousandSimpleRegex.find(text)?.let { m ->
            val number = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@let
            val total = (number * 1_000.0).roundToLong()
            if (total > 0L) return total to m.value
        }

        // 7. Hundreds of thousands: "2 trăm rưỡi" -> 250_000, "2 trăm 5" -> 250_000, "3 trăm" -> 300_000
        hundredHalfRegex.find(text)?.let { m ->
            val whole = m.groupValues[1].toLongOrNull() ?: return@let
            val total = whole * 100_000L + 50_000L
            if (total > 0L) return total to m.value
        }
        hundredCompoundRegex.find(text)?.let { m ->
            val whole = m.groupValues[1].toLongOrNull() ?: return@let
            val fracStr = m.groupValues[2]
            val fracVal = fracStr.toLongOrNull() ?: return@let
            val scale = 100_000L / 10.0.pow(fracStr.length).toLong().coerceAtLeast(1L)
            val total = whole * 100_000L + fracVal * scale
            if (total > 0L) return total to m.value
        }
        hundredSimpleRegex.find(text)?.let { m ->
            val whole = m.groupValues[1].toLongOrNull() ?: return@let
            val total = whole * 100_000L
            if (total > 0L) return total to m.value
        }

        // 8. Grouped VND ("250.000đ", "1,200,000") or suffixed VND ("45000đ")
        groupedVndRegex.find(text)?.let { m ->
            val digits = m.groupValues[1].replace(".", "").replace(",", "")
            val total = digits.toLongOrNull()
            if (total != null && total >= 100L) return total to m.value
        }
        suffixedVndRegex.find(text)?.let { m ->
            val total = m.groupValues[1].toLongOrNull()
            if (total != null && total >= 100L) return total to m.value
        }

        // 9. Plain large integer >= 1000 (avoid years 1900..2100)
        plainLargeIntRegex.find(text)?.let { m ->
            val total = m.groupValues[1].toLongOrNull()
            if (total != null && total >= 1_000L && total !in 1900L..2100L) {
                return total to m.value
            }
        }

        return null to null
    }

    internal fun extractTimeWindow(
        text: String,
        nowMs: Long,
        timeZone: TimeZone,
    ): ParsedTimeWindow {
        if (yesterdayRegex.containsMatchIn(text)) {
            val bounds = DateTimeUtils.boundsFor(TimeRange.YESTERDAY, nowMs, timeZone)
            val cal = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_MONTH, -1)
            }
            return ParsedTimeWindow(
                range = TimeRange.YESTERDAY,
                label = "Hôm qua",
                bounds = bounds,
                suggestedTimestampMs = cal.timeInMillis,
                hasExplicitTime = true,
            )
        }
        if (todayRegex.containsMatchIn(text)) {
            val bounds = DateTimeUtils.boundsFor(TimeRange.TODAY, nowMs, timeZone)
            return ParsedTimeWindow(
                range = TimeRange.TODAY,
                label = "Hôm nay",
                bounds = bounds,
                suggestedTimestampMs = nowMs,
                hasExplicitTime = true,
            )
        }
        if (thisWeekRegex.containsMatchIn(text)) {
            val bounds = DateTimeUtils.boundsFor(TimeRange.THIS_WEEK, nowMs, timeZone)
            return ParsedTimeWindow(
                range = TimeRange.THIS_WEEK,
                label = "Tuần này",
                bounds = bounds,
                suggestedTimestampMs = nowMs,
                hasExplicitTime = true,
            )
        }
        if (lastMonthRegex.containsMatchIn(text)) {
            val lastYm = DateTimeUtils.currentYearMonth(nowMs, timeZone).plusMonths(-1)
            val bounds = DateTimeUtils.monthBounds(lastYm, timeZone)
            return ParsedTimeWindow(
                range = TimeRange.THIS_MONTH,
                label = "Tháng trước (${lastYm.shortLabel()})",
                bounds = bounds,
                suggestedTimestampMs = bounds.endMs - 3_600_000L,
                hasExplicitTime = true,
                explicitYearMonth = lastYm,
            )
        }
        explicitMonthRegex.find(text)?.let { m ->
            val month = m.groupValues[1].toIntOrNull()
            if (month != null && month in 1..12) {
                val nowYm = DateTimeUtils.currentYearMonth(nowMs, timeZone)
                val year = if (month > nowYm.month) nowYm.year - 1 else nowYm.year
                val targetYm = YearMonthKey(year, month)
                val bounds = DateTimeUtils.monthBounds(targetYm, timeZone)
                val ts = if (targetYm == nowYm) nowMs else bounds.startMs + 43_200_000L
                return ParsedTimeWindow(
                    range = TimeRange.THIS_MONTH,
                    label = "Tháng $month/$year",
                    bounds = bounds,
                    suggestedTimestampMs = ts,
                    hasExplicitTime = true,
                    explicitYearMonth = targetYm,
                )
            }
        }
        if (thisMonthRegex.containsMatchIn(text)) {
            val nowYm = DateTimeUtils.currentYearMonth(nowMs, timeZone)
            return ParsedTimeWindow(
                range = TimeRange.THIS_MONTH,
                label = "Tháng này (${nowYm.shortLabel()})",
                bounds = DateTimeUtils.monthBounds(nowYm, timeZone),
                suggestedTimestampMs = nowMs,
                hasExplicitTime = true,
                explicitYearMonth = nowYm,
            )
        }

        // Default when user did not mention time explicitly:
        // suggestedTimestampMs = nowMs (for logging), bounds = THIS_MONTH (for queries).
        val nowYm = DateTimeUtils.currentYearMonth(nowMs, timeZone)
        return ParsedTimeWindow(
            range = TimeRange.THIS_MONTH,
            label = "Tháng này (${nowYm.shortLabel()})",
            bounds = DateTimeUtils.monthBounds(nowYm, timeZone),
            suggestedTimestampMs = nowMs,
            hasExplicitTime = false,
            explicitYearMonth = nowYm,
        )
    }

    /**
     * Converts common spoken Vietnamese numbers from Android Speech-to-Text
     * into numeric forms (e.g. "năm mươi nghìn" -> "50 nghìn", "một triệu rưỡi" -> "1 triệu rưỡi").
     */
    internal fun normalizeSpokenVietnameseNumbers(input: String): String {
        var result = input
        val tensReplacements = listOf(
            Regex("""(?i)\bchín\s+mươi\s+(?:lăm|năm)\b""") to "95",
            Regex("""(?i)\btám\s+mươi\s+(?:lăm|năm)\b""") to "85",
            Regex("""(?i)\bbảy\s+mươi\s+(?:lăm|năm)\b""") to "75",
            Regex("""(?i)\bsáu\s+mươi\s+(?:lăm|năm)\b""") to "65",
            Regex("""(?i)\bnăm\s+mươi\s+(?:lăm|năm)\b""") to "55",
            Regex("""(?i)\bbốn\s+mươi\s+(?:lăm|năm)\b""") to "45",
            Regex("""(?i)\bba\s+mươi\s+(?:lăm|năm)\b""") to "35",
            Regex("""(?i)\bhai\s+mươi\s+(?:lăm|năm)\b""") to "25",
            Regex("""(?i)\bmười\s+(?:lăm|năm)\b""") to "15",
            Regex("""(?i)\bchín\s+mươi\b""") to "90",
            Regex("""(?i)\btám\s+mươi\b""") to "80",
            Regex("""(?i)\bbảy\s+mươi\b""") to "70",
            Regex("""(?i)\bsáu\s+mươi\b""") to "60",
            Regex("""(?i)\bnăm\s+mươi\b""") to "50",
            Regex("""(?i)\bbốn\s+mươi\b""") to "40",
            Regex("""(?i)\bba\s+mươi\b""") to "30",
            Regex("""(?i)\bhai\s+mươi\b""") to "20",
            Regex("""(?i)\bmười\b""") to "10",
        )
        for ((rx, digit) in tensReplacements) {
            result = rx.replace(result, digit)
        }
        val singleBeforeUnit = listOf(
            "một" to "1",
            "hai" to "2",
            "ba" to "3",
            "bốn" to "4",
            "năm" to "5",
            "sáu" to "6",
            "bảy" to "7",
            "tám" to "8",
            "chín" to "9",
        )
        for ((word, digit) in singleBeforeUnit) {
            result = Regex("""(?i)\b$word(?=\s+(?:triệu|tr|củ|trăm|nghìn|ngàn|k)\b)""")
                .replace(result, digit)
        }
        return result
    }

    private fun buildCleanNote(text: String, matchedAmountRaw: String?): String {
        var note = text
        if (!matchedAmountRaw.isNullOrBlank()) {
            val idx = note.indexOf(matchedAmountRaw)
            if (idx >= 0) {
                note = note.removeRange(idx, idx + matchedAmountRaw.length)
            }
        }
        note = note.replace(Regex("""\s+"""), " ").trim()
        repeat(3) {
            note = leadingTimeNoteRegex.replace(note, "").trim()
        }
        note = trailingCurrencyNoiseRegex.replace(note, "").trim()
        note = note.trim(' ', '-', ':', ',', '.', ';', '!', '?')
        if (note.isBlank()) {
            note = text.trim()
        }
        return note.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(viLocale) else ch.toString()
        }
    }
}
