package com.example.pjmobile.ui.ledger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pjmobile.data.repository.SplitBillParticipant
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.DebtRecord
import com.example.pjmobile.data.local.WalletBankInfo
import com.example.pjmobile.domain.model.DebtType
import com.example.pjmobile.domain.model.Wallet
import com.example.pjmobile.domain.model.newUuid
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import com.example.pjmobile.ui.components.EmptyStateView
import com.example.pjmobile.ui.components.FinMateCard
import com.example.pjmobile.ui.components.VietQrCollectDialog
import com.example.pjmobile.ui.theme.FinMateThemeDefaults

private enum class DebtFilterTab(val label: String) {
    OPEN("Đang mở"),
    SETTLED("Đã tất toán"),
    ALL("Tất cả"),
}

@Composable
fun DebtSection(
    state: DebtUiState,
    wallets: List<Wallet>,
    masked: Boolean,
    walletBankProfiles: Map<String, WalletBankInfo>,
    vietQrBankBin: String,
    vietQrAccountNumber: String,
    vietQrAccountName: String,
    onSaveWalletBankProfile: (walletId: String, bankBin: String, accountNumber: String, accountName: String) -> Unit,
    onSaveDebt: (DebtRecord) -> Unit,
    onSettleDebt: (debtId: String, recordTx: Boolean, walletId: String?) -> Unit,
    onReopenDebt: (String) -> Unit,
    onDeleteDebt: (String) -> Unit,
    onCreateSplitBill: (
        title: String,
        paidByMe: Boolean,
        participants: List<SplitBillParticipant>,
        myShareAmount: Long,
        logMyShareAsExpense: Boolean,
        category: Category,
        walletId: String?,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = FinMateThemeDefaults.colors
    var filterTab by remember { mutableStateOf(DebtFilterTab.OPEN) }
    var editingDebt by remember { mutableStateOf<DebtRecord?>(null) }
    var showAddDebtDialog by remember { mutableStateOf(false) }
    var settlingDebt by remember { mutableStateOf<DebtRecord?>(null) }
    var qrDebt by remember { mutableStateOf<DebtRecord?>(null) }
    var showSplitBillDialog by remember { mutableStateOf(false) }

    val visibleDebts = remember(state.debts, filterTab) {
        when (filterTab) {
            DebtFilterTab.OPEN -> state.debts.filterNot { it.isSettled }
            DebtFilterTab.SETTLED -> state.debts.filter { it.isSettled }
            DebtFilterTab.ALL -> state.debts
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Overview Summary Card
        item(key = "debt_summary") {
            FinMateCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Handshake, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Tổng quan Sổ Nợ & Cho vay", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = ext.incomeContainer.copy(alpha = 0.65f),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Họ nợ mình", style = MaterialTheme.typography.labelMedium, color = ext.income)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = CurrencyFormatter.formatVnd(state.totalOwedToMe, masked),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = ext.income,
                                maxLines = 1,
                            )
                            Text(
                                text = "${state.openLendCount} khoản đang mở",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = ext.expenseContainer.copy(alpha = 0.65f),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Mình nợ họ", style = MaterialTheme.typography.labelMedium, color = ext.expense)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = CurrencyFormatter.formatVnd(state.totalIOwe, masked),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = ext.expense,
                                maxLines = 1,
                            )
                            Text(
                                text = "${state.openBorrowCount} khoản đang mở",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Primary actions: Add Debt + Split Bill
        item(key = "debt_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { editingDebt = null; showAddDebtDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thêm khoản nợ", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { showSplitBillDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Groups, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Chia tiền nhóm", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Filter chips
        item(key = "debt_filters") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DebtFilterTab.entries.forEach { tab ->
                    FilterChip(
                        selected = filterTab == tab,
                        onClick = { filterTab = tab },
                        label = { Text(tab.label) },
                    )
                }
            }
        }

        if (visibleDebts.isEmpty()) {
            item(key = "debt_empty") {
                FinMateCard {
                    EmptyStateView(
                        icon = Icons.Rounded.Handshake,
                        title = if (filterTab == DebtFilterTab.OPEN) "Không có khoản nợ đang mở" else "Chưa có bản ghi nào",
                        subtitle = "Ghi nhận khoản cho vay/đi vay hoặc bấm \"Chia tiền nhóm\" sau bữa ăn để không quên ai nợ mình.",
                        actionLabel = "Chia tiền nhóm ngay",
                        onAction = { showSplitBillDialog = true },
                    )
                }
            }
        } else {
            items(visibleDebts, key = { "debt_${it.id}" }) { debt ->
                val isLend = debt.type == DebtType.LEND
                val accent = if (isLend) ext.income else ext.expense
                val accentBg = if (isLend) ext.incomeContainer else ext.expenseContainer
                val initial = debt.personName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

                FinMateCard(
                    contentPadding = 14.dp,
                    onClick = { editingDebt = debt; showAddDebtDialog = true },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(accentBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = accent,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = debt.personName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                Surface(shape = RoundedCornerShape(50), color = accentBg) {
                                    Text(
                                        text = debt.type.displayName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (debt.note.isNotBlank()) {
                                Text(
                                    text = debt.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val metaText = when {
                                debt.isSettled && debt.settledAt != null -> "Đã tất toán ${DateTimeUtils.formatFullDate(debt.settledAt)}"
                                debt.isOverdue && debt.dueDate != null -> "Quá hạn: ${DateTimeUtils.formatFullDate(debt.dueDate)}"
                                debt.dueDate != null -> "Hạn: ${DateTimeUtils.formatFullDate(debt.dueDate)}"
                                else -> "Tạo ${DateTimeUtils.formatFullDate(debt.createdAt)}"
                            }
                            Text(
                                text = metaText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (debt.isOverdue) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = CurrencyFormatter.formatVnd(debt.amount, masked),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = if (debt.isSettled) MaterialTheme.colorScheme.onSurfaceVariant else accent,
                            )
                            Spacer(Modifier.height(4.dp))
                            if (!debt.isSettled) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (isLend) {
                                        OutlinedButton(
                                            onClick = { qrDebt = debt },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) {
                                            Icon(Icons.Rounded.QrCode2, null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("QR", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { settlingDebt = debt },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(debt.type.actionVerb, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            } else {
                                TextButton(
                                    onClick = { onReopenDebt(debt.id) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                ) {
                                    Icon(Icons.Rounded.Replay, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Mở lại", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDebtDialog) {
        AddEditDebtDialog(
            initial = editingDebt,
            onDismiss = { showAddDebtDialog = false },
            onSave = {
                onSaveDebt(it)
                showAddDebtDialog = false
            },
            onDelete = { id ->
                onDeleteDebt(id)
                showAddDebtDialog = false
            },
        )
    }

    settlingDebt?.let { debt ->
        SettleDebtDialog(
            debt = debt,
            wallets = wallets,
            onDismiss = { settlingDebt = null },
            onConfirm = { recordTx, walletId ->
                onSettleDebt(debt.id, recordTx, walletId)
                settlingDebt = null
            },
        )
    }

    if (showSplitBillDialog) {
        SplitBillDialog(
            wallets = wallets,
            onDismiss = { showSplitBillDialog = false },
            onConfirm = { title, paidByMe, participants, myShare, logMine, cat, walletId ->
                onCreateSplitBill(title, paidByMe, participants, myShare, logMine, cat, walletId)
                showSplitBillDialog = false
            },
        )
    }

    qrDebt?.let { debt ->
        VietQrCollectDialog(
            debt = debt,
            wallets = wallets,
            walletBankProfiles = walletBankProfiles,
            legacyBankBin = vietQrBankBin,
            legacyAccountNumber = vietQrAccountNumber,
            legacyAccountName = vietQrAccountName,
            onSaveWalletBankProfile = onSaveWalletBankProfile,
            onConfirmCollectedToWallet = { walletId ->
                onSettleDebt(debt.id, true, walletId)
                qrDebt = null
            },
            onDismiss = { qrDebt = null },
        )
    }
}

@Composable
private fun AddEditDebtDialog(
    initial: DebtRecord?,
    onDismiss: () -> Unit,
    onSave: (DebtRecord) -> Unit,
    onDelete: (String) -> Unit,
) {
    var personName by remember(initial) { mutableStateOf(initial?.personName ?: "") }
    var digits by remember(initial) { mutableStateOf(initial?.amount?.toString() ?: "") }
    var type by remember(initial) { mutableStateOf(initial?.type ?: DebtType.LEND) }
    var note by remember(initial) { mutableStateOf(initial?.note ?: "") }
    var dueDaysOffset by remember(initial) { mutableStateOf<Int?>(if (initial == null) 7 else null) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Thêm khoản nợ / cho vay" else "Chỉnh sửa khoản nợ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    DebtType.entries.forEachIndexed { idx, dt ->
                        SegmentedButton(
                            selected = type == dt,
                            onClick = { type = dt },
                            shape = SegmentedButtonDefaults.itemShape(idx, DebtType.entries.size),
                        ) { Text(dt.displayName, style = MaterialTheme.typography.labelMedium) }
                    }
                }
                OutlinedTextField(
                    value = personName,
                    onValueChange = { personName = it; error = null },
                    label = { Text("Tên người liên quan") },
                    placeholder = { Text("VD: Minh Khôi, Bảo Ngọc") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                val fmt = CurrencyFormatter.formatGroupedDigits(digits)
                OutlinedTextField(
                    value = TextFieldValue(fmt, TextRange(fmt.length)),
                    onValueChange = { digits = it.text.filter { ch -> ch.isDigit() }.take(12); error = null },
                    label = { Text("Số tiền (VNĐ)") },
                    suffix = { Text("₫") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Ghi chú (tùy chọn)") },
                    placeholder = { Text("VD: Ứng tiền mua vé xem phim") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Hẹn trả", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(null to "Không", 3 to "+3 ngày", 7 to "+7 ngày", 30 to "+30 ngày").forEach { (days, label) ->
                            FilterChip(
                                selected = dueDaysOffset == days,
                                onClick = { dueDaysOffset = days },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = FinMateThemeDefaults.colors.expense)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val amt = CurrencyFormatter.parseDigits(digits)
                    if (personName.trim().length < 2) {
                        error = "Vui lòng nhập tên người liên quan."
                        return@TextButton
                    }
                    if (amt == null || amt <= 0L) {
                        error = "Vui lòng nhập số tiền hợp lệ."
                        return@TextButton
                    }
                    val dueMs = dueDaysOffset?.let { System.currentTimeMillis() + it * 86_400_000L } ?: initial?.dueDate
                    onSave(
                        DebtRecord(
                            id = initial?.id ?: newUuid(),
                            personName = personName.trim(),
                            amount = amt,
                            type = type,
                            note = note.trim(),
                            groupTitle = initial?.groupTitle,
                            dueDate = dueMs,
                            isSettled = initial?.isSettled ?: false,
                            settledAt = initial?.settledAt,
                            linkedTransactionId = initial?.linkedTransactionId,
                            createdAt = initial?.createdAt ?: System.currentTimeMillis(),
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
private fun SettleDebtDialog(
    debt: DebtRecord,
    wallets: List<Wallet>,
    onDismiss: () -> Unit,
    onConfirm: (recordTx: Boolean, walletId: String?) -> Unit,
) {
    var recordTx by remember { mutableStateOf(true) }
    var selectedWalletId by remember(wallets) {
        mutableStateOf(wallets.firstOrNull { it.isDefault }?.id ?: wallets.firstOrNull()?.id)
    }
    val actionTitle = if (debt.type == DebtType.LEND) {
        "Xác nhận đã thu ${CurrencyFormatter.formatVnd(debt.amount)} từ ${debt.personName}?"
    } else {
        "Xác nhận đã trả ${CurrencyFormatter.formatVnd(debt.amount)} cho ${debt.personName}?"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tất toán khoản nợ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(actionTitle, style = MaterialTheme.typography.bodyMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Đồng thời cập nhật số dư ví", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (debt.type == DebtType.LEND) "Tự tạo giao dịch Thu nhập vào ví" else "Tự tạo giao dịch Chi tiêu trừ từ ví",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = recordTx, onCheckedChange = { recordTx = it })
                }
                if (recordTx && wallets.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        wallets.forEach { w ->
                            FilterChip(
                                selected = selectedWalletId == w.id,
                                onClick = { selectedWalletId = w.id },
                                label = { Text(w.name) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(recordTx, selectedWalletId) }) {
                Text(debt.type.actionVerb)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        },
    )
}

private data class SplitRowDraft(
    val name: String,
    val customDigits: String = "",
)

@Composable
private fun SplitBillDialog(
    wallets: List<Wallet>,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        paidByMe: Boolean,
        participants: List<SplitBillParticipant>,
        myShareAmount: Long,
        logMyShareAsExpense: Boolean,
        category: Category,
        walletId: String?,
    ) -> Unit,
) {
    var billTitle by remember { mutableStateOf("") }
    var totalDigits by remember { mutableStateOf("") }
    var paidByMe by remember { mutableStateOf(true) }
    var evenSplit by remember { mutableStateOf(true) }
    var logMyShare by remember { mutableStateOf(true) }
    var selectedCategory by remember { mutableStateOf(Category.AN_UONG) }
    var selectedWalletId by remember(wallets) {
        mutableStateOf(wallets.firstOrNull { it.isDefault }?.id ?: wallets.firstOrNull()?.id)
    }
    var memberCount by remember { mutableIntStateOf(3) } // includes myself
    val friends = remember {
        mutableStateListOf(
            SplitRowDraft("Bạn 1"),
            SplitRowDraft("Bạn 2"),
        )
    }
    var error by remember { mutableStateOf<String?>(null) }

    val totalAmount = CurrencyFormatter.parseDigits(totalDigits) ?: 0L
    val evenPerPerson = if (totalAmount > 0L && memberCount > 0) totalAmount / memberCount else 0L
    val customFriendsSum = friends.sumOf { CurrencyFormatter.parseDigits(it.customDigits) ?: 0L }
    val myShare = if (evenSplit) {
        (totalAmount - evenPerPerson * friends.size).coerceAtLeast(0L)
    } else {
        (totalAmount - customFriendsSum).coerceAtLeast(0L)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chia tiền nhóm (Split Bill)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = billTitle,
                    onValueChange = { billTitle = it; error = null },
                    label = { Text("Tên hóa đơn chung") },
                    placeholder = { Text("VD: Lẩu hải sản nhóm đồ án") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                val fmtTotal = CurrencyFormatter.formatGroupedDigits(totalDigits)
                OutlinedTextField(
                    value = TextFieldValue(fmtTotal, TextRange(fmtTotal.length)),
                    onValueChange = { totalDigits = it.text.filter { ch -> ch.isDigit() }.take(12); error = null },
                    label = { Text("Tổng tiền hóa đơn") },
                    suffix = { Text("₫") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = paidByMe,
                        onClick = { paidByMe = true },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text("Mình trả trước", style = MaterialTheme.typography.labelSmall) }
                    SegmentedButton(
                        selected = !paidByMe,
                        onClick = { paidByMe = false },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text("Bạn trả giúp", style = MaterialTheme.typography.labelSmall) }
                }

                if (paidByMe) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = evenSplit,
                            onClick = { evenSplit = true },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text("Chia đều ($memberCount người)", style = MaterialTheme.typography.labelSmall) }
                        SegmentedButton(
                            selected = !evenSplit,
                            onClick = { evenSplit = false },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text("Chia tùy chỉnh", style = MaterialTheme.typography.labelSmall) }
                    }
                }

                // Participant rows
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (paidByMe) "Danh sách bạn cần thu (${friends.size} bạn)" else "Người đã trả tiền giúp bạn",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    if (paidByMe && friends.size < 8) {
                        TextButton(
                            onClick = {
                                friends.add(SplitRowDraft("Bạn ${friends.size + 1}"))
                                memberCount = friends.size + 1
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(14.dp))
                            Text("Thêm bạn", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                val shownList = if (paidByMe) friends else friends.take(1)
                shownList.forEachIndexed { idx, draft ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = draft.name,
                            onValueChange = { friends[idx] = draft.copy(name = it) },
                            label = { Text(if (paidByMe) "Tên bạn" else "Tên người trả") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.2f),
                        )
                        if (paidByMe && !evenSplit) {
                            OutlinedTextField(
                                value = draft.customDigits,
                                onValueChange = { v ->
                                    friends[idx] = draft.copy(customDigits = v.filter { it.isDigit() }.take(10))
                                },
                                label = { Text("Số tiền") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            )
                        } else if (!paidByMe) {
                            // If friend paid, ask total people to compute my share
                            OutlinedTextField(
                                value = memberCount.toString(),
                                onValueChange = { v ->
                                    val n = v.filter { it.isDigit() }.toIntOrNull()?.coerceIn(2, 20)
                                    if (n != null) memberCount = n
                                },
                                label = { Text("Số người") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(0.8f),
                            )
                        } else {
                            Text(
                                text = CurrencyFormatter.formatCompact(evenPerPerson),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (paidByMe && friends.size > 1) {
                            IconButton(
                                onClick = {
                                    friends.removeAt(idx)
                                    memberCount = friends.size + 1
                                },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(Icons.Rounded.Close, "Xóa", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Live breakdown preview
                if (totalAmount > 0L) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                            val myLabel = if (paidByMe) {
                                "Phần của mình: ${CurrencyFormatter.formatVnd(myShare)}"
                            } else {
                                "Phần mình nợ ${friends.firstOrNull()?.name ?: "bạn"}: ${CurrencyFormatter.formatVnd(evenPerPerson)}"
                            }
                            Text(myLabel, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }

                if (paidByMe) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { logMyShare = !logMyShare },
                    ) {
                        Checkbox(checked = logMyShare, onCheckedChange = { logMyShare = it })
                        Text("Tự ghi phần của mình vào sổ Chi tiêu", style = MaterialTheme.typography.bodySmall)
                    }
                    if (logMyShare) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(Category.AN_UONG, Category.GIAI_TRI, Category.DI_CHUYEN, Category.MUA_SAM, Category.KHAC).forEach { c ->
                                FilterChip(
                                    selected = selectedCategory == c,
                                    onClick = { selectedCategory = c },
                                    label = { Text(c.displayName, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                    }
                }

                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = FinMateThemeDefaults.colors.expense)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (totalAmount <= 0L) {
                        error = "Vui lòng nhập tổng tiền hóa đơn."
                        return@Button
                    }
                    val title = billTitle.trim().ifBlank { "Chia tiền nhóm" }
                    if (paidByMe) {
                        val participants = friends.mapNotNull { row ->
                            val share = if (evenSplit) evenPerPerson else (CurrencyFormatter.parseDigits(row.customDigits) ?: 0L)
                            if (row.name.isBlank() || share <= 0L) null else SplitBillParticipant(row.name.trim(), share)
                        }
                        if (participants.isEmpty()) {
                            error = "Hãy nhập ít nhất 1 bạn có số tiền > 0."
                            return@Button
                        }
                        onConfirm(title, true, participants, myShare, logMyShare, selectedCategory, selectedWalletId)
                    } else {
                        val payer = friends.firstOrNull()?.name?.trim().orEmpty()
                        if (payer.length < 2) {
                            error = "Vui lòng nhập tên người đã trả tiền."
                            return@Button
                        }
                        val share = (totalAmount / memberCount.coerceAtLeast(2)).coerceAtLeast(1L)
                        onConfirm(title, false, listOf(SplitBillParticipant(payer, share)), 0L, false, selectedCategory, selectedWalletId)
                    }
                },
            ) { Text("Tạo khoản nợ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        },
    )
}
