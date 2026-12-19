package com.example.pjmobile.ui.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.pjmobile.data.local.PreferencesManager
import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.data.repository.SplitBillParticipant
import com.example.pjmobile.di.AppContainer
import com.example.pjmobile.domain.analytics.BehavioralCoachEngine
import com.example.pjmobile.domain.analytics.GoalCoachPlan
import com.example.pjmobile.domain.model.BudgetProgress
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.DailyTransactionGroup
import com.example.pjmobile.domain.model.DebtRecord
import com.example.pjmobile.domain.model.DebtType
import com.example.pjmobile.domain.model.RecurringRule
import com.example.pjmobile.domain.model.SavingGoal
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionSource
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.Wallet
import com.example.pjmobile.domain.model.WalletWithBalance
import com.example.pjmobile.domain.model.YearMonthKey
import com.example.pjmobile.domain.util.DateTimeUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryFilter(
    val query: String = "",
    val type: TransactionType? = null,
    val category: Category? = null,
    val source: TransactionSource? = null,
    val walletId: String? = null,
    val selectedDayKey: String? = null,
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() || type != null || category != null || source != null || walletId != null || selectedDayKey != null
}

data class CalendarDaySummary(
    val dayOfMonth: Int,
    val dayKey: String,
    val income: Long,
    val expense: Long,
)

data class HistoryUiState(
    val selectedMonth: YearMonthKey = DateTimeUtils.currentYearMonth(),
    val filter: HistoryFilter = HistoryFilter(),
    val groups: List<DailyTransactionGroup> = emptyList(),
    val calendarSummaries: Map<Int, CalendarDaySummary> = emptyMap(),
    val filteredCount: Int = 0,
    val filteredIncome: Long = 0L,
    val filteredExpense: Long = 0L,
    val totalMonthCount: Int = 0,
)

data class BudgetUiState(
    val selectedMonth: YearMonthKey = DateTimeUtils.currentYearMonth(),
    val items: List<BudgetProgress> = emptyList(),
    val totalLimit: Long = 0L,
    val totalSpent: Long = 0L,
    val daysRemaining: Int = 0,
) {
    val totalRemaining: Long get() = totalLimit - totalSpent
    val totalRatio: Float
        get() = if (totalLimit > 0L) totalSpent.toFloat() / totalLimit.toFloat() else 0f
    val dailyAllowance: Long
        get() = if (daysRemaining > 0 && totalRemaining > 0L) totalRemaining / daysRemaining else 0L
}

data class PlanningUiState(
    val wallets: List<WalletWithBalance> = emptyList(),
    val goals: List<SavingGoal> = emptyList(),
    val goalCoachPlans: Map<String, GoalCoachPlan> = emptyMap(),
    val recurringRules: List<RecurringRule> = emptyList(),
)

