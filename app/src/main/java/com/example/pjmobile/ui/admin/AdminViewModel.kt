package com.example.pjmobile.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.pjmobile.data.remote.SupabaseException
import com.example.pjmobile.data.repository.AdminRepository
import com.example.pjmobile.di.AppContainer
import com.example.pjmobile.domain.model.AccountStatus
import com.example.pjmobile.domain.model.AdminDashboardStats
import com.example.pjmobile.domain.model.AdminUserSummary
import com.example.pjmobile.domain.model.AuditLogItem
import com.example.pjmobile.domain.model.UserRole
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AdminUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val stats: AdminDashboardStats = AdminDashboardStats(),
    val users: List<AdminUserSummary> = emptyList(),
    val auditLogs: List<AuditLogItem> = emptyList(),
    val searchQuery: String = "",
    val filterRole: UserRole? = null,
    val filterStatus: AccountStatus? = null,
) {
    val filteredUsers: List<AdminUserSummary>
        get() {
            val q = searchQuery.trim().lowercase()
            return users.filter { u ->
                (q.isEmpty() || u.fullName.lowercase().contains(q) || u.email.lowercase().contains(q)) &&
                    (filterRole == null || u.role == filterRole) &&
                    (filterStatus == null || u.status == filterStatus)
            }
        }
}

class AdminViewModel(
    private val adminRepository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                coroutineScope {
                    val statsDeferred = async { adminRepository.fetchStats() }
                    val usersDeferred = async { adminRepository.listUsers() }
                    val logsDeferred = async { adminRepository.fetchAuditLogs(60) }
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        stats = statsDeferred.await(),
                        users = usersDeferred.await(),
                        auditLogs = logsDeferred.await(),
                    )
                }
            } catch (e: SupabaseException) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
            }
        }
    }

    fun updateSearch(q: String) {
        _uiState.value = _uiState.value.copy(searchQuery = q)
    }

    fun toggleRoleFilter(role: UserRole?) {
        _uiState.value = _uiState.value.copy(
            filterRole = if (_uiState.value.filterRole == role) null else role,
        )
    }

    fun toggleStatusFilter(status: AccountStatus?) {
        _uiState.value = _uiState.value.copy(
            filterStatus = if (_uiState.value.filterStatus == status) null else status,
        )
    }

    fun setUserStatus(targetId: String, status: AccountStatus, onResult: (String) -> Unit) {
        viewModelScope.launch {
            try {
                adminRepository.setUserStatus(targetId, status)
                onResult(if (status == AccountStatus.LOCKED) "Đã khóa tài khoản & thu hồi phiên" else "Đã mở khóa tài khoản")
                refresh()
            } catch (e: SupabaseException) {
                onResult(e.message)
            }
        }
    }

    fun setUserRole(targetId: String, role: UserRole, onResult: (String) -> Unit) {
        viewModelScope.launch {
            try {
                adminRepository.setUserRole(targetId, role)
                onResult("Đã chuyển vai trò sang ${role.displayName}")
                refresh()
            } catch (e: SupabaseException) {
                onResult(e.message)
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AdminViewModel(adminRepository = container.adminRepository)
            }
        }
    }
}
