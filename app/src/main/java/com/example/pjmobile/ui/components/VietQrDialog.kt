package com.example.pjmobile.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.pjmobile.data.local.WalletBankInfo
import com.example.pjmobile.domain.model.DebtRecord
import com.example.pjmobile.domain.model.Wallet
import com.example.pjmobile.domain.model.WalletType
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.VietQrGenerator

/**
 * Privacy-First VietQR Dialog for Debt & Split-Bill collection.
 * Tied directly to user's Bank Wallets (stored locally by walletId, never uploaded to Cloud):
 *  - Supports switching across multiple Bank Wallets in 1 tap.
 *  - Pre-fills exact debt amount & memo (EMVCo / Napas 247 + CRC16).
 *  - Offers 1-tap "Đã thu vào ví này" so settled funds land in the exact selected Bank Wallet.
 */
@Composable
fun VietQrCollectDialog(
    debt: DebtRecord,
    wallets: List<Wallet>,
    walletBankProfiles: Map<String, WalletBankInfo>,
    legacyBankBin: String,
    legacyAccountNumber: String,
    legacyAccountName: String,
    onSaveWalletBankProfile: (walletId: String, bankBin: String, accountNumber: String, accountName: String) -> Unit,
    onConfirmCollectedToWallet: (walletId: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val bankWallets = remember(wallets) {
        wallets.filter { it.type == WalletType.BANK }.ifEmpty { wallets }
    }

    // Resolve effective profiles (per-wallet profiles + seamless migration from legacy single profile)
    val effectiveProfiles = remember(bankWallets, walletBankProfiles, legacyBankBin, legacyAccountNumber, legacyAccountName) {
        val map = LinkedHashMap<String, WalletBankInfo>()
        bankWallets.forEach { w ->
            walletBankProfiles[w.id]?.takeIf { it.accountNumber.isNotBlank() }?.let { map[w.id] = it }
        }
        if (map.isEmpty() && legacyAccountNumber.isNotBlank() && bankWallets.isNotEmpty()) {
            map[bankWallets.first().id] = WalletBankInfo(
                bankBin = legacyBankBin.ifBlank { "970436" },
                accountNumber = legacyAccountNumber,
                accountName = legacyAccountName,
            )
        }
        map
    }

    val configuredWallets = remember(bankWallets, effectiveProfiles) {
        bankWallets.filter { effectiveProfiles.containsKey(it.id) }
    }

    var selectedWalletId by remember(configuredWallets, bankWallets) {
        mutableStateOf(
            configuredWallets.firstOrNull()?.id
                ?: bankWallets.firstOrNull()?.id
                ?: "",
        )
    }
    var editingProfile by remember(configuredWallets) { mutableStateOf(configuredWallets.isEmpty()) }

    val activeWallet = bankWallets.firstOrNull { it.id == selectedWalletId } ?: bankWallets.firstOrNull()
    val activeBankInfo = activeWallet?.let { effectiveProfiles[it.id] }

    var editBin by remember(selectedWalletId, activeBankInfo) {
        mutableStateOf(
            activeBankInfo?.bankBin?.ifBlank { null }
                ?: activeWallet?.let { VietQrGenerator.guessBankBinFromWalletName(it.name) }
                ?: "970436",
        )
    }
    var editAccNum by remember(selectedWalletId, activeBankInfo) {
        mutableStateOf(activeBankInfo?.accountNumber ?: "")
    }
    var editAccName by remember(selectedWalletId, activeBankInfo) {
        mutableStateOf(activeBankInfo?.accountName ?: "")
    }
    var error by remember { mutableStateOf<String?>(null) }

    val memo = remember(debt) {
        val raw = debt.groupTitle?.let { "Tra tien $it" }
            ?: debt.note.ifBlank { "Tra tien ${debt.personName}" }
        VietQrGenerator.sanitizeAsciiMemo(raw)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.QrCode2, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (editingProfile) "Gắn STK nhận VietQR" else "Mã VietQR thu tiền",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (editingProfile) {
                    Text(
                        text = "Chọn Ví Ngân hàng & nhập STK nhận tiền. Thông tin chỉ lưu riêng trên máy để tạo mã QR, không liên kết mật khẩu ngân hàng.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (bankWallets.size > 1) {
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Gắn vào Ví:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                bankWallets.forEach { w ->
                                    FilterChip(
                                        selected = selectedWalletId == w.id,
                                        onClick = {
                                            selectedWalletId = w.id
                                            val existing = effectiveProfiles[w.id]
                                            editBin = existing?.bankBin ?: VietQrGenerator.guessBankBinFromWalletName(w.name)
                                            editAccNum = existing?.accountNumber ?: ""
                                            editAccName = existing?.accountName ?: ""
                                            error = null
                                        },
                                        label = { Text(w.name, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                    )
                                }
                            }
                        }
                    }

                    BankProfileFormFields(
                        selectedBin = editBin,
                        onSelectBin = { editBin = it; error = null },
                        accountNumber = editAccNum,
                        onAccountNumberChange = { editAccNum = it; error = null },
                        accountName = editAccName,
                        onAccountNameChange = { editAccName = it },
                        error = error,
                    )
                } else if (activeBankInfo != null) {
                    // Multi-bank wallet switcher chips (tap to switch QR between VCB / MB / TCB...)
                    if (configuredWallets.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            configuredWallets.forEach { w ->
                                val info = effectiveProfiles[w.id]
                                val bankShort = info?.let { VietQrGenerator.findBankByBin(it.bankBin)?.shortName } ?: ""
                                val tail = info?.accountNumber?.takeLast(4).orEmpty()
                                val chipLabel = if (bankShort.isNotEmpty() && tail.isNotEmpty()) {
                                    "${w.name} · ••$tail"
                                } else {
                                    w.name
                                }
                                FilterChip(
                                    selected = selectedWalletId == w.id,
                                    onClick = { selectedWalletId = w.id },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.AccountBalance, null, modifier = Modifier.size(14.dp))
                                    },
                                    label = { Text(chipLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                )
                            }
                        }
                    }

                    Text(
                        text = "Thu từ ${debt.personName}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = CurrencyFormatter.formatVnd(debt.amount),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary,
                    )

                    VietQrCodeCard(
                        bankBin = activeBankInfo.bankBin,
                        accountNumber = activeBankInfo.accountNumber,
                        accountName = activeBankInfo.accountName,
                        amountVnd = debt.amount,
                        memo = memo,
                    )

                    // 1-tap settle directly into the selected Bank Wallet!
                    Button(
                        onClick = { onConfirmCollectedToWallet(activeWallet.id) },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Đã thu vào ví ${activeWallet.name}",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (editingProfile) {
                Button(
                    onClick = {
                        val clean = editAccNum.trim()
                        if (clean.length < 4) {
                            error = "Số tài khoản cần tối thiểu 4 ký tự."
                            return@Button
                        }
                        val targetId = selectedWalletId.ifBlank { bankWallets.firstOrNull()?.id ?: "" }
                        if (targetId.isBlank()) {
                            error = "Hãy tạo ít nhất 1 ví trước."
                            return@Button
                        }
                        onSaveWalletBankProfile(targetId, editBin, clean, editAccName.trim())
                        editingProfile = false
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Tạo mã QR", fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Đóng", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            if (editingProfile) {
                TextButton(
                    onClick = {
                        if (configuredWallets.isNotEmpty()) editingProfile = false else onDismiss()
                    },
                ) { Text("Hủy") }
            } else {
                OutlinedButton(
                    onClick = { editingProfile = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sửa / Thêm TK", maxLines = 1, softWrap = false)
                }
            }
        },
    )
}

/**
 * Quick Receive VietQR Dialog opened directly from any Bank Wallet card in Planning -> Wallets.
 * Supports both static QR (empty amount) and dynamic QR (with user-entered VND amount + memo).
 */
@Composable
fun QuickWalletVietQrDialog(
    wallet: Wallet,
    bankInfo: WalletBankInfo?,
    onSaveBankInfo: (bankBin: String, accountNumber: String, accountName: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by remember(bankInfo) { mutableStateOf(bankInfo == null || bankInfo.accountNumber.isBlank()) }
    var editBin by remember(wallet, bankInfo) {
        mutableStateOf(bankInfo?.bankBin?.ifBlank { null } ?: VietQrGenerator.guessBankBinFromWalletName(wallet.name))
    }
    var editAccNum by remember(bankInfo) { mutableStateOf(bankInfo?.accountNumber ?: "") }
    var editAccName by remember(bankInfo) { mutableStateOf(bankInfo?.accountName ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    var amountDigits by remember { mutableStateOf("") }
    var memoInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.QrCode2, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (editing) "Gắn VietQR · ${wallet.name}" else "QR nhận tiền · ${wallet.name}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (editing) {
                    Text(
                        text = "Nhập ngân hàng & số tài khoản của ví \"${wallet.name}\". Chỉ lưu riêng trên máy để tạo mã QR nhận tiền.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BankProfileFormFields(
                        selectedBin = editBin,
                        onSelectBin = { editBin = it; error = null },
                        accountNumber = editAccNum,
                        onAccountNumberChange = { editAccNum = it; error = null },
                        accountName = editAccName,
                        onAccountNameChange = { editAccName = it },
                        error = error,
                    )
                } else if (bankInfo != null) {
                    val amountVnd = amountDigits.toLongOrNull() ?: 0L
                    if (amountVnd > 0L) {
                        Text(
                            text = CurrencyFormatter.formatVnd(amountVnd),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    VietQrCodeCard(
                        bankBin = bankInfo.bankBin,
                        accountNumber = bankInfo.accountNumber,
                        accountName = bankInfo.accountName,
                        amountVnd = amountVnd,
                        memo = VietQrGenerator.sanitizeAsciiMemo(memoInput),
                    )

                    val formattedAmt = CurrencyFormatter.formatGroupedDigits(amountDigits)
                    OutlinedTextField(
                        value = TextFieldValue(formattedAmt, TextRange(formattedAmt.length)),
                        onValueChange = { amountDigits = it.text.filter { ch -> ch.isDigit() }.take(11) },
                        label = { Text("Số tiền muốn nhận (tùy chọn)") },
                        placeholder = { Text("Để trống để người gửi tự nhập") },
                        suffix = { Text("₫") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(50_000L to "50k", 100_000L to "100k", 200_000L to "200k", 500_000L to "500k").forEach { (v, lbl) ->
                            AssistChip(
                                onClick = { amountDigits = v.toString() },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                        if (amountDigits.isNotEmpty()) {
                            AssistChip(
                                onClick = { amountDigits = "" },
                                label = { Text("Xóa", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = memoInput,
                        onValueChange = { memoInput = it.take(50) },
                        label = { Text("Nội dung chuyển khoản (tùy chọn)") },
                        placeholder = { Text("VD: Chuyen tien an trua") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            if (editing) {
                Button(
                    onClick = {
                        val clean = editAccNum.trim()
                        if (clean.length < 4) {
                            error = "Số tài khoản cần tối thiểu 4 ký tự."
                            return@Button
                        }
                        onSaveBankInfo(editBin, clean, editAccName.trim())
                        editing = false
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Lưu & Hiện QR", fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Đóng", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            if (editing) {
                TextButton(
                    onClick = {
                        if (bankInfo != null && bankInfo.accountNumber.isNotBlank()) editing = false else onDismiss()
                    },
                ) { Text("Hủy") }
            } else {
                OutlinedButton(
                    onClick = { editing = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sửa STK", maxLines = 1, softWrap = false)
                }
            }
        },
    )
}

@Composable
internal fun BankProfileFormFields(
    selectedBin: String,
    onSelectBin: (String) -> Unit,
    accountNumber: String,
    onAccountNumberChange: (String) -> Unit,
    accountName: String,
    onAccountNameChange: (String) -> Unit,
    error: String? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            VietQrGenerator.supportedBanks.forEach { bank ->
                FilterChip(
                    selected = selectedBin == bank.bin,
                    onClick = { onSelectBin(bank.bin) },
                    label = { Text(bank.shortName, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                )
            }
        }
        OutlinedTextField(
            value = accountNumber,
            onValueChange = { onAccountNumberChange(it.filter { ch -> ch.isLetterOrDigit() }.take(24)) },
            label = { Text("Số tài khoản ngân hàng") },
            placeholder = { Text("VD: 1023456789") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = accountName,
            onValueChange = { onAccountNameChange(it.take(40)) },
            label = { Text("Tên chủ tài khoản (tùy chọn)") },
            placeholder = { Text("VD: NGUYEN MINH ANH") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun VietQrCodeCard(
    bankBin: String,
    accountNumber: String,
    accountName: String,
    amountVnd: Long,
    memo: String,
) {
    val bank = VietQrGenerator.findBankByBin(bankBin)
    val qrBitmap = remember(bankBin, accountNumber, amountVnd, memo) {
        runCatching {
            val payload = VietQrGenerator.buildEmvPayload(
                bankBin = bankBin,
                accountNumber = accountNumber,
                amountVnd = amountVnd,
                description = memo,
            )
            VietQrGenerator.renderQrBitmap(payload, 560).asImageBitmap()
        }.getOrNull()
    }

    if (qrBitmap != null) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            shadowElevation = 2.dp,
        ) {
            Image(
                bitmap = qrBitmap,
                contentDescription = "Mã VietQR nhận tiền",
                modifier = Modifier.padding(12.dp).size(204.dp),
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "${bank?.fullName ?: "Ngân hàng ($bankBin)"} · $accountNumber",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
            if (accountName.isNotBlank()) {
                Text(
                    text = accountName.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (memo.isNotBlank()) {
                Text(
                    text = "Nội dung: $memo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 2.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = "Quét bằng mọi app ngân hàng VN · STK chỉ lưu riêng trên máy",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                )
            }
        }
    }
}
