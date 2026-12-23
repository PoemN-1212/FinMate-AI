package com.example.pjmobile.data.local

import android.content.Context
import com.example.pjmobile.domain.model.AccountStatus
import com.example.pjmobile.domain.model.AiPersona
import com.example.pjmobile.domain.model.User
import com.example.pjmobile.domain.model.UserRole
import com.example.pjmobile.domain.security.PinHasher
import com.example.pjmobile.ui.theme.AppThemeMode
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WalletBankInfo(
    @SerializedName("bank_bin") val bankBin: String = "970436",
    @SerializedName("account_number") val accountNumber: String = "",
    @SerializedName("account_name") val accountName: String = "",
)

data class AppPreferences(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val hideBalance: Boolean = false,
    val hideBalanceByDefault: Boolean = false,
    val showAiDebugBadge: Boolean = true,
    val slmModelPath: String? = null,
    val savedEmail: String = "",
    val rememberMe: Boolean = true,
    val pinLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val christmasMode: Boolean = true,
    val snowfallEnabled: Boolean = true,
    val dailyReminderEnabled: Boolean = true,
    val dailyReminderHour: Int = 20,
    val dailyReminderMinute: Int = 30,
    val budgetAlertEnabled: Boolean = true,
    val recurringAlertEnabled: Boolean = true,
    val bankAutoLogEnabled: Boolean = true,
    val aiPersona: AiPersona = AiPersona.EXPERT,
    val vietQrBankBin: String = "970436", // Legacy default fallback
    val vietQrAccountNumber: String = "",
    val vietQrAccountName: String = "",
    val walletBankProfiles: Map<String, WalletBankInfo> = emptyMap(),
)

private data class CachedUserRecord(
    val id: String,
    val fullName: String,
    val email: String,
    val role: String,
    val status: String,
    val lastLoginAt: Long,
    val createdAt: Long,
)

