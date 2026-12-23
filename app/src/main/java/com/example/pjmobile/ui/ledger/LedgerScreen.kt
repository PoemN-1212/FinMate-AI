package com.example.pjmobile.ui.ledger

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pjmobile.ai.nlp.EdgeNlpStatus
import com.example.pjmobile.ai.slm.SlmModelStatus
import com.example.pjmobile.data.local.AppPreferences
import com.example.pjmobile.data.repository.SplitBillParticipant
import com.example.pjmobile.domain.model.AiPersona
import com.example.pjmobile.domain.model.Budget
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.DebtRecord
import com.example.pjmobile.domain.model.PersonalNlpRule
import com.example.pjmobile.domain.model.RecurringRule
import com.example.pjmobile.domain.model.SavingGoal
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionSource
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.User
import com.example.pjmobile.domain.model.Wallet
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.ui.components.AddEditBudgetDialog
import com.example.pjmobile.ui.components.BudgetProgressCard
import com.example.pjmobile.ui.components.EmptyStateView
import com.example.pjmobile.ui.components.FinMateCard
import com.example.pjmobile.ui.components.MonthSelectorBar
import com.example.pjmobile.ui.components.MonthlyCalendarGrid
import com.example.pjmobile.ui.components.TransactionItemRow
import com.example.pjmobile.ui.theme.AppThemeMode
import com.example.pjmobile.ui.theme.FinMateThemeDefaults

