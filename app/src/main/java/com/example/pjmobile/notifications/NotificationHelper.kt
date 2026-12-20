package com.example.pjmobile.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.pjmobile.MainActivity
import com.example.pjmobile.R
import com.example.pjmobile.domain.util.CurrencyFormatter

object NotificationHelper {
    const val CHANNEL_DAILY = "finmate_daily_reminder"
    const val CHANNEL_BUDGET = "finmate_budget_alert"
    const val CHANNEL_RECURRING = "finmate_recurring_alert"

    private const val NOTIF_ID_DAILY = 3001
    private const val NOTIF_ID_BUDGET_BASE = 3100
    private const val NOTIF_ID_RECURRING = 3201
    private const val NOTIF_ID_BANK_AUTO = 3301
    private const val NOTIF_ID_TEST = 3999

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_DAILY,
                "Nhắc ghi chi tiêu hàng ngày",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Nhắc nhở nhẹ buổi tối để duy trì chuỗi ghi chép chi tiêu."
            },
            NotificationChannel(
                CHANNEL_BUDGET,
                "Cảnh báo hạn mức ngân sách",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Cảnh báo ngay khi danh mục chạm 80% hoặc vượt 100% hạn mức tháng."
            },
            NotificationChannel(
                CHANNEL_RECURRING,
                "Giao dịch định kỳ",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Thông báo khi lịch định kỳ đến hạn hoặc vừa tự động ghi nhận."
            },
        )
        channels.forEach { nm.createNotificationChannel(it) }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showDailyReminder(context: Context, todayCount: Int, todayExpenseVnd: Long): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)
        val title = if (todayCount == 0) {
            "FinMate AI · Nhắc ghi chi tiêu hôm nay"
        } else {
            "FinMate AI · Tổng kết nhanh hôm nay"
        }
        val body = if (todayCount == 0) {
            "Hôm nay bạn chưa ghi khoản nào. Mở Chat AI nhắn 1 câu (VD: \"ăn tối 45k\") chỉ mất 3 giây nhé!"
        } else {
            "Bạn đã ghi $todayCount giao dịch hôm nay (chi ${CurrencyFormatter.formatVnd(todayExpenseVnd)}). Kiểm tra lại trước khi nghỉ ngơi nhé!"
        }
        return postNotification(
            context = context,
            channelId = CHANNEL_DAILY,
            notificationId = NOTIF_ID_DAILY,
            title = title,
            body = body,
            targetTab = MainActivity.TAB_CHAT,
        )
    }

    fun showBudgetAlert(
        context: Context,
        categoryName: String,
        spentVnd: Long,
        limitVnd: Long,
        percent: Int,
        isOver: Boolean,
        categoryOrdinal: Int,
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)
        val title = if (isOver) {
            "⚠️ Vượt ngân sách $categoryName ($percent%)"
        } else {
            "💡 Sắp chạm hạn mức $categoryName ($percent%)"
        }
        val body = if (isOver) {
            "Bạn đã chi ${CurrencyFormatter.formatVnd(spentVnd)} / hạn mức ${CurrencyFormatter.formatVnd(limitVnd)} (vượt ${CurrencyFormatter.formatVnd(spentVnd - limitVnd)})."
        } else {
            "Đã dùng ${CurrencyFormatter.formatVnd(spentVnd)} / ${CurrencyFormatter.formatVnd(limitVnd)}. Còn lại ${CurrencyFormatter.formatVnd((limitVnd - spentVnd).coerceAtLeast(0L))} cho phần còn lại của tháng."
        }
        return postNotification(
            context = context,
            channelId = CHANNEL_BUDGET,
            notificationId = NOTIF_ID_BUDGET_BASE + categoryOrdinal,
            title = title,
            body = body,
            targetTab = MainActivity.TAB_LEDGER,
            highPriority = isOver,
        )
    }

    fun showRecurringAlert(context: Context, generatedCount: Int, upcomingTitle: String? = null): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)
        val title = if (generatedCount > 0) {
            "FinMate AI · Đã ghi $generatedCount giao dịch định kỳ"
        } else {
            "FinMate AI · Nhắc lịch định kỳ sắp tới"
        }
        val body = if (generatedCount > 0) {
            "Hệ thống vừa tự động ghi nhận $generatedCount khoản định kỳ đến hạn vào sổ giao dịch."
        } else {
            "Khoản \"${upcomingTitle ?: "định kỳ"}\" sắp đến hạn trong 24 giờ tới. Mở Sổ & Kế hoạch để kiểm tra."
        }
        return postNotification(
            context = context,
            channelId = CHANNEL_RECURRING,
            notificationId = NOTIF_ID_RECURRING,
            title = title,
            body = body,
            targetTab = MainActivity.TAB_LEDGER,
        )
    }

    fun showBankAutoLogged(
        context: Context,
        bankLabel: String,
        signedAmount: String,
        categoryName: String,
        memo: String,
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)
        return postNotification(
            context = context,
            channelId = CHANNEL_DAILY,
            notificationId = NOTIF_ID_BANK_AUTO,
            title = "⚡ Tự động ghi ($bankLabel): $signedAmount",
            body = "Danh mục AI: $categoryName · $memo",
            targetTab = MainActivity.TAB_LEDGER,
            highPriority = true,
        )
    }

    fun showTestNotification(context: Context): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)
        return postNotification(
            context = context,
            channelId = CHANNEL_BUDGET,
            notificationId = NOTIF_ID_TEST,
            title = "FinMate AI · Thông báo đang hoạt động!",
            body = "Nhắc chi tiêu buổi tối, cảnh báo ngân sách 80%/100% và lịch định kỳ đã sẵn sàng 100% Offline.",
            targetTab = MainActivity.TAB_CHAT,
            highPriority = true,
        )
    }

    private fun postNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        targetTab: String,
        highPriority: Boolean = false,
    ): Boolean {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_START_TAB, targetTab)
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (highPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notif)
            true
        }.getOrDefault(false)
    }
}
