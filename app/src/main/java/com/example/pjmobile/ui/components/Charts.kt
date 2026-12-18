package com.example.pjmobile.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pjmobile.domain.model.CategorySummary
import com.example.pjmobile.domain.model.MonthlyTotal
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.ui.theme.FinMateThemeDefaults
import kotlin.math.roundToInt

@Composable
fun CategoryDonutChart(
    items: List<CategorySummary>,
    totalExpense: Long,
    masked: Boolean,
    modifier: Modifier = Modifier,
) {
    val sweepProgress = remember(items) { Animatable(0f) }
    LaunchedEffect(items) {
        sweepProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        )
    }

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val topItems = items.take(5)
    val othersTotal = items.drop(5).sumOf { it.totalAmount }
    val displaySlices = buildList {
        for (item in topItems) {
            add(Triple(item.category.displayName, item.category.color, item))
        }
        if (othersTotal > 0L) {
            val pct = if (totalExpense > 0L) othersTotal.toFloat() / totalExpense.toFloat() else 0f
            add(
                Triple(
                    "Khác (${items.size - 5})",
                    Color(0xFF94A3B8),
                    CategorySummary(items[5].category, othersTotal, pct),
                ),
            )
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(164.dp)) {
                val strokeWidth = 24.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth),
                )

                var startAngle = -90f
                val gapDegrees = if (displaySlices.size > 1) 2.5f else 0f
                for ((_, sliceColor, summary) in displaySlices) {
                    val rawSweep = summary.percentage * 360f * sweepProgress.value
                    val sweep = (rawSweep - gapDegrees).coerceAtLeast(0f)
                    if (sweep > 0f) {
                        drawArc(
                            color = sliceColor,
                            startAngle = startAngle + gapDegrees / 2f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
                        )
                    }
                    startAngle += rawSweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Tổng chi",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (masked) "••••••" else CurrencyFormatter.formatCompact(totalExpense),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, color, summary) in displaySlices) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(summary.percentage * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                    Text(
                        text = CurrencyFormatter.formatVnd(summary.totalAmount, masked),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
fun IncomeExpenseBarChart(
    monthlyTotals: List<MonthlyTotal>,
    masked: Boolean,
    modifier: Modifier = Modifier,
) {
    val ext = FinMateThemeDefaults.colors
    val gridColor = ext.cardBorder
    val maxVal = monthlyTotals.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1L) ?: 1L
    val grow = remember(monthlyTotals) { Animatable(0f) }
    LaunchedEffect(monthlyTotals) {
        grow.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot(color = ext.income, label = "Thu nhập")
            LegendDot(color = ext.expense, label = "Chi tiêu")
            Spacer(modifier = Modifier.weight(1f))
            if (!masked) {
                Text(
                    text = "Đỉnh: ${CurrencyFormatter.formatCompact(maxVal)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp),
        ) {
            val gridLines = 3
            for (i in 0..gridLines) {
                val y = size.height * (i.toFloat() / gridLines.toFloat())
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            if (monthlyTotals.isEmpty()) return@Canvas
            val groupWidth = size.width / monthlyTotals.size
            val barWidth = (groupWidth * 0.28f).coerceAtMost(16.dp.toPx())
            val gap = 4.dp.toPx()
            val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())

            monthlyTotals.forEachIndexed { index, item ->
                val centerX = groupWidth * index + groupWidth / 2f
                val incomeH = (item.income.toFloat() / maxVal.toFloat()) * size.height * grow.value
                val expenseH = (item.expense.toFloat() / maxVal.toFloat()) * size.height * grow.value

                if (incomeH > 1f) {
                    drawRoundRect(
                        color = ext.income,
                        topLeft = Offset(centerX - gap / 2f - barWidth, size.height - incomeH),
                        size = Size(barWidth, incomeH),
                        cornerRadius = radius,
                    )
                }
                if (expenseH > 1f) {
                    drawRoundRect(
                        color = ext.expense,
                        topLeft = Offset(centerX + gap / 2f, size.height - expenseH),
                        size = Size(barWidth, expenseH),
                        cornerRadius = radius,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            monthlyTotals.forEachIndexed { index, item ->
                val isLast = index == monthlyTotals.lastIndex
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = item.yearMonth.shortLabel(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
