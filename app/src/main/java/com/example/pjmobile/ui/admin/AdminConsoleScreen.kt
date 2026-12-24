package com.example.pjmobile.ui.admin

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pjmobile.domain.model.AccountStatus
import com.example.pjmobile.domain.model.AdminUserSummary
import com.example.pjmobile.domain.model.UserRole
import com.example.pjmobile.domain.util.DateTimeUtils
import com.example.pjmobile.ui.components.EmptyStateView
import com.example.pjmobile.ui.components.FinMateCard
import com.example.pjmobile.ui.theme.FinMateThemeDefaults
import java.util.Locale

private enum class AdminTab(val label: String) {
    OVERVIEW("Tổng quan"),
    USERS("Người dùng"),
    LOGS("Audit Log"),
}

private sealed interface AdminConfirmAction {
    data class ToggleLock(val user: AdminUserSummary, val nextStatus: AccountStatus) : AdminConfirmAction
    data class ToggleRole(val user: AdminUserSummary, val nextRole: UserRole) : AdminConfirmAction
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminConsoleScreen(
    currentAdminId: String,
    adminViewModel: AdminViewModel,
    onSwitchToPersonalApp: () -> Unit,
    onLogout: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by adminViewModel.uiState.collectAsStateWithLifecycle()
    val ext = FinMateThemeDefaults.colors
    var tab by rememberSaveable { mutableStateOf(AdminTab.OVERVIEW) }
    var selectedUser by remember { mutableStateOf<AdminUserSummary?>(null) }
    var pendingConfirm by remember { mutableStateOf<AdminConfirmAction?>(null) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        adminViewModel.refresh()
    }

    // Keep selected user fresh when state updates after lock/role action
    val liveSelectedUser = remember(selectedUser, state.users) {
        selectedUser?.let { sel -> state.users.firstOrNull { it.id == sel.id } }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        // Executive Admin Portal Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(ext.aiAccentContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AdminPanelSettings,
                    contentDescription = null,
                    tint = ext.aiAccent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "FinMate Admin",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Quản trị hệ thống & RBAC",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Surface(
                onClick = onSwitchToPersonalApp,
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Ví cá nhân",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
            IconButton(onClick = adminViewModel::refresh, enabled = !state.isLoading) {
                if (state.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Làm mới")
                }
            }
            IconButton(onClick = { showLogoutConfirm = true }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = "Đăng xuất",
                    tint = ext.expense,
                )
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
                    Text(item.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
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
            AdminTab.OVERVIEW -> AdminOverviewTab(
                state = state,
                onSelectUser = { selectedUser = it },
                modifier = Modifier.weight(1f),
            )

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
                item {
                    Text(
                        text = "Hiển thị ${state.filteredUsers.size} / ${state.users.size} tài khoản · Chạm để xem chi tiết",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(state.filteredUsers, key = { it.id }) { u ->
                    AdminUserCard(
                        user = u,
                        isSelf = u.id == currentAdminId,
                        onClick = { selectedUser = u },
                        onToggleLock = {
                            val next = if (u.status == AccountStatus.ACTIVE) AccountStatus.LOCKED else AccountStatus.ACTIVE
                            pendingConfirm = AdminConfirmAction.ToggleLock(u, next)
                        },
                        onToggleRole = {
                            val next = if (u.role == UserRole.ADMIN) UserRole.USER else UserRole.ADMIN
                            pendingConfirm = AdminConfirmAction.ToggleRole(u, next)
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
                        val (badgeBg, badgeFg) = when {
                            log.action.contains("LOCK", ignoreCase = true) && !log.action.contains("UNLOCK", ignoreCase = true) ->
                                ext.expenseContainer to ext.expense
                            log.action.contains("UNLOCK", ignoreCase = true) ->
                                ext.incomeContainer to ext.income
                            log.action.contains("ROLE", ignoreCase = true) || log.action.contains("ADMIN", ignoreCase = true) ->
                                ext.aiAccentContainer to ext.aiAccent
                            else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
                        }
                        FinMateCard(contentPadding = 12.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                                    Text(
                                        text = log.action,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = badgeFg,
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

    // User Detail BottomSheet
    liveSelectedUser?.let { detailUser ->
        val isSelf = detailUser.id == currentAdminId
        val isLocked = detailUser.status == AccountStatus.LOCKED
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedUser = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val initials = detailUser.fullName.trim().split(" ").filter { it.isNotBlank() }
                        .take(2).joinToString("") { it.first().uppercase() }.ifBlank { "U" }
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(initials, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = detailUser.fullName + if (isSelf) " (Bạn)" else "",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(detailUser.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    BadgeChip(
                        text = detailUser.status.displayName,
                        bg = if (isLocked) ext.expenseContainer else ext.incomeContainer,
                        fg = if (isLocked) ext.expense else ext.income,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MetaStatTile("Giao dịch", "${detailUser.transactionCount}", Modifier.weight(1f))
                    MetaStatTile("Số ví", "${detailUser.walletCount}", Modifier.weight(1f))
                    MetaStatTile("Vai trò", detailUser.role.name, Modifier.weight(1f))
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Ngày tạo tài khoản: ${DateTimeUtils.formatDateTime(detailUser.createdAt)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "Đăng nhập gần nhất: ${if (detailUser.lastLoginAt > 0L) DateTimeUtils.formatDateTime(detailUser.lastLoginAt) else "Chưa ghi nhận"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (!isSelf) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val next = if (isLocked) AccountStatus.ACTIVE else AccountStatus.LOCKED
                                pendingConfirm = AdminConfirmAction.ToggleLock(detailUser, next)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isLocked) ext.income else ext.expense,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(if (isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isLocked) "Mở khóa TK" else "Khóa tài khoản", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                val next = if (detailUser.role == UserRole.ADMIN) UserRole.USER else UserRole.ADMIN
                                pendingConfirm = AdminConfirmAction.ToggleRole(detailUser, next)
                            },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (detailUser.role == UserRole.ADMIN) "Hạ xuống User" else "Cấp Admin",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    // Confirmation Dialog for sensitive Admin actions (Lock / Role change)
    pendingConfirm?.let { action ->
        val (title, body, confirmText, isDestructive) = when (action) {
            is AdminConfirmAction.ToggleLock -> if (action.nextStatus == AccountStatus.LOCKED) {
                Quad4(
                    "Khóa tài khoản?",
                    "Tài khoản ${action.user.email} sẽ bị thu hồi phiên đăng nhập ngay lập tức và bị chặn truy cập ở lớp bảo mật RLS cho đến khi bạn mở khóa lại.",
                    "Khóa ngay",
                    true,
                )
            } else {
                Quad4(
                    "Mở khóa tài khoản?",
                    "Cho phép ${action.user.email} đăng nhập và sử dụng FinMate trở lại bình thường.",
                    "Mở khóa",
                    false,
                )
            }
            is AdminConfirmAction.ToggleRole -> Quad4(
                if (action.nextRole == UserRole.ADMIN) "Cấp quyền Quản trị (Admin)?" else "Hạ về Người dùng thường?",
                "Bạn xác nhận đổi vai trò của ${action.user.email} sang ${action.nextRole.name}? Mọi thay đổi được ghi vào Audit Log.",
                "Xác nhận",
                action.nextRole == UserRole.ADMIN,
            )
        }
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (action) {
                            is AdminConfirmAction.ToggleLock ->
                                adminViewModel.setUserStatus(action.user.id, action.nextStatus, onShowMessage)
                            is AdminConfirmAction.ToggleRole ->
                                adminViewModel.setUserRole(action.user.id, action.nextRole, onShowMessage)
                        }
                        pendingConfirm = null
                    },
                ) {
                    Text(
                        confirmText,
                        color = if (isDestructive) ext.expense else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirm = null }) { Text("Hủy") }
            },
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Đăng xuất Admin?") },
            text = { Text("Bạn muốn đăng xuất khỏi tài khoản Quản trị hệ thống?") },
            confirmButton = {
                TextButton(onClick = { showLogoutConfirm = false; onLogout() }) {
                    Text("Đăng xuất", color = ext.expense, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) { Text("Hủy") }
            },
        )
    }
}

@Composable
private fun AdminOverviewTab(
    state: AdminUiState,
    onSelectUser: (AdminUserSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = FinMateThemeDefaults.colors
    val stats = state.stats
    val activeRate = if (stats.totalUsers > 0) (stats.activeUsers * 100) / stats.totalUsers else 100
    val normalUsers = (stats.totalUsers - stats.adminUsers).coerceAtLeast(0)
    val avgTxPerUser = if (stats.totalUsers > 0) stats.totalTransactions.toDouble() / stats.totalUsers else 0.0
    val avgWalletsPerUser = if (stats.totalUsers > 0) stats.totalWallets.toDouble() / stats.totalUsers else 0.0
    val topActiveUsers = remember(state.users) {
        state.users.sortedByDescending { it.transactionCount }.take(5)
    }
    val maxTx = (topActiveUsers.firstOrNull()?.transactionCount ?: 1L).coerceAtLeast(1L)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard("Tổng tài khoản", "${stats.totalUsers}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                KpiCard("Đang hoạt động", "${stats.activeUsers}", ext.income, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard("Đang bị khóa", "${stats.lockedUsers}", ext.expense, Modifier.weight(1f))
                KpiCard("Mới 7 ngày", "+${stats.newUsers7d}", ext.aiAccent, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard("Tổng giao dịch", "${stats.totalTransactions}", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                KpiCard("Ví · Mục tiêu", "${stats.totalWallets} · ${stats.totalGoals}", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
            }
        }

        // Visual Donut Charts Card (Status & Role distribution)
        item {
            FinMateCard(contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PieChart, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Cơ cấu người dùng hệ thống", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    MiniAdminDonut(
                        title = "Trạng thái",
                        centerText = "$activeRate%",
                        primaryCount = stats.activeUsers,
                        secondaryCount = stats.lockedUsers,
                        primaryColor = ext.income,
                        secondaryColor = ext.expense,
                        primaryLabel = "Hoạt động (${stats.activeUsers})",
                        secondaryLabel = "Bị khóa (${stats.lockedUsers})",
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    MiniAdminDonut(
                        title = "Phân quyền",
                        centerText = "${stats.totalUsers}",
                        primaryCount = normalUsers,
                        secondaryCount = stats.adminUsers,
                        primaryColor = Color(0xFF3B82F6),
                        secondaryColor = ext.aiAccent,
                        primaryLabel = "User ($normalUsers)",
                        secondaryLabel = "Admin (${stats.adminUsers})",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Top Active Users Horizontal Bar Chart (Privacy-preserving aggregate counts only)
        if (topActiveUsers.isNotEmpty()) {
            item {
                FinMateCard(contentPadding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.BarChart, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Mức độ tương tác (Top 5 ẩn danh)", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "So sánh số lượng giao dịch & ví (không truy cập nội dung chi tiêu cá nhân).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        topActiveUsers.forEach { u ->
                            val ratio = (u.transactionCount.toFloat() / maxTx.toFloat()).coerceIn(0.04f, 1f)
                            Surface(
                                onClick = { onSelectUser(u) },
                                shape = RoundedCornerShape(10.dp),
                                color = Color.Transparent,
                            ) {
                                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${u.fullName} (${u.email.substringBefore('@')})",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "${u.transactionCount} GD · ${u.walletCount} ví",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                                        color = if (u.status == AccountStatus.LOCKED) ext.expense else MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        strokeCap = StrokeCap.Round,
                                        drawStopIndicator = {},
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // System Health & Engagement Metrics
        item {
            FinMateCard(contentPadding = 16.dp) {
                Text("Chỉ số Vận hành & An toàn hệ thống", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MetaStatTile("TB GD / User", String.format(Locale.US, "%.1f", avgTxPerUser), Modifier.weight(1f))
                    MetaStatTile("TB Ví / User", String.format(Locale.US, "%.1f", avgWalletsPerUser), Modifier.weight(1f))
                    MetaStatTile("Hoạt động", "$activeRate%", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SecurityStatusPill("RLS PostgreSQL: Bật")
                    SecurityStatusPill("RBAC RPC: Bảo vệ")
                    SecurityStatusPill("Edge AI: On-Device")
                }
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
}

@Composable
private fun MiniAdminDonut(
    title: String,
    centerText: String,
    primaryCount: Int,
    secondaryCount: Int,
    primaryColor: Color,
    secondaryColor: Color,
    primaryLabel: String,
    secondaryLabel: String,
    modifier: Modifier = Modifier,
) {
    val total = (primaryCount + secondaryCount).coerceAtLeast(1).toFloat()
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
        Box(modifier = Modifier.size(92.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(84.dp)) {
                val stroke = 11.dp.toPx()
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke),
                )
                val sweep1 = (primaryCount / total) * 360f
                val sweep2 = (secondaryCount / total) * 360f
                if (sweep1 > 0f) {
                    drawArc(
                        color = primaryColor,
                        startAngle = -90f,
                        sweepAngle = sweep1,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt),
                    )
                }
                if (sweep2 > 0f) {
                    drawArc(
                        color = secondaryColor,
                        startAngle = -90f + sweep1,
                        sweepAngle = sweep2,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt),
                    )
                }
            }
            Text(
                text = centerText,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            )
        }
        LegendDotRow(primaryColor, primaryLabel)
        LegendDotRow(secondaryColor, secondaryLabel)
    }
}

@Composable
private fun LegendDotRow(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun MetaStatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), maxLines = 1)
        }
    }
}

@Composable
private fun SecurityStatusPill(text: String) {
    val ext = FinMateThemeDefaults.colors
    Surface(shape = RoundedCornerShape(50), color = ext.incomeContainer) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Rounded.CheckCircle, null, tint = ext.income, modifier = Modifier.size(12.dp))
            Text(text, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = ext.income, maxLines = 1)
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
    onClick: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleRole: () -> Unit,
) {
    val ext = FinMateThemeDefaults.colors
    val isLocked = user.status == AccountStatus.LOCKED
    FinMateCard(contentPadding = 14.dp, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.fullName + if (isSelf) " (Bạn)" else "",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = user.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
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
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (isLocked) "Mở khóa" else "Khóa",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onToggleRole,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.AdminPanelSettings, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (user.role == UserRole.ADMIN) "Hạ xuống User" else "Cấp Admin",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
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

private data class Quad4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
