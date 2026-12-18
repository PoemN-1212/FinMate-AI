package com.example.pjmobile.ui.ledger

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.pjmobile.ai.nlp.EdgeNlpStatus
import com.example.pjmobile.data.local.AppPreferences
import com.example.pjmobile.domain.model.SyncUiState
import com.example.pjmobile.domain.model.User
import com.example.pjmobile.domain.util.DateTimeUtils
import com.example.pjmobile.ui.components.FinMateCard
import com.example.pjmobile.ui.security.SetPinDialog
import com.example.pjmobile.ui.theme.AppThemeMode
import com.example.pjmobile.ui.theme.FinMateThemeDefaults
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSection(
    user: User,
    preferences: AppPreferences,
    syncState: SyncUiState,
    edgeNlpStatus: EdgeNlpStatus,
    totalTransactionCount: Int,
    onSyncNow: () -> Unit,
    onRunNlpBenchmark: () -> Unit,
    onOpenAdminConsole: () -> Unit,
    onBootstrapFirstAdmin: () -> Unit,
    onUpdateProfile: (String, (Boolean, String?) -> Unit) -> Unit,
    onChangePassword: (String, String, (Boolean, String?) -> Unit) -> Unit,
    onSetPin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onSetBiometric: (Boolean) -> Unit,
    onLogout: () -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetChristmasMode: (Boolean) -> Unit,
    onSetHideBalanceByDefault: (Boolean) -> Unit,
    onSetShowAiDebugBadge: (Boolean) -> Unit,
    onSeedSampleData: () -> Unit,
    onClearAllData: () -> Unit,
    onExportCsvUri: (Uri) -> Unit,
    onImportCsvUri: (Uri) -> Unit,
    onPhase4Hint: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = FinMateThemeDefaults.colors
    var showClearConfirm by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showEditProfile by remember { mutableStateOf(false) }
    var showChangePassword by remember { mutableStateOf(false) }
    var showSetPin by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri -> if (uri != null) onExportCsvUri(uri) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onImportCsvUri(uri) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Account + RBAC Admin Card
        item {
            FinMateCard {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(50.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = user.initials,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(user.fullName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (user.isAdmin) ext.aiAccentContainer else MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = user.role.name,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (user.isAdmin) ext.aiAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { showEditProfile = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Sửa họ tên", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (user.isAdmin) {
                    Button(
                        onClick = onOpenAdminConsole,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Mở Admin Console (Quản trị hệ thống)")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else {
                    OutlinedButton(
                        onClick = onBootstrapFirstAdmin,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kích hoạt quyền Admin đầu tiên")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showChangePassword = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Key, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Đổi mật khẩu", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showLogoutConfirm = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.expense),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Đăng xuất", maxLines = 1)
                    }
                }
            }
        }

        // Offline-First Cloud Sync status
        item {
            FinMateCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CloudSync, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Offline-First & Supabase Cloud", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(6.dp))
                val lastText = syncState.lastSyncedAt?.let { DateTimeUtils.formatDateTime(it) } ?: "Chưa đồng bộ"
                Text(
                    text = "Lần đồng bộ cuối: $lastText · Đang chờ đẩy: ${syncState.pendingCount} mục",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!syncState.lastError.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(syncState.lastError, style = MaterialTheme.typography.bodySmall, color = ext.expense)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onSyncNow,
                    enabled = !syncState.isSyncing,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (syncState.isSyncing) "Đang đồng bộ..." else "Đồng bộ ngay với Supabase")
                }
            }
        }

        // App Lock (PIN 4-digit + Biometric)
        item {
            FinMateCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Fingerprint, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Khóa ứng dụng (PIN & Vân tay)", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "Khóa bằng mã PIN 4 số",
                    subtitle = "Băm PBKDF2-HMAC-SHA256 cục bộ khi mở app",
                    checked = preferences.pinLockEnabled,
                    onCheckedChange = { want ->
                        if (want) showSetPin = true else onDisablePin()
                    },
                )
                if (preferences.pinLockEnabled) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = ext.cardBorder)
                    ToggleRow(
                        title = "Mở khóa bằng Vân tay / Khuôn mặt",
                        subtitle = "Sử dụng Android BiometricPrompt",
                        checked = preferences.biometricEnabled,
                        onCheckedChange = onSetBiometric,
                    )
                }
            }
        }

        // Edge AI status
        item {
            FinMateCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Memory, null, tint = ext.aiAccent, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Trạng thái Edge AI (100% trên thiết bị)", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(12.dp))
                StatusRow(
                    title = "Fast Path (TextCNN .tflite)",
                    subtitle = edgeNlpStatus.detailMessage,
                    badgeText = if (edgeNlpStatus.isTfliteLoaded) "TextCNN" else "Fallback",
                    badgeBg = if (edgeNlpStatus.isTfliteLoaded) MaterialTheme.colorScheme.primaryContainer else ext.aiAccentContainer,
                    badgeFg = if (edgeNlpStatus.isTfliteLoaded) MaterialTheme.colorScheme.primary else ext.aiAccent,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRunNlpBenchmark,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Speed, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chạy thử Benchmark tốc độ NLP (10 câu)")
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = ext.cardBorder)
                StatusRow("Offline OCR (ML Kit v2)", "Quét hóa đơn + lưu ảnh Supabase Storage", "Phase 3", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = ext.cardBorder)
                StatusRow("Slow Path (Local SLM 4-bit)", preferences.slmModelPath ?: "Đọc model ngoài (~1 GB)", "Phase 4", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(onClick = onPhase4Hint, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chọn file model SLM từ bộ nhớ ngoài")
                }
            }
        }

        // Appearance
        item {
            FinMateCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DarkMode, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Giao diện", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(12.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AppThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = preferences.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, AppThemeMode.entries.size),
                        ) { Text(mode.label, style = MaterialTheme.typography.labelMedium) }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = ext.cardBorder)
                ToggleRow(
                    title = "Chế độ Giáng sinh ❄️",
                    subtitle = "Hiệu ứng bông tuyết rơi, đèn lễ hội & logo Noel",
                    checked = preferences.christmasMode,
                    onCheckedChange = onSetChristmasMode,
                )
            }
        }

        // Privacy
        item {
            FinMateCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Quyền riêng tư & Hiển thị", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow("Ẩn số dư khi mở app", "Che số tiền cho đến khi bấm con mắt", preferences.hideBalanceByDefault, onSetHideBalanceByDefault)
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = ext.cardBorder)
                ToggleRow("Hiện nhãn độ trễ AI trong Chat", "Hiển thị TFLite / Fallback và ms khi demo", preferences.showAiDebugBadge, onSetShowAiDebugBadge)
            }
        }

        // Data & CSV Backup
        item {
            FinMateCard {
                Text("Dữ liệu tài khoản ($totalTransactionCount giao dịch)", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Lưu tức thì trong Room SQLite trên máy và đồng bộ nền (WorkManager) lên PostgreSQL Supabase.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            exportLauncher.launch("finmate_backup_$stamp.csv")
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Upload, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Xuất CSV")
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("text/*", "application/csv", "*/*")) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Nhập CSV")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = onSeedSampleData, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Restore, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Nạp dữ liệu mẫu tiếng Việt (Demo)")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showClearConfirm = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.expense),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.DeleteForever, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Xóa toàn bộ dữ liệu tài khoản")
                }
            }
        }
    }

    if (showSetPin) {
        SetPinDialog(
            onDismiss = { showSetPin = false },
            onConfirmPin = { pin ->
                showSetPin = false
                onSetPin(pin)
            },
        )
    }

    if (showEditProfile) {
        EditProfileDialog(
            currentName = user.fullName,
            onDismiss = { showEditProfile = false },
            onSave = { newName, setError ->
                onUpdateProfile(newName) { ok, err ->
                    if (ok) showEditProfile = false else setError(err ?: "Lỗi cập nhật")
                }
            },
        )
    }

    if (showChangePassword) {
        ChangePasswordDialog(
            onDismiss = { showChangePassword = false },
            onSave = { currentPwd, newPwd, setError ->
                onChangePassword(currentPwd, newPwd) { ok, err ->
                    if (ok) showChangePassword = false else setError(err ?: "Lỗi đổi mật khẩu")
                }
            },
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Đăng xuất?") },
            text = { Text("Dữ liệu đã đồng bộ vẫn được lưu an toàn trên Supabase Cloud.") },
            confirmButton = {
                TextButton(onClick = { showLogoutConfirm = false; onLogout() }) {
                    Text("Đăng xuất", color = ext.expense, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { showLogoutConfirm = false }) { Text("Hủy") } },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Xóa toàn bộ dữ liệu?") },
            text = { Text("Tất cả giao dịch, ngân sách, mục tiêu và chat của tài khoản ${user.email} sẽ bị xóa (đồng bộ lên Cloud).") },
            confirmButton = {
                TextButton(onClick = { showClearConfirm = false; onClearAllData() }) {
                    Text("Xóa hết", color = ext.expense, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("Hủy") } },
        )
    }
}

@Composable
private fun EditProfileDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String, (String) -> Unit) -> Unit,
) {
    var name by remember(currentName) { mutableStateOf(currentName) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Cập nhật họ tên") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text("Họ và tên") },
                singleLine = true,
                enabled = !saving,
                isError = error != null,
                supportingText = error?.let { msg -> { Text(msg) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    if (name.trim().length < 2) {
                        error = "Họ tên phải có ít nhất 2 ký tự."
                        return@TextButton
                    }
                    saving = true
                    onSave(name.trim()) { err -> saving = false; error = err }
                },
            ) { Text("Lưu", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Hủy") } },
    )
}

@Composable
private fun ChangePasswordDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, (String) -> Unit) -> Unit,
) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Đổi mật khẩu") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = current,
                    onValueChange = { current = it; error = null },
                    label = { Text("Mật khẩu hiện tại") },
                    singleLine = true,
                    enabled = !saving,
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = next,
                    onValueChange = { next = it; error = null },
                    label = { Text("Mật khẩu mới") },
                    singleLine = true,
                    enabled = !saving,
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { show = !show }) {
                            Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null)
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it; error = null },
                    label = { Text("Xác nhận mật khẩu mới") },
                    singleLine = true,
                    enabled = !saving,
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    isError = error != null,
                    supportingText = error?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    val err = when {
                        current.isEmpty() -> "Nhập mật khẩu hiện tại."
                        next.length < 6 -> "Mật khẩu mới tối thiểu 6 ký tự."
                        next != confirm -> "Mật khẩu xác nhận không khớp."
                        next == current -> "Mật khẩu mới phải khác mật khẩu cũ."
                        else -> null
                    }
                    if (err != null) { error = err; return@TextButton }
                    saving = true
                    onSave(current, next) { apiErr -> saving = false; error = apiErr }
                },
            ) { Text("Cập nhật", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Hủy") } },
    )
}

@Composable
private fun StatusRow(title: String, subtitle: String, badgeText: String, badgeBg: Color, badgeFg: Color) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(shape = RoundedCornerShape(50), color = badgeBg) {
            Text(badgeText, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = badgeFg, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
