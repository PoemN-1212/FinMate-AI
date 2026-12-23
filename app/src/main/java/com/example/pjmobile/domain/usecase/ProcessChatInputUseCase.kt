package com.example.pjmobile.domain.usecase

import com.example.pjmobile.ai.nlp.ChatAction
import com.example.pjmobile.ai.nlp.ChatActionParser
import com.example.pjmobile.ai.nlp.ConversationalTopic
import com.example.pjmobile.ai.nlp.HybridNlpEngine
import com.example.pjmobile.ai.nlp.HybridNlpResult
import com.example.pjmobile.ai.nlp.NlpClassificationResult
import com.example.pjmobile.ai.nlp.NlpEngineType
import com.example.pjmobile.ai.nlp.NlpIntent
import com.example.pjmobile.ai.nlp.VietnameseAmountParser
import com.example.pjmobile.ai.slm.FinancialAdvisorOrchestrator
import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.domain.model.AiPersona
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.ChatSender
import com.example.pjmobile.domain.model.DebtRecord
import com.example.pjmobile.domain.model.DebtType
import com.example.pjmobile.domain.model.RecurringFrequency
import com.example.pjmobile.domain.model.RecurringRule
import com.example.pjmobile.domain.model.SavingGoal
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionSource
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.Wallet
import com.example.pjmobile.domain.model.WalletType
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil

data class ChatProcessingOutcome(
    val nlpResult: HybridNlpResult,
    val createdTransaction: Transaction? = null,
    val botReply: String,
    val metadataBadge: String,
)

