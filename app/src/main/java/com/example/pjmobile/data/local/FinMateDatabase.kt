package com.example.pjmobile.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.pjmobile.data.local.dao.BudgetDao
import com.example.pjmobile.data.local.dao.ChatMessageDao
import com.example.pjmobile.data.local.dao.RecurringRuleDao
import com.example.pjmobile.data.local.dao.SavingGoalDao
import com.example.pjmobile.data.local.dao.TransactionDao
import com.example.pjmobile.data.local.dao.WalletDao
import com.example.pjmobile.data.local.entity.BudgetEntity
import com.example.pjmobile.data.local.entity.ChatMessageEntity
import com.example.pjmobile.data.local.entity.RecurringRuleEntity
import com.example.pjmobile.data.local.entity.SavingGoalEntity
import com.example.pjmobile.data.local.entity.TransactionEntity
import com.example.pjmobile.data.local.entity.WalletEntity

@Database(
    entities = [
        WalletEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        SavingGoalEntity::class,
        RecurringRuleEntity::class,
        ChatMessageEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class FinMateDatabase : RoomDatabase() {
    abstract fun walletDao(): WalletDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun savingGoalDao(): SavingGoalDao
    abstract fun recurringRuleDao(): RecurringRuleDao
    abstract fun chatMessageDao(): ChatMessageDao

    companion object {
        private const val DB_NAME = "finmate_offline_v2.db"

        @Volatile
        private var instance: FinMateDatabase? = null

        fun getInstance(context: Context): FinMateDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FinMateDatabase::class.java,
                    DB_NAME,
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
