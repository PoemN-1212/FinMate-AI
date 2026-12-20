package com.example.pjmobile.domain.analytics

import com.example.pjmobile.domain.model.AiPersona
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.SavingGoal
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionMood
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.max

// ==================== 1. TIME-OF-DAY HEATMAP (7 days x 4 slots) ====================

data class SpendingHeatmapReport(
    val dayLabels: List<String>, // T2..CN
    val slotLabels: List<String>, // Sáng, Trưa, Chiều, Tối/Đêm
    val matrix: List<List<Long>>, // 7 rows x 4 cols
    val maxCellAmount: Long,
    val peakDayLabel: String?,
    val peakSlotLabel: String?,
    val peakAmount: Long,
    val insightText: String,
)

// ==================== 2. LATTE FACTOR / MONEY LEAKS RADAR ====================

data class MoneyLeakItem(
    val title: String,
    val emoji: String,
    val txCount: Int,
    val monthlyTotal: Long,
    val annualProjection: Long,
    val cut30PercentMonthly: Long,
)

data class MoneyLeaksReport(
    val items: List<MoneyLeakItem>,
    val totalMonthlyLeaks: Long,
    val totalAnnualProjection: Long,
    val headlineInsight: String,
)

// ==================== 3. MOOD / EMOTIONAL SPENDING ====================

data class MoodStatRow(
    val mood: TransactionMood,
    val txCount: Int,
    val totalAmount: Long,
    val avgPerTx: Long,
    val sharePercent: Int,
)

data class MoodSpendingReport(
    val rows: List<MoodStatRow>,
    val taggedCount: Int,
    val totalExpenseCount: Int,
    val insightText: String,
)

// ==================== 4. NO-SPEND DAY CHALLENGE (28-day GitHub-style grid) ====================

enum class NoSpendDayLevel {
    NO_SPEND,     // 0đ discretionary spending (Deep Green)
    LIGHT_SPEND,  // <= 100k discretionary (Light Green)
    HEAVY_SPEND,  // > 100k discretionary (Warm Amber/Rose)
    FUTURE,       // Day not reached yet
}

data class NoSpendDayCell(
    val dayKey: String,
    val dayOfMonth: Int,
    val discretionaryExpense: Long,
    val level: NoSpendDayLevel,
)

data class NoSpendChallengeReport(
    val cells: List<NoSpendDayCell>, // 28 days ending today
    val noSpendDaysCount: Int,
    val currentNoSpendStreak: Int,
    val estimatedMonthlySaved: Long,
    val motivationText: String,
)

// ==================== 5. AI GOAL COACH (Personalized Action Plan) ====================

enum class GoalPaceStatus(val badgeLabel: String) {
    COMPLETED("Hoàn thành"),
    AHEAD("Vượt tiến độ"),
    ON_TRACK("Đúng lộ trình"),
    BEHIND("Cần tăng tốc"),
    NO_DATA("Chưa đủ dữ liệu"),
}

data class GoalActionTip(
    val title: String,
    val monthlySavingGain: Long,
    val daysShortened: Int,
    val detail: String,
)

data class GoalCoachPlan(
    val goal: SavingGoal,
    val remainingAmount: Long,
    val targetDays: Int,
    val hasExplicitDeadline: Boolean,
    val requiredPerDay: Long,
    val requiredPerWeek: Long,
    val requiredPerMonth: Long,
    val currentMonthlyCapacity: Long,
    val projectedDaysAtCurrentPace: Int?,
    val status: GoalPaceStatus,
    val coachMessage: String,
    val actionTips: List<GoalActionTip>,
    val chatDeepDivePrompt: String,
)

/**
 * 100% Offline On-Device Behavioral Analytics & AI Goal Coach Engine.
 */
object BehavioralCoachEngine {

    private val dayLabels = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
    private val slotLabels = listOf("Sáng", "Trưa", "Chiều", "Tối")

    private val discretionaryCategories = setOf(
        Category.AN_UONG,
        Category.MUA_SAM,
        Category.GIAI_TRI,
        Category.KHAC,
    )

