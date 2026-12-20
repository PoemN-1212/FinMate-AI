package com.example.pjmobile.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.pjmobile.ai.ocr.ReceiptImageStore
import com.example.pjmobile.data.local.FinMateDatabase
import com.example.pjmobile.data.local.PreferencesManager
import com.example.pjmobile.data.remote.BudgetSyncDto
import com.example.pjmobile.data.remote.ChatMessageSyncDto
import com.example.pjmobile.data.remote.DebtSyncDto
import com.example.pjmobile.data.remote.NlpCorrectionSyncDto
import com.example.pjmobile.data.remote.RecurringRuleSyncDto
import com.example.pjmobile.data.remote.SavingGoalSyncDto
import com.example.pjmobile.data.remote.SupabaseClient
import com.example.pjmobile.data.remote.SupabaseException
import com.example.pjmobile.data.remote.TransactionSyncDto
import com.example.pjmobile.data.remote.WalletSyncDto
import com.example.pjmobile.domain.model.SyncStatus
import com.example.pjmobile.domain.model.SyncUiState
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SyncEngine(
    private val context: Context,
    private val db: FinMateDatabase,
    private val supabase: SupabaseClient,
    private val prefs: PreferencesManager,
    private val receiptImageStore: ReceiptImageStore = ReceiptImageStore(context),
) {
    private val mutex = Mutex()
    private val autoSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var debouncedSyncJob: Job? = null

    private val _syncState = MutableStateFlow(SyncUiState())
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    // Tracks whether Phase 6 tables (debts, nlp_corrections) exist on Supabase Cloud yet
    private val _phase6TablesReady = MutableStateFlow(true)
    val phase6TablesReady: StateFlow<Boolean> = _phase6TablesReady.asStateFlow()

    fun observePendingCount(userId: String): Flow<Int> {
        val coreFlow = combine(
            combine(
                db.walletDao().observePendingCount(userId),
                db.transactionDao().observePendingCount(userId),
                db.budgetDao().observePendingCount(userId),
            ) { a, b, c -> a + b + c },
            combine(
                db.savingGoalDao().observePendingCount(userId),
                db.recurringRuleDao().observePendingCount(userId),
                db.chatMessageDao().observePendingCount(userId),
            ) { d, e, f -> d + e + f },
        ) { left, right -> left + right }

        val phase6Flow = combine(
            db.debtDao().observePendingCount(userId),
            db.nlpCorrectionDao().observePendingCount(userId),
            _phase6TablesReady,
        ) { debts, nlp, ready -> if (ready) debts + nlp else 0 }

        return combine(coreFlow, phase6Flow) { core, extra -> core + extra }
    }

    /**
     * Enqueues a WorkManager background sync (for offline recovery) AND triggers a debounced
     * immediate sync (~700ms) so changes sync in near real-time whenever Internet is available.
     */
    fun scheduleBackgroundSync(userId: String? = null) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = OneTimeWorkRequestBuilder<FinMateSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, req)

        val resolvedUid = userId ?: prefs.getCachedUser()?.id
        if (!resolvedUid.isNullOrBlank()) {
            requestImmediateSync(resolvedUid)
        }
    }

    fun requestImmediateSync(userId: String, debounceMs: Long = 700L) {
        if (prefs.getAccessToken().isNullOrBlank()) return
        debouncedSyncJob?.cancel()
        debouncedSyncJob = autoSyncScope.launch {
            delay(debounceMs)
            syncNow(userId)
        }
    }

    suspend fun syncNow(userId: String): Result<Unit> = mutex.withLock {
        if (prefs.getAccessToken().isNullOrBlank()) {
            _syncState.value = _syncState.value.copy(isSyncing = false, isOffline = true)
            return Result.failure(SupabaseException("Chưa có token đồng bộ.", statusCode = 401))
        }

        _syncState.value = _syncState.value.copy(isSyncing = true, lastError = null)
        return try {
            val nowMs = System.currentTimeMillis()
            val lastSyncMs = prefs.getLastSyncAt(userId)
            // 5-second safety overlap prevents missing concurrent edits due to device clock skew
            val pullSinceMs = if (lastSyncMs > 0L) (lastSyncMs - 5_000L).coerceAtLeast(0L) else 0L

            // 1. PUSH pending changes in FK-safe order (wallets -> transactions -> rest)
            pushPending(userId)

            // 2. PULL remote changes newer than pullSinceMs (Last-Write-Wins merge)
            pullDelta(pullSinceMs)

            prefs.setLastSyncAt(userId, nowMs)
            _syncState.value = _syncState.value.copy(
                isSyncing = false,
                isOffline = false,
                lastSyncedAt = nowMs,
                lastError = null,
            )
            Result.success(Unit)
        } catch (e: SupabaseException) {
            _syncState.value = _syncState.value.copy(
                isSyncing = false,
                isOffline = e.isNetworkError,
                lastError = if (e.isNetworkError) null else e.message,
            )
            Result.failure(e)
        } catch (e: Exception) {
            _syncState.value = _syncState.value.copy(
                isSyncing = false,
                lastError = e.localizedMessage ?: "Lỗi đồng bộ không xác định.",
            )
            Result.failure(e)
        }
    }

    private suspend fun pushPending(userId: String) {
        // 1. Wallets first (FK parent of transactions & recurring_rules)
        val wallets = db.walletDao().getPendingSync(userId)
        if (wallets.isNotEmpty()) {
            supabase.upsertRows("wallets", wallets.map { WalletSyncDto.fromEntity(it) })
            db.walletDao().markSyncStatus(wallets.map { it.id }, SyncStatus.SYNCED.name)
        }

        // 2. Transactions (upload local OCR receipts + verify FK wallet IDs exist)
        val rawTransactions = db.transactionDao().getPendingSync(userId)
        if (rawTransactions.isNotEmpty()) {
            val preparedTxs = rawTransactions.map { tx ->
                var current = tx
                val url = current.receiptUrl
                if (current.deletedAt == null && url != null && url.startsWith(ReceiptImageStore.LOCAL_PREFIX)) {
                    val localFile = receiptImageStore.resolveLocalFile(url)
                    if (localFile != null) {
                        val uploadedPath = runCatching {
                            supabase.uploadReceiptImage(userId, current.id, localFile.readBytes())
                        }.getOrNull()
                        if (uploadedPath != null) {
                            current = current.copy(receiptUrl = uploadedPath)
                            db.transactionDao().upsert(current)
                        }
                    }
                }
                current
            }
            val txDtos = preparedTxs.map { TransactionSyncDto.fromEntity(it) }
            try {
                supabase.upsertRows("transactions", txDtos)
            } catch (e: SupabaseException) {
                // Backward compatibility: if SQL migration 002 hasn't been applied yet,
                // map new sources (DEBT / AUTO_BANK) -> MANUAL on wire so sync never stalls.
                if (e.errorCode == "23514" || e.message.contains("transactions_source_check", ignoreCase = true)) {
                    val legacyDtos = txDtos.map { dto ->
                        if (dto.source == "DEBT" || dto.source == "AUTO_BANK") dto.copy(source = "MANUAL") else dto
                    }
                    supabase.upsertRows("transactions", legacyDtos)
                } else {
                    throw e
                }
            }
            db.transactionDao().markSyncStatus(preparedTxs.map { it.id }, SyncStatus.SYNCED.name)
        }

        // 3. Budgets (push soft-deleted rows BEFORE active rows to satisfy partial unique index!)
        val budgets = db.budgetDao().getPendingSync(userId)
        if (budgets.isNotEmpty()) {
            val deletedBudgets = budgets.filter { it.deletedAt != null }
            val activeBudgets = budgets.filter { it.deletedAt == null }
            if (deletedBudgets.isNotEmpty()) {
                supabase.upsertRows("budgets", deletedBudgets.map { BudgetSyncDto.fromEntity(it) })
                db.budgetDao().markSyncStatus(deletedBudgets.map { it.id }, SyncStatus.SYNCED.name)
            }
            if (activeBudgets.isNotEmpty()) {
                supabase.upsertRows("budgets", activeBudgets.map { BudgetSyncDto.fromEntity(it) })
                db.budgetDao().markSyncStatus(activeBudgets.map { it.id }, SyncStatus.SYNCED.name)
            }
        }

        // 4. Saving Goals
        val goals = db.savingGoalDao().getPendingSync(userId)
        if (goals.isNotEmpty()) {
            supabase.upsertRows("saving_goals", goals.map { SavingGoalSyncDto.fromEntity(it) })
            db.savingGoalDao().markSyncStatus(goals.map { it.id }, SyncStatus.SYNCED.name)
        }

        // 5. Recurring Rules
        val rules = db.recurringRuleDao().getPendingSync(userId)
        if (rules.isNotEmpty()) {
            supabase.upsertRows("recurring_rules", rules.map { RecurringRuleSyncDto.fromEntity(it) })
            db.recurringRuleDao().markSyncStatus(rules.map { it.id }, SyncStatus.SYNCED.name)
        }

        // 6. Chat Messages
        val chats = db.chatMessageDao().getPendingSync(userId)
        if (chats.isNotEmpty()) {
            supabase.upsertRows("chat_messages", chats.map { ChatMessageSyncDto.fromEntity(it) })
            db.chatMessageDao().markSyncStatus(chats.map { it.id }, SyncStatus.SYNCED.name)
        }

        // 7 & 8. Phase 6 Cloud Tables: Debts & Personal NLP Corrections
        // Gracefully skip if SQL migration 002 hasn't been executed on Supabase yet (PGRST205 / 42P01)
        var phase6Missing = false
        val debts = db.debtDao().getPendingSync(userId)
        if (debts.isNotEmpty()) {
            try {
                supabase.upsertRows("debts", debts.map { DebtSyncDto.fromEntity(it) })
                db.debtDao().markSyncStatus(debts.map { it.id }, SyncStatus.SYNCED.name)
            } catch (e: SupabaseException) {
                if (isMissingTableError(e)) phase6Missing = true else throw e
            }
        }

        val nlpRules = db.nlpCorrectionDao().getPendingSync(userId)
        if (nlpRules.isNotEmpty() && !phase6Missing) {
            try {
                val deletedNlp = nlpRules.filter { it.deletedAt != null }
                val activeNlp = nlpRules.filter { it.deletedAt == null }
                if (deletedNlp.isNotEmpty()) {
                    supabase.upsertRows("nlp_corrections", deletedNlp.map { NlpCorrectionSyncDto.fromEntity(it) })
                    db.nlpCorrectionDao().markSyncStatus(deletedNlp.map { it.id }, SyncStatus.SYNCED.name)
                }
                if (activeNlp.isNotEmpty()) {
                    supabase.upsertRows("nlp_corrections", activeNlp.map { NlpCorrectionSyncDto.fromEntity(it) })
                    db.nlpCorrectionDao().markSyncStatus(activeNlp.map { it.id }, SyncStatus.SYNCED.name)
                }
            } catch (e: SupabaseException) {
                if (isMissingTableError(e)) phase6Missing = true else throw e
            }
        }
        if (!phase6Missing && (debts.isNotEmpty() || nlpRules.isNotEmpty())) {
            _phase6TablesReady.value = true
        } else if (phase6Missing) {
            _phase6TablesReady.value = false
        }
    }

    private suspend fun pullDelta(sinceMs: Long) {
        // Wallets
        val remoteWallets: List<WalletSyncDto> = supabase.pullRowsSince(
            "wallets",
            sinceMs,
            object : TypeToken<List<WalletSyncDto>>() {}.type,
        )
        for (dto in remoteWallets) {
            val local = db.walletDao().getById(dto.id)
            if (local == null || local.syncStatus == SyncStatus.SYNCED.name || dto.updatedAt >= local.updatedAt) {
                db.walletDao().upsert(dto.toEntity())
            }
        }

        // Transactions
        val remoteTx: List<TransactionSyncDto> = supabase.pullRowsSince(
            "transactions",
            sinceMs,
            object : TypeToken<List<TransactionSyncDto>>() {}.type,
        )
        for (dto in remoteTx) {
            val local = db.transactionDao().getById(dto.id)
            if (local == null || local.syncStatus == SyncStatus.SYNCED.name || dto.updatedAt >= local.updatedAt) {
                db.transactionDao().upsert(dto.toEntity())
            }
        }

        // Budgets
        val remoteBudgets: List<BudgetSyncDto> = supabase.pullRowsSince(
            "budgets",
            sinceMs,
            object : TypeToken<List<BudgetSyncDto>>() {}.type,
        )
        for (dto in remoteBudgets) {
            val local = db.budgetDao().getById(dto.id)
            if (local == null || local.syncStatus == SyncStatus.SYNCED.name || dto.updatedAt >= local.updatedAt) {
                db.budgetDao().upsert(dto.toEntity())
            }
        }

        // Saving Goals
        val remoteGoals: List<SavingGoalSyncDto> = supabase.pullRowsSince(
            "saving_goals",
            sinceMs,
            object : TypeToken<List<SavingGoalSyncDto>>() {}.type,
        )
        for (dto in remoteGoals) {
            val local = db.savingGoalDao().getById(dto.id)
            if (local == null || local.syncStatus == SyncStatus.SYNCED.name || dto.updatedAt >= local.updatedAt) {
                db.savingGoalDao().upsert(dto.toEntity())
            }
        }

        // Recurring Rules
        val remoteRules: List<RecurringRuleSyncDto> = supabase.pullRowsSince(
            "recurring_rules",
            sinceMs,
            object : TypeToken<List<RecurringRuleSyncDto>>() {}.type,
        )
        for (dto in remoteRules) {
            val local = db.recurringRuleDao().getById(dto.id)
            if (local == null || local.syncStatus == SyncStatus.SYNCED.name || dto.updatedAt >= local.updatedAt) {
                db.recurringRuleDao().upsert(dto.toEntity())
            }
        }

        // Chat Messages
        val remoteChats: List<ChatMessageSyncDto> = supabase.pullRowsSince(
            "chat_messages",
            sinceMs,
            object : TypeToken<List<ChatMessageSyncDto>>() {}.type,
        )
        for (dto in remoteChats) {
            val local = db.chatMessageDao().getById(dto.id)
            if (local == null || local.syncStatus == SyncStatus.SYNCED.name || dto.updatedAt >= local.updatedAt) {
                db.chatMessageDao().upsert(dto.toEntity())
            }
        }

        // Debts & Personal NLP (optional until migration 002 is run on Supabase)
        try {
            val remoteDebts: List<DebtSyncDto> = supabase.pullRowsSince(
                "debts",
                sinceMs,
                object : TypeToken<List<DebtSyncDto>>() {}.type,
            )
            for (dto in remoteDebts) {
                val local = db.debtDao().getById(dto.id)
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name || dto.updatedAt >= local.updatedAt) {
                    db.debtDao().upsert(dto.toEntity())
                }
            }

            val remoteNlp: List<NlpCorrectionSyncDto> = supabase.pullRowsSince(
                "nlp_corrections",
                sinceMs,
                object : TypeToken<List<NlpCorrectionSyncDto>>() {}.type,
            )
            for (dto in remoteNlp) {
                val local = db.nlpCorrectionDao().getById(dto.id)
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name || dto.updatedAt >= local.updatedAt) {
                    db.nlpCorrectionDao().upsert(dto.toEntity())
                }
            }
            _phase6TablesReady.value = true
        } catch (e: SupabaseException) {
            if (isMissingTableError(e)) {
                _phase6TablesReady.value = false
            } else {
                throw e
            }
        }
    }

    private fun isMissingTableError(e: SupabaseException): Boolean =
        e.errorCode == "PGRST205" ||
            e.errorCode == "42P01" ||
            e.statusCode == 404

    companion object {
        private const val WORK_NAME = "finmate_supabase_delta_sync"
    }
}
