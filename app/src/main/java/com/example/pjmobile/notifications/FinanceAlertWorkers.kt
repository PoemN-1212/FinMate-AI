package com.example.pjmobile.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.pjmobile.FinMateApplication
import com.example.pjmobile.data.local.FinMateDatabase
import com.example.pjmobile.data.local.PreferencesManager
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.TimeRange
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.util.DateTimeUtils
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Checks whether a newly saved expense (or periodic check) crossed the 80% or 100% monthly
 * budget threshold and fires a deduplicated Android notification.
 */
object BudgetAlertChecker {
    suspend fun checkForTransaction(
        context: Context,
        db: FinMateDatabase,
        prefs: PreferencesManager,
        userId: String,
        tx: Transaction,
    ) {
        if (!prefs.state.value.budgetAlertEnabled) return
        if (tx.type != TransactionType.EXPENSE) return

        val ym = DateTimeUtils.yearMonthOf(tx.timestamp)
        val budget = db.budgetDao().getByCategoryAndMonth(userId, tx.category.name, ym.storageKey()) ?: return
        if (budget.limitAmount <= 0L) return

        val bounds = DateTimeUtils.monthBounds(ym)
        val spent = db.transactionDao().sumByCategoryAndPeriod(
            userId = userId,
            type = TransactionType.EXPENSE.name,
            category = tx.category.name,
            startMs = bounds.startMs,
            endMs = bounds.endMs,
        )
        evaluateAndNotify(context, prefs, userId, ym.storageKey(), tx.category, spent, budget.limitAmount)
    }

    suspend fun checkAllBudgetsCurrentMonth(
        context: Context,
        db: FinMateDatabase,
        prefs: PreferencesManager,
        userId: String,
    ) {
        if (!prefs.state.value.budgetAlertEnabled) return
        val ym = DateTimeUtils.currentYearMonth()
        val budgets = db.budgetDao().getByMonthOnce(userId, ym.storageKey())
        if (budgets.isEmpty()) return
        val bounds = DateTimeUtils.monthBounds(ym)
        for (b in budgets) {
            if (b.limitAmount <= 0L) continue
            val cat = Category.fromCode(b.category)
            val spent = db.transactionDao().sumByCategoryAndPeriod(
                userId = userId,
                type = TransactionType.EXPENSE.name,
                category = b.category,
                startMs = bounds.startMs,
                endMs = bounds.endMs,
            )
            evaluateAndNotify(context, prefs, userId, ym.storageKey(), cat, spent, b.limitAmount)
        }
    }

    private fun evaluateAndNotify(
        context: Context,
        prefs: PreferencesManager,
        userId: String,
        monthKey: String,
        category: Category,
        spent: Long,
        limit: Long,
    ) {
        val pct = ((spent.toDouble() / limit.toDouble()) * 100.0).toInt()
        when {
            spent > limit -> {
                val key = "${userId}_${monthKey}_${category.name}_100"
                if (!prefs.hasFiredAlertKey(key)) {
                    if (NotificationHelper.showBudgetAlert(context, category.displayName, spent, limit, pct, true, category.ordinal)) {
                        prefs.markAlertKeyFired(key)
                    }
                }
            }
            pct >= 80 -> {
                val key = "${userId}_${monthKey}_${category.name}_80"
                if (!prefs.hasFiredAlertKey(key)) {
                    if (NotificationHelper.showBudgetAlert(context, category.displayName, spent, limit, pct, false, category.ordinal)) {
                        prefs.markAlertKeyFired(key)
                    }
                }
            }
        }
    }
}

class DailyReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FinMateApplication ?: return Result.success()
        val container = app.container
        val prefs = container.preferencesManager.state.value
        if (!prefs.dailyReminderEnabled) return Result.success()

        val user = container.preferencesManager.getCachedUser()
        if (user != null) {
            val bounds = DateTimeUtils.boundsFor(TimeRange.TODAY)
            val count = container.database.transactionDao().countByCategoryAndPeriod(
                userId = user.id,
                type = TransactionType.EXPENSE.name,
                category = null,
                startMs = bounds.startMs,
                endMs = bounds.endMs,
            )
            val expense = container.database.transactionDao().sumByCategoryAndPeriod(
                userId = user.id,
                type = TransactionType.EXPENSE.name,
                category = null,
                startMs = bounds.startMs,
                endMs = bounds.endMs,
            )
            NotificationHelper.showDailyReminder(applicationContext, count, expense)
        }
        // Reschedule for tomorrow at the configured evening hour:minute
        ReminderScheduler.scheduleDailyReminder(
            context = applicationContext,
            enabled = prefs.dailyReminderEnabled,
            hour = prefs.dailyReminderHour,
            minute = prefs.dailyReminderMinute,
            forceNextDay = true,
        )
        return Result.success()
    }
}

class FinanceCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FinMateApplication ?: return Result.success()
        val container = app.container
        val prefs = container.preferencesManager.state.value
        val user = container.preferencesManager.getCachedUser() ?: return Result.success()

        // 1. Auto-process due recurring rules and notify if enabled
        val generated = container.financeRepository.processDueRecurringRules(user.id)
        if (generated > 0 && prefs.recurringAlertEnabled) {
            NotificationHelper.showRecurringAlert(applicationContext, generated)
        } else if (prefs.recurringAlertEnabled) {
            val now = System.currentTimeMillis()
            val tomorrow = now + 24L * 3600_000L
            val upcoming = container.database.recurringRuleDao().getDueRules(user.id, tomorrow).firstOrNull()
            if (upcoming != null) {
                val upcomingKey = "rec_up_${upcoming.id}_${upcoming.nextRunTimestamp}"
                if (!container.preferencesManager.hasFiredAlertKey(upcomingKey)) {
                    if (NotificationHelper.showRecurringAlert(applicationContext, 0, upcoming.title)) {
                        container.preferencesManager.markAlertKeyFired(upcomingKey)
                    }
                }
            }
        }

        // 2. Check monthly budgets for 80% / 100% alerts
        BudgetAlertChecker.checkAllBudgetsCurrentMonth(
            context = applicationContext,
            db = container.database,
            prefs = container.preferencesManager,
            userId = user.id,
        )

        return Result.success()
    }
}

object ReminderScheduler {
    private const val DAILY_WORK_NAME = "finmate_daily_evening_reminder"
    private const val PERIODIC_CHECK_WORK_NAME = "finmate_periodic_finance_check"

    fun syncSchedules(context: Context, prefsManager: PreferencesManager) {
        val p = prefsManager.state.value
        scheduleDailyReminder(context, p.dailyReminderEnabled, p.dailyReminderHour, p.dailyReminderMinute)
        schedulePeriodicFinanceCheck(context, p.budgetAlertEnabled || p.recurringAlertEnabled)
    }

    fun scheduleDailyReminder(
        context: Context,
        enabled: Boolean,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false,
    ) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(DAILY_WORK_NAME)
            return
        }
        val delayMs = computeDelayUntilNextOccurrence(hour, minute, forceNextDay)
        val req = OneTimeWorkRequestBuilder<DailyReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        wm.enqueueUniqueWork(DAILY_WORK_NAME, ExistingWorkPolicy.REPLACE, req)
    }

    fun schedulePeriodicFinanceCheck(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(PERIODIC_CHECK_WORK_NAME)
            return
        }
        val req = PeriodicWorkRequestBuilder<FinanceCheckWorker>(6, TimeUnit.HOURS).build()
        wm.enqueueUniquePeriodicWork(PERIODIC_CHECK_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    internal fun computeDelayUntilNextOccurrence(
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        val target = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (forceNextDay || timeInMillis <= nowMs + 30_000L) {
                add(Calendar.DAY_OF_MONTH, 1)
            }
        }
        return (target.timeInMillis - nowMs).coerceAtLeast(60_000L)
    }
}