    fun buildTimeHeatmap(
        monthTransactions: List<Transaction>,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): SpendingHeatmapReport {
        val grid = Array(7) { LongArray(4) }
        val cal = Calendar.getInstance(timeZone)
        val expenses = monthTransactions.filter { it.type == TransactionType.EXPENSE }

        for (tx in expenses) {
            cal.timeInMillis = tx.timestamp
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            val row = if (dow == Calendar.SUNDAY) 6 else (dow - Calendar.MONDAY).coerceIn(0, 6)
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val col = when (hour) {
                in 5..10 -> 0   // Sáng (5h - 10h59)
                in 11..13 -> 1  // Trưa (11h - 13h59)
                in 14..17 -> 2  // Chiều (14h - 17h59)
                else -> 3       // Tối / Đêm (18h - 4h59)
            }
            grid[row][col] += tx.amount
        }

        var maxVal = 0L
        var peakRow = -1
        var peakCol = -1
        var nonZeroSum = 0L
        var nonZeroCount = 0
        for (r in 0..6) {
            for (c in 0..3) {
                val v = grid[r][c]
                if (v > 0L) {
                    nonZeroSum += v
                    nonZeroCount++
                }
                if (v > maxVal) {
                    maxVal = v
                    peakRow = r
                    peakCol = c
                }
            }
        }

        val insight = if (maxVal == 0L) {
            "Chưa có dữ liệu chi tiêu tháng này để dựng bản đồ khung giờ."
        } else {
            val avg = (nonZeroSum.toDouble() / nonZeroCount.coerceAtLeast(1)).coerceAtLeast(1.0)
            val ratio = maxVal / avg
            val peakDay = dayLabels[peakRow]
            val peakSlot = slotLabels[peakCol]
            val extra = if (peakCol == 3 && peakRow >= 4) " (khung giờ cuối tuần dễ vung tay!)" else ""
            "Khung giờ rò rỉ mạnh nhất: $peakSlot $peakDay (${CurrencyFormatter.formatCompact(maxVal)}, gấp ${"%.1f".format(Locale.US, ratio)}× mức TB)$extra."
        }

        return SpendingHeatmapReport(
            dayLabels = dayLabels,
            slotLabels = slotLabels,
            matrix = grid.map { it.toList() },
            maxCellAmount = maxVal,
            peakDayLabel = if (peakRow >= 0) dayLabels[peakRow] else null,
            peakSlotLabel = if (peakCol >= 0) slotLabels[peakCol] else null,
            peakAmount = maxVal,
            insightText = insight,
        )
    }

    fun detectMoneyLeaks(monthTransactions: List<Transaction>): MoneyLeaksReport {
        val expenses = monthTransactions.filter { it.type == TransactionType.EXPENSE }
        if (expenses.isEmpty()) {
            return MoneyLeaksReport(
                items = emptyList(),
                totalMonthlyLeaks = 0L,
                totalAnnualProjection = 0L,
                headlineInsight = "Chưa phát hiện khoản rò rỉ nhỏ lặp lại trong tháng này.",
            )
        }

        data class LeakBucket(val title: String, val emoji: String, val keywords: List<String>, val maxAmount: Long)

        val buckets = listOf(
            LeakBucket(
                title = "Cà phê & Trà sữa",
                emoji = "🧋",
                keywords = listOf("ca phe", "cafe", "coffee", "cf", "tra sua", "phuc long", "highland", "starbucks", "katinat", "mixue", "matcha", "tocotoco", "tra chanh", "sinh to"),
                maxAmount = 180_000L,
            ),
            LeakBucket(
                title = "Mua sắm nhỏ / Săn sale",
                emoji = "🛍️",
                keywords = listOf("shopee", "lazada", "tiktok", "tiki", "miniso", "op lung", "my pham", "ao", "phu kien"),
                maxAmount = 500_000L,
            ),
            LeakBucket(
                title = "Gọi xe công nghệ",
                emoji = "🛵",
                keywords = listOf("grab", "grabbike", "grabcar", "bebike", "xanh sm", "taxi", "xe om"),
                maxAmount = 200_000L,
            ),
            LeakBucket(
                title = "Ăn vặt & Tiện lợi",
                emoji = "🍿",
                keywords = listOf("an vat", "banh trang", "che ", "gs25", "circle k", "grabfood", "shopeefood", "ga ran", "pizza", "tra dao", "kem "),
                maxAmount = 220_000L,
            ),
        )

        val found = mutableListOf<MoneyLeakItem>()
        for (b in buckets) {
            val matched = expenses.filter { tx ->
                if (tx.amount > b.maxAmount) return@filter false
                val ascii = " ${stripAccents(tx.note)} "
                b.keywords.any { kw -> ascii.contains(kw) }
            }
            if (matched.isNotEmpty()) {
                val sum = matched.sumOf { it.amount }
                found.add(
                    MoneyLeakItem(
                        title = b.title,
                        emoji = b.emoji,
                        txCount = matched.size,
                        monthlyTotal = sum,
                        annualProjection = sum * 12L,
                        cut30PercentMonthly = (sum * 30L) / 100L,
                    ),
                )
            }
        }

        val sorted = found.sortedByDescending { it.monthlyTotal }
        val totalMonthly = sorted.sumOf { it.monthlyTotal }
        val totalAnnual = totalMonthly * 12L
        val headline = if (sorted.isEmpty()) {
            "Tuyệt vời! Tháng này bạn chưa có hiệu ứng \"Latte Factor\" (rò rỉ vặt) đáng kể."
        } else {
            val top = sorted.first()
            "Hiệu ứng Latte Factor: ${top.txCount} lần \"${top.title}\" = ${CurrencyFormatter.formatCompact(top.monthlyTotal)}/tháng (~${CurrencyFormatter.formatCompact(top.annualProjection)}/năm)!"
        }

        return MoneyLeaksReport(
            items = sorted,
            totalMonthlyLeaks = totalMonthly,
            totalAnnualProjection = totalAnnual,
            headlineInsight = headline,
        )
    }

