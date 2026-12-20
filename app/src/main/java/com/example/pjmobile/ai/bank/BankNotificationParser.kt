package com.example.pjmobile.ai.bank

import com.example.pjmobile.domain.model.TransactionType
import java.text.Normalizer
import java.util.Locale

data class ParsedBankNotification(
    val bankLabel: String,
    val amount: Long,
    val type: TransactionType,
    val merchantOrContent: String,
    val rawMessage: String,
)

/**
 * 100% Offline Vietnamese Bank & E-Wallet Balance Notification Parser.
 * Extracts exact amount, direction (EXPENSE/INCOME), and memo from VCB, MB Bank,
 * Techcombank, BIDV, VietinBank, ACB, TPBank, VPBank, Sacombank, MoMo, ZaloPay...
 * Rejects OTP, marketing, and balance-only notifications cleanly.
 */
object BankNotificationParser {

    val supportedPackages: Map<String, String> = mapOf(
        "com.VCB" to "Vietcombank",
        "com.mbmobile" to "MB Bank",
        "vn.com.techcombank.bb.app" to "Techcombank",
        "com.vnpay.bidv" to "BIDV",
        "com.vietinbank.ipay" to "VietinBank",
        "mobile.acb.com.vn" to "ACB",
        "com.tpb.mb.gprsandroid" to "TPBank",
        "com.vnpay.vpbankonline" to "VPBank",
        "com.sacombank.ewallet" to "Sacombank",
        "com.mservice.momotransfer" to "MoMo",
        "vn.com.vng.zalopay" to "ZaloPay",
        "com.vnpay.Agribank3g" to "Agribank",
        "vn.com.ocb.omni" to "OCB",
        "com.vib.myvib2" to "VIB",
    )

    private val ignoreKeywords = listOf(
        "ma otp", "otp ", " otp", "ma xac thuc", "verification code",
        "khuyen mai", "uu dai", "voucher", "hoan tien len den",
        "mo the ngay", "vay tieu dung", "qua tang", "chuc mung sinh nhat",
    )

    // Matches signed delta amounts like "-55,000 VND", "+15.000.000 đ", "GD: -120,000VND"
    private val signedDeltaRegex = Regex(
        """(?i)([+\-])\s*(\d{1,3}(?:[.,]\d{3})+|[1-9]\d{3,9})(?:[.,]00)?\s*(?:vnđ|vnd|đồng|dong|đ|d)?(?!\d|\p{L})""",
    )

    // Matches keyword-prefixed amounts like "giảm 250.000 VND", "thanh toán 45.000đ", "nhận 170.000đ"
    private val debitPhraseRegex = Regex(
        """(?i)(?:giam|tru|thanh toan|chi tieu|chuyen tien|da chuyen|rut tien|quet qr|mua hang)\s*:?\s*(\d{1,3}(?:[.,]\d{3})+|[1-9]\d{3,9})\s*(?:vnđ|vnd|đồng|dong|đ|d)?""",
    )
    private val creditPhraseRegex = Regex(
        """(?i)(?:tang|cong|nhan duoc|da nhan|nhan|hoan tien)\s*:?\s*(\d{1,3}(?:[.,]\d{3})+|[1-9]\d{3,9})\s*(?:vnđ|vnd|đồng|dong|đ|d)?""",
    )

    // Extracts transfer memo / merchant after standard Vietnamese bank markers
    private val contentMarkerRegex = Regex(
        """(?i)(?:nd|noi dung|ref|mo ta|dien giai|cho|tu)\s*[:\-]?\s*([^|\n]{3,80})""",
    )

    fun isSupportedPackage(packageName: String): Boolean =
        supportedPackages.containsKey(packageName)

    fun parse(
        packageName: String,
        title: String,
        body: String,
    ): ParsedBankNotification? {
        val combined = listOf(title.trim(), body.trim()).filter { it.isNotEmpty() }.joinToString(" | ")
        if (combined.length < 8) return null

        val ascii = normalizeAscii(combined)
        if (ignoreKeywords.any { ascii.contains(it) }) return null

        val bankLabel = supportedPackages[packageName]
            ?: detectBankNameFromText(ascii)
            ?: title.trim().take(24).ifBlank { "Ngân hàng" }

        // 1. Try explicit signed delta ("-55,000 VND" or "+15,000,000 VND")
        val signedMatch = signedDeltaRegex.find(combined)
        val (type, amount) = if (signedMatch != null) {
            val sign = signedMatch.groupValues[1]
            val amt = parseDigitsAmount(signedMatch.groupValues[2]) ?: return null
            val txType = if (sign == "+") TransactionType.INCOME else TransactionType.EXPENSE
            txType to amt
        } else {
            // 2. Try explicit debit/credit phrasing on accent-stripped text
            val debitMatch = debitPhraseRegex.find(ascii)
            val creditMatch = creditPhraseRegex.find(ascii)
            when {
                debitMatch != null -> {
                    val amt = parseDigitsAmount(debitMatch.groupValues[1]) ?: return null
                    TransactionType.EXPENSE to amt
                }
                creditMatch != null -> {
                    val amt = parseDigitsAmount(creditMatch.groupValues[1]) ?: return null
                    TransactionType.INCOME to amt
                }
                else -> return null
            }
        }

        if (amount !in 1_000L..1_000_000_000L) return null

        val content = extractContent(combined, bankLabel, type)
        return ParsedBankNotification(
            bankLabel = bankLabel,
            amount = amount,
            type = type,
            merchantOrContent = content,
            rawMessage = combined,
        )
    }

    private fun extractContent(combined: String, bankLabel: String, type: TransactionType): String {
        // Strip balance fragments ("SD: 12,450,000 VND" / "So du 5,100,000") before looking for memo
        val cleaned = combined.replace(
            Regex("""(?i)(?:sd|so du|số dư)\s*[:.]?\s*\d[\d.,\s]*(?:vnđ|vnd|đ)?"""),
            " ",
        )
        val match = contentMarkerRegex.findAll(cleaned).lastOrNull()
        val rawMemo = match?.groupValues?.getOrNull(1)?.trim()?.trim('.', '-', ':')
        if (!rawMemo.isNullOrBlank() && rawMemo.count { it.isLetter() } >= 2) {
            return rawMemo.replace(Regex("""\s+"""), " ").take(70)
        }
        val verb = if (type == TransactionType.INCOME) "Nhận tiền qua" else "Chi tiêu qua"
        return "$verb $bankLabel"
    }

    private fun parseDigitsAmount(rawDigits: String): Long? =
        rawDigits.replace(".", "").replace(",", "").toLongOrNull()

    private fun detectBankNameFromText(ascii: String): String? = when {
        ascii.contains("vietcombank") || ascii.contains("vcb") -> "Vietcombank"
        ascii.contains("mbbank") || ascii.contains("mb bank") -> "MB Bank"
        ascii.contains("techcombank") || ascii.contains("tcb") -> "Techcombank"
        ascii.contains("bidv") -> "BIDV"
        ascii.contains("vietinbank") -> "VietinBank"
        ascii.contains("acb") -> "ACB"
        ascii.contains("tpbank") -> "TPBank"
        ascii.contains("vpbank") -> "VPBank"
        ascii.contains("momo") -> "MoMo"
        ascii.contains("zalopay") -> "ZaloPay"
        else -> null
    }

    private fun normalizeAscii(input: String): String {
        val lowered = input.lowercase(Locale.forLanguageTag("vi-VN")).replace('đ', 'd')
        val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
