package com.example.pjmobile.ai.nlp

import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.DebtType
import com.example.pjmobile.domain.model.RecurringFrequency
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.YearMonthKey
import com.example.pjmobile.domain.util.DateTimeUtils
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale

enum class ConversationalTopic(val label: String) {
    GREETING("Chào hỏi"),
    CAPABILITIES("Hướng dẫn lệnh"),
    THANKS("Phản hồi"),
    KNOWLEDGE_50_30_20("Quy tắc 50/30/20"),
    KNOWLEDGE_EMERGENCY_FUND("Quỹ dự phòng"),
    KNOWLEDGE_COMPOUND("Lãi kép & Đầu tư"),
    KNOWLEDGE_DEBT_STRATEGY("Chiến lược trả nợ"),
    KNOWLEDGE_SAVING_TIPS("Mẹo tiết kiệm"),
}

sealed interface ChatAction {
    data class CreateDebt(
        val personName: String,
        val amount: Long,
        val type: DebtType,
        val note: String,
        val dueDateMs: Long?,
    ) : ChatAction

    data object QueryDebts : ChatAction

    data class SetBudget(
        val category: Category,
        val limitAmount: Long,
        val yearMonth: YearMonthKey,
    ) : ChatAction

    data class CreateGoal(
        val name: String,
        val targetAmount: Long,
        val deadlineTimestampMs: Long?,
    ) : ChatAction

    data object QueryGoals : ChatAction

    data class CreateRecurring(
        val title: String,
        val amount: Long,
        val type: TransactionType,
        val category: Category,
        val frequency: RecurringFrequency,
    ) : ChatAction

    data class TransferWallet(
        val amount: Long,
        val fromHint: String,
        val toHint: String,
        val note: String,
    ) : ChatAction

    data class Conversation(
        val topic: ConversationalTopic,
    ) : ChatAction
}

/**
 * 100% Offline Agentic Action Parser for FinMate Chat.
 * Detects structured creation/query commands (Debt, Budget, Saving Goal, Recurring Rule,
 * Wallet Transfer, and Conversational Knowledge) with strict guards so regular expenses/incomes
 * still route cleanly to `TextCNN .tflite`.
 */
object ChatActionParser {

    private val fallbackClassifier = KeywordFallbackClassifier()

    private val DURATION_REGEX = Regex(
        """(?i)(?:trong|hạn|sau)?\s*(\d{1,3})\s*(ngày|ngay|tuần|tuan|tháng|thang|năm|nam)(?!\w)""",
    )

    private val TRANSFER_REGEX = Regex(
        """(?i)(?:chuyển|chuyen|rút|rut|nạp|nap|đổi|doi)(?:\s+tiền|\s+tien)?.*?\s+(?:từ|tu)\s+(.+?)\s+(?:sang|qua|vào|vao|ra|tới|toi)\s+(.+)""",
    )

    private val LEND_CHO_VAY_REGEX = Regex(
        """(?i)(?:tạo\s+sổ\s+nợ|tao\s+so\s+no|ghi\s+nợ|ghi\s+no|thêm\s+nợ|them\s+no)?\s*(?:mình\s+|tôi\s+|toi\s+|em\s+)?(?:cho|ứng\s+tiền\s+cho|ung\s+tien\s+cho|ứng\s+cho|ung\s+cho)\s+(.+?)\s+(?:vay|mượn|muon)\s+(.+)""",
    )

    private val LEND_UNG_TIEN_REGEX = Regex(
        """(?i)(?:mình\s+|tôi\s+|toi\s+)?(?:ứng\s+tiền\s+cho|ung\s+tien\s+cho|ứng\s+cho|ung\s+cho)\s+(.+)""",
    )

    private val LEND_PERSON_OWES_ME_REGEX = Regex(
        """(?i)(?:tạo\s+sổ\s+nợ|tao\s+so\s+no|ghi\s+nợ|ghi\s+no)?\s*(.+?)\s+(?:đang\s+|dang\s+)?(?:nợ|no)\s+(?:mình|minh|tôi|toi|em|tao)\s+(.+)""",
    )

