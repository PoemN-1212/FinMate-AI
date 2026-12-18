package com.example.pjmobile.data.repository

import com.example.pjmobile.data.local.FinMateDatabase
import com.example.pjmobile.data.local.entity.BudgetEntity
import com.example.pjmobile.data.local.entity.ChatMessageEntity
import com.example.pjmobile.data.local.entity.RecurringRuleEntity
import com.example.pjmobile.data.local.entity.SavingGoalEntity
import com.example.pjmobile.data.local.entity.TransactionEntity
import com.example.pjmobile.data.local.entity.WalletEntity
import com.example.pjmobile.data.sync.SyncEngine
import com.example.pjmobile.domain.model.Budget
import com.example.pjmobile.domain.model.BudgetProgress
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.CategorySummary
import com.example.pjmobile.domain.model.ChatMessage
import com.example.pjmobile.domain.model.ChatSender
import com.example.pjmobile.domain.model.MonthlyTotal
import com.example.pjmobile.domain.model.RecurringFrequency
import com.example.pjmobile.domain.model.RecurringRule
import com.example.pjmobile.domain.model.SavingGoal
import com.example.pjmobile.domain.model.SyncStatus
import com.example.pjmobile.domain.model.TimeBounds
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionSource
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.Wallet
import com.example.pjmobile.domain.model.WalletType
import com.example.pjmobile.domain.model.WalletWithBalance
import com.example.pjmobile.domain.model.YearMonthKey
import com.example.pjmobile.domain.model.newUuid
import com.example.pjmobile.domain.util.DateTimeUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.Calendar

