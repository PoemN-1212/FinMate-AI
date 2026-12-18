package com.example.pjmobile.data.repository

import com.example.pjmobile.data.local.PreferencesManager
import com.example.pjmobile.data.remote.SupabaseClient
import com.example.pjmobile.data.remote.SupabaseException
import com.example.pjmobile.domain.model.AccountStatus
import com.example.pjmobile.domain.model.SessionState
import com.example.pjmobile.domain.model.User
import com.example.pjmobile.domain.model.UserRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AuthRepository(
    private val supabase: SupabaseClient,
    private val prefs: PreferencesManager,
) {
    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Checking)
    val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    val currentUser: User?
        get() = (_sessionState.value as? SessionState.Authenticated)?.user

    suspend fun tryRefreshToken(): Boolean {
        val refresh = prefs.getRefreshToken() ?: return false
        return try {
            val res = supabase.refreshSession(refresh)
            val newAccess = res.accessToken ?: return false
            val newRefresh = res.refreshToken ?: refresh
            val cached = prefs.getCachedUser() ?: return false
            prefs.saveSession(newAccess, newRefresh, cached, prefs.state.value.rememberMe)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun restoreSession() {
        val cachedUser = prefs.getCachedUser()
        val refresh = prefs.getRefreshToken()
        val access = prefs.getAccessToken()

        if (cachedUser == null || access.isNullOrBlank()) {
            _sessionState.value = SessionState.Unauthenticated()
            return
        }

        _sessionState.value = SessionState.Checking
        try {
            var activeToken = access
            if (!refresh.isNullOrBlank()) {
                val refreshed = supabase.refreshSession(refresh)
                if (!refreshed.accessToken.isNullOrBlank()) {
                    activeToken = refreshed.accessToken
                    prefs.saveSession(
                        accessToken = activeToken,
                        refreshToken = refreshed.refreshToken ?: refresh,
                        user = cachedUser,
                        rememberMe = true,
                    )
                }
            }
            val remoteProfile = supabase.fetchProfile(cachedUser.id, explicitToken = activeToken)?.toDomain()
                ?: cachedUser
            if (remoteProfile.isLocked) {
                supabase.signOut()
                prefs.clearSession()
                _sessionState.value = SessionState.Unauthenticated(
                    "Tài khoản của bạn đã bị Quản trị viên khóa. Liên hệ Admin để được mở khóa.",
                )
                return
            }
            prefs.updateCachedUser(remoteProfile)
            _sessionState.value = SessionState.Authenticated(remoteProfile, isOfflineSession = false)
        } catch (e: SupabaseException) {
            if (e.isNetworkError) {
                // Offline-First: allow entering the app with cached session and Room SQLite data!
                _sessionState.value = SessionState.Authenticated(cachedUser, isOfflineSession = true)
            } else if (e.isUnauthorized) {
                prefs.clearSession()
                _sessionState.value = SessionState.Unauthenticated("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.")
            } else {
                // E.g. schema not yet run — still allow cached user or show error
                _sessionState.value = SessionState.Authenticated(cachedUser, isOfflineSession = true)
            }
        }
    }

    suspend fun login(email: String, password: String, rememberMe: Boolean): User {
        val res = supabase.signInWithPassword(email.trim(), password)
        val token = res.accessToken ?: throw SupabaseException("Supabase không trả về access token.")
        val refresh = res.refreshToken.orEmpty()
        val uid = res.user?.id?.takeIf { it.isNotBlank() }
            ?: throw SupabaseException("Không đọc được mã người dùng.")

        val fallbackUser = User(
            id = uid,
            fullName = (res.user.userMetadata?.get("full_name") as? String)?.takeIf { it.isNotBlank() }
                ?: email.substringBefore("@"),
            email = res.user.email ?: email.trim().lowercase(),
            role = UserRole.USER,
            status = AccountStatus.ACTIVE,
            lastLoginAt = System.currentTimeMillis(),
            createdAt = System.currentTimeMillis(),
        )
        val profile = runCatching { supabase.fetchProfile(uid, explicitToken = token)?.toDomain() }
            .getOrNull() ?: fallbackUser

        if (profile.isLocked) {
            prefs.clearSession()
            throw SupabaseException("Tài khoản của bạn đã bị Quản trị viên khóa.", statusCode = 403)
        }

        prefs.saveSession(token, refresh, profile, rememberMe)
        val now = System.currentTimeMillis()
        runCatching { supabase.updateProfile(uid, mapOf("last_login_at" to now, "updated_at" to now)) }
        supabase.insertAuditLog(uid, profile.email, "LOGIN", "Đăng nhập ứng dụng Android")

        val updated = profile.copy(lastLoginAt = now)
        prefs.updateCachedUser(updated)
        _sessionState.value = SessionState.Authenticated(updated, isOfflineSession = false)
        return updated
    }

    suspend fun register(
        fullName: String,
        email: String,
        password: String,
        securityQuestion: String,
        securityAnswer: String,
        rememberMe: Boolean,
    ): User {
        val cleanName = fullName.trim()
        val cleanEmail = email.trim().lowercase()
        val res = supabase.signUp(cleanEmail, password, cleanName)
        val token = res.accessToken
        if (token.isNullOrBlank()) {
            throw SupabaseException(
                "Đăng ký thành công nhưng Supabase đang yêu cầu xác nhận email. Hãy tắt 'Confirm email' trong Authentication → Providers → Email rồi đăng nhập.",
            )
        }
        val refresh = res.refreshToken.orEmpty()
        val uid = res.user?.id?.takeIf { it.isNotBlank() }
            ?: throw SupabaseException("Không đọc được mã người dùng mới.")

        // Save bcrypt-hashed security question in private.user_security
        runCatching {
            supabase.setSecurityQuestion(securityQuestion, securityAnswer.trim(), explicitToken = token)
        }

        val now = System.currentTimeMillis()
        val fallbackUser = User(
            id = uid,
            fullName = cleanName,
            email = cleanEmail,
            role = UserRole.USER,
            status = AccountStatus.ACTIVE,
            lastLoginAt = now,
            createdAt = now,
        )
        val profile = runCatching { supabase.fetchProfile(uid, explicitToken = token)?.toDomain() }
            .getOrNull() ?: fallbackUser

        prefs.saveSession(token, refresh, profile, rememberMe)
        supabase.insertAuditLog(uid, profile.email, "REGISTER", "Đăng ký tài khoản mới")
        _sessionState.value = SessionState.Authenticated(profile, isOfflineSession = false)
        return profile
    }

    suspend fun demoLogin(rememberMe: Boolean): User {
        val demoEmail = "demo@finmate.app"
        val demoPass = "Demo@1234"
        return try {
            login(demoEmail, demoPass, rememberMe)
        } catch (e: SupabaseException) {
            if (e.isNetworkError) throw e
            // Account doesn't exist yet -> create it cleanly
            register(
                fullName = "Nguyễn Minh Anh",
                email = demoEmail,
                password = demoPass,
                securityQuestion = "Món ăn yêu thích nhất của bạn là gì?",
                securityAnswer = "bún bò huế",
                rememberMe = rememberMe,
            )
        }
    }

    suspend fun refreshProfile(): User? {
        val current = currentUser ?: return null
        val remote = supabase.fetchProfile(current.id)?.toDomain() ?: return current
        if (remote.isLocked) {
            logout()
            _sessionState.value = SessionState.Unauthenticated("Tài khoản đã bị Quản trị viên khóa.")
            return null
        }
        prefs.updateCachedUser(remote)
        _sessionState.value = SessionState.Authenticated(remote, isOfflineSession = false)
        return remote
    }

    suspend fun promoteFirstAdminIfNone(): Boolean {
        val promoted = supabase.promoteFirstAdminIfNone()
        if (promoted) {
            refreshProfile()
        }
        return promoted
    }

    suspend fun updateFullName(newName: String): User {
        val current = currentUser ?: throw SupabaseException("Chưa đăng nhập.", statusCode = 401)
        val clean = newName.trim()
        val now = System.currentTimeMillis()
        supabase.updateProfile(current.id, mapOf("full_name" to clean, "updated_at" to now))
        val updated = current.copy(fullName = clean)
        prefs.updateCachedUser(updated)
        _sessionState.value = SessionState.Authenticated(updated, isOfflineSession = false)
        return updated
    }

    suspend fun changePassword(currentPassword: String, newPassword: String) {
        val current = currentUser ?: throw SupabaseException("Chưa đăng nhập.", statusCode = 401)
        // Verify current password first via signInWithPassword
        supabase.signInWithPassword(current.email, currentPassword)
        supabase.updateAuthPassword(newPassword)
        supabase.insertAuditLog(current.id, current.email, "CHANGE_PASSWORD", "Người dùng tự đổi mật khẩu")
    }

    suspend fun fetchSecurityQuestion(email: String): String =
        supabase.getSecurityQuestion(email.trim().lowercase())

    suspend fun resetPassword(email: String, answer: String, newPassword: String) {
        supabase.resetPasswordWithSecurityAnswer(email.trim().lowercase(), answer.trim(), newPassword)
    }

    suspend fun logout() {
        val current = currentUser
        if (current != null) {
            supabase.insertAuditLog(current.id, current.email, "LOGOUT", "Đăng xuất")
        }
        supabase.signOut()
        prefs.clearSession()
        _sessionState.value = SessionState.Unauthenticated()
    }

    fun expireSession(message: String) {
        prefs.clearSession()
        _sessionState.value = SessionState.Unauthenticated(message)
    }

    fun clearUnauthenticatedError() {
        if (_sessionState.value is SessionState.Unauthenticated) {
            _sessionState.value = SessionState.Unauthenticated(null)
        }
    }
}
