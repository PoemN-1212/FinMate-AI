package com.example.pjmobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pjmobile.domain.model.DebtRecord
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.VietQrGenerator

/**
 * 100% Offline VietQR EMVCo/Napas 247 Dialog for Debt & Split-Bill collection.
 * Generates a real scannable banking QR code pre-filled with bank BIN, STK, exact VND amount & memo.
 */
@Composable
fun VietQrCollectDialog(
    debt: DebtRecord,
    savedBankBin: String,
    savedAccountNumber: String,
    savedAccountName: String,
    onSaveBankProfile: (bankBin: String, accountNumber: String, accountName: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var editingProfile by remember { mutableStateOf(savedAccountNumber.isBlank()) }
    var selectedBin by remember(savedBankBin) { mutableStateOf(savedBankBin.ifBlank { "970436" }) }
    var accountNum by remember(savedAccountNumber) { mutableStateOf(savedAccountNumber) }
    var accountName by remember(savedAccountName) { mutableStateOf(savedAccountName) }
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
                Text(if (editingProfile) "Thiết lập TK nhận VietQR" else "VietQR thu tiền · 100% Offline")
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
                        text = "Nhập 1 lần ngân hàng & STK của bạn — FinMate tạo mã VietQR chuẩn Napas 247 ngay trên máy (không cần mạng).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        VietQrGenerator.supportedBanks.forEach { bank ->
                            FilterChip(
                                selected = selectedBin == bank.bin,
                                onClick = { selectedBin = bank.bin },
                                label = { Text(bank.shortName, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = accountNum,
                        onValueChange = { accountNum = it.filter { ch -> ch.isLetterOrDigit() }.take(24); error = null },
                        label = { Text("Số tài khoản ngân hàng") },
                        placeholder = { Text("VD: 1023456789") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = accountName,
                        onValueChange = { accountName = it },
                        label = { Text("Tên chủ tài khoản (tùy chọn)") },
                        placeholder = { Text("VD: NGUYEN MINH ANH") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error != null) {
                        Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    val bank = VietQrGenerator.findBankByBin(selectedBin)
                    val qrBitmap = remember(selectedBin, accountNum, debt.amount, memo) {
                        runCatching {
                            val payload = VietQrGenerator.buildEmvPayload(
                                bankBin = selectedBin,
                                accountNumber = accountNum,
                                amountVnd = debt.amount,
                                description = memo,
                            )
                            VietQrGenerator.renderQrBitmap(payload, 560).asImageBitmap()
                        }.getOrNull()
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

                    if (qrBitmap != null) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        ) {
                            Box(modifier = Modifier.padding(14.dp)) {
                                Image(
                                    bitmap = qrBitmap,
                                    contentDescription = "Mã VietQR chuyển khoản",
                                    modifier = Modifier.size(210.dp).clip(RoundedCornerShape(8.dp)),
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "${bank?.fullName ?: "BIN $selectedBin"} · $accountNum",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                            if (accountName.isNotBlank()) {
                                Text(accountName, style = MaterialTheme.typography.labelMedium)
                            }
                            Text(
                                text = "Nội dung: $memo",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    Text(
                        text = "Đưa bạn bè quét bằng VCB, MB, TCB, MoMo, ZaloPay... sẽ tự điền sẵn đúng số tiền & nội dung!",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
        confirmButton = {
            if (editingProfile) {
                Button(
                    onClick = {
                        if (accountNum.trim().length < 5) {
                            error = "Vui lòng nhập số tài khoản hợp lệ (tối thiểu 5 ký tự)."
                            return@Button
                        }
                        onSaveBankProfile(selectedBin, accountNum.trim(), accountName.trim())
                        editingProfile = false
                    },
                ) { Text("Lưu & Tạo QR") }
            } else {
                TextButton(onClick = onDismiss) { Text("Xong", fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = {
            if (!editingProfile) {
                TextButton(onClick = { editingProfile = true }) {
                    Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Đổi STK")
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Hủy") }
            }
        },
    )
}
