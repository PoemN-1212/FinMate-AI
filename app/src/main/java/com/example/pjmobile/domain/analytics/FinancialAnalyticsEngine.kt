package com.example.pjmobile.domain.analytics

import com.example.pjmobile.domain.model.BudgetProgress
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.YearMonthKey
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class FinancialHealthReport(
    val score: Int, // 0..100
    val grade: String,
    val summary: String,
    val avgDailyExpense: Long,
    val projectedMonthExpense: Long,
    val safeToSpendPerDay: Long,
    val projectedDepletionDay: Int?,
)

enum class AnomalyKind(val label: String) {
    SPIKE("Chi tiêu đột biến"),
    DUPLICATE("Nghi trùng lặp"),
}

data class AnomalyAlert(
    val transaction: Transaction,
    val kind: AnomalyKind,
    val message: String,
)

data class StreakReport(
    val currentStreak: Int,
    val bestStreak: Int,
    val recordedToday: Boolean,
    val unlockedBadges: List<String>,
)

object FinancialAnalyticsEngine {

    fun computeHealthAndBurnRate(
        yearMonth: YearMonthKey,
        monthIncome: Long,
        monthExpense: Long,
        budgets: List<BudgetProgress>,
        streakDays: Int,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): FinancialHealthReport {
        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, yearMonth.year)
            set(Calendar.MONTH, yearMonth.month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val totalDaysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val nowYm = DateTimeUtils.currentYearMonth(nowMs, timeZone)
        val today = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }.get(Calendar.DAY_OF_MONTH)
        val elapsedDays = when {
            yearMonth == nowYm -> today.coerceAtLeast(1)
            (yearMonth.year * 12 + yearMonth.month) < (nowYm.year * 12 + nowYm.month) -> totalDaysInMonth
            else -> 1
        }
        val remainingDays = DateTimeUtils.daysRemainingInclusive(yearMonth, nowMs, timeZone)

        val avgDaily = if (monthExpense > 0L) monthExpense / elapsedDays else 0L
        val projectedExpense = avgDaily * totalDaysInMonth

        val totalBudgetLimit = budgets.sumOf { it.budget.limitAmount }
        val spendingCap = when {
            totalBudgetLimit > 0L -> totalBudgetLimit
            monthIncome > 0L -> (monthIncome * 0.8).toLong()
            else -> 0L
        }
        val remainingCap = (spendingCap - monthExpense).coerceAtLeast(0L)
        val safePerDay = if (remainingDays > 0 && remainingCap > 0L) remainingCap / remainingDays else 0L

        val depletionDay = if (
            yearMonth == nowYm &&
            spendingCap > 0L &&
            avgDaily > 0L &&
            projectedExpense > spendingCap
        ) {
            val daysUntilEmpty = ((spendingCap - monthExpense).coerceAtLeast(0L) / avgDaily).toInt()
            (today + daysUntilEmpty).coerceIn(today, totalDaysInMonth)
        } else {
            null
        }

        // Pillar 1: Savings rate (35 pts)
        val savingsPts = when {
            monthIncome <= 0L && monthExpense == 0L -> 22
            monthIncome <= 0L -> 5
            else -> {
                val rate = (monthIncome - monthExpense).toDouble() / monthIncome.toDouble()
                when {
                    rate >= 0.30 -> 35
                    rate >= 0.20 -> 30
                    rate >= 0.10 -> 23
                    rate >= 0.0 -> 15
                    else -> 5
                }
            }
        }

        // Pillar 2: Budget discipline (35 pts)
        val budgetPts = if (budgets.isEmpty()) {
            22
        } else {
            val overCount = budgets.count { it.isOverBudget }
            val warnCount = budgets.count { it.isWarning }
            (35 - overCount * 12 - warnCount * 5).coerceIn(5, 35)
        }

        // Pillar 3: Burn-rate control (15 pts)
        val burnPts = when {
            spendingCap <= 0L -> 10
            projectedExpense <= spendingCap -> 15
            projectedExpense <= (spendingCap * 1.15).toLong() -> 9
            else -> 4
        }

        // Pillar 4: Recording consistency / streak (15 pts)
        val streakPts = when {
            streakDays >= 14 -> 15
            streakDays >= 7 -> 12
            streakDays >= 3 -> 9
            streakDays >= 1 -> 6
            else -> 2
        }

        val score = (savingsPts + budgetPts + burnPts + streakPts).coerceIn(0, 100)
        val grade = when {
            score >= 85 -> "Xuất sắc"
            score >= 70 -> "Tốt"
            score >= 50 -> "Ổn định"
            else -> "Cần siết chi"
        }

