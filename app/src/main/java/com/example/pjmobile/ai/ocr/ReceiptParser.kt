package com.example.pjmobile.ai.ocr

import com.example.pjmobile.ai.nlp.VietnameseAmountParser
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class ReceiptLineItem(
    val name: String,
    val quantity: Int = 1,
    val unitPrice: Long? = null,
    val lineTotal: Long,
)

data class ParsedReceipt(
    val rawText: String,
    val merchantName: String?,
    val totalAmount: Long?,
    val receiptTimestampMs: Long?,
    val dateLabel: String?,
    val itemHints: List<String>,
    val matchedTotalLine: String?,
    val confidenceNote: String,
    val lineItems: List<ReceiptLineItem> = emptyList(),
) {
    /** Builds clean Vietnamese text sent to Module 2 (`HybridNlpEngine`) for category classification. */
    fun buildClassificationQuery(): String {
        val parts = mutableListOf<String>()
        if (!merchantName.isNullOrBlank()) parts.add(merchantName)
        if (itemHints.isNotEmpty()) parts.add(itemHints.take(4).joinToString(" "))
        if (parts.isEmpty()) {
            parts.add(rawText.lines().take(5).joinToString(" "))
        }
        val amtSuffix = totalAmount?.let { " ${it}đ" } ?: ""
        return (parts.joinToString(" ").trim() + amtSuffix).trim()
    }
}

/**
 * 3-Layer Vietnamese Receipt Parser for raw ML Kit OCR text:
 *  - Layer 1: Hard Blacklist (ignores MST, hotline, cash tendered, change, discounts, invoice IDs).
 *  - Layer 2: Priority Keyword Scoring (GRAND TOTAL / TỔNG THANH TOÁN > TỔNG CỘNG > THÀNH TIỀN),
 *             including 2-column split-line pairing when ML Kit puts label and amount on adjacent lines.
 *  - Layer 3: Safe fallback + Date (`dd/MM/yyyy`) + Merchant Name + Item hints for Module 2 NLP.
 */
object ReceiptParser {

    private val blacklistKeywords = listOf(
        // Cash tendered / change (often larger than actual total!)
        "tien khach dua", "khach dua", "tien dua", "tien thua", "tien thoi",
        "tra lai", "tien tra lai", "change", "cash tendered", "tendered",
        "tien mat nhan", "khach thanh toan", "received", "balance due",
        // Discounts / VAT / loyalty points (not final total)
        "giam gia", "chiet khau", "tiet kiem", "diem tich", "tich diem",
        "voucher", "khuyen mai", "discount", "saved", "diem thuong",
        // Non-money identifiers
        "ma so thue", "mst", "tax id", "tax code",
        "hotline", "dien thoai", "sdt", "tel:", "tel ", "phone", "fax",
        "so hd", "so phieu", "hoa don so", "so hoa don", "ma hd", "ma gd",
        "ma kh", "ma don", "order id", "invoice no", "receipt no", "pos:",
        "wifi", "wi-fi", "mat khau", "password", "pass:", "stk", "so tai khoan",
        "barcode", "so the", "card no", "website", "www.", "http",
    )

    private val tier1TotalKeywords = listOf(
        "tong thanh toan", "tong tien thanh toan", "khach phai tra",
        "phai thanh toan", "tong phai tra", "so tien thanh toan",
        "so tien phai tra", "thanh toan thuc", "tong cong thanh toan",
        "so tien chuyen", "so tien giao dich", "chuyen tien thanh cong",
        "giao dich thanh cong", "thanh toan thanh cong",
        "grand total", "net total", "amount due", "total due", "total payable",
        "total amount", "net amount",
    )

    private val tier2TotalKeywords = listOf(
        "tong cong", "tong tien", "cong tien hang", "tong hoa don",
        "tong gia tri", "cong tien", "thanh toan", "so tien", "total",
    )

    private val tier3TotalKeywords = listOf(
        "thanh tien", "tam tinh", "subtotal", "sub total", "sub-total",
    )