    private val BORROW_I_OWE_REGEX = Regex(
        """(?i)(?:tạo\s+sổ\s+nợ|tao\s+so\s+no|ghi\s+nợ|ghi\s+no|thêm\s+nợ|them\s+no)?\s*(?:mình|minh|tôi|toi|em|tao)?\s*(?:đang\s+|dang\s+|đi\s+|di\s+)?(?:nợ|no|vay|mượn|muon)\s+(?:của\s+|cua\s+)?(.+)""",
    )

    private val EXPLICIT_SO_NO_REGEX = Regex(
        """(?i)(?:tạo|tao|thêm|them|ghi|lập|lap)\s+(?:sổ\s+nợ|so\s+no|khoản\s+nợ|khoan\s+no|phiếu\s+nợ|phieu\s+no)\s+(.+)""",
    )

    fun parse(rawText: String, nowMs: Long = System.currentTimeMillis()): ChatAction? {
        val text = rawText.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase(Locale.forLanguageTag("vi-VN"))
        val ascii = stripAccents(lower)
        val parsed = VietnameseAmountParser.parse(text, nowMs)
        val amount = parsed.amount

        // 1. Wallet Transfer (strictly requires "từ <A> sang/qua/vào/ra <B>" + amount)
        parseTransfer(text, amount)?.let { return it }

        // 2. Debt Queries (before CreateDebt when no amount is provided)
        if (amount == null && isDebtQuery(ascii)) {
            return ChatAction.QueryDebts
        }

        // 3. Create Debt / Loan (LEND or BORROW)
        parseCreateDebt(text, lower, ascii, amount, nowMs)?.let { return it }

        // 4. Create / Update Monthly Budget
        parseSetBudget(text, lower, ascii, amount, nowMs)?.let { return it }

        // 5. Query Saving Goals (no amount + query wording)
        if (amount == null && isGoalQuery(ascii)) {
            return ChatAction.QueryGoals
        }

        // 6. Create Saving Goal (requires explicit goal trigger + target amount)
        parseCreateGoal(text, lower, ascii, amount, nowMs)?.let { return it }

        // 7. Create Recurring Rule
        parseCreateRecurring(text, lower, ascii, amount)?.let { return it }

        // 8. Friendly Small-Talk & Financial Knowledge (strictly no amount, not personal summary)
        if (amount == null) {
            parseConversation(ascii)?.let { return it }
        }

        return null
    }

    // ==================== 1. WALLET TRANSFER ====================

    private fun parseTransfer(text: String, amount: Long?): ChatAction.TransferWallet? {
        if (amount == null || amount <= 0L) return null
        val match = TRANSFER_REGEX.find(text) ?: return null
        val fromRaw = cleanAmountFromText(match.groupValues[1]).trim()
        val toRaw = cleanAmountFromText(match.groupValues[2]).trim()
        if (fromRaw.isBlank() || toRaw.isBlank()) return null
        val fromHint = fromRaw.replace(Regex("""(?i)^(ví|vi|tài khoản|tai khoan|tk)\s+"""), "").trim()
        val toHint = toRaw.replace(Regex("""(?i)^(ví|vi|tài khoản|tai khoan|tk)\s+"""), "").trim()
        if (fromHint.isBlank() || toHint.isBlank()) return null
        return ChatAction.TransferWallet(
            amount = amount,
            fromHint = fromHint,
            toHint = toHint,
            note = "Chuyển từ $fromHint sang $toHint",
        )
    }

    // ==================== 2 & 3. DEBT / LOAN ====================

    private fun isDebtQuery(ascii: String): Boolean {
        val triggers = listOf(
            "ai dang no", "ai no minh", "ai no toi", "ai no em", "co ai no",
            "minh dang no ai", "toi dang no ai", "minh no ai", "toi no ai",
            "xem so no", "kiem tra so no", "so no cua toi", "so no cua minh",
            "danh sach no", "tong no", "khoan no dang mo", "ai chua tra tien",
        )
        return triggers.any { ascii.contains(it) }
    }

