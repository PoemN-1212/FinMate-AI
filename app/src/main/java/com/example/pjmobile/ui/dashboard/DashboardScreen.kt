package com.example.pjmobile.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pjmobile.domain.model.SyncUiState
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.ui.auth.FinMateBrandLogo
import com.example.pjmobile.ui.components.BehavioralInsightsSheet
import com.example.pjmobile.ui.components.BudgetProgressCard
import com.example.pjmobile.ui.components.CategoryDonutChart
import com.example.pjmobile.ui.components.ChristmasLightsGarland
import com.example.pjmobile.ui.components.EmptyStateView
import com.example.pjmobile.ui.components.FestiveHeroBackdrop
import com.example.pjmobile.ui.components.FinMateCard
import com.example.pjmobile.ui.components.IncomeExpenseBarChart
import com.example.pjmobile.ui.components.MonthSelectorBar
import com.example.pjmobile.ui.components.TransactionItemRow
import com.example.pjmobile.ui.ledger.icon
import com.example.pjmobile.ui.ledger.parseHexColor
import com.example.pjmobile.ui.theme.FinMateThemeDefaults
import kotlin.math.abs

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    userName: String,
    syncState: SyncUiState,
    masked: Boolean,
    onSyncNow: () -> Unit,
    onToggleMask: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetMonth: () -> Unit,
    onTransactionClick: (Transaction) -> Unit,
    onSeeAllTransactions: () -> Unit,
    onSeeBudgets: () -> Unit,
    onSeePlanning: () -> Unit,
    onSeeDebts: () -> Unit = {},
    openLendTotal: Long = 0L,
    openBorrowTotal: Long = 0L,
    onAddTransaction: () -> Unit,
    onOpenChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = FinMateThemeDefaults.colors
    var showInsightsSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Optional subtle festive fairy-lights garland
        if (ext.isChristmasMode) {
            item(key = "xmas_garland") {
                ChristmasLightsGarland()
            }
        }

        // Header row: Brand + user greeting + live Offline-First Sync status pill
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    FinMateBrandLogo(sizeDp = 42)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = "FinMate AI",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            if (ext.isChristmasMode) {
                                Icon(
                                    imageVector = Icons.Rounded.AcUnit,
                                    contentDescription = null,
                                    tint = ext.festiveRed,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Text(
                            text = if (ext.isChristmasMode) "Giáng sinh an lành, $userName" else "Xin chào, $userName",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                SyncStatusPill(syncState = syncState, onClick = onSyncNow)
            }
        }

        // Month selector
        item(key = "month_selector") {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                MonthSelectorBar(
                    yearMonth = state.selectedMonth,
                    onPrevious = onPreviousMonth,
                    onNext = onNextMonth,
                    onResetCurrent = onResetMonth,
                )
            }
        }

        // Hero balance card
        item(key = "hero_balance") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(colors = listOf(ext.heroStart, ext.heroEnd))),
            ) {
                if (ext.isChristmasMode) {
                    FestiveHeroBackdrop(modifier = Modifier.matchParentSize())
                }
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Tổng số dư (${state.wallets.size} ví)",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.86f),
                            )
                            if (ext.isChristmasMode) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color(0xFFFDE68A).copy(alpha = 0.22f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "Noel 2026",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color(0xFFFDE68A),
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onToggleMask,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                        ) {
                            Icon(
                                imageVector = if (masked) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (masked) "Hiện số dư" else "Ẩn số dư",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = CurrencyFormatter.formatBalance(state.cumulativeBalance, masked),
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val netPrefix = if (state.monthNet >= 0) "+" else "-"
                        val netText = if (masked) "Dòng tiền: ••••••"
                        else "Ròng ${state.selectedMonth.shortLabel()}: $netPrefix${CurrencyFormatter.formatCompact(abs(state.monthNet))}"
                        HeroPill(text = netText)
                        state.savingsRatePercent?.let { HeroPill(text = "Tiết kiệm $it%") }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HeroFlowTile(
                            label = "Thu nhập",
                            amount = CurrencyFormatter.formatVnd(state.monthIncome, masked),
                            icon = Icons.AutoMirrored.Rounded.TrendingUp,
                            iconTint = Color(0xFF6EE7B7),
                            modifier = Modifier.weight(1f),
                        )
                        HeroFlowTile(
                            label = "Chi tiêu",
                            amount = CurrencyFormatter.formatVnd(state.monthExpense, masked),
                            icon = Icons.AutoMirrored.Rounded.TrendingDown,
                            iconTint = Color(0xFFFCA5A5),
                            deltaText = state.expenseDeltaPercent?.let { d ->
                                val sign = if (d > 0) "+" else ""
                                "$sign$d% vs ${state.selectedMonth.previous().shortLabel()}"
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Wallets horizontal strip
        if (state.wallets.isNotEmpty()) {
            item(key = "wallets_strip") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(title = "Ví & Tài khoản", actionLabel = "Quản lý", onAction = onSeePlanning)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        for (wb in state.wallets) {
                            val accent = parseHexColor(wb.wallet.colorHex)
                            FinMateCard(
                                modifier = Modifier.width(156.dp),
                                contentPadding = 12.dp,
                                onClick = onSeePlanning,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(wb.wallet.type.icon(), null, tint = accent, modifier = Modifier.size(15.dp))
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = wb.wallet.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = CurrencyFormatter.formatBalance(wb.currentBalance, masked),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                    color = if (wb.currentBalance >= 0) MaterialTheme.colorScheme.onSurface else ext.expense,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // On-Device Financial Health Score + Burn-Rate + Streak
        item(key = "health_score") {
            val h = state.healthReport
            val s = state.streakReport
            val scoreColor = when {
                h.score >= 80 -> ext.income
                h.score >= 55 -> ext.warning
                else -> ext.expense
            }
            FinMateCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sức khỏe tài chính & Dự báo",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(shape = RoundedCornerShape(50), color = scoreColor.copy(alpha = 0.14f)) {
                                Text(
                                    text = "${h.score}/100 · ${h.grade}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = scoreColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                            Surface(shape = RoundedCornerShape(50), color = ext.warningContainer) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(Icons.Rounded.LocalFireDepartment, null, tint = ext.warning, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "${s.currentStreak} ngày",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = ext.warning,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = h.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (s.unlockedBadges.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (badge in s.unlockedBadges) {
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // On-Device Anomaly & Duplicate Detection alerts
        if (state.anomalyAlerts.isNotEmpty()) {
            item(key = "anomaly_alerts") {
                FinMateCard(containerColor = ext.warningContainer.copy(alpha = 0.45f), contentPadding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, null, tint = ext.warning, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Phát hiện chi tiêu bất thường (${state.anomalyAlerts.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = ext.warning,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (alert in state.anomalyAlerts.take(3)) {
                            Surface(
                                onClick = { onTransactionClick(alert.transaction) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                    Text(
                                        text = alert.kind.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = ext.warning,
                                    )
                                    Text(
                                        text = alert.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick AI Chat shortcut
        item(key = "ai_banner") {
            FinMateCard(onClick = onOpenChat, contentPadding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(ext.aiAccentContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = ext.aiAccent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ghi nhanh bằng Trợ lý AI", style = MaterialTheme.typography.titleMedium)
                        Text("VD: \"Sáng ăn bún bò 45k\" · Edge AI Offline", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Behavioral Money Leaks Radar + Heatmap + No-Spend Challenge Card
        item(key = "behavioral_radar") {
            FinMateCard(onClick = { showInsightsSheet = true }, contentPadding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(ext.incomeContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Psychology, null, tint = ext.income, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Radar Hành vi & Ngày 0 Đồng", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = state.moneyLeaksReport.items.firstOrNull()?.let {
                                    "${it.emoji} ${it.title}: ${CurrencyFormatter.formatCompact(it.monthlyTotal)}/tháng · Chạm xem Heatmap"
                                } ?: state.heatmapReport.insightText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(shape = RoundedCornerShape(50), color = ext.incomeContainer) {
                        Text(
                            text = "${state.noSpendReport.noSpendDaysCount}/28d",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = ext.income,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        // Open Debts & Split Bill shortcut (visible when any debt is open)
        if (openLendTotal > 0L || openBorrowTotal > 0L) {
            item(key = "debt_banner") {
                FinMateCard(onClick = onSeeDebts, contentPadding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Handshake, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sổ nợ & Chia tiền nhóm", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Họ nợ: ${CurrencyFormatter.formatCompact(openLendTotal)} · Mình nợ: ${CurrencyFormatter.formatCompact(openBorrowTotal)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Donut chart
        item(key = "donut_chart") {
            FinMateCard {
                Text("Cơ cấu chi tiêu ${state.selectedMonth.shortLabel()}/${state.selectedMonth.year}", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))
                if (state.categoryBreakdown.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Rounded.PieChart,
                        title = "Chưa có khoản chi nào",
                        subtitle = "Thêm giao dịch để xem biểu đồ tỷ trọng theo từng danh mục.",
                        actionLabel = "Thêm giao dịch",
                        onAction = onAddTransaction,
                    )
                } else {
                    CategoryDonutChart(items = state.categoryBreakdown, totalExpense = state.monthExpense, masked = masked)
                }
            }
        }

        // 6-month bar chart
        item(key = "bar_chart") {
            FinMateCard {
                Text("Xu hướng Thu & Chi (6 tháng)", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                IncomeExpenseBarChart(monthlyTotals = state.monthlyTotals, masked = masked)
            }
        }

        // Budget warnings
        item(key = "budget_alerts") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Cảnh báo ngân sách",
                    actionLabel = if (state.totalBudgetsCount > 0) "Quản lý" else "Thiết lập",
                    onAction = onSeeBudgets,
                )
                if (state.budgetAlerts.isEmpty()) {
                    FinMateCard(contentPadding = 14.dp, onClick = onSeeBudgets) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.AccountBalanceWallet, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = if (state.totalBudgetsCount == 0) {
                                    "Chưa đặt hạn mức tháng này. Chạm để thiết lập ngân sách."
                                } else {
                                    "Tất cả ${state.totalBudgetsCount} ngân sách đang trong ngưỡng an toàn (< 70%)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    for (progress in state.budgetAlerts) {
                        BudgetProgressCard(progress = progress, daysRemaining = state.daysRemaining, masked = masked, onClick = onSeeBudgets)
                    }
                }
            }
        }

        // Recent 5 transactions
        item(key = "recent_transactions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "Giao dịch gần nhất", actionLabel = "Xem tất cả", onAction = onSeeAllTransactions)
                if (state.recentTransactions.isEmpty()) {
                    FinMateCard {
                        EmptyStateView(
                            icon = Icons.Rounded.Receipt,
                            title = "Sổ giao dịch đang trống",
                            subtitle = "Bấm nút + để ghi chép hoặc vào Cài đặt nạp dữ liệu mẫu tiếng Việt.",
                        )
                    }
                } else {
                    FinMateCard(contentPadding = 0.dp) {
                        state.recentTransactions.forEachIndexed { index, tx ->
                            TransactionItemRow(transaction = tx, masked = masked, showDate = true, onClick = { onTransactionClick(tx) })
                            if (index < state.recentTransactions.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = ext.cardBorder)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInsightsSheet) {
        BehavioralInsightsSheet(
            heatmap = state.heatmapReport,
            moneyLeaks = state.moneyLeaksReport,
            moodReport = state.moodReport,
            noSpendReport = state.noSpendReport,
            masked = masked,
            onGoToGoals = onSeePlanning,
            onDismiss = { showInsightsSheet = false },
        )
    }
}

@Composable
private fun SyncStatusPill(syncState: SyncUiState, onClick: () -> Unit) {
    val ext = FinMateThemeDefaults.colors
    val (bg, fg, icon, label) = when {
        syncState.isSyncing -> Quad(ext.aiAccentContainer, ext.aiAccent, null, "Đồng bộ...")
        syncState.isOffline -> Quad(ext.warningContainer, ext.warning, Icons.Rounded.CloudOff, if (syncState.pendingCount > 0) "Offline (${syncState.pendingCount})" else "Offline")
        syncState.pendingCount > 0 -> Quad(ext.warningContainer, ext.warning, Icons.Rounded.CloudUpload, "Chờ (${syncState.pendingCount})")
        else -> Quad(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary, Icons.Rounded.CloudDone, "Đã đồng bộ")
    }
    Surface(onClick = onClick, shape = RoundedCornerShape(50), color = bg) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon == null) {
                CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = fg)
            } else {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            }
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = fg)
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
private fun HeroPill(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
            color = Color.White.copy(alpha = 0.94f),
        )
    }
}

@Composable
private fun HeroFlowTile(
    label: String,
    amount: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    modifier: Modifier = Modifier,
    deltaText: String? = null,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.11f))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = amount,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = Color.White,
            maxLines = 1,
        )
        if (deltaText != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(deltaText, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f), maxLines = 1)
        }
    }
}

@Composable
private fun SectionHeader(title: String, actionLabel: String, onAction: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        TextButton(onClick = onAction) { Text(actionLabel, style = MaterialTheme.typography.labelLarge) }
    }
}