        val summary = when {
            monthExpense == 0L && monthIncome == 0L -> "Ghi thêm giao dịch để FinMate AI tính điểm sức khỏe & dự báo."
            depletionDay != null -> "Tốc độ tiêu hiện tại dự kiến chạm trần vào ngày $depletionDay/${yearMonth.month}. Nên giữ ≤ ${CurrencyFormatter.formatCompact(safePerDay)}/ngày."
            safePerDay > 0L -> "Nhịp chi tiêu cân bằng · An toàn để tiêu ~${CurrencyFormatter.formatCompact(safePerDay)}/ngày."
            else -> "Chi tiêu trung bình ${CurrencyFormatter.formatCompact(avgDaily)}/ngày trong tháng ${yearMonth.month}."
        }

        return FinancialHealthReport(
            score = score,
            grade = grade,
            summary = summary,
            avgDailyExpense = avgDaily,
            projectedMonthExpense = projectedExpense,
            safeToSpendPerDay = safePerDay,
            projectedDepletionDay = depletionDay,
        )
    }

    fun detectAnomalies(
        allTransactions: List<Transaction>,
        focusMonthTransactions: List<Transaction>,
    ): List<AnomalyAlert> {
        val alerts = mutableListOf<AnomalyAlert>()
        val seenIds = mutableSetOf<String>()

        // 1. Duplicate expense check within 5 minutes (same category & exact amount)
        val focusExpenses = focusMonthTransactions
            .filter { it.type == TransactionType.EXPENSE }
            .sortedByDescending { it.timestamp }
        for (i in 0 until focusExpenses.size - 1) {
            val a = focusExpenses[i]
            val b = focusExpenses[i + 1]
            if (
                a.amount == b.amount &&
                a.category == b.category &&
                abs(a.timestamp - b.timestamp) <= 5 * 60 * 1000L &&
                seenIds.add(a.id)
            ) {
                alerts.add(
                    AnomalyAlert(
                        transaction = a,
                        kind = AnomalyKind.DUPLICATE,
                        message = "Có 2 khoản ${a.category.displayName} giống hệt nhau (${CurrencyFormatter.formatVnd(a.amount)}) cách nhau dưới 5 phút.",
                    ),
                )
            }
        }

        // 2. Category Z-score spike detection (on-device statistical anomaly)
        val expensesByCat = allTransactions
            .filter { it.type == TransactionType.EXPENSE }
            .groupBy { it.category }

        for (tx in focusExpenses) {
            if (tx.id in seenIds || tx.amount < 100_000L) continue
            val history = expensesByCat[tx.category]?.filter { it.id != tx.id } ?: continue
            if (history.size < 3) continue

            val mean = history.map { it.amount.toDouble() }.average()
            val variance = history.map { (it.amount - mean) * (it.amount - mean) }.average()
            val std = sqrt(variance)
            val ratio = if (mean > 0.0) tx.amount / mean else 0.0

            val isSpike = ratio >= 2.0 && (std == 0.0 || tx.amount > mean + 1.8 * std)
            if (isSpike && seenIds.add(tx.id)) {
                alerts.add(
                    AnomalyAlert(
                        transaction = tx,
                        kind = AnomalyKind.SPIKE,
                        message = "Khoản \"${tx.note.ifBlank { tx.category.displayName }}\" (${CurrencyFormatter.formatCompact(tx.amount)}) cao gấp ${"%.1f".format(ratio)}x mức trung bình mục ${tx.category.displayName}.",
                    ),
                )
            }
        }

        return alerts.take(5)
    }

    fun computeStreak(
        allTransactions: List<Transaction>,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): StreakReport {
        if (allTransactions.isEmpty()) {
            return StreakReport(0, 0, false, emptyList())
        }

        val dayEpochSet = allTransactions.mapTo(mutableSetOf()) { dayIndex(it.timestamp, timeZone) }
        val sortedDays = dayEpochSet.sorted()
        val todayIdx = dayIndex(nowMs, timeZone)
        val recordedToday = todayIdx in dayEpochSet

        // Best streak
        var best = 0
        var run = 0
        var prev = Long.MIN_VALUE
        for (d in sortedDays) {
            run = if (d == prev + 1L) run + 1 else 1
            if (run > best) best = run
            prev = d
        }

        // Current streak (counts up to today or yesterday)
        var current = 0
        var cursor = if (recordedToday) todayIdx else todayIdx - 1L
        while (cursor in dayEpochSet) {
            current++
            cursor--
        }

        val badges = buildList {
            if (allTransactions.isNotEmpty()) add("Khởi đầu")
            if (best >= 3) add("3 ngày đều đặn")
            if (best >= 7) add("Tuần lễ kỷ luật")
            if (best >= 30) add("Bậc thầy ghi chép")
        }

        return StreakReport(
            currentStreak = current,
            bestStreak = best,
            recordedToday = recordedToday,
            unlockedBadges = badges,
        )
    }

    private fun dayIndex(timestampMs: Long, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = timestampMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return Math.floorDiv(cal.timeInMillis + timeZone.getOffset(cal.timeInMillis), 86_400_000L)
    }
}
