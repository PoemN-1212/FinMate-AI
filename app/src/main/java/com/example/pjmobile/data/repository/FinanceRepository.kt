package com.example.pjmobile.data.repository

import com.example.pjmobile.data.local.FinMateDatabase
import com.example.pjmobile.data.local.entity.BudgetEntity
import com.example.pjmobile.data.local.entity.ChatMessageEntity
import com.example.pjmobile.data.local.entity.DebtEntity
import com.example.pjmobile.data.local.entity.NlpCorrectionEntity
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
import com.example.pjmobile.domain.model.DebtRecord
import com.example.pjmobile.domain.model.DebtType
import com.example.pjmobile.domain.model.MonthlyTotal
import com.example.pjmobile.domain.model.RecurringFrequency
import com.example.pjmobile.domain.model.RecurringRule
import com.example.pjmobile.domain.model.SavingGoal
import com.example.pjmobile.domain.model.SyncStatus
import com.example.pjmobile.domain.model.TimeBounds
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionMood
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

data class SplitBillParticipant(
    val name: String,
    val shareAmount: Long,
)

class FinanceRepository(
    private val db: FinMateDatabase,
    private val syncEngine: SyncEngine,
    private val onTransactionSaved: (suspend (userId: String, tx: Transaction) -> Unit)? = null,
    private val onBalanceChanged: (() -> Unit)? = null,
) {
    private val walletDao = db.walletDao()
    private val txDao = db.transactionDao()
    private val budgetDao = db.budgetDao()
    private val goalDao = db.savingGoalDao()
    private val recurringDao = db.recurringRuleDao()
    private val chatDao = db.chatMessageDao()
    private val debtDao = db.debtDao()
    private val nlpCorrectionDao = db.nlpCorrectionDao()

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

    suspend fun getWalletsOnce(userId: String): List<Wallet> =
        walletDao.getActiveOnce(userId).map { it.toDomain() }

    suspend fun getDefaultWalletName(userId: String): String =
        walletDao.getActiveOnce(userId).firstOrNull()?.name ?: "Tiền mặt"

    suspend fun getTotalBalanceOnce(userId: String): Long {
        val wallets = walletDao.getActiveOnce(userId)
        val txs = txDao.getAllActiveOnce(userId)
        val base = wallets.sumOf { it.initialBalance }
        val flow = txs.sumOf { tx ->
            when (TransactionType.fromCode(tx.type)) {
                TransactionType.INCOME -> tx.amount
                TransactionType.EXPENSE -> -tx.amount
                TransactionType.TRANSFER -> 0L
            }
        }
        return base + flow
    }

    suspend fun getSavingGoalsOnce(userId: String): List<SavingGoal> =
        goalDao.getActiveOnce(userId).map { it.toDomain() }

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
            mood = tx.mood?.name,
            updatedAt = now,
            deletedAt = null,
            syncStatus = SyncStatus.PENDING.name,
        )
        txDao.upsert(entity)
        syncEngine.scheduleBackgroundSync()
        val domain = entity.toDomain()
        onTransactionSaved?.invoke(userId, domain)
        onBalanceChanged?.invoke()
        return domain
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
                mood = tx.mood?.name,
                updatedAt = now + idx,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING.name,
            )
        }
        txDao.upsertAll(entities)
        syncEngine.scheduleBackgroundSync()
        onBalanceChanged?.invoke()
        return entities.size
    }

    suspend fun deleteTransaction(userId: String, transactionId: String) {
        val existing = txDao.getById(transactionId) ?: return
        val now = System.currentTimeMillis()
        txDao.upsert(existing.copy(deletedAt = now, updatedAt = now, syncStatus = SyncStatus.PENDING.name))
        chatDao.unlinkTransaction(userId, transactionId, now)
        syncEngine.scheduleBackgroundSync()
        onBalanceChanged?.invoke()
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
        if (generated > 0) {
            syncEngine.scheduleBackgroundSync()
            onBalanceChanged?.invoke()
        }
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
                text = "Xin chào $fullName! Mình là Trợ lý FinMate — bạn có thể nhắn tự nhiên hoặc bấm nút Mic nói để mình xử lý ngay:\n\n" +
                    "• Ghi nhanh thu/chi: \"sáng ăn bún bò 45k\", \"đổ xăng 60k\", \"nhận lương 12tr5\"\n" +
                    "• Tự tạo sổ nợ, ngân sách, mục tiêu, định kỳ & chuyển ví:\n" +
                    "   – \"cho Minh Khôi vay 200k tiền lẩu\"\n" +
                    "   – \"đặt ngân sách ăn uống 2tr\"\n" +
                    "   – \"tạo mục tiêu mua iPad 15tr trong 6 tháng\"\n" +
                    "   – \"chuyển 1tr từ ngân hàng sang tiền mặt\"\n" +
                    "• Hỏi số liệu & tư vấn: \"tháng này ăn uống hết bao nhiêu?\", \"ai đang nợ mình?\", \"quy tắc 50/30/20 là gì?\"",
                linkedTransactionId = null,
                metadata = "Trợ lý FinMate · Action Agent",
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

    // ==================== DEBTS & SPLIT BILL ====================

    fun observeDebts(userId: String): Flow<List<DebtRecord>> =
        debtDao.observeActive(userId).map { list -> list.map { it.toDomain() } }

    suspend fun getDebtsOnce(userId: String): List<DebtRecord> =
        debtDao.getActiveOnce(userId).map { it.toDomain() }

    suspend fun saveDebt(userId: String, debt: DebtRecord) {
        val now = System.currentTimeMillis()
        val existing = debtDao.getById(debt.id)
        debtDao.upsert(
            DebtEntity(
                id = debt.id,
                userId = userId,
                personName = debt.personName.trim(),
                amount = debt.amount,
                type = debt.type.name,
                note = debt.note.trim(),
                groupTitle = debt.groupTitle?.trim()?.takeIf { it.isNotEmpty() },
                dueDate = debt.dueDate,
                isSettled = debt.isSettled,
                settledAt = debt.settledAt,
                linkedTransactionId = debt.linkedTransactionId,
                createdAt = existing?.createdAt ?: debt.createdAt,
                updatedAt = now,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING.name,
            ),
        )
        syncEngine.scheduleBackgroundSync(userId)
    }

    suspend fun settleDebt(
        userId: String,
        debtId: String,
        recordTransaction: Boolean,
        walletId: String?,
    ): DebtRecord? {
        val existing = debtDao.getById(debtId) ?: return null
        val now = System.currentTimeMillis()
        val debtType = DebtType.fromCode(existing.type)
        var linkedTxId = existing.linkedTransactionId
        if (recordTransaction) {
            val txType = if (debtType == DebtType.LEND) TransactionType.INCOME else TransactionType.EXPENSE
            val txCat = if (debtType == DebtType.LEND) Category.THU_NHAP else Category.KHAC
            val notePrefix = if (debtType == DebtType.LEND) "Thu nợ từ ${existing.personName}" else "Trả nợ cho ${existing.personName}"
            val fullNote = if (existing.note.isNotBlank()) "$notePrefix (${existing.note})" else notePrefix
            val savedTx = saveTransaction(
                userId = userId,
                tx = Transaction(
                    amount = existing.amount,
                    type = txType,
                    category = txCat,
                    note = fullNote.take(90),
                    timestamp = now,
                    source = TransactionSource.DEBT,
                    walletId = walletId,
                ),
            )
            linkedTxId = savedTx.id
        }
        val updated = existing.copy(
            isSettled = true,
            settledAt = now,
            linkedTransactionId = linkedTxId,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING.name,
        )
        debtDao.upsert(updated)
        syncEngine.scheduleBackgroundSync(userId)
        return updated.toDomain()
    }

    suspend fun reopenDebt(debtId: String) {
        val existing = debtDao.getById(debtId) ?: return
        val now = System.currentTimeMillis()
        debtDao.upsert(existing.copy(isSettled = false, settledAt = null, updatedAt = now, syncStatus = SyncStatus.PENDING.name))
        syncEngine.scheduleBackgroundSync(existing.userId)
    }

    suspend fun deleteDebt(debtId: String) {
        val existing = debtDao.getById(debtId) ?: return
        val now = System.currentTimeMillis()
        debtDao.upsert(existing.copy(deletedAt = now, updatedAt = now, syncStatus = SyncStatus.PENDING.name))
        syncEngine.scheduleBackgroundSync(existing.userId)
    }

    suspend fun createSplitBill(
        userId: String,
        billTitle: String,
        paidByMe: Boolean,
        participants: List<SplitBillParticipant>,
        myShareAmount: Long,
        logMyShareAsExpense: Boolean,
        category: Category,
        walletId: String?,
    ): Int {
        val now = System.currentTimeMillis()
        val cleanTitle = billTitle.trim().ifBlank { "Chia tiền nhóm" }
        val valid = participants.filter { it.name.isNotBlank() && it.shareAmount > 0L }
        val debtType = if (paidByMe) DebtType.LEND else DebtType.BORROW
        val entities = valid.mapIndexed { idx, p ->
            DebtEntity(
                id = newUuid(),
                userId = userId,
                personName = p.name.trim(),
                amount = p.shareAmount,
                type = debtType.name,
                note = "Chia bill: $cleanTitle",
                groupTitle = cleanTitle,
                dueDate = now + 7L * 24L * 3600_000L,
                isSettled = false,
                settledAt = null,
                linkedTransactionId = null,
                createdAt = now + idx,
                updatedAt = now + idx,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING.name,
            )
        }
        if (entities.isNotEmpty()) {
            debtDao.upsertAll(entities)
            syncEngine.scheduleBackgroundSync(userId)
        }
        if (logMyShareAsExpense && myShareAmount > 0L) {
            saveTransaction(
                userId = userId,
                tx = Transaction(
                    amount = myShareAmount,
                    type = TransactionType.EXPENSE,
                    category = category,
                    note = "$cleanTitle (Phần của mình)",
                    timestamp = now,
                    source = TransactionSource.DEBT,
                    walletId = walletId,
                ),
            )
        }
        return entities.size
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

            // Expenses (covers all 9 categories + AUTO_BANK/OCR/CHAT/MANUAL/RECURRING/DEBT + Latte Factor + Stress Mood + Weekend Night Heatmap + Anomaly spike!)
            Transaction(amount = 2_400_000, type = TransactionType.EXPENSE, category = Category.HOA_DON, note = "Tiền phòng trọ tháng ${currentYm.month}", timestamp = ts(0, 2, 19, 0), source = TransactionSource.RECURRING, walletId = bankId, mood = TransactionMood.ESSENTIAL),
            Transaction(amount = 340_000, type = TransactionType.EXPENSE, category = Category.HOA_DON, note = "Tiền điện nước & wifi", timestamp = ts(0, 3, 20, 15), source = TransactionSource.OCR, walletId = eWalletId, mood = TransactionMood.ESSENTIAL),
            Transaction(amount = 450_000, type = TransactionType.EXPENSE, category = Category.HOC_TAP, note = "Sách chuyên ngành Android & Edge AI", timestamp = recentDay(8, 14, 20), source = TransactionSource.OCR, walletId = bankId, mood = TransactionMood.ESSENTIAL),
            Transaction(amount = 320_000, type = TransactionType.EXPENSE, category = Category.MUA_SAM, note = "Áo khoác gió Uniqlo Shopee", timestamp = recentDay(6, 21, 15), source = TransactionSource.AUTO_BANK, walletId = bankId, mood = TransactionMood.STRESS),
            Transaction(amount = 460_000, type = TransactionType.EXPENSE, category = Category.MUA_SAM, note = "Bách Hóa Xanh & đồ gia dụng", timestamp = recentDay(3, 18, 30), source = TransactionSource.OCR, walletId = eWalletId, mood = TransactionMood.ESSENTIAL),
            Transaction(amount = 145_000, type = TransactionType.EXPENSE, category = Category.MUA_SAM, note = "Săn sale ốp lưng & phụ kiện TikTok Shop", timestamp = recentDay(2, 22, 10), source = TransactionSource.AUTO_BANK, walletId = eWalletId, mood = TransactionMood.STRESS),
            Transaction(amount = 190_000, type = TransactionType.EXPENSE, category = Category.GIAI_TRI, note = "Vé xem phim CGV cuối tuần", timestamp = recentDay(5, 20, 30), source = TransactionSource.MANUAL, walletId = eWalletId, mood = TransactionMood.SOCIAL),
            Transaction(amount = 115_000, type = TransactionType.EXPENSE, category = Category.SUC_KHOE, note = "Mua vitamin & thuốc cảm nhà thuốc Long Châu", timestamp = recentDay(7, 17, 10), source = TransactionSource.MANUAL, walletId = cashId, mood = TransactionMood.ESSENTIAL),
            Transaction(amount = 75_000, type = TransactionType.EXPENSE, category = Category.DI_CHUYEN, note = "Đổ xăng A95 đầy bình", timestamp = recentDay(4, 7, 30), source = TransactionSource.CHAT, walletId = cashId, mood = TransactionMood.ESSENTIAL),
            Transaction(amount = 42_000, type = TransactionType.EXPENSE, category = Category.DI_CHUYEN, note = "GrabBike đi học sáng", timestamp = recentDay(2, 7, 15), source = TransactionSource.AUTO_BANK, walletId = eWalletId, mood = TransactionMood.ESSENTIAL),
            Transaction(amount = 58_000, type = TransactionType.EXPENSE, category = Category.DI_CHUYEN, note = "Đặt Xanh SM về nhà trời mưa", timestamp = recentDay(1, 21, 45), source = TransactionSource.CHAT, walletId = eWalletId, mood = TransactionMood.STRESS),

            // Food (creates a 6-day active streak + strong Latte Factor + Mood Stress > Essential + 1 Z-score anomaly spike!)
            Transaction(amount = 55_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Cơm trưa văn phòng", timestamp = recentDay(5, 12, 15), source = TransactionSource.MANUAL, walletId = cashId, mood = TransactionMood.ESSENTIAL),
            Transaction(amount = 52_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Trà sữa Katinat chiều", timestamp = recentDay(4, 15, 20), source = TransactionSource.CHAT, walletId = eWalletId, mood = TransactionMood.HAPPY),
            Transaction(amount = 48_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Phở bò tái nạm", timestamp = recentDay(3, 8, 10), source = TransactionSource.CHAT, walletId = cashId, mood = TransactionMood.ESSENTIAL),
            Transaction(amount = 65_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Cơm tấm sườn bì chả", timestamp = recentDay(2, 12, 20), source = TransactionSource.CHAT, walletId = cashId, mood = TransactionMood.HAPPY),
            Transaction(amount = 62_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Trà sữa Phúc Long giải stress", timestamp = recentDay(1, 21, 15), source = TransactionSource.AUTO_BANK, walletId = eWalletId, mood = TransactionMood.STRESS),
            Transaction(amount = 680_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Tiệc lẩu hải sản liên hoan nhóm", timestamp = recentDay(1, 20, 0), source = TransactionSource.DEBT, walletId = bankId, mood = TransactionMood.SOCIAL),
            Transaction(amount = 45_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Sáng ăn bún bò Huế", timestamp = recentDay(0, 7, 20), source = TransactionSource.CHAT, walletId = cashId, mood = TransactionMood.ESSENTIAL),
            Transaction(amount = 55_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Cà phê sữa đá Highlands", timestamp = recentDay(0, 8, 30), source = TransactionSource.AUTO_BANK, walletId = eWalletId, mood = TransactionMood.STRESS),
            Transaction(amount = 38_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Ăn vặt bánh tráng & nước GS25", timestamp = recentDay(0, 16, 15), source = TransactionSource.MANUAL, walletId = cashId, mood = TransactionMood.HAPPY),

            // Previous 2 months for 6-month chart
            Transaction(amount = 9_000_000, type = TransactionType.INCOME, category = Category.THU_NHAP, note = "Lương & trợ cấp", timestamp = ts(-1, 2, 9, 0), source = TransactionSource.MANUAL, walletId = bankId),
            Transaction(amount = 2_720_000, type = TransactionType.EXPENSE, category = Category.HOA_DON, note = "Tiền trọ + điện nước", timestamp = ts(-1, 3, 19, 0), source = TransactionSource.MANUAL, walletId = bankId),
            Transaction(amount = 1_850_000, type = TransactionType.EXPENSE, category = Category.AN_UONG, note = "Ăn uống tháng trước", timestamp = ts(-1, 18, 12, 0), source = TransactionSource.MANUAL, walletId = cashId),
            Transaction(amount = 620_000, type = TransactionType.EXPENSE, category = Category.MUA_SAM, note = "Mua đồ cá nhân", timestamp = ts(-1, 15, 16, 0), source = TransactionSource.MANUAL, walletId = eWalletId),
            Transaction(amount = 8_600_000, type = TransactionType.INCOME, category = Category.THU_NHAP, note = "Lương thực tập", timestamp = ts(-2, 1, 9, 0), source = TransactionSource.MANUAL, walletId = bankId),
            Transaction(amount = 4_900_000, type = TransactionType.EXPENSE, category = Category.HOA_DON, note = "Sinh hoạt phí tháng", timestamp = ts(-2, 12, 18, 0), source = TransactionSource.MANUAL, walletId = bankId),
        )
        insertAllTransactions(userId, txs)

        // Budgets (shows Safe green, Near 80% warning, and Over 100% red!)
        upsertBudget(userId, Category.AN_UONG, 1_200_000L, currentYm)
        upsertBudget(userId, Category.MUA_SAM, 800_000L, currentYm)
        upsertBudget(userId, Category.DI_CHUYEN, 400_000L, currentYm)
        upsertBudget(userId, Category.HOA_DON, 3_000_000L, currentYm)
        upsertBudget(userId, Category.GIAI_TRI, 350_000L, currentYm)

        // Saving goals (with explicit deadlines for AI Goal Coach!)
        saveGoal(
            userId,
            SavingGoal(
                name = "Mua Laptop đồ án AI",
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
                currentAmount = 6_800_000L,
                deadlineTimestamp = ts(4, 1, 0, 0),
                colorHex = "#2563EB",
            ),
        )
        saveGoal(
            userId,
            SavingGoal(
                name = "Du lịch Đà Lạt cùng nhóm",
                targetAmount = 5_000_000L,
                currentAmount = 1_200_000L,
                deadlineTimestamp = now + 45L * 24L * 3600_000L,
                colorHex = "#D97706",
            ),
        )

        // Recurring rules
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
        saveRecurringRule(
            userId,
            RecurringRule(
                walletId = eWalletId,
                title = "Gói Internet & 4G hàng tháng",
                amount = 220_000L,
                type = TransactionType.EXPENSE,
                category = Category.HOA_DON,
                frequency = RecurringFrequency.MONTHLY,
                nextRunTimestamp = nextMonthCal.timeInMillis + 2L * 86_400_000L,
                active = true,
            ),
        )

        // Sample Debts (Split Bill & Peer Loan — ready for Offline VietQR & Settle!)
        debtDao.upsertAll(
            listOf(
                DebtEntity(
                    id = newUuid(),
                    userId = userId,
                    personName = "Minh Khôi",
                    amount = 170_000L,
                    type = DebtType.LEND.name,
                    note = "Chia bill: Tiệc lẩu hải sản nhóm đồ án",
                    groupTitle = "Tiệc lẩu hải sản",
                    dueDate = now + 5L * 24L * 3600_000L,
                    isSettled = false,
                    createdAt = now - 86_400_000L,
                    updatedAt = now,
                ),
                DebtEntity(
                    id = newUuid(),
                    userId = userId,
                    personName = "Hoàng Nam",
                    amount = 170_000L,
                    type = DebtType.LEND.name,
                    note = "Chia bill: Tiệc lẩu hải sản nhóm đồ án",
                    groupTitle = "Tiệc lẩu hải sản",
                    dueDate = now + 5L * 24L * 3600_000L,
                    isSettled = false,
                    createdAt = now - 86_000_000L,
                    updatedAt = now + 1,
                ),
                DebtEntity(
                    id = newUuid(),
                    userId = userId,
                    personName = "Ngọc Anh",
                    amount = 55_000L,
                    type = DebtType.BORROW.name,
                    note = "Đặt chung trà sữa Phúc Long",
                    groupTitle = null,
                    dueDate = now + 3L * 24L * 3600_000L,
                    isSettled = false,
                    createdAt = now - 43_200_000L,
                    updatedAt = now + 2,
                ),
                DebtEntity(
                    id = newUuid(),
                    userId = userId,
                    personName = "Thanh Thảo",
                    amount = 250_000L,
                    type = DebtType.LEND.name,
                    note = "Ứng tiền in áo nhóm thuyết trình",
                    groupTitle = "Áo nhóm đồ án",
                    dueDate = now - 2L * 86_400_000L,
                    isSettled = true,
                    settledAt = now - 86_400_000L,
                    createdAt = now - 5L * 86_400_000L,
                    updatedAt = now + 3,
                ),
            ),
        )

        // Sample Personal NLP Corrections (On-Device Personalization memory)
        val sampleNlp = listOf(
            Triple("cf chieu", "cf chiều", Category.AN_UONG),
            Triple("gui xe truong", "gửi xe trường", Category.DI_CHUYEN),
            Triple("in tai lieu do an", "in tài liệu đồ án", Category.HOC_TAP),
        )
        sampleNlp.forEachIndexed { idx, (norm, display, cat) ->
            if (nlpCorrectionDao.findExact(userId, norm) == null) {
                nlpCorrectionDao.upsert(
                    NlpCorrectionEntity(
                        id = newUuid(),
                        userId = userId,
                        normalizedPhrase = norm,
                        displayPhrase = display,
                        intent = "LOG_EXPENSE",
                        category = cat.name,
                        hitCount = 4 - idx,
                        updatedAt = now + idx,
                    ),
                )
            }
        }

        ensureWelcomeChat(userId, fullName)
        syncEngine.scheduleBackgroundSync(userId)
        return txs.size
    }

    suspend fun clearAllUserData(userId: String, fullName: String) {
        val now = System.currentTimeMillis()
        txDao.softDeleteAll(userId, now)
        budgetDao.softDeleteAll(userId, now)
        goalDao.softDeleteAll(userId, now)
        recurringDao.softDeleteAll(userId, now)
        chatDao.softDeleteAll(userId, now)
        debtDao.softDeleteAll(userId, now)
        ensureDefaultWallets(userId)
        ensureWelcomeChat(userId, fullName)
        syncEngine.scheduleBackgroundSync()
        onBalanceChanged?.invoke()
    }
}
