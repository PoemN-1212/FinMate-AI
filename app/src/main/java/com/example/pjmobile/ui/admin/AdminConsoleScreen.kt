package com.example.pjmobile.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pjmobile.domain.model.AccountStatus
import com.example.pjmobile.domain.model.AdminUserSummary
import com.example.pjmobile.domain.model.UserRole
import com.example.pjmobile.domain.util.DateTimeUtils
import com.example.pjmobile.ui.components.EmptyStateView
import com.example.pjmobile.ui.components.FinMateCard
import com.example.pjmobile.ui.theme.FinMateThemeDefaults

private enum class AdminTab(val label: String) {
    OVERVIEW("Tổng quan"),
    USERS("Người dùng"),
    LOGS("Audit Log"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminConsoleScreen(
    currentAdminId: String,
    adminViewModel: AdminViewModel,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by adminViewModel.uiState.collectAsStateWithLifecycle()
    val ext = FinMateThemeDefaults.colors
    var tab by rememberSaveable { mutableStateOf(AdminTab.OVERVIEW) }

    LaunchedEffect(Unit) {
        adminViewModel.refresh()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Admin Console",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = "Quản trị RBAC & Nhật ký Supabase",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = adminViewModel::refresh, enabled = !state.isLoading) {
                if (state.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Làm mới")
                }
            }
        }

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            AdminTab.entries.forEachIndexed { idx, item ->
                SegmentedButton(
                    selected = tab == item,
                    onClick = { tab = item },
                    shape = SegmentedButtonDefaults.itemShape(idx, AdminTab.entries.size),
                ) {
                    Text(item.label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            Surface(
                color = ext.expenseContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = state.errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.expense,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        when (tab) {
            AdminTab.OVERVIEW -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard("Tổng tài khoản", "${state.stats.totalUsers}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        KpiCard("Đang hoạt động", "${state.stats.activeUsers}", ext.income, Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard("Đang bị khóa", "${state.stats.lockedUsers}", ext.expense, Modifier.weight(1f))
                        KpiCard("Mới 7 ngày", "+${state.stats.newUsers7d}", ext.aiAccent, Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard("Tổng giao dịch", "${state.stats.totalTransactions}", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                        KpiCard("Ví · Mục tiêu", "${state.stats.totalWallets} · ${state.stats.totalGoals}", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                    }
                }
                item {
                    FinMateCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Security, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Nguyên tắc Bảo vệ Quyền riêng tư", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Admin chỉ xem được thống kê tổng hợp (số lượng giao dịch, trạng thái tài khoản, nhật ký bảo mật) và không đọc nội dung ghi chú cá nhân của người dùng theo đúng chính sách RLS trên PostgreSQL.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            AdminTab.USERS -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = adminViewModel::updateSearch,
                        placeholder = { Text("Tìm theo tên hoặc email...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = state.filterRole == UserRole.ADMIN,
                            onClick = { adminViewModel.toggleRoleFilter(UserRole.ADMIN) },
                            label = { Text("Admin") },
                        )
                        FilterChip(
                            selected = state.filterRole == UserRole.USER,
                            onClick = { adminViewModel.toggleRoleFilter(UserRole.USER) },
                            label = { Text("User") },
                        )
                        FilterChip(
                            selected = state.filterStatus == AccountStatus.ACTIVE,
                            onClick = { adminViewModel.toggleStatusFilter(AccountStatus.ACTIVE) },
                            label = { Text("Hoạt động") },
                        )
                        FilterChip(
                            selected = state.filterStatus == AccountStatus.LOCKED,
                            onClick = { adminViewModel.toggleStatusFilter(AccountStatus.LOCKED) },
                            label = { Text("Đã khóa") },
                        )
                    }
                }
                items(state.filteredUsers, key = { it.id }) { u ->
                    AdminUserCard(
                        user = u,
                        isSelf = u.id == currentAdminId,
                        onToggleLock = {
                            val next = if (u.status == AccountStatus.ACTIVE) AccountStatus.LOCKED else AccountStatus.ACTIVE
                            adminViewModel.setUserStatus(u.id, next, onShowMessage)
                        },
                        onToggleRole = {
                            val next = if (u.role == UserRole.ADMIN) UserRole.USER else UserRole.ADMIN
                            adminViewModel.setUserRole(u.id, next, onShowMessage)
                        },
                    )
                }
            }

            AdminTab.LOGS -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.auditLogs.isEmpty()) {
                    item {
                        FinMateCard {
                            EmptyStateView(
                                icon = Icons.Rounded.AdminPanelSettings,
                                title = "Chưa có nhật ký nào",
                                subtitle = "Mọi sự kiện đăng nhập, khóa tài khoản, đổi quyền và đặt lại mật khẩu sẽ hiển thị tại đây.",
                            )
                        }
                    }
                } else {
                    items(state.auditLogs, key = { it.id }) { log ->
                        FinMateCard(contentPadding = 12.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ext.aiAccentContainer,
                                ) {
                                    Text(
                                        text = log.action,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = ext.aiAccent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                Text(
                                    text = DateTimeUtils.formatDateTime(log.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = log.actorEmail.ifBlank { "Hệ thống" },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            if (log.targetInfo.isNotBlank()) {
                                Text(
                                    text = log.targetInfo,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(title: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    FinMateCard(modifier = modifier, contentPadding = 14.dp) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = valueColor,
        )
    }
}

@Composable
private fun AdminUserCard(
    user: AdminUserSummary,
    isSelf: Boolean,
    onToggleLock: () -> Unit,
    onToggleRole: () -> Unit,
) {
    val ext = FinMateThemeDefaults.colors
    val isLocked = user.status == AccountStatus.LOCKED
    FinMateCard(contentPadding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.fullName + if (isSelf) " (Bạn)" else "",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = user.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BadgeChip(
                    text = user.role.name,
                    bg = if (user.role == UserRole.ADMIN) ext.aiAccentContainer else MaterialTheme.colorScheme.surfaceVariant,
                    fg = if (user.role == UserRole.ADMIN) ext.aiAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BadgeChip(
                    text = user.status.displayName,
                    bg = if (isLocked) ext.expenseContainer else ext.incomeContainer,
                    fg = if (isLocked) ext.expense else ext.income,
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${user.transactionCount} giao dịch · ${user.walletCount} ví · Tạo ${DateTimeUtils.formatFullDate(user.createdAt)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!isSelf) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onToggleLock,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isLocked) "Mở khóa" else "Khóa", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onToggleRole,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.AdminPanelSettings, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (user.role == UserRole.ADMIN) "Hạ xuống User" else "Cấp Admin",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun BadgeChip(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = fg)
    }
}
