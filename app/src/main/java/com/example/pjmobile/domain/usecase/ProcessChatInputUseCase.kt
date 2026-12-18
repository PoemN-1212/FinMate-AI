package com.example.pjmobile.domain.usecase

import com.example.pjmobile.ai.nlp.HybridNlpEngine
import com.example.pjmobile.ai.nlp.HybridNlpResult
import com.example.pjmobile.ai.nlp.NlpEngineType
import com.example.pjmobile.ai.nlp.NlpIntent
import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.domain.analytics.FinancialAnalyticsEngine
import com.example.pjmobile.domain.model.BudgetProgress
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.ChatSender
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionSource
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import java.util.Locale

data class ChatProcessingOutcome(
    val nlpResult: HybridNlpResult,
    val createdTransaction: Transaction? = null,
    val botReply: String,
    val metadataBadge: String,
)

/**
 * End-to-end Fast-Path router for FinMate AI Chat:
 *  - `LOG_EXPENSE` / `LOG_INCOME`: creates a real Room transaction (`source = CHAT`, `syncStatus = PENDING`)
 *    and links it to the Bot confirmation bubble.
 *  - `QUERY_SUMMARY`: executes exact SQL queries via `QueryFinancialSummaryUseCase` (0% hallucination).
 *  - `ADVICE_REQUEST`: runs on-device analytics summary from real Room DB numbers (Phase 4 Local SLM hook).
 */
