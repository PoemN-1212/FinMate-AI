package com.example.pjmobile

import com.example.pjmobile.data.backup.CsvBackupManager
import com.example.pjmobile.data.remote.AdminStatsDto
import com.example.pjmobile.data.remote.ProfileDto
import com.example.pjmobile.data.remote.SupabaseAuthResponseDto
import com.example.pjmobile.data.remote.SupabaseClient
import com.example.pjmobile.domain.analytics.AnomalyKind
import com.example.pjmobile.domain.analytics.FinancialAnalyticsEngine
import com.example.pjmobile.domain.model.AuthValidator
import com.example.pjmobile.domain.model.Budget
import com.example.pjmobile.domain.model.BudgetProgress
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.PasswordStrength
import com.example.pjmobile.domain.model.TimeRange
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionSource
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.User
import com.example.pjmobile.domain.model.YearMonthKey
import com.example.pjmobile.domain.security.PinHasher
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class FinMateCoreUnitTest {

    private val utc = TimeZone.getTimeZone("UTC")

    @Test
    fun currencyFormatter_formatsVndAndCompactCorrectly() {
        assertEquals("45.000 ₫", CurrencyFormatter.formatVnd(45_000))
        assertEquals("1.200.000 ₫", CurrencyFormatter.formatVnd(1_200_000))
        assertEquals("•••••••• ₫", CurrencyFormatter.formatVnd(1_200_000, masked = true))
        assertEquals("+500.000 ₫", CurrencyFormatter.formatSignedVnd(500_000, isIncome = true))
        assertEquals("-45.000 ₫", CurrencyFormatter.formatSignedVnd(45_000, isIncome = false))
        assertEquals("-120.000 ₫", CurrencyFormatter.formatBalance(-120_000))
        assertEquals("45k", CurrencyFormatter.formatCompact(45_000))
        assertEquals("1,2tr", CurrencyFormatter.formatCompact(1_200_000))
        assertEquals("2tr", CurrencyFormatter.formatCompact(2_000_000))
        assertEquals("1,5tỷ", CurrencyFormatter.formatCompact(1_500_000_000))
        assertEquals("45.000", CurrencyFormatter.formatGroupedDigits("0045000"))
        assertEquals(45_000L, CurrencyFormatter.parseDigits("45.000 ₫"))
        assertNull(CurrencyFormatter.parseDigits("0"))
    }

    @Test
    fun yearMonthKey_handlesYearRolloverAndParsing() {
        val jan = YearMonthKey(2026, 1)
        assertEquals(YearMonthKey(2025, 12), jan.previous())
        assertEquals(YearMonthKey(2026, 2), jan.next())
        assertEquals(YearMonthKey(2025, 7), jan.plusMonths(-6))
        assertEquals("2026-01", jan.storageKey())
        assertEquals(YearMonthKey(2026, 12), YearMonthKey.parse("2026-12"))
        assertNull(YearMonthKey.parse("2026-13"))
    }

    @Test
    fun dateTimeUtils_boundsAndDaysRemainingAreAccurate() {
        val feb2024 = DateTimeUtils.monthBounds(YearMonthKey(2024, 2), utc)
        assertEquals(29L * 86_400_000L, feb2024.endMs - feb2024.startMs)

        val sunday = utcMillis(2026, 12, 20, 15, 30)
        val week = DateTimeUtils.boundsFor(TimeRange.THIS_WEEK, sunday, utc)
        assertEquals(utcMillis(2026, 12, 14, 0, 0), week.startMs)
        assertEquals(utcMillis(2026, 12, 21, 0, 0), week.endMs)

        val dec18 = utcMillis(2026, 12, 18, 8, 0)
        assertEquals(14, DateTimeUtils.daysRemainingInclusive(YearMonthKey(2026, 12), dec18, utc))
        assertTrue(DateTimeUtils.dayHeaderLabel(dec18, dec18, utc).startsWith("Hôm nay"))
    }

    @Test
    fun csvBackup_roundTripsVietnameseAndSpecialCharacters() {
        val original = listOf(
            Transaction(
                id = "uuid-1",
                amount = 45_000,
                type = TransactionType.EXPENSE,
                category = Category.AN_UONG,
                note = "Bún bò Huế, thêm \"chả cua\"",
                timestamp = 1_797_552_000_000L,
                source = TransactionSource.CHAT,
            ),
            Transaction(
                id = "uuid-2",
                amount = 8_500_000,
                type = TransactionType.INCOME,
                category = Category.THU_NHAP,
                note = "Lương tháng 12",
                timestamp = 1_797_465_600_000L,
                source = TransactionSource.MANUAL,
            ),
        )
        val csv = CsvBackupManager.exportToCsv(original)
        val restored = CsvBackupManager.importFromCsv(csv + "\nbad,ts,x,EXPENSE,KHAC,-100,MANUAL,invalid\n")
        assertEquals(2, restored.size)
        assertEquals("Bún bò Huế, thêm \"chả cua\"", restored[0].note)
        assertEquals(8_500_000L, restored[1].amount)
    }

    @Test
    fun pinHasher_usesUniqueSaltAndVerifiesCorrectly() {
        val hash1 = PinHasher.hashPin("2580")
        val hash2 = PinHasher.hashPin("2580")
        assertNotEquals(hash1, hash2) // unique random salt per hash
        assertTrue(PinHasher.verifyPin("2580", hash1))
        assertTrue(PinHasher.verifyPin("2580", hash2))
        assertFalse(PinHasher.verifyPin("1234", hash1))
        assertFalse(PinHasher.verifyPin("2580", "malformed"))
    }

    @Test
    fun analyticsEngine_computesHealthScoreStreakAndAnomalies() {
        val dec18 = utcMillis(2026, 12, 18, 10, 0)
        val txs = listOf(
            Transaction("t1", 45_000, TransactionType.EXPENSE, Category.AN_UONG, "Bún bò", utcMillis(2026, 12, 15, 8, 0)),
            Transaction("t2", 50_000, TransactionType.EXPENSE, Category.AN_UONG, "Cơm trưa", utcMillis(2026, 12, 16, 12, 0)),
            Transaction("t3", 55_000, TransactionType.EXPENSE, Category.AN_UONG, "Phở bò", utcMillis(2026, 12, 17, 8, 0)),
            Transaction("t4", 48_000, TransactionType.EXPENSE, Category.AN_UONG, "Bánh mì", utcMillis(2026, 12, 18, 7, 30)),
            // Duplicate within 2 minutes
            Transaction("t5", 48_000, TransactionType.EXPENSE, Category.AN_UONG, "Bánh mì (ghi nhầm)", utcMillis(2026, 12, 18, 7, 32)),
            // Clear statistical spike (> 2x mean)
            Transaction("t6", 750_000, TransactionType.EXPENSE, Category.AN_UONG, "Tiệc hải sản", utcMillis(2026, 12, 18, 9, 0)),
        )

        val streak = FinancialAnalyticsEngine.computeStreak(txs, dec18, utc)
        assertEquals(4, streak.currentStreak)
        assertEquals(4, streak.bestStreak)
        assertTrue(streak.recordedToday)
        assertTrue("3 ngày đều đặn" in streak.unlockedBadges)

        val anomalies = FinancialAnalyticsEngine.detectAnomalies(txs, txs)
        assertTrue(anomalies.any { it.kind == AnomalyKind.DUPLICATE })
        assertTrue(anomalies.any { it.kind == AnomalyKind.SPIKE && it.transaction.id == "t6" })

        val budget = Budget("b1", Category.AN_UONG, 2_000_000, "2026-12")
        val report = FinancialAnalyticsEngine.computeHealthAndBurnRate(
            yearMonth = YearMonthKey(2026, 12),
            monthIncome = 10_000_000,
            monthExpense = 3_000_000,
            budgets = listOf(BudgetProgress(budget, 996_000)),
            streakDays = streak.currentStreak,
            nowMs = dec18,
            timeZone = utc,
        )
        assertTrue(report.score in 70..100)
        assertTrue(report.safeToSpendPerDay >= 0L)
    }

    @Test
    fun authHelpers_validateEmailPasswordAndInitials() {
        assertTrue(AuthValidator.isValidEmail("demo@finmate.app"))
        assertFalse(AuthValidator.isValidEmail("not-an-email"))
        assertEquals(PasswordStrength.WEAK, PasswordStrength.evaluate("abcdef"))
        assertEquals(PasswordStrength.MEDIUM, PasswordStrength.evaluate("abcdef1"))
        assertEquals(PasswordStrength.STRONG, PasswordStrength.evaluate("Demo@1234"))
        assertEquals("NA", User("u1", "Nguyễn Minh Anh", "a@b.com").initials)
    }

    @Test
    fun supabaseClient_parsesDtoAndGenericListWithoutVoidCastError() {
        val client = SupabaseClient(accessTokenProvider = { null })
        val authJson = """
            {
              "access_token": "tok_123",
              "refresh_token": "ref_456",
              "expires_in": 3600,
              "user": { "id": "uid-1", "email": "demo@finmate.app", "user_metadata": { "full_name": "Minh Anh" } }
            }
        """.trimIndent()
        val authDto: SupabaseAuthResponseDto = client.parseJson(authJson, SupabaseAuthResponseDto::class.java)
        assertEquals("tok_123", authDto.accessToken)
        assertEquals("uid-1", authDto.user?.id)

        val profilesJson = """
            [{"id":"uid-1","full_name":"Minh Anh","email":"demo@finmate.app","role":"USER","status":"ACTIVE","last_login_at":1000,"created_at":1000,"updated_at":1000}]
        """.trimIndent()
        val listType = object : TypeToken<List<ProfileDto>>() {}.type
        val profiles: List<ProfileDto> = client.parseJson(profilesJson, listType)
        assertEquals(1, profiles.size)
        assertEquals("Minh Anh", profiles[0].fullName)

        val statsJson = """{"total_users":3,"active_users":2,"locked_users":1,"admin_users":1,"new_users_7d":2,"total_transactions":15,"total_wallets":6,"total_goals":2}"""
        val stats: AdminStatsDto = client.parseJson(statsJson, AdminStatsDto::class.java)
        assertEquals(3, stats.totalUsers)
        assertEquals(15L, stats.totalTransactions)
    }

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis
}
