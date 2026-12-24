package com.example.pjmobile.ui.scan

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.Wallet
import com.example.pjmobile.domain.usecase.ReceiptScanResult
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import com.example.pjmobile.ui.theme.FinMateThemeDefaults
import java.util.Locale

private data class EditableReceiptLine(
    val name: String,
    val quantity: Int,
    val amount: Long,
    val category: Category,
    val originalSuggestedCategory: Category,
    val selected: Boolean = true,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptConfirmSheet(
    result: ReceiptScanResult,
    wallets: List<Wallet>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirmSave: (amount: Long, category: Category, walletId: String?, note: String, timestampMs: Long) -> Unit,
    onConfirmSaveSplit: (items: List<SplitReceiptItemDraft>, merchantNote: String, walletId: String?, timestampMs: Long) -> Unit,
) {
    val ext = FinMateThemeDefaults.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var amountText by remember(result) {
        mutableStateOf(result.parsedReceipt.totalAmount?.toString() ?: "")
    }
    var noteText by remember(result) { mutableStateOf(result.suggestedNote) }
    var selectedCategory by remember(result) { mutableStateOf(result.suggestedCategory) }
    var selectedWalletId by remember(result, wallets) {
        mutableStateOf(wallets.firstOrNull { it.isDefault }?.id ?: wallets.firstOrNull()?.id)
    }
    var useReceiptDate by remember(result) { mutableStateOf(result.parsedReceipt.receiptTimestampMs != null) }
    var showRawText by remember(result) { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val lineItems = remember(result) {
        mutableStateListOf<EditableReceiptLine>().apply {
            result.categorizedItems.forEach { ci ->
                add(
                    EditableReceiptLine(
                        name = ci.item.name,
                        quantity = ci.item.quantity,
                        amount = ci.item.lineTotal,
                        category = ci.suggestedCategory,
                        originalSuggestedCategory = ci.suggestedCategory,
                        selected = true,
                    ),
                )
            }
        }
    }
    var splitMode by remember(result) { mutableStateOf(false) }
    val selectedLines = lineItems.filter { it.selected }
    val selectedLineSum = selectedLines.sumOf { it.amount }

    val previewBitmap = remember(result.tempImageFile) {
        result.tempImageFile?.takeIf { it.exists() }?.let { file ->
            runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Xác nhận hóa đơn",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ext.aiAccentContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = ext.aiAccent,
                            modifier = Modifier.size(13.dp),
                        )
                        val badge = if (result.isSampleDemo) {
                            "Mẫu · ${result.nlpEngine.shortLabel} ${String.format(Locale.US, "%.1f", result.nlpLatencyMs)} ms"
                        } else {
                            "OCR ${result.ocrLatencyMs} ms · ${result.nlpEngine.shortLabel} ${String.format(Locale.US, "%.1f", result.nlpLatencyMs)} ms"
                        }
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.aiAccent,
                        )
                    }
                }
            }

            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap,
                    contentDescription = "Ảnh hóa đơn vừa quét",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(16.dp)),
                )
            }

            // Parser match note
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(0.5.dp, ext.cardBorder),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(
                        text = result.parsedReceipt.confidenceNote,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    result.parsedReceipt.matchedTotalLine?.let { line ->
                        Text(
                            text = "Dòng nhận diện: \"$line\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Line-Item OCR Breakdown + Mode Toggle (Merged vs Split by Item)
            if (lineItems.isNotEmpty()) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !splitMode,
                        onClick = { splitMode = false },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) {
                        Text("Lưu gộp (1 GD)", style = MaterialTheme.typography.labelMedium)
                    }
                    SegmentedButton(
                        selected = splitMode,
                        onClick = { splitMode = true },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) {
                        Text("Tách món (${selectedLines.size} GD)", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(0.5.dp, ext.cardBorder),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Splitscreen, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Tách từng món (${lineItems.size} món)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                            Text(
                                text = "Tổng món: ${CurrencyFormatter.formatVnd(selectedLineSum)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (splitMode) {
                            Text(
                                text = "Chạm vào nhãn danh mục của từng món để đổi (AI sẽ tự học thói quen của bạn).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        lineItems.forEachIndexed { idx, line ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (splitMode) {
                                    Checkbox(
                                        checked = line.selected,
                                        onCheckedChange = { checked ->
                                            lineItems[idx] = line.copy(selected = checked)
                                        },
                                        modifier = Modifier.size(32.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    val title = if (line.quantity > 1) "${line.quantity}x ${line.name}" else line.name
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = if (line.selected || !splitMode) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = ext.aiAccentContainer.copy(alpha = 0.7f),
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .clip(RoundedCornerShape(50))
                                            .clickable {
                                                val cats = Category.expenseCategories
                                                val nextCat = cats[(cats.indexOf(line.category) + 1) % cats.size]
                                                lineItems[idx] = line.copy(category = nextCat)
                                            },
                                    ) {
                                        Text(
                                            text = "${line.category.displayName} ↻",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = ext.aiAccent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = CurrencyFormatter.formatVnd(line.amount),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (idx < lineItems.lastIndex) {
                                HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }

            if (!splitMode) {
                // Amount
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        amountText = raw.filter { it.isDigit() }.take(10)
                        validationError = null
                    },
                    label = { Text("Tổng tiền (VNĐ)") },
                    supportingText = {
                        val parsed = amountText.toLongOrNull()
                        val text = when {
                            validationError != null -> validationError!!
                            parsed != null && parsed > 0L -> CurrencyFormatter.formatVnd(parsed)
                            else -> "Nhập số tiền nếu hóa đơn bị mờ"
                        }
                        Text(text)
                    },
                    isError = validationError != null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Note / Merchant
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text(if (splitMode) "Tên cửa hàng (gắn vào ghi chú từng món)" else "Cửa hàng / Ghi chú") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            if (!splitMode) {
                // AI-suggested Category selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Danh mục (AI gợi ý: ${result.suggestedCategory.displayName})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (cat in Category.expenseCategories) {
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.displayName, style = MaterialTheme.typography.labelMedium) },
                            )
                        }
                    }
                }
            }

            // Wallet selector
            if (wallets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Ví thanh toán",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (wallet in wallets) {
                            FilterChip(
                                selected = selectedWalletId == wallet.id,
                                onClick = { selectedWalletId = wallet.id },
                                label = { Text(wallet.name, style = MaterialTheme.typography.labelMedium) },
                            )
                        }
                    }
                }
            }

            // Receipt Date choice
            val receiptTs = result.parsedReceipt.receiptTimestampMs
            if (receiptTs != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = useReceiptDate,
                        onClick = { useReceiptDate = true },
                        label = { Text("Ngày hóa đơn (${result.parsedReceipt.dateLabel})") },
                    )
                    FilterChip(
                        selected = !useReceiptDate,
                        onClick = { useReceiptDate = false },
                        label = { Text("Hôm nay") },
                    )
                }
            } else {
                Text(
                    text = "Ngày lưu: Hôm nay (${DateTimeUtils.formatFullDate(System.currentTimeMillis())})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Expandable raw OCR text (great for verifying & thesis defense!)
            HorizontalDivider(color = ext.cardBorder)
            TextButton(
                onClick = { showRawText = !showRawText },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (showRawText) "Ẩn văn bản OCR thô" else "Xem văn bản OCR thô (ML Kit)")
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (showRawText) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (showRawText) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(12.dp),
                ) {
                    Text(
                        text = result.parsedReceipt.rawText.ifBlank { "(Trống)" },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text("Hủy", maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = {
                        val ts = if (useReceiptDate && receiptTs != null) receiptTs else System.currentTimeMillis()
                        if (splitMode && lineItems.isNotEmpty()) {
                            val drafts = selectedLines.map {
                                SplitReceiptItemDraft(
                                    name = it.name,
                                    quantity = it.quantity,
                                    amount = it.amount,
                                    category = it.category,
                                    originalSuggestedCategory = it.originalSuggestedCategory,
                                )
                            }
                            if (drafts.isEmpty()) {
                                validationError = "Hãy chọn ít nhất 1 món hàng để lưu."
                                return@Button
                            }
                            onConfirmSaveSplit(drafts, noteText, selectedWalletId, ts)
                        } else {
                            val amt = amountText.toLongOrNull()
                            if (amt == null || amt <= 0L) {
                                validationError = "Vui lòng nhập số tiền hợp lệ lớn hơn 0đ."
                                return@Button
                            }
                            onConfirmSave(amt, selectedCategory, selectedWalletId, noteText, ts)
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1.5f).height(48.dp),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (splitMode && selectedLines.isNotEmpty()) "Tách lưu ${selectedLines.size} món" else "Lưu giao dịch",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