class ProcessChatInputUseCase(
    private val hybridNlpEngine: HybridNlpEngine,
    private val financeRepository: FinanceRepository,
    private val queryFinancialSummaryUseCase: QueryFinancialSummaryUseCase,
) {
    suspend operator fun invoke(
        userId: String,
        rawText: String,
        nowMs: Long = System.currentTimeMillis(),
    ): ChatProcessingOutcome {
        val cleanInput = rawText.trim()
        financeRepository.appendChatMessage(
            userId = userId,
            sender = ChatSender.USER,
            text = cleanInput,
            timestamp = nowMs,
        )

        val nlp = hybridNlpEngine.analyze(cleanInput, nowMs)
        val cls = nlp.classification
        val parsed = nlp.parsed

        val engineBadge = buildMetadataBadge(cls.engine, cls.latencyMs, cls.intentConfidence, cls.intent)

        val outcome = when (cls.intent) {
            NlpIntent.LOG_EXPENSE, NlpIntent.LOG_INCOME -> {
                handleLogTransaction(
                    userId = userId,
                    nlp = nlp,
                    nowMs = nowMs,
                    engineBadge = engineBadge,
                )
            }
            NlpIntent.QUERY_SUMMARY -> {
                val queryCat = if (cls.hasExplicitCategoryMention) cls.category else null
                val summary = queryFinancialSummaryUseCase(
                    userId = userId,
                    timeWindow = parsed.timeWindow,
                    category = queryCat,
                )
                val reply = summary.formatVietnameseReply()
                financeRepository.appendChatMessage(
                    userId = userId,
                    sender = ChatSender.BOT,
                    text = reply,
                    metadata = "$engineBadge · SQL Room",
                    timestamp = nowMs + 1L,
                )
                ChatProcessingOutcome(
                    nlpResult = nlp,
                    botReply = reply,
                    metadataBadge = "$engineBadge · SQL Room",
                )
            }
            NlpIntent.ADVICE_REQUEST -> {
                val reply = buildFastPathAdvice(userId, nowMs)
                val badge = "$engineBadge · Phân tích On-Device"
                financeRepository.appendChatMessage(
                    userId = userId,
                    sender = ChatSender.BOT,
                    text = reply,
                    metadata = badge,
                    timestamp = nowMs + 1L,
                )
                ChatProcessingOutcome(
                    nlpResult = nlp,
                    botReply = reply,
                    metadataBadge = badge,
                )
            }
        }

        return outcome
    }

    private suspend fun handleLogTransaction(
        userId: String,
        nlp: HybridNlpResult,
        nowMs: Long,
        engineBadge: String,
    ): ChatProcessingOutcome {
        val amount = nlp.parsed.amount
        val cls = nlp.classification
        val isIncome = cls.intent == NlpIntent.LOG_INCOME

        if (amount == null || amount <= 0L) {
            val hintCat = if (isIncome) Category.THU_NHAP.displayName else cls.category.displayName
            val reply = "Mình nhận diện được mục $hintCat nhưng chưa thấy số tiền cụ thể.\n" +
                "Bạn thử nhắn kèm số tiền nhé, ví dụ: \"${nlp.parsed.cleanNote} 45k\" hoặc \"nhận lương 10tr\"."
            financeRepository.appendChatMessage(
                userId = userId,
                sender = ChatSender.BOT,
                text = reply,
                metadata = "$engineBadge · Thiếu số tiền",
                timestamp = nowMs + 1L,
            )
            return ChatProcessingOutcome(
                nlpResult = nlp,
                botReply = reply,
                metadataBadge = "$engineBadge · Thiếu số tiền",
            )
        }

        val txType = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE
        val txCategory = if (isIncome) Category.THU_NHAP else cls.category
        val txTimestamp = if (nlp.parsed.timeWindow.hasExplicitTime) {
            nlp.parsed.timeWindow.suggestedTimestampMs
        } else {
            nowMs
        }

        val savedTx = financeRepository.saveTransaction(
            userId = userId,
            tx = Transaction(
                amount = amount,
                type = txType,
                category = txCategory,
                note = nlp.parsed.cleanNote,
                timestamp = txTimestamp,
                source = TransactionSource.CHAT,
            ),
        )
        val walletName = financeRepository.getDefaultWalletName(userId)

        val sb = StringBuilder()
        val typeTitle = if (isIncome) "Đã ghi Thu nhập" else "Đã ghi Chi tiêu"
        sb.append("$typeTitle: ${CurrencyFormatter.formatVnd(savedTx.amount)}\n")
        sb.append("• Danh mục: ${savedTx.category.displayName}\n")
        sb.append("• Ghi chú: ${savedTx.note}\n")
        sb.append("• Ví: $walletName · ${DateTimeUtils.formatDateTime(savedTx.timestamp)}")

        // Check budget warning immediately if this is an expense with an active monthly budget
        if (!isIncome) {
            val txYm = DateTimeUtils.yearMonthOf(savedTx.timestamp)
            val budget = financeRepository.getBudgetByCategoryAndMonth(userId, savedTx.category, txYm)
            if (budget != null && budget.limitAmount > 0L) {
                val monthSpent = financeRepository.sumByCategoryAndBounds(
                    userId = userId,
                    type = TransactionType.EXPENSE,
                    category = savedTx.category,
                    bounds = DateTimeUtils.monthBounds(txYm),
                )
                val pct = ((monthSpent.toDouble() / budget.limitAmount.toDouble()) * 100.0).toInt()
                if (monthSpent > budget.limitAmount) {
                    sb.append(
                        "\n\n⚠️ Cảnh báo: Mục ${savedTx.category.displayName} tháng ${txYm.month} " +
                            "đã vượt ngân sách (${CurrencyFormatter.formatVnd(monthSpent)} / ${CurrencyFormatter.formatVnd(budget.limitAmount)} · $pct%).",
                    )
                } else if (pct >= 80) {
                    sb.append(
                        "\n\n💡 Lưu ý: Mục ${savedTx.category.displayName} đã dùng $pct% ngân sách tháng ${txYm.month}.",
                    )
                }
            }
        }

        val reply = sb.toString()
        financeRepository.appendChatMessage(
            userId = userId,
            sender = ChatSender.BOT,
            text = reply,
            linkedTransactionId = savedTx.id,
            metadata = engineBadge,
            timestamp = nowMs + 1L,
        )
        return ChatProcessingOutcome(
            nlpResult = nlp,
            createdTransaction = savedTx,
            botReply = reply,
            metadataBadge = engineBadge,
        )
    }

    private suspend fun buildFastPathAdvice(userId: String, nowMs: Long): String {
        val currentYm = DateTimeUtils.currentYearMonth(nowMs)
        val bounds = DateTimeUtils.monthBounds(currentYm)
        val monthIncome = financeRepository.sumByCategoryAndBounds(userId, TransactionType.INCOME, null, bounds)
        val monthExpense = financeRepository.sumByCategoryAndBounds(userId, TransactionType.EXPENSE, null, bounds)
        val grouped = financeRepository.groupCategoryTotalsInBounds(userId, TransactionType.EXPENSE, bounds)
        val budgets = financeRepository.getBudgetsByMonthOnce(userId, currentYm)
        val spentByCat = grouped.associate { (cat, total, _) -> cat to total }
        val budgetProgress = budgets.map { b -> BudgetProgress(b, spentByCat[b.category] ?: 0L) }

        val allTxs = financeRepository.getAllTransactionsOnce(userId)
        val streak = FinancialAnalyticsEngine.computeStreak(allTxs, nowMs)
        val health = FinancialAnalyticsEngine.computeHealthAndBurnRate(
            yearMonth = currentYm,
            monthIncome = monthIncome,
            monthExpense = monthExpense,
            budgets = budgetProgress,
            streakDays = streak.currentStreak,
            nowMs = nowMs,
        )
        val remainingDays = DateTimeUtils.daysRemainingInclusive(currentYm, nowMs)

        val sb = StringBuilder()
        sb.append("Phân tích nhanh ${currentYm.displayLabel()} (100% số liệu thật từ Room DB):\n")
        sb.append("• Điểm sức khỏe tài chính: ${health.score}/100 (${health.grade})\n")
        sb.append("• Tổng thu: ${CurrencyFormatter.formatVnd(monthIncome)} · Tổng chi: ${CurrencyFormatter.formatVnd(monthExpense)}\n")
        sb.append("• Tốc độ chi trung bình: ${CurrencyFormatter.formatVnd(health.avgDailyExpense)}/ngày")

        if (grouped.isNotEmpty()) {
            sb.append("\n\nKhoản chi lớn nhất cần chú ý:")
            grouped.take(3).forEachIndexed { idx, (cat, total, count) ->
                val pct = if (monthExpense > 0L) ((total * 100L) / monthExpense).toInt() else 0
                sb.append("\n${idx + 1}. ${cat.displayName}: ${CurrencyFormatter.formatVnd(total)} ($pct% · $count GD)")
            }
        }

        val overBudgets = budgetProgress.filter { it.spentAmount > it.budget.limitAmount }
        if (overBudgets.isNotEmpty()) {
            sb.append("\n\n⚠️ Danh mục đã vượt ngân sách:")
            overBudgets.forEach { bp ->
                sb.append("\n• ${bp.budget.category.displayName}: vượt ${CurrencyFormatter.formatVnd(bp.spentAmount - bp.budget.limitAmount)}")
            }
        }

        if (health.safeToSpendPerDay > 0L) {
            sb.append(
                "\n\nGợi ý tiết kiệm cho $remainingDays ngày còn lại:\n" +
                    "• Nên giữ mức chi tối đa khoảng ${CurrencyFormatter.formatVnd(health.safeToSpendPerDay)}/ngày để đảm bảo cân đối tháng ${currentYm.month}.",
            )
        } else if (monthExpense == 0L && monthIncome == 0L) {
            sb.append("\n\nChưa có đủ giao dịch trong tháng ${currentYm.month}. Hãy ghi thêm vài khoản thu/chi để mình lập kế hoạch tiết kiệm sát hơn nhé!")
        } else {
            sb.append("\n\nGợi ý: Mức chi hiện đang chạm/vượt ngưỡng an toàn — nên tạm cắt giảm nhóm giải trí và mua sắm không thiết yếu trong $remainingDays ngày tới.")
        }

        return sb.toString()
    }

    private fun buildMetadataBadge(
        engine: NlpEngineType,
        latencyMs: Float,
        confidence: Float,
        intent: NlpIntent,
    ): String {
        val msStr = String.format(Locale.US, "%.1f ms", latencyMs.coerceAtLeast(0.1f))
        val pct = (confidence * 100f).toInt().coerceIn(0, 100)
        return when (engine) {
            NlpEngineType.TFLITE -> "${engine.shortLabel} · $msStr · $pct% · ${intent.displayName}"
            NlpEngineType.KEYWORD_FALLBACK -> "${engine.shortLabel} · $msStr · ${intent.displayName}"
        }
    }
}
