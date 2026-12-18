package com.example.pjmobile.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.pjmobile.di.AppContainer
import com.example.pjmobile.domain.model.SessionState
import com.example.pjmobile.domain.model.User
import com.example.pjmobile.ui.MainViewModel
import com.example.pjmobile.ui.admin.AdminConsoleScreen
import com.example.pjmobile.ui.admin.AdminViewModel
import com.example.pjmobile.ui.auth.AuthFlowHost
import com.example.pjmobile.ui.auth.AuthViewModel
import com.example.pjmobile.ui.auth.SessionCheckingScreen
import com.example.pjmobile.ui.chat.ChatScreen
import com.example.pjmobile.ui.chat.ChatViewModel
import com.example.pjmobile.ui.components.AddEditTransactionSheet
import com.example.pjmobile.ui.dashboard.DashboardScreen
import com.example.pjmobile.ui.dashboard.DashboardViewModel
import com.example.pjmobile.ui.ledger.LedgerScreen
import com.example.pjmobile.ui.ledger.LedgerSubTab
import com.example.pjmobile.ui.ledger.LedgerViewModel
import com.example.pjmobile.ui.scan.ScanScreen
import com.example.pjmobile.ui.security.AppLockScreen
import com.example.pjmobile.ui.theme.FinMateThemeDefaults

private enum class FinMateTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    DASHBOARD("dashboard", "Tổng quan", Icons.Rounded.Home),
    CHAT("chat", "Trợ lý AI", Icons.Rounded.AutoAwesome),
    SCAN("scan", "Quét OCR", Icons.Rounded.DocumentScanner),
    LEDGER("ledger", "Sổ & Mục", Icons.Rounded.Receipt),
}