    private val genericHeaderSkip = listOf(
        "hoa don ban le", "hoa don ban hang", "hoa don gtgt", "hoa don tinh tien",
        "hoa don thanh toan", "phieu tinh tien", "phieu thanh toan", "bien lai",
        "chuyen tien thanh cong", "giao dich thanh cong", "thanh toan thanh cong",
        "ket qua giao dich", "chi tiet giao dich", "thong tin giao dich",
        "receipt", "invoice", "bill", "welcome", "chao mung", "cam on",
        "thank you", "ban le", "ban hang", "ngay", "gio", "thu ngan",
        "cashier", "nhan vien", "ban so", "table", "dia chi", "address",
        "mst", "ma so thue", "hotline", "sdt", "tel", "dt:", "so hd",
        "stt", "ten hang", "don gia", "so luong", "sl", "dvt", "thanh tien",
    )

    private val addressHintRegex = Regex(
        """(?i)(?:^|\s)(?:so\s+\d+|duong\s|phuong\s|quan\s|p\.\s*\d|q\.\s*\d|tp\.?\s*hcm|ho chi minh|ha noi|da nang|tang\s+\d|lau\s+\d|khu\s+pho)"""
    )

    // Dates: dd/MM/yyyy, dd-MM-yyyy, dd.MM.yyyy or yyyy-MM-dd + optional HH:mm
    private val dmyDateRegex = Regex(
        """(?<!\d)([0-3]?\d)[/\-.]([01]?\d)[/\-.](20\d{2})(?:\s+([0-2]?\d):([0-5]\d))?(?!\d)"""
    )
    private val ymdDateRegex = Regex(
        """(?<!\d)(20\d{2})[/\-.]([01]?\d)[/\-.]([0-3]?\d)(?:\s+([0-2]?\d):([0-5]\d))?(?!\d)"""
    )

    // Money formats on printed receipts:
    // 1) Grouped thousands: "185.000", "1,250,000", optional ".00"/".000" decimals or "đ"/"vnd"
    private val groupedMoneyRegex = Regex(
        """(?i)(?<!\d)(\d{1,3}(?:[.,]\d{3})+)(?:[.,]00)?\s*(?:vnđ|vnd|đồng|dong|đ|d)?(?!\d|\p{L})"""
    )
    // 2) Space-grouped thousands (common thermal OCR artifact: "185 000" or "1 250 000")
    private val spaceGroupedMoneyRegex = Regex(
        """(?i)(?<!\d)(\d{1,3}(?:\s\d{3})+)\s*(?:vnđ|vnd|đồng|dong|đ|d)?(?!\d|\p{L})"""
    )
    // 3) Plain integer VND with currency suffix or standalone 4..8 digits not starting with 0
    private val plainVndRegex = Regex(
        """(?i)(?<!\d)([1-9]\d{3,8})(?:[.,]00)?\s*(?:vnđ|vnd|đồng|dong|đ)?(?!\d|\p{L})"""
    )

    private val dateTimeStripRegex = Regex(
        """\d{1,4}[/\-.]\d{1,2}[/\-.]\d{2,4}|\d{1,2}:\d{2}(?::\d{2})?|\b0\d{8,11}\b|\b\d{10,}\b"""
    )

    private val footerSkipKeywords = listOf(
        "cam on", "hen gap lai", "thank you", "thanks", "quy khach",
        "xuat hoa don", "kiem tra lai", "doi tra", "luu y", "thue gtgt", "vat",
    )

    private val qtyPrefixRegex = Regex("""(?i)^(\d{1,2})\s*[x×*]\s*(.+)$""")
    private val qtyInlineRegex = Regex("""(?i)(?:^|\s)(?:(\d{1,2})\s*[x×*]|[x×*]\s*(\d{1,2})|sl[:\s]*(\d{1,2}))(?:\s|$)""")
    private val leadingOrderIndexRegex = Regex("""^\d{1,2}[.)]\s+""")

    fun parse(
        rawText: String,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): ParsedReceipt {
        val lines = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (lines.isEmpty()) {
            return ParsedReceipt(
                rawText = rawText,
                merchantName = null,
                totalAmount = null,
                receiptTimestampMs = null,
                dateLabel = null,
                itemHints = emptyList(),
                matchedTotalLine = null,
                confidenceNote = "Không đọc được chữ nào từ ảnh.",
            )
        }

        val normalizedLines = lines.map { normalizeAscii(it) }
        val (totalAmount, matchedLine, confidenceNote) = extractTotal(lines, normalizedLines)
        val (timestampMs, dateLabel) = extractDate(lines, timeZone)
        val merchant = extractMerchant(lines, normalizedLines)
        val lineItems = extractLineItems(lines, normalizedLines, merchant, totalAmount)
        val itemHints = if (lineItems.isNotEmpty()) {
            lineItems.map { it.name }.take(6)
        } else {
            extractItemHints(lines, normalizedLines, merchant)
        }

        return ParsedReceipt(
            rawText = rawText,
            merchantName = merchant,
            totalAmount = totalAmount,
            receiptTimestampMs = timestampMs,
            dateLabel = dateLabel,
            itemHints = itemHints,
            matchedTotalLine = matchedLine,
            confidenceNote = confidenceNote,
            lineItems = lineItems,
        )
    }

