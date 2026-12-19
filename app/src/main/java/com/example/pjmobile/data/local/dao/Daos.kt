package com.example.pjmobile.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.pjmobile.data.local.entity.BudgetEntity
import com.example.pjmobile.data.local.entity.ChatMessageEntity
import com.example.pjmobile.data.local.entity.DebtEntity
import com.example.pjmobile.data.local.entity.NlpCorrectionEntity
import com.example.pjmobile.data.local.entity.RecurringRuleEntity
import com.example.pjmobile.data.local.entity.SavingGoalEntity
import com.example.pjmobile.data.local.entity.TransactionEntity
import com.example.pjmobile.data.local.entity.WalletEntity
import kotlinx.coroutines.flow.Flow

data class CategoryAggregateRow(
    val category: String,
    val total: Long,
    val txCount: Int,
)

@Dao
interface WalletDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WalletEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<WalletEntity>)

    @Query("SELECT * FROM wallets WHERE userId = :userId AND deletedAt IS NULL ORDER BY isDefault DESC, createdAt ASC")
    fun observeActive(userId: String): Flow<List<WalletEntity>>

    @Query("SELECT * FROM wallets WHERE userId = :userId AND deletedAt IS NULL ORDER BY isDefault DESC, createdAt ASC")
    suspend fun getActiveOnce(userId: String): List<WalletEntity>

    @Query("SELECT * FROM wallets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WalletEntity?

    @Query("SELECT * FROM wallets WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSync(userId: String): List<WalletEntity>

    @Query("UPDATE wallets SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markSyncStatus(ids: List<String>, status: String)

    @Query("SELECT COUNT(*) FROM wallets WHERE userId = :userId AND syncStatus != 'SYNCED'")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("UPDATE wallets SET deletedAt = :nowMs, updatedAt = :nowMs, syncStatus = 'PENDING' WHERE userId = :userId AND deletedAt IS NULL")
    suspend fun softDeleteAll(userId: String, nowMs: Long)
}

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TransactionEntity>)

    @Query("SELECT * FROM transactions WHERE userId = :userId AND deletedAt IS NULL ORDER BY timestamp DESC, updatedAt DESC")
    fun observeAllActive(userId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE userId = :userId AND deletedAt IS NULL ORDER BY timestamp DESC, updatedAt DESC")
    suspend fun getAllActiveOnce(userId: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionEntity?

    @Query(
        "SELECT COALESCE(SUM(amount), 0) FROM transactions " +
            "WHERE userId = :userId AND deletedAt IS NULL AND type = :type " +
            "AND (:category IS NULL OR category = :category) " +
            "AND timestamp >= :startMs AND timestamp < :endMs",
    )
    suspend fun sumByCategoryAndPeriod(
        userId: String,
        type: String,
        category: String?,
        startMs: Long,
        endMs: Long,
    ): Long

    @Query(
        "SELECT COUNT(*) FROM transactions " +
            "WHERE userId = :userId AND deletedAt IS NULL AND type = :type " +
            "AND (:category IS NULL OR category = :category) " +
            "AND timestamp >= :startMs AND timestamp < :endMs",
    )
    suspend fun countByCategoryAndPeriod(
        userId: String,
        type: String,
        category: String?,
        startMs: Long,
        endMs: Long,
    ): Int

    @Query(
        "SELECT category, COALESCE(SUM(amount), 0) AS total, COUNT(*) AS txCount FROM transactions " +
            "WHERE userId = :userId AND deletedAt IS NULL AND type = :type " +
            "AND timestamp >= :startMs AND timestamp < :endMs " +
            "GROUP BY category ORDER BY total DESC",
    )
    suspend fun groupTotalsByCategoryInPeriod(
        userId: String,
        type: String,
        startMs: Long,
        endMs: Long,
    ): List<CategoryAggregateRow>

    @Query("SELECT * FROM transactions WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSync(userId: String): List<TransactionEntity>

    @Query("UPDATE transactions SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markSyncStatus(ids: List<String>, status: String)

    @Query("SELECT COUNT(*) FROM transactions WHERE userId = :userId AND syncStatus != 'SYNCED'")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("UPDATE transactions SET deletedAt = :nowMs, updatedAt = :nowMs, syncStatus = 'PENDING' WHERE userId = :userId AND deletedAt IS NULL")
    suspend fun softDeleteAll(userId: String, nowMs: Long)
}

@Dao
interface BudgetDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: BudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<BudgetEntity>)

    @Query("SELECT * FROM budgets WHERE userId = :userId AND deletedAt IS NULL ORDER BY monthYear DESC, category ASC")
    fun observeAllActive(userId: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE userId = :userId AND monthYear = :monthYear AND deletedAt IS NULL ORDER BY category ASC")
    suspend fun getByMonthOnce(userId: String, monthYear: String): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE userId = :userId AND category = :category AND monthYear = :monthYear AND deletedAt IS NULL LIMIT 1")
    suspend fun getByCategoryAndMonth(userId: String, category: String, monthYear: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSync(userId: String): List<BudgetEntity>

    @Query("UPDATE budgets SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markSyncStatus(ids: List<String>, status: String)

    @Query("SELECT COUNT(*) FROM budgets WHERE userId = :userId AND syncStatus != 'SYNCED'")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("UPDATE budgets SET deletedAt = :nowMs, updatedAt = :nowMs, syncStatus = 'PENDING' WHERE userId = :userId AND deletedAt IS NULL")
    suspend fun softDeleteAll(userId: String, nowMs: Long)
}

@Dao
interface SavingGoalDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavingGoalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SavingGoalEntity>)

    @Query("SELECT * FROM saving_goals WHERE userId = :userId AND deletedAt IS NULL ORDER BY completed ASC, createdAt DESC")
    fun observeActive(userId: String): Flow<List<SavingGoalEntity>>

    @Query("SELECT * FROM saving_goals WHERE userId = :userId AND deletedAt IS NULL ORDER BY completed ASC, createdAt DESC")
    suspend fun getActiveOnce(userId: String): List<SavingGoalEntity>

    @Query("SELECT * FROM saving_goals WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SavingGoalEntity?

    @Query("SELECT * FROM saving_goals WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSync(userId: String): List<SavingGoalEntity>

    @Query("UPDATE saving_goals SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markSyncStatus(ids: List<String>, status: String)

    @Query("SELECT COUNT(*) FROM saving_goals WHERE userId = :userId AND syncStatus != 'SYNCED'")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("UPDATE saving_goals SET deletedAt = :nowMs, updatedAt = :nowMs, syncStatus = 'PENDING' WHERE userId = :userId AND deletedAt IS NULL")
    suspend fun softDeleteAll(userId: String, nowMs: Long)
}

@Dao
interface RecurringRuleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecurringRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<RecurringRuleEntity>)

    @Query("SELECT * FROM recurring_rules WHERE userId = :userId AND deletedAt IS NULL ORDER BY active DESC, nextRunTimestamp ASC")
    fun observeActive(userId: String): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rules WHERE userId = :userId AND deletedAt IS NULL AND active = 1 AND nextRunTimestamp <= :nowMs")
    suspend fun getDueRules(userId: String, nowMs: Long): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RecurringRuleEntity?

    @Query("SELECT * FROM recurring_rules WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSync(userId: String): List<RecurringRuleEntity>

    @Query("UPDATE recurring_rules SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markSyncStatus(ids: List<String>, status: String)

    @Query("SELECT COUNT(*) FROM recurring_rules WHERE userId = :userId AND syncStatus != 'SYNCED'")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("UPDATE recurring_rules SET deletedAt = :nowMs, updatedAt = :nowMs, syncStatus = 'PENDING' WHERE userId = :userId AND deletedAt IS NULL")
    suspend fun softDeleteAll(userId: String, nowMs: Long)
}

@Dao
interface ChatMessageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ChatMessageEntity>)

    @Query("SELECT * FROM chat_messages WHERE userId = :userId AND deletedAt IS NULL ORDER BY timestamp ASC, id ASC")
    fun observeActive(userId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT COUNT(*) FROM chat_messages WHERE userId = :userId AND deletedAt IS NULL")
    suspend fun countActive(userId: String): Int

    @Query("SELECT * FROM chat_messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ChatMessageEntity?

    @Query("UPDATE chat_messages SET linkedTransactionId = NULL, updatedAt = :nowMs, syncStatus = 'PENDING' WHERE userId = :userId AND linkedTransactionId = :transactionId")
    suspend fun unlinkTransaction(userId: String, transactionId: String, nowMs: Long)

    @Query("SELECT * FROM chat_messages WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSync(userId: String): List<ChatMessageEntity>

    @Query("UPDATE chat_messages SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markSyncStatus(ids: List<String>, status: String)

    @Query("SELECT COUNT(*) FROM chat_messages WHERE userId = :userId AND syncStatus != 'SYNCED'")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("UPDATE chat_messages SET deletedAt = :nowMs, updatedAt = :nowMs, syncStatus = 'PENDING' WHERE userId = :userId AND deletedAt IS NULL")
    suspend fun softDeleteAll(userId: String, nowMs: Long)
}

@Dao
interface NlpCorrectionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: NlpCorrectionEntity)

    @Query("SELECT * FROM nlp_corrections WHERE userId = :userId AND deletedAt IS NULL ORDER BY hitCount DESC, updatedAt DESC")
    fun observeAll(userId: String): Flow<List<NlpCorrectionEntity>>

    @Query("SELECT * FROM nlp_corrections WHERE userId = :userId AND deletedAt IS NULL ORDER BY hitCount DESC, updatedAt DESC")
    suspend fun getAllOnce(userId: String): List<NlpCorrectionEntity>

    @Query("SELECT * FROM nlp_corrections WHERE userId = :userId AND normalizedPhrase = :phrase AND deletedAt IS NULL LIMIT 1")
    suspend fun findExact(userId: String, phrase: String): NlpCorrectionEntity?

    @Query("SELECT * FROM nlp_corrections WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): NlpCorrectionEntity?

    @Query("UPDATE nlp_corrections SET hitCount = hitCount + 1, updatedAt = :nowMs, syncStatus = 'PENDING' WHERE id = :id")
    suspend fun incrementHit(id: String, nowMs: Long)

    @Query("UPDATE nlp_corrections SET deletedAt = :nowMs, updatedAt = :nowMs, syncStatus = 'PENDING' WHERE id = :id")
    suspend fun softDeleteById(id: String, nowMs: Long)

    @Query("UPDATE nlp_corrections SET deletedAt = :nowMs, updatedAt = :nowMs, syncStatus = 'PENDING' WHERE userId = :userId AND deletedAt IS NULL")
    suspend fun softDeleteAllForUser(userId: String, nowMs: Long)

    @Query("SELECT * FROM nlp_corrections WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSync(userId: String): List<NlpCorrectionEntity>

    @Query("UPDATE nlp_corrections SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markSyncStatus(ids: List<String>, status: String)

    @Query("SELECT COUNT(*) FROM nlp_corrections WHERE userId = :userId AND syncStatus != 'SYNCED'")
    fun observePendingCount(userId: String): Flow<Int>
}

@Dao
interface DebtDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DebtEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<DebtEntity>)

    @Query("SELECT * FROM debts WHERE userId = :userId AND deletedAt IS NULL ORDER BY isSettled ASC, createdAt DESC")
    fun observeActive(userId: String): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts WHERE userId = :userId AND deletedAt IS NULL ORDER BY isSettled ASC, createdAt DESC")
    suspend fun getActiveOnce(userId: String): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DebtEntity?

    @Query("SELECT * FROM debts WHERE userId = :userId AND syncStatus != 'SYNCED'")
    suspend fun getPendingSync(userId: String): List<DebtEntity>

    @Query("UPDATE debts SET syncStatus = :status WHERE id IN (:ids)")
    suspend fun markSyncStatus(ids: List<String>, status: String)

    @Query("SELECT COUNT(*) FROM debts WHERE userId = :userId AND syncStatus != 'SYNCED'")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("UPDATE debts SET deletedAt = :nowMs, updatedAt = :nowMs, syncStatus = 'PENDING' WHERE userId = :userId AND deletedAt IS NULL")
    suspend fun softDeleteAll(userId: String, nowMs: Long)
}
