package com.example.pjmobile.di

import android.content.Context
import com.example.pjmobile.data.local.FinMateDatabase
import com.example.pjmobile.data.local.PreferencesManager
import com.example.pjmobile.data.remote.SupabaseClient
import com.example.pjmobile.data.repository.AdminRepository
import com.example.pjmobile.data.repository.AuthRepository
import com.example.pjmobile.data.repository.FinanceRepository
import com.example.pjmobile.data.sync.SyncEngine

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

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
        FinanceRepository(database, syncEngine)
    }
}