    fun analyzeMoodSpending(monthTransactions: List<Transaction>): MoodSpendingReport {
        val expenses = monthTransactions.filter { it.type == TransactionType.EXPENSE }
        val tagged = expenses.filter { it.mood != null }
        if (tagged.isEmpty()) {
            return MoodSpendingReport(
                rows = emptyList(),
                taggedCount = 0,
                totalExpenseCount = expenses.size,
                insightText = "Gắn 1 chạm thẻ Cảm xúc (😊 Vui / 😤 Stress / 🥂 Xã giao / 🎯 Thiết yếu) khi ghi giao dịch để AI phát hiện thói quen chi tiêu theo tâm trạng!",
            )
        }

        val taggedTotal = tagged.sumOf { it.amount }.coerceAtLeast(1L)
        val rows = tagged.groupBy { it.mood!! }
            .map { (mood, list) ->
                val sum = list.sumOf { it.amount }
                MoodStatRow(
                    mood = mood,
                    txCount = list.size,
                    totalAmount = sum,
                    avgPerTx = sum / list.size,
                    sharePercent = ((sum * 100L) / taggedTotal).toInt(),
                )
            }
            .sortedByDescending { it.totalAmount }

        val essentialAvg = rows.firstOrNull { it.mood == TransactionMood.ESSENTIAL }?.avgPerTx ?: 0L
        val stressRow = rows.firstOrNull { it.mood == TransactionMood.STRESS }
        val socialRow = rows.firstOrNull { it.mood == TransactionMood.SOCIAL }

        val insight = when {
            stressRow != null && essentialAvg > 0L && stressRow.avgPerTx > essentialAvg -> {
                val pct = (((stressRow.avgPerTx - essentialAvg) * 100L) / essentialAvg).toInt()
                "Cảnh báo tâm lý: Khi Stress 😤 bạn chi trung bình cao hơn +$pct% (${CurrencyFormatter.formatCompact(stressRow.avgPerTx)}/lần) so với chi Thiết yếu."
            }
            socialRow != null && socialRow.sharePercent >= 35 -> {
                "Chi Xã giao 🥂 đang chiếm ${socialRow.sharePercent}% tổng khoản có gắn cảm xúc (${CurrencyFormatter.formatCompact(socialRow.totalAmount)})."
            }
            else -> {
                val top = rows.first()
                "Nhóm tâm trạng chiếm tỷ trọng cao nhất là ${top.mood.emoji} ${top.mood.displayName} (${top.sharePercent}% · ${CurrencyFormatter.formatCompact(top.totalAmount)})."
            }
        }

        return MoodSpendingReport(
            rows = rows,
            taggedCount = tagged.size,
            totalExpenseCount = expenses.size,
            insightText = insight,
        )
    }

