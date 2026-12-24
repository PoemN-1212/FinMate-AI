package com.example.pjmobile.ui.ledger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.pjmobile.data.local.WalletBankInfo
import com.example.pjmobile.domain.analytics.GoalCoachPlan
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.RecurringFrequency
import com.example.pjmobile.domain.model.RecurringRule
import com.example.pjmobile.domain.model.SavingGoal
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.Wallet
import com.example.pjmobile.domain.model.WalletType
import com.example.pjmobile.domain.model.newUuid
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import com.example.pjmobile.domain.util.VietQrGenerator
import com.example.pjmobile.ui.components.BankProfileFormFields
import com.example.pjmobile.ui.components.EmptyStateView
import com.example.pjmobile.ui.components.FinMateCard
import com.example.pjmobile.ui.components.GoalCoachSheet
import com.example.pjmobile.ui.components.QuickWalletVietQrDialog
import com.example.pjmobile.ui.theme.FinMateThemeDefaults

fun WalletType.icon(): ImageVector = when (this) {
    WalletType.CASH -> Icons.Rounded.Payments
    WalletType.BANK -> Icons.Rounded.AccountBalance
    WalletType.E_WALLET -> Icons.Rounded.AccountBalanceWallet
    WalletType.CREDIT -> Icons.Rounded.CreditCard
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF0F766E)): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

