package com.example.pjmobile.data.backup

import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionSource
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.newUuid
import com.example.pjmobile.domain.util.DateTimeUtils

object CsvBackupManager {
    private const val HEADER = "id,timestamp,date_time,type,category,amount,source,note"
    private const val UTF8_BOM = "\uFEFF"

    fun exportToCsv(transactions: List<Transaction>): String {
        val sb = StringBuilder()
        sb.append(UTF8_BOM)
        sb.appendLine(HEADER)
        for (tx in transactions) {
            sb.append(escapeCsv(tx.id)).append(',')
            sb.append(tx.timestamp).append(',')
            sb.append(escapeCsv(DateTimeUtils.formatDateTime(tx.timestamp))).append(',')
            sb.append(tx.type.name).append(',')
            sb.append(tx.category.name).append(',')
            sb.append(tx.amount).append(',')
            sb.append(tx.source.name).append(',')
            sb.appendLine(escapeCsv(tx.note))
        }
        return sb.toString()
    }

    fun importFromCsv(rawContent: String): List<Transaction> {
        val content = rawContent.removePrefix(UTF8_BOM)
        val lines = parseCsvRecords(content)
        if (lines.size <= 1) return emptyList()

        val result = mutableListOf<Transaction>()
        for (row in lines.drop(1)) {
            if (row.size < 8) continue
            val timestamp = row[1].trim().toLongOrNull() ?: continue
            val type = TransactionType.fromCode(row[3].trim())
            val category = Category.fromCode(row[4].trim())
            val amount = row[5].trim().toLongOrNull()?.takeIf { it > 0L } ?: continue
            val source = TransactionSource.fromCode(row[6].trim())
            val note = row[7]
            result.add(
                Transaction(
                    id = newUuid(),
                    amount = amount,
                    type = type,
                    category = category,
                    note = note,
                    timestamp = timestamp,
                    source = source,
                ),
            )
        }
        return result
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuotes) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }

    private fun parseCsvRecords(content: String): List<List<String>> {
        val records = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < content.length) {
            val c = content[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < content.length && content[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.clear()
                    }
                    '\r' -> Unit
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.clear()
                        if (currentRow.any { it.isNotEmpty() }) {
                            records.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotEmpty() }) {
                records.add(currentRow.toList())
            }
        }
        return records
    }
}