class PreferencesManager(
    context: Context,
    private val gson: Gson = Gson(),
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var inMemoryAccessToken: String? = prefs.getString(KEY_ACCESS_TOKEN, null)

    @Volatile
    private var inMemoryRefreshToken: String? = prefs.getString(KEY_REFRESH_TOKEN, null)

    @Volatile
    private var inMemoryUser: User? = readCachedUser()

    private val _state = MutableStateFlow(loadInitial())
    val state: StateFlow<AppPreferences> = _state.asStateFlow()

    private fun loadInitial(): AppPreferences {
        val hideDefault = prefs.getBoolean(KEY_HIDE_DEFAULT, false)
        return AppPreferences(
            themeMode = AppThemeMode.fromName(prefs.getString(KEY_THEME, AppThemeMode.SYSTEM.name)),
            hideBalance = hideDefault,
            hideBalanceByDefault = hideDefault,
            showAiDebugBadge = prefs.getBoolean(KEY_AI_DEBUG, true),
            slmModelPath = prefs.getString(KEY_SLM_PATH, null),
            savedEmail = prefs.getString(KEY_SAVED_EMAIL, "") ?: "",
            rememberMe = prefs.getBoolean(KEY_REMEMBER_ME, true),
            pinLockEnabled = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank(),
            biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC, false),
            christmasMode = prefs.getBoolean(KEY_CHRISTMAS_MODE, true),
            snowfallEnabled = prefs.getBoolean(KEY_SNOWFALL_ENABLED, true),
            dailyReminderEnabled = prefs.getBoolean(KEY_DAILY_REMINDER_ENABLED, true),
            dailyReminderHour = prefs.getInt(KEY_DAILY_REMINDER_HOUR, 20),
            dailyReminderMinute = prefs.getInt(KEY_DAILY_REMINDER_MINUTE, 30),
            budgetAlertEnabled = prefs.getBoolean(KEY_BUDGET_ALERT_ENABLED, true),
            recurringAlertEnabled = prefs.getBoolean(KEY_RECURRING_ALERT_ENABLED, true),
            bankAutoLogEnabled = prefs.getBoolean(KEY_BANK_AUTOLOG_ENABLED, true),
            aiPersona = AiPersona.fromCode(prefs.getString(KEY_AI_PERSONA, AiPersona.EXPERT.name)),
            vietQrBankBin = prefs.getString(KEY_VIETQR_BIN, "970436") ?: "970436",
            vietQrAccountNumber = prefs.getString(KEY_VIETQR_ACCOUNT, "") ?: "",
            vietQrAccountName = prefs.getString(KEY_VIETQR_NAME, "") ?: "",
            walletBankProfiles = readWalletBankProfiles(),
        )
    }

    fun getAccessToken(): String? = inMemoryAccessToken
    fun getRefreshToken(): String? = inMemoryRefreshToken
    fun getCachedUser(): User? = inMemoryUser

    fun saveSession(
        accessToken: String,
        refreshToken: String,
        user: User,
        rememberMe: Boolean,
    ) {
        inMemoryAccessToken = accessToken
        inMemoryRefreshToken = refreshToken
        inMemoryUser = user

        val record = CachedUserRecord(
            id = user.id,
            fullName = user.fullName,
            email = user.email,
            role = user.role.name,
            status = user.status.name,
            lastLoginAt = user.lastLoginAt,
            createdAt = user.createdAt,
        )
        val editor = prefs.edit()
            .putString(KEY_SAVED_EMAIL, user.email)
            .putBoolean(KEY_REMEMBER_ME, rememberMe)
        if (rememberMe) {
            editor
                .putString(KEY_ACCESS_TOKEN, accessToken)
                .putString(KEY_REFRESH_TOKEN, refreshToken)
                .putString(KEY_CACHED_USER, gson.toJson(record))
        } else {
            editor
                .remove(KEY_ACCESS_TOKEN)
                .remove(KEY_REFRESH_TOKEN)
                .remove(KEY_CACHED_USER)
        }
        editor.apply()
        _state.value = _state.value.copy(
            savedEmail = user.email,
            rememberMe = rememberMe,
        )
    }

    fun updateCachedUser(user: User) {
        inMemoryUser = user
        if (prefs.getBoolean(KEY_REMEMBER_ME, true) && !prefs.getString(KEY_ACCESS_TOKEN, null).isNullOrBlank()) {
            val record = CachedUserRecord(
                id = user.id,
                fullName = user.fullName,
                email = user.email,
                role = user.role.name,
                status = user.status.name,
                lastLoginAt = user.lastLoginAt,
                createdAt = user.createdAt,
            )
            prefs.edit().putString(KEY_CACHED_USER, gson.toJson(record)).apply()
        }
    }

    fun clearSession() {
        inMemoryAccessToken = null
        inMemoryRefreshToken = null
        inMemoryUser = null
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_CACHED_USER)
            .apply()
    }

    fun getLastSyncAt(userId: String): Long = prefs.getLong("last_sync_$userId", 0L)

    fun setLastSyncAt(userId: String, timestampMs: Long) {
        prefs.edit().putLong("last_sync_$userId", timestampMs).apply()
    }

    fun setPin(pin: String) {
        val hashed = PinHasher.hashPin(pin)
        prefs.edit().putString(KEY_PIN_HASH, hashed).apply()
        _state.value = _state.value.copy(pinLockEnabled = true)
    }

    fun verifyPin(pin: String): Boolean {
        val stored = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return PinHasher.verifyPin(pin, stored)
    }

    fun clearPin() {
        prefs.edit().remove(KEY_PIN_HASH).putBoolean(KEY_BIOMETRIC, false).apply()
        _state.value = _state.value.copy(pinLockEnabled = false, biometricEnabled = false)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
        _state.value = _state.value.copy(biometricEnabled = enabled)
    }

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _state.value = _state.value.copy(themeMode = mode)
    }

    fun setChristmasMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CHRISTMAS_MODE, enabled).apply()
        _state.value = _state.value.copy(christmasMode = enabled)
    }

    fun setSnowfallEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SNOWFALL_ENABLED, enabled).apply()
        _state.value = _state.value.copy(snowfallEnabled = enabled)
    }

    fun applyThemePreset(themeMode: AppThemeMode, christmasMode: Boolean, snowfallEnabled: Boolean) {
        prefs.edit()
            .putString(KEY_THEME, themeMode.name)
            .putBoolean(KEY_CHRISTMAS_MODE, christmasMode)
            .putBoolean(KEY_SNOWFALL_ENABLED, snowfallEnabled)
            .apply()
        _state.value = _state.value.copy(
            themeMode = themeMode,
            christmasMode = christmasMode,
            snowfallEnabled = snowfallEnabled,
        )
    }

    fun setDailyReminderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DAILY_REMINDER_ENABLED, enabled).apply()
        _state.value = _state.value.copy(dailyReminderEnabled = enabled)
    }

    fun setDailyReminderTime(hour: Int, minute: Int) {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        prefs.edit()
            .putInt(KEY_DAILY_REMINDER_HOUR, h)
            .putInt(KEY_DAILY_REMINDER_MINUTE, m)
            .apply()
        _state.value = _state.value.copy(dailyReminderHour = h, dailyReminderMinute = m)
    }

    fun setBudgetAlertEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BUDGET_ALERT_ENABLED, enabled).apply()
        _state.value = _state.value.copy(budgetAlertEnabled = enabled)
    }

    fun setRecurringAlertEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RECURRING_ALERT_ENABLED, enabled).apply()
        _state.value = _state.value.copy(recurringAlertEnabled = enabled)
    }

    fun setBankAutoLogEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BANK_AUTOLOG_ENABLED, enabled).apply()
        _state.value = _state.value.copy(bankAutoLogEnabled = enabled)
    }

    fun setAiPersona(persona: AiPersona) {
        prefs.edit().putString(KEY_AI_PERSONA, persona.name).apply()
        _state.value = _state.value.copy(aiPersona = persona)
    }

    fun saveVietQrProfile(bankBin: String, accountNumber: String, accountName: String) {
        val cleanBin = bankBin.filter { it.isDigit() }.take(6).ifBlank { "970436" }
        val cleanAcc = accountNumber.trim().replace(" ", "").take(32)
        val cleanName = accountName.trim().uppercase().take(40)
        prefs.edit()
            .putString(KEY_VIETQR_BIN, cleanBin)
            .putString(KEY_VIETQR_ACCOUNT, cleanAcc)
            .putString(KEY_VIETQR_NAME, cleanName)
            .apply()
        _state.value = _state.value.copy(
            vietQrBankBin = cleanBin,
            vietQrAccountNumber = cleanAcc,
            vietQrAccountName = cleanName,
        )
    }

    /**
     * Privacy-First local VietQR binding per Bank Wallet (stored strictly on-device, never pushed to Cloud).
     */
    fun saveWalletBankProfile(
        walletId: String,
        bankBin: String,
        accountNumber: String,
        accountName: String,
    ) {
        val cleanAcc = accountNumber.trim().replace(" ", "").take(32)
        if (cleanAcc.isBlank()) {
            removeWalletBankProfile(walletId)
            return
        }
        val cleanBin = bankBin.filter { it.isDigit() }.take(6).ifBlank { "970436" }
        val cleanName = accountName.trim().uppercase().take(40)
        val updated = _state.value.walletBankProfiles.toMutableMap()
        updated[walletId] = WalletBankInfo(
            bankBin = cleanBin,
            accountNumber = cleanAcc,
            accountName = cleanName,
        )
        prefs.edit()
            .putString(KEY_WALLET_BANK_PROFILES, gson.toJson(updated))
            .putString(KEY_VIETQR_BIN, cleanBin)
            .putString(KEY_VIETQR_ACCOUNT, cleanAcc)
            .putString(KEY_VIETQR_NAME, cleanName)
            .apply()
        _state.value = _state.value.copy(
            walletBankProfiles = updated.toMap(),
            vietQrBankBin = cleanBin,
            vietQrAccountNumber = cleanAcc,
            vietQrAccountName = cleanName,
        )
    }

    fun removeWalletBankProfile(walletId: String) {
        val current = _state.value.walletBankProfiles
        if (!current.containsKey(walletId)) return
        val updated = current.toMutableMap().apply { remove(walletId) }
        prefs.edit()
            .putString(KEY_WALLET_BANK_PROFILES, gson.toJson(updated))
            .apply()
        _state.value = _state.value.copy(walletBankProfiles = updated.toMap())
    }

    private fun readWalletBankProfiles(): Map<String, WalletBankInfo> {
        val raw = prefs.getString(KEY_WALLET_BANK_PROFILES, null) ?: return emptyMap()
        return runCatching {
            val type = object : TypeToken<Map<String, WalletBankInfo>>() {}.type
            gson.fromJson<Map<String, WalletBankInfo>>(raw, type)
                ?.filterValues { it.accountNumber.isNotBlank() }
                ?: emptyMap()
        }.getOrDefault(emptyMap())
    }

    fun hasFiredAlertKey(alertKey: String): Boolean =
        prefs.getBoolean("alert_fired_$alertKey", false)

    fun markAlertKeyFired(alertKey: String) {
        prefs.edit().putBoolean("alert_fired_$alertKey", true).apply()
    }

    fun toggleHideBalance() {
        _state.value = _state.value.copy(hideBalance = !_state.value.hideBalance)
    }

    fun setHideBalanceByDefault(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_DEFAULT, enabled).apply()
        _state.value = _state.value.copy(
            hideBalanceByDefault = enabled,
            hideBalance = enabled,
        )
    }

    fun setShowAiDebugBadge(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_DEBUG, enabled).apply()
        _state.value = _state.value.copy(showAiDebugBadge = enabled)
    }

    fun setSlmModelPath(path: String?) {
        prefs.edit().putString(KEY_SLM_PATH, path).apply()
        _state.value = _state.value.copy(slmModelPath = path)
    }

    private fun readCachedUser(): User? {
        val raw = prefs.getString(KEY_CACHED_USER, null) ?: return null
        val rec = runCatching { gson.fromJson(raw, CachedUserRecord::class.java) }.getOrNull() ?: return null
        return User(
            id = rec.id,
            fullName = rec.fullName,
            email = rec.email,
            role = UserRole.fromCode(rec.role),
            status = AccountStatus.fromCode(rec.status),
            lastLoginAt = rec.lastLoginAt,
            createdAt = rec.createdAt,
        )
    }

    companion object {
        private const val PREFS_NAME = "finmate_supabase_prefs"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_HIDE_DEFAULT = "hide_balance_default"
        private const val KEY_AI_DEBUG = "show_ai_debug_badge"
        private const val KEY_SLM_PATH = "slm_model_path"
        private const val KEY_ACCESS_TOKEN = "sb_access_token"
        private const val KEY_REFRESH_TOKEN = "sb_refresh_token"
        private const val KEY_CACHED_USER = "sb_cached_user"
        private const val KEY_SAVED_EMAIL = "saved_email"
        private const val KEY_REMEMBER_ME = "remember_me"
        private const val KEY_PIN_HASH = "app_pin_hash"
        private const val KEY_BIOMETRIC = "app_biometric_enabled"
        private const val KEY_CHRISTMAS_MODE = "christmas_mode"
        private const val KEY_SNOWFALL_ENABLED = "snowfall_enabled"
        private const val KEY_DAILY_REMINDER_ENABLED = "daily_reminder_enabled"
        private const val KEY_DAILY_REMINDER_HOUR = "daily_reminder_hour"
        private const val KEY_DAILY_REMINDER_MINUTE = "daily_reminder_minute"
        private const val KEY_BUDGET_ALERT_ENABLED = "budget_alert_enabled"
        private const val KEY_RECURRING_ALERT_ENABLED = "recurring_alert_enabled"
        private const val KEY_BANK_AUTOLOG_ENABLED = "bank_autolog_enabled"
        private const val KEY_AI_PERSONA = "ai_persona"
        private const val KEY_VIETQR_BIN = "vietqr_bank_bin"
        private const val KEY_VIETQR_ACCOUNT = "vietqr_account_number"
        private const val KEY_VIETQR_NAME = "vietqr_account_name"
        private const val KEY_WALLET_BANK_PROFILES = "wallet_bank_profiles_json"
    }
}
