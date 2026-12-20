package com.example.pjmobile.di

import android.content.Context
import com.example.pjmobile.ai.nlp.HybridNlpEngine
import com.example.pjmobile.ai.nlp.KeywordFallbackClassifier
import com.example.pjmobile.ai.nlp.PersonalNlpMemoryStore
import com.example.pjmobile.ai.nlp.TfliteIntentClassifier
import com.example.pjmobile.ai.ocr.ReceiptImageStore
import com.example.pjmobile.ai.ocr.ReceiptOcrEngine
import com.example.pjmobile.ai.slm.FinancialAdvisorOrchestrator
import com.example.pjmobile.ai.slm.LocalSlmEngine
import com.example.pjmobile.data.local.FinMateDatabase
import com.example.pjmobile.data.local.PreferencesManager
import com.example.pjmobile.data.remote.SupabaseClient
import com.example.pjmobile.data.repository.AdminRepository
import com.example.pjmobile.data.repository.AuthRepository
import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.data.sync.SyncEngine
import com.example.pjmobile.domain.usecase.BuildRagContextUseCase
import com.example.pjmobile.domain.usecase.ProcessChatInputUseCase
import com.example.pjmobile.domain.usecase.QueryFinancialSummaryUseCase
import com.example.pjmobile.domain.usecase.ScanReceiptUseCase
import com.example.pjmobile.notifications.BudgetAlertChecker
import com.example.pjmobile.widget.FinMateWidgetUpdater

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val database: FinMateDatabase by lazy { FinMateDatabase.getInstance(appContext) }
    val preferencesManager: PreferencesManager by lazy { PreferencesManager(appContext) }

    val supabaseClient: SupabaseClient by lazy {
        SupabaseClient(
            accessTokenProvider = { preferencesManager.getAccessToken() },
            onRefreshToken = { authRepository.tryRefreshToken() },
        )
    }

    val authRepository: AuthRepository by lazy {
        AuthRepository(supabaseClient, preferencesManager)
    }

    val adminRepository: AdminRepository by lazy {
        AdminRepository(supabaseClient)
    }

    val syncEngine: SyncEngine by lazy {
        SyncEngine(appContext, database, supabaseClient, preferencesManager)
    }

    val financeRepository: FinanceRepository by lazy {
        FinanceRepository(
            db = database,
            syncEngine = syncEngine,
            onTransactionSaved = { userId, tx ->
                BudgetAlertChecker.checkForTransaction(appContext, database, preferencesManager, userId, tx)
            },
            onBalanceChanged = {
                FinMateWidgetUpdater.requestUpdate(appContext)
            },
        )
    }

    val personalNlpMemoryStore: PersonalNlpMemoryStore by lazy {
        PersonalNlpMemoryStore(
            dao = database.nlpCorrectionDao(),
            onDataChanged = { uid -> syncEngine.scheduleBackgroundSync(uid) },
        )
    }

    val hybridNlpEngine: HybridNlpEngine by lazy {
        val fallback = KeywordFallbackClassifier()
        val tflite = TfliteIntentClassifier(appContext, fallback)
        HybridNlpEngine(
            tfliteClassifier = tflite,
            fallbackClassifier = fallback,
            personalMatchProvider = { text -> personalNlpMemoryStore.matchSynchronous(text) },
        )
    }

    val queryFinancialSummaryUseCase: QueryFinancialSummaryUseCase by lazy {
        QueryFinancialSummaryUseCase(financeRepository)
    }

    val buildRagContextUseCase: BuildRagContextUseCase by lazy {
        BuildRagContextUseCase(financeRepository)
    }

    val localSlmEngine: LocalSlmEngine by lazy {
        LocalSlmEngine(appContext, preferencesManager)
    }

    val financialAdvisorOrchestrator: FinancialAdvisorOrchestrator by lazy {
        FinancialAdvisorOrchestrator(
            buildRagContextUseCase = buildRagContextUseCase,
            localSlmEngine = localSlmEngine,
            personaProvider = { preferencesManager.state.value.aiPersona },
        )
    }

    val processChatInputUseCase: ProcessChatInputUseCase by lazy {
        ProcessChatInputUseCase(
            hybridNlpEngine = hybridNlpEngine,
            financeRepository = financeRepository,
            queryFinancialSummaryUseCase = queryFinancialSummaryUseCase,
            advisorOrchestrator = financialAdvisorOrchestrator,
            personaProvider = { preferencesManager.state.value.aiPersona },
        )
    }

    val receiptImageStore: ReceiptImageStore by lazy {
        ReceiptImageStore(appContext)
    }

    val receiptOcrEngine: ReceiptOcrEngine by lazy {
        ReceiptOcrEngine(appContext)
    }

    val scanReceiptUseCase: ScanReceiptUseCase by lazy {
        ScanReceiptUseCase(
            imageStore = receiptImageStore,
            ocrEngine = receiptOcrEngine,
            hybridNlpEngine = hybridNlpEngine,
        )
    }
}