    private fun extractTotal(
        lines: List<String>,
        normLines: List<String>,
    ): Triple<Long?, String?, String> {
        data class Candidate(
            val amount: Long,
            val score: Int,
            val lineIndex: Int,
            val sourceLine: String,
            val reason: String,
        )

        val candidates = mutableListOf<Candidate>()

        for (i in lines.indices) {
            val norm = normLines[i]
            if (isBlacklisted(norm)) continue

            val tierScore = totalKeywordScore(norm)
            if (tierScore > 0) {
                val sameLineValues = extractMoneyValuesFromLine(lines[i])
                if (sameLineValues.isNotEmpty()) {
                    // Rightmost value on a total line is the grand total (left value can be qty)
                    candidates.add(
                        Candidate(
                            amount = sameLineValues.last(),
                            score = tierScore,
                            lineIndex = i,
                            sourceLine = lines[i],
                            reason = "Khớp từ khóa tổng tiền",
                        ),
                    )
                } else {
                    // Handle 2-column ML Kit split: label on line i, amount on line i+1 / i+2 / i-1
                    val offsets = listOf(1 to -5, 2 to -12, -1 to -15)
                    for ((offset, penalty) in offsets) {
                        val j = i + offset
                        if (j !in lines.indices) continue
                        if (isBlacklisted(normLines[j])) continue
                        if (totalKeywordScore(normLines[j]) > 0 && offset > 0) continue
                        val neighborVals = extractMoneyValuesFromLine(lines[j])
                        // Prefer lines that are mostly numeric (typical right-column total cell)
                        if (neighborVals.isNotEmpty() && isMostlyNumericLine(lines[j])) {
                            candidates.add(
                                Candidate(
                                    amount = neighborVals.last(),
                                    score = tierScore + penalty,
                                    lineIndex = j,
                                    sourceLine = "${lines[i]} → ${lines[j]}",
                                    reason = "Ghép dòng tổng tiền 2 cột",
                                ),
                            )
                            break
                        }
                    }
                }
            }
        }

        if (candidates.isNotEmpty()) {
            // Highest score wins; on tie, prefer bottom-most line (Grand Total appears below Subtotal)
            val best = candidates.maxWith(
                compareBy<Candidate> { it.score }
                    .thenBy { it.lineIndex }
                    .thenBy { it.amount },
            )
            return Triple(best.amount, best.sourceLine, best.reason)
        }

        // Layer 3 fallback: no total keyword matched -> pick largest plausible formatted amount
        // outside blacklisted lines (preferring lines in lower 60% of receipt)
        var bestFallbackAmount: Long? = null
        var bestFallbackLine: String? = null
        var bestFallbackScore = -1L

        for (i in lines.indices) {
            if (isBlacklisted(normLines[i])) continue
            val vals = extractMoneyValuesFromLine(lines[i])
            if (vals.isEmpty()) continue
            val maxOnLine = vals.max()
            val hasSepOrCurrency = lines[i].contains('.') || lines[i].contains(',') ||
                lines[i].contains('đ', ignoreCase = true) || normLines[i].contains("vnd")
            val bonus = if (hasSepOrCurrency) 2L else 1L
            val weighted = maxOnLine * bonus
            if (weighted > bestFallbackScore) {
                bestFallbackScore = weighted
                bestFallbackAmount = maxOnLine
                bestFallbackLine = lines[i]
            }
        }

        return if (bestFallbackAmount != null) {
            Triple(bestFallbackAmount, bestFallbackLine, "Ước lượng từ số tiền lớn nhất (hóa đơn thiếu chữ Tổng)")
        } else {
            Triple(null, null, "Chưa nhận diện được tổng tiền — bạn nhập giúp số tiền nhé.")
        }
    }

