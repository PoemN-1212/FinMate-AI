package com.example.pjmobile

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.pjmobile.ui.MainViewModel
import com.example.pjmobile.ui.components.SnowfallOverlay
import com.example.pjmobile.ui.navigation.FinMateApp
import com.example.pjmobile.ui.theme.AppThemeMode
import com.example.pjmobile.ui.theme.FinMateTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : FragmentActivity() {

    private val pendingStartTab = MutableStateFlow<String?>(null)
    private val pendingSharedImageUri = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        captureIntentRoute(intent)
        val container = (application as FinMateApplication).container
        setContent {
            val mainViewModel: MainViewModel = viewModel(factory = MainViewModel.factory(container))
            val prefs by mainViewModel.preferences.collectAsStateWithLifecycle()
            val requestedTab by pendingStartTab.collectAsStateWithLifecycle()
            val sharedImageUri by pendingSharedImageUri.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (prefs.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            LaunchedEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            FinMateTheme(
                themeMode = prefs.themeMode,
                christmasMode = prefs.christmasMode,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    FinMateApp(
                        container = container,
                        mainViewModel = mainViewModel,
                        requestedTabRoute = requestedTab,
                        onConsumeRequestedTab = { pendingStartTab.value = null },
                        sharedImageUri = sharedImageUri,
                        onConsumeSharedImage = { pendingSharedImageUri.value = null },
                    )
                    SnowfallOverlay(enabled = prefs.christmasMode && prefs.snowfallEnabled)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIntentRoute(intent)
    }

    private fun captureIntentRoute(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (streamUri != null) {
                pendingSharedImageUri.value = streamUri
                pendingStartTab.value = TAB_SCAN
                return
            }
        }
        val tab = intent.getStringExtra(EXTRA_START_TAB)?.takeIf { it.isNotBlank() }
        if (tab != null) {
            pendingStartTab.value = tab
        }
    }

    companion object {
        const val EXTRA_START_TAB = "extra_start_tab"
        const val TAB_DASHBOARD = "dashboard"
        const val TAB_CHAT = "chat"
        const val TAB_SCAN = "scan"
        const val TAB_LEDGER = "ledger"
    }
}
