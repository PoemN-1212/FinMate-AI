package com.example.pjmobile.data.remote

import com.example.pjmobile.data.local.entity.BudgetEntity
import com.example.pjmobile.data.local.entity.ChatMessageEntity
import com.example.pjmobile.data.local.entity.DebtEntity
import com.example.pjmobile.data.local.entity.NlpCorrectionEntity
import com.example.pjmobile.data.local.entity.RecurringRuleEntity
import com.example.pjmobile.data.local.entity.SavingGoalEntity
import com.example.pjmobile.data.local.entity.TransactionEntity
import com.example.pjmobile.data.local.entity.WalletEntity
import com.example.pjmobile.domain.model.AccountStatus
import com.example.pjmobile.domain.model.AdminDashboardStats
import com.example.pjmobile.domain.model.AdminUserSummary
import com.example.pjmobile.domain.model.AuditLogItem
import com.example.pjmobile.domain.model.SyncStatus
import com.example.pjmobile.domain.model.User
import com.example.pjmobile.domain.model.UserRole
import com.google.gson.annotations.SerializedName

class SupabaseException(
    override val message: String,
    val statusCode: Int = 0,
    val errorCode: String? = null,
    val isNetworkError: Boolean = false,
) : Exception(message) {
    val isUnauthorized: Boolean get() = statusCode == 401
    val isForbidden: Boolean get() = statusCode == 403
}

data class SupabaseErrorDto(
    @SerializedName("message") val message: String? = null,
    @SerializedName("msg") val msg: String? = null,
    @SerializedName("error_description") val errorDescription: String? = null,
    @SerializedName("error") val error: String? = null,
    @SerializedName("code") val code: String? = null,
    @SerializedName("details") val details: String? = null,
    @SerializedName("hint") val hint: String? = null,
)

data class SupabaseAuthUserDto(
    @SerializedName("id") val id: String = "",
    @SerializedName("email") val email: String? = null,
    @SerializedName("user_metadata") val userMetadata: Map<String, Any?>? = null,
)

data class SupabaseAuthResponseDto(
    @SerializedName("access_token") val accessToken: String? = null,
    @SerializedName("refresh_token") val refreshToken: String? = null,
    @SerializedName("expires_in") val expiresIn: Long = 0L,
    @SerializedName("user") val user: SupabaseAuthUserDto? = null,
)

data class ProfileDto(
    @SerializedName("id") val id: String = "",
    @SerializedName("full_name") val fullName: String = "",
    @SerializedName("email") val email: String = "",
    @SerializedName("role") val role: String = "USER",
    @SerializedName("status") val status: String = "ACTIVE",
    @SerializedName("last_login_at") val lastLoginAt: Long = 0L,
    @SerializedName("created_at") val createdAt: Long = 0L,
    @SerializedName("updated_at") val updatedAt: Long = 0L,
) {
    fun toDomain(): User = User(
        id = id,
        fullName = fullName,
        email = email,
        role = UserRole.fromCode(role),
        status = AccountStatus.fromCode(status),
        lastLoginAt = lastLoginAt,
        createdAt = createdAt,
    )
}

data class AdminStatsDto(
    @SerializedName("total_users") val totalUsers: Int = 0,
    @SerializedName("active_users") val activeUsers: Int = 0,
    @SerializedName("locked_users") val lockedUsers: Int = 0,
    @SerializedName("admin_users") val adminUsers: Int = 0,
    @SerializedName("new_users_7d") val newUsers7d: Int = 0,
    @SerializedName("total_transactions") val totalTransactions: Long = 0L,
    @SerializedName("total_wallets") val totalWallets: Long = 0L,
    @SerializedName("total_goals") val totalGoals: Long = 0L,
) {
    fun toDomain() = AdminDashboardStats(
        totalUsers = totalUsers,
        activeUsers = activeUsers,
        lockedUsers = lockedUsers,
        adminUsers = adminUsers,
        newUsers7d = newUsers7d,
        totalTransactions = totalTransactions,
        totalWallets = totalWallets,
        totalGoals = totalGoals,
    )
}