    private fun extractDate(
        lines: List<String>,
        timeZone: TimeZone,
    ): Pair<Long?, String?> {
        for (line in lines) {
            dmyDateRegex.find(line)?.let { m ->
                val day = m.groupValues[1].toIntOrNull() ?: return@let
                val month = m.groupValues[2].toIntOrNull() ?: return@let
                val year = m.groupValues[3].toIntOrNull() ?: return@let
                val hour = m.groupValues[4].toIntOrNull() ?: 12
                val minute = m.groupValues[5].toIntOrNull() ?: 0
                buildSafeTimestamp(year, month, day, hour, minute, timeZone)?.let { ts ->
                    val label = "%02d/%02d/%04d".format(Locale.US, day, month, year)
                    return ts to label
                }
            }
            ymdDateRegex.find(line)?.let { m ->
                val year = m.groupValues[1].toIntOrNull() ?: return@let
                val month = m.groupValues[2].toIntOrNull() ?: return@let
                val day = m.groupValues[3].toIntOrNull() ?: return@let
                val hour = m.groupValues[4].toIntOrNull() ?: 12
                val minute = m.groupValues[5].toIntOrNull() ?: 0
                buildSafeTimestamp(year, month, day, hour, minute, timeZone)?.let { ts ->
                    val label = "%02d/%02d/%04d".format(Locale.US, day, month, year)
                    return ts to label
                }
            }
        }
        return null to null
    }

