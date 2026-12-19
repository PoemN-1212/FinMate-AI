package com.example.pjmobile.ai.slm

import com.example.pjmobile.domain.usecase.FinancialRagContext
import com.example.pjmobile.domain.usecase.RagBudgetAlert
import com.example.pjmobile.domain.usecase.RagCategorySpend
import com.example.pjmobile.domain.usecase.RagGoalProgress
import org.junit.Assert.assertTrue
import org.junit.Test

class OnDeviceRagAdvisorTest {

    private fun sampleRichContext(mentionedBudget: Long? = null) = FinancialRagContext(
        month = "2026-12",
        monthDisplay = "Tháng 12, 2026",
        daysRemaining = 10,
        totalBalanceVnd = 5_200_000L,
        monthIncomeVnd = 10_000_000L,
        monthExpenseVnd = 4_800_000L,
        netCashflowVnd = 5_200_000L,
        savingsRatePercent = 52,
        healthScore = 79,
        healthGrade = "Tốt",
        avgDailyExpenseVnd = 240_000L,
        projectedMonthExpenseVnd = 7_440_000L,
        safeToSpendPerDayVnd = 320_000L,
        projectedDepletionDay = null,
        userMentionedBudgetVnd = mentionedBudget,
        topCategories = listOf(
            RagCategorySpend("Hóa đơn", 2_400_000L, 50, 2),
            RagCategorySpend("Ăn uống", 1_400_000L, 29, 14),
            RagCategorySpend("Mua sắm", 1_000_000L, 21, 4),
        ),
        overBudget = listOf(
            RagBudgetAlert("Mua sắm", 1_000_000L, 700_000L, 142),
        ),
        nearBudget = listOf(
            RagBudgetAlert("Ăn uống", 1_400_000L, 1_500_000L, 93),
        ),
        anomalies = listOf("Chi tiêu đột biến: Tiệc lẩu hải sản 680.000 đ cao bất thường."),
        activeGoals = listOf(
            RagGoalProgress("Mua Laptop đồ án", 9_500_000L, 20_000_000L, 10_500_000L, 47),
        ),
    )

    @Test fun ragJson_contains_exact_ground_truth_fields() {
        val ctx = sampleRichContext(mentionedBudget = 800_000L)
        val json = ctx.toCompactJson()
        assertTrue(json.contains("\"month\":\"2026-12\""))
        assertTrue(json.contains("\"monthIncomeVnd\":10000000"))
        assertTrue(json.contains("\"monthExpenseVnd\":4800000"))
        assertTrue(json.contains("\"userMentionedBudgetVnd\":800000"))
        assertTrue(json.contains("Mua Laptop đồ án"))
    }

    @Test fun slmPrompt_embeds_anti_hallucination_rules_and_user_question() {
        val ctx = sampleRichContext()
        val prompt = ctx.buildSlmPrompt("Tháng này tôi tiêu hoang mục nào?")
        assertTrue(prompt.contains("tuyệt đối KHÔNG bịa số liệu mới"))
        assertTrue(prompt.contains("DỮ LIỆU TÀI CHÍNH THẬT"))
        assertTrue(prompt.contains("Tháng này tôi tiêu hoang mục nào?"))
    }

    @Test fun fallbackAdvisor_splits_user_mentioned_800k_accurately_over_remaining_days() {
        val ctx = sampleRichContext(mentionedBudget = 800_000L)
        val reply = RuleBasedAdvisorFallback.generateAdvice(
            ctx,
            "Lập kế hoạch tiết kiệm với 800k còn lại",
        )
        assertTrue(reply.contains("800.000"))
        assertTrue(reply.contains("80.000")) // 800k / 10 days
        assertTrue(reply.contains("480.000")) // 60% essential
        assertTrue(reply.contains("200.000")) // 25% transport/flex
        assertTrue(reply.contains("120.000")) // 15% reserve
        assertTrue(reply.contains("Mua sắm")) // over-budget warning
    }

    @Test fun fallbackAdvisor_reports_overbudget_anomalies_and_goal_accurately() {
        val ctx = sampleRichContext()
        val reply = RuleBasedAdvisorFallback.generateAdvice(
            ctx,
            "Tháng này tôi tiêu hoang mục nào? Lập kế hoạch tiết kiệm",
        )
        assertTrue(reply.contains("79/100"))
        assertTrue(reply.contains("Hóa đơn"))
        assertTrue(reply.contains("Đã vượt ngân sách"))
        assertTrue(reply.contains("Chi tiêu đột biến"))
        assertTrue(reply.contains("320.000"))
        assertTrue(reply.contains("Mua Laptop đồ án"))
    }

    @Test fun fallbackAdvisor_handles_cold_start_month_gracefully() {
        val empty = FinancialRagContext(
            month = "2026-12",
            monthDisplay = "Tháng 12, 2026",
            daysRemaining = 12,
            totalBalanceVnd = 0L,
            monthIncomeVnd = 0L,
            monthExpenseVnd = 0L,
            netCashflowVnd = 0L,
            savingsRatePercent = 0,
            healthScore = 56,
            healthGrade = "Ổn định",
            avgDailyExpenseVnd = 0L,
            projectedMonthExpenseVnd = 0L,
            safeToSpendPerDayVnd = 0L,
            projectedDepletionDay = null,
            userMentionedBudgetVnd = null,
            topCategories = emptyList(),
            overBudget = emptyList(),
            nearBudget = emptyList(),
            anomalies = emptyList(),
            activeGoals = emptyList(),
        )
        val reply = RuleBasedAdvisorFallback.generateAdvice(empty, "Tư vấn tiết kiệm")
        assertTrue(reply.contains("chưa có giao dịch"))
        assertTrue(reply.contains("56/100"))
    }
}