@Composable
fun FinMateApp(
    container: AppContainer,
    mainViewModel: MainViewModel,
) {
    val sessionState by mainViewModel.sessionState.collectAsStateWithLifecycle()
    val isLocked by mainViewModel.isAppLocked.collectAsStateWithLifecycle()
    val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()

    when (val state = sessionState) {
        SessionState.Checking -> SessionCheckingScreen()
        is SessionState.Unauthenticated -> {
            val authViewModel: AuthViewModel = viewModel(factory = AuthViewModel.factory(container))
            AuthFlowHost(
                authViewModel = authViewModel,
                initialBannerError = state.errorMessage,
            )
        }
        is SessionState.Authenticated -> {
            if (isLocked && preferences.pinLockEnabled) {
                AppLockScreen(
                    biometricEnabled = preferences.biometricEnabled,
                    onVerifyPin = mainViewModel::unlockWithPin,
                    onBiometricSuccess = mainViewModel::unlockWithBiometric,
                )
            } else {
                AuthenticatedFinMateShell(
                    user = state.user,
                    container = container,
                    mainViewModel = mainViewModel,
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedFinMateShell(
    user: User,
    container: AppContainer,
    mainViewModel: MainViewModel,
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
    val sheetState by mainViewModel.sheetState.collectAsStateWithLifecycle()
    val totalTxCount by mainViewModel.totalTransactionCount.collectAsStateWithLifecycle()
    val syncState by mainViewModel.syncState.collectAsStateWithLifecycle()
    val wallets by mainViewModel.wallets.collectAsStateWithLifecycle()

    val dashboardViewModel: DashboardViewModel = viewModel(
        factory = DashboardViewModel.factory(container, mainViewModel.activeUserId, mainViewModel.selectedMonth),
    )
    val ledgerViewModel: LedgerViewModel = viewModel(
        factory = LedgerViewModel.factory(container, mainViewModel.activeUserId, mainViewModel.selectedMonth),
    )
    val chatViewModel: ChatViewModel = viewModel(
        factory = ChatViewModel.factory(container, mainViewModel.activeUserId),
    )
    val adminViewModel: AdminViewModel = viewModel(
        factory = AdminViewModel.factory(container),
    )

    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val historyState by ledgerViewModel.historyState.collectAsStateWithLifecycle()
    val budgetState by ledgerViewModel.budgetState.collectAsStateWithLifecycle()
    val planningState by ledgerViewModel.planningState.collectAsStateWithLifecycle()
    val chatMessages by chatViewModel.messages.collectAsStateWithLifecycle()
    val chatProcessing by chatViewModel.isProcessing.collectAsStateWithLifecycle()
    val edgeNlpStatus = remember(container) { container.hybridNlpEngine.status() }

    var ledgerSubTab by rememberSaveable { mutableStateOf(LedgerSubTab.HISTORY) }
    var showAdminConsole by rememberSaveable { mutableStateOf(false) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: FinMateTab.DASHBOARD.route

    fun navigateTo(tab: FinMateTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(Unit) {
        mainViewModel.snackbarEvents.collect { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = event.actionLabel,
                duration = if (event.isUndoDelete) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && event.isUndoDelete) {
                mainViewModel.undoDelete()
            }
        }
    }

    if (showAdminConsole && user.isAdmin) {
        AdminConsoleScreen(
            currentAdminId = user.id,
            adminViewModel = adminViewModel,
            onBack = { showAdminConsole = false },
            onShowMessage = mainViewModel::emitMessage,
        )
        return
    }

    val showFab = currentRoute == FinMateTab.DASHBOARD.route ||
        (currentRoute == FinMateTab.LEDGER.route && ledgerSubTab == LedgerSubTab.HISTORY)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            if (showFab) {
                val ext = FinMateThemeDefaults.colors
                FloatingActionButton(
                    onClick = mainViewModel::openAddTransaction,
                    containerColor = if (ext.isChristmasMode) ext.festiveRed else MaterialTheme.colorScheme.primary,
                    contentColor = androidx.compose.ui.graphics.Color.White,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Thêm giao dịch")
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
            ) {
                FinMateTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = { navigateTo(tab) },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, maxLines = 1) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = FinMateTab.DASHBOARD.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(FinMateTab.DASHBOARD.route) {
                DashboardScreen(
                    state = dashboardState,
                    userName = user.fullName,
                    syncState = syncState,
                    masked = preferences.hideBalance,
                    onSyncNow = { mainViewModel.syncNow(showToast = true) },
                    onToggleMask = mainViewModel::toggleHideBalance,
                    onPreviousMonth = mainViewModel::previousMonth,
                    onNextMonth = mainViewModel::nextMonth,
                    onResetMonth = mainViewModel::resetToCurrentMonth,
                    onTransactionClick = mainViewModel::openEditTransaction,
                    onSeeAllTransactions = {
                        ledgerSubTab = LedgerSubTab.HISTORY
                        navigateTo(FinMateTab.LEDGER)
                    },
                    onSeeBudgets = {
                        ledgerSubTab = LedgerSubTab.BUDGET
                        navigateTo(FinMateTab.LEDGER)
                    },
                    onSeePlanning = {
                        ledgerSubTab = LedgerSubTab.PLANNING
                        navigateTo(FinMateTab.LEDGER)
                    },
                    onAddTransaction = mainViewModel::openAddTransaction,
                    onOpenChat = { navigateTo(FinMateTab.CHAT) },
                )
            }
            composable(FinMateTab.CHAT.route) {
                ChatScreen(
                    messages = chatMessages,
                    nlpStatus = edgeNlpStatus,
                    isProcessing = chatProcessing,
                    showDebugBadge = preferences.showAiDebugBadge,
                    onSendMessage = chatViewModel::sendMessage,
                    onRequestAdvice = chatViewModel::requestAdvice,
                    onClearHistory = {
                        chatViewModel.clearHistory(user.fullName) {
                            mainViewModel.emitMessage("Đã làm mới lịch sử trò chuyện")
                        }
                    },
                    onEditLinkedTransaction = mainViewModel::openEditTransactionById,
                    onAddManual = mainViewModel::openAddTransaction,
                    onShowMessage = mainViewModel::emitMessage,
                )
            }
            composable(FinMateTab.SCAN.route) {
                ScanScreen(
                    onAddManual = mainViewModel::openAddTransaction,
                    onPhase3Hint = {
                        mainViewModel.emitMessage("CameraX & ML Kit OCR + Supabase Storage sẽ kích hoạt ở Đợt 3.")
                    },
                )
            }
            composable(FinMateTab.LEDGER.route) {
                LedgerScreen(
                    user = user,
                    selectedSubTab = ledgerSubTab,
                    onSelectSubTab = { ledgerSubTab = it },
                    historyState = historyState,
                    budgetState = budgetState,
                    planningState = planningState,
                    preferences = preferences,
                    syncState = syncState,
                    edgeNlpStatus = edgeNlpStatus,
                    totalTransactionCount = totalTxCount,
                    onSyncNow = { mainViewModel.syncNow(showToast = true) },
                    onRunNlpBenchmark = {
                        val report = container.hybridNlpEngine.runLatencyBenchmark()
                        val msg = String.format(
                            java.util.Locale.US,
                            "Benchmark %s (%d câu): TB %.2f ms (nhanh nhất %.2f ms, chậm nhất %.2f ms)",
                            report.engine.shortLabel,
                            report.sampleCount,
                            report.avgLatencyMs,
                            report.minLatencyMs,
                            report.maxLatencyMs,
                        )
                        mainViewModel.emitMessage(msg)
                    },
                    onOpenAdminConsole = { showAdminConsole = true },
                    onBootstrapFirstAdmin = mainViewModel::bootstrapFirstAdmin,
                    onUpdateProfile = mainViewModel::updateProfile,
                    onChangePassword = mainViewModel::changePassword,
                    onSetPin = mainViewModel::setPin,
                    onDisablePin = mainViewModel::disablePin,
                    onSetBiometric = mainViewModel::setBiometricEnabled,
                    onLogout = mainViewModel::logout,
                    onPreviousMonth = mainViewModel::previousMonth,
                    onNextMonth = mainViewModel::nextMonth,
                    onResetMonth = mainViewModel::resetToCurrentMonth,
                    onQueryChange = ledgerViewModel::updateQuery,
                    onSelectType = ledgerViewModel::selectType,
                    onSelectCategory = ledgerViewModel::selectCategory,
                    onSelectSource = ledgerViewModel::selectSource,
                    onSelectDayKey = ledgerViewModel::selectDayKey,
                    onClearFilters = ledgerViewModel::clearFilters,
                    onTransactionClick = mainViewModel::openEditTransaction,
                    onAddTransaction = mainViewModel::openAddTransaction,
                    onUpsertBudget = { cat, limit ->
                        ledgerViewModel.upsertBudget(cat, limit) {
                            mainViewModel.emitMessage("Đã lưu hạn mức ${cat.displayName}")
                        }
                    },
                    onDeleteBudget = { id ->
                        ledgerViewModel.deleteBudget(id) {
                            mainViewModel.emitMessage("Đã xóa hạn mức")
                        }
                    },
                    onCopyPreviousBudgets = {
                        ledgerViewModel.copyBudgetsFromPreviousMonth { copied ->
                            mainViewModel.emitMessage(
                                if (copied > 0) "Đã sao chép $copied hạn mức từ tháng trước" else "Không có hạn mức mới để sao chép",
                            )
                        }
                    },
                    onSaveWallet = { w ->
                        ledgerViewModel.saveWallet(w) { mainViewModel.emitMessage("Đã lưu ví ${w.name}") }
                    },
                    onDeleteWallet = { id ->
                        ledgerViewModel.deleteWallet(id) { mainViewModel.emitMessage("Đã xóa ví") }
                    },
                    onSaveGoal = { g ->
                        ledgerViewModel.saveGoal(g) { mainViewModel.emitMessage("Đã lưu mục tiêu ${g.name}") }
                    },
                    onContributeGoal = { goalId, amt, walletId ->
                        ledgerViewModel.contributeToGoal(goalId, amt, walletId) {
                            mainViewModel.emitMessage("Đã nạp tiền vào mục tiêu tiết kiệm")
                        }
                    },
                    onDeleteGoal = { id ->
                        ledgerViewModel.deleteGoal(id) { mainViewModel.emitMessage("Đã xóa mục tiêu") }
                    },
                    onSaveRecurring = { r ->
                        ledgerViewModel.saveRecurringRule(r) { mainViewModel.emitMessage("Đã lưu lịch định kỳ ${r.title}") }
                    },
                    onToggleRecurring = ledgerViewModel::toggleRecurringRule,
                    onDeleteRecurring = { id ->
                        ledgerViewModel.deleteRecurringRule(id) { mainViewModel.emitMessage("Đã xóa lịch định kỳ") }
                    },
                    onRunRecurringNow = {
                        ledgerViewModel.runDueRecurringNow { count ->
                            mainViewModel.emitMessage(
                                if (count > 0) "Đã tự động sinh $count giao dịch định kỳ" else "Chưa có lịch định kỳ nào đến hạn",
                            )
                        }
                    },
                    onSetThemeMode = mainViewModel::setThemeMode,
                    onSetChristmasMode = mainViewModel::setChristmasMode,
                    onSetHideBalanceByDefault = mainViewModel::setHideBalanceByDefault,
                    onSetShowAiDebugBadge = mainViewModel::setShowAiDebugBadge,
                    onSeedSampleData = mainViewModel::seedSampleData,
                    onClearAllData = mainViewModel::clearAllData,
                    onExportCsvUri = { uri ->
                        mainViewModel.exportCsv { context.contentResolver.openOutputStream(uri) }
                    },
                    onImportCsvUri = { uri ->
                        mainViewModel.importCsv { context.contentResolver.openInputStream(uri) }
                    },
                    onPhase4Hint = {
                        mainViewModel.emitMessage("Nạp model SLM (MediaPipe) sẽ được kích hoạt ở Đợt 4.")
                    },
                )
            }
        }
    }

    if (sheetState.isOpen) {
        AddEditTransactionSheet(
            initial = sheetState.editing,
            wallets = wallets,
            onDismiss = mainViewModel::dismissTransactionSheet,
            onSave = mainViewModel::saveTransaction,
            onDelete = mainViewModel::deleteTransaction,
            onCheckBudgetImpact = mainViewModel::checkBudgetImpact,
        )
    }
}