    private fun buildSafeTimestamp(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        timeZone: TimeZone,
    ): Long? {
        if (year !in 2020..2035 || month !in 1..12 || day !in 1..31) return null
        val cal = Calendar.getInstance(timeZone).apply {
            isLenient = false
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return runCatching { cal.timeInMillis }.getOrNull()
    }

    private fun extractMerchant(lines: List<String>, normLines: List<String>): String? {
        // Bank transfer screenshot shortcut: prefer "Nội dung chuyển tiền" / "Người thụ hưởng"
        for (i in lines.indices) {
            val norm = normLines[i]
            val isTransferMemo = norm.startsWith("noi dung") || norm.startsWith("loi nhan") ||
                norm.startsWith("ten nguoi nhan") || norm.startsWith("nguoi thu huong") ||
                norm.startsWith("den tai khoan")
            if (isTransferMemo) {
                val afterColon = lines[i].substringAfter(':', "").trim()
                if (afterColon.length >= 3 && !isMostlyNumericLine(afterColon)) {
                    return afterColon.take(60)
                }
                if (i + 1 < lines.size && lines[i + 1].length >= 3 && !isMostlyNumericLine(lines[i + 1])) {
                    return lines[i + 1].trim().take(60)
                }
            }
        }
        val scanLimit = minOf(lines.size, 6)
        for (i in 0 until scanLimit) {
            val raw = lines[i]
            val norm = normLines[i]
            if (raw.length < 3 || raw.length > 60) continue
            if (isBlacklisted(norm)) continue
            if (isMostlyNumericLine(raw)) continue
            // Lines starting with street/address prefixes are addresses, not store names;
            // however branch titles like "BÁCH HÓA XANH - CHI NHÁNH Q.3" should be kept!
            val isBranchTitle = norm.contains("chi nhanh") || norm.contains(" - cn")
            if (!isBranchTitle && addressHintRegex.containsMatchIn(norm)) continue
            if (extractMoneyValuesFromLine(raw).isNotEmpty()) continue
            if (dmyDateRegex.containsMatchIn(raw) || ymdDateRegex.containsMatchIn(raw)) continue
            if (norm == "hoa don" || genericHeaderSkip.any { kw -> norm == kw || norm.startsWith("$kw ") || norm.startsWith("$kw:") }) {
                continue
            }
            val letterCount = raw.count { it.isLetter() }
            if (letterCount >= 3) {
                return raw.replace(Regex("""\s+"""), " ").trim()
            }
        }
        return lines.firstOrNull()?.take(50)
    }

    private fun extractItemHints(
        lines: List<String>,
        normLines: List<String>,
        merchant: String?,
    ): List<String> {
        val hints = mutableListOf<String>()
        for (i in lines.indices) {
            val raw = lines[i]
            val norm = normLines[i]
            if (raw == merchant) continue
            if (isBlacklisted(norm)) continue
            if (totalKeywordScore(norm) > 0) continue
            if (addressHintRegex.containsMatchIn(norm)) continue
            if (genericHeaderSkip.any { norm.startsWith(it) }) continue
            if (isMostlyNumericLine(raw)) continue
            val letters = raw.count { it.isLetter() }
            if (letters < 3) continue
            // Clean trailing price digits to keep clean item text for NLP
            val cleaned = dateTimeStripRegex.replace(raw, " ")
                .replace(groupedMoneyRegex, " ")
                .replace(plainVndRegex, " ")
                .replace(Regex("""\s+"""), " ")
                .trim(' ', '-', ':', '*', '.')
            if (cleaned.length >= 3) {
                hints.add(cleaned)
                if (hints.size >= 5) break
            }
        }
        return hints
    }

    /**
     * Extracts individual product rows (`ReceiptLineItem`) from supermarket/cafe receipts,
     * supporting both single-line ("Thịt heo ba rọi 95.000") and 2-line thermal formats
     * ("Sữa tươi Vinamilk" + "2 x 38.000  76.000").
     */
    private fun extractLineItems(
        lines: List<String>,
        normLines: List<String>,
        merchant: String?,
        totalAmount: Long?,
    ): List<ReceiptLineItem> {
        val items = mutableListOf<ReceiptLineItem>()
        val maxReasonable = totalAmount?.let { (it * 1.15).toLong().coerceAtLeast(100_000L) } ?: 50_000_000L

        var i = 0
        while (i < lines.size) {
            val raw = lines[i]
            val norm = normLines[i]

            if (isNonItemLine(raw, norm, merchant)) {
                i++
                continue
            }

            val moneyVals = extractMoneyValuesFromLine(raw)
            if (moneyVals.isNotEmpty() && !isMostlyNumericLine(raw)) {
                // Single-line item: product name + optional qty + price(s)
                val lineTotal = moneyVals.last()
                if (lineTotal in 1_000L..maxReasonable) {
                    val parsedQty = extractQuantity(raw)
                    val cleanName = cleanItemName(raw)
                    if (cleanName.length >= 2 && cleanName.count { it.isLetter() } >= 2) {
                        val unitPrice = when {
                            moneyVals.size >= 2 -> moneyVals[moneyVals.size - 2]
                            parsedQty > 1 -> lineTotal / parsedQty
                            else -> null
                        }
                        items.add(
                            ReceiptLineItem(
                                name = cleanName,
                                quantity = parsedQty,
                                unitPrice = unitPrice,
                                lineTotal = lineTotal,
                            ),
                        )
                    }
                }
                i++
                continue
            }

            // 2-line item: line i is product title (letters, no price), line i+1 is qty x unitPrice lineTotal
            if (moneyVals.isEmpty() && !isMostlyNumericLine(raw) && i + 1 < lines.size) {
                val nextRaw = lines[i + 1]
                val nextNorm = normLines[i + 1]
                if (!isBlacklisted(nextNorm) && totalKeywordScore(nextNorm) == 0 && !dmyDateRegex.containsMatchIn(nextRaw)) {
                    val nextMoney = extractMoneyValuesFromLine(nextRaw)
                    if (nextMoney.isNotEmpty() && (isMostlyNumericLine(nextRaw) || qtyInlineRegex.containsMatchIn(nextRaw))) {
                        val lineTotal = nextMoney.last()
                        val cleanName = cleanItemName(raw)
                        if (lineTotal in 1_000L..maxReasonable && cleanName.length >= 2 && cleanName.count { it.isLetter() } >= 2) {
                            val qty = extractQuantity(nextRaw).takeIf { it > 1 } ?: extractQuantity(raw)
                            val unitPrice = when {
                                nextMoney.size >= 2 -> nextMoney[nextMoney.size - 2]
                                qty > 1 -> lineTotal / qty
                                else -> null
                            }
                            items.add(
                                ReceiptLineItem(
                                    name = cleanName,
                                    quantity = qty,
                                    unitPrice = unitPrice,
                                    lineTotal = lineTotal,
                                ),
                            )
                            i += 2
                            continue
                        }
                    }
                }
            }

            i++
        }
        return items.take(25)
    }

    private fun isNonItemLine(raw: String, norm: String, merchant: String?): Boolean {
        if (merchant != null && raw.equals(merchant, ignoreCase = true)) return true
        if (isBlacklisted(norm)) return true
        if (totalKeywordScore(norm) > 0) return true
        if (dmyDateRegex.containsMatchIn(raw) || ymdDateRegex.containsMatchIn(raw)) return true
        if (addressHintRegex.containsMatchIn(norm)) return true
        if (norm == "hoa don" || genericHeaderSkip.any { kw -> norm == kw || norm.startsWith("$kw ") || norm.startsWith("$kw:") }) {
            return true
        }
        if (footerSkipKeywords.any { norm.contains(it) }) return true
        return false
    }

    private fun extractQuantity(raw: String): Int {
        qtyPrefixRegex.find(raw.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { q ->
            if (q in 1..99) return q
        }
        qtyInlineRegex.find(raw)?.let { m ->
            val q = listOf(1, 2, 3).firstNotNullOfOrNull { idx -> m.groupValues.getOrNull(idx)?.toIntOrNull() }
            if (q != null && q in 1..99) return q
        }
        return 1
    }

    private fun cleanItemName(raw: String): String {
        var s = raw.trim()
        s = leadingOrderIndexRegex.replace(s, "")
        qtyPrefixRegex.find(s)?.let { m -> s = m.groupValues[2] }
        s = dateTimeStripRegex.replace(s, " ")
        s = groupedMoneyRegex.replace(s, " ")
        s = spaceGroupedMoneyRegex.replace(s, " ")
        s = plainVndRegex.replace(s, " ")
        s = qtyInlineRegex.replace(s, " ")
        s = s.replace(Regex("""\s+"""), " ")
        return s.trim(' ', '-', ':', '*', '.', '/', 'x', 'X', '×')
    }

    internal fun extractMoneyValuesFromLine(rawLine: String): List<Long> {
        val cleaned = dateTimeStripRegex.replace(rawLine, " ")
        val found = mutableListOf<Pair<Int, Long>>()

        // 1. Grouped thousands: "185.000", "1,250,000đ"
        for (m in groupedMoneyRegex.findAll(cleaned)) {
            val digits = m.groupValues[1].replace(".", "").replace(",", "")
            val v = digits.toLongOrNull()
            if (v != null && v in 1_000L..500_000_000L) {
                found.add(m.range.first to v)
            }
        }

        // 2. Space-grouped thousands ("185 000") if not already covered
        for (m in spaceGroupedMoneyRegex.findAll(cleaned)) {
            if (found.any { it.first in m.range }) continue
            val digits = m.groupValues[1].replace(" ", "")
            val v = digits.toLongOrNull()
            if (v != null && v in 1_000L..500_000_000L) {
                found.add(m.range.first to v)
            }
        }

        // 3. Plain VND numbers ("45000", "120000đ") if not already matched
        if (found.isEmpty()) {
            for (m in plainVndRegex.findAll(cleaned)) {
                val v = m.groupValues[1].toLongOrNull()
                if (v != null && v in 1_000L..500_000_000L && v !in 2020L..2035L) {
                    found.add(m.range.first to v)
                }
            }
        }

        // 4. Shorthand fallback ("45k", "1tr2")
        if (found.isEmpty()) {
            VietnameseAmountParser.extractAmount(cleaned).first?.let { amt ->
                if (amt in 1_000L..500_000_000L) found.add(0 to amt)
            }
        }

        return found.sortedBy { it.first }.map { it.second }
    }

    private fun totalKeywordScore(normLine: String): Int {
        if (tier1TotalKeywords.any { normLine.contains(it) }) return 100
        if (tier3TotalKeywords.any { normLine.contains(it) }) return 60
        for (kw in tier2TotalKeywords) {
            if (kw == "total") {
                if (Regex("""\btotal\b""").containsMatchIn(normLine)) return 85
            } else if (normLine.contains(kw)) {
                return 85
            }
        }
        return 0
    }

    private fun isBlacklisted(normLine: String): Boolean {
        // Never blacklist lines explicitly stating final payable amount
        if (tier1TotalKeywords.any { normLine.contains(it) }) return false
        return blacklistKeywords.any { kw -> normLine.contains(kw) }
    }

    private fun isMostlyNumericLine(raw: String): Boolean {
        val letters = raw.count { it.isLetter() }
        val digits = raw.count { it.isDigit() }
        if (digits == 0) return false
        // Allow currency letters ("d", "vnd", "k") without disqualifying numeric line
        val strippedCurrency = normalizeAscii(raw)
            .replace("vnd", "")
            .replace("dong", "")
            .replace("d", "")
            .replace("k", "")
        val remainingLetters = strippedCurrency.count { it.isLetter() }
        return remainingLetters <= 1 && digits >= 3 && letters <= 4
    }

    internal fun normalizeAscii(input: String): String {
        val lowered = input.lowercase(Locale.forLanguageTag("vi-VN"))
            .replace('đ', 'd')
        val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