enum class LedgerSubTab(val label: String) {
    HISTORY("Sổ"),
    BUDGET("Ngân sách"),
    PLANNING("Kế hoạch"),
    DEBT("Sổ nợ"),
    SETTINGS("Cài đặt"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(
    user: User,
    selectedSubTab: LedgerSubTab,
    onSelectSubTab: (LedgerSubTab) -> Unit,
    historyState: HistoryUiState,
    budgetState: BudgetUiState,
    planningState: PlanningUiState,
    debtState: DebtUiState,
    preferences: AppPreferences,
    edgeNlpStatus: EdgeNlpStatus,
    slmStatus: SlmModelStatus,
    isImportingSlm: Boolean,
    personalNlpRules: List<PersonalNlpRule>,
    totalTransactionCount: Int,
    onRunNlpBenchmark: () -> Unit,
    onAddPersonalNlpRule: (String, Category) -> Unit,
    onDeletePersonalNlpRule: (String) -> Unit,
    onClearPersonalNlpRules: () -> Unit,
    onImportSlmUri: (Uri) -> Unit,
    onRemoveSlmModel: () -> Unit,
    onOpenAdminConsole: () -> Unit,
    onUpdateProfile: (String, (Boolean, String?) -> Unit) -> Unit,
    onChangePassword: (String, String, (Boolean, String?) -> Unit) -> Unit,
    onSetPin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onSetBiometric: (Boolean) -> Unit,
    onLogout: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetMonth: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectType: (TransactionType?) -> Unit,
    onSelectCategory: (Category?) -> Unit,
    onSelectSource: (TransactionSource?) -> Unit,
    onSelectDayKey: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onTransactionClick: (Transaction) -> Unit,
    onAddTransaction: () -> Unit,
    onUpsertBudget: (Category, Long) -> Unit,
    onDeleteBudget: (String) -> Unit,
    onCopyPreviousBudgets: () -> Unit,
    onSaveWallet: (Wallet) -> Unit,
    onDeleteWallet: (String) -> Unit,
    onSaveWalletBankProfile: (String, String, String, String, Boolean) -> Unit,
    onSaveGoal: (SavingGoal) -> Unit,
    onContributeGoal: (String, Long, String?) -> Unit,
    onDeleteGoal: (String) -> Unit,
    onSaveRecurring: (RecurringRule) -> Unit,
    onToggleRecurring: (String, Boolean) -> Unit,
    onDeleteRecurring: (String) -> Unit,
    onRunRecurringNow: () -> Unit,
    onAskAiGoalAdvice: (String) -> Unit,
    onSaveDebt: (DebtRecord) -> Unit,
    onSettleDebt: (String, Boolean, String?) -> Unit,
    onReopenDebt: (String) -> Unit,
    onDeleteDebt: (String) -> Unit,
    onCreateSplitBill: (String, Boolean, List<SplitBillParticipant>, Long, Boolean, Category, String?) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetChristmasMode: (Boolean) -> Unit,
    onSetSnowfallEnabled: (Boolean) -> Unit,
    onApplyThemePreset: (AppThemeMode, Boolean, Boolean) -> Unit,
    onSetDailyReminderEnabled: (Boolean) -> Unit,
    onSetDailyReminderTime: (Int, Int) -> Unit,
    onSetBudgetAlertEnabled: (Boolean) -> Unit,
    onSetRecurringAlertEnabled: (Boolean) -> Unit,
    onSendTestNotification: () -> Unit,
    onSetBankAutoLogEnabled: (Boolean) -> Unit,
    onSimulateBankNotification: (String, String, String) -> Unit,
    onSetAiPersona: (AiPersona) -> Unit,
    onSetHideBalanceByDefault: (Boolean) -> Unit,
    onSetShowAiDebugBadge: (Boolean) -> Unit,
    onSeedSampleData: () -> Unit,
    onClearAllData: () -> Unit,
    onExportPdfUri: (Uri) -> Unit,
    onExportCsvUri: (Uri) -> Unit,
    onImportCsvUri: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    var budgetDialogOpen by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<Budget?>(null) }

    val quickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri -> if (uri != null) onExportPdfUri(uri) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Sổ & Quản lý",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (selectedSubTab == LedgerSubTab.HISTORY || selectedSubTab == LedgerSubTab.BUDGET) {
                    TextButton(
                        onClick = {
                            quickPdfLauncher.launch("FinMate_BaoCao_${historyState.selectedMonth.storageKey()}.pdf")
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Xuất PDF", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LedgerSubTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedSubTab == tab,
                        onClick = { onSelectSubTab(tab) },
                        label = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selectedSubTab == tab) FontWeight.Bold else FontWeight.Medium,
                                ),
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
            if (selectedSubTab == LedgerSubTab.HISTORY || selectedSubTab == LedgerSubTab.BUDGET) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    MonthSelectorBar(
                        yearMonth = historyState.selectedMonth,
                        onPrevious = onPreviousMonth,
                        onNext = onNextMonth,
                        onResetCurrent = onResetMonth,
                    )
                }
            }
        }

        when (selectedSubTab) {
            LedgerSubTab.HISTORY -> HistorySubScreen(
                state = historyState,
                masked = preferences.hideBalance,
                onQueryChange = onQueryChange,
                onSelectType = onSelectType,
                onSelectCategory = onSelectCategory,
                onSelectSource = onSelectSource,
                onSelectDayKey = onSelectDayKey,
                onClearFilters = onClearFilters,
                onTransactionClick = onTransactionClick,
                onAddTransaction = onAddTransaction,
                modifier = Modifier.weight(1f),
            )
            LedgerSubTab.BUDGET -> BudgetSubScreen(
                state = budgetState,
                masked = preferences.hideBalance,
                onAddBudget = { editingBudget = null; budgetDialogOpen = true },
                onEditBudget = { editingBudget = it; budgetDialogOpen = true },
                onCopyPrevious = onCopyPreviousBudgets,
                modifier = Modifier.weight(1f),
            )
            LedgerSubTab.PLANNING -> PlanningSection(
                state = planningState,
                masked = preferences.hideBalance,
                walletBankProfiles = preferences.walletBankProfiles,
                onSaveWalletBankProfile = onSaveWalletBankProfile,
                onSaveWallet = onSaveWallet,
                onDeleteWallet = onDeleteWallet,
                onSaveGoal = onSaveGoal,
                onContributeGoal = onContributeGoal,
                onDeleteGoal = onDeleteGoal,
                onSaveRecurring = onSaveRecurring,
                onToggleRecurring = onToggleRecurring,
                onDeleteRecurring = onDeleteRecurring,
                onRunRecurringNow = onRunRecurringNow,
                onAskAiGoalAdvice = onAskAiGoalAdvice,
                modifier = Modifier.weight(1f),
            )
            LedgerSubTab.DEBT -> DebtSection(
                state = debtState,
                wallets = planningState.wallets.map { it.wallet },
                masked = preferences.hideBalance,
                walletBankProfiles = preferences.walletBankProfiles,
                vietQrBankBin = preferences.vietQrBankBin,
                vietQrAccountNumber = preferences.vietQrAccountNumber,
                vietQrAccountName = preferences.vietQrAccountName,
                onSaveWalletBankProfile = { wid, bin, acc, name ->
                    onSaveWalletBankProfile(wid, bin, acc, name, true)
                },
                onSaveDebt = onSaveDebt,
                onSettleDebt = onSettleDebt,
                onReopenDebt = onReopenDebt,
                onDeleteDebt = onDeleteDebt,
                onCreateSplitBill = onCreateSplitBill,
                modifier = Modifier.weight(1f),
            )
            LedgerSubTab.SETTINGS -> SettingsSection(
                user = user,
                selectedMonth = historyState.selectedMonth,
                preferences = preferences,
                edgeNlpStatus = edgeNlpStatus,
                slmStatus = slmStatus,
                isImportingSlm = isImportingSlm,
                personalNlpRules = personalNlpRules,
                totalTransactionCount = totalTransactionCount,
                onRunNlpBenchmark = onRunNlpBenchmark,
                onAddPersonalNlpRule = onAddPersonalNlpRule,
                onDeletePersonalNlpRule = onDeletePersonalNlpRule,
                onClearPersonalNlpRules = onClearPersonalNlpRules,
                onImportSlmUri = onImportSlmUri,
                onRemoveSlmModel = onRemoveSlmModel,
                onOpenAdminConsole = onOpenAdminConsole,
                onUpdateProfile = onUpdateProfile,
                onChangePassword = onChangePassword,
                onSetPin = onSetPin,
                onDisablePin = onDisablePin,
                onSetBiometric = onSetBiometric,
                onLogout = onLogout,
                onSetThemeMode = onSetThemeMode,
                onSetChristmasMode = onSetChristmasMode,
                onSetSnowfallEnabled = onSetSnowfallEnabled,
                onApplyThemePreset = onApplyThemePreset,
                onSetDailyReminderEnabled = onSetDailyReminderEnabled,
                onSetDailyReminderTime = onSetDailyReminderTime,
                onSetBudgetAlertEnabled = onSetBudgetAlertEnabled,
                onSetRecurringAlertEnabled = onSetRecurringAlertEnabled,
                onSendTestNotification = onSendTestNotification,
                onSetBankAutoLogEnabled = onSetBankAutoLogEnabled,
                onSimulateBankNotification = onSimulateBankNotification,
                onSetAiPersona = onSetAiPersona,
                onSetHideBalanceByDefault = onSetHideBalanceByDefault,
                onSetShowAiDebugBadge = onSetShowAiDebugBadge,
                onSeedSampleData = onSeedSampleData,
                onClearAllData = onClearAllData,
                onExportPdfUri = onExportPdfUri,
                onExportCsvUri = onExportCsvUri,
                onImportCsvUri = onImportCsvUri,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (budgetDialogOpen) {
        AddEditBudgetDialog(
            yearMonth = budgetState.selectedMonth,
            initial = editingBudget,
            usedCategories = budgetState.items.mapTo(mutableSetOf()) { it.budget.category },
            onDismiss = { budgetDialogOpen = false },
            onSave = { cat, limit -> onUpsertBudget(cat, limit); budgetDialogOpen = false },
            onDelete = editingBudget?.let { b -> { onDeleteBudget(b.id); budgetDialogOpen = false } },
        )
    }
}

@Composable
private fun HistorySubScreen(
    state: HistoryUiState,
    masked: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectType: (TransactionType?) -> Unit,
    onSelectCategory: (Category?) -> Unit,
    onSelectSource: (TransactionSource?) -> Unit,
    onSelectDayKey: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onTransactionClick: (Transaction) -> Unit,
    onAddTransaction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = FinMateThemeDefaults.colors
    var showCalendar by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Search + Calendar toggle
        item(key = "search_bar") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.filter.query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Tìm ghi chú, danh mục...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = if (state.filter.query.isNotEmpty()) {
                        { IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Rounded.Close, "Xóa") } }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { showCalendar = !showCalendar }) {
                    Icon(
                        imageVector = if (showCalendar) Icons.AutoMirrored.Rounded.List else Icons.Rounded.CalendarMonth,
                        contentDescription = if (showCalendar) "Xem danh sách" else "Xem lịch",
                        tint = if (showCalendar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (showCalendar) {
            item(key = "calendar_grid") {
                MonthlyCalendarGrid(
                    yearMonth = state.selectedMonth,
                    daySummaries = state.calendarSummaries,
                    selectedDayKey = state.filter.selectedDayKey,
                    masked = masked,
                    onSelectDay = { key -> onSelectDayKey(key) },
                )
            }
        }

        // Primary filters
        item(key = "filters_primary") {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(selected = state.filter.type == null, onClick = { onSelectType(null) }, label = { Text("Tất cả") })
                FilterChip(selected = state.filter.type == TransactionType.EXPENSE, onClick = { onSelectType(TransactionType.EXPENSE) }, label = { Text("Chi") })
                FilterChip(selected = state.filter.type == TransactionType.INCOME, onClick = { onSelectType(TransactionType.INCOME) }, label = { Text("Thu") })
                FilterChip(selected = state.filter.type == TransactionType.TRANSFER, onClick = { onSelectType(TransactionType.TRANSFER) }, label = { Text("Chuyển ví") })
                for (source in TransactionSource.entries) {
                    FilterChip(selected = state.filter.source == source, onClick = { onSelectSource(source) }, label = { Text(source.displayName) })
                }
            }
        }

        // Category filters
        item(key = "filters_category") {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (cat in Category.entries) {
                    FilterChip(selected = state.filter.category == cat, onClick = { onSelectCategory(cat) }, label = { Text(cat.displayName) })
                }
            }
        }

        // Summary strip
        item(key = "summary_strip") {
            FinMateCard(contentPadding = 12.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("${state.filteredCount} giao dịch", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(CurrencyFormatter.formatSignedVnd(state.filteredIncome, true, masked), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), color = ext.income)
                        Text(CurrencyFormatter.formatSignedVnd(state.filteredExpense, false, masked), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), color = ext.expense)
                    }
                }
                if (state.filter.hasActiveFilters) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onClearFilters, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                            Text("Xóa bộ lọc", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        if (state.groups.isEmpty()) {
            item(key = "empty") {
                FinMateCard {
                    EmptyStateView(
                        icon = Icons.Rounded.Receipt,
                        title = if (state.totalMonthCount == 0) "Chưa có giao dịch tháng này" else "Không khớp bộ lọc",
                        subtitle = if (state.totalMonthCount == 0) "Bấm nút + để thêm giao dịch mới hoặc chuyển sang tháng khác." else "Thử đổi từ khóa hoặc xóa bớt bộ lọc đang chọn.",
                        actionLabel = if (state.totalMonthCount == 0) "Thêm giao dịch" else "Xóa bộ lọc",
                        onAction = if (state.totalMonthCount == 0) onAddTransaction else onClearFilters,
                    )
                }
            }
        } else {
            items(state.groups, key = { it.dayKey }) { group ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(group.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (group.totalIncome > 0L) {
                                Text(CurrencyFormatter.formatSignedVnd(group.totalIncome, true, masked), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = ext.income)
                            }
                            if (group.totalExpense > 0L) {
                                Text(CurrencyFormatter.formatSignedVnd(group.totalExpense, false, masked), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    FinMateCard(contentPadding = 0.dp) {
                        group.transactions.forEachIndexed { idx, tx ->
                            TransactionItemRow(transaction = tx, masked = masked, showDate = false, onClick = { onTransactionClick(tx) })
                            if (idx < group.transactions.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = ext.cardBorder)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetSubScreen(
    state: BudgetUiState,
    masked: Boolean,
    onAddBudget: () -> Unit,
    onEditBudget: (Budget) -> Unit,
    onCopyPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = FinMateThemeDefaults.colors

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.totalLimit > 0L) {
            item(key = "budget_overview") {
                val barColor = when {
                    state.totalRemaining < 0L -> ext.expense
                    state.totalRatio >= 0.8f -> ext.warning
                    else -> MaterialTheme.colorScheme.primary
                }
                FinMateCard {
                    Text("Tổng ngân sách ${state.selectedMonth.shortLabel()}/${state.selectedMonth.year}", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${CurrencyFormatter.formatVnd(state.totalSpent, masked)} / ${CurrencyFormatter.formatVnd(state.totalLimit, masked)}",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        color = barColor,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { state.totalRatio.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)),
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        drawStopIndicator = {},
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val remainLabel = if (state.totalRemaining >= 0L) "Còn lại: ${CurrencyFormatter.formatVnd(state.totalRemaining, masked)}"
                        else "Vượt: ${CurrencyFormatter.formatVnd(-state.totalRemaining, masked)}"
                        Text(remainLabel, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = if (state.totalRemaining < 0L) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant)
                        if (state.daysRemaining > 0 && state.dailyAllowance > 0L) {
                            Text("Gợi ý: ${CurrencyFormatter.formatCompact(state.dailyAllowance)}/ngày (${state.daysRemaining}d)", style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item(key = "budget_actions") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAddBudget,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Thêm hạn mức", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onCopyPrevious,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chép tháng trước", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        if (state.items.isEmpty()) {
            item(key = "budget_empty") {
                FinMateCard {
                    EmptyStateView(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = "Chưa có hạn mức chi tiêu",
                        subtitle = "Đặt hạn mức theo từng danh mục để FinMate cảnh báo khi bạn tiêu gần 80% hoặc vượt mức.",
                        actionLabel = "Tạo hạn mức đầu tiên",
                        onAction = onAddBudget,
                    )
                }
            }
        } else {
            items(state.items, key = { it.budget.id }) { progress ->
                BudgetProgressCard(progress = progress, daysRemaining = state.daysRemaining, masked = masked, onClick = { onEditBudget(progress.budget) })
            }
        }
    }
}