class FinanceRepository(
    private val db: FinMateDatabase,
    private val syncEngine: SyncEngine,
) {
    private val walletDao = db.walletDao()
    private val txDao = db.transactionDao()
    private val budgetDao = db.budgetDao()
    private val goalDao = db.savingGoalDao()
    private val recurringDao = db.recurringRuleDao()
    private val chatDao = db.chatMessageDao()

    // ==================== WALLETS ====================

    fun observeWalletsWithBalance(userId: String): Flow<List<WalletWithBalance>> = combine(
        walletDao.observeActive(userId),
        txDao.observeAllActive(userId),
    ) { walletEntities, txEntities ->
        walletEntities.map { w ->
            var balance = w.initialBalance
            for (tx in txEntities) {
                when (TransactionType.fromCode(tx.type)) {
                    TransactionType.INCOME -> if (tx.walletId == w.id) balance += tx.amount
                    TransactionType.EXPENSE -> if (tx.walletId == w.id) balance -= tx.amount
                    TransactionType.TRANSFER -> {
                        if (tx.walletId == w.id) balance -= tx.amount
                        if (tx.toWalletId == w.id) balance += tx.amount
                    }
                }
            }
            WalletWithBalance(wallet = w.toDomain(), currentBalance = balance)
        }
    }

    suspend fun ensureDefaultWallets(userId: String): List<Wallet> {
        val existing = walletDao.getActiveOnce(userId)
        if (existing.isNotEmpty()) return existing.map { it.toDomain() }
        val now = System.currentTimeMillis()
        val defaults = listOf(
            WalletEntity(newUuid(), userId, "Tiền mặt", WalletType.CASH.name, 0L, "#0F766E", true, now, now, null, SyncStatus.PENDING.name),
            WalletEntity(newUuid(), userId, "Ngân hàng", WalletType.BANK.name, 0L, "#2563EB", false, now + 1, now + 1, null, SyncStatus.PENDING.name),
            WalletEntity(newUuid(), userId, "Ví điện tử", WalletType.E_WALLET.name, 0L, "#DB2777", false, now + 2, now + 2, null, SyncStatus.PENDING.name),
        )
        walletDao.upsertAll(defaults)
        syncEngine.scheduleBackgroundSync()
        return defaults.map { it.toDomain() }
    }

    suspend fun saveWallet(userId: String, wallet: Wallet) {
        val now = System.currentTimeMillis()
        val existing = walletDao.getById(wallet.id)
        walletDao.upsert(
            WalletEntity(
                id = wallet.id,
                userId = userId,
                name = wallet.name.trim(),
                walletType = wallet.type.name,
                initialBalance = wallet.initialBalance,
                colorHex = wallet.colorHex,
                isDefault = wallet.isDefault,
                createdAt = existing?.createdAt ?: wallet.createdAt,
                updatedAt = now,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING.name,
            ),
        )
        syncEngine.scheduleBackgroundSync()
    }

    suspend fun deleteWallet(walletId: String) {
        val existing = walletDao.getById(walletId) ?: return
        val now = System.currentTimeMillis()
        walletDao.upsert(existing.copy(deletedAt = now, updatedAt = now, syncStatus = SyncStatus.PENDING.name))
        syncEngine.scheduleBackgroundSync()
    }

    // ==================== TRANSACTIONS ====================

    fun observeAllTransactions(userId: String): Flow<List<Transaction>> =
        txDao.observeAllActive(userId).map { list -> list.map { it.toDomain() } }

    fun observeTransactionsByMonth(userId: String, yearMonth: YearMonthKey): Flow<List<Transaction>> {
        val bounds = DateTimeUtils.monthBounds(yearMonth)
        return observeAllTransactions(userId).map { list ->
            list.filter { it.timestamp in bounds.startMs until bounds.endMs }
        }
    }

    fun observeRecentTransactions(userId: String, limit: Int = 5): Flow<List<Transaction>> =
        observeAllTransactions(userId).map { it.take(limit) }

    fun observeTotalBalance(userId: String): Flow<Long> = combine(
        walletDao.observeActive(userId),
        txDao.observeAllActive(userId),
    ) { wallets, txs ->
        val base = wallets.sumOf { it.initialBalance }
        val flow = txs.sumOf { tx ->
            when (TransactionType.fromCode(tx.type)) {
                TransactionType.INCOME -> tx.amount
                TransactionType.EXPENSE -> -tx.amount
                TransactionType.TRANSFER -> 0L
            }
        }
        base + flow
    }

    fun observeTotalByType(userId: String, type: TransactionType, yearMonth: YearMonthKey): Flow<Long> =
        observeTransactionsByMonth(userId, yearMonth).map { list ->
            list.filter { it.type == type }.sumOf { it.amount }
        }

    fun observeCategoryBreakdown(userId: String, type: TransactionType, yearMonth: YearMonthKey): Flow<List<CategorySummary>> =
        observeTransactionsByMonth(userId, yearMonth).map { list ->
            val filtered = list.filter { it.type == type }
            val grandTotal = filtered.sumOf { it.amount }.coerceAtLeast(1L)
            filtered.groupBy { it.category }
                .map { (cat, rows) ->
                    val sum = rows.sumOf { it.amount }
                    CategorySummary(cat, sum, sum.toFloat() / grandTotal.toFloat())
                }
                .sortedByDescending { it.totalAmount }
        }

    fun observeMonthlyTotals(userId: String, endingAt: YearMonthKey, count: Int = 6): Flow<List<MonthlyTotal>> {
        val months = DateTimeUtils.recentMonths(endingAt, count)
        val monthSet = months.toSet()
        return observeAllTransactions(userId).map { list ->
            val inc = mutableMapOf<YearMonthKey, Long>()
            val exp = mutableMapOf<YearMonthKey, Long>()
            for (tx in list) {
                val ym = DateTimeUtils.yearMonthOf(tx.timestamp)
                if (ym !in monthSet) continue
                when (tx.type) {
                    TransactionType.INCOME -> inc[ym] = (inc[ym] ?: 0L) + tx.amount
                    TransactionType.EXPENSE -> exp[ym] = (exp[ym] ?: 0L) + tx.amount
                    TransactionType.TRANSFER -> Unit
                }
            }
            months.map { ym -> MonthlyTotal(ym, inc[ym] ?: 0L, exp[ym] ?: 0L) }
        }
    }

    suspend fun getTransactionById(id: String): Transaction? =
        txDao.getById(id)?.takeIf { it.deletedAt == null }?.toDomain()

    suspend fun getAllTransactionsOnce(userId: String): List<Transaction> =
        txDao.getAllActiveOnce(userId).map { it.toDomain() }

    suspend fun sumByCategoryAndBounds(
        userId: String,
        type: TransactionType,
        category: Category?,
        bounds: TimeBounds,
    ): Long = txDao.sumByCategoryAndPeriod(userId, type.name, category?.name, bounds.startMs, bounds.endMs)

    suspend fun countByCategoryAndBounds(
        userId: String,
        type: TransactionType,
        category: Category?,
        bounds: TimeBounds,
    ): Int = txDao.countByCategoryAndPeriod(userId, type.name, category?.name, bounds.startMs, bounds.endMs)

    suspend fun groupCategoryTotalsInBounds(
        userId: String,
        type: TransactionType,
        bounds: TimeBounds,
    ): List<Triple<Category, Long, Int>> = txDao
        .groupTotalsByCategoryInPeriod(userId, type.name, bounds.startMs, bounds.endMs)
        .map { row -> Triple(Category.fromCode(row.category), row.total, row.txCount) }

    suspend fun getBudgetsByMonthOnce(userId: String, yearMonth: YearMonthKey): List<Budget> =
        budgetDao.getByMonthOnce(userId, yearMonth.storageKey()).map { it.toDomain() }

    suspend fun getDefaultWalletName(userId: String): String =
        walletDao.getActiveOnce(userId).firstOrNull()?.name ?: "Tiền mặt"

    suspend fun saveTransaction(userId: String, tx: Transaction): Transaction {
        val now = System.currentTimeMillis()
        val resolvedWalletId = tx.walletId ?: walletDao.getActiveOnce(userId).firstOrNull()?.id
        val entity = TransactionEntity(
            id = tx.id,
            userId = userId,
            walletId = resolvedWalletId,
            toWalletId = if (tx.type == TransactionType.TRANSFER) tx.toWalletId else null,
            amount = tx.amount,
            type = tx.type.name,
            category = tx.category.name,
            note = tx.note.trim(),
            timestamp = tx.timestamp,
            source = tx.source.name,
            receiptUrl = tx.receiptUrl,
            updatedAt = now,
            deletedAt = null,
            syncStatus = SyncStatus.PENDING.name,
        )
        txDao.upsert(entity)
        syncEngine.scheduleBackgroundSync()
        return entity.toDomain()
    }

    suspend fun insertAllTransactions(userId: String, list: List<Transaction>): Int {
        if (list.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val defaultWalletId = walletDao.getActiveOnce(userId).firstOrNull()?.id
        val entities = list.mapIndexed { idx, tx ->
            TransactionEntity(
                id = tx.id,
                userId = userId,
                walletId = tx.walletId ?: defaultWalletId,
                toWalletId = tx.toWalletId,
                amount = tx.amount,
                type = tx.type.name,
                category = tx.category.name,
                note = tx.note.trim(),
                timestamp = tx.timestamp,
                source = tx.source.name,
                receiptUrl = tx.receiptUrl,
                updatedAt = now + idx,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING.name,
            )
        }
        txDao.upsertAll(entities)
        syncEngine.scheduleBackgroundSync()
        return entities.size
    }

    suspend fun deleteTransaction(userId: String, transactionId: String) {
        val existing = txDao.getById(transactionId) ?: return
        val now = System.currentTimeMillis()
        txDao.upsert(existing.copy(deletedAt = now, updatedAt = now, syncStatus = SyncStatus.PENDING.name))
        chatDao.unlinkTransaction(userId, transactionId, now)
        syncEngine.scheduleBackgroundSync()
    }

    // ==================== BUDGETS ====================

    fun observeBudgetProgress(userId: String, yearMonth: YearMonthKey): Flow<List<BudgetProgress>> {
        val key = yearMonth.storageKey()
        return combine(
            budgetDao.observeAllActive(userId),
            observeTransactionsByMonth(userId, yearMonth),
        ) { allBudgets, monthTxs ->
            val spentMap = monthTxs
                .filter { it.type == TransactionType.EXPENSE }
                .groupBy { it.category }
                .mapValues { (_, rows) -> rows.sumOf { it.amount } }
            allBudgets
                .filter { it.monthYear == key }
                .map { b ->
                    val domain = b.toDomain()
                    BudgetProgress(domain, spentMap[domain.category] ?: 0L)
                }
                .sortedByDescending { it.ratio }
        }
    }

    suspend fun getBudgetByCategoryAndMonth(userId: String, category: Category, yearMonth: YearMonthKey): Budget? =
        budgetDao.getByCategoryAndMonth(userId, category.name, yearMonth.storageKey())?.toDomain()

    suspend fun upsertBudget(userId: String, category: Category, limitAmount: Long, yearMonth: YearMonthKey) {
        val now = System.currentTimeMillis()
        val existing = budgetDao.getByCategoryAndMonth(userId, category.name, yearMonth.storageKey())
        budgetDao.upsert(
            BudgetEntity(
                id = existing?.id ?: newUuid(),
                userId = userId,
                category = category.name,
                limitAmount = limitAmount,
                monthYear = yearMonth.storageKey(),
                updatedAt = now,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING.name,
            ),
        )
        syncEngine.scheduleBackgroundSync()
    }

    suspend fun copyBudgetsFromPreviousMonth(userId: String, targetMonth: YearMonthKey): Int {
        val prev = budgetDao.getByMonthOnce(userId, targetMonth.previous().storageKey())
        if (prev.isEmpty()) return 0
        val existingCats = budgetDao.getByMonthOnce(userId, targetMonth.storageKey()).mapTo(mutableSetOf()) { it.category }
        val now = System.currentTimeMillis()
        val toInsert = prev.filterNot { it.category in existingCats }.mapIndexed { idx, b ->
            BudgetEntity(
                id = newUuid(),
                userId = userId,
                category = b.category,
                limitAmount = b.limitAmount,
                monthYear = targetMonth.storageKey(),
                updatedAt = now + idx,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING.name,
            )
        }
        if (toInsert.isNotEmpty()) {
            budgetDao.upsertAll(toInsert)
            syncEngine.scheduleBackgroundSync()
        }
        return toInsert.size
    }

    suspend fun deleteBudget(budgetId: String) {
        val existing = budgetDao.getById(budgetId) ?: return
        val now = System.currentTimeMillis()
        budgetDao.upsert(existing.copy(deletedAt = now, updatedAt = now, syncStatus = SyncStatus.PENDING.name))
        syncEngine.scheduleBackgroundSync()
    }

    // ==================== SAVING GOALS ====================

    fun observeSavingGoals(userId: String): Flow<List<SavingGoal>> =
        goalDao.observeActive(userId).map { list -> list.map { it.toDomain() } }

    suspend fun saveGoal(userId: String, goal: SavingGoal) {
        val now = System.currentTimeMillis()
        val existing = goalDao.getById(goal.id)
        val completed = goal.currentAmount >= goal.targetAmount && goal.targetAmount > 0L
        goalDao.upsert(
            SavingGoalEntity(
                id = goal.id,
                userId = userId,
                name = goal.name.trim(),
                targetAmount = goal.targetAmount,
                currentAmount = goal.currentAmount,
                deadlineTimestamp = goal.deadlineTimestamp,
                colorHex = goal.colorHex,
                completed = completed,
                createdAt = existing?.createdAt ?: goal.createdAt,
                updatedAt = now,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING.name,
            ),
        )
        syncEngine.scheduleBackgroundSync()
    }

    suspend fun contributeToGoal(userId: String, goalId: String, amount: Long, walletId: String?) {
        if (amount <= 0L) return
        val existing = goalDao.getById(goalId) ?: return
        val now = System.currentTimeMillis()
        val updatedAmount = existing.currentAmount + amount
        goalDao.upsert(
            existing.copy(
                currentAmount = updatedAmount,
                completed = updatedAmount >= existing.targetAmount,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING.name,
            ),
        )
        saveTransaction(
            userId,
            Transaction(
                id = newUuid(),
                amount = amount,
                type = TransactionType.EXPENSE,
                category = Category.KHAC,
                note = "Nạp mục tiêu: ${existing.name}",
                timestamp = now,
                source = TransactionSource.GOAL,
                walletId = walletId,
            ),
        )
    }

    suspend fun deleteGoal(goalId: String) {
        val existing = goalDao.getById(goalId) ?: return
        val now = System.currentTimeMillis()
        goalDao.upsert(existing.copy(deletedAt = now, updatedAt = now, syncStatus = SyncStatus.PENDING.name))
        syncEngine.scheduleBackgroundSync()
    }

    // ==================== RECURRING RULES ====================

    fun observeRecurringRules(userId: String): Flow<List<RecurringRule>> =
        recurringDao.observeActive(userId).map { list -> list.map { it.toDomain() } }

    suspend fun saveRecurringRule(userId: String, rule: RecurringRule) {
        val now = System.currentTimeMillis()
        recurringDao.upsert(
            RecurringRuleEntity(
                id = rule.id,
                userId = userId,
                walletId = rule.walletId ?: walletDao.getActiveOnce(userId).firstOrNull()?.id,
                title = rule.title.trim(),
                amount = rule.amount,
                type = rule.type.name,
                category = rule.category.name,
                frequency = rule.frequency.name,
                nextRunTimestamp = rule.nextRunTimestamp,
                active = rule.active,
                updatedAt = now,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING.name,
            ),
        )
        syncEngine.scheduleBackgroundSync()
    }

    suspend fun toggleRecurringRule(ruleId: String, active: Boolean) {
        val existing = recurringDao.getById(ruleId) ?: return
        val now = System.currentTimeMillis()
        recurringDao.upsert(existing.copy(active = active, updatedAt = now, syncStatus = SyncStatus.PENDING.name))
        syncEngine.scheduleBackgroundSync()
    }

    suspend fun deleteRecurringRule(ruleId: String) {
        val existing = recurringDao.getById(ruleId) ?: return
        val now = System.currentTimeMillis()
        recurringDao.upsert(existing.copy(deletedAt = now, updatedAt = now, syncStatus = SyncStatus.PENDING.name))
        syncEngine.scheduleBackgroundSync()
    }

    suspend fun processDueRecurringRules(userId: String, nowMs: Long = System.currentTimeMillis()): Int {
        val dueRules = recurringDao.getDueRules(userId, nowMs)
        if (dueRules.isEmpty()) return 0
        var generated = 0
        for (rule in dueRules) {
            var cursor = rule.nextRunTimestamp
            var guard = 0
            val freq = RecurringFrequency.fromCode(rule.frequency)
            while (cursor <= nowMs && guard < 12) {
                txDao.upsert(
                    TransactionEntity(
                        id = newUuid(),
                        userId = userId,
                        walletId = rule.walletId,
                        toWalletId = null,
                        amount = rule.amount,
                        type = rule.type,
                        category = rule.category,
                        note = "${rule.title} (Định kỳ)",
                        timestamp = cursor,
                        source = TransactionSource.RECURRING.name,
                        receiptUrl = null,
                        updatedAt = nowMs + generated,
                        deletedAt = null,
                        syncStatus = SyncStatus.PENDING.name,
                    ),
                )
                cursor = advanceTimestamp(cursor, freq)
                generated++
                guard++
            }
            recurringDao.upsert(
                rule.copy(
                    nextRunTimestamp = cursor,
                    updatedAt = nowMs,
                    syncStatus = SyncStatus.PENDING.name,
                ),
            )
        }
        if (generated > 0) syncEngine.scheduleBackgroundSync()
        return generated
    }

    private fun advanceTimestamp(ts: Long, frequency: RecurringFrequency): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = ts }
        when (frequency) {
            RecurringFrequency.DAILY -> cal.add(Calendar.DAY_OF_MONTH, 1)
            RecurringFrequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            RecurringFrequency.MONTHLY -> cal.add(Calendar.MONTH, 1)
            RecurringFrequency.YEARLY -> cal.add(Calendar.YEAR, 1)
        }
        return cal.timeInMillis
    }

    // ==================== CHAT MESSAGES ====================

    fun observeChatMessages(userId: String): Flow<List<ChatMessage>> =
        chatDao.observeActive(userId).map { list -> list.map { it.toDomain() } }

    suspend fun ensureWelcomeChat(userId: String, fullName: String) {
        if (chatDao.countActive(userId) > 0) return
        val now = System.currentTimeMillis()
        chatDao.upsert(
            ChatMessageEntity(
                id = newUuid(),
                userId = userId,
                sender = ChatSender.BOT.name,
                text = "Xin chào $fullName! Mình là FinMate AI — trợ lý tài chính Edge AI chạy 100% Offline trên Room SQLite & tự đồng bộ Supabase.\n\n" +
                    "Bạn có thể gõ hoặc bấm nút Mic nói tự nhiên:\n" +
                    "• Ghi nhanh: \"sáng ăn bún bò 45k\", \"đổ xăng 60k\", \"nhận lương 12tr5\"\n" +
                    "• Hỏi số liệu 100% chính xác: \"hôm nay tiêu bao nhiêu?\", \"tháng này ăn uống hết bao nhiêu?\"\n" +
                    "• Phân tích nhanh: \"tháng này tôi tiêu hoang mục nào?\"",
                linkedTransactionId = null,
                metadata = "Edge AI Fast Path · 100% Offline",
                timestamp = now,
                updatedAt = now,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING.name,
            ),
        )
        syncEngine.scheduleBackgroundSync()
    }

    suspend fun appendChatMessage(
        userId: String,
        sender: ChatSender,
        text: String,
        linkedTransactionId: String? = null,
        metadata: String? = null,
        timestamp: Long = System.currentTimeMillis(),
    ) {
        chatDao.upsert(
            ChatMessageEntity(
                id = newUuid(),
                userId = userId,
                sender = sender.name,
                text = text,
                linkedTransactionId = linkedTransactionId,
                metadata = metadata,
                timestamp = timestamp,
                updatedAt = timestamp,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING.name,
            ),
        )
        syncEngine.scheduleBackgroundSync()
    }

    suspend fun clearChat(userId: String, fullName: String) {
        chatDao.softDeleteAll(userId, System.currentTimeMillis())
        ensureWelcomeChat(userId, fullName)
        syncEngine.scheduleBackgroundSync()
    }

    // ==================== SAMPLE DATA & RESET ====================

    suspend fun seedSampleData(userId: String, fullName: String): Int {
        val wallets = ensureDefaultWallets(userId)
        val cashId = wallets.firstOrNull { it.type == WalletType.CASH }?.id ?: wallets.first().id
        val bankId = wallets.firstOrNull { it.type == WalletType.BANK }?.id ?: cashId
        val eWalletId = wallets.firstOrNull { it.type == WalletType.E_WALLET }?.id ?: cashId

        val now = System.currentTimeMillis()
        val currentYm = DateTimeUtils.currentYearMonth(now)
        val today = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_MONTH)

        fun ts(monthOffset: Int, dayOfMonth: Int, hour: Int, minute: Int = 15): Long {
            val targetYm = currentYm.plusMonths(monthOffset)
            val cal = Calendar.getInstance().apply {
                clear()
                set(Calendar.YEAR, targetYm.year)
                set(Calendar.MONTH, targetYm.month - 1)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val clamped = if (monthOffset == 0) dayOfMonth.coerceIn(1, today.coerceAtLeast(1)) else dayOfMonth.coerceIn(1, maxDay)
            cal.set(Calendar.DAY_OF_MONTH, clamped)
            cal.set(Calendar.HOUR_OF_DAY, hour)
            cal.set(Calendar.MINUTE, minute)
            return cal.timeInMillis.coerceAtMost(now)
        }
        fun recentDay(daysAgo: Int, hour: Int, minute: Int = 0): Long =
            ts(0, (today - daysAgo).coerceAtLeast(1), hour, minute)

        val txs = listOf(
            // Income
            Transaction(amount = 8_500_000, type = TransactionType.INCOME, category = Category.THU_NHAP, note = "Lương thực tập tháng ${currentYm.month}", timestamp = ts(0, 1, 9, 0), source = TransactionSource.MANUAL, walletId = bankId),
            Transaction(amount = 1_500_000, type = TransactionType.INCOME, category = Category.THU_NHAP, note = "Trợ cấp gia đình", timestamp = ts(0, 2, 10, 30), source = TransactionSource.MANUAL, walletId = bankId),
            // Transfer from Bank to E-Wallet & Cash
            Transaction(amount = 1_500_000, type = TransactionType.TRANSFER, category = Category.KHAC, note = "Rút tiền mặt chi tiêu tuần", timestamp = ts(0, 2, 14, 0), source = TransactionSource.MANUAL, walletId = bankId, toWalletId = cashId),
            Transaction(amount = 1_200_000, type = TransactionType.TRANSFER, category = Category.KHAC, note = "Nạp ví MoMo", timestamp = ts(0, 3, 9, 15), source = TransactionSource.MANUAL, walletId = bankId, toWalletId = eWalletId),

            // Expenses (with a realistic spike in AN_UONG so Anomaly Detection shines!)
            Transaction(amount = 2_400_000, type = TransactionType.EXPENSE, category = Category.HOA_DON, note = "Tiền phòng trọ tháng ${currentYm.month}", timestamp = ts(0, 2, 19, 0), source = TransactionSource.RECURRING, walletId = bankId),
            Transaction(amount = 340_000, type = TransactionType.EXPENSE, category = Category.HOA_DON, note = "Tiền điện nước & wifi", timestamp = ts(0, 3, 20, 15), source = TransactionSource.OCR, walletId = eWalletId),
            Transaction(amount = 450_000, type = TransactionType.EXPENSE, category = Category.HOC_TAP, note = "Sách chuyên ngành Android & Edge AI", timestamp = recentDay(8, 14, 20), source = TransactionSource.OCR, walletId = bankId),
            Transaction(amount = 320_000, type = TransactionType.EXPENSE, category = Category.MUA_SAM, note = "Áo khoác gió Uniqlo", timestamp = recentDay(6, 17, 45), source = TransactionSource.OCR, walletId = bankId),
            Transaction(amount = 460_000, type = TransactionType.EXPENSE, category = Category.MUA_SAM, note = "Bách Hóa Xanh & đồ gia dụng", timestamp = recentDay(3, 18, 30), source = TransactionSource.OCR, walletId = eWalletId),
            Transaction(amount = 190_000, type = TransactionType.EXPENSE, category = Category.GIAI_TRI, note = "Vé xem phim CGV cuối tuần", timestamp = recentDay(5, 19, 30), source = TransactionSource.MANUAL, walletId = eWalletId),
            Transaction(amount = 75_000, type = TransactionType.EXPENSE, category = Category.DI_CHUYEN, note = "Đổ xăng A95 đầy bình", timestamp = recentDay(4, 7, 30), source = TransactionSource.CHAT, walletId = cashId),
            Transaction(amount = 42_000, type = TransactionType.EXPENSE, category = Category.DI_CHUYEN, note = "GrabBike đi học", timestamp = recentDay(2, 7, 15), source = TransactionSource.CHAT, walletId = eWalletId),

            // Food (creates a 5-day active streak + 1 clear anomaly spike!)
            Transaction(amount = 55_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Cơm trưa văn phòng", timestamp = recentDay(4, 12, 15), source = TransactionSource.MANUAL, walletId = cashId),
            Transaction(amount = 48_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Phở bò tái nạm", timestamp = recentDay(3, 8, 10), source = TransactionSource.CHAT, walletId = cashId),
            Transaction(amount = 65_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Cơm tấm sườn bì chả", timestamp = recentDay(2, 12, 20), source = TransactionSource.CHAT, walletId = cashId),
            Transaction(amount = 45_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Trà sữa Phúc Long", timestamp = recentDay(1, 15, 30), source = TransactionSource.CHAT, walletId = eWalletId),
            Transaction(amount = 680_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Tiệc lẩu hải sản liên hoan nhóm", timestamp = recentDay(1, 20, 0), source = TransactionSource.OCR, walletId = bankId),
            Transaction(amount = 45_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Sáng ăn bún bò Huế", timestamp = recentDay(0, 7, 20), source = TransactionSource.CHAT, walletId = cashId),
            Transaction(amount = 35_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Cà phê sữa đá Highlands", timestamp = recentDay(0, 8, 30), source = TransactionSource.MANUAL, walletId = eWalletId),

            // Previous 2 months for 6-month chart
            Transaction(amount = 9_000_000, type = TransactionType.INCOME, category = Category.THU_NHAP, note = "Lương & trợ cấp", timestamp = ts(-1, 2, 9, 0), source = TransactionSource.MANUAL, walletId = bankId),
            Transaction(amount = 2_720_000, type = TransactionType.EXPENSE, category = Category.HOA_DON, note = "Tiền trọ + điện nước", timestamp = ts(-1, 3, 19, 0), source = TransactionSource.MANUAL, walletId = bankId),
            Transaction(amount = 1_850_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Ăn uống tháng trước", timestamp = ts(-1, 18, 12, 0), source = TransactionSource.MANUAL, walletId = cashId),
            Transaction(amount = 620_000, type = TransactionType.EXPENSE, category = Category.MUA_SAM, note = "Mua đồ cá nhân", timestamp = ts(-1, 15, 16, 0), source = TransactionSource.MANUAL, walletId = eWalletId),
            Transaction(amount = 8_600_000, type = TransactionType.INCOME, category = Category.THU_NHAP, note = "Lương thực tập", timestamp = ts(-2, 1, 9, 0), source = TransactionSource.MANUAL, walletId = bankId),
            Transaction(amount = 4_900_000, type = TransactionType.EXPENSE, category = Category.HOA_DON, note = "Sinh hoạt phí tháng", timestamp = ts(-2, 12, 18, 0), source = TransactionSource.MANUAL, walletId = bankId),
        )
        insertAllTransactions(userId, txs)

        // Budgets
        upsertBudget(userId, Category.AN_UONG, 1_100_000L, currentYm)
        upsertBudget(userId, Category.MUA_SAM, 700_000L, currentYm)
        upsertBudget(userId, Category.DI_CHUYEN, 400_000L, currentYm)
        upsertBudget(userId, Category.HOA_DON, 3_000_000L, currentYm)

        // Saving goals
        saveGoal(
            userId,
            SavingGoal(
                name = "Mua Laptop đồ án",
                targetAmount = 20_000_000L,
                currentAmount = 9_500_000L,
                deadlineTimestamp = ts(6, 1, 0, 0),
                colorHex = "#0F766E",
            ),
        )
        saveGoal(
            userId,
            SavingGoal(
                name = "Quỹ dự phòng khẩn cấp",
                targetAmount = 10_000_000L,
                currentAmount = 6_200_000L,
                deadlineTimestamp = ts(4, 1, 0, 0),
                colorHex = "#2563EB",
            ),
        )

        // Recurring rule (next month's rent)
        val nextMonthCal = Calendar.getInstance().apply {
            add(Calendar.MONTH, 1)
            set(Calendar.DAY_OF_MONTH, 2)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
        }
        saveRecurringRule(
            userId,
            RecurringRule(
                walletId = bankId,
                title = "Tiền phòng trọ hàng tháng",
                amount = 2_400_000L,
                type = TransactionType.EXPENSE,
                category = Category.HOA_DON,
                frequency = RecurringFrequency.MONTHLY,
                nextRunTimestamp = nextMonthCal.timeInMillis,
                active = true,
            ),
        )

        ensureWelcomeChat(userId, fullName)
        return txs.size
    }

    suspend fun clearAllUserData(userId: String, fullName: String) {
        val now = System.currentTimeMillis()
        txDao.softDeleteAll(userId, now)
        budgetDao.softDeleteAll(userId, now)
        goalDao.softDeleteAll(userId, now)
        recurringDao.softDeleteAll(userId, now)
        chatDao.softDeleteAll(userId, now)
        ensureDefaultWallets(userId)
        ensureWelcomeChat(userId, fullName)
        syncEngine.scheduleBackgroundSync()
    }
}
