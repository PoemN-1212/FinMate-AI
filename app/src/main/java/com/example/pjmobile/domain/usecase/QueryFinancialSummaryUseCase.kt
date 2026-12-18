package com.example.pjmobile.domain.usecase

import com.example.pjmobile.ai.nlp.ParsedTimeWindow
import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils

data class CategoryBreakdownStat(
    val category: Category,
    val totalAmount: Long,
    val txCount: Int,
)

data class FinancialSummaryResult(
    val timeLabel: String,
    val requestedCategory: Category?,
    val totalExpense: Long,
    val totalIncome: Long,
    val expenseCount: Int,
    val incomeCount: Int,
    val topExpenseCategories: List<CategoryBreakdownStat>,
    val categoryBudgetLimit: Long?,
    val categoryBudgetSpent: Long?,
) {
    fun formatVietnameseReply(): String {
        val sb = StringBuilder()
        if (requestedCategory != null) {
            if (requestedCategory == Category.THU_NHAP) {
                sb.append("Thống kê Thu nhập ($timeLabel):\n")
                sb.append("• Tổng thu: ${CurrencyFormatter.formatVnd(totalIncome)} ($incomeCount giao dịch)")
            } else {
                sb.append("Thống kê ${requestedCategory.displayName} ($timeLabel):\n")
                sb.append("• Tổng chi: ${CurrencyFormatter.formatVnd(totalExpense)} ($expenseCount giao dịch)")
                if (categoryBudgetLimit != null && categoryBudgetLimit > 0L) {
                    val spent = categoryBudgetSpent ?: totalExpense
                    val pct = ((spent.toDouble() / categoryBudgetLimit.toDouble()) * 100.0).toInt()
                    val diff = categoryBudgetLimit - spent
                    sb.append("\n• Hạn mức ngân sách: ${CurrencyFormatter.formatVnd(categoryBudgetLimit)} (đã dùng $pct%)")
                    if (diff >= 0L) {
                        sb.append("\n• Còn lại: ${CurrencyFormatter.formatVnd(diff)}")
                    } else {
                        sb.append("\n• Đã vượt ngân sách: ${CurrencyFormatter.formatVnd(-diff)}")
                    }
                }
            }
            if (expenseCount == 0 && requestedCategory != Category.THU_NHAP) {
                sb.append("\nChưa ghi nhận khoản chi nào trong mục này.")
            }
            return sb.toString()
        }

        // General summary across all categories
        sb.append("Tổng kết tài chính ($timeLabel):\n")
        sb.append("• Tổng chi tiêu: ${CurrencyFormatter.formatVnd(totalExpense)} ($expenseCount giao dịch)\n")
        sb.append("• Tổng thu nhập: ${CurrencyFormatter.formatVnd(totalIncome)} ($incomeCount giao dịch)\n")
        val net = totalIncome - totalExpense
        val netSign = if (net >= 0L) "+" else "-"
        sb.append("• Chênh lệch ròng: $netSign${CurrencyFormatter.formatVnd(kotlin.math.abs(net))}")

        if (topExpenseCategories.isNotEmpty()) {
            sb.append("\n\nTop danh mục chi nhiều nhất:")
            topExpenseCategories.take(3).forEachIndexed { idx, row ->
                val share = if (totalExpense > 0L) ((row.totalAmount * 100L) / totalExpense).toInt() else 0
                sb.append(
                    "\n${idx + 1}. ${row.category.displayName}: ${CurrencyFormatter.formatVnd(row.totalAmount)} " +
                        "($share% · ${row.txCount} GD)",
                )
            }
        }
        return sb.toString()
    }
}

/**
 * Executes exact SQL (`SUM` / `COUNT` / `GROUP BY`) queries on Room SQLite so Fast-Path
 * financial answers have 0% numerical hallucination and match the Dashboard 100%.
 */
class QueryFinancialSummaryUseCase(
    private val financeRepository: FinanceRepository,
) {
    suspend operator fun invoke(
        userId: String,
        timeWindow: ParsedTimeWindow,
        category: Category?,
    ): FinancialSummaryResult {
        val bounds = timeWindow.bounds
        val filterCat = if (category == Category.THU_NHAP) null else category

        val totalExpense = if (category == Category.THU_NHAP) {
            0L
        } else {
            financeRepository.sumByCategoryAndBounds(userId, TransactionType.EXPENSE, filterCat, bounds)
        }
        val expenseCount = if (category == Category.THU_NHAP) {
            0
        } else {
            financeRepository.countByCategoryAndBounds(userId, TransactionType.EXPENSE, filterCat, bounds)
        }

        val totalIncome = if (category == null || category == Category.THU_NHAP) {
            financeRepository.sumByCategoryAndBounds(userId, TransactionType.INCOME, null, bounds)
        } else {
            0L
        }
        val incomeCount = if (category == null || category == Category.THU_NHAP) {
            financeRepository.countByCategoryAndBounds(userId, TransactionType.INCOME, null, bounds)
        } else {
            0
        }

        val topCategories = if (category == null) {
            financeRepository.groupCategoryTotalsInBounds(userId, TransactionType.EXPENSE, bounds)
                .map { (cat, total, count) -> CategoryBreakdownStat(cat, total, count) }
        } else {
            emptyList()
        }

        var budgetLimit: Long? = null
        var budgetSpent: Long? = null
        if (category != null && category != Category.THU_NHAP) {
            val targetYm = timeWindow.explicitYearMonth ?: DateTimeUtils.currentYearMonth()
            val budget = financeRepository.getBudgetByCategoryAndMonth(userId, category, targetYm)
            if (budget != null) {
                budgetLimit = budget.limitAmount
                val monthBounds = DateTimeUtils.monthBounds(targetYm)
                budgetSpent = financeRepository.sumByCategoryAndBounds(
                    userId = userId,
                    type = TransactionType.EXPENSE,
                    category = category,
                    bounds = monthBounds,
                )
            }
        }

        return FinancialSummaryResult(
            timeLabel = timeWindow.label,
            requestedCategory = category,
            totalExpense = totalExpense,
            totalIncome = totalIncome,
            expenseCount = expenseCount,
            incomeCount = incomeCount,
            topExpenseCategories = topCategories,
            categoryBudgetLimit = budgetLimit,
            categoryBudgetSpent = budgetSpent,
        )
    }
}