    private fun parseCreateDebt(
        text: String,
        lower: String,
        ascii: String,
        amount: Long?,
        nowMs: Long,
    ): ChatAction.CreateDebt? {
        if (amount == null || amount <= 0L) return null
        // Avoid catching advice/strategy questions or normal rent/bill expenses
        if (ascii.contains("cach tra no") || ascii.contains("ngan sach") || ascii.contains("muc tieu")) return null
        if (ascii.contains("dinh ky") || ascii.contains("hang thang")) return null

        val dueDateMs = extractFutureDeadlineMs(text, nowMs) ?: (nowMs + 7L * 86_400_000L)

        // Pattern A: "cho <Name> vay/mượn <amount> [note]"
        LEND_CHO_VAY_REGEX.find(text)?.let { m ->
            val person = cleanPersonName(m.groupValues[1])
            if (person.isNotBlank()) {
                val note = extractPostAmountNote(m.groupValues[2]).ifBlank { "Cho $person vay" }
                return ChatAction.CreateDebt(person, amount, DebtType.LEND, note, dueDateMs)
            }
        }

        // Pattern B: "<Name> nợ mình <amount> [note]"
        LEND_PERSON_OWES_ME_REGEX.find(text)?.let { m ->
            val rawPerson = m.groupValues[1]
            val pAscii = stripAccents(rawPerson.lowercase(Locale.ROOT))
            if (!pAscii.contains("minh") && !pAscii.contains("toi")) {
                val person = cleanPersonName(rawPerson)
                if (person.isNotBlank()) {
                    val note = extractPostAmountNote(m.groupValues[2]).ifBlank { "$person nợ mình" }
                    return ChatAction.CreateDebt(person, amount, DebtType.LEND, note, dueDateMs)
                }
            }
        }

        // Pattern C: "ứng tiền cho <Name> <amount> [note]"
        LEND_UNG_TIEN_REGEX.find(text)?.let { m ->
            val (person, note) = splitPersonAndNoteAroundAmount(m.groupValues[1])
            if (person.isNotBlank()) {
                return ChatAction.CreateDebt(person, amount, DebtType.LEND, note.ifBlank { "Ứng tiền cho $person" }, dueDateMs)
            }
        }

        // Pattern D: "mình nợ / vay / mượn <Name> <amount> [note]"
        val hasBorrowCue = Regex("""(?i)(?:^|\s)(?:mình\s+nợ|minh\s+no|tôi\s+nợ|toi\s+no|đi\s+vay|di\s+vay|vay\s+|mượn\s+|muon\s+)""").containsMatchIn(lower)
        if (hasBorrowCue && !ascii.contains("cho ") && !ascii.contains("tra no")) {
            BORROW_I_OWE_REGEX.find(text)?.let { m ->
                val (person, note) = splitPersonAndNoteAroundAmount(m.groupValues[1])
                if (person.isNotBlank()) {
                    return ChatAction.CreateDebt(person, amount, DebtType.BORROW, note.ifBlank { "Vay/nợ $person" }, dueDateMs)
                }
            }
        }

        // Pattern E: Explicit "tạo sổ nợ <Name> <amount> [note]" (default LEND unless says "mình nợ"/"đi vay")
        EXPLICIT_SO_NO_REGEX.find(text)?.let { m ->
            val tail = m.groupValues[1]
            val tailAscii = stripAccents(tail.lowercase(Locale.ROOT))
            val debtType = if (tailAscii.contains("minh no") || tailAscii.contains("toi no") || tailAscii.contains("di vay")) {
                DebtType.BORROW
            } else {
                DebtType.LEND
            }
            val cleanedTail = tail.replace(Regex("""(?i)^(cho\s+|mình\s+nợ\s+|minh\s+no\s+|tôi\s+nợ\s+|toi\s+no\s+|đi\s+vay\s+|di\s+vay\s+|cho\s+vay\s+)"""), "")
            val (person, note) = splitPersonAndNoteAroundAmount(cleanedTail)
            if (person.isNotBlank()) {
                val defaultNote = if (debtType == DebtType.LEND) "Cho $person vay" else "Nợ $person"
                return ChatAction.CreateDebt(person, amount, debtType, note.ifBlank { defaultNote }, dueDateMs)
            }
        }

        return null
    }

