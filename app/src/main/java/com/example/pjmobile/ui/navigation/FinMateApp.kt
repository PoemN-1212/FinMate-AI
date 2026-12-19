package com.example.pjmobile.ui.navigation

import android.net.Uri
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.example.pjmobile.ui.scan.ScanViewModel
import com.example.pjmobile.ui.security.AppLockScreen
import com.example.pjmobile.domain.util.CurrencyFormatter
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
    requestedTabRoute: String? = null,
    onConsumeRequestedTab: () -> Unit = {},
    sharedImageUri: Uri? = null,
    onConsumeSharedImage: () -> Unit = {},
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
                    requestedTabRoute = requestedTabRoute,
                    onConsumeRequestedTab = onConsumeRequestedTab,
                    sharedImageUri = sharedImageUri,
                    onConsumeSharedImage = onConsumeSharedImage,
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
    requestedTabRoute: String?,
    onConsumeRequestedTab: () -> Unit,
    sharedImageUri: Uri?,
    onConsumeSharedImage: () -> Unit,
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
    val sheetState by mainViewModel.sheetState.collectAsStateWithLifecycle()
    val totalTxCount by mainViewModel.totalTransactionCount.collectAsStateWithLifecycle()
    val syncState by mainViewModel.syncState.collectAsStateWithLifecycle()
    val wallets by mainViewModel.wallets.collectAsStateWithLifecycle()
    val personalNlpRules by mainViewModel.personalNlpRules.collectAsStateWithLifecycle()
    val slmStatus by mainViewModel.slmStatus.collectAsStateWithLifecycle()
    val isImportingSlm by mainViewModel.isImportingSlm.collectAsStateWithLifecycle()

    val dashboardViewModel: DashboardViewModel = viewModel(
        factory = DashboardViewModel.factory(container, mainViewModel.activeUserId, mainViewModel.selectedMonth),
    )
    val ledgerViewModel: LedgerViewModel = viewModel(
        factory = LedgerViewModel.factory(container, mainViewModel.activeUserId, mainViewModel.selectedMonth),
    )
    val chatViewModel: ChatViewModel = viewModel(
        factory = ChatViewModel.factory(container, mainViewModel.activeUserId),
    )
    val scanViewModel: ScanViewModel = viewModel(
        factory = ScanViewModel.factory(container, mainViewModel.activeUserId),
    )
    val adminViewModel: AdminViewModel = viewModel(
        factory = AdminViewModel.factory(container),
    )

    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val historyState by ledgerViewModel.historyState.collectAsStateWithLifecycle()
    val budgetState by ledgerViewModel.budgetState.collectAsStateWithLifecycle()
    val planningState by ledgerViewModel.planningState.collectAsStateWithLifecycle()
    val debtState by ledgerViewModel.debtState.collectAsStateWithLifecycle()
    val chatMessages by chatViewModel.messages.collectAsStateWithLifecycle()
    val chatProcessing by chatViewModel.isProcessing.collectAsStateWithLifecycle()
    val scanState by scanViewModel.uiState.collectAsStateWithLifecycle()
    val edgeNlpStatus = remember(container) { container.hybridNlpEngine.status() }

    var ledgerSubTab by rememberSaveable { mutableStateOf(LedgerSubTab.HISTORY) }
    var showAdminConsole by rememberSaveable { mutableStateOf(false) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: FinMateTab.DASHBOARD.route

    // Silently keep Room <-> Supabase synchronized whenever the app returns to foreground
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, user.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                mainViewModel.syncNow(showToast = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun navigateTo(tab: FinMateTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(requestedTabRoute) {
        if (!requestedTabRoute.isNullOrBlank()) {
            val target = FinMateTab.entries.firstOrNull { it.route == requestedTabRoute }
            if (target != null) {
                showAdminConsole = false
                navigateTo(target)
            }
            onConsumeRequestedTab()
        }
    }

    // Share-to-Log: automatically run Offline OCR when user shares a bank transfer/receipt screenshot
    LaunchedEffect(sharedImageUri) {
        if (sharedImageUri != null) {
            showAdminConsole = false
            navigateTo(FinMateTab.SCAN)
            scanViewModel.onGalleryImagePicked(sharedImageUri)
            onConsumeSharedImage()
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
                    onSeeDebts = {
                        ledgerSubTab = LedgerSubTab.DEBT
                        navigateTo(FinMateTab.LEDGER)
                    },
                    openLendTotal = debtState.totalOwedToMe,
                    openBorrowTotal = debtState.totalIOwe,
                    onAddTransaction = mainViewModel::openAddTransaction,
                    onOpenChat = { navigateTo(FinMateTab.CHAT) },
                )
            }
            composable(FinMateTab.CHAT.route) {
                ChatScreen(
                    messages = chatMessages,
                    nlpStatus = edgeNlpStatus,
                    activePersona = preferences.aiPersona,
                    isProcessing = chatProcessing,
                    showDebugBadge = preferences.showAiDebugBadge,
                    onSelectPersona = mainViewModel::setAiPersona,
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
                    state = scanState,
                    wallets = wallets,
                    onCreateCaptureFile = scanViewModel::createCameraCaptureFile,
                    onCameraPhotoCaptured = scanViewModel::onCameraPhotoCaptured,
                    onGalleryImagePicked = scanViewModel::onGalleryImagePicked,
                    onRunSampleDemo = scanViewModel::onRunSampleDemoReceipt,
                    onConfirmSave = { amount, category, walletId, note, ts ->
                        scanViewModel.confirmAndSave(amount, category, walletId, note, ts) { saved ->
                            mainViewModel.emitMessage(
                                "Đã lưu hóa đơn OCR: ${CurrencyFormatter.formatVnd(saved.amount)} (${saved.category.displayName})",
                            )
                        }
                    },
                    onConfirmSaveSplit = { items, merchantNote, walletId, ts ->
                        scanViewModel.confirmAndSaveSplitItems(items, merchantNote, walletId, ts) { savedList ->
                            val sum = savedList.sumOf { it.amount }
                            mainViewModel.emitMessage(
                                "Đã tách lưu ${savedList.size} món từ hóa đơn (${CurrencyFormatter.formatVnd(sum)})",
                            )
                        }
                    },
                    onDismissResult = scanViewModel::dismissPendingResult,
                    onAddManual = mainViewModel::openAddTransaction,
                    onShowMessage = mainViewModel::emitMessage,
                    onClearError = scanViewModel::clearError,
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
                    debtState = debtState,
                    preferences = preferences,
                    syncState = syncState,
                    edgeNlpStatus = edgeNlpStatus,
                    slmStatus = slmStatus,
                    isImportingSlm = isImportingSlm,
                    personalNlpRules = personalNlpRules,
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
                    onAddPersonalNlpRule = mainViewModel::learnManualNlpRule,
                    onDeletePersonalNlpRule = mainViewModel::deletePersonalNlpRule,
                    onClearPersonalNlpRules = mainViewModel::clearPersonalNlpRules,
                    onImportSlmUri = mainViewModel::importSlmModel,
                    onRemoveSlmModel = mainViewModel::removeSlmModel,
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
                    onAskAiGoalAdvice = { prompt ->
                        navigateTo(FinMateTab.CHAT)
                        chatViewModel.sendMessage(prompt)
                    },
                    onSaveVietQrProfile = mainViewModel::saveVietQrProfile,
                    onSaveDebt = { d ->
                        ledgerViewModel.saveDebt(d) { mainViewModel.emitMessage("Đã lưu khoản nợ với ${d.personName}") }
                    },
                    onSettleDebt = { id, recordTx, walletId ->
                        ledgerViewModel.settleDebt(id, recordTx, walletId) {
                            mainViewModel.emitMessage(
                                if (recordTx) "Đã tất toán khoản nợ và cập nhật số dư ví" else "Đã đánh dấu tất toán khoản nợ",
                            )
                        }
                    },
                    onReopenDebt = { id ->
                        ledgerViewModel.reopenDebt(id) { mainViewModel.emitMessage("Đã mở lại khoản nợ") }
                    },
                    onDeleteDebt = { id ->
                        ledgerViewModel.deleteDebt(id) { mainViewModel.emitMessage("Đã xóa khoản nợ") }
                    },
                    onCreateSplitBill = { title, paidByMe, participants, myShare, logMine, cat, walletId ->
                        ledgerViewModel.createSplitBill(title, paidByMe, participants, myShare, logMine, cat, walletId) { count ->
                            mainViewModel.emitMessage("Đã tạo $count khoản nợ từ \"$title\"")
                        }
                    },
                    onSetThemeMode = mainViewModel::setThemeMode,
                    onSetChristmasMode = mainViewModel::setChristmasMode,
                    onSetSnowfallEnabled = mainViewModel::setSnowfallEnabled,
                    onApplyThemePreset = mainViewModel::applyThemePreset,
                    onSetDailyReminderEnabled = mainViewModel::setDailyReminderEnabled,
                    onSetDailyReminderTime = mainViewModel::setDailyReminderTime,
                    onSetBudgetAlertEnabled = mainViewModel::setBudgetAlertEnabled,
                    onSetRecurringAlertEnabled = mainViewModel::setRecurringAlertEnabled,
                    onSendTestNotification = mainViewModel::sendTestNotification,
                    onSetBankAutoLogEnabled = mainViewModel::setBankAutoLogEnabled,
                    onSimulateBankNotification = mainViewModel::simulateBankNotification,
                    onSetAiPersona = mainViewModel::setAiPersona,
                    onSetHideBalanceByDefault = mainViewModel::setHideBalanceByDefault,
                    onSetShowAiDebugBadge = mainViewModel::setShowAiDebugBadge,
                    onSeedSampleData = mainViewModel::seedSampleData,
                    onClearAllData = mainViewModel::clearAllData,
                    onExportPdfUri = { uri ->
                        mainViewModel.exportMonthlyPdf { context.contentResolver.openOutputStream(uri) }
                    },
                    onExportCsvUri = { uri ->
                        mainViewModel.exportCsv { context.contentResolver.openOutputStream(uri) }
                    },
                    onImportCsvUri = { uri ->
                        mainViewModel.importCsv { context.contentResolver.openInputStream(uri) }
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
            onLoadReceiptFile = { receiptUrl ->
                container.receiptImageStore.resolveLocalFile(receiptUrl) ?: run {
                    if (receiptUrl.startsWith("receipts/")) {
                        val bytes = container.supabaseClient.downloadReceiptImage(receiptUrl)
                        if (bytes != null) container.receiptImageStore.saveRemoteBytesToCache(receiptUrl, bytes) else null
                    } else {
                        null
                    }
                }
            },
        )
    }
}
