package com.example.pjmobile.data.repository

import com.example.pjmobile.data.remote.SupabaseClient
import com.example.pjmobile.domain.model.AccountStatus
import com.example.pjmobile.domain.model.AdminDashboardStats
import com.example.pjmobile.domain.model.AdminUserSummary
import com.example.pjmobile.domain.model.AuditLogItem
import com.example.pjmobile.domain.model.UserRole

class AdminRepository(
    private val supabase: SupabaseClient,
) {
    suspend fun fetchStats(): AdminDashboardStats = supabase.adminGetStats().toDomain()

    suspend fun listUsers(): List<AdminUserSummary> = supabase.adminListUsers().map { it.toDomain() }

    suspend fun setUserStatus(targetUserId: String, status: AccountStatus) {
        supabase.adminSetUserStatus(targetUserId, status.name)
    }

    suspend fun setUserRole(targetUserId: String, role: UserRole) {
        supabase.adminSetUserRole(targetUserId, role.name)
    }

    suspend fun fetchAuditLogs(limit: Int = 50): List<AuditLogItem> =
        supabase.adminFetchAuditLogs(limit).map { it.toDomain() }
}