    // ==================== 4. SET BUDGET ====================

    private fun parseSetBudget(
        text: String,
        lower: String,
        ascii: String,
        amount: Long?,
        nowMs: Long,
    ): ChatAction.SetBudget? {
        if (amount == null || amount <= 0L) return null
        val hasBudgetWord = ascii.contains("ngan sach") || ascii.contains("han muc") ||
            ascii.contains("gioi han") || ascii.contains("dinh muc")
        if (!hasBudgetWord) return null

        // Do not hijack advice / summary questions mentioning budget (e.g. "làm sao không vượt ngân sách")
        if (ascii.contains("bao nhieu") || ascii.contains("lam sao") || ascii.contains("tu van") ||
            ascii.contains("con lai") || ascii.contains("tiet kiem voi") || ascii.contains("ke hoach")
        ) {
            return null
        }

        val category = detectExplicitCategory(ascii) ?: run {
            val cleaned = cleanAmountFromText(text)
                .replace(Regex("""(?i)(đặt|dat|tạo|tao|thiết lập|thiet lap|cập nhật|cap nhat|sửa|sua|set|ngân sách|ngan sach|hạn mức|han muc|giới hạn|gioi han|định mức|dinh muc|tháng này|thang nay|tháng sau|thang sau|cho|mục|muc)"""), " ")
                .trim()
            if (cleaned.length >= 2) {
                fallbackClassifier.classify(cleaned, amount).category.takeIf { it != Category.THU_NHAP }
            } else {
                null
            }
        } ?: return null

        val targetYm = resolveTargetYearMonth(lower, ascii, nowMs)
        return ChatAction.SetBudget(
            category = category,
            limitAmount = amount,
            yearMonth = targetYm,
        )
    }

    // ==================== 5 & 6. SAVING GOAL ====================

    private fun isGoalQuery(ascii: String): Boolean {
        val triggers = listOf(
            "xem muc tieu", "tien do muc tieu", "muc tieu cua toi", "muc tieu cua minh",
            "muc tieu tiet kiem cua", "muc tieu toi dau", "kiem tra muc tieu", "cac muc tieu",
        )
        return triggers.any { ascii.contains(it) }
    }

