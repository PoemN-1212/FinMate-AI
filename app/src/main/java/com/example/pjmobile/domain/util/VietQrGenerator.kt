package com.example.pjmobile.domain.util

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.text.Normalizer
import java.util.Locale

data class VietBankOption(
    val shortName: String,
    val fullName: String,
    val bin: String,
)

/**
 * 100% Offline VietQR (Napas 247 / EMVCo QR Code) generator.
 * Produces standard QR strings scannable directly by all Vietnamese banking apps
 * (VCB, MB Bank, Techcombank, BIDV, ACB, TPBank, VPBank, MoMo, ZaloPay...) with
 * pre-filled beneficiary bank BIN, account number, exact VND amount, and transfer memo.
 */
object VietQrGenerator {

    val supportedBanks: List<VietBankOption> = listOf(
        VietBankOption("VCB", "Vietcombank", "970436"),
        VietBankOption("MB", "MB Bank", "970422"),
        VietBankOption("TCB", "Techcombank", "970407"),
        VietBankOption("BIDV", "BIDV", "970418"),
        VietBankOption("VTB", "VietinBank", "970415"),
        VietBankOption("ACB", "ACB", "970416"),
        VietBankOption("TPB", "TPBank", "970423"),
        VietBankOption("VPB", "VPBank", "970432"),
        VietBankOption("AGRI", "Agribank", "970405"),
        VietBankOption("STB", "Sacombank", "970403"),
        VietBankOption("OCB", "OCB", "970448"),
        VietBankOption("VIB", "VIB", "970441"),
    )

    fun findBankByBin(bin: String): VietBankOption? =
        supportedBanks.firstOrNull { it.bin == bin.trim() }

    /** Guesses the most likely Vietnamese bank BIN from a user's wallet name (e.g. "MB Bank", "TCB"). */
    fun guessBankBinFromWalletName(walletName: String): String {
        val lower = walletName.trim().lowercase(Locale.ROOT)
        return when {
            lower.contains("vietcombank") || lower.contains("vcb") -> "970436"
            lower.contains("techcombank") || lower.contains("tcb") -> "970407"
            lower.contains("sacombank") || lower.contains("stb") -> "970403"
            lower.contains("bidv") -> "970418"
            lower.contains("vietin") || lower.contains("vtb") -> "970415"
            lower.contains("acb") -> "970416"
            lower.contains("tpbank") || lower.contains("tpb") || lower.contains("tiên phong") -> "970423"
            lower.contains("vpbank") || lower.contains("vpb") -> "970432"
            lower.contains("agribank") || lower.contains("agri") -> "970405"
            lower.contains("ocb") -> "970448"
            lower.contains("vib") -> "970441"
            lower.contains("mbbank") || Regex("""\bmb\b""").containsMatchIn(lower) -> "970422"
            else -> "970436"
        }
    }

    /**
     * Builds an official EMVCo / Napas 247 VietQR TLV payload string with CRC16-CCITT checksum.
     */
    fun buildEmvPayload(
        bankBin: String,
        accountNumber: String,
        amountVnd: Long = 0L,
        description: String = "",
    ): String {
        val cleanBin = bankBin.filter { it.isDigit() }.take(6)
        val cleanAcc = accountNumber.trim().replace(" ", "").take(32)
        require(cleanBin.length == 6) { "Mã BIN ngân hàng phải gồm đúng 6 chữ số." }
        require(cleanAcc.isNotEmpty()) { "Số tài khoản không được để trống." }

        val beneficiary = tlv("00", cleanBin) + tlv("01", cleanAcc)
        val merchantAccount = tlv("00", "A000000727") +
            tlv("01", beneficiary) +
            tlv("02", "QRIBFTTA")

        val sb = StringBuilder()
        sb.append(tlv("00", "01")) // Payload Format Indicator
        sb.append(tlv("01", if (amountVnd > 0L) "12" else "11")) // Dynamic if amount specified
        sb.append(tlv("38", merchantAccount)) // Napas VietQR Merchant Account Info
        sb.append(tlv("53", "704")) // VND currency (ISO 4217)
        if (amountVnd > 0L) {
            sb.append(tlv("54", amountVnd.toString()))
        }
        sb.append(tlv("58", "VN")) // Country code

        val cleanMemo = sanitizeAsciiMemo(description)
        if (cleanMemo.isNotEmpty()) {
            val additionalData = tlv("08", cleanMemo)
            sb.append(tlv("62", additionalData))
        }

        val bodyWithoutCrc = sb.toString() + "6304"
        val crc = crc16CcittFalse(bodyWithoutCrc)
        return bodyWithoutCrc + crc
    }

    fun renderQrBitmap(
        payload: String,
        sizePx: Int = 512,
        darkColor: Int = Color.parseColor("#0A2E2A"),
        lightColor: Int = Color.WHITE,
    ): Bitmap {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
        )
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix.get(x, y)) darkColor else lightColor
            }
        }
        bmp.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        return bmp
    }

    internal fun sanitizeAsciiMemo(raw: String): String {
        val replaced = raw.trim().replace('đ', 'd').replace('Đ', 'D')
        val decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .replace(Regex("""[^A-Za-z0-9 \-.,:/]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(50)
    }

    /** EMVCo standard CRC-16/CCITT-FALSE (poly = 0x1021, init = 0xFFFF, no final XOR). */
    internal fun crc16CcittFalse(input: String): String {
        var crc = 0xFFFF
        val bytes = input.toByteArray(Charsets.UTF_8)
        for (b in bytes) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return String.format(Locale.US, "%04X", crc)
    }

    private fun tlv(tag: String, value: String): String {
        val len = value.toByteArray(Charsets.UTF_8).size
        return "$tag${String.format(Locale.US, "%02d", len)}$value"
    }
}
