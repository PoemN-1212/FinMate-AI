package com.example.pjmobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pjmobile.domain.model.Budget
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.YearMonthKey
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.ui.theme.FinMateThemeDefaults

@Composable
fun AddEditBudgetDialog(
    yearMonth: YearMonthKey,
    initial: Budget?,
    usedCategories: Set<Category>,
    onDismiss: () -> Unit,
    onSave: (Category, Long) -> Unit,
    onDelete: ((Budget) -> Unit)? = null,
) {
    val isEditing = initial != null
    val available = remember(initial, usedCategories) {
        if (isEditing) {
            listOf(initial.category)
        } else {
            Category.expenseCategories.filterNot { it in usedCategories }
                .ifEmpty { Category.expenseCategories }
        }
    }
    var selectedCategory by remember(initial, available) {
        mutableStateOf(initial?.category ?: available.first())
    }
    var amountDigits by remember(initial) {
        mutableStateOf(initial?.limitAmount?.toString() ?: "")
    }
    var isError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) {
                    "Sửa hạn mức · ${initial.category.displayName}"
                } else {
                    "Thêm hạn mức (${yearMonth.shortLabel()}/${yearMonth.year})"
                },
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (!isEditing) {
                    Text(
                        text = "Chọn danh mục chi tiêu",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val rows = Category.expenseCategories.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (row in rows) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                for (cat in row) {
                                    val selected = cat == selectedCategory
                                    val color = cat.color
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { selectedCategory = cat },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) color.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        border = if (selected) BorderStroke(1.2.dp, color) else null,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = cat.icon,
                                                contentDescription = null,
                                                tint = color,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = cat.displayName,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                ),
                                                color = if (selected) color else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                repeat(2 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                val formatted = CurrencyFormatter.formatGroupedDigits(amountDigits)
                OutlinedTextField(
                    value = TextFieldValue(formatted, TextRange(formatted.length)),
                    onValueChange = {
                        amountDigits = it.text.filter { ch -> ch.isDigit() }.take(12)
                        isError = false
                    },
                    label = { Text("Hạn mức tháng (VNĐ)") },
                    placeholder = { Text("2.000.000") },
                    suffix = { Text("₫") },
                    isError = isError,
                    supportingText = if (isError) {
                        { Text("Nhập hạn mức lớn hơn 0") }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = CurrencyFormatter.parseDigits(amountDigits)
                    if (value == null || value <= 0L) {
                        isError = true
                        return@TextButton
                    }
                    onSave(selectedCategory, value)
                },
            ) { Text("Lưu", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (isEditing && onDelete != null) {
                    TextButton(onClick = { onDelete(initial) }) {
                        Text("Xóa", color = FinMateThemeDefaults.colors.expense)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Hủy") }
            }
        },
    )
}