data class AdminUserRowDto(
    @SerializedName("id") val id: String = "",
    @SerializedName("full_name") val fullName: String = "",
    @SerializedName("email") val email: String = "",
    @SerializedName("role") val role: String = "USER",
    @SerializedName("status") val status: String = "ACTIVE",
    @SerializedName("last_login_at") val lastLoginAt: Long = 0L,
    @SerializedName("created_at") val createdAt: Long = 0L,
    @SerializedName("transaction_count") val transactionCount: Long = 0L,
    @SerializedName("wallet_count") val walletCount: Long = 0L,
) {
    fun toDomain() = AdminUserSummary(
        id = id,
        fullName = fullName,
        email = email,
        role = UserRole.fromCode(role),
        status = AccountStatus.fromCode(status),
        lastLoginAt = lastLoginAt,
        createdAt = createdAt,
        transactionCount = transactionCount,
        walletCount = walletCount,
    )
}

data class AuditLogDto(
    @SerializedName("id") val id: String = "",
    @SerializedName("actor_email") val actorEmail: String = "",
    @SerializedName("action") val action: String = "",
    @SerializedName("target_info") val targetInfo: String = "",
    @SerializedName("created_at") val createdAt: Long = 0L,
) {
    fun toDomain() = AuditLogItem(
        id = id,
        actorEmail = actorEmail,
        action = action,
        targetInfo = targetInfo,
        createdAt = createdAt,
    )
}

// --- Sync DTOs (1:1 with Supabase PostgreSQL columns) ---

data class WalletSyncDto(
    @SerializedName("id") val id: String,
    @SerializedName("user_id") val userId: String,
    @SerializedName("name") val name: String,
    @SerializedName("wallet_type") val walletType: String,
    @SerializedName("initial_balance") val initialBalance: Long,
    @SerializedName("color_hex") val colorHex: String,
    @SerializedName("is_default") val isDefault: Boolean,
    @SerializedName("created_at") val createdAt: Long,
    @SerializedName("updated_at") val updatedAt: Long,
    @SerializedName("deleted_at") val deletedAt: Long?,
) {
    fun toEntity() = WalletEntity(
        id = id,
        userId = userId,
        name = name,
        walletType = walletType,
        initialBalance = initialBalance,
        colorHex = colorHex,
        isDefault = isDefault,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        syncStatus = SyncStatus.SYNCED.name,
    )

    companion object {
        fun fromEntity(e: WalletEntity) = WalletSyncDto(
            id = e.id,
            userId = e.userId,
            name = e.name,
            walletType = e.walletType,
            initialBalance = e.initialBalance,
            colorHex = e.colorHex,
            isDefault = e.isDefault,
            createdAt = e.createdAt,
            updatedAt = e.updatedAt,
            deletedAt = e.deletedAt,
        )
    }
}

data class TransactionSyncDto(
    @SerializedName("id") val id: String,
    @SerializedName("user_id") val userId: String,
    @SerializedName("wallet_id") val walletId: String?,
    @SerializedName("to_wallet_id") val toWalletId: String?,
    @SerializedName("amount") val amount: Long,
    @SerializedName("type") val type: String,
    @SerializedName("category") val category: String,
    @SerializedName("note") val note: String,
    @SerializedName("timestamp") val timestamp: Long,
    @SerializedName("source") val source: String,
    @SerializedName("receipt_url") val receiptUrl: String?,
    @SerializedName("updated_at") val updatedAt: Long,
    @SerializedName("deleted_at") val deletedAt: Long?,
) {
    fun toEntity() = TransactionEntity(
        id = id,
        userId = userId,
        walletId = walletId,
        toWalletId = toWalletId,
        amount = amount,
        type = type,
        category = category,
        note = note,
        timestamp = timestamp,
        source = source,
        receiptUrl = receiptUrl,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        syncStatus = SyncStatus.SYNCED.name,
    )

    companion object {
        fun fromEntity(e: TransactionEntity) = TransactionSyncDto(
            id = e.id,
            userId = e.userId,
            walletId = e.walletId,
            toWalletId = e.toWalletId,
            amount = e.amount,
            type = e.type,
            category = e.category,
            note = e.note,
            timestamp = e.timestamp,
            source = e.source,
            receiptUrl = e.receiptUrl,
            updatedAt = e.updatedAt,
            deletedAt = e.deletedAt,
        )
    }
}

