package com.example.pjmobile

import com.example.pjmobile.ai.bank.BankNotificationParser
import com.example.pjmobile.ai.ocr.ReceiptParser
import com.example.pjmobile.domain.analytics.BehavioralCoachEngine
import com.example.pjmobile.domain.analytics.GoalPaceStatus
import com.example.pjmobile.domain.analytics.NoSpendDayLevel
import com.example.pjmobile.domain.model.AiPersona
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.SavingGoal
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionMood
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.util.VietQrGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class Phase7InnovationsUnitTest {

    // ==================== 1. VIETQR EMVCO 100% OFFLINE ====================

    @Test
    fun vietQr_generatesValidEmvcoPayloadWithNapasGuidAmountMemoAndCrc() {
        val payload = VietQrGenerator.buildEmvPayload(
            bankBin = "970436",
            accountNumber = "1023456789",
            amountVnd = 170_000L,
            description = "Trả tiền chia bill Lẩu hải sản",
        )
        assertTrue(payload.startsWith("000201010212")) // Dynamic QR
        assertTrue(payload.contains("A000000727")) // Napas GUID
        assertTrue(payload.contains("970436")) // Vietcombank BIN
        assertTrue(payload.contains("1023456789"))
        assertTrue(payload.contains("QRIBFTTA")) // Napas 247 account transfer
        assertTrue(payload.contains("5303704")) // VND
        assertTrue(payload.contains("5406170000")) // Amount 170000
        assertTrue(payload.contains("5802VN"))
        assertTrue(payload.contains("Tra tien chia bill Lau hai san")) // ASCII memo

        // Verify trailing CRC16-CCITT tag 6304XXXX
        val body = payload.dropLast(4)
        val crc = payload.takeLast(4)
        assertTrue(body.endsWith("6304"))
        assertEquals(VietQrGenerator.crc16CcittFalse(body), crc)
    }

    @Test
    fun vietQr_staticPayloadAndWalletNameBankGuessing() {
        val staticPayload = VietQrGenerator.buildEmvPayload(
            bankBin = "970422",
            accountNumber = "0987654321",
            amountVnd = 0L,
            description = "",
        )
        assertTrue(staticPayload.startsWith("000201010211")) // Static QR (no amount)
        assertTrue(staticPayload.contains("53037045802VN")) // Tag 54 omitted directly between 53 (VND) and 58 (VN)
        val body = staticPayload.dropLast(4)
        assertEquals(VietQrGenerator.crc16CcittFalse(body), staticPayload.takeLast(4))

        assertEquals("970436", VietQrGenerator.guessBankBinFromWalletName("Vietcombank cá nhân"))
        assertEquals("970422", VietQrGenerator.guessBankBinFromWalletName("MB Bank"))
        assertEquals("970407", VietQrGenerator.guessBankBinFromWalletName("Techcombank tiết kiệm"))
        assertEquals("970418", VietQrGenerator.guessBankBinFromWalletName("BIDV"))
    }

    // ==================== 2. ZERO-TAP BANK NOTIFICATION PARSER ====================

    @Test
    fun bankNotificationParser_parsesVcbMbMomoAndTechcombankAndRejectsOtp() {
        val vcb = BankNotificationParser.parse(
            "com.VCB",
            "VCB Digibank",
            "SD TK 1023456789 -55,000 VND luc 20/12/2026 12:15. SD 12,450,000 VND. Ref: HIGHLANDS COFFEE Q1",
        )
        assertNotNull(vcb)
        assertEquals("Vietcombank", vcb!!.bankLabel)
        assertEquals(55_000L, vcb.amount)
        assertEquals(TransactionType.EXPENSE, vcb.type)
        assertTrue(vcb.merchantOrContent.contains("HIGHLANDS", ignoreCase = true))

        val mb = BankNotificationParser.parse(
            "com.mbmobile",
            "MB Bank",
            "TK 0987xxx|GD: -42,000VND 20/12/26 07:30|SD: 5,100,000VND|ND: THANH TOAN GRABBIKE",
        )
        assertNotNull(mb)
        assertEquals(42_000L, mb!!.amount)
        assertEquals(TransactionType.EXPENSE, mb.type)

        val momo = BankNotificationParser.parse(
            "com.mservice.momotransfer",
            "MoMo",
            "Bạn vừa thanh toán 65.000đ cho Phúc Long Coffee & Tea",
        )
        assertNotNull(momo)
        assertEquals("MoMo", momo!!.bankLabel)
        assertEquals(65_000L, momo.amount)
        assertEquals(TransactionType.EXPENSE, momo.type)

        val tcbIncome = BankNotificationParser.parse(
            "vn.com.techcombank.bb.app",
            "Techcombank",
            "Tài khoản 1903xxx +12,500,000 VND. Nội dung: CONG TY CHUYEN LUONG THANG 12",
        )
        assertNotNull(tcbIncome)
        assertEquals(12_500_000L, tcbIncome!!.amount)
        assertEquals(TransactionType.INCOME, tcbIncome.type)

        val otp = BankNotificationParser.parse(
            "com.VCB",
            "VCB Smart OTP",
            "Ma OTP xac thuc giao dich cua quy khach la 482910. Hieu luc 60s.",
        )
        assertNull(otp)
    }

    // ==================== 3. BANK TRANSFER SCREENSHOT OCR ====================

    @Test
    fun receiptParser_parsesVietnameseBankTransferScreenshot() {
        val raw = """
            Chuyển tiền thành công
            170.000 VND
            20/12/2026 19:45
            Tên người nhận: NGUYEN MINH KHOI
            Nội dung chuyển tiền: Tra tien chia bill lau hai san
        """.trimIndent()
        val parsed = ReceiptParser.parse(raw, TimeZone.getTimeZone("Asia/Ho_Chi_Minh"))
        assertEquals(170_000L, parsed.totalAmount)
        assertEquals("20/12/2026", parsed.dateLabel)
        assertNotNull(parsed.merchantName)
    }

    // ==================== 4. BEHAVIORAL HEATMAP, LATTE FACTOR, MOOD & NO-SPEND ====================

    @Test
    fun behavioralEngine_computesHeatmapLeaksMoodAndNoSpendCorrectly() {
        val tz = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
        fun makeTs(dayOfMonth: Int, hour: Int): Long = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, dayOfMonth, hour, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val now = makeTs(20, 20)
        val txs = listOf(
            Transaction(amount = 45_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Trà sữa Phúc Long", timestamp = makeTs(18, 21), mood = TransactionMood.STRESS),
            Transaction(amount = 55_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Cà phê Highlands", timestamp = makeTs(19, 21), mood = TransactionMood.STRESS),
            Transaction(amount = 220_000, type = TransactionType.EXPENSE, category = Category.MUA_SAM, note = "Đặt hàng Shopee", timestamp = makeTs(19, 22), mood = TransactionMood.STRESS),
            Transaction(amount = 40_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Cơm trưa", timestamp = makeTs(17, 12), mood = TransactionMood.ESSENTIAL),
            // Essential bill does NOT break No-Spend Day on day 16!
            Transaction(amount = 2_400_000, type = TransactionType.EXPENSE, category = Category.HOA_DON, note = "Tiền nhà", timestamp = makeTs(16, 9), mood = TransactionMood.ESSENTIAL),
        )

        val heatmap = BehavioralCoachEngine.buildTimeHeatmap(txs, tz)
        assertEquals(7, heatmap.matrix.size)
        assertTrue(heatmap.maxCellAmount >= 2_400_000L)

        val leaks = BehavioralCoachEngine.detectMoneyLeaks(txs)
        assertTrue(leaks.items.any { it.title == "Cà phê & Trà sữa" && it.txCount == 2 && it.monthlyTotal == 100_000L })
        assertEquals(1_200_000L, leaks.items.first { it.title == "Cà phê & Trà sữa" }.annualProjection)

        val mood = BehavioralCoachEngine.analyzeMoodSpending(txs)
        assertEquals(5, mood.taggedCount)
        assertTrue(mood.rows.any { it.mood == TransactionMood.STRESS && it.txCount == 3 })

        val noSpend = BehavioralCoachEngine.buildNoSpendChallenge(txs, now, tz)
        assertEquals(28, noSpend.cells.size)
        // Day 16 only had HOA_DON (essential), so discretionary == 0 -> NO_SPEND!
        val day16 = noSpend.cells.first { it.dayOfMonth == 16 }
        assertEquals(NoSpendDayLevel.NO_SPEND, day16.level)
    }

    // ==================== 5. AI GOAL COACH ====================

    @Test
    fun goalCoach_producesDailyWeeklyMonthlyTargetsAndConcreteCutTips() {
        val now = System.currentTimeMillis()
        val goal = SavingGoal(
            name = "Mua Laptop đồ án",
            targetAmount = 20_000_000L,
            currentAmount = 11_000_000L,
            deadlineTimestamp = now + 90L * 86_400_000L, // 90 days left -> need 9M / 90 = 100k/day
        )
        val txs = listOf(
            Transaction(amount = 10_000_000, type = TransactionType.INCOME, category = Category.THU_NHAP, note = "Lương", timestamp = now - 5 * 86_400_000L),
            Transaction(amount = 1_200_000, type = TransactionType.EXPENSE, category = Category.MUA_SAM, note = "Shopee quần áo", timestamp = now - 3 * 86_400_000L),
            Transaction(amount = 150_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Trà sữa Highlands", timestamp = now - 1 * 86_400_000L),
        )

        val plan = BehavioralCoachEngine.buildGoalCoachPlan(goal, txs, txs, AiPersona.BESTIE, now)
        assertEquals(9_000_000L, plan.remainingAmount)
        assertEquals(100_000L, plan.requiredPerDay)
        assertEquals(700_000L, plan.requiredPerWeek)
        assertEquals(3_000_000L, plan.requiredPerMonth)
        assertTrue(plan.actionTips.isNotEmpty())
        assertTrue(plan.status == GoalPaceStatus.AHEAD || plan.status == GoalPaceStatus.ON_TRACK)
        assertTrue(plan.chatDeepDivePrompt.contains("Mua Laptop đồ án"))
    }
}
