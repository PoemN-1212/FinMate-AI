package com.example.pjmobile.domain.model

import java.util.UUID

fun newUuid(): String = UUID.randomUUID().toString()

data class Wallet(
    val id: String = newUuid(),
    val name: String,
    val type: WalletType,
    val initialBalance: Long = 0L,
    val colorHex: String = "#0F766E",
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

data class WalletWithBalance(
    val wallet: Wallet,
    val currentBalance: Long,
)

data class Transaction(
    val id: String = newUuid(),
    val amount: Long,
    val type: TransactionType,
    val category: Category,
    val note: String,
    val timestamp: Long,
    val source: TransactionSource = TransactionSource.MANUAL,
    val walletId: String? = null,
    val toWalletId: String? = null,
    val receiptUrl: String? = null,
    val mood: TransactionMood? = null,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
)

data class Budget(
    val id: String = newUuid(),
    val category: Category,
    val limitAmount: Long,
    val monthYear: String,
)

data class SavingGoal(
    val id: String = newUuid(),
    val name: String,
    val targetAmount: Long,
    val currentAmount: Long = 0L,
    val deadlineTimestamp: Long? = null,
    val colorHex: String = "#0F766E",
    val completed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val ratio: Float
        get() = if (targetAmount > 0L) (currentAmount.toFloat() / targetAmount.toFloat()).coerceIn(0f, 1f) else 0f
    val percentInt: Int get() = (ratio * 100f).toInt()
    val remainingAmount: Long get() = (targetAmount - currentAmount).coerceAtLeast(0L)
}

data class RecurringRule(
    val id: String = newUuid(),
    val walletId: String? = null,
    val title: String,
    val amount: Long,
    val type: TransactionType,
    val category: Category,
    val frequency: RecurringFrequency,
    val nextRunTimestamp: Long,
    val active: Boolean = true,
)

data class ChatMessage(
    val id: String = newUuid(),
    val sender: ChatSender,
    val text: String,
    val linkedTransactionId: String? = null,
    val metadata: String? = null,
    val timestamp: Long,
)

data class YearMonthKey(
    val year: Int,
    val month: Int, // 1..12
) {
    fun storageKey(): String = "%04d-%02d".format(year, month)
    fun displayLabel(): String = "Tháng $month, $year"
    fun shortLabel(): String = "T$month"

    fun plusMonths(delta: Int): YearMonthKey {
        val total = (year * 12 + (month - 1)) + delta
        val newYear = Math.floorDiv(total, 12)
        val newMonth = Math.floorMod(total, 12) + 1
        return YearMonthKey(newYear, newMonth)
    }

    fun previous(): YearMonthKey = plusMonths(-1)
    fun next(): YearMonthKey = plusMonths(1)

    companion object {
        fun parse(key: String): YearMonthKey? {
            val parts = key.split("-")
            if (parts.size != 2) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (m !in 1..12) return null
            return YearMonthKey(y, m)
        }
    }
}

data class CategorySummary(
    val category: Category,
    val totalAmount: Long,
    val percentage: Float,
)

data class BudgetProgress(
    val budget: Budget,
    val spentAmount: Long,
) {
    val remainingAmount: Long get() = budget.limitAmount - spentAmount
    val ratio: Float
        get() = if (budget.limitAmount > 0L) spentAmount.toFloat() / budget.limitAmount.toFloat() else 0f
    val percentInt: Int get() = (ratio * 100f).toInt()
    val isOverBudget: Boolean get() = spentAmount > budget.limitAmount && budget.limitAmount > 0L
    val isWarning: Boolean get() = ratio >= 0.8f && !isOverBudget
}

data class DailyTransactionGroup(
    val dayKey: String,
    val label: String,
    val totalIncome: Long,
    val totalExpense: Long,
    val transactions: List<Transaction>,
)

data class MonthlyTotal(
    val yearMonth: YearMonthKey,
    val income: Long,
    val expense: Long,
)

data class TimeBounds(
    val startMs: Long,
    val endMs: Long,
)

data class DebtRecord(
    val id: String = newUuid(),
    val personName: String,
    val amount: Long,
    val type: DebtType,
    val note: String = "",
    val groupTitle: String? = null,
    val dueDate: Long? = null,
    val isSettled: Boolean = false,
    val settledAt: Long? = null,
    val linkedTransactionId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val isOverdue: Boolean
        get() = !isSettled && dueDate != null && dueDate < System.currentTimeMillis()
}

data class PersonalNlpRule(
    val id: String = newUuid(),
    val normalizedPhrase: String,
    val displayPhrase: String,
    val intent: String,
    val category: Category,
    val hitCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis(),
)