    fun buildNoSpendChallenge(
        allTransactions: List<Transaction>,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): NoSpendChallengeReport {
        val discretionaryByDay = mutableMapOf<String, Long>()
        for (tx in allTransactions) {
            if (tx.type == TransactionType.EXPENSE && tx.category in discretionaryCategories) {
                val key = DateTimeUtils.dayKey(tx.timestamp, timeZone)
                discretionaryByDay[key] = (discretionaryByDay[key] ?: 0L) + tx.amount
            }
        }

        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, -27)
        }

        val cells = mutableListOf<NoSpendDayCell>()
        for (i in 0 until 28) {
            val key = DateTimeUtils.dayKey(cal.timeInMillis, timeZone)
            val dom = cal.get(Calendar.DAY_OF_MONTH)
            val spent = discretionaryByDay[key] ?: 0L
            val level = when {
                spent == 0L -> NoSpendDayLevel.NO_SPEND
                spent <= 100_000L -> NoSpendDayLevel.LIGHT_SPEND
                else -> NoSpendDayLevel.HEAVY_SPEND
            }
            cells.add(NoSpendDayCell(key, dom, spent, level))
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }

        val noSpendCount = cells.count { it.level == NoSpendDayLevel.NO_SPEND }
        var currentStreak = 0
        for (cell in cells.asReversed()) {
            if (cell.level == NoSpendDayLevel.NO_SPEND) currentStreak++ else break
        }

        val spendingDays = cells.filter { it.discretionaryExpense > 0L }
        val avgDiscretionaryPerActiveDay = if (spendingDays.isNotEmpty()) {
            spendingDays.sumOf { it.discretionaryExpense } / spendingDays.size
        } else {
            80_000L
        }
        val estimatedSaved = noSpendCount * (avgDiscretionaryPerActiveDay / 2L).coerceAtLeast(30_000L)

        val motivation = when {
            currentStreak >= 3 -> "🔥 Đang giữ chuỗi $currentStreak Ngày 0 Đồng liên tiếp! Bạn đã giữ lại ước tính ~${CurrencyFormatter.formatCompact(estimatedSaved)}."
            noSpendCount >= 10 -> "🌿 Xuất sắc! $noSpendCount/28 ngày không chi tiêu ngoài thiết yếu — rất gần mục tiêu tiết kiệm!"
            else -> "Thử thách tuần này: đặt mục tiêu 2 Ngày 0 Đồng (chỉ chi thiết yếu) để nạp ngay ~${CurrencyFormatter.formatCompact(avgDiscretionaryPerActiveDay)} vào Mục tiêu!"
        }

        return NoSpendChallengeReport(
            cells = cells,
            noSpendDaysCount = noSpendCount,
            currentNoSpendStreak = currentStreak,
            estimatedMonthlySaved = estimatedSaved,
            motivationText = motivation,
        )
    }

    fun buildGoalCoachPlan(
        goal: SavingGoal,
        allTransactions: List<Transaction>,
        monthTransactions: List<Transaction>,
        persona: AiPersona = AiPersona.EXPERT,
        nowMs: Long = System.currentTimeMillis(),
    ): GoalCoachPlan {
        val remaining = goal.remainingAmount
        val hasDeadline = goal.deadlineTimestamp != null && goal.deadlineTimestamp > nowMs
        val targetDays = if (hasDeadline) {
            max(1, ceil((goal.deadlineTimestamp!! - nowMs).toDouble() / 86_400_000.0).toInt())
        } else {
            90 // Smart default 90-day sprint when user didn't pick a deadline
        }

        if (goal.completed || remaining <= 0L) {
            return GoalCoachPlan(
                goal = goal,
                remainingAmount = 0L,
                targetDays = 0,
                hasExplicitDeadline = hasDeadline,
                requiredPerDay = 0L,
                requiredPerWeek = 0L,
                requiredPerMonth = 0L,
                currentMonthlyCapacity = 0L,
                projectedDaysAtCurrentPace = 0,
                status = GoalPaceStatus.COMPLETED,
                coachMessage = "🎉 Chúc mừng! Bạn đã hoàn thành 100% mục tiêu \"${goal.name}\"! Hãy tạo mục tiêu mới để tiếp tục tích lũy nhé.",
                actionTips = emptyList(),
                chatDeepDivePrompt = "Mình vừa hoàn thành mục tiêu ${goal.name}, tư vấn giúp mình lập mục tiêu tiết kiệm tiếp theo nhé!",
            )
        }

        val reqPerDay = ceil(remaining.toDouble() / targetDays.toDouble()).toLong()
        val reqPerWeek = reqPerDay * 7L
        val reqPerMonth = reqPerDay * 30L

        // Estimate user's real monthly net savings capacity from recent up-to-3 months in Room DB
        val monthsMap = allTransactions.groupBy { DateTimeUtils.yearMonthOf(it.timestamp) }
        val recentMonthlyNets = monthsMap.entries
            .sortedByDescending { it.key.year * 12 + it.key.month }
            .take(3)
            .map { (_, txs) ->
                val inc = txs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
                val exp = txs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                (inc - exp).coerceAtLeast(0L)
            }
        val monthlyCapacity = if (recentMonthlyNets.isNotEmpty()) {
            recentMonthlyNets.sum() / recentMonthlyNets.size
        } else {
            0L
        }

        // Assume user allocates ~50% of their free monthly net savings to this specific goal
        val effectiveGoalMonthlyPace = (monthlyCapacity / 2L).coerceAtLeast(0L)
        val projectedDays = if (effectiveGoalMonthlyPace > 0L) {
            ceil((remaining.toDouble() / effectiveGoalMonthlyPace.toDouble()) * 30.0).toInt()
        } else {
            null
        }

        val status = when {
            allTransactions.isEmpty() -> GoalPaceStatus.NO_DATA
            projectedDays == null -> GoalPaceStatus.BEHIND
            projectedDays <= (targetDays * 0.85).toInt() -> GoalPaceStatus.AHEAD
            projectedDays <= (targetDays * 1.08).toInt() -> GoalPaceStatus.ON_TRACK
            else -> GoalPaceStatus.BEHIND
        }

        // Build concrete, data-driven cutback tips from user's real month transactions!
        val tips = mutableListOf<GoalActionTip>()
        val monthExpenses = monthTransactions.filter { it.type == TransactionType.EXPENSE }
        val leaks = detectMoneyLeaks(monthTransactions)
        leaks.items.firstOrNull()?.let { topLeak ->
            val gain = topLeak.cut30PercentMonthly.coerceAtLeast(50_000L)
            val savedDays = estimateDaysShortened(remaining, effectiveGoalMonthlyPace, gain, targetDays)
            tips.add(
                GoalActionTip(
                    title = "Giảm 30% nhóm \"${topLeak.title}\" ${topLeak.emoji}",
                    monthlySavingGain = gain,
                    daysShortened = savedDays,
                    detail = "Giữ lại thêm ${CurrencyFormatter.formatVnd(gain)}/tháng → về đích sớm hơn ~$savedDays ngày.",
                ),
            )
        }

        val topDiscretionary = monthExpenses
            .filter { it.category in discretionaryCategories }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
            .firstOrNull()
        if (topDiscretionary != null && topDiscretionary.value >= 200_000L) {
            val gain = (topDiscretionary.value * 20L) / 100L
            val savedDays = estimateDaysShortened(remaining, effectiveGoalMonthlyPace, gain, targetDays)
            tips.add(
                GoalActionTip(
                    title = "Cắt 20% mục ${topDiscretionary.key.displayName}",
                    monthlySavingGain = gain,
                    daysShortened = savedDays,
                    detail = "Đặt trần ngân sách thấp hơn ${CurrencyFormatter.formatVnd(gain)}/tháng để dồn thẳng vào \"${goal.name}\".",
                ),
            )
        }

        // Always offer the No-Spend 2 days/week habit tip
        val weeklyNoSpendGain = max(200_000L, reqPerWeek / 2L).coerceAtMost(800_000L)
        val noSpendDaysSaved = estimateDaysShortened(remaining, effectiveGoalMonthlyPace, weeklyNoSpendGain, targetDays)
        tips.add(
            GoalActionTip(
                title = "Thử thách 2 Ngày 0 Đồng mỗi tuần 🌿",
                monthlySavingGain = weeklyNoSpendGain,
                daysShortened = noSpendDaysSaved,
                detail = "Nạp ngay ${CurrencyFormatter.formatCompact(weeklyNoSpendGain / 4L)} mỗi tuần không tiêu vặt → rút ngắn ~$noSpendDaysSaved ngày.",
            ),
        )

        val deadlineStr = if (hasDeadline) "trong $targetDays ngày tới" else "trong kế hoạch 90 ngày"
        val coachMsg = when (persona) {
            AiPersona.BESTIE -> when (status) {
                GoalPaceStatus.AHEAD, GoalPaceStatus.ON_TRACK ->
                    "Quá xịn luôn! Để đạt \"${goal.name}\" $deadlineStr, chỉ cần trích nhẹ ${CurrencyFormatter.formatCompact(reqPerDay)}/ngày là dư sức về đích!"
                else ->
                    "Cố lên nha! \"${goal.name}\" cần khoảng ${CurrencyFormatter.formatCompact(reqPerDay)}/ngày ($deadlineStr). Áp dụng 1–2 mẹo cắt chi bên dưới là về đích mượt luôn!"
            }
            AiPersona.STRICT_COACH -> when (status) {
                GoalPaceStatus.AHEAD, GoalPaceStatus.ON_TRACK ->
                    "Tiến độ ổn. Khóa kỷ luật nạp đúng ${CurrencyFormatter.formatCompact(reqPerWeek)}/tuần cho \"${goal.name}\" — cấm rút ngang!"
                else ->
                    "Tốc độ hiện tại CHƯA ĐỦ để chạm \"${goal.name}\" đúng hạn! Cần tối thiểu ${CurrencyFormatter.formatCompact(reqPerDay)}/ngày — thực hiện ngay kế hoạch cắt giảm bên dưới!"
            }
            AiPersona.EXPERT -> when (status) {
                GoalPaceStatus.AHEAD ->
                    "Tiến độ rất tích cực: với tốc độ tích lũy hiện tại, bạn có thể hoàn thành \"${goal.name}\" sớm hơn kế hoạch (cần ${CurrencyFormatter.formatCompact(reqPerDay)}/ngày)."
                GoalPaceStatus.ON_TRACK ->
                    "Đúng lộ trình: duy trì trích ${CurrencyFormatter.formatCompact(reqPerDay)}/ngày (~${CurrencyFormatter.formatCompact(reqPerMonth)}/tháng) để đạt \"${goal.name}\" $deadlineStr."
                else ->
                    "Cần tăng tốc: để hoàn thành \"${goal.name}\" $deadlineStr, bạn cần tích lũy ${CurrencyFormatter.formatCompact(reqPerDay)}/ngày (~${CurrencyFormatter.formatCompact(reqPerMonth)}/tháng)."
            }
        }

        val chatPrompt = "Lập kế hoạch tiết kiệm chi tiết để đạt mục tiêu \"${goal.name}\" còn thiếu ${CurrencyFormatter.formatCompact(remaining)} trong $targetDays ngày tới giúp tôi"

        return GoalCoachPlan(
            goal = goal,
            remainingAmount = remaining,
            targetDays = targetDays,
            hasExplicitDeadline = hasDeadline,
            requiredPerDay = reqPerDay,
            requiredPerWeek = reqPerWeek,
            requiredPerMonth = reqPerMonth,
            currentMonthlyCapacity = monthlyCapacity,
            projectedDaysAtCurrentPace = projectedDays,
            status = status,
            coachMessage = coachMsg,
            actionTips = tips.take(3),
            chatDeepDivePrompt = chatPrompt,
        )
    }

    private fun estimateDaysShortened(
        remaining: Long,
        baseMonthlyPace: Long,
        extraMonthlyGain: Long,
        fallbackHorizonDays: Int,
    ): Int {
        if (remaining <= 0L || extraMonthlyGain <= 0L) return 0
        val effectiveBase = baseMonthlyPace.coerceAtLeast(remaining / max(1, fallbackHorizonDays / 30).coerceAtLeast(1))
        val oldDays = (remaining.toDouble() / effectiveBase.coerceAtLeast(100_000L)) * 30.0
        val newDays = (remaining.toDouble() / (effectiveBase.coerceAtLeast(100_000L) + extraMonthlyGain)) * 30.0
        return (oldDays - newDays).toInt().coerceIn(3, 180)
    }

    private fun stripAccents(input: String): String {
        val lowered = input.lowercase(Locale.forLanguageTag("vi-VN")).replace('đ', 'd')
        val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
