package com.example.pjmobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pjmobile.domain.model.BudgetProgress
import com.example.pjmobile.domain.model.SyncStatus
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionSource
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import com.example.pjmobile.ui.theme.FinMateThemeDefaults

@Composable
fun TransactionItemRow(
    transaction: Transaction,
    masked: Boolean,
    showDate: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = FinMateThemeDefaults.colors
    val isIncome = transaction.type == TransactionType.INCOME
    val isTransfer = transaction.type == TransactionType.TRANSFER
    val amountColor = when {
        isIncome -> ext.income
        isTransfer -> ext.aiAccent
        else -> MaterialTheme.colorScheme.onSurface
    }
    val title = transaction.note.ifBlank {
        if (isTransfer) "Chuyển tiền giữa ví" else transaction.category.displayName
    }
    val timeText = if (showDate) {
        DateTimeUtils.formatDateTime(transaction.timestamp)
    } else {
        DateTimeUtils.formatTime(transaction.timestamp)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isTransfer) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(ext.aiAccentContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.SwapHoriz, null, tint = ext.aiAccent, modifier = Modifier.size(20.dp))
            }
        } else {
            CategoryIconBadge(category = transaction.category)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (transaction.syncStatus != SyncStatus.SYNCED) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(ext.warning),
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "${if (isTransfer) "Chuyển ví" else transaction.category.displayName} · $timeText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                SourceBadge(source = transaction.source)
                transaction.mood?.let { m ->
                    Text(
                        text = m.emoji,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        val formattedAmount = if (isTransfer) {
            CurrencyFormatter.formatVnd(transaction.amount, masked)
        } else {
            CurrencyFormatter.formatSignedVnd(transaction.amount, isIncome, masked)
        }
        Text(
            text = formattedAmount,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = amountColor,
            maxLines = 1,
        )
    }
}

@Composable
fun SourceBadge(
    source: TransactionSource,
    modifier: Modifier = Modifier,
) {
    val ext = FinMateThemeDefaults.colors
    val (bg, fg) = when (source) {
        TransactionSource.MANUAL -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        TransactionSource.CHAT -> ext.aiAccentContainer to ext.aiAccent
        TransactionSource.OCR -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        TransactionSource.RECURRING -> ext.warningContainer to ext.warning
        TransactionSource.GOAL -> ext.incomeContainer to ext.income
        TransactionSource.DEBT -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
        TransactionSource.AUTO_BANK -> ext.aiAccentContainer to ext.aiAccent
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = source.displayName,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun BudgetProgressCard(
    progress: BudgetProgress,
    daysRemaining: Int,
    masked: Boolean,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val ext = FinMateThemeDefaults.colors
    val (statusColor, statusBg) = when {
        progress.isOverBudget -> ext.expense to ext.expenseContainer
        progress.isWarning -> ext.warning to ext.warningContainer
        else -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
    }

    FinMateCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = 14.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryIconBadge(
                category = progress.budget.category,
                size = 36.dp,
                iconSize = 18.dp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = progress.budget.category.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${CurrencyFormatter.formatVnd(progress.spentAmount, masked)} / ${CurrencyFormatter.formatVnd(progress.budget.limitAmount, masked)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = statusBg,
            ) {
                Text(
                    text = "${progress.percentInt}%",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { progress.ratio.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50)),
            color = statusColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
        )
        Spacer(modifier = Modifier.height(8.dp))
        val hintText = when {
            progress.isOverBudget ->
                "Vượt hạn mức ${CurrencyFormatter.formatVnd(-progress.remainingAmount, masked)}"
            daysRemaining > 0 && progress.remainingAmount > 0L -> {
                val perDay = progress.remainingAmount / daysRemaining
                "Còn ${CurrencyFormatter.formatVnd(progress.remainingAmount, masked)} · ~${CurrencyFormatter.formatVnd(perDay, masked)}/ngày"
            }
            else ->
                "Còn ${CurrencyFormatter.formatVnd(progress.remainingAmount.coerceAtLeast(0L), masked)}"
        }
        Text(
            text = hintText,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = if (progress.isOverBudget) ext.expense else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