    private fun parseCreateGoal(
        text: String,
        lower: String,
        ascii: String,
        amount: Long?,
        nowMs: Long,
    ): ChatAction.CreateGoal? {
        if (amount == null || amount <= 0L) return null
        val hasGoalWord = ascii.contains("muc tieu")
        if (!hasGoalWord) return null
        // Avoid catching advice questions about goals
        if (ascii.contains("bao nhieu") || ascii.contains("lam sao") || ascii.contains("tu van") || ascii.contains("xem ")) {
            return null
        }

        val deadlineMs = extractFutureDeadlineMs(text, nowMs)
        var rawName = text
            .replace(DURATION_REGEX, " ")
            .let { cleanAmountFromText(it) }
            .replace(
                Regex("""(?i)\b(tạo|tao|thêm|them|đặt|dat|lập|lap|mới|moi|mục tiêu|muc tieu|tiết kiệm|tiet kiem|cho tôi|cho toi|cho mình|cho minh|giúp mình|giup minh|giúp tôi|giup toi|là|la|với|voi|khoảng|khoang)\b"""),
                " ",
            )
            .replace(Regex("""[.,!?;:]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (rawName.length < 2) {
            rawName = "Mục tiêu tiết kiệm"
        } else {
            rawName = rawName.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag("vi-VN")) else it.toString() }
        }

        return ChatAction.CreateGoal(
            name = rawName.take(48),
            targetAmount = amount,
            deadlineTimestampMs = deadlineMs,
        )
    }

    // ==================== 7. RECURRING RULE ====================

    private fun parseCreateRecurring(
        text: String,
        lower: String,
        ascii: String,
        amount: Long?,
    ): ChatAction.CreateRecurring? {
        if (amount == null || amount <= 0L) return null
        val hasExplicitRecurring = ascii.contains("dinh ky") || ascii.contains("lich lap") || ascii.contains("tu dong ghi")
        val freq = when {
            ascii.contains("hang ngay") || ascii.contains("moi ngay") -> RecurringFrequency.DAILY
            ascii.contains("hang tuan") || ascii.contains("moi tuan") -> RecurringFrequency.WEEKLY
            ascii.contains("hang nam") || ascii.contains("moi nam") -> RecurringFrequency.YEARLY
            ascii.contains("hang thang") || ascii.contains("moi thang") -> RecurringFrequency.MONTHLY
            hasExplicitRecurring -> RecurringFrequency.MONTHLY
            else -> null
        } ?: return null

        val isIncome = ascii.contains("luong") || ascii.contains("tro cap") || ascii.contains("thu nhap")
        val type = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE
        val cleanedTitle = cleanAmountFromText(text)
            .replace(
                Regex("""(?i)(tạo|tao|thêm|them|đặt|dat|lập|lap|lịch|lich|giao dịch|giao dich|định kỳ|dinh ky|tự động|tu dong|hàng tháng|hang thang|mỗi tháng|moi thang|hàng tuần|hang tuan|mỗi tuần|moi tuan|hàng ngày|hang ngay|mỗi ngày|moi ngay|hàng năm|hang nam|mỗi năm|moi nam)"""),
                " ",
            )
            .replace(Regex("""[.,!?;:]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { if (isIncome) "Thu nhập định kỳ" else "Chi tiêu định kỳ" }
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag("vi-VN")) else it.toString() }

        val category = if (isIncome) {
            Category.THU_NHAP
        } else {
            detectExplicitCategory(ascii)
                ?: fallbackClassifier.classify(cleanedTitle, amount).category.takeIf { it != Category.THU_NHAP }
                ?: Category.HOA_DON
        }

        return ChatAction.CreateRecurring(
            title = cleanedTitle.take(48),
            amount = amount,
            type = type,
            category = category,
            frequency = freq,
        )
    }

    // ==================== 8. CONVERSATION & KNOWLEDGE ====================

    private fun parseConversation(ascii: String): ChatAction.Conversation? {
        val wordCount = ascii.split(Regex("""\s+""")).filter { it.isNotBlank() }.size

        // Capabilities / Help
        if (ascii.contains("lam duoc gi") || ascii.contains("lam duoc nhung gi") ||
            ascii.contains("huong dan") || ascii.contains("cach dung") ||
            ascii.contains("co chuc nang gi") || ascii.contains("ra lenh gi") ||
            ascii == "help" || ascii == "?"
        ) {
            return ChatAction.Conversation(ConversationalTopic.CAPABILITIES)
        }

        // Pure short greeting (<= 5 words, no financial query words)
        val greetingTriggers = listOf("xin chao", "chao ban", "chao finmate", "chao tro ly", "hello", "hi", "hey", "alo", "chao")
        if (wordCount <= 5 && greetingTriggers.any { ascii == it || ascii.startsWith("$it ") }) {
            return ChatAction.Conversation(ConversationalTopic.GREETING)
        }

        // Pure thanks / acknowledgement (<= 6 words)
        val thanksTriggers = listOf("cam on", "thanks", "thank you", "tuyet voi", "gioi qua", "ok cam on", "hay qua")
        if (wordCount <= 6 && thanksTriggers.any { ascii.contains(it) }) {
            return ChatAction.Conversation(ConversationalTopic.THANKS)
        }

        // Financial education / knowledge topics (must NOT be asking personal stats like "tháng này tôi...")
        val isPersonalDiagnosis = ascii.contains("thang nay") || ascii.contains("tuan nay") ||
            ascii.contains("hom nay") || ascii.contains("tieu hoang") || ascii.contains("cua toi") ||
            ascii.contains("cua minh") || ascii.contains("con lai")

        if (!isPersonalDiagnosis) {
            if (ascii.contains("50/30/20") || ascii.contains("50 30 20") || ascii.contains("chia luong") || ascii.contains("phan bo thu nhap")) {
                return ChatAction.Conversation(ConversationalTopic.KNOWLEDGE_50_30_20)
            }
            if (ascii.contains("quy du phong") || ascii.contains("quy khan cap")) {
                return ChatAction.Conversation(ConversationalTopic.KNOWLEDGE_EMERGENCY_FUND)
            }
            if (ascii.contains("lai kep") || ascii.contains("compound") || ascii.contains("dau tu cho nguoi moi")) {
                return ChatAction.Conversation(ConversationalTopic.KNOWLEDGE_COMPOUND)
            }
            if (ascii.contains("qua cau tuyet") || ascii.contains("snowball") || ascii.contains("avalanche") || ascii.contains("cach tra no")) {
                return ChatAction.Conversation(ConversationalTopic.KNOWLEDGE_DEBT_STRATEGY)
            }
            if (ascii.contains("meo tiet kiem") || ascii.contains("cach tiet kiem") || ascii.contains("tiet kiem cho sinh vien")) {
                return ChatAction.Conversation(ConversationalTopic.KNOWLEDGE_SAVING_TIPS)
            }
        }

        return null
    }