data class BudgetSyncDto(
    @SerializedName("id") val id: String,
    @SerializedName("user_id") val userId: String,
    @SerializedName("category") val category: String,
    @SerializedName("limit_amount") val limitAmount: Long,
    @SerializedName("month_year") val monthYear: String,
    @SerializedName("updated_at") val updatedAt: Long,
    @SerializedName("deleted_at") val deletedAt: Long?,
) {
    fun toEntity() = BudgetEntity(
        id = id,
        userId = userId,
        category = category,
        limitAmount = limitAmount,
        monthYear = monthYear,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        syncStatus = SyncStatus.SYNCED.name,
    )

    companion object {
        fun fromEntity(e: BudgetEntity) = BudgetSyncDto(
            id = e.id,
            userId = e.userId,
            category = e.category,
            limitAmount = e.limitAmount,
            monthYear = e.monthYear,
            updatedAt = e.updatedAt,
            deletedAt = e.deletedAt,
        )
    }
}

data class SavingGoalSyncDto(
    @SerializedName("id") val id: String,
    @SerializedName("user_id") val userId: String,
    @SerializedName("name") val name: String,
    @SerializedName("target_amount") val targetAmount: Long,
    @SerializedName("current_amount") val currentAmount: Long,
    @SerializedName("deadline_timestamp") val deadlineTimestamp: Long?,
    @SerializedName("color_hex") val colorHex: String,
    @SerializedName("completed") val completed: Boolean,
    @SerializedName("created_at") val createdAt: Long,
    @SerializedName("updated_at") val updatedAt: Long,
    @SerializedName("deleted_at") val deletedAt: Long?,
) {
    fun toEntity() = SavingGoalEntity(
        id = id,
        userId = userId,
        name = name,
        targetAmount = targetAmount,
        currentAmount = currentAmount,
        deadlineTimestamp = deadlineTimestamp,
        colorHex = colorHex,
        completed = completed,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        syncStatus = SyncStatus.SYNCED.name,
    )

    companion object {
        fun fromEntity(e: SavingGoalEntity) = SavingGoalSyncDto(
            id = e.id,
            userId = e.userId,
            name = e.name,
            targetAmount = e.targetAmount,
            currentAmount = e.currentAmount,
            deadlineTimestamp = e.deadlineTimestamp,
            colorHex = e.colorHex,
            completed = e.completed,
            createdAt = e.createdAt,
            updatedAt = e.updatedAt,
            deletedAt = e.deletedAt,
        )
    }
}

data class RecurringRuleSyncDto(
    @SerializedName("id") val id: String,
    @SerializedName("user_id") val userId: String,
    @SerializedName("wallet_id") val walletId: String?,
    @SerializedName("title") val title: String,
    @SerializedName("amount") val amount: Long,
    @SerializedName("type") val type: String,
    @SerializedName("category") val category: String,
    @SerializedName("frequency") val frequency: String,
    @SerializedName("next_run_timestamp") val nextRunTimestamp: Long,
    @SerializedName("active") val active: Boolean,
    @SerializedName("updated_at") val updatedAt: Long,
    @SerializedName("deleted_at") val deletedAt: Long?,
) {
    fun toEntity() = RecurringRuleEntity(
        id = id,
        userId = userId,
        walletId = walletId,
        title = title,
        amount = amount,
        type = type,
        category = category,
        frequency = frequency,
        nextRunTimestamp = nextRunTimestamp,
        active = active,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        syncStatus = SyncStatus.SYNCED.name,
    )

    companion object {
        fun fromEntity(e: RecurringRuleEntity) = RecurringRuleSyncDto(
            id = e.id,
            userId = e.userId,
            walletId = e.walletId,
            title = e.title,
            amount = e.amount,
            type = e.type,
            category = e.category,
            frequency = e.frequency,
            nextRunTimestamp = e.nextRunTimestamp,
            active = e.active,
            updatedAt = e.updatedAt,
            deletedAt = e.deletedAt,
        )
    }
}

