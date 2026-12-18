package com.example.pjmobile.domain.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import kotlin.math.abs

object CurrencyFormatter {
    private val symbols = DecimalFormatSymbols().apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }

    private fun formatNumber(value: Long): String {
        val formatter = DecimalFormat("#,##0", symbols)
        return formatter.format(value)
    }

    fun formatVnd(amount: Long, masked: Boolean = false): String {
        if (masked) return "•••••••• ₫"
        return "${formatNumber(amount)} ₫"
    }

    fun formatSignedVnd(amount: Long, isIncome: Boolean, masked: Boolean = false): String {
        if (masked) return "•••••• ₫"
        val sign = if (isIncome) "+" else "-"
        return "$sign${formatNumber(abs(amount))} ₫"
    }

    fun formatBalance(balance: Long, masked: Boolean = false): String {
        if (masked) return "•••••••• ₫"
        val prefix = if (balance < 0L) "-" else ""
        return "$prefix${formatNumber(abs(balance))} ₫"
    }

    fun formatGroupedDigits(rawDigits: String): String {
        val digits = rawDigits.filter { it.isDigit() }.trimStart('0')
        if (digits.isEmpty()) return ""
        val value = digits.take(12).toLongOrNull() ?: return ""
        return formatNumber(value)
    }

    fun parseDigits(input: String): Long? {
        val digits = input.filter { it.isDigit() }.take(12)
        if (digits.isEmpty()) return null
        return digits.toLongOrNull()?.takeIf { it > 0L }
    }

    fun formatCompact(amount: Long): String {
        val absVal = abs(amount)
        val sign = if (amount < 0L) "-" else ""
        return when {
            absVal >= 1_000_000_000L -> "${sign}${trimZero(absVal / 1_000_000_000.0)}tỷ"
            absVal >= 1_000_000L -> "${sign}${trimZero(absVal / 1_000_000.0)}tr"
            absVal >= 1_000L -> "${sign}${trimZero(absVal / 1_000.0)}k"
            else -> "$sign$absVal"
        }
    }

    private fun trimZero(value: Double): String {
        val rounded = "%.1f".format(java.util.Locale.US, value)
        return if (rounded.endsWith(".0")) rounded.dropLast(2) else rounded.replace('.', ',')
    }
}