    // ==================== HELPERS ====================

    private fun detectExplicitCategory(ascii: String): Category? = when {
        ascii.contains("an uong") || ascii.contains("tien an") || ascii.contains("do an") || ascii.contains("ca phe") || ascii.contains("tra sua") -> Category.AN_UONG
        ascii.contains("di chuyen") || ascii.contains("di lai") || ascii.contains("xang") || ascii.contains("grab") -> Category.DI_CHUYEN
        ascii.contains("mua sam") || ascii.contains("shopping") || ascii.contains("quan ao") || ascii.contains("shopee") -> Category.MUA_SAM
        ascii.contains("hoa don") || ascii.contains("tien dien") || ascii.contains("tien nha") || ascii.contains("tien tro") || ascii.contains("wifi") || ascii.contains("mang") || ascii.contains("4g") -> Category.HOA_DON
        ascii.contains("giai tri") || ascii.contains("xem phim") || ascii.contains("di choi") || ascii.contains("game") || ascii.contains("du lich") -> Category.GIAI_TRI
        ascii.contains("hoc tap") || ascii.contains("hoc phi") || ascii.contains("sach") || ascii.contains("khoa hoc") -> Category.HOC_TAP
        ascii.contains("suc khoe") || ascii.contains("thuoc") || ascii.contains("kham benh") || ascii.contains("gym") -> Category.SUC_KHOE
        ascii.contains("khac") -> Category.KHAC
        else -> null
    }

    private fun resolveTargetYearMonth(lower: String, ascii: String, nowMs: Long): YearMonthKey {
        val cur = DateTimeUtils.currentYearMonth(nowMs)
        if (ascii.contains("thang sau") || ascii.contains("thang toi")) return cur.plusMonths(1)
        val mMatch = Regex("""thang\s+(\d{1,2})\b""").find(ascii)
        if (mMatch != null) {
            val m = mMatch.groupValues[1].toIntOrNull()
            if (m != null && m in 1..12) return YearMonthKey(cur.year, m)
        }
        return cur
    }

    private fun extractFutureDeadlineMs(text: String, nowMs: Long): Long? {
        val m = DURATION_REGEX.find(text) ?: return null
        val n = m.groupValues[1].toIntOrNull()?.coerceIn(1, 365) ?: return null
        val unit = stripAccents(m.groupValues[2].lowercase(Locale.ROOT))
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        when {
            unit.startsWith("ngay") -> cal.add(Calendar.DAY_OF_YEAR, n)
            unit.startsWith("tuan") -> cal.add(Calendar.WEEK_OF_YEAR, n)
            unit.startsWith("thang") -> cal.add(Calendar.MONTH, n)
            unit.startsWith("nam") -> cal.add(Calendar.YEAR, n)
            else -> return null
        }
        return cal.timeInMillis
    }

