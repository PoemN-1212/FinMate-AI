package com.example.pjmobile.ui.ledger

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.pjmobile.ai.bank.BankAutoLogProcessor
import com.example.pjmobile.ai.nlp.EdgeNlpStatus
import com.example.pjmobile.ai.slm.SlmModelStatus
import com.example.pjmobile.data.local.AppPreferences
import com.example.pjmobile.domain.model.AiPersona
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.PersonalNlpRule
import com.example.pjmobile.domain.model.SyncUiState
import com.example.pjmobile.domain.model.User
import com.example.pjmobile.domain.model.YearMonthKey
import com.example.pjmobile.domain.util.DateTimeUtils
import com.example.pjmobile.notifications.NotificationHelper
import com.example.pjmobile.ui.auth.FinMateBrandLogo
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
    selectedMonth: YearMonthKey,
    preferences: AppPreferences,
    syncState: SyncUiState,
    edgeNlpStatus: EdgeNlpStatus,
    slmStatus: SlmModelStatus,
    isImportingSlm: Boolean,
    personalNlpRules: List<PersonalNlpRule>,
    totalTransactionCount: Int,
    onSyncNow: () -> Unit,
    onRunNlpBenchmark: () -> Unit,
    onAddPersonalNlpRule: (phrase: String, category: Category) -> Unit,
    onDeletePersonalNlpRule: (String) -> Unit,
    onClearPersonalNlpRules: () -> Unit,
    onImportSlmUri: (Uri) -> Unit,
    onRemoveSlmModel: () -> Unit,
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
    onSetSnowfallEnabled: (Boolean) -> Unit,
    onApplyThemePreset: (AppThemeMode, Boolean, Boolean) -> Unit,
    onSetDailyReminderEnabled: (Boolean) -> Unit,
    onSetDailyReminderTime: (Int, Int) -> Unit,
    onSetBudgetAlertEnabled: (Boolean) -> Unit,
    onSetRecurringAlertEnabled: (Boolean) -> Unit,
    onSendTestNotification: () -> Unit,
    onSetBankAutoLogEnabled: (Boolean) -> Unit,
    onSimulateBankNotification: (packageName: String, title: String, body: String) -> Unit,
    onSetAiPersona: (AiPersona) -> Unit,
    onSetHideBalanceByDefault: (Boolean) -> Unit,
    onSetShowAiDebugBadge: (Boolean) -> Unit,
    onSeedSampleData: () -> Unit,
    onClearAllData: () -> Unit,
    onExportPdfUri: (Uri) -> Unit,
    onExportCsvUri: (Uri) -> Unit,
    onImportCsvUri: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ext = FinMateThemeDefaults.colors
    var showClearConfirm by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showEditProfile by remember { mutableStateOf(false) }
    var showChangePassword by remember { mutableStateOf(false) }
    var showSetPin by remember { mutableStateOf(false) }
    var showPersonalNlpDialog by remember { mutableStateOf(false) }
    var hasNotifPermission by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPermission = granted || NotificationHelper.hasNotificationPermission(context)
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri -> if (uri != null) onExportPdfUri(uri) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri -> if (uri != null) onExportCsvUri(uri) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onImportCsvUri(uri) }

    val slmPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onImportSlmUri(uri) }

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
                StatusRow(
                    title = "Tự học theo thói quen (On-Device)",
                    subtitle = if (personalNlpRules.isEmpty()) {
                        "Khi bạn sửa danh mục AI đoán nhầm, hệ thống sẽ tự ghi nhớ cục bộ."
                    } else {
                        "Đã ghi nhớ ${personalNlpRules.size} cụm từ riêng của bạn (ưu tiên khớp <0,2 ms)."
                    },
                    badgeText = "${personalNlpRules.size} mẫu",
                    badgeBg = if (personalNlpRules.isNotEmpty()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    badgeFg = if (personalNlpRules.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showPersonalNlpDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Psychology, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Quản lý bộ nhớ tự học (${personalNlpRules.size})")
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = ext.cardBorder)
                StatusRow("Offline OCR (ML Kit v2 + Tách món)", "CameraX + ML Kit Bundled + Tách dòng món hàng", "Sẵn sàng", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = ext.cardBorder)
                StatusRow(
                    title = "Slow Path (Local SLM 4-bit)",
                    subtitle = slmStatus.detailMessage,
                    badgeText = if (slmStatus.isFilePresent) "Local SLM" else "RAG Fallback",
                    badgeBg = if (slmStatus.isFilePresent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    badgeFg = if (slmStatus.isFilePresent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { slmPickerLauncher.launch(arrayOf("*/*")) },
                    enabled = !isImportingSlm,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isImportingSlm) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đang nhập file model SLM...")
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (slmStatus.isFilePresent) "Đổi file model SLM (.task / .bin)" else "Chọn file model SLM từ bộ nhớ ngoài")
                    }
                }
                if (slmStatus.isModelConfigured) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = onRemoveSlmModel,
                        enabled = !isImportingSlm,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Gỡ model SLM (giải phóng bộ nhớ)", color = ext.expense)
                    }
                }
            }
        }

        // Appearance (1-tap presets + fine controls)
        item {
            FinMateCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DarkMode, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Giao diện & Chủ đề", style = MaterialTheme.typography.titleMedium)
                    }
                    FinMateBrandLogo(sizeDp = 30)
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val isXmasPreset = preferences.christmasMode
                    val isClassicLight = !preferences.christmasMode && preferences.themeMode == AppThemeMode.LIGHT
                    val isClassicDark = !preferences.christmasMode && preferences.themeMode == AppThemeMode.DARK

                    ThemePresetTile(
                        label = "Giáng sinh",
                        icon = Icons.Rounded.AcUnit,
                        selected = isXmasPreset,
                        onClick = { onApplyThemePreset(AppThemeMode.LIGHT, true, true) },
                        modifier = Modifier.weight(1f),
                    )
                    ThemePresetTile(
                        label = "Sáng Classic",
                        icon = Icons.Rounded.LightMode,
                        selected = isClassicLight,
                        onClick = { onApplyThemePreset(AppThemeMode.LIGHT, false, false) },
                        modifier = Modifier.weight(1f),
                    )
                    ThemePresetTile(
                        label = "Tối Classic",
                        icon = Icons.Rounded.DarkMode,
                        selected = isClassicDark,
                        onClick = { onApplyThemePreset(AppThemeMode.DARK, false, false) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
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
                    title = "Chủ đề Giáng sinh (Noel)",
                    subtitle = "Bảng màu xanh thông, dây đèn & logo Ngọc Trai Noel",
                    checked = preferences.christmasMode,
                    onCheckedChange = onSetChristmasMode,
                )
                if (preferences.christmasMode) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = ext.cardBorder)
                    ToggleRow(
                        title = "Hiệu ứng tuyết rơi",
                        subtitle = "Bông tuyết rơi nhẹ trên nền màn hình",
                        checked = preferences.snowfallEnabled,
                        onCheckedChange = onSetSnowfallEnabled,
                    )
                }
            }
        }

        // Notifications & WorkManager Reminders
        item {
            FinMateCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Nhắc nhở & Cảnh báo tự động", style = MaterialTheme.typography.titleMedium)
                }
                if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.warningContainer.copy(alpha = 0.6f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Chưa cấp quyền thông báo trên Android 13+",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.warning,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                Text("Cấp quyền", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "Nhắc ghi chi tiêu mỗi tối",
                    subtitle = "WorkManager nhắc lúc %02d:%02d nếu bạn chưa kiểm tra sổ".format(
                        preferences.dailyReminderHour,
                        preferences.dailyReminderMinute,
                    ),
                    checked = preferences.dailyReminderEnabled,
                    onCheckedChange = { want ->
                        if (want && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        onSetDailyReminderEnabled(want)
                    },
                )
                if (preferences.dailyReminderEnabled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(19 to 30, 20 to 30, 21 to 30, 22 to 0).forEach { (h, m) ->
                            val selected = preferences.dailyReminderHour == h && preferences.dailyReminderMinute == m
                            FilterChip(
                                selected = selected,
                                onClick = { onSetDailyReminderTime(h, m) },
                                label = { Text("%02d:%02d".format(h, m), style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = ext.cardBorder)
                ToggleRow(
                    title = "Cảnh báo ngân sách (80% & 100%)",
                    subtitle = "Đẩy thông báo ngay khi danh mục chạm ngưỡng hoặc vượt hạn mức",
                    checked = preferences.budgetAlertEnabled,
                    onCheckedChange = onSetBudgetAlertEnabled,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = ext.cardBorder)
                ToggleRow(
                    title = "Nhắc giao dịch định kỳ",
                    subtitle = "Thông báo khi lịch định kỳ sắp đến hạn hoặc tự động ghi sổ",
                    checked = preferences.recurringAlertEnabled,
                    onCheckedChange = onSetRecurringAlertEnabled,
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onSendTestNotification()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.NotificationsActive, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Gửi thử thông báo ngay")
                }
            }
        }

        // Zero-Tap Auto-Logging from Vietnamese Bank / E-Wallet Notifications (100% Offline)
        item {
            val listenerGranted = remember(preferences.bankAutoLogEnabled) {
                BankAutoLogProcessor.isListenerPermissionEnabled(context)
            }
            FinMateCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Bolt, null, tint = ext.aiAccent, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Tự ghi từ Thông báo Ngân hàng", style = MaterialTheme.typography.titleMedium)
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (listenerGranted) ext.incomeContainer else ext.warningContainer,
                    ) {
                        Text(
                            text = if (listenerGranted) "Đã cấp quyền" else "Chưa bật quyền",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (listenerGranted) ext.income else ext.warning,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Đọc biến động số dư VCB, MB, Techcombank, BIDV, MoMo, ZaloPay... ngay trên máy (100% offline, KHÔNG liên kết TK ngân hàng) → TextCNN tự phân loại và ghi sổ tức thì.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "Bật Zero-Tap Auto-Logging",
                    subtitle = "Tự động tạo giao dịch khi nhận biến động số dư",
                    checked = preferences.bankAutoLogEnabled,
                    onCheckedChange = onSetBankAutoLogEnabled,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (listenerGranted) "Kiểm tra quyền đọc thông báo Android" else "Mở Cài đặt cấp quyền đọc thông báo")
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = ext.cardBorder)
                Text(
                    text = "Chạy thử giả lập thông báo ngân hàng (Demo 1 chạm):",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            onSimulateBankNotification(
                                "com.VCB",
                                "VCB Digibank",
                                "SD TK 1023456789 -55,000 VND luc 20/12/2026 12:15. SD 12,450,000 VND. Ref: HIGHLANDS COFFEE Q1",
                            )
                        },
                        label = { Text("VCB -55k (Highlands)", style = MaterialTheme.typography.labelSmall) },
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            onSimulateBankNotification(
                                "com.mbmobile",
                                "MB Bank",
                                "TK 0987xxx|GD: -42,000VND 20/12/26 07:30|SD: 5,100,000VND|ND: THANH TOAN GRABBIKE",
                            )
                        },
                        label = { Text("MB -42k (Grab)", style = MaterialTheme.typography.labelSmall) },
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            onSimulateBankNotification(
                                "com.mservice.momotransfer",
                                "MoMo",
                                "Bạn vừa thanh toán 65.000đ cho Phúc Long Coffee & Tea",
                            )
                        },
                        label = { Text("MoMo -65k (Phúc Long)", style = MaterialTheme.typography.labelSmall) },
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            onSimulateBankNotification(
                                "vn.com.techcombank.bb.app",
                                "Techcombank",
                                "Tài khoản 1903xxx +12,500,000 VND. Nội dung: CONG TY CHUYEN LUONG THANG 12",
                            )
                        },
                        label = { Text("TCB +12,5tr (Lương)", style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }

        // AI Persona selector
        item {
            FinMateCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = ext.aiAccent, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Tính cách Trợ lý AI (Persona)", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = preferences.aiPersona.tagline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AiPersona.entries.forEachIndexed { idx, p ->
                        SegmentedButton(
                            selected = preferences.aiPersona == p,
                            onClick = { onSetAiPersona(p) },
                            shape = SegmentedButtonDefaults.itemShape(idx, AiPersona.entries.size),
                        ) { Text(p.displayName, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    }
                }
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
                Button(
                    onClick = {
                        val fileName = "FinMate_BaoCao_${selectedMonth.storageKey()}.pdf"
                        pdfExportLauncher.launch(fileName)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Xuất báo cáo PDF (${selectedMonth.displayLabel()})")
                }
                Spacer(modifier = Modifier.height(8.dp))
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

    if (showPersonalNlpDialog) {
        PersonalNlpMemoryDialog(
            rules = personalNlpRules,
            onDismiss = { showPersonalNlpDialog = false },
            onAddRule = onAddPersonalNlpRule,
            onDeleteRule = onDeletePersonalNlpRule,
            onClearAll = onClearPersonalNlpRules,
        )
    }
}

@Composable
private fun ThemePresetTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PersonalNlpMemoryDialog(
    rules: List<PersonalNlpRule>,
    onDismiss: () -> Unit,
    onAddRule: (String, Category) -> Unit,
    onDeleteRule: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    val ext = FinMateThemeDefaults.colors
    var phrase by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf(Category.AN_UONG) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bộ nhớ tự học cá nhân (Edge AI)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Mỗi khi bạn sửa danh mục giao dịch Chat/OCR hoặc dạy thêm tại đây, AI sẽ ghi nhớ 100% trên máy để lần sau đoán đúng ngay.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it },
                    label = { Text("Cụm từ / tên quán (VD: quán cô Ba)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Category.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCat == cat,
                            onClick = { selectedCat = cat },
                            label = { Text(cat.displayName, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        if (phrase.trim().length >= 2) {
                            onAddRule(phrase.trim(), selectedCat)
                            phrase = ""
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Dạy AI ghi nhớ cụm từ này")
                }

                HorizontalDivider(color = ext.cardBorder)
                if (rules.isEmpty()) {
                    Text(
                        text = "Chưa có cụm từ nào được học. Thử sửa danh mục 1 giao dịch Chat hoặc thêm ngay ở trên!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    rules.forEach { rule ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "\"${rule.displayPhrase}\"",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = "→ ${rule.category.displayName} · khớp ${rule.hitCount} lần",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(onClick = { onDeleteRule(rule.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.Delete, "Xóa", tint = ext.expense, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            if (rules.isNotEmpty()) {
                TextButton(onClick = onClearAll) {
                    Text("Xóa hết", color = ext.expense)
                }
            }
        },
    )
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
