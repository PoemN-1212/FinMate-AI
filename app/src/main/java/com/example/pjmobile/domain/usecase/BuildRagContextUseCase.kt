package com.example.pjmobile.domain.usecase

import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.domain.analytics.FinancialAnalyticsEngine
import com.example.pjmobile.domain.model.AiPersona
import com.example.pjmobile.domain.model.BudgetProgress
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.util.DateTimeUtils
import com.google.gson.Gson
import java.util.TimeZone

data class RagCategorySpend(
    val category: String,
    val amountVnd: Long,
    val sharePercent: Int,
    val txCount: Int,
)

data class RagBudgetAlert(
    val category: String,
    val spentVnd: Long,
    val limitVnd: Long,
    val usedPercent: Int,
)

data class RagGoalProgress(
    val name: String,
    val currentVnd: Long,
    val targetVnd: Long,
    val remainingVnd: Long,
    val percent: Int,
)

/**
 * Ground-truth On-Device RAG payload built directly from Room SQLite.
 * Guarantees 0% numerical hallucination when injected into the Local SLM system prompt.
 */
data class FinancialRagContext(
    val month: String,
    val monthDisplay: String,
    val daysRemaining: Int,
    val totalBalanceVnd: Long,
    val monthIncomeVnd: Long,
    val monthExpenseVnd: Long,
    val netCashflowVnd: Long,
    val savingsRatePercent: Int,
    val healthScore: Int,
    val healthGrade: String,
    val avgDailyExpenseVnd: Long,
    val projectedMonthExpenseVnd: Long,
    val safeToSpendPerDayVnd: Long,
    val projectedDepletionDay: Int?,
    val userMentionedBudgetVnd: Long?,
    val topCategories: List<RagCategorySpend>,
    val overBudget: List<RagBudgetAlert>,
    val nearBudget: List<RagBudgetAlert>,
    val anomalies: List<String>,
    val activeGoals: List<RagGoalProgress>,
) {
    fun toCompactJson(gson: Gson = Gson()): String = gson.toJson(this)

    /**
     * Constructs a compact, hallucination-resistant Vietnamese RAG prompt for 4-bit Local SLMs
     * (Gemma 3 1B / Qwen2.5-1.5B via MediaPipe `tasks-genai`).
     */
    fun buildSlmPrompt(
        userQuestion: String,
        persona: AiPersona = AiPersona.EXPERT,
        gson: Gson = Gson(),
    ): String = buildString {
        val personaInstruction = when (persona) {
            AiPersona.EXPERT -> "Phong cách: Chuyên gia tài chính điềm đạm, khách quan, ngắn gọn, tập trung vào con số và hành động cụ thể."
            AiPersona.BESTIE -> "Phong cách: Bạn thân Gen Z thân thiện, gần gũi, dùng giọng khích lệ tích cực nhưng vẫn chuẩn xác con số."
            AiPersona.STRICT_COACH -> "Phong cách: Huấn luyện viên tài chính nghiêm khắc, thẳng thắn nhắc nhở mạnh mẽ nếu chi tiêu vượt hạn mức."
        }
        appendLine("Vai trò: Bạn là FinMate AI — trợ lý tư vấn tài chính cá nhân chạy 100% offline trên điện thoại.")
        appendLine(personaInstruction)
        appendLine("QUY TẮC BẮT BUỘC:")
        appendLine("1. CHỈ sử dụng các con số có thật trong khối DỮ LIỆU JSON bên dưới, tuyệt đối KHÔNG bịa số liệu mới.")
        appendLine("2. Trả lời bằng tiếng Việt tự nhiên, ngắn gọn (tối đa 160 từ), gồm: (a) nhận xét ngắn, (b) 2-3 hành động cụ thể bằng số tiền rõ ràng.")
        appendLine()
        appendLine("DỮ LIỆU TÀI CHÍNH THẬT (JSON từ Room SQLite):")
        appendLine(toCompactJson(gson))
        appendLine()
        appendLine("CÂU HỎI CỦA NGƯỜI DÙNG: $userQuestion")
        append("TRẢ LỜI:")
    }
}