    private fun splitPersonAndNoteAroundAmount(segment: String): Pair<String, String> {
        val amountStartRegex = Regex(
            """(?i)(?<!\w)\d+(?:[.,]\d+)?\s*(?:triệu|trieu|tr|củ|cu|m|k|nghìn|nghin|ngàn|ngan|cành|canh|trăm|tram|xị|xi|vnđ|vnd|đồng|dong|đ)?(?:\s*(?:rưỡi|ruoi|\d{1,3}))?""",
        )
        val match = amountStartRegex.find(segment)
        if (match == null) {
            return cleanPersonName(segment) to ""
        }
        val before = segment.substring(0, match.range.first)
        val after = segment.substring(match.range.last + 1)
        val person = cleanPersonName(before)
        val note = after
            .replace(DURATION_REGEX, " ")
            .replace(Regex("""(?i)^\s*(?:để|de|về|ve|cho|khoản|khoan)?\s*"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag("vi-VN")) else it.toString() }
        return person to note
    }

    private fun extractPostAmountNote(segmentAfterTrigger: String): String {
        val amountStartRegex = Regex(
            """(?i)(?<!\w)\d+(?:[.,]\d+)?\s*(?:triệu|trieu|tr|củ|cu|m|k|nghìn|nghin|ngàn|ngan|cành|canh|trăm|tram|xị|xi|vnđ|vnd|đồng|dong|đ)?(?:\s*(?:rưỡi|ruoi|\d{1,3}))?""",
        )
        val match = amountStartRegex.find(segmentAfterTrigger) ?: return ""
        return segmentAfterTrigger.substring(match.range.last + 1)
            .replace(DURATION_REGEX, " ")
            .replace(Regex("""(?i)^\s*(?:để|de|về|ve|cho|khoản|khoan)?\s*"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag("vi-VN")) else it.toString() }
    }

    private fun cleanPersonName(raw: String): String {
        val cleaned = cleanAmountFromText(raw)
            .replace(
                Regex("""(?i)\b(tạo|tao|thêm|them|ghi|lập|lap|sổ nợ|so no|khoản nợ|khoan no|cho|của|cua|tiền|tien|vay|mượn|muon|nợ|no|ứng|ung)\b"""),
                " ",
            )
            .replace(Regex("""[.,!?;:()"]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .replace(Regex("""(?i)^(?:bạn|ban|anh|chị|chi|em|thằng|thang|con)\s+(?=\S)"""), "")
            .trim()
        if (cleaned.isBlank()) return ""
        return cleaned.split(" ")
            .filter { it.isNotBlank() }
            .take(4)
            .joinToString(" ") { part ->
                part.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag("vi-VN")) else it.toString() }
            }
    }

    private fun cleanAmountFromText(text: String): String {
        return text
            .replace(Regex("""(?i)(?<!\w)\d{1,3}\s*(?:triệu|trieu|tr|củ|cu|m)\s*\d{1,3}(?!\w)"""), " ")
            .replace(Regex("""(?i)(?<!\w)\d{1,3}\s*(?:triệu|trieu|tr|củ|cu)\s*(?:rưỡi|ruoi)(?!\w)"""), " ")
            .replace(Regex("""(?i)(?<!\w)\d{1,5}(?:[.,]\d{1,3})?\s*(?:triệu|trieu|tr|củ|cu|m|k|nghìn|nghin|ngàn|ngan|cành|canh|trăm|tram|xị|xi)(?:\s*\d{1,2})?(?!\w)"""), " ")
            .replace(Regex("""(?i)(?<!\d)\d{1,3}(?:[.,]\d{3})+\s*(?:vnđ|vnd|đồng|dong|đ|d)?(?!\w)"""), " ")
            .replace(Regex("""(?i)(?<!\d)\d{4,10}\s*(?:vnđ|vnd|đồng|dong|đ)?(?!\w)"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun stripAccents(input: String): String {
        val replaced = input.replace('đ', 'd').replace('Đ', 'D')
        val decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD)
        return decomposed.replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
    }
}
