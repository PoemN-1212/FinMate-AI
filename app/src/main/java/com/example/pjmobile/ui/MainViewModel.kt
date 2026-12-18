package com.example.pjmobile.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.pjmobile.data.backup.CsvBackupManager
import com.example.pjmobile.data.local.AppPreferences
import com.example.pjmobile.data.local.PreferencesManager
import com.example.pjmobile.data.remote.SupabaseException
import com.example.pjmobile.data.repository.AuthRepository
import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.data.sync.SyncEngine
import com.example.pjmobile.di.AppContainer
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.SessionState
import com.example.pjmobile.domain.model.SyncUiState
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.Wallet
import com.example.pjmobile.domain.model.YearMonthKey
import com.example.pjmobile.domain.model.newUuid
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import com.example.pjmobile.ui.components.BudgetImpactWarning
import com.example.pjmobile.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream

data class SnackbarEvent(
    val message: String,
    val actionLabel: String? = null,
    val isUndoDelete: Boolean = false,
)

data class TransactionSheetState(
    val isOpen: Boolean = false,
    val editing: Transaction? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val authRepository: AuthRepository,
    private val financeRepository: FinanceRepository,
    private val syncEngine: SyncEngine,
    private val preferencesManager: PreferencesManager,
) : ViewModel() {

    val sessionState: StateFlow<SessionState> = authRepository.sessionState
    val preferences: StateFlow<AppPreferences> = preferencesManager.state

    val activeUserId: StateFlow<String?> = sessionState
        .map { (it as? SessionState.Authenticated)?.user?.id }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _selectedMonth = MutableStateFlow(DateTimeUtils.currentYearMonth())
    val selectedMonth: StateFlow<YearMonthKey> = _selectedMonth.asStateFlow()

    private val _sheetState = MutableStateFlow(TransactionSheetState())
    val sheetState: StateFlow<TransactionSheetState> = _sheetState.asStateFlow()

    private val _isAppLocked = MutableStateFlow(preferencesManager.state.value.pinLockEnabled)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<SnackbarEvent> = _snackbarEvents.asSharedFlow()

    val syncState: StateFlow<SyncUiState> = activeUserId
        .flatMapLatest { uid ->
            if (uid == null) {
                flowOf(SyncUiState())
            } else {
                combine(syncEngine.syncState, syncEngine.observePendingCount(uid)) { base, pending ->
                    val lastAt = base.lastSyncedAt ?: preferencesManager.getLastSyncAt(uid).takeIf { it > 0L }
                    base.copy(pendingCount = pending, lastSyncedAt = lastAt)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncUiState())

    val totalTransactionCount: StateFlow<Int> = activeUserId
        .flatMapLatest { uid ->
            if (uid == null) flowOf(0) else financeRepository.observeAllTransactions(uid).map { it.size }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val wallets: StateFlow<List<Wallet>> = activeUserId
        .flatMapLatest { uid ->
            if (uid == null) {
                flowOf(emptyList())
            } else {
                financeRepository.observeWalletsWithBalance(uid).map { list -> list.map { it.wallet } }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var lastDeleted: Transaction? = null
    private var initializedUserId: String? = null

    init {
        viewModelScope.launch {
            authRepository.restoreSession()
        }
        viewModelScope.launch {
            sessionState.collect { state ->
                when (state) {
                    is SessionState.Authenticated -> {
                        val uid = state.user.id
                        if (initializedUserId != uid) {
                            initializedUserId = uid
                            bootstrapUserData(uid, state.user.fullName)
                        }
                    }
                    is SessionState.Unauthenticated -> {
                        initializedUserId = null
                        lastDeleted = null
                        _sheetState.value = TransactionSheetState()
                    }
                    SessionState.Checking -> Unit
                }
            }
        }
    }

    private fun bootstrapUserData(userId: String, fullName: String) {
        viewModelScope.launch {
            // 1. Run immediate sync pull first so existing cloud wallets/data arrive before creating defaults
            syncEngine.syncNow(userId)
            // 2. Ensure default wallets & welcome chat exist locally (pushed automatically if newly created)
            financeRepository.ensureDefaultWallets(userId)
            financeRepository.ensureWelcomeChat(userId, fullName)
            val recurringCreated = financeRepository.processDueRecurringRules(userId)
            if (recurringCreated > 0) {
                emitMessage("Đã tự động ghi $recurringCreated giao dịch định kỳ đến hạn")
            }
            // 3. Push any newly created defaults/recurring transactions
            syncEngine.syncNow(userId)
        }
    }

    fun syncNow(showToast: Boolean = true) {
        val uid = activeUserId.value ?: return
        viewModelScope.launch {
            val res = syncEngine.syncNow(uid)
            runCatching { authRepository.refreshProfile() }
            if (showToast) {
                res.onSuccess { emitMessage("Đã đồng bộ với Supabase Cloud") }
                    .onFailure { err ->
                        val msg = if (err is SupabaseException && err.isNetworkError) {
                            "Đang ngoại tuyến — dữ liệu lưu an toàn trên máy, sẽ tự đồng bộ khi có mạng."
                        } else {
                            err.localizedMessage ?: "Đồng bộ thất bại"
                        }
                        emitMessage(msg)
                    }
            }
        }
    }

    fun unlockWithPin(pin: String): Boolean {
        val ok = preferencesManager.verifyPin(pin)
        if (ok) _isAppLocked.value = false
        return ok
    }

    fun unlockWithBiometric() {
        _isAppLocked.value = false
    }

    fun setPin(pin: String) {
        preferencesManager.setPin(pin)
        emitMessage("Đã bật khóa ứng dụng bằng mã PIN (băm PBKDF2)")
    }

    fun disablePin() {
        preferencesManager.clearPin()
        _isAppLocked.value = false
        emitMessage("Đã tắt khóa mã PIN")
    }

    fun setBiometricEnabled(enabled: Boolean) {
        preferencesManager.setBiometricEnabled(enabled)
        emitMessage(if (enabled) "Đã bật mở khóa sinh trắc học" else "Đã tắt mở khóa sinh trắc học")
    }

    fun previousMonth() {
        _selectedMonth.value = _selectedMonth.value.previous()
    }

    fun nextMonth() {
        _selectedMonth.value = _selectedMonth.value.next()
    }

    fun resetToCurrentMonth() {
        _selectedMonth.value = DateTimeUtils.currentYearMonth()
    }

    fun openAddTransaction() {
        _sheetState.value = TransactionSheetState(isOpen = true, editing = null)
    }

    fun openEditTransaction(transaction: Transaction) {
        _sheetState.value = TransactionSheetState(isOpen = true, editing = transaction)
    }

    fun openEditTransactionById(id: String) {
        viewModelScope.launch {
            val tx = financeRepository.getTransactionById(id)
            if (tx != null) {
                _sheetState.value = TransactionSheetState(isOpen = true, editing = tx)
            } else {
                emitMessage("Giao dịch này đã bị xóa.")
            }
        }
    }

    fun dismissTransactionSheet() {
        _sheetState.value = TransactionSheetState(isOpen = false, editing = null)
    }

    fun saveTransaction(transaction: Transaction, isEditing: Boolean) {
        val uid = activeUserId.value ?: return
        viewModelScope.launch {
            financeRepository.saveTransaction(uid, transaction)
            dismissTransactionSheet()
            emitMessage(if (isEditing) "Đã cập nhật giao dịch" else "Đã lưu giao dịch (tự đồng bộ Cloud)")
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        val uid = activeUserId.value ?: return
        viewModelScope.launch {
            lastDeleted = transaction
            financeRepository.deleteTransaction(uid, transaction.id)
            dismissTransactionSheet()
            _snackbarEvents.tryEmit(
                SnackbarEvent(
                    message = "Đã xóa ${CurrencyFormatter.formatVnd(transaction.amount)}",
                    actionLabel = "Hoàn tác",
                    isUndoDelete = true,
                ),
            )
        }
    }

    fun undoDelete() {
        val uid = activeUserId.value ?: return
        val deleted = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch {
            financeRepository.saveTransaction(uid, deleted.copy(id = newUuid()))
            emitMessage("Đã khôi phục giao dịch")
        }
    }

    suspend fun checkBudgetImpact(
        category: Category,
        timestamp: Long,
        newAmount: Long,
        editing: Transaction?,
    ): BudgetImpactWarning? {
        val uid = activeUserId.value ?: return null
        val targetYm = DateTimeUtils.yearMonthOf(timestamp)
        val budget = financeRepository.getBudgetByCategoryAndMonth(uid, category, targetYm) ?: return null
        if (budget.limitAmount <= 0L) return null

        val bounds = DateTimeUtils.monthBounds(targetYm)
        var currentSpent = financeRepository.sumByCategoryAndBounds(
            userId = uid,
            type = TransactionType.EXPENSE,
            category = category,
            bounds = bounds,
        )
        if (
            editing != null &&
            editing.type == TransactionType.EXPENSE &&
            editing.category == category &&
            DateTimeUtils.yearMonthOf(editing.timestamp) == targetYm
        ) {
            currentSpent = (currentSpent - editing.amount).coerceAtLeast(0L)
        }
        val projected = currentSpent + newAmount
        val ratio = projected.toFloat() / budget.limitAmount.toFloat()
        val pct = (ratio * 100f).toInt()
        return when {
            projected > budget.limitAmount -> BudgetImpactWarning(
                message = "Khoản này đẩy mục ${category.displayName} lên $pct% (vượt ${CurrencyFormatter.formatVnd(projected - budget.limitAmount)}).",
                isOver = true,
            )
            ratio >= 0.8f -> BudgetImpactWarning(
                message = "Lưu ý: Mục ${category.displayName} sẽ đạt $pct% hạn mức tháng ${targetYm.month}.",
                isOver = false,
            )
            else -> null
        }
    }

    fun updateProfile(fullName: String, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            try {
                authRepository.updateFullName(fullName)
                emitMessage("Đã cập nhật họ tên trên Supabase")
                onDone(true, null)
            } catch (e: SupabaseException) {
                onDone(false, e.message)
            }
        }
    }

    fun changePassword(currentPassword: String, newPassword: String, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            try {
                authRepository.changePassword(currentPassword, newPassword)
                emitMessage("Đổi mật khẩu thành công")
                onDone(true, null)
            } catch (e: SupabaseException) {
                onDone(false, e.message)
            }
        }
    }

    fun bootstrapFirstAdmin() {
        viewModelScope.launch {
            try {
                val ok = authRepository.promoteFirstAdminIfNone()
                emitMessage(
                    if (ok) {
                        "Đã kích hoạt quyền Quản trị viên (ADMIN)! Bạn có thể mở Admin Console ngay."
                    } else {
                        "Hệ thống đã có Quản trị viên. Hãy nhờ Admin hiện tại cấp quyền cho bạn."
                    },
                )
            } catch (e: SupabaseException) {
                emitMessage(e.message)
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            initializedUserId = null
            _isAppLocked.value = false
            authRepository.logout()
        }
    }

    fun toggleHideBalance() = preferencesManager.toggleHideBalance()
    fun setThemeMode(mode: AppThemeMode) = preferencesManager.setThemeMode(mode)
    fun setChristmasMode(enabled: Boolean) = preferencesManager.setChristmasMode(enabled)
    fun setHideBalanceByDefault(enabled: Boolean) = preferencesManager.setHideBalanceByDefault(enabled)
    fun setShowAiDebugBadge(enabled: Boolean) = preferencesManager.setShowAiDebugBadge(enabled)

    fun seedSampleData() {
        val user = (sessionState.value as? SessionState.Authenticated)?.user ?: return
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                financeRepository.seedSampleData(user.id, user.fullName)
            }
            emitMessage("Đã nạp $count giao dịch, ví, ngân sách & mục tiêu mẫu (đang đồng bộ Cloud)")
            syncEngine.syncNow(user.id)
        }
    }

    fun clearAllData() {
        val user = (sessionState.value as? SessionState.Authenticated)?.user ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                financeRepository.clearAllUserData(user.id, user.fullName)
            }
            lastDeleted = null
            emitMessage("Đã xóa dữ liệu của tài khoản (đang đồng bộ Cloud)")
            syncEngine.syncNow(user.id)
        }
    }

    fun exportCsv(openStream: () -> OutputStream?) {
        val uid = activeUserId.value ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val all = financeRepository.getAllTransactionsOnce(uid)
                    val csv = CsvBackupManager.exportToCsv(all)
                    openStream()?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                        ?: error("Không thể mở tệp đích")
                    all.size
                }
            }
            result.onSuccess { emitMessage("Đã xuất $it giao dịch ra tệp CSV") }
                .onFailure { emitMessage("Xuất CSV thất bại: ${it.localizedMessage ?: "Lỗi"}") }
        }
    }

    fun importCsv(openStream: () -> InputStream?) {
        val uid = activeUserId.value ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = openStream()?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Không thể đọc tệp CSV")
                    val imported = CsvBackupManager.importFromCsv(raw)
                    financeRepository.insertAllTransactions(uid, imported)
                }
            }
            result.onSuccess { count ->
                emitMessage(if (count > 0) "Đã nhập $count giao dịch (tự đồng bộ Cloud)" else "Không tìm thấy dòng giao dịch hợp lệ")
                if (count > 0) syncEngine.syncNow(uid)
            }.onFailure {
                emitMessage("Nhập CSV thất bại: ${it.localizedMessage ?: "Lỗi"}")
            }
        }
    }

    fun emitMessage(message: String) {
        _snackbarEvents.tryEmit(SnackbarEvent(message = message))
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                MainViewModel(
                    authRepository = container.authRepository,
                    financeRepository = container.financeRepository,
                    syncEngine = container.syncEngine,
                    preferencesManager = container.preferencesManager,
                )
            }
        }
    }
}
