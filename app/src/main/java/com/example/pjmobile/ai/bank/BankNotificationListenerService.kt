package com.example.pjmobile.ai.bank

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.pjmobile.FinMateApplication
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionSource
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class BankAutoLogOutcome(
    val transaction: Transaction,
    val bankLabel: String,
    val engineLabel: String,
    val latencyMs: Float,
)

/**
 * Shared 100% Offline pipeline used by BOTH the real `BankNotificationListenerService`
 * and the in-app 1-tap Bank Notification Demo Simulator:
 *   Notification Text -> BankNotificationParser -> HybridNlpEngine (TextCNN .tflite + Personal Memory)
 *   -> Room DB (`source = AUTO_BANK`) -> Instant Notification + Cloud Auto-Sync.
 */
object BankAutoLogProcessor {
    private val recentHashes = ConcurrentHashMap<String, Long>()
    private const val DEDUPE_WINDOW_MS = 15_000L

    fun isListenerPermissionEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val expected = ComponentName(context, BankNotificationListenerService::class.java).flattenToString()
        return flat.split(':').any { it.equals(expected, ignoreCase = true) || it.contains(context.packageName) }
    }

    suspend fun processNotification(
        context: Context,
        packageName: String,
        title: String,
        body: String,
        isSimulated: Boolean = false,
    ): BankAutoLogOutcome? {
        val app = context.applicationContext as? FinMateApplication ?: return null
        val container = app.container
        if (!isSimulated && !container.preferencesManager.state.value.bankAutoLogEnabled) return null
        val user = container.preferencesManager.getCachedUser() ?: return null

        val parsed = BankNotificationParser.parse(packageName, title, body) ?: return null

        // Deduplicate rapid Android notification reposts (skip dedupe when user explicitly runs demo)
        val now = System.currentTimeMillis()
        if (!isSimulated) {
            val key = "${parsed.bankLabel}|${parsed.amount}|${parsed.type.name}|${parsed.merchantOrContent}"
            val prev = recentHashes[key]
            if (prev != null && now - prev < DEDUPE_WINDOW_MS) return null
            recentHashes[key] = now
        }

        // Classify category via Module 2 Edge AI (TextCNN .tflite + Personal Memory)
        val nlpQuery = "${parsed.merchantOrContent} ${parsed.amount}đ"
        val nlp = container.hybridNlpEngine.analyze(nlpQuery, now)
        val category = if (parsed.type == TransactionType.INCOME) {
            Category.THU_NHAP
        } else {
            val predicted = nlp.classification.category
            if (predicted == Category.THU_NHAP) Category.KHAC else predicted
        }

        val note = "[${parsed.bankLabel}] ${parsed.merchantOrContent}".take(90)
        val saved = container.financeRepository.saveTransaction(
            userId = user.id,
            tx = Transaction(
                amount = parsed.amount,
                type = parsed.type,
                category = category,
                note = note,
                timestamp = now,
                source = TransactionSource.AUTO_BANK,
            ),
        )

        val sign = if (saved.type == TransactionType.INCOME) "+" else "-"
        NotificationHelper.showBankAutoLogged(
            context = context,
            bankLabel = parsed.bankLabel,
            signedAmount = "$sign${CurrencyFormatter.formatVnd(saved.amount)}",
            categoryName = saved.category.displayName,
            memo = parsed.merchantOrContent,
        )

        return BankAutoLogOutcome(
            transaction = saved,
            bankLabel = parsed.bankLabel,
            engineLabel = nlp.classification.engine.shortLabel,
            latencyMs = nlp.classification.latencyMs,
        )
    }
}

class BankNotificationListenerService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (!BankNotificationParser.isSupportedPackage(pkg)) return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = bigText ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        serviceScope.launch {
            runCatching {
                BankAutoLogProcessor.processNotification(
                    context = applicationContext,
                    packageName = pkg,
                    title = title,
                    body = text,
                    isSimulated = false,
                )
            }
        }
    }
}