/**
 * End-to-end router for FinMate Chat:
 *  1) Offline Action Agent (`ChatActionParser`): creates real Debts, Budgets, Saving Goals,
 *     Recurring Rules, Wallet Transfers, queries Debts/Goals, and handles conversational Q&A.
 *  2) Fast Path NLP (`TextCNN .tflite` + Regex): logs expenses/incomes & executes exact SQL queries.
 *  3) Slow Path Advisor (`LocalSlmEngine` / `RuleBasedAdvisorFallback` + On-Device RAG): personalized advice.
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

        // 1. Offline Action Agent (Debts, Budgets, Goals, Recurring, Wallet Transfers, Conversation)
        val tAction0 = System.nanoTime()
        val action = ChatActionParser.parse(cleanInput, nowMs)
        if (action != null) {
            val handled = executeChatAction(
                userId = userId,
                cleanInput = cleanInput,
                action = action,
                nowMs = nowMs,
                tStartNs = tAction0,
            )
            if (handled != null) return handled
        }

        // 2. Classic Fast Path / Slow Path NLP pipeline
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

        return when (cls.intent) {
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
    }

    // ==================== OFFLINE ACTION AGENT EXECUTION ====================

    private suspend fun executeChatAction(
        userId: String,
        cleanInput: String,
        action: ChatAction,
        nowMs: Long,
        tStartNs: Long,
    ): ChatProcessingOutcome? {
        val persona = personaProvider()

        return when (action) {
            is ChatAction.CreateDebt -> {
                val debt = DebtRecord(
                    personName = action.personName,
                    amount = action.amount,
                    type = action.type,
                    note = action.note,
                    dueDate = action.dueDateMs,
                    createdAt = nowMs,
                )
                financeRepository.saveDebt(userId, debt)
                val typeLabel = if (action.type == DebtType.LEND) "Cho vay (Họ nợ mình)" else "Đi vay (Mình nợ họ)"
                val dueStr = action.dueDateMs?.let { DateTimeUtils.formatFullDate(it) } ?: "Không giới hạn"
                val intro = when (persona) {
                    AiPersona.EXPERT -> "Đã tạo khoản mới trong Sổ nợ:"
                    AiPersona.BESTIE -> "Okela, mình ghi vào Sổ nợ giúp bạn rồi nè:"
                    AiPersona.STRICT_COACH -> "Đã ghi Sổ nợ rõ ràng (tiền bạc phải minh bạch!):"
                }
                val extraHint = if (action.type == DebtType.LEND) {
                    "\n\nMẹo: Vào Sổ & Mục → Sổ nợ bấm nút QR để hiện mã VietQR thu tiền ngay."
                } else {
                    "\n\nBạn có thể xem hoặc đánh dấu đã trả tại Sổ & Mục → Sổ nợ."
                }
                val reply = "$intro\n" +
                    "• Loại: $typeLabel\n" +
                    "• Đối tác: ${action.personName}\n" +
                    "• Số tiền: ${CurrencyFormatter.formatVnd(action.amount)}\n" +
                    "• Nội dung: ${action.note}\n" +
                    "• Hạn dự kiến: $dueStr$extraHint"
                val ms = elapsedMs(tStartNs)
                val badge = "Action Agent · ${formatMs(ms)} · Tạo sổ nợ"
                appendAndReturnAction(userId, cleanInput, nowMs, reply, badge, NlpIntent.LOG_EXPENSE, Category.KHAC, ms)
            }

            is ChatAction.QueryDebts -> {
                val allDebts = financeRepository.getDebtsOnce(userId)
                val openLend = allDebts.filter { !it.isSettled && it.type == DebtType.LEND }
                val openBorrow = allDebts.filter { !it.isSettled && it.type == DebtType.BORROW }
                val reply = if (openLend.isEmpty() && openBorrow.isEmpty()) {
                    "Sổ nợ đang hoàn toàn sạch sẽ! Hiện không có khoản cho vay hay đi vay nào đang mở."
                } else {
                    val sb = StringBuilder("📒 Tổng hợp Sổ nợ đang mở (dữ liệu thật):\n")
                    if (openLend.isNotEmpty()) {
                        val totalLend = openLend.sumOf { it.amount }
                        sb.append("\n• Họ nợ mình (${openLend.size} khoản · ${CurrencyFormatter.formatVnd(totalLend)}):")
                        openLend.take(5).forEach { d ->
                            sb.append("\n  – ${d.personName}: ${CurrencyFormatter.formatVnd(d.amount)} (${d.note.ifBlank { "Cho vay" }})")
                        }
                    }
                    if (openBorrow.isNotEmpty()) {
                        val totalBorrow = openBorrow.sumOf { it.amount }
                        sb.append("\n\n• Mình nợ họ (${openBorrow.size} khoản · ${CurrencyFormatter.formatVnd(totalBorrow)}):")
                        openBorrow.take(5).forEach { d ->
                            sb.append("\n  – ${d.personName}: ${CurrencyFormatter.formatVnd(d.amount)} (${d.note.ifBlank { "Đi vay" }})")
                        }
                    }
                    sb.append("\n\nVào Sổ & Mục → Sổ nợ để mở mã VietQR thu tiền hoặc bấm tất toán nhé!")
                    sb.toString()
                }
                val ms = elapsedMs(tStartNs)
                val badge = "Action Agent · ${formatMs(ms)} · Sổ nợ SQL"
                appendAndReturnAction(userId, cleanInput, nowMs, reply, badge, NlpIntent.QUERY_SUMMARY, Category.KHAC, ms)
            }

            is ChatAction.SetBudget -> {
                financeRepository.upsertBudget(
                    userId = userId,
                    category = action.category,
                    limitAmount = action.limitAmount,
                    yearMonth = action.yearMonth,
                )
                val spent = financeRepository.sumByCategoryAndBounds(
                    userId = userId,
                    type = TransactionType.EXPENSE,
                    category = action.category,
                    bounds = DateTimeUtils.monthBounds(action.yearMonth),
                )
                val pct = if (action.limitAmount > 0L) ((spent * 100L) / action.limitAmount).toInt() else 0
                val intro = when (persona) {
                    AiPersona.EXPERT -> "Đã thiết lập hạn mức Ngân sách:"
                    AiPersona.BESTIE -> "Chốt kèo đặt ngân sách cho bạn rồi nha:"
                    AiPersona.STRICT_COACH -> "Đã khóa trần Ngân sách — nhớ tuân thủ nghiêm túc:"
                }
                val reply = "$intro\n" +
                    "• Danh mục: ${action.category.displayName}\n" +
                    "• Hạn mức ${action.yearMonth.displayLabel()}: ${CurrencyFormatter.formatVnd(action.limitAmount)}\n" +
                    "• Hiện đã chi: ${CurrencyFormatter.formatVnd(spent)} ($pct%)"
                val ms = elapsedMs(tStartNs)
                val badge = "Action Agent · ${formatMs(ms)} · Đặt ngân sách"
                appendAndReturnAction(userId, cleanInput, nowMs, reply, badge, NlpIntent.LOG_EXPENSE, action.category, ms)
            }

            is ChatAction.CreateGoal -> {
                val palette = listOf("#0F766E", "#2563EB", "#D97706", "#7C3AED", "#DB2777")
                val colorHex = palette[(action.name.hashCode().and(0x7fffffff)) % palette.size]
                val goal = SavingGoal(
                    name = action.name,
                    targetAmount = action.targetAmount,
                    currentAmount = 0L,
                    deadlineTimestamp = action.deadlineTimestampMs,
                    colorHex = colorHex,
                )
                financeRepository.saveGoal(userId, goal)
                val deadlineLine = if (action.deadlineTimestampMs != null) {
                    val days = ceil((action.deadlineTimestampMs - nowMs).coerceAtLeast(86_400_000L) / 86_400_000.0).toInt()
                    val perDay = ceil(action.targetAmount.toDouble() / days.coerceAtLeast(1)).toLong()
                    "\n• Hạn hoàn thành: ${DateTimeUtils.formatFullDate(action.deadlineTimestampMs)} (còn $days ngày)" +
                        "\n• Tốc độ cần tiết kiệm: ~${CurrencyFormatter.formatVnd(perDay)}/ngày"
                } else {
                    "\n• Hạn hoàn thành: Chưa đặt hạn (có thể chọn trong tab Kế hoạch)"
                }
                val intro = when (persona) {
                    AiPersona.EXPERT -> "Đã tạo Mục tiêu tiết kiệm mới:"
                    AiPersona.BESTIE -> "Tuyệt vời! Mình vừa lập mục tiêu mới cho bạn nè:"
                    AiPersona.STRICT_COACH -> "Mục tiêu đã được chốt — bắt đầu tích lũy ngay từ hôm nay:"
                }
                val reply = "$intro\n" +
                    "• Mục tiêu: ${action.name}\n" +
                    "• Số tiền cần đạt: ${CurrencyFormatter.formatVnd(action.targetAmount)}$deadlineLine\n\n" +
                    "Vào Sổ & Mục → Kế hoạch bấm \"AI Lộ trình\" trên mục tiêu này để xem kế hoạch cắt giảm rút ngắn số ngày về đích!"
                val ms = elapsedMs(tStartNs)
                val badge = "Action Agent · ${formatMs(ms)} · Tạo mục tiêu"
                appendAndReturnAction(userId, cleanInput, nowMs, reply, badge, NlpIntent.LOG_EXPENSE, Category.KHAC, ms)
            }

            is ChatAction.QueryGoals -> {
                val goals = financeRepository.getSavingGoalsOnce(userId)
                val reply = if (goals.isEmpty()) {
                    "Bạn chưa có mục tiêu tiết kiệm nào.\nThử nhắn: \"tạo mục tiêu mua iPad 15tr trong 6 tháng\" để mình lập giúp nhé!"
                } else {
                    val sb = StringBuilder("🎯 Tiến độ Mục tiêu tiết kiệm (${goals.size} mục tiêu):\n")
                    goals.forEachIndexed { idx, g ->
                        val deadline = g.deadlineTimestamp?.let { " · Hạn ${DateTimeUtils.formatFullDate(it)}" } ?: ""
                        sb.append(
                            "\n${idx + 1}. ${g.name} (${g.percentInt}%): " +
                                "${CurrencyFormatter.formatVnd(g.currentAmount)} / ${CurrencyFormatter.formatVnd(g.targetAmount)}$deadline",
                        )
                    }
                    sb.append("\n\nMở Sổ & Mục → Kế hoạch và bấm \"AI Lộ trình\" để xem kế hoạch tiết kiệm chi tiết từng ngày!")
                    sb.toString()
                }
                val ms = elapsedMs(tStartNs)
                val badge = "Action Agent · ${formatMs(ms)} · Mục tiêu SQL"
                appendAndReturnAction(userId, cleanInput, nowMs, reply, badge, NlpIntent.QUERY_SUMMARY, Category.KHAC, ms)
            }

            is ChatAction.CreateRecurring -> {
                val nextCal = Calendar.getInstance().apply {
                    timeInMillis = nowMs
                    when (action.frequency) {
                        RecurringFrequency.DAILY -> add(Calendar.DAY_OF_MONTH, 1)
                        RecurringFrequency.WEEKLY -> add(Calendar.WEEK_OF_YEAR, 1)
                        RecurringFrequency.MONTHLY -> add(Calendar.MONTH, 1)
                        RecurringFrequency.YEARLY -> add(Calendar.YEAR, 1)
                    }
                }
                val rule = RecurringRule(
                    title = action.title,
                    amount = action.amount,
                    type = action.type,
                    category = action.category,
                    frequency = action.frequency,
                    nextRunTimestamp = nextCal.timeInMillis,
                    active = true,
                )
                financeRepository.saveRecurringRule(userId, rule)
                val typeStr = if (action.type == TransactionType.INCOME) "Thu nhập" else "Chi tiêu"
                val reply = "Đã tạo lịch Giao dịch định kỳ mới:\n" +
                    "• Tên lịch: ${action.title}\n" +
                    "• Loại: $typeStr · ${action.category.displayName}\n" +
                    "• Số tiền: ${CurrencyFormatter.formatVnd(action.amount)} (${action.frequency.displayName})\n" +
                    "• Kỳ tiếp theo: ${DateTimeUtils.formatFullDate(nextCal.timeInMillis)}\n\n" +
                    "Quản lý hoặc bật/tắt tại Sổ & Mục → Kế hoạch."
                val ms = elapsedMs(tStartNs)
                val badge = "Action Agent · ${formatMs(ms)} · Tạo định kỳ"
                appendAndReturnAction(userId, cleanInput, nowMs, reply, badge, NlpIntent.LOG_EXPENSE, action.category, ms)
            }

            is ChatAction.TransferWallet -> {
                val wallets = financeRepository.getWalletsOnce(userId)
                val fromWallet = matchWallet(wallets, action.fromHint)
                val toWallet = matchWallet(wallets, action.toHint, excludeId = fromWallet?.id)
                if (fromWallet == null || toWallet == null || fromWallet.id == toWallet.id) {
                    val names = wallets.joinToString(", ") { "\"${it.name}\"" }
                    val reply = "Mình chưa khớp chính xác 2 ví nguồn/đích để chuyển ${CurrencyFormatter.formatVnd(action.amount)}.\n" +
                        "Các ví hiện có của bạn: $names.\n" +
                        "Ví dụ: \"chuyển 1tr từ ngân hàng sang tiền mặt\"."
                    val ms = elapsedMs(tStartNs)
                    val badge = "Action Agent · ${formatMs(ms)} · Chuyển ví"
                    return appendAndReturnAction(userId, cleanInput, nowMs, reply, badge, NlpIntent.LOG_EXPENSE, Category.KHAC, ms)
                }
                val savedTx = financeRepository.saveTransaction(
                    userId = userId,
                    tx = Transaction(
                        amount = action.amount,
                        type = TransactionType.TRANSFER,
                        category = Category.KHAC,
                        note = "Chuyển từ ${fromWallet.name} sang ${toWallet.name}",
                        timestamp = nowMs,
                        source = TransactionSource.CHAT,
                        walletId = fromWallet.id,
                        toWalletId = toWallet.id,
                    ),
                )
                val reply = "Đã thực hiện Chuyển tiền giữa 2 ví:\n" +
                    "• Số tiền: ${CurrencyFormatter.formatVnd(savedTx.amount)}\n" +
                    "• Từ ví: ${fromWallet.name} → Sang ví: ${toWallet.name}\n" +
                    "• Thời gian: ${DateTimeUtils.formatDateTime(savedTx.timestamp)} (không tính vào chi tiêu tháng)"
                val ms = elapsedMs(tStartNs)
                val badge = "Action Agent · ${formatMs(ms)} · Chuyển ví"
                appendAndReturnAction(
                    userId = userId,
                    cleanInput = cleanInput,
                    nowMs = nowMs,
                    reply = reply,
                    badge = badge,
                    intent = NlpIntent.LOG_EXPENSE,
                    category = Category.KHAC,
                    ms = ms,
                    linkedTx = savedTx,
                )
            }

            is ChatAction.Conversation -> {
                // If Local SLM is loaded, let it freely answer educational/knowledge topics like ChatGPT!
                val isKnowledgeTopic = action.topic !in setOf(
                    ConversationalTopic.GREETING,
                    ConversationalTopic.CAPABILITIES,
                    ConversationalTopic.THANKS,
                )
                if (isKnowledgeTopic && advisorOrchestrator.isLocalSlmReady()) {
                    val advice = advisorOrchestrator.advise(userId, cleanInput, null, nowMs)
                    financeRepository.appendChatMessage(
                        userId = userId,
                        sender = ChatSender.BOT,
                        text = advice.text,
                        metadata = advice.engineBadge,
                        timestamp = nowMs + 1L,
                    )
                    val parsed = VietnameseAmountParser.parse(cleanInput, nowMs)
                    val dummyNlp = HybridNlpResult(
                        parsed = parsed,
                        classification = NlpClassificationResult(
                            intent = NlpIntent.ADVICE_REQUEST,
                            category = Category.KHAC,
                            intentConfidence = 1f,
                            categoryConfidence = 1f,
                            latencyMs = advice.latencyMs.toFloat(),
                            engine = NlpEngineType.KEYWORD_FALLBACK,
                            hasExplicitCategoryMention = false,
                        ),
                    )
                    return ChatProcessingOutcome(dummyNlp, null, advice.text, advice.engineBadge)
                }

                val reply = buildConversationalReply(action.topic, persona)
                val ms = elapsedMs(tStartNs)
                val badge = "Trợ lý FinMate · ${formatMs(ms)} · ${action.topic.label}"
                appendAndReturnAction(userId, cleanInput, nowMs, reply, badge, NlpIntent.ADVICE_REQUEST, Category.KHAC, ms)
            }
        }
    }

    private suspend fun appendAndReturnAction(
        userId: String,
        cleanInput: String,
        nowMs: Long,
        reply: String,
        badge: String,
        intent: NlpIntent,
        category: Category,
        ms: Float,
        linkedTx: Transaction? = null,
    ): ChatProcessingOutcome {
        financeRepository.appendChatMessage(
            userId = userId,
            sender = ChatSender.BOT,
            text = reply,
            linkedTransactionId = linkedTx?.id,
            metadata = badge,
            timestamp = nowMs + 1L,
        )
        val parsed = VietnameseAmountParser.parse(cleanInput, nowMs)
        val result = HybridNlpResult(
            parsed = parsed,
            classification = NlpClassificationResult(
                intent = intent,
                category = category,
                intentConfidence = 1.0f,
                categoryConfidence = 1.0f,
                latencyMs = ms,
                engine = NlpEngineType.KEYWORD_FALLBACK,
                hasExplicitCategoryMention = false,
            ),
        )
        return ChatProcessingOutcome(
            nlpResult = result,
            createdTransaction = linkedTx,
            botReply = reply,
            metadataBadge = badge,
        )
    }

    private fun matchWallet(wallets: List<Wallet>, hint: String, excludeId: String? = null): Wallet? {
        val candidates = wallets.filter { it.id != excludeId }
        if (candidates.isEmpty()) return null
        val hAscii = stripAccents(hint.lowercase(Locale.ROOT)).trim()
        // 1. Direct name substring match
        candidates.firstOrNull { w ->
            val wAscii = stripAccents(w.name.lowercase(Locale.ROOT))
            wAscii.contains(hAscii) || hAscii.contains(wAscii)
        }?.let { return it }
        // 2. Match by semantic wallet type keywords
        val targetType = when {
            hAscii.contains("tien mat") || hAscii.contains("mat") || hAscii.contains("cash") -> WalletType.CASH
            hAscii.contains("ngan hang") || hAscii.contains("bank") || hAscii.contains("vcb") ||
                hAscii.contains("vietcombank") || hAscii.contains("tcb") || hAscii.contains("techcombank") ||
                hAscii.contains("bidv") || hAscii.contains("acb") || hAscii.contains("mb") || hAscii.contains("atm") -> WalletType.BANK
            hAscii.contains("vi dien tu") || hAscii.contains("dien tu") || hAscii.contains("momo") ||
                hAscii.contains("zalopay") || hAscii.contains("vnpay") || hAscii.contains("shopeepay") -> WalletType.E_WALLET
            hAscii.contains("tin dung") || hAscii.contains("credit") || hAscii.contains("visa") -> WalletType.CREDIT
            else -> null
        }
        return targetType?.let { tt -> candidates.firstOrNull { it.type == tt } }
    }

    private fun buildConversationalReply(topic: ConversationalTopic, persona: AiPersona): String = when (topic) {
        ConversationalTopic.GREETING -> when (persona) {
            AiPersona.EXPERT -> "Xin chào! Mình là Trợ lý FinMate. Bạn muốn ghi chi tiêu, tạo sổ nợ/ngân sách/mục tiêu hay xem phân tích tài chính tháng này?"
            AiPersona.BESTIE -> "Hí bạn ơi! Hôm nay tiêu pha gì kể mình nghe đi — ghi sổ, tạo sổ nợ, đặt ngân sách hay tâm sự chuyện tiết kiệm mình cân tất nha!"
            AiPersona.STRICT_COACH -> "Chào bạn! Sẵn sàng siết chặt kỷ luật tài chính hôm nay chưa? Nhắn ngay khoản vừa chi hoặc gõ \"AI Tư vấn\" để mình kiểm tra sổ!"
        }
        ConversationalTopic.THANKS -> when (persona) {
            AiPersona.EXPERT -> "Rất vui được hỗ trợ bạn! Duy trì thói quen ghi chép đều đặn mỗi ngày sẽ giúp kiểm soát tài chính cực tốt."
            AiPersona.BESTIE -> "Không có chi nha! Cứ tiêu gì hay cần tạo mục tiêu/sổ nợ là hú mình liền nhé."
            AiPersona.STRICT_COACH -> "Tốt! Nhớ giữ kỷ luật đừng vung tay quá trán là mình vui rồi!"
        }
        ConversationalTopic.CAPABILITIES -> """
            Mình là Trợ lý FinMate — bạn có thể ra lệnh trực tiếp bằng tiếng Việt tự nhiên:

            1. Ghi nhanh Thu / Chi (TextCNN <10 ms):
               • "sáng ăn bún bò 45k", "đổ xăng 60k", "nhận lương 12tr5"
            2. Tự tạo Sổ nợ & Kiểm tra nợ:
               • "cho Minh Khôi vay 200k tiền lẩu"
               • "mình nợ Ngọc Anh 55k trà sữa"
               • "ai đang nợ mình?"
            3. Tự đặt Ngân sách & Mục tiêu tiết kiệm:
               • "đặt ngân sách ăn uống 2tr"
               • "tạo mục tiêu mua iPad 15tr trong 6 tháng"
               • "xem mục tiêu tiết kiệm"
            4. Tự tạo Lịch định kỳ & Chuyển tiền giữa 2 ví:
               • "tạo lịch định kỳ tiền trọ 2tr5 hàng tháng"
               • "chuyển 1tr từ ngân hàng sang tiền mặt"
            5. Hỏi thống kê SQL & Tư vấn tài chính:
               • "tháng này ăn uống hết bao nhiêu?"
               • "tháng này tôi tiêu hoang mục nào?"
               • "quy tắc 50/30/20 là gì?"
        """.trimIndent()
        ConversationalTopic.KNOWLEDGE_50_30_20 -> """
            📐 Quy tắc quản lý tài chính 50 / 30 / 20:
            • 50% — Nhu cầu Thiết yếu: tiền trọ, điện nước, ăn uống cơ bản, đi lại, học phí.
            • 30% — Mong muốn & Giải trí: cà phê/trà sữa, mua sắm, xem phim, du lịch.
            • 20% — Tiết kiệm & Trả nợ: quỹ dự phòng khẩn cấp, mục tiêu dài hạn, đầu tư.

            Mẹo áp dụng ngay trên FinMate:
            1. Nhắn "đặt ngân sách ăn uống ..." để khóa trần nhóm 50%/30%.
            2. Nhắn "tạo mục tiêu quỹ dự phòng ..." để tự động tách ngay 20% mỗi khi nhận lương!
        """.trimIndent()
        ConversationalTopic.KNOWLEDGE_EMERGENCY_FUND -> """
            🛡️ Quỹ dự phòng khẩn cấp (Emergency Fund):
            • Mục đích: bảo vệ bạn khi ốm đau, hỏng xe, mất thu nhập đột xuất mà không phải đi vay nóng.
            • Quy mô chuẩn: bằng 3 đến 6 tháng chi phí sinh hoạt tối thiểu (với sinh viên có thể bắt đầu từ mốc 3–5 triệu).
            • Nguyên tắc: để riêng ở ví/tài khoản thanh khoản nhanh, chỉ rút khi thật sự khẩn cấp.

            Muốn tạo ngay không? Nhắn: "tạo mục tiêu quỹ dự phòng 5tr trong 6 tháng"!
        """.trimIndent()
        ConversationalTopic.KNOWLEDGE_COMPOUND -> """
            📈 Sức mạnh của Lãi kép (Compound Interest):
            • Lãi kép là khi tiền lãi của kỳ trước tiếp tục sinh lãi ở kỳ sau (công thức A = P × (1 + r)^n).
            • Ví dụ: chỉ cần trích 1 triệu/tháng đều đặn ở mức sinh lời ~8%/năm, sau 10 năm bạn có ~183 triệu (gốc chỉ 120 triệu — lãi kép tạo thêm 63 triệu!).
            • Bước đầu an toàn cho người mới: xây xong Quỹ dự phòng 3 tháng trước → sau đó mới phân bổ dần vào tiết kiệm kỳ hạn hoặc chứng chỉ quỹ ETF.
        """.trimIndent()
        ConversationalTopic.KNOWLEDGE_DEBT_STRATEGY -> """
            🎯 2 Chiến lược trả nợ phổ biến nhất:
            1. Quả cầu tuyết (Debt Snowball): ưu tiên trả dứt điểm khoản nợ NHỎ NHẤT trước để tạo cảm giác chiến thắng & động lực tâm lý.
            2. Tuyết lở (Debt Avalanche): ưu tiên trả khoản có LÃI SUẤT CAO NHẤT trước để tiết kiệm tối đa tiền lãi.

            Nhắn "ai đang nợ mình?" hoặc vào Sổ & Mục → Sổ nợ để kiểm tra các khoản đang mở nhé!
        """.trimIndent()
        ConversationalTopic.KNOWLEDGE_SAVING_TIPS -> """
            💡 4 Mẹo tiết kiệm cực hiệu quả dễ áp dụng ngay:
            1. Trả cho mình trước (Pay Yourself First): vừa nhận lương/trợ cấp là nạp ngay 15–20% vào Mục tiêu tiết kiệm trước khi tiêu.
            2. Bịt "Latte Factor": kiểm tra thẻ Radar Hành vi trên Tổng quan xem cà phê, trà sữa, săn sale nhỏ đang rò rỉ bao nhiêu triệu/năm.
            3. Quy tắc chờ 48 giờ: trước khi chốt đơn mua sắm không thiết yếu trên 200k, để trong giỏ 2 ngày rồi mới quyết định.
            4. Thử thách Ngày 0 Đồng: đặt mục tiêu ít nhất 2–3 ngày/tuần không phát sinh chi tiêu ngoài thiết yếu!
        """.trimIndent()
    }

    // ==================== CLASSIC TRANSACTION LOGGING ====================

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
                "Bạn thử nhắn kèm số tiền nhé, ví dụ: \"${nlp.parsed.cleanNote} 45k\" hoặc \"nhận lương 10tr\" — hoặc gõ \"bạn làm được gì?\" để xem các lệnh tạo sổ nợ, ngân sách, mục tiêu."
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
        val msStr = formatMs(latencyMs)
        val pct = (confidence * 100f).toInt().coerceIn(0, 100)
        val personalTag = if (isPersonalized) " · Tự học" else ""
        return when (engine) {
            NlpEngineType.TFLITE -> "${engine.shortLabel}$personalTag · $msStr · $pct% · ${intent.displayName}"
            NlpEngineType.KEYWORD_FALLBACK -> "${engine.shortLabel}$personalTag · $msStr · ${intent.displayName}"
        }
    }

    private fun elapsedMs(tStartNs: Long): Float =
        ((System.nanoTime() - tStartNs) / 1_000_000f).coerceAtLeast(0.1f)

    private fun formatMs(ms: Float): String =
        String.format(Locale.US, "%.1f ms", ms.coerceAtLeast(0.1f))

    private fun stripAccents(input: String): String {
        val replaced = input.replace('đ', 'd').replace('Đ', 'D')
        val decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD)
        return decomposed.replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
    }
}
