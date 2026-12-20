package com.example.pjmobile.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.pjmobile.FinMateApplication
import com.example.pjmobile.MainActivity
import com.example.pjmobile.R
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Android Home Screen Widget displaying live offline Room SQLite balance + monthly flow
 * and 1-tap shortcuts straight into Edge AI Chat or Offline Receipt OCR.
 */
class FinMateBalanceWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateWidgetsNow(context.applicationContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        internal suspend fun updateWidgetsNow(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val app = context.applicationContext as? FinMateApplication
            val container = app?.container
            val prefs = container?.preferencesManager?.state?.value
            val cachedUser = container?.preferencesManager?.getCachedUser()
            val ym = DateTimeUtils.currentYearMonth()
            val masked = prefs?.hideBalanceByDefault ?: false

            val balanceText: String
            val flowText: String
            if (container != null && cachedUser != null) {
                val bal = runCatching { container.financeRepository.getTotalBalanceOnce(cachedUser.id) }.getOrDefault(0L)
                val bounds = DateTimeUtils.monthBounds(ym)
                val inc = runCatching {
                    container.financeRepository.sumByCategoryAndBounds(cachedUser.id, TransactionType.INCOME, null, bounds)
                }.getOrDefault(0L)
                val exp = runCatching {
                    container.financeRepository.sumByCategoryAndBounds(cachedUser.id, TransactionType.EXPENSE, null, bounds)
                }.getOrDefault(0L)
                balanceText = CurrencyFormatter.formatBalance(bal, masked)
                flowText = if (masked) {
                    "Chế độ ẩn số dư đang bật"
                } else {
                    "Thu +${CurrencyFormatter.formatCompact(inc)} · Chi -${CurrencyFormatter.formatCompact(exp)}"
                }
            } else {
                balanceText = "Chưa đăng nhập"
                flowText = "Chạm để mở FinMate AI"
            }

            val logoRes = if (prefs?.christmasMode != false) {
                R.drawable.ic_finmate_logo
            } else {
                R.drawable.ic_finmate_logo_classic
            }

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_finmate_balance)
                views.setImageViewResource(R.id.widget_logo, logoRes)
                views.setTextViewText(R.id.widget_month, "${ym.shortLabel()}/${ym.year}")
                views.setTextViewText(R.id.widget_balance_value, balanceText)
                views.setTextViewText(R.id.widget_flow_summary, flowText)

                views.setOnClickPendingIntent(R.id.widget_root, buildTabPendingIntent(context, 4100, MainActivity.TAB_DASHBOARD))
                views.setOnClickPendingIntent(R.id.widget_btn_chat, buildTabPendingIntent(context, 4101, MainActivity.TAB_CHAT))
                views.setOnClickPendingIntent(R.id.widget_btn_scan, buildTabPendingIntent(context, 4102, MainActivity.TAB_SCAN))

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }

        private fun buildTabPendingIntent(context: Context, requestCode: Int, tab: String): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_START_TAB, tab)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}

object FinMateWidgetUpdater {
    fun requestUpdate(context: Context) {
        val appCtx = context.applicationContext
        val manager = AppWidgetManager.getInstance(appCtx) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(appCtx, FinMateBalanceWidgetProvider::class.java))
        if (ids.isEmpty()) return
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { FinMateBalanceWidgetProvider.updateWidgetsNow(appCtx, manager, ids) }
        }
    }
}
