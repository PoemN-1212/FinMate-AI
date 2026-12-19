package com.example.pjmobile.domain.usecase

import com.example.pjmobile.ai.nlp.HybridNlpEngine
import com.example.pjmobile.ai.nlp.HybridNlpResult
import com.example.pjmobile.ai.nlp.NlpEngineType
import com.example.pjmobile.ai.nlp.NlpIntent
import com.example.pjmobile.ai.slm.FinancialAdvisorOrchestrator
import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.domain.model.AiPersona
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
    private val advisorOrchestrator: FinancialAdvisorOrchestrator,
    private val personaProvider: () -> AiPersona = { AiPersona.EXPERT },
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

        val engineBadge = buildMetadataBadge(
            engine = cls.engine,
            latencyMs = cls.latencyMs,
            confidence = cls.intentConfidence,
            intent = cls.intent,
            isPersonalized = cls.isPersonalized,
        )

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
                val advice = advisorOrchestrator.advise(
                    userId = userId,
                    userQuestion = cleanInput,
                    userMentionedBudgetVnd = parsed.amount,
                    nowMs = nowMs,
                )
                val badge = advice.engineBadge
                val finalReply = if (!advice.fallbackNote.isNullOrBlank()) {
                    "${advice.text}\n\n(${advice.fallbackNote})"
                } else {
                    advice.text
                }
                financeRepository.appendChatMessage(
                    userId = userId,
                    sender = ChatSender.BOT,
                    text = finalReply,
                    metadata = badge,
                    timestamp = nowMs + 1L,
                )
                ChatProcessingOutcome(
                    nlpResult = nlp,
                    botReply = finalReply,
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

        val persona = personaProvider()
        val sb = StringBuilder()
        val typeTitle = when (persona) {
            AiPersona.EXPERT -> if (isIncome) "Đã ghi Thu nhập" else "Đã ghi Chi tiêu"
            AiPersona.BESTIE -> if (isIncome) "Ting ting! Đã ghi Thu nhập nha" else "Oke chốt sổ Chi tiêu rồi nè"
            AiPersona.STRICT_COACH -> if (isIncome) "Ghi nhận Thu nhập (nhớ trích tiết kiệm!)" else "Đã ghi Chi tiêu"
        }
        sb.append("$typeTitle: ${CurrencyFormatter.formatVnd(savedTx.amount)}\n")
        sb.append("• Danh mục: ${savedTx.category.displayName}\n")
        sb.append("• Ghi chú: ${savedTx.note}\n")
        sb.append("• Ví: $walletName · ${DateTimeUtils.formatDateTime(savedTx.timestamp)}")
        if (cls.isPersonalized && !cls.matchedPersonalPhrase.isNullOrBlank()) {
            sb.append("\n• Tự học AI: khớp thói quen \"${cls.matchedPersonalPhrase}\"")
        }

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
                    val overText = when (persona) {
                        AiPersona.STRICT_COACH -> "\n\n🚨 DỪNG TAY NGAY! Mục ${savedTx.category.displayName} đã vượt ngân sách (${CurrencyFormatter.formatVnd(monthSpent)} / ${CurrencyFormatter.formatVnd(budget.limitAmount)} · $pct%). Phải cắt giảm ngay!"
                        AiPersona.BESTIE -> "\n\n😅 Úi bạn ơi, mục ${savedTx.category.displayName} hơi lố ngân sách tháng ${txYm.month} rồi đó (${CurrencyFormatter.formatVnd(monthSpent)} / ${CurrencyFormatter.formatVnd(budget.limitAmount)} · $pct%). Kiềm lại chút nha!"
                        AiPersona.EXPERT -> "\n\n⚠️ Cảnh báo: Mục ${savedTx.category.displayName} tháng ${txYm.month} đã vượt ngân sách (${CurrencyFormatter.formatVnd(monthSpent)} / ${CurrencyFormatter.formatVnd(budget.limitAmount)} · $pct%)."
                    }
                    sb.append(overText)
                } else if (pct >= 80) {
                    val nearText = when (persona) {
                        AiPersona.STRICT_COACH -> "\n\n🔥 Nhắc thẳng: Mục ${savedTx.category.displayName} đã đốt $pct% ngân sách tháng ${txYm.month}. Sắp chạm trần rồi đấy!"
                        AiPersona.BESTIE -> "\n\n💡 Nhắc nhẹ nè: Mục ${savedTx.category.displayName} đã dùng $pct% ngân sách tháng ${txYm.month} rồi nha!"
                        AiPersona.EXPERT -> "\n\n💡 Lưu ý: Mục ${savedTx.category.displayName} đã dùng $pct% ngân sách tháng ${txYm.month}."
                    }
                    sb.append(nearText)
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

    private fun buildMetadataBadge(
        engine: NlpEngineType,
        latencyMs: Float,
        confidence: Float,
        intent: NlpIntent,
        isPersonalized: Boolean,
    ): String {
        val msStr = String.format(Locale.US, "%.1f ms", latencyMs.coerceAtLeast(0.1f))
        val pct = (confidence * 100f).toInt().coerceIn(0, 100)
        val personalTag = if (isPersonalized) " · Tự học" else ""
        return when (engine) {
            NlpEngineType.TFLITE -> "${engine.shortLabel}$personalTag · $msStr · $pct% · ${intent.displayName}"
            NlpEngineType.KEYWORD_FALLBACK -> "${engine.shortLabel}$personalTag · $msStr · ${intent.displayName}"
        }
    }
}