@Composable
fun PlanningSection(
    state: PlanningUiState,
    masked: Boolean,
    walletBankProfiles: Map<String, WalletBankInfo>,
    onSaveWalletBankProfile: (walletId: String, bankBin: String, accountNumber: String, accountName: String, showToast: Boolean) -> Unit,
    onSaveWallet: (Wallet) -> Unit,
    onDeleteWallet: (String) -> Unit,
    onSaveGoal: (SavingGoal) -> Unit,
    onContributeGoal: (goalId: String, amount: Long, walletId: String?) -> Unit,
    onDeleteGoal: (String) -> Unit,
    onSaveRecurring: (RecurringRule) -> Unit,
    onToggleRecurring: (String, Boolean) -> Unit,
    onDeleteRecurring: (String) -> Unit,
    onRunRecurringNow: () -> Unit,
    onAskAiGoalAdvice: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val ext = FinMateThemeDefaults.colors
    var editingWallet by remember { mutableStateOf<Wallet?>(null) }
    var showWalletDialog by remember { mutableStateOf(false) }
    var qrWallet by remember { mutableStateOf<Wallet?>(null) }

    var editingGoal by remember { mutableStateOf<SavingGoal?>(null) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var contributingGoal by remember { mutableStateOf<SavingGoal?>(null) }
    var coachingPlan by remember { mutableStateOf<GoalCoachPlan?>(null) }

    var editingRule by remember { mutableStateOf<RecurringRule?>(null) }
    var showRuleDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. WALLETS
        item(key = "wallets_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Ví & Tài khoản (${state.wallets.size})", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { editingWallet = null; showWalletDialog = true }) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thêm ví")
                }
            }
        }
        items(state.wallets, key = { "w_${it.wallet.id}" }) { wb ->
            val accent = parseHexColor(wb.wallet.colorHex)
            val bankInfo = walletBankProfiles[wb.wallet.id]
            val bankShort = bankInfo?.let { VietQrGenerator.findBankByBin(it.bankBin)?.shortName }
            FinMateCard(
                contentPadding = 14.dp,
                onClick = { editingWallet = wb.wallet; showWalletDialog = true },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(wb.wallet.type.icon(), null, tint = accent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(wb.wallet.name, style = MaterialTheme.typography.titleMedium)
                        val subtitle = when {
                            wb.wallet.type == WalletType.BANK && bankInfo != null && bankInfo.accountNumber.isNotBlank() ->
                                "${bankShort ?: "VietQR"} · ••••${bankInfo.accountNumber.takeLast(4)}"
                            wb.wallet.type == WalletType.BANK ->
                                "Ngân hàng · Chạm QR để gắn STK"
                            else -> wb.wallet.type.displayName
                        }
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (wb.wallet.type == WalletType.BANK) {
                        FilledTonalIconButton(
                            onClick = { qrWallet = wb.wallet },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = "Mã VietQR nhận tiền",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = CurrencyFormatter.formatBalance(wb.currentBalance, masked),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        color = if (wb.currentBalance >= 0) MaterialTheme.colorScheme.onSurface else ext.expense,
                    )
                }
            }
        }

        // 2. SAVING GOALS
        item(key = "goals_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Mục tiêu tiết kiệm (${state.goals.size})", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { editingGoal = null; showGoalDialog = true }) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thêm mục tiêu")
                }
            }
        }
        if (state.goals.isEmpty()) {
            item(key = "goals_empty") {
                FinMateCard {
                    EmptyStateView(
                        icon = Icons.Rounded.Savings,
                        title = "Chưa có mục tiêu tiết kiệm",
                        subtitle = "Đặt mục tiêu (mua laptop, quỹ dự phòng...) để theo dõi tiến độ tích lũy.",
                        actionLabel = "Tạo mục tiêu",
                        onAction = { editingGoal = null; showGoalDialog = true },
                    )
                }
            }
        } else {
            items(state.goals, key = { "g_${it.id}" }) { goal ->
                val accent = parseHexColor(goal.colorHex)
                FinMateCard(
                    contentPadding = 14.dp,
                    onClick = { editingGoal = goal; showGoalDialog = true },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(goal.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text(
                                text = "${CurrencyFormatter.formatVnd(goal.currentAmount, masked)} / ${CurrencyFormatter.formatVnd(goal.targetAmount, masked)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (goal.completed) ext.incomeContainer else accent.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = if (goal.completed) "Hoàn thành" else "${goal.percentInt}%",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (goal.completed) ext.income else accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { goal.ratio },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                        color = if (goal.completed) ext.income else accent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        drawStopIndicator = {},
                    )
                    Spacer(Modifier.height(10.dp))
                    val coachPlan = state.goalCoachPlans[goal.id]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val deadlineText = goal.deadlineTimestamp?.let { "Hạn: ${DateTimeUtils.formatFullDate(it)}" }
                                ?: "Còn ${CurrencyFormatter.formatVnd(goal.remainingAmount, masked)}"
                            Text(deadlineText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (coachPlan != null && !goal.completed && coachPlan.requiredPerDay > 0L) {
                                Text(
                                    text = "AI Coach: ~${CurrencyFormatter.formatCompact(coachPlan.requiredPerDay)}/ngày · ${coachPlan.status.badgeLabel}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ext.aiAccent,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (coachPlan != null) {
                                OutlinedButton(
                                    onClick = { coachingPlan = coachPlan },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(14.dp), tint = ext.aiAccent)
                                    Spacer(Modifier.width(4.dp))
                                    Text("AI Lộ trình", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (!goal.completed) {
                                OutlinedButton(
                                    onClick = { contributingGoal = goal },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("+ Nạp", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. RECURRING RULES
        item(key = "recurring_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Giao dịch định kỳ (${state.recurringRules.size})", style = MaterialTheme.typography.titleMedium)
                Row {
                    TextButton(onClick = onRunRecurringNow) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                        Text("Chạy ngay")
                    }
                    TextButton(onClick = { editingRule = null; showRuleDialog = true }) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Text("Thêm")
                    }
                }
            }
        }
        if (state.recurringRules.isEmpty()) {
            item(key = "recurring_empty") {
                FinMateCard {
                    EmptyStateView(
                        icon = Icons.Rounded.EventRepeat,
                        title = "Chưa có lịch định kỳ",
                        subtitle = "Thiết lập tiền trọ, wifi, lương hàng tháng để ứng dụng tự động ghi sổ đúng hạn.",
                        actionLabel = "Thêm lịch định kỳ",
                        onAction = { editingRule = null; showRuleDialog = true },
                    )
                }
            }
        } else {
            items(state.recurringRules, key = { "r_${it.id}" }) { rule ->
                FinMateCard(
                    contentPadding = 14.dp,
                    onClick = { editingRule = rule; showRuleDialog = true },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${rule.frequency.displayName} · ${rule.category.displayName} · Kế tiếp: ${DateTimeUtils.formatFullDate(rule.nextRunTimestamp)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = CurrencyFormatter.formatSignedVnd(rule.amount, rule.type == TransactionType.INCOME, masked),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = if (rule.type == TransactionType.INCOME) ext.income else ext.expense,
                            )
                        }
                        Switch(
                            checked = rule.active,
                            onCheckedChange = { onToggleRecurring(rule.id, it) },
                        )
                    }
                }
            }
        }
    }

    if (showWalletDialog) {
        WalletEditDialog(
            initial = editingWallet,
            initialBankInfo = editingWallet?.let { walletBankProfiles[it.id] },
            canDelete = editingWallet != null && state.wallets.size > 1,
            onDismiss = { showWalletDialog = false },
            onSave = { wallet, bankInfo ->
                onSaveWallet(wallet)
                if (wallet.type == WalletType.BANK && bankInfo != null && bankInfo.accountNumber.isNotBlank()) {
                    onSaveWalletBankProfile(wallet.id, bankInfo.bankBin, bankInfo.accountNumber, bankInfo.accountName, false)
                } else {
                    onSaveWalletBankProfile(wallet.id, "", "", "", false)
                }
                showWalletDialog = false
            },
            onDelete = { id -> onDeleteWallet(id); showWalletDialog = false },
        )
    }

    qrWallet?.let { w ->
        QuickWalletVietQrDialog(
            wallet = w,
            bankInfo = walletBankProfiles[w.id],
            onSaveBankInfo = { bin, accNum, accName ->
                onSaveWalletBankProfile(w.id, bin, accNum, accName, true)
            },
            onDismiss = { qrWallet = null },
        )
    }

    if (showGoalDialog) {
        GoalEditDialog(
            initial = editingGoal,
            onDismiss = { showGoalDialog = false },
            onSave = { onSaveGoal(it); showGoalDialog = false },
            onDelete = { id -> onDeleteGoal(id); showGoalDialog = false },
        )
    }

    contributingGoal?.let { goal ->
        ContributeGoalDialog(
            goal = goal,
            wallets = state.wallets.map { it.wallet },
            onDismiss = { contributingGoal = null },
            onConfirm = { amount, walletId ->
                onContributeGoal(goal.id, amount, walletId)
                contributingGoal = null
            },
        )
    }

    if (showRuleDialog) {
        RecurringEditDialog(
            initial = editingRule,
            defaultWalletId = state.wallets.firstOrNull()?.wallet?.id,
            onDismiss = { showRuleDialog = false },
            onSave = { onSaveRecurring(it); showRuleDialog = false },
            onDelete = { id -> onDeleteRecurring(id); showRuleDialog = false },
        )
    }

    coachingPlan?.let { plan ->
        GoalCoachSheet(
            plan = plan,
            masked = masked,
            onContributeNow = { contributingGoal = plan.goal },
            onAskAiDeepDive = onAskAiGoalAdvice,
            onDismiss = { coachingPlan = null },
        )
    }
}

@Composable
private fun WalletEditDialog(
    initial: Wallet?,
    initialBankInfo: WalletBankInfo?,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (Wallet, WalletBankInfo?) -> Unit,
    onDelete: (String) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var type by remember(initial) { mutableStateOf(initial?.type ?: WalletType.CASH) }
    var initialBal by remember(initial) { mutableStateOf(initial?.initialBalance?.toString() ?: "0") }
    var bankBin by remember(initial, initialBankInfo) {
        mutableStateOf(
            initialBankInfo?.bankBin?.ifBlank { null }
                ?: initial?.let { VietQrGenerator.guessBankBinFromWalletName(it.name) }
                ?: "970436",
        )
    }
    var accountNum by remember(initialBankInfo) { mutableStateOf(initialBankInfo?.accountNumber ?: "") }
    var accountName by remember(initialBankInfo) { mutableStateOf(initialBankInfo?.accountName ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Thêm ví mới" else "Chỉnh sửa ví") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { next ->
                        name = next
                        if (initialBankInfo == null && accountNum.isBlank() && type == WalletType.BANK) {
                            bankBin = VietQrGenerator.guessBankBinFromWalletName(next)
                        }
                    },
                    label = { Text("Tên ví (VD: Vietcombank, MB Bank)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    WalletType.entries.forEach { wt ->
                        val selected = wt == type
                        Surface(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable {
                                type = wt
                                if (wt == WalletType.BANK && initialBankInfo == null && accountNum.isBlank()) {
                                    bankBin = VietQrGenerator.guessBankBinFromWalletName(name)
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(wt.icon(), null, modifier = Modifier.size(16.dp))
                                Text(wt.displayName, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                }
                val formatted = CurrencyFormatter.formatGroupedDigits(initialBal)
                OutlinedTextField(
                    value = TextFieldValue(formatted, TextRange(formatted.length)),
                    onValueChange = { initialBal = it.text.filter { ch -> ch.isDigit() }.take(12) },
                    label = { Text("Số dư ban đầu (VNĐ)") },
                    suffix = { Text("₫") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (type == WalletType.BANK) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Text(
                        text = "Thông tin nhận VietQR (Tùy chọn)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Chỉ lưu riêng trên máy để tạo mã QR nhận tiền, không đồng bộ lên Cloud và không yêu cầu mật khẩu ngân hàng.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BankProfileFormFields(
                        selectedBin = bankBin,
                        onSelectBin = { bankBin = it },
                        accountNumber = accountNum,
                        onAccountNumberChange = { accountNum = it },
                        accountName = accountName,
                        onAccountNameChange = { accountName = it },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.trim().isEmpty()) return@TextButton
                    val colorHex = when (type) {
                        WalletType.CASH -> "#0F766E"
                        WalletType.BANK -> "#2563EB"
                        WalletType.E_WALLET -> "#DB2777"
                        WalletType.CREDIT -> "#7C3AED"
                    }
                    val bankInfo = if (type == WalletType.BANK && accountNum.trim().length >= 4) {
                        WalletBankInfo(
                            bankBin = bankBin,
                            accountNumber = accountNum.trim(),
                            accountName = accountName.trim(),
                        )
                    } else {
                        null
                    }
                    onSave(
                        Wallet(
                            id = initial?.id ?: newUuid(),
                            name = name.trim(),
                            type = type,
                            initialBalance = initialBal.toLongOrNull() ?: 0L,
                            colorHex = initial?.colorHex ?: colorHex,
                            isDefault = initial?.isDefault ?: false,
                        ),
                        bankInfo,
                    )
                },
            ) { Text("Lưu", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (canDelete && initial != null) {
                    TextButton(onClick = { onDelete(initial.id) }) {
                        Text("Xóa", color = FinMateThemeDefaults.colors.expense)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Hủy") }
            }
        },
    )
}

@Composable
private fun GoalEditDialog(
    initial: SavingGoal?,
    onDismiss: () -> Unit,
    onSave: (SavingGoal) -> Unit,
    onDelete: (String) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var target by remember(initial) { mutableStateOf(initial?.targetAmount?.toString() ?: "") }
    var current by remember(initial) { mutableStateOf(initial?.currentAmount?.toString() ?: "0") }
    var deadlineMonths by remember(initial) { mutableStateOf<Int?>(if (initial == null) 3 else null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Mục tiêu tiết kiệm mới" else "Sửa mục tiêu") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên mục tiêu (VD: Mua Laptop)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                val targetFmt = CurrencyFormatter.formatGroupedDigits(target)
                OutlinedTextField(
                    value = TextFieldValue(targetFmt, TextRange(targetFmt.length)),
                    onValueChange = { target = it.text.filter { ch -> ch.isDigit() }.take(12) },
                    label = { Text("Số tiền mục tiêu") },
                    suffix = { Text("₫") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                val curFmt = CurrencyFormatter.formatGroupedDigits(current)
                OutlinedTextField(
                    value = TextFieldValue(curFmt, TextRange(curFmt.length)),
                    onValueChange = { current = it.text.filter { ch -> ch.isDigit() }.take(12) },
                    label = { Text("Đã tiết kiệm được") },
                    suffix = { Text("₫") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Hạn hoàn thành (cho AI Goal Coach)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1 to "1T", 3 to "3T", 6 to "6T", 12 to "1 năm").forEach { (m, label) ->
                            FilterChip(
                                selected = deadlineMonths == m,
                                onClick = { deadlineMonths = if (deadlineMonths == m) null else m },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val t = CurrencyFormatter.parseDigits(target) ?: return@TextButton
                    if (name.trim().isEmpty()) return@TextButton
                    val resolvedDeadline = deadlineMonths?.let { months ->
                        java.util.Calendar.getInstance().apply { add(java.util.Calendar.MONTH, months) }.timeInMillis
                    } ?: initial?.deadlineTimestamp
                    onSave(
                        SavingGoal(
                            id = initial?.id ?: newUuid(),
                            name = name.trim(),
                            targetAmount = t,
                            currentAmount = current.toLongOrNull() ?: 0L,
                            deadlineTimestamp = resolvedDeadline,
                            colorHex = initial?.colorHex ?: "#0F766E",
                        ),
                    )
                },
            ) { Text("Lưu", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { onDelete(initial.id) }) {
                        Text("Xóa", color = FinMateThemeDefaults.colors.expense)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Hủy") }
            }
        },
    )
}

@Composable
private fun ContributeGoalDialog(
    goal: SavingGoal,
    wallets: List<Wallet>,
    onDismiss: () -> Unit,
    onConfirm: (Long, String?) -> Unit,
) {
    var digits by remember { mutableStateOf("500000") }
    var selectedWalletId by remember(wallets) { mutableStateOf(wallets.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nạp vào: ${goal.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val fmt = CurrencyFormatter.formatGroupedDigits(digits)
                OutlinedTextField(
                    value = TextFieldValue(fmt, TextRange(fmt.length)),
                    onValueChange = { digits = it.text.filter { ch -> ch.isDigit() }.take(12) },
                    label = { Text("Số tiền nạp") },
                    suffix = { Text("₫") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (wallets.isNotEmpty()) {
                    Text("Trừ từ ví", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        wallets.take(3).forEach { w ->
                            val selected = w.id == selectedWalletId
                            Surface(
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { selectedWalletId = w.id },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            ) {
                                Text(
                                    text = w.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = CurrencyFormatter.parseDigits(digits) ?: return@Button
                    onConfirm(amt, selectedWalletId)
                },
            ) { Text("Nạp tiền") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        },
    )
}

@Composable
private fun RecurringEditDialog(
    initial: RecurringRule?,
    defaultWalletId: String?,
    onDismiss: () -> Unit,
    onSave: (RecurringRule) -> Unit,
    onDelete: (String) -> Unit,
) {
    var title by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var digits by remember(initial) { mutableStateOf(initial?.amount?.toString() ?: "") }
    var type by remember(initial) { mutableStateOf(initial?.type ?: TransactionType.EXPENSE) }
    var freq by remember(initial) { mutableStateOf(initial?.frequency ?: RecurringFrequency.MONTHLY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Lịch giao dịch định kỳ" else "Sửa lịch định kỳ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Tên khoản (VD: Tiền trọ, Lương)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                val fmt = CurrencyFormatter.formatGroupedDigits(digits)
                OutlinedTextField(
                    value = TextFieldValue(fmt, TextRange(fmt.length)),
                    onValueChange = { digits = it.text.filter { ch -> ch.isDigit() }.take(12) },
                    label = { Text("Số tiền") },
                    suffix = { Text("₫") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEach { opt ->
                        val selected = type == opt
                        Surface(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { type = opt },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(opt.displayName, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    RecurringFrequency.entries.forEach { f ->
                        val selected = freq == f
                        Surface(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { freq = f },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(f.displayName.removePrefix("Hàng "), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val amt = CurrencyFormatter.parseDigits(digits) ?: return@TextButton
                    if (title.trim().isEmpty()) return@TextButton
                    onSave(
                        RecurringRule(
                            id = initial?.id ?: newUuid(),
                            walletId = initial?.walletId ?: defaultWalletId,
                            title = title.trim(),
                            amount = amt,
                            type = type,
                            category = if (type == TransactionType.INCOME) Category.THU_NHAP else (initial?.category ?: Category.HOA_DON),
                            frequency = freq,
                            nextRunTimestamp = initial?.nextRunTimestamp ?: System.currentTimeMillis(),
                            active = initial?.active ?: true,
                        ),
                    )
                },
            ) { Text("Lưu", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { onDelete(initial.id) }) {
                        Text("Xóa", color = FinMateThemeDefaults.colors.expense)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Hủy") }
            }
        },
    )
}