data class DebtUiState(
    val debts: List<DebtRecord> = emptyList(),
) {
    val totalOwedToMe: Long
        get() = debts.filter { !it.isSettled && it.type == DebtType.LEND }.sumOf { it.amount }
    val totalIOwe: Long
        get() = debts.filter { !it.isSettled && it.type == DebtType.BORROW }.sumOf { it.amount }
    val openLendCount: Int
        get() = debts.count { !it.isSettled && it.type == DebtType.LEND }
    val openBorrowCount: Int
        get() = debts.count { !it.isSettled && it.type == DebtType.BORROW }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModel(
    private val userIdFlow: StateFlow<String?>,
    private val selectedMonthFlow: StateFlow<YearMonthKey>,
    private val financeRepository: FinanceRepository,
    private val preferencesManager: PreferencesManager,
) : ViewModel() {

    private val _filter = MutableStateFlow(HistoryFilter())

    val historyState: StateFlow<HistoryUiState> = combine(userIdFlow, selectedMonthFlow) { u, m -> u to m }
        .flatMapLatest { (uid, ym) ->
            if (uid == null) {
                flowOf(HistoryUiState(selectedMonth = ym))
            } else {
                combine(financeRepository.observeTransactionsByMonth(uid, ym), _filter) { all, filter ->
                    buildHistoryState(ym, all, filter)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    val budgetState: StateFlow<BudgetUiState> = combine(userIdFlow, selectedMonthFlow) { u, m -> u to m }
        .flatMapLatest { (uid, ym) ->
            if (uid == null) {
                flowOf(BudgetUiState(selectedMonth = ym))
            } else {
                financeRepository.observeBudgetProgress(uid, ym).map { list ->
                    BudgetUiState(
                        selectedMonth = ym,
                        items = list,
                        totalLimit = list.sumOf { it.budget.limitAmount },
                        totalSpent = list.sumOf { it.spentAmount },
                        daysRemaining = DateTimeUtils.daysRemainingInclusive(ym),
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetUiState())

    val planningState: StateFlow<PlanningUiState> = combine(userIdFlow, selectedMonthFlow) { u, m -> u to m }
        .flatMapLatest { (uid, ym) ->
            if (uid == null) {
                flowOf(PlanningUiState())
            } else {
                combine(
                    financeRepository.observeWalletsWithBalance(uid),
                    financeRepository.observeSavingGoals(uid),
                    financeRepository.observeRecurringRules(uid),
                    financeRepository.observeAllTransactions(uid),
                    preferencesManager.state,
                ) { wallets, goals, rules, allTxs, prefs ->
                    val bounds = DateTimeUtils.monthBounds(ym)
                    val monthTxs = allTxs.filter { it.timestamp in bounds.startMs until bounds.endMs }
                    val plans = goals.associate { g ->
                        g.id to BehavioralCoachEngine.buildGoalCoachPlan(
                            goal = g,
                            allTransactions = allTxs,
                            monthTransactions = monthTxs,
                            persona = prefs.aiPersona,
                        )
                    }
                    PlanningUiState(
                        wallets = wallets,
                        goals = goals,
                        goalCoachPlans = plans,
                        recurringRules = rules,
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlanningUiState())

    val debtState: StateFlow<DebtUiState> = userIdFlow
        .flatMapLatest { uid ->
            if (uid == null) flowOf(DebtUiState())
            else financeRepository.observeDebts(uid).map { DebtUiState(it) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DebtUiState())

    fun updateQuery(query: String) {
        _filter.value = _filter.value.copy(query = query)
    }

    fun selectType(type: TransactionType?) {
        _filter.value = _filter.value.copy(type = type)
    }

    fun selectCategory(category: Category?) {
        _filter.value = _filter.value.copy(category = if (_filter.value.category == category) null else category)
    }

    fun selectSource(source: TransactionSource?) {
        _filter.value = _filter.value.copy(source = if (_filter.value.source == source) null else source)
    }

    fun selectDayKey(dayKey: String?) {
        _filter.value = _filter.value.copy(
            selectedDayKey = if (_filter.value.selectedDayKey == dayKey) null else dayKey,
        )
    }

    fun clearFilters() {
        _filter.value = HistoryFilter()
    }

    fun upsertBudget(category: Category, limitAmount: Long, onDone: () -> Unit) {
        val uid = userIdFlow.value ?: return
        viewModelScope.launch {
            financeRepository.upsertBudget(uid, category, limitAmount, selectedMonthFlow.value)
            onDone()
        }
    }

    fun deleteBudget(budgetId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            financeRepository.deleteBudget(budgetId)
            onDone()
        }
    }

    fun copyBudgetsFromPreviousMonth(onResult: (Int) -> Unit) {
        val uid = userIdFlow.value ?: return
        viewModelScope.launch {
            val copied = financeRepository.copyBudgetsFromPreviousMonth(uid, selectedMonthFlow.value)
            onResult(copied)
        }
    }

    fun saveWallet(wallet: Wallet, onDone: () -> Unit) {
        val uid = userIdFlow.value ?: return
        viewModelScope.launch {
            financeRepository.saveWallet(uid, wallet)
            onDone()
        }
    }

    fun deleteWallet(walletId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            financeRepository.deleteWallet(walletId)
            onDone()
        }
    }

    fun saveGoal(goal: SavingGoal, onDone: () -> Unit) {
        val uid = userIdFlow.value ?: return
        viewModelScope.launch {
            financeRepository.saveGoal(uid, goal)
            onDone()
        }
    }

    fun contributeToGoal(goalId: String, amount: Long, walletId: String?, onDone: () -> Unit) {
        val uid = userIdFlow.value ?: return
        viewModelScope.launch {
            financeRepository.contributeToGoal(uid, goalId, amount, walletId)
            onDone()
        }
    }

    fun deleteGoal(goalId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            financeRepository.deleteGoal(goalId)
            onDone()
        }
    }

    fun saveRecurringRule(rule: RecurringRule, onDone: () -> Unit) {
        val uid = userIdFlow.value ?: return
        viewModelScope.launch {
            financeRepository.saveRecurringRule(uid, rule)
            onDone()
        }
    }

    fun toggleRecurringRule(ruleId: String, active: Boolean) {
        viewModelScope.launch {
            financeRepository.toggleRecurringRule(ruleId, active)
        }
    }

    fun deleteRecurringRule(ruleId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            financeRepository.deleteRecurringRule(ruleId)
            onDone()
        }
    }

    fun runDueRecurringNow(onResult: (Int) -> Unit) {
        val uid = userIdFlow.value ?: return
        viewModelScope.launch {
            val count = financeRepository.processDueRecurringRules(uid)
            onResult(count)
        }
    }

    fun saveDebt(debt: DebtRecord, onDone: () -> Unit) {
        val uid = userIdFlow.value ?: return
        viewModelScope.launch {
            financeRepository.saveDebt(uid, debt)
            onDone()
        }
    }

    fun settleDebt(debtId: String, recordTx: Boolean, walletId: String?, onDone: () -> Unit) {
        val uid = userIdFlow.value ?: return
        viewModelScope.launch {
            financeRepository.settleDebt(uid, debtId, recordTx, walletId)
            onDone()
        }
    }

    fun reopenDebt(debtId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            financeRepository.reopenDebt(debtId)
            onDone()
        }
    }

    fun deleteDebt(debtId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            financeRepository.deleteDebt(debtId)
            onDone()
        }
    }

    fun createSplitBill(
        title: String,
        paidByMe: Boolean,
        participants: List<SplitBillParticipant>,
        myShareAmount: Long,
        logMyShareAsExpense: Boolean,
        category: Category,
        walletId: String?,
        onDone: (Int) -> Unit,
    ) {
        val uid = userIdFlow.value ?: return
        viewModelScope.launch {
            val created = financeRepository.createSplitBill(
                userId = uid,
                billTitle = title,
                paidByMe = paidByMe,
                participants = participants,
                myShareAmount = myShareAmount,
                logMyShareAsExpense = logMyShareAsExpense,
                category = category,
                walletId = walletId,
            )
            onDone(created)
        }
    }

    private fun buildHistoryState(
        ym: YearMonthKey,
        all: List<Transaction>,
        filter: HistoryFilter,
    ): HistoryUiState {
        // Build calendar day map from full month transactions
        val calSummaries = mutableMapOf<Int, CalendarDaySummary>()
        val cal = java.util.Calendar.getInstance()
        for (tx in all) {
            cal.timeInMillis = tx.timestamp
            val dom = cal.get(java.util.Calendar.DAY_OF_MONTH)
            val key = DateTimeUtils.dayKey(tx.timestamp)
            val cur = calSummaries[dom] ?: CalendarDaySummary(dom, key, 0L, 0L)
            calSummaries[dom] = when (tx.type) {
                TransactionType.INCOME -> cur.copy(income = cur.income + tx.amount)
                TransactionType.EXPENSE -> cur.copy(expense = cur.expense + tx.amount)
                TransactionType.TRANSFER -> cur
            }
        }

        val q = filter.query.trim().lowercase()
        val filtered = all.filter { tx ->
            val matchesQuery = q.isEmpty() ||
                tx.note.lowercase().contains(q) ||
                tx.category.displayName.lowercase().contains(q)
            val matchesType = filter.type == null || tx.type == filter.type
            val matchesCat = filter.category == null || tx.category == filter.category
            val matchesSource = filter.source == null || tx.source == filter.source
            val matchesWallet = filter.walletId == null || tx.walletId == filter.walletId || tx.toWalletId == filter.walletId
            val matchesDay = filter.selectedDayKey == null || DateTimeUtils.dayKey(tx.timestamp) == filter.selectedDayKey
            matchesQuery && matchesType && matchesCat && matchesSource && matchesWallet && matchesDay
        }

        val now = System.currentTimeMillis()
        val grouped = filtered
            .groupBy { DateTimeUtils.dayKey(it.timestamp) }
            .entries
            .sortedByDescending { it.key }
            .map { (key, list) ->
                DailyTransactionGroup(
                    dayKey = key,
                    label = DateTimeUtils.dayHeaderLabel(list.first().timestamp, now),
                    totalIncome = list.filter { it.type == TransactionType.INCOME }.sumOf { it.amount },
                    totalExpense = list.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount },
                    transactions = list,
                )
            }

        return HistoryUiState(
            selectedMonth = ym,
            filter = filter,
            groups = grouped,
            calendarSummaries = calSummaries,
            filteredCount = filtered.size,
            filteredIncome = filtered.filter { it.type == TransactionType.INCOME }.sumOf { it.amount },
            filteredExpense = filtered.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount },
            totalMonthCount = all.size,
        )
    }

    companion object {
        fun factory(
            container: AppContainer,
            userIdFlow: StateFlow<String?>,
            selectedMonthFlow: StateFlow<YearMonthKey>,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                LedgerViewModel(
                    userIdFlow = userIdFlow,
                    selectedMonthFlow = selectedMonthFlow,
                    financeRepository = container.financeRepository,
                    preferencesManager = container.preferencesManager,
                )
            }
        }
    }
}
