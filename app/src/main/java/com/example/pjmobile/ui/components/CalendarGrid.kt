package com.example.pjmobile.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pjmobile.domain.model.YearMonthKey
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.ui.ledger.CalendarDaySummary
import com.example.pjmobile.ui.theme.FinMateThemeDefaults
import java.util.Calendar

private val WeekHeaders = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")

@Composable
fun MonthlyCalendarGrid(
    yearMonth: YearMonthKey,
    daySummaries: Map<Int, CalendarDaySummary>,
    selectedDayKey: String?,
    masked: Boolean,
    onSelectDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = FinMateThemeDefaults.colors
    val cal = Calendar.getInstance().apply {
        clear()
        set(Calendar.YEAR, yearMonth.year)
        set(Calendar.MONTH, yearMonth.month - 1)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val totalDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDow = cal.get(Calendar.DAY_OF_WEEK)
    val leadingBlanks = if (firstDow == Calendar.SUNDAY) 6 else (firstDow - Calendar.MONDAY)

    val cells = buildList<Int?> {
        repeat(leadingBlanks) { add(null) }
        for (d in 1..totalDays) add(d)
        while (size % 7 != 0) add(null)
    }

    FinMateCard(modifier = modifier, contentPadding = 12.dp) {
        Row(modifier = Modifier.fillMaxWidth()) {
            for (h in WeekHeaders) {
                Text(
                    text = h,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (week in cells.chunked(7)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (day in week) {
                        if (day == null) {
                            Spacer(modifier = Modifier.weight(1f).height(52.dp))
                        } else {
                            val key = "%04d-%02d-%02d".format(yearMonth.year, yearMonth.month, day)
                            val summary = daySummaries[day]
                            val isSelected = selectedDayKey == key
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectDay(key) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                border = if (isSelected) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else null,
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "$day",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (summary != null) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            if (summary.income > 0L) {
                                                Box(Modifier.size(5.dp).clip(CircleShape).background(ext.income))
                                            }
                                            if (summary.expense > 0L) {
                                                Box(Modifier.size(5.dp).clip(CircleShape).background(ext.expense))
                                            }
                                        }
                                        val compact = if (masked) "••" else {
                                            if (summary.expense > 0L) "-${CurrencyFormatter.formatCompact(summary.expense)}"
                                            else "+${CurrencyFormatter.formatCompact(summary.income)}"
                                        }
                                        Text(
                                            text = compact,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.82f),
                                            color = if (summary.expense > 0L) ext.expense else ext.income,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
