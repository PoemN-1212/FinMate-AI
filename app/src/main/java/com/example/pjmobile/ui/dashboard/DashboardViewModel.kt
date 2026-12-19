package com.example.pjmobile.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.di.AppContainer
import com.example.pjmobile.domain.analytics.AnomalyAlert
import com.example.pjmobile.domain.analytics.BehavioralCoachEngine
import com.example.pjmobile.domain.analytics.FinancialAnalyticsEngine
import com.example.pjmobile.domain.analytics.FinancialHealthReport
import com.example.pjmobile.domain.analytics.MoneyLeaksReport
import com.example.pjmobile.domain.analytics.MoodSpendingReport
import com.example.pjmobile.domain.analytics.NoSpendChallengeReport
import com.example.pjmobile.domain.analytics.SpendingHeatmapReport
import com.example.pjmobile.domain.analytics.StreakReport
import com.example.pjmobile.domain.model.BudgetProgress
import com.example.pjmobile.domain.model.CategorySummary
import com.example.pjmobile.domain.model.MonthlyTotal
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.WalletWithBalance
import com.example.pjmobile.domain.model.YearMonthKey
import com.example.pjmobile.domain.util.DateTimeUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlin.math.roundToInt

data class DashboardUiState(
    val selectedMonth: YearMonthKey = DateTimeUtils.currentYearMonth(),
    val cumulativeBalance: Long = 0L,
    val monthIncome: Long = 0L,
    val monthExpense: Long = 0L,
    val previousMonthExpense: Long = 0L,
    val wallets: List<WalletWithBalance> = emptyList(),
    val categoryBreakdown: List<CategorySummary> = emptyList(),
    val monthlyTotals: List<MonthlyTotal> = emptyList(),
    val budgetAlerts: List<BudgetProgress> = emptyList(),
    val totalBudgetsCount: Int = 0,
    val daysRemaining: Int = 0,
    val recentTransactions: List<Transaction> = emptyList(),
    val healthReport: FinancialHealthReport = FinancialHealthReport(0, "—", "", 0, 0, 0, null),
    val streakReport: StreakReport = StreakReport(0, 0, false, emptyList()),
    val anomalyAlerts: List<AnomalyAlert> = emptyList(),
    val heatmapReport: SpendingHeatmapReport = BehavioralCoachEngine.buildTimeHeatmap(emptyList()),
    val moneyLeaksReport: MoneyLeaksReport = BehavioralCoachEngine.detectMoneyLeaks(emptyList()),
    val moodReport: MoodSpendingReport = BehavioralCoachEngine.analyzeMoodSpending(emptyList()),
    val noSpendReport: NoSpendChallengeReport = BehavioralCoachEngine.buildNoSpendChallenge(emptyList()),
) {
    val monthNet: Long get() = monthIncome - monthExpense
    val savingsRatePercent: Int?
        get() = if (monthIncome > 0L) (((monthIncome - monthExpense).toDouble() / monthIncome.toDouble()) * 100.0).roundToInt() else null
    val expenseDeltaPercent: Int?
        get() = if (previousMonthExpense > 0L) {
            (((monthExpense - previousMonthExpense).toDouble() / previousMonthExpense.toDouble()) * 100.0).roundToInt()
        } else {
            null
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    userIdFlow: StateFlow<String?>,
    selectedMonthFlow: StateFlow<YearMonthKey>,
    private val financeRepository: FinanceRepository,
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = combine(userIdFlow, selectedMonthFlow) { uid, ym -> uid to ym }
        .flatMapLatest { (uid, ym) ->
            if (uid == null) {
                flowOf(DashboardUiState(selectedMonth = ym))
            } else {
                combine(
                    financeRepository.observeWalletsWithBalance(uid),
                    financeRepository.observeAllTransactions(uid),
                    financeRepository.observeBudgetProgress(uid, ym),
                    financeRepository.observeMonthlyTotals(uid, ym, count = 6),
                    financeRepository.observeCategoryBreakdown(uid, TransactionType.EXPENSE, ym),
                ) { wallets, allTx, budgets, monthly, breakdown ->
                    val bounds = DateTimeUtils.monthBounds(ym)
                    val prevBounds = DateTimeUtils.monthBounds(ym.previous())
                    val monthTx = allTx.filter { it.timestamp in bounds.startMs until bounds.endMs }
                    val prevMonthTx = allTx.filter { it.timestamp in prevBounds.startMs until prevBounds.endMs }

                    val monthIncome = monthTx.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
                    val monthExpense = monthTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                    val prevExpense = prevMonthTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                    val totalBalance = wallets.sumOf { it.currentBalance }

                    val streak = FinancialAnalyticsEngine.computeStreak(allTx)
                    val health = FinancialAnalyticsEngine.computeHealthAndBurnRate(
                        yearMonth = ym,
                        monthIncome = monthIncome,
                        monthExpense = monthExpense,
                        budgets = budgets,
                        streakDays = streak.currentStreak,
                    )
                    val anomalies = FinancialAnalyticsEngine.detectAnomalies(allTx, monthTx)
                    val heatmap = BehavioralCoachEngine.buildTimeHeatmap(monthTx)
                    val moneyLeaks = BehavioralCoachEngine.detectMoneyLeaks(monthTx)
                    val moodReport = BehavioralCoachEngine.analyzeMoodSpending(monthTx)
                    val noSpend = BehavioralCoachEngine.buildNoSpendChallenge(allTx)

                    DashboardUiState(
                        selectedMonth = ym,
                        cumulativeBalance = totalBalance,
                        monthIncome = monthIncome,
                        monthExpense = monthExpense,
                        previousMonthExpense = prevExpense,
                        wallets = wallets,
                        categoryBreakdown = breakdown,
                        monthlyTotals = monthly,
                        budgetAlerts = budgets.filter { it.ratio >= 0.7f },
                        totalBudgetsCount = budgets.size,
                        daysRemaining = DateTimeUtils.daysRemainingInclusive(ym),
                        recentTransactions = allTx.take(5),
                        healthReport = health,
                        streakReport = streak,
                        anomalyAlerts = anomalies,
                        heatmapReport = heatmap,
                        moneyLeaksReport = moneyLeaks,
                        moodReport = moodReport,
                        noSpendReport = noSpend,
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    companion object {
        fun factory(
            container: AppContainer,
            userIdFlow: StateFlow<String?>,
            selectedMonthFlow: StateFlow<YearMonthKey>,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                DashboardViewModel(
                    userIdFlow = userIdFlow,
                    selectedMonthFlow = selectedMonthFlow,
                    financeRepository = container.financeRepository,
                )
            }
        }
    }
}
