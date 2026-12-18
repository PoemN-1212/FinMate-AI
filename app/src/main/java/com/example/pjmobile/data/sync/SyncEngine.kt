package com.example.pjmobile.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.pjmobile.data.local.FinMateDatabase
import com.example.pjmobile.data.local.PreferencesManager
import com.example.pjmobile.data.remote.BudgetSyncDto
import com.example.pjmobile.data.remote.ChatMessageSyncDto
import com.example.pjmobile.data.remote.RecurringRuleSyncDto
import com.example.pjmobile.data.remote.SavingGoalSyncDto
import com.example.pjmobile.data.remote.SupabaseClient
import com.example.pjmobile.data.remote.SupabaseException
import com.example.pjmobile.data.remote.TransactionSyncDto
import com.example.pjmobile.data.remote.WalletSyncDto
import com.example.pjmobile.domain.model.SyncStatus
import com.example.pjmobile.domain.model.SyncUiState
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SyncEngine(
    private val context: Context,
    private val db: FinMateDatabase,
    private val supabase: SupabaseClient,
    private val prefs: PreferencesManager,
) {
    private val mutex = Mutex()
    private val _syncState = MutableStateFlow(SyncUiState())
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    fun observePendingCount(userId: String): Flow<Int> = combine(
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

    fun scheduleBackgroundSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = OneTimeWorkRequestBuilder<FinMateSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, req)
    }

    suspend fun syncNow(userId: String): Result<Unit> = mutex.withLock {
        if (prefs.getAccessToken().isNullOrBlank()) {
            _syncState.value = _syncState.value.copy(isSyncing = false, isOffline = true)
            return Result.failure(SupabaseException("Chưa có token đồng bộ.", statusCode = 401))
        }

        _syncState.value = _syncState.value.copy(isSyncing = true, lastError = null)
        return try {
            val nowMs = System.currentTimeMillis()
            val sinceMs = prefs.getLastSyncAt(userId)

            // 1. PUSH pending changes in FK-safe order (wallets first)
            pushPending(userId)

            // 2. PULL remote changes newer than sinceMs (Last-Write-Wins merge)
            pullDelta(sinceMs)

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
        val wallets = db.walletDao().getPendingSync(userId)
        if (wallets.isNotEmpty()) {
            supabase.upsertRows("wallets", wallets.map { WalletSyncDto.fromEntity(it) })
            db.walletDao().markSyncStatus(wallets.map { it.id }, SyncStatus.SYNCED.name)
        }

        val transactions = db.transactionDao().getPendingSync(userId)
        if (transactions.isNotEmpty()) {
            supabase.upsertRows("transactions", transactions.map { TransactionSyncDto.fromEntity(it) })
            db.transactionDao().markSyncStatus(transactions.map { it.id }, SyncStatus.SYNCED.name)
        }

        val budgets = db.budgetDao().getPendingSync(userId)
        if (budgets.isNotEmpty()) {
            supabase.upsertRows("budgets", budgets.map { BudgetSyncDto.fromEntity(it) })
            db.budgetDao().markSyncStatus(budgets.map { it.id }, SyncStatus.SYNCED.name)
        }

        val goals = db.savingGoalDao().getPendingSync(userId)
        if (goals.isNotEmpty()) {
            supabase.upsertRows("saving_goals", goals.map { SavingGoalSyncDto.fromEntity(it) })
            db.savingGoalDao().markSyncStatus(goals.map { it.id }, SyncStatus.SYNCED.name)
        }

        val rules = db.recurringRuleDao().getPendingSync(userId)
        if (rules.isNotEmpty()) {
            supabase.upsertRows("recurring_rules", rules.map { RecurringRuleSyncDto.fromEntity(it) })
            db.recurringRuleDao().markSyncStatus(rules.map { it.id }, SyncStatus.SYNCED.name)
        }

        val chats = db.chatMessageDao().getPendingSync(userId)
        if (chats.isNotEmpty()) {
            supabase.upsertRows("chat_messages", chats.map { ChatMessageSyncDto.fromEntity(it) })
            db.chatMessageDao().markSyncStatus(chats.map { it.id }, SyncStatus.SYNCED.name)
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
    }

    companion object {
        private const val WORK_NAME = "finmate_supabase_delta_sync"
    }
}
