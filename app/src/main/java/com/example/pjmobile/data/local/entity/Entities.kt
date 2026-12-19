package com.example.pjmobile.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.pjmobile.domain.model.Budget
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.ChatMessage
import com.example.pjmobile.domain.model.ChatSender
import com.example.pjmobile.domain.model.DebtRecord
import com.example.pjmobile.domain.model.DebtType
import com.example.pjmobile.domain.model.PersonalNlpRule
import com.example.pjmobile.domain.model.RecurringFrequency
import com.example.pjmobile.domain.model.RecurringRule
import com.example.pjmobile.domain.model.SavingGoal
import com.example.pjmobile.domain.model.SyncStatus
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionMood
import com.example.pjmobile.domain.model.TransactionSource
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.Wallet
import com.example.pjmobile.domain.model.WalletType

@Entity(
    tableName = "wallets",
    indices = [Index(value = ["userId", "deletedAt"]), Index(value = ["userId", "syncStatus"])],
)
data class WalletEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val walletType: String,
    val initialBalance: Long,
    val colorHex: String,
    val isDefault: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncStatus: String = SyncStatus.PENDING.name,
) {
    fun toDomain(): Wallet = Wallet(
        id = id,
        name = name,
        type = WalletType.fromCode(walletType),
        initialBalance = initialBalance,
        colorHex = colorHex,
        isDefault = isDefault,
        createdAt = createdAt,
    )
}

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["userId", "deletedAt", "timestamp"]),
        Index(value = ["userId", "category"]),
        Index(value = ["userId", "syncStatus"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val walletId: String?,
    val toWalletId: String?,
    val amount: Long,
    val type: String,
    val category: String,
    val note: String,
    val timestamp: Long,
    val source: String,
    val receiptUrl: String? = null,
    val mood: String? = null,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncStatus: String = SyncStatus.PENDING.name,
) {
    fun toDomain(): Transaction = Transaction(
        id = id,
        amount = amount,
        type = TransactionType.fromCode(type),
        category = Category.fromCode(category),
        note = note,
        timestamp = timestamp,
        source = TransactionSource.fromCode(source),
        walletId = walletId,
        toWalletId = toWalletId,
        receiptUrl = receiptUrl,
        mood = TransactionMood.fromCode(mood),
        syncStatus = SyncStatus.fromCode(syncStatus),
    )
}

@Entity(
    tableName = "budgets",
    indices = [
        Index(value = ["userId", "monthYear", "deletedAt"]),
        Index(value = ["userId", "syncStatus"]),
    ],
)
data class BudgetEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val category: String,
    val limitAmount: Long,
    val monthYear: String,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncStatus: String = SyncStatus.PENDING.name,
) {
    fun toDomain(): Budget = Budget(
        id = id,
        category = Category.fromCode(category),
        limitAmount = limitAmount,
        monthYear = monthYear,
    )
}

@Entity(
    tableName = "saving_goals",
    indices = [Index(value = ["userId", "deletedAt"]), Index(value = ["userId", "syncStatus"])],
)
data class SavingGoalEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val targetAmount: Long,
    val currentAmount: Long,
    val deadlineTimestamp: Long?,
    val colorHex: String,
    val completed: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncStatus: String = SyncStatus.PENDING.name,
) {
    fun toDomain(): SavingGoal = SavingGoal(
        id = id,
        name = name,
        targetAmount = targetAmount,
        currentAmount = currentAmount,
        deadlineTimestamp = deadlineTimestamp,
        colorHex = colorHex,
        completed = completed,
        createdAt = createdAt,
    )
}

@Entity(
    tableName = "recurring_rules",
    indices = [Index(value = ["userId", "deletedAt"]), Index(value = ["userId", "syncStatus"])],
)
data class RecurringRuleEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val walletId: String?,
    val title: String,
    val amount: Long,
    val type: String,
    val category: String,
    val frequency: String,
    val nextRunTimestamp: Long,
    val active: Boolean,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncStatus: String = SyncStatus.PENDING.name,
) {
    fun toDomain(): RecurringRule = RecurringRule(
        id = id,
        walletId = walletId,
        title = title,
        amount = amount,
        type = TransactionType.fromCode(type),
        category = Category.fromCode(category),
        frequency = RecurringFrequency.fromCode(frequency),
        nextRunTimestamp = nextRunTimestamp,
        active = active,
    )
}

@Entity(
    tableName = "chat_messages",
    indices = [
        Index(value = ["userId", "deletedAt", "timestamp"]),
        Index(value = ["userId", "syncStatus"]),
    ],
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val sender: String,
    val text: String,
    val linkedTransactionId: String?,
    val metadata: String?,
    val timestamp: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncStatus: String = SyncStatus.PENDING.name,
) {
    fun toDomain(): ChatMessage = ChatMessage(
        id = id,
        sender = ChatSender.fromCode(sender),
        text = text,
        linkedTransactionId = linkedTransactionId,
        metadata = metadata,
        timestamp = timestamp,
    )
}

@Entity(
    tableName = "nlp_corrections",
    indices = [
        Index(value = ["userId", "normalizedPhrase"]),
        Index(value = ["userId", "updatedAt"]),
        Index(value = ["userId", "syncStatus"]),
    ],
)
data class NlpCorrectionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val normalizedPhrase: String,
    val displayPhrase: String,
    val intent: String,
    val category: String,
    val hitCount: Int = 1,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncStatus: String = SyncStatus.PENDING.name,
) {
    fun toDomain(): PersonalNlpRule = PersonalNlpRule(
        id = id,
        normalizedPhrase = normalizedPhrase,
        displayPhrase = displayPhrase,
        intent = intent,
        category = Category.fromCode(category),
        hitCount = hitCount,
        updatedAt = updatedAt,
    )
}

@Entity(
    tableName = "debts",
    indices = [
        Index(value = ["userId", "deletedAt", "isSettled"]),
        Index(value = ["userId", "createdAt"]),
        Index(value = ["userId", "syncStatus"]),
    ],
)
data class DebtEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val personName: String,
    val amount: Long,
    val type: String,
    val note: String,
    val groupTitle: String? = null,
    val dueDate: Long? = null,
    val isSettled: Boolean = false,
    val settledAt: Long? = null,
    val linkedTransactionId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncStatus: String = SyncStatus.PENDING.name,
) {
    fun toDomain(): DebtRecord = DebtRecord(
        id = id,
        personName = personName,
        amount = amount,
        type = DebtType.fromCode(type),
        note = note,
        groupTitle = groupTitle,
        dueDate = dueDate,
        isSettled = isSettled,
        settledAt = settledAt,
        linkedTransactionId = linkedTransactionId,
        createdAt = createdAt,
    )
}
