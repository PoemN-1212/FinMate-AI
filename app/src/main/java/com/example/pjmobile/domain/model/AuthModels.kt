package com.example.pjmobile.domain.model

data class User(
    val id: String,
    val fullName: String,
    val email: String,
    val role: UserRole = UserRole.USER,
    val status: AccountStatus = AccountStatus.ACTIVE,
    val lastLoginAt: Long = 0L,
    val createdAt: Long = 0L,
) {
    val isAdmin: Boolean get() = role == UserRole.ADMIN
    val isLocked: Boolean get() = status == AccountStatus.LOCKED

    val initials: String
        get() {
            val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.isEmpty() -> "FM"
                parts.size == 1 -> parts[0].take(2).uppercase()
                else -> "${parts.first().first()}${parts.last().first()}".uppercase()
            }
        }
}

sealed interface SessionState {
    data object Checking : SessionState
    data class Unauthenticated(val errorMessage: String? = null) : SessionState
    data class Authenticated(
        val user: User,
        val isOfflineSession: Boolean = false,
    ) : SessionState
}

data class SyncUiState(
    val isSyncing: Boolean = false,
    val pendingCount: Int = 0,
    val lastSyncedAt: Long? = null,
    val isOffline: Boolean = false,
    val lastError: String? = null,
)

data class AdminDashboardStats(
    val totalUsers: Int = 0,
    val activeUsers: Int = 0,
    val lockedUsers: Int = 0,
    val adminUsers: Int = 0,
    val newUsers7d: Int = 0,
    val totalTransactions: Long = 0L,
    val totalWallets: Long = 0L,
    val totalGoals: Long = 0L,
)

data class AdminUserSummary(
    val id: String,
    val fullName: String,
    val email: String,
    val role: UserRole,
    val status: AccountStatus,
    val lastLoginAt: Long,
    val createdAt: Long,
    val transactionCount: Long,
    val walletCount: Long,
)

data class AuditLogItem(
    val id: String,
    val actorEmail: String,
    val action: String,
    val targetInfo: String,
    val createdAt: Long,
)

enum class PasswordStrength(val label: String, val score: Float) {
    EMPTY("", 0f),
    WEAK("Yếu", 0.33f),
    MEDIUM("Trung bình", 0.66f),
    STRONG("Mạnh", 1f);

    companion object {
        fun evaluate(password: String): PasswordStrength {
            if (password.isEmpty()) return EMPTY
            if (password.length < 6) return WEAK
            var points = 1
            if (password.length >= 8) points++
            if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) points++
            if (password.any { it.isDigit() }) points++
            if (password.any { !it.isLetterOrDigit() }) points++
            return when {
                points >= 4 -> STRONG
                points >= 2 -> MEDIUM
                else -> WEAK
            }
        }
    }
}

object SecurityQuestions {
    val defaultList: List<String> = listOf(
        "Tên trường tiểu học đầu tiên của bạn là gì?",
        "Tên thú cưng đầu tiên của bạn là gì?",
        "Món ăn yêu thích nhất của bạn là gì?",
        "Tên thành phố nơi bạn sinh ra là gì?",
        "Biệt danh hồi nhỏ của bạn là gì?",
    )
}

object AuthValidator {
    private val emailRegex = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean = emailRegex.matches(email.trim())
}
