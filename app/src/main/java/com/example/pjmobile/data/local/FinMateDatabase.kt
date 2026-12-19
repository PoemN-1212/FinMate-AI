package com.example.pjmobile.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.pjmobile.data.local.dao.BudgetDao
import com.example.pjmobile.data.local.dao.ChatMessageDao
import com.example.pjmobile.data.local.dao.DebtDao
import com.example.pjmobile.data.local.dao.NlpCorrectionDao
import com.example.pjmobile.data.local.dao.RecurringRuleDao
import com.example.pjmobile.data.local.dao.SavingGoalDao
import com.example.pjmobile.data.local.dao.TransactionDao
import com.example.pjmobile.data.local.dao.WalletDao
import com.example.pjmobile.data.local.entity.BudgetEntity
import com.example.pjmobile.data.local.entity.ChatMessageEntity
import com.example.pjmobile.data.local.entity.DebtEntity
import com.example.pjmobile.data.local.entity.NlpCorrectionEntity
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
        NlpCorrectionEntity::class,
        DebtEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class FinMateDatabase : RoomDatabase() {
    abstract fun walletDao(): WalletDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun savingGoalDao(): SavingGoalDao
    abstract fun recurringRuleDao(): RecurringRuleDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun nlpCorrectionDao(): NlpCorrectionDao
    abstract fun debtDao(): DebtDao

    companion object {
        private const val DB_NAME = "finmate_offline_v2.db"

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `nlp_corrections` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `normalizedPhrase` TEXT NOT NULL,
                        `displayPhrase` TEXT NOT NULL,
                        `intent` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `hitCount` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_nlp_corrections_userId_normalizedPhrase` ON `nlp_corrections` (`userId`, `normalizedPhrase`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_nlp_corrections_userId_updatedAt` ON `nlp_corrections` (`userId`, `updatedAt`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `debts` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `personName` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `type` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `groupTitle` TEXT,
                        `dueDate` INTEGER,
                        `isSettled` INTEGER NOT NULL,
                        `settledAt` INTEGER,
                        `linkedTransactionId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_debts_userId_deletedAt_isSettled` ON `debts` (`userId`, `deletedAt`, `isSettled`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_debts_userId_createdAt` ON `debts` (`userId`, `createdAt`)",
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Add syncStatus to debts
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debts_userId_syncStatus` ON `debts` (`userId`, `syncStatus`)")

                // 2. Rebuild nlp_corrections with deletedAt + syncStatus + non-unique phrase index for soft-delete sync
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `nlp_corrections_new` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `normalizedPhrase` TEXT NOT NULL,
                        `displayPhrase` TEXT NOT NULL,
                        `intent` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `hitCount` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        `syncStatus` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO `nlp_corrections_new` (`id`, `userId`, `normalizedPhrase`, `displayPhrase`, `intent`, `category`, `hitCount`, `updatedAt`, `deletedAt`, `syncStatus`)
                    SELECT `id`, `userId`, `normalizedPhrase`, `displayPhrase`, `intent`, `category`, `hitCount`, `updatedAt`, NULL, 'PENDING'
                    FROM `nlp_corrections`
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE `nlp_corrections`")
                db.execSQL("ALTER TABLE `nlp_corrections_new` RENAME TO `nlp_corrections`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_nlp_corrections_userId_normalizedPhrase` ON `nlp_corrections` (`userId`, `normalizedPhrase`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_nlp_corrections_userId_updatedAt` ON `nlp_corrections` (`userId`, `updatedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_nlp_corrections_userId_syncStatus` ON `nlp_corrections` (`userId`, `syncStatus`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `mood` TEXT")
            }
        }

        @Volatile
        private var instance: FinMateDatabase? = null

        fun getInstance(context: Context): FinMateDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FinMateDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