class BuildRagContextUseCase(
    private val financeRepository: FinanceRepository,
) {
    suspend operator fun invoke(
        userId: String,
        userMentionedBudgetVnd: Long? = null,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): FinancialRagContext {
        val currentYm = DateTimeUtils.currentYearMonth(nowMs, timeZone)
        val monthBounds = DateTimeUtils.monthBounds(currentYm, timeZone)

        val totalBalance = financeRepository.getTotalBalanceOnce(userId)
        val monthIncome = financeRepository.sumByCategoryAndBounds(userId, TransactionType.INCOME, null, monthBounds)
        val monthExpense = financeRepository.sumByCategoryAndBounds(userId, TransactionType.EXPENSE, null, monthBounds)
        val grouped = financeRepository.groupCategoryTotalsInBounds(userId, TransactionType.EXPENSE, monthBounds)

        val budgets = financeRepository.getBudgetsByMonthOnce(userId, currentYm)
        val spentByCat = grouped.associate { (cat, total, _) -> cat to total }
        val budgetProgress = budgets.map { b -> BudgetProgress(b, spentByCat[b.category] ?: 0L) }

        val allTxs = financeRepository.getAllTransactionsOnce(userId)
        val monthTxs = allTxs.filter { it.timestamp in monthBounds.startMs until monthBounds.endMs }
        val streak = FinancialAnalyticsEngine.computeStreak(allTxs, nowMs, timeZone)
        val health = FinancialAnalyticsEngine.computeHealthAndBurnRate(
            yearMonth = currentYm,
            monthIncome = monthIncome,
            monthExpense = monthExpense,
            budgets = budgetProgress,
            streakDays = streak.currentStreak,
            nowMs = nowMs,
            timeZone = timeZone,
        )
        val anomalies = FinancialAnalyticsEngine.detectAnomalies(monthTxs, allTxs)
            .take(2)
            .map { "${it.kind.label}: ${it.message}" }

        val topCategories = grouped.take(3).map { (cat, total, count) ->
            val share = if (monthExpense > 0L) ((total * 100L) / monthExpense).toInt() else 0
            RagCategorySpend(
                category = cat.displayName,
                amountVnd = total,
                sharePercent = share,
                txCount = count,
            )
        }

        val overBudget = budgetProgress
            .filter { it.spentAmount > it.budget.limitAmount && it.budget.limitAmount > 0L }
            .map { bp ->
                RagBudgetAlert(
                    category = bp.budget.category.displayName,
                    spentVnd = bp.spentAmount,
                    limitVnd = bp.budget.limitAmount,
                    usedPercent = ((bp.spentAmount * 100L) / bp.budget.limitAmount).toInt(),
                )
            }

        val nearBudget = budgetProgress
            .filter { bp ->
                bp.budget.limitAmount > 0L &&
                    bp.spentAmount <= bp.budget.limitAmount &&
                    (bp.spentAmount * 100L) / bp.budget.limitAmount >= 80L
            }
            .map { bp ->
                RagBudgetAlert(
                    category = bp.budget.category.displayName,
                    spentVnd = bp.spentAmount,
                    limitVnd = bp.budget.limitAmount,
                    usedPercent = ((bp.spentAmount * 100L) / bp.budget.limitAmount).toInt(),
                )
            }

        val goals = financeRepository.getSavingGoalsOnce(userId)
            .filterNot { it.completed }
            .take(2)
            .map { g ->
                RagGoalProgress(
                    name = g.name,
                    currentVnd = g.currentAmount,
                    targetVnd = g.targetAmount,
                    remainingVnd = g.remainingAmount,
                    percent = g.percentInt,
                )
            }

        val savingsRate = if (monthIncome > 0L) {
            (((monthIncome - monthExpense) * 100L) / monthIncome).toInt()
        } else {
            0
        }

        return FinancialRagContext(
            month = currentYm.storageKey(),
            monthDisplay = currentYm.displayLabel(),
            daysRemaining = DateTimeUtils.daysRemainingInclusive(currentYm, nowMs, timeZone),
            totalBalanceVnd = totalBalance,
            monthIncomeVnd = monthIncome,
            monthExpenseVnd = monthExpense,
            netCashflowVnd = monthIncome - monthExpense,
            savingsRatePercent = savingsRate,
            healthScore = health.score,
            healthGrade = health.grade,
            avgDailyExpenseVnd = health.avgDailyExpense,
            projectedMonthExpenseVnd = health.projectedMonthExpense,
            safeToSpendPerDayVnd = health.safeToSpendPerDay,
            projectedDepletionDay = health.projectedDepletionDay,
            userMentionedBudgetVnd = userMentionedBudgetVnd,
            topCategories = topCategories,
            overBudget = overBudget,
            nearBudget = nearBudget,
            anomalies = anomalies,
            activeGoals = goals,
        )
    }
}