data class ChatMessageSyncDto(
    @SerializedName("id") val id: String,
    @SerializedName("user_id") val userId: String,
    @SerializedName("sender") val sender: String,
    @SerializedName("text") val text: String,
    @SerializedName("linked_transaction_id") val linkedTransactionId: String?,
    @SerializedName("metadata") val metadata: String?,
    @SerializedName("timestamp") val timestamp: Long,
    @SerializedName("updated_at") val updatedAt: Long,
    @SerializedName("deleted_at") val deletedAt: Long?,
) {
    fun toEntity() = ChatMessageEntity(
        id = id,
        userId = userId,
        sender = sender,
        text = text,
        linkedTransactionId = linkedTransactionId,
        metadata = metadata,
        timestamp = timestamp,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        syncStatus = SyncStatus.SYNCED.name,
    )

    companion object {
        fun fromEntity(e: ChatMessageEntity) = ChatMessageSyncDto(
            id = e.id,
            userId = e.userId,
            sender = e.sender,
            text = e.text,
            linkedTransactionId = e.linkedTransactionId,
            metadata = e.metadata,
            timestamp = e.timestamp,
            updatedAt = e.updatedAt,
            deletedAt = e.deletedAt,
        )
    }
}

data class DebtSyncDto(
    @SerializedName("id") val id: String,
    @SerializedName("user_id") val userId: String,
    @SerializedName("person_name") val personName: String,
    @SerializedName("amount") val amount: Long,
    @SerializedName("type") val type: String,
    @SerializedName("note") val note: String,
    @SerializedName("group_title") val groupTitle: String?,
    @SerializedName("due_date") val dueDate: Long?,
    @SerializedName("is_settled") val isSettled: Boolean,
    @SerializedName("settled_at") val settledAt: Long?,
    @SerializedName("linked_transaction_id") val linkedTransactionId: String?,
    @SerializedName("created_at") val createdAt: Long,
    @SerializedName("updated_at") val updatedAt: Long,
    @SerializedName("deleted_at") val deletedAt: Long?,
) {
    fun toEntity() = DebtEntity(
        id = id,
        userId = userId,
        personName = personName,
        amount = amount,
        type = type,
        note = note,
        groupTitle = groupTitle,
        dueDate = dueDate,
        isSettled = isSettled,
        settledAt = settledAt,
        linkedTransactionId = linkedTransactionId,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        syncStatus = SyncStatus.SYNCED.name,
    )

    companion object {
        fun fromEntity(e: DebtEntity) = DebtSyncDto(
            id = e.id,
            userId = e.userId,
            personName = e.personName,
            amount = e.amount,
            type = e.type,
            note = e.note,
            groupTitle = e.groupTitle,
            dueDate = e.dueDate,
            isSettled = e.isSettled,
            settledAt = e.settledAt,
            linkedTransactionId = e.linkedTransactionId,
            createdAt = e.createdAt,
            updatedAt = e.updatedAt,
            deletedAt = e.deletedAt,
        )
    }
}

data class NlpCorrectionSyncDto(
    @SerializedName("id") val id: String,
    @SerializedName("user_id") val userId: String,
    @SerializedName("normalized_phrase") val normalizedPhrase: String,
    @SerializedName("display_phrase") val displayPhrase: String,
    @SerializedName("intent") val intent: String,
    @SerializedName("category") val category: String,
    @SerializedName("hit_count") val hitCount: Int,
    @SerializedName("updated_at") val updatedAt: Long,
    @SerializedName("deleted_at") val deletedAt: Long?,
) {
    fun toEntity() = NlpCorrectionEntity(
        id = id,
        userId = userId,
        normalizedPhrase = normalizedPhrase,
        displayPhrase = displayPhrase,
        intent = intent,
        category = category,
        hitCount = hitCount,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        syncStatus = SyncStatus.SYNCED.name,
    )

    companion object {
        fun fromEntity(e: NlpCorrectionEntity) = NlpCorrectionSyncDto(
            id = e.id,
            userId = e.userId,
            normalizedPhrase = e.normalizedPhrase,
            displayPhrase = e.displayPhrase,
            intent = e.intent,
            category = e.category,
            hitCount = e.hitCount,
            updatedAt = e.updatedAt,
            deletedAt = e.deletedAt,
        )
    }
}
