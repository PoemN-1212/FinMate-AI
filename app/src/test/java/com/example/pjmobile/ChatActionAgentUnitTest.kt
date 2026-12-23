package com.example.pjmobile

import com.example.pjmobile.ai.nlp.ChatAction
import com.example.pjmobile.ai.nlp.ChatActionParser
import com.example.pjmobile.ai.nlp.ConversationalTopic
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.DebtType
import com.example.pjmobile.domain.model.RecurringFrequency
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.util.DateTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatActionAgentUnitTest {

    private val nowMs = 1_798_000_000_000L // Dec 2026 reference

    @Test
    fun parseCreateDebt_lendAndBorrowAndQuery() {
        val lend1 = ChatActionParser.parse("cho Minh Khôi vay 200k tiền lẩu", nowMs) as? ChatAction.CreateDebt
        assertNotNull(lend1)
        assertEquals(DebtType.LEND, lend1!!.type)
        assertEquals("Minh Khôi", lend1.personName)
        assertEquals(200_000L, lend1.amount)
        assertTrue(lend1.note.contains("lẩu", ignoreCase = true))

        val lend2 = ChatActionParser.parse("Hoàng Nam nợ mình 150k tiền cơm", nowMs) as? ChatAction.CreateDebt
        assertNotNull(lend2)
        assertEquals(DebtType.LEND, lend2!!.type)
        assertEquals("Hoàng Nam", lend2.personName)
        assertEquals(150_000L, lend2.amount)

        val borrow1 = ChatActionParser.parse("mình nợ Ngọc Anh 55k trà sữa", nowMs) as? ChatAction.CreateDebt
        assertNotNull(borrow1)
        assertEquals(DebtType.BORROW, borrow1!!.type)
        assertEquals("Ngọc Anh", borrow1.personName)
        assertEquals(55_000L, borrow1.amount)

        val borrow2 = ChatActionParser.parse("mượn Tuấn 1tr2 đóng học phí", nowMs) as? ChatAction.CreateDebt
        assertNotNull(borrow2)
        assertEquals(DebtType.BORROW, borrow2!!.type)
        assertEquals("Tuấn", borrow2.personName)
        assertEquals(1_200_000L, borrow2.amount)
        assertTrue(borrow2.note.contains("học phí", ignoreCase = true))

        val query1 = ChatActionParser.parse("ai đang nợ mình?", nowMs)
        assertTrue(query1 is ChatAction.QueryDebts)
        val query2 = ChatActionParser.parse("xem sổ nợ", nowMs)
        assertTrue(query2 is ChatAction.QueryDebts)
    }

    @Test
    fun parseSetBudget_currentAndNextMonth() {
        val b1 = ChatActionParser.parse("đặt ngân sách ăn uống 2tr", nowMs) as? ChatAction.SetBudget
        assertNotNull(b1)
        assertEquals(Category.AN_UONG, b1!!.category)
        assertEquals(2_000_000L, b1.limitAmount)
        assertEquals(DateTimeUtils.currentYearMonth(nowMs), b1.yearMonth)

        val b2 = ChatActionParser.parse("tạo hạn mức mua sắm 800k tháng sau", nowMs) as? ChatAction.SetBudget
        assertNotNull(b2)
        assertEquals(Category.MUA_SAM, b2!!.category)
        assertEquals(800_000L, b2.limitAmount)
        assertEquals(DateTimeUtils.currentYearMonth(nowMs).plusMonths(1), b2.yearMonth)
    }

    @Test
    fun parseCreateAndQueryGoal_withDeadline() {
        val g1 = ChatActionParser.parse("tạo mục tiêu mua iPad 15tr trong 6 tháng", nowMs) as? ChatAction.CreateGoal
        assertNotNull(g1)
        assertEquals(15_000_000L, g1!!.targetAmount)
        assertTrue(g1.name.contains("iPad", ignoreCase = true))
        assertNotNull(g1.deadlineTimestampMs)
        assertTrue(g1.deadlineTimestampMs!! > nowMs + 150L * 86_400_000L)

        val q = ChatActionParser.parse("xem mục tiêu tiết kiệm", nowMs)
        assertTrue(q is ChatAction.QueryGoals)
    }

    @Test
    fun parseCreateRecurring_expenseAndIncome() {
        val r1 = ChatActionParser.parse("tạo lịch định kỳ tiền trọ 2tr5 hàng tháng", nowMs) as? ChatAction.CreateRecurring
        assertNotNull(r1)
        assertEquals(TransactionType.EXPENSE, r1!!.type)
        assertEquals(Category.HOA_DON, r1.category)
        assertEquals(2_500_000L, r1.amount)
        assertEquals(RecurringFrequency.MONTHLY, r1.frequency)

        val r2 = ChatActionParser.parse("lịch định kỳ lương thực tập 8tr5 hàng tháng", nowMs) as? ChatAction.CreateRecurring
        assertNotNull(r2)
        assertEquals(TransactionType.INCOME, r2!!.type)
        assertEquals(Category.THU_NHAP, r2.category)
        assertEquals(8_500_000L, r2.amount)
    }

    @Test
    fun parseTransferWallet_extractsAmountAndEndpoints() {
        val t1 = ChatActionParser.parse("chuyển 1tr từ ngân hàng sang tiền mặt", nowMs) as? ChatAction.TransferWallet
        assertNotNull(t1)
        assertEquals(1_000_000L, t1!!.amount)
        assertTrue(t1.fromHint.contains("ngân hàng", ignoreCase = true))
        assertTrue(t1.toHint.contains("tiền mặt", ignoreCase = true))

        val t2 = ChatActionParser.parse("nạp 500k từ ngân hàng vào momo", nowMs) as? ChatAction.TransferWallet
        assertNotNull(t2)
        assertEquals(500_000L, t2!!.amount)
        assertTrue(t2.toHint.contains("momo", ignoreCase = true))
    }

    @Test
    fun parseConversation_andStrictNegativeGuardsForNormalTransactions() {
        val greet = ChatActionParser.parse("xin chào", nowMs) as? ChatAction.Conversation
        assertEquals(ConversationalTopic.GREETING, greet?.topic)

        val help = ChatActionParser.parse("bạn làm được gì?", nowMs) as? ChatAction.Conversation
        assertEquals(ConversationalTopic.CAPABILITIES, help?.topic)

        val k1 = ChatActionParser.parse("quy tắc 50/30/20 là gì?", nowMs) as? ChatAction.Conversation
        assertEquals(ConversationalTopic.KNOWLEDGE_50_30_20, k1?.topic)

        val k2 = ChatActionParser.parse("quỹ dự phòng khẩn cấp là gì?", nowMs) as? ChatAction.Conversation
        assertEquals(ConversationalTopic.KNOWLEDGE_EMERGENCY_FUND, k2?.topic)

        // Strict negative guards: regular expenses, summaries & personalized advice MUST pass through to TextCNN/RAG!
        assertNull(ChatActionParser.parse("sáng ăn bún bò 45k", nowMs))
        assertNull(ChatActionParser.parse("chuyển khoản tiền nhà 3tr5", nowMs))
        assertNull(ChatActionParser.parse("trả tiền điện nước 500k", nowMs))
        assertNull(ChatActionParser.parse("nhận lương 12tr5", nowMs))
        assertNull(ChatActionParser.parse("tháng này ăn uống hết bao nhiêu?", nowMs))
        assertNull(ChatActionParser.parse("tháng này tôi tiêu hoang mục nào? lập kế hoạch tiết kiệm với 800k còn lại", nowMs))
    }
}
