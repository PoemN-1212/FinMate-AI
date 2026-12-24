package com.example.pjmobile.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionMood
import com.example.pjmobile.domain.model.TransactionSource
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.Wallet
import com.example.pjmobile.domain.model.newUuid
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import com.example.pjmobile.ui.theme.FinMateThemeDefaults
import java.io.File
import java.util.Calendar

data class BudgetImpactWarning(
    val message: String,
    val isOver: Boolean,
)

private val QuickAmounts = listOf(
    20_000L to "20k",
    50_000L to "50k",
    100_000L to "100k",
    200_000L to "200k",
    500_000L to "500k",
    1_000_000L to "1tr",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditTransactionSheet(
    initial: Transaction?,
    wallets: List<Wallet>,
    onDismiss: () -> Unit,
    onSave: (Transaction, Boolean) -> Unit,
    onDelete: ((Transaction) -> Unit)? = null,
    onCheckBudgetImpact: (suspend (category: Category, timestamp: Long, newAmount: Long, editing: Transaction?) -> BudgetImpactWarning?)? = null,
    onLoadReceiptFile: (suspend (String) -> File?)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ext = FinMateThemeDefaults.colors
    val isEditing = initial != null

    var type by remember(initial) { mutableStateOf(initial?.type ?: TransactionType.EXPENSE) }
    var category by remember(initial) {
        mutableStateOf(
            initial?.category ?: if (type == TransactionType.EXPENSE) Category.AN_UONG else Category.THU_NHAP,
        )
    }
    var walletId by remember(initial, wallets) {
        mutableStateOf(initial?.walletId ?: wallets.firstOrNull()?.id)
    }
    var toWalletId by remember(initial, wallets) {
        mutableStateOf(
            initial?.toWalletId ?: wallets.firstOrNull { it.id != walletId }?.id,
        )
    }
    var amountDigits by remember(initial) { mutableStateOf(initial?.amount?.toString() ?: "") }
    var note by remember(initial) { mutableStateOf(initial?.note ?: "") }
    var mood by remember(initial) { mutableStateOf(initial?.mood) }
    var timestamp by remember(initial) { mutableLongStateOf(initial?.timestamp ?: System.currentTimeMillis()) }
    var amountError by remember { mutableStateOf<String?>(null) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var budgetWarning by remember { mutableStateOf<BudgetImpactWarning?>(null) }
    var receiptFile by remember(initial?.receiptUrl) { mutableStateOf<File?>(null) }

    LaunchedEffect(initial?.receiptUrl) {
        val url = initial?.receiptUrl
        receiptFile = if (!url.isNullOrBlank() && onLoadReceiptFile != null) {
            onLoadReceiptFile(url)
        } else {
            null
        }
    }

    val parsedAmount = CurrencyFormatter.parseDigits(amountDigits)

    LaunchedEffect(type, category, timestamp, parsedAmount, initial) {
        budgetWarning = if (type == TransactionType.EXPENSE && parsedAmount != null && onCheckBudgetImpact != null) {
            onCheckBudgetImpact(category, timestamp, parsedAmount, initial)
        } else {
            null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (isEditing) "Chỉnh sửa giao dịch" else "Thêm giao dịch mới",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (isEditing && onDelete != null) {
                    IconButton(onClick = { onDelete(initial) }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Xóa giao dịch",
                            tint = ext.expense,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val typeOptions = if (wallets.size >= 2) {
                listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)
            } else {
                listOf(TransactionType.EXPENSE, TransactionType.INCOME)
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                typeOptions.forEachIndexed { index, option ->
                    val activeBg = when (option) {
                        TransactionType.EXPENSE -> ext.expenseContainer
                        TransactionType.INCOME -> ext.incomeContainer
                        TransactionType.TRANSFER -> ext.aiAccentContainer
                    }
                    val activeFg = when (option) {
                        TransactionType.EXPENSE -> ext.expense
                        TransactionType.INCOME -> ext.income
                        TransactionType.TRANSFER -> ext.aiAccent
                    }
                    SegmentedButton(
                        selected = type == option,
                        onClick = {
                            if (type != option) {
                                type = option
                                val allowed = Category.forType(option)
                                if (category !in allowed) category = allowed.first()
                                if (option == TransactionType.TRANSFER && (toWalletId == null || toWalletId == walletId)) {
                                    toWalletId = wallets.firstOrNull { it.id != walletId }?.id
                                }
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = typeOptions.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = activeBg,
                            activeContentColor = activeFg,
                        ),
                    ) {
                        Text(option.displayName, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val formattedDisplay = CurrencyFormatter.formatGroupedDigits(amountDigits)
            val amountTint = when (type) {
                TransactionType.EXPENSE -> ext.expense
                TransactionType.INCOME -> ext.income
                TransactionType.TRANSFER -> ext.aiAccent
            }
            OutlinedTextField(
                value = TextFieldValue(formattedDisplay, TextRange(formattedDisplay.length)),
                onValueChange = { tfv ->
                    amountDigits = tfv.text.filter { it.isDigit() }.take(12)
                    amountError = null
                },
                label = { Text("Số tiền (VNĐ)") },
                placeholder = { Text("0") },
                suffix = {
                    Text(
                        text = "₫",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                isError = amountError != null,
                supportingText = amountError?.let { msg -> { Text(msg) } },
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineMedium.copy(
                    fontFeatureSettings = "tnum",
                    color = amountTint,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for ((value, label) in QuickAmounts) {
                    AssistChip(
                        onClick = {
                            amountDigits = value.toString()
                            amountError = null
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }

            if (budgetWarning != null) {
                val warn = budgetWarning!!
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = if (warn.isOver) ext.expenseContainer else ext.warningContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = if (warn.isOver) ext.expense else ext.warning,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = warn.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (warn.isOver) ext.expense else ext.warning,
                        )
                    }
                }
            }

            // Wallet selector(s)
            if (wallets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (type == TransactionType.TRANSFER) "Từ ví" else "Ví thực hiện",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (w in wallets) {
                        FilterChip(
                            selected = w.id == walletId,
                            onClick = {
                                walletId = w.id
                                if (type == TransactionType.TRANSFER && toWalletId == w.id) {
                                    toWalletId = wallets.firstOrNull { it.id != w.id }?.id
                                }
                            },
                            label = { Text(w.name) },
                        )
                    }
                }

                if (type == TransactionType.TRANSFER) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Đến ví",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (w in wallets.filter { it.id != walletId }) {
                            FilterChip(
                                selected = w.id == toWalletId,
                                onClick = { toWalletId = w.id },
                                label = { Text(w.name) },
                            )
                        }
                    }
                }
            }

            if (type != TransactionType.TRANSFER) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Danh mục",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                val categories = Category.forType(type)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (rowItems in categories.chunked(4)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (cat in rowItems) {
                                val selected = cat == category
                                val catColor = cat.color
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { category = cat },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) catColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    border = if (selected) BorderStroke(1.5.dp, catColor) else null,
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(catColor.copy(alpha = if (selected) 0.22f else 0.12f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(cat.icon, cat.displayName, tint = catColor, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(modifier = Modifier.height(5.dp))
                                        Text(
                                            text = cat.displayName,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (selected) catColor else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                            repeat(4 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                }
            }

            if (type == TransactionType.EXPENSE) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Cảm xúc khi chi (tùy chọn — cho Radar tâm lý)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TransactionMood.entries.forEach { m ->
                        FilterChip(
                            selected = mood == m,
                            onClick = { mood = if (mood == m) null else m },
                            label = { Text("${m.emoji} ${m.displayName}", style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Ghi chú (tùy chọn)") },
                placeholder = { Text(if (type == TransactionType.TRANSFER) "VD: Nạp ví MoMo..." else "VD: Sáng ăn bún bò, đổ xăng...") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.2f),
                ) {
                    Icon(Icons.Rounded.CalendarToday, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(DateTimeUtils.formatFullDate(timestamp), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { showTimePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Schedule, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(DateTimeUtils.formatTime(timestamp), style = MaterialTheme.typography.labelMedium)
                }
            }

            if (!initial?.receiptUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                val bmp = remember(receiptFile) {
                    receiptFile?.takeIf { it.exists() }?.let { f ->
                        runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
                    }
                }
                val isCloudSynced = initial.receiptUrl.startsWith("receipts/")
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(0.5.dp, ext.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Ảnh hóa đơn đính kèm",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                            Text(
                                text = if (isCloudSynced) "Đã sao lưu" else "Đã lưu",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "Ảnh hóa đơn đính kèm",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                        } else {
                            Text(
                                text = "Ảnh hóa đơn đang lưu trên thiết bị/Supabase Storage (${initial.receiptUrl}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = {
                    val amount = CurrencyFormatter.parseDigits(amountDigits)
                    if (amount == null || amount <= 0L) {
                        amountError = "Vui lòng nhập số tiền lớn hơn 0"
                        return@Button
                    }
                    if (type == TransactionType.TRANSFER && (walletId == null || toWalletId == null || walletId == toWalletId)) {
                        amountError = "Hãy chọn 2 ví khác nhau để chuyển tiền"
                        return@Button
                    }
                    onSave(
                        Transaction(
                            id = initial?.id ?: newUuid(),
                            amount = amount,
                            type = type,
                            category = if (type == TransactionType.TRANSFER) Category.KHAC else category,
                            note = note.trim(),
                            timestamp = timestamp,
                            source = initial?.source ?: TransactionSource.MANUAL,
                            walletId = walletId,
                            toWalletId = if (type == TransactionType.TRANSFER) toWalletId else null,
                            receiptUrl = initial?.receiptUrl,
                            mood = if (type == TransactionType.EXPENSE) mood else null,
                        ),
                        isEditing,
                    )
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(
                    text = if (isEditing) "Lưu thay đổi" else "Lưu giao dịch",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }

    if (showDatePicker) {
        val initialUtc = DateTimeUtils.toUtcDatePickerMillis(timestamp)
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtc)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { selectedUtc ->
                            val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
                            timestamp = DateTimeUtils.combineDateAndTime(
                                utcDateMillis = selectedUtc,
                                hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                                minute = cal.get(Calendar.MINUTE),
                            )
                        }
                        showDatePicker = false
                    },
                ) { Text("Chọn") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Hủy") } },
        ) { DatePicker(state = pickerState) }
    }

    if (showTimePicker) {
        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
        val timeState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Chọn giờ") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = Calendar.getInstance().apply {
                            timeInMillis = timestamp
                            set(Calendar.HOUR_OF_DAY, timeState.hour)
                            set(Calendar.MINUTE, timeState.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        timestamp = updated.timeInMillis
                        showTimePicker = false
                    },
                ) { Text("Chọn") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Hủy") } },
        )
    }
}
