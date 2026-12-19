package com.example.pjmobile

import com.example.pjmobile.ai.nlp.HybridNlpEngine
import com.example.pjmobile.ai.nlp.NlpIntent
import com.example.pjmobile.ai.nlp.PersonalNlpMatcher
import com.example.pjmobile.ai.ocr.ReceiptParser
import com.example.pjmobile.data.remote.ChatMessageSyncDto
import com.example.pjmobile.data.remote.SupabaseClient
import com.example.pjmobile.data.remote.TransactionSyncDto
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.PersonalNlpRule
import com.example.pjmobile.notifications.ReminderScheduler
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class Phase6FeaturesUnitTest {

    // ==================== ON-DEVICE PERSONALIZATION ====================

    @Test
    fun personalNlp_exactAndNoAccentPhraseMatchOverridesDefaultCategory() {
        val rules = listOf(
            PersonalNlpRule(
                normalizedPhrase = PersonalNlpMatcher.extractCanonicalKey("Quán cô Ba"),
                displayPhrase = "Quán cô Ba",
                intent = NlpIntent.LOG_EXPENSE.name,
                category = Category.AN_UONG,
                hitCount = 2,
            ),
            PersonalNlpRule(
                normalizedPhrase = PersonalNlpMatcher.extractCanonicalKey("Đóng quỹ CLB Robotics"),
                displayPhrase = "Đóng quỹ CLB Robotics",
                intent = NlpIntent.LOG_EXPENSE.name,
                category = Category.HOC_TAP,
                hitCount = 1,
            ),
        )
        val engine = HybridNlpEngine(
            personalMatchProvider = { text -> PersonalNlpMatcher.findBestMatch(text, rules) },
        )

        val r1 = engine.analyze("sáng nay quán cô ba 45k")
        assertEquals(NlpIntent.LOG_EXPENSE, r1.classification.intent)
        assertEquals(Category.AN_UONG, r1.classification.category)
        assertTrue(r1.classification.isPersonalized)
        assertEquals("Quán cô Ba", r1.classification.matchedPersonalPhrase)
        assertEquals(45_000L, r1.parsed.amount)

        val r2 = engine.analyze("toi qua ghe quan co ba 55k bang momo")
        assertEquals(Category.AN_UONG, r2.classification.category)
        assertTrue(r2.classification.isPersonalized)

        val r3 = engine.analyze("đóng quỹ clb robotics 120k")
        assertEquals(Category.HOC_TAP, r3.classification.category)
        assertTrue(r3.classification.isPersonalized)
    }

    @Test
    fun personalNlp_doesNotHijackQueryOrAdviceIntents() {
        val rules = listOf(
            PersonalNlpRule(
                normalizedPhrase = PersonalNlpMatcher.extractCanonicalKey("quán cô Ba"),
                displayPhrase = "quán cô Ba",
                intent = NlpIntent.LOG_EXPENSE.name,
                category = Category.AN_UONG,
            ),
        )
        val engine = HybridNlpEngine(
            personalMatchProvider = { text -> PersonalNlpMatcher.findBestMatch(text, rules) },
        )

        val queryRes = engine.analyze("tháng này quán cô ba hết bao nhiêu?")
        assertEquals(NlpIntent.QUERY_SUMMARY, queryRes.classification.intent)
        assertEquals(Category.AN_UONG, queryRes.classification.category)
        assertTrue(queryRes.classification.hasExplicitCategoryMention)

        val adviceRes = engine.analyze("tháng này tôi tiêu hoang mục nào? lập kế hoạch tiết kiệm với 800k")
        assertEquals(NlpIntent.ADVICE_REQUEST, adviceRes.classification.intent)
        assertFalse(adviceRes.classification.isPersonalized)
    }

    // ==================== LINE-ITEM OCR PARSER ====================

    @Test
    fun receiptParser_extractsIndividualLineItemsAndFiltersTotalsAndChange() {
        val receipt = """
            HÓA ĐƠN BÁN LẺ
            BÁCH HÓA XANH - CHI NHÁNH Q.3
            Số 123 Cách Mạng Tháng 8, Q.3, TP.HCM
            MST: 0310471746  Hotline: 1900 1908
            Ngày: 19/12/2026 16:45
            Thịt heo ba rọi           95.000
            Rau cải ngọt 500g         22.000
            2 x Sữa tươi Vinamilk     38.000
            Nước rửa chén Sunlight    30.000
            TỔNG CỘNG                185.000
            TIỀN KHÁCH ĐƯA           500.000
            TIỀN THỪA                315.000
            Cảm ơn quý khách hẹn gặp lại!
        """.trimIndent()

        val parsed = ReceiptParser.parse(receipt, TimeZone.getTimeZone("Asia/Ho_Chi_Minh"))
        assertEquals(185_000L, parsed.totalAmount)
        assertEquals("BÁCH HÓA XANH - CHI NHÁNH Q.3", parsed.merchantName)
        assertEquals(4, parsed.lineItems.size)

        assertEquals("Thịt heo ba rọi", parsed.lineItems[0].name)
        assertEquals(95_000L, parsed.lineItems[0].lineTotal)
        assertEquals(1, parsed.lineItems[0].quantity)

        assertEquals("Rau cải ngọt 500g", parsed.lineItems[1].name)
        assertEquals(22_000L, parsed.lineItems[1].lineTotal)

        assertEquals("Sữa tươi Vinamilk", parsed.lineItems[2].name)
        assertEquals(2, parsed.lineItems[2].quantity)
        assertEquals(38_000L, parsed.lineItems[2].lineTotal)

        assertEquals("Nước rửa chén Sunlight", parsed.lineItems[3].name)
        assertEquals(30_000L, parsed.lineItems[3].lineTotal)
        assertEquals(185_000L, parsed.lineItems.sumOf { it.lineTotal })
    }

    @Test
    fun receiptParser_extractsTwoLineThermalFormatItems() {
        val receipt = """
            PHUC LONG COFFEE & TEA
            Ngày: 20/12/2026 10:15
            Trà sữa ô long nướng size L
            2 x 45.000         90.000
            Bánh mì que pate
            1 x 25.000         25.000
            TỔNG THANH TOÁN   115.000
        """.trimIndent()

        val parsed = ReceiptParser.parse(receipt, TimeZone.getTimeZone("Asia/Ho_Chi_Minh"))
        assertEquals(115_000L, parsed.totalAmount)
        assertEquals(2, parsed.lineItems.size)
        assertEquals("Trà sữa ô long nướng size L", parsed.lineItems[0].name)
        assertEquals(2, parsed.lineItems[0].quantity)
        assertEquals(45_000L, parsed.lineItems[0].unitPrice)
        assertEquals(90_000L, parsed.lineItems[0].lineTotal)
        assertEquals("Bánh mì que pate", parsed.lineItems[1].name)
        assertEquals(25_000L, parsed.lineItems[1].lineTotal)
    }

    // ==================== REMINDER SCHEDULER ====================

    @Test
    fun reminderScheduler_computesDelayCorrectlyForFutureAndPastEveningTimes() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 20, 18, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val sixPm = cal.timeInMillis

        // 20:30 today is 2.5 hours away
        val delaySameDay = ReminderScheduler.computeDelayUntilNextOccurrence(20, 30, false, sixPm)
        assertEquals(2L * 3600_000L + 30L * 60_000L, delaySameDay)

        // 17:00 already passed -> schedules for 17:00 tomorrow (23 hours away)
        val delayNextDay = ReminderScheduler.computeDelayUntilNextOccurrence(17, 0, false, sixPm)
        assertEquals(23L * 3600_000L, delayNextDay)

        // Force next day even if target hour is later today
        val forced = ReminderScheduler.computeDelayUntilNextOccurrence(20, 30, true, sixPm)
        assertEquals(26L * 3600_000L + 30L * 60_000L, forced)
        assertNotNull(forced)
    }

    // ==================== SUPABASE POSTGREST PGRST102 REGRESSION ====================

    @Test
    fun supabaseUpsertSerialization_keepsIdenticalJsonKeysAcrossNullAndNonNullRows() {
        val client = SupabaseClient(accessTokenProvider = { null })
        val chatBatch = listOf(
            ChatMessageSyncDto(
                id = "00000000-0000-4000-8000-000000000001",
                userId = "00000000-0000-4000-8000-000000000099",
                sender = "USER",
                text = "Đổ xăng 60k",
                linkedTransactionId = null,
                metadata = null,
                timestamp = 1797700000000L,
                updatedAt = 1797700000000L,
                deletedAt = null,
            ),
            ChatMessageSyncDto(
                id = "00000000-0000-4000-8000-000000000002",
                userId = "00000000-0000-4000-8000-000000000099",
                sender = "BOT",
                text = "Đã ghi Chi tiêu: 60.000 đ",
                linkedTransactionId = "00000000-0000-4000-8000-000000000055",
                metadata = "TextCNN · 5.5 ms · 97%",
                timestamp = 1797700000001L,
                updatedAt = 1797700000001L,
                deletedAt = null,
            ),
        )
        val chatJson = client.serializeForUpsert(chatBatch)
        val chatArr = JsonParser.parseString(chatJson).asJsonArray
        assertEquals(2, chatArr.size())
        assertEquals(chatArr[0].asJsonObject.keySet(), chatArr[1].asJsonObject.keySet())
        assertTrue(chatArr[0].asJsonObject.has("linked_transaction_id"))
        assertTrue(chatArr[0].asJsonObject.has("metadata"))
        assertTrue(chatArr[0].asJsonObject.has("deleted_at"))

        val txBatch = listOf(
            TransactionSyncDto(
                id = "00000000-0000-4000-8000-000000000011",
                userId = "00000000-0000-4000-8000-000000000099",
                walletId = "00000000-0000-4000-8000-000000000077",
                toWalletId = null,
                amount = 60_000L,
                type = "EXPENSE",
                category = "DI_CHUYEN",
                note = "Đổ xăng",
                timestamp = 1797700000000L,
                source = "CHAT",
                receiptUrl = null,
                updatedAt = 1797700000000L,
                deletedAt = null,
            ),
            TransactionSyncDto(
                id = "00000000-0000-4000-8000-000000000012",
                userId = "00000000-0000-4000-8000-000000000099",
                walletId = "00000000-0000-4000-8000-000000000077",
                toWalletId = "00000000-0000-4000-8000-000000000088",
                amount = 500_000L,
                type = "TRANSFER",
                category = "KHAC",
                note = "Nạp ví MoMo",
                timestamp = 1797700000010L,
                source = "MANUAL",
                receiptUrl = "receipts/uid/tx.jpg",
                updatedAt = 1797700000010L,
                deletedAt = 1797700000020L,
            ),
        )
        val txJson = client.serializeForUpsert(txBatch)
        val txArr = JsonParser.parseString(txJson).asJsonArray
        assertEquals(txArr[0].asJsonObject.keySet(), txArr[1].asJsonObject.keySet())
    }
}
