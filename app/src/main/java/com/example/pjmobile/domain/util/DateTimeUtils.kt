package com.example.pjmobile.domain.util

import com.example.pjmobile.domain.model.TimeBounds
import com.example.pjmobile.domain.model.TimeRange
import com.example.pjmobile.domain.model.YearMonthKey
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DateTimeUtils {
    private val viLocale = Locale.forLanguageTag("vi-VN")

    fun currentYearMonth(
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): YearMonthKey {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
        return YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun yearMonthOf(
        timestampMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): YearMonthKey = currentYearMonth(timestampMs, timeZone)

    fun monthBounds(
        yearMonth: YearMonthKey,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): TimeBounds {
        val start = Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, yearMonth.year)
            set(Calendar.MONTH, yearMonth.month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        return TimeBounds(start.timeInMillis, end.timeInMillis)
    }

    fun boundsFor(
        range: TimeRange,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): TimeBounds {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return when (range) {
            TimeRange.TODAY -> {
                val start = cal.timeInMillis
                cal.add(Calendar.DAY_OF_MONTH, 1)
                TimeBounds(start, cal.timeInMillis)
            }
            TimeRange.YESTERDAY -> {
                val end = cal.timeInMillis
                cal.add(Calendar.DAY_OF_MONTH, -1)
                TimeBounds(cal.timeInMillis, end)
            }
            TimeRange.THIS_WEEK -> {
                val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
                val offsetToMonday = if (dayOfWeek == Calendar.SUNDAY) -6 else Calendar.MONDAY - dayOfWeek
                cal.add(Calendar.DAY_OF_MONTH, offsetToMonday)
                val start = cal.timeInMillis
                cal.add(Calendar.DAY_OF_MONTH, 7)
                TimeBounds(start, cal.timeInMillis)
            }
            TimeRange.THIS_MONTH -> monthBounds(currentYearMonth(nowMs, timeZone), timeZone)
        }
    }

    fun recentMonths(endingAt: YearMonthKey, count: Int = 6): List<YearMonthKey> =
        (count - 1 downTo 0).map { offset -> endingAt.plusMonths(-offset) }

    fun daysRemainingInclusive(
        yearMonth: YearMonthKey,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Int {
        val nowYm = currentYearMonth(nowMs, timeZone)
        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, yearMonth.year)
            set(Calendar.MONTH, yearMonth.month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val totalDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val compare = (yearMonth.year * 12 + yearMonth.month) - (nowYm.year * 12 + nowYm.month)
        return when {
            compare < 0 -> 0
            compare > 0 -> totalDays
            else -> {
                val today = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
                    .get(Calendar.DAY_OF_MONTH)
                (totalDays - today + 1).coerceAtLeast(1)
            }
        }
    }

    fun dayKey(
        timestampMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(timestampMs))
    }

    fun dayHeaderLabel(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val targetKey = dayKey(timestampMs, timeZone)
        val todayKey = dayKey(nowMs, timeZone)
        val yesterdayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_MONTH, -1)
        }
        val yesterdayKey = dayKey(yesterdayCal.timeInMillis, timeZone)
        return when (targetKey) {
            todayKey -> "Hôm nay · ${formatShortDate(timestampMs, timeZone)}"
            yesterdayKey -> "Hôm qua · ${formatShortDate(timestampMs, timeZone)}"
            else -> {
                val cal = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMs }
                val weekday = when (cal.get(Calendar.DAY_OF_WEEK)) {
                    Calendar.MONDAY -> "Thứ 2"
                    Calendar.TUESDAY -> "Thứ 3"
                    Calendar.WEDNESDAY -> "Thứ 4"
                    Calendar.THURSDAY -> "Thứ 5"
                    Calendar.FRIDAY -> "Thứ 6"
                    Calendar.SATURDAY -> "Thứ 7"
                    else -> "Chủ nhật"
                }
                "$weekday · ${formatFullDate(timestampMs, timeZone)}"
            }
        }
    }

    fun formatTime(timestampMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("HH:mm", viLocale).apply { this.timeZone = timeZone }
        return fmt.format(Date(timestampMs))
    }

    fun formatShortDate(timestampMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("dd/MM", viLocale).apply { this.timeZone = timeZone }
        return fmt.format(Date(timestampMs))
    }

    fun formatFullDate(timestampMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("dd/MM/yyyy", viLocale).apply { this.timeZone = timeZone }
        return fmt.format(Date(timestampMs))
    }

    fun formatDateTime(timestampMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String =
        "${formatTime(timestampMs, timeZone)} · ${formatFullDate(timestampMs, timeZone)}"

    fun combineDateAndTime(
        utcDateMillis: Long,
        hourOfDay: Int,
        minute: Int,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcDateMillis
        }
        return Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, hourOfDay)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun toUtcDatePickerMillis(
        localTimestampMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long {
        val localCal = Calendar.getInstance(timeZone).apply { timeInMillis = localTimestampMs }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(Calendar.YEAR, localCal.get(Calendar.YEAR))
            set(Calendar.MONTH, localCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, localCal.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }
}
