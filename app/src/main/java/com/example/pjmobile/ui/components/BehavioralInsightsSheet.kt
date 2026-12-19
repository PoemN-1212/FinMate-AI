package com.example.pjmobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pjmobile.domain.analytics.MoneyLeaksReport
import com.example.pjmobile.domain.analytics.MoodSpendingReport
import com.example.pjmobile.domain.analytics.NoSpendChallengeReport
import com.example.pjmobile.domain.analytics.NoSpendDayLevel
import com.example.pjmobile.domain.analytics.SpendingHeatmapReport
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.ui.theme.FinMateThemeDefaults

/**
 * Rich Behavioral Money Radar Sheet:
 *  1) 7-day x 4-slot Spending Time Heatmap
 *  2) Latte Factor / Money Leaks Radar (with 12-month annualized impact)
 *  3) Mood / Emotional Spending Breakdown
 *  4) 28-day GitHub-style No-Spend Day Challenge Grid
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BehavioralInsightsSheet(
    heatmap: SpendingHeatmapReport,
    moneyLeaks: MoneyLeaksReport,
    moodReport: MoodSpendingReport,
    noSpendReport: NoSpendChallengeReport,
    masked: Boolean,
    onGoToGoals: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ext = FinMateThemeDefaults.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Psychology, null, tint = ext.aiAccent, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Radar Hành vi & Thử thách 0đ",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "100% On-Device Behavioral Analytics",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 1. SPENDING HEATMAP (7 x 4)
            FinMateCard(contentPadding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Bản đồ nhiệt Khung giờ chi tiêu", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.height(6.dp))
                Text(heatmap.insightText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))

                // Column headers
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Spacer(Modifier.width(28.dp))
                    heatmap.slotLabels.forEach { slot ->
                        Text(
                            text = slot,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))

                heatmap.dayLabels.forEachIndexed { r, dayLabel ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = dayLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(28.dp),
                        )
                        for (c in 0..3) {
                            val amt = heatmap.matrix[r][c]
                            val intensity = if (heatmap.maxCellAmount > 0L) {
                                (amt.toFloat() / heatmap.maxCellAmount.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            val cellBg = when {
                                amt == 0L -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                intensity >= 0.72f -> ext.expense.copy(alpha = 0.85f)
                                intensity >= 0.38f -> ext.warning.copy(alpha = 0.75f)
                                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f + 0.35f * intensity)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(cellBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (amt > 0L && !masked) {
                                    Text(
                                        text = CurrencyFormatter.formatCompact(amt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (intensity >= 0.38f) Color.White else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. LATTE FACTOR / MONEY LEAKS RADAR
            FinMateCard(contentPadding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocalCafe, null, tint = ext.warning, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Radar Rò rỉ tiền ngầm (Latte Factor)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.height(6.dp))
                Text(moneyLeaks.headlineInsight, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (moneyLeaks.items.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    moneyLeaks.items.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(item.emoji, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.title} (${item.txCount} lần)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = "Ước tính 1 năm: ${CurrencyFormatter.formatVnd(item.annualProjection, masked)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.warning,
                                )
                            }
                            Text(
                                text = CurrencyFormatter.formatVnd(item.monthlyTotal, masked),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = ext.expense,
                            )
                        }
                        if (idx < moneyLeaks.items.lastIndex) {
                            HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.5f))
                        }
                    }
                }
            }

            // 3. MOOD / EMOTIONAL SPENDING
            FinMateCard(contentPadding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Mood, null, tint = ext.aiAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Chi tiêu theo Cảm xúc (${moodReport.taggedCount}/${moodReport.totalExpenseCount} GD)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Spacer(Modifier.height(6.dp))
                Text(moodReport.insightText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (moodReport.rows.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    moodReport.rows.forEach { row ->
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${row.mood.emoji} ${row.mood.displayName} (${row.txCount} lần · TB ${CurrencyFormatter.formatCompact(row.avgPerTx)})",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                Text(
                                    text = "${row.sharePercent}%",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { (row.sharePercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                                strokeCap = StrokeCap.Round,
                                drawStopIndicator = {},
                            )
                        }
                    }
                }
            }

            // 4. NO-SPEND DAY CHALLENGE (28-day GitHub-style calendar)
            FinMateCard(contentPadding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.EmojiEvents, null, tint = ext.income, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Thử thách Ngày 0 Đồng (28 ngày)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    }
                    Surface(shape = RoundedCornerShape(50), color = ext.incomeContainer) {
                        Text(
                            text = "${noSpendReport.noSpendDaysCount}/28 ngày",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = ext.income,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(noSpendReport.motivationText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))

                // 4 rows x 7 cols GitHub contribution grid
                noSpendReport.cells.chunked(7).forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        week.forEach { cell ->
                            val bg = when (cell.level) {
                                NoSpendDayLevel.NO_SPEND -> ext.income
                                NoSpendDayLevel.LIGHT_SPEND -> ext.income.copy(alpha = 0.35f)
                                NoSpendDayLevel.HEAVY_SPEND -> ext.warning.copy(alpha = 0.72f)
                                NoSpendDayLevel.FUTURE -> MaterialTheme.colorScheme.surfaceVariant
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.25f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(bg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = cell.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (cell.level == NoSpendDayLevel.NO_SPEND || cell.level == NoSpendDayLevel.HEAVY_SPEND) {
                                        Color.White
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendDot(ext.income, "0đ (Hoàn hảo)")
                    LegendDot(ext.income.copy(alpha = 0.35f), "≤ 100k")
                    LegendDot(ext.warning.copy(alpha = 0.72f), "> 100k")
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        onDismiss()
                        onGoToGoals()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Mở AI Goal Coach & Nạp vào Mục tiêu")
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
