package com.example.pjmobile.data.backup

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.pjmobile.domain.model.BudgetProgress
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.CategorySummary
import com.example.pjmobile.domain.model.Transaction
import com.example.pjmobile.domain.model.TransactionType
import com.example.pjmobile.domain.model.YearMonthKey
import com.example.pjmobile.domain.util.CurrencyFormatter
import com.example.pjmobile.domain.util.DateTimeUtils
import java.io.OutputStream
import kotlin.math.abs

data class MonthlyPdfReportData(
    val userName: String,
    val userEmail: String,
    val yearMonth: YearMonthKey,
    val cumulativeBalance: Long,
    val monthIncome: Long,
    val monthExpense: Long,
    val categoryBreakdown: List<CategorySummary>,
    val budgetProgress: List<BudgetProgress>,
    val openLendTotal: Long,
    val openBorrowTotal: Long,
    val transactions: List<Transaction>,
    val generatedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Native Android `PdfDocument` generator for A4 Monthly Financial Summary Reports:
 *  - Header banner + KPI Summary cards (Thu, Chi, Ròng, Tiết kiệm %)
 *  - Vector Donut Chart + Category Breakdown bars drawn directly on Canvas
 *  - Monthly Budget Progress bars (Green / Amber >=80% / Red >100%)
 *  - Debt Summary strip (if open debts exist)
 *  - Multi-page paginated Transaction Ledger table
 * Zero third-party library bloat; 100% Offline.
 */
object MonthlyPdfReportGenerator {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 32f
    private const val CONTENT_W = PAGE_W - MARGIN * 2

    private val colorPrimary = Color.parseColor("#0D4640")
    private val colorPrimaryLight = Color.parseColor("#E6F4F1")
    private val colorIncome = Color.parseColor("#059669")
    private val colorExpense = Color.parseColor("#DC2626")
    private val colorWarning = Color.parseColor("#D97706")
    private val colorSlate900 = Color.parseColor("#0F172A")
    private val colorSlate600 = Color.parseColor("#475569")
    private val colorBorder = Color.parseColor("#E2E8F0")
    private val colorRowAlt = Color.parseColor("#F8FAFC")

    fun generate(data: MonthlyPdfReportData, output: OutputStream): Int {
        val doc = PdfDocument()
        var pageNum = 1

        fun startNewPage(): Pair<PdfDocument.Page, Canvas> {
            val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create()
            val page = doc.startPage(info)
            return page to page.canvas
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            color = colorSlate900
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            color = colorSlate900
        }

        fun drawFooter(canvas: Canvas, num: Int) {
            strokePaint.color = colorBorder
            strokePaint.strokeWidth = 0.8f
            canvas.drawLine(MARGIN, PAGE_H - 36f, PAGE_W - MARGIN, PAGE_H - 36f, strokePaint)
            bodyPaint.textSize = 8.5f
            bodyPaint.color = colorSlate600
            bodyPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(
                "FinMate AI · Báo cáo tạo hoàn toàn ngoại tuyến (${DateTimeUtils.formatDateTime(data.generatedAtMs)})",
                MARGIN,
                PAGE_H - 20f,
                bodyPaint,
            )
            bodyPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("Trang $num", PAGE_W - MARGIN, PAGE_H - 20f, bodyPaint)
            bodyPaint.textAlign = Paint.Align.LEFT
        }

        var (page, canvas) = startNewPage()
        var y = MARGIN

        // 1. Header Banner
        fillPaint.color = colorPrimary
        canvas.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + 74f), 12f, 12f, fillPaint)
        titlePaint.color = Color.WHITE
        titlePaint.textSize = 16f
        canvas.drawText(
            "FINMATE AI — BÁO CÁO TÀI CHÍNH ${data.yearMonth.displayLabel().uppercase()}",
            MARGIN + 16f,
            y + 28f,
            titlePaint,
        )
        bodyPaint.color = Color.parseColor("#CCFBF1")
        bodyPaint.textSize = 10f
        canvas.drawText("Tài khoản: ${data.userName} (${data.userEmail})", MARGIN + 16f, y + 47f, bodyPaint)
        canvas.drawText(
            "Tổng số dư hiện tại: ${CurrencyFormatter.formatBalance(data.cumulativeBalance)} · Số giao dịch tháng: ${data.transactions.size}",
            MARGIN + 16f,
            y + 62f,
            bodyPaint,
        )
        y += 88f

        // 2. KPI Cards (4 equal tiles)
        val monthNet = data.monthIncome - data.monthExpense
        val savingsRate = if (data.monthIncome > 0L) {
            (((data.monthIncome - data.monthExpense).toDouble() / data.monthIncome.toDouble()) * 100.0).toInt()
        } else null
        val kpis = listOf(
            Triple("TỔNG THU THÁNG", CurrencyFormatter.formatVnd(data.monthIncome), colorIncome),
            Triple("TỔNG CHI THÁNG", CurrencyFormatter.formatVnd(data.monthExpense), colorExpense),
            Triple(
                "CHÊNH LỆCH RÒNG",
                "${if (monthNet >= 0) "+" else "-"}${CurrencyFormatter.formatVnd(abs(monthNet))}",
                if (monthNet >= 0) colorIncome else colorExpense,
            ),
            Triple("TỶ LỆ TIẾT KIỆM", savingsRate?.let { "$it%" } ?: "—", colorPrimary),
        )
        val gap = 8f
        val tileW = (CONTENT_W - gap * 3) / 4f
        kpis.forEachIndexed { idx, (label, value, accent) ->
            val left = MARGIN + idx * (tileW + gap)
            val rect = RectF(left, y, left + tileW, y + 54f)
            fillPaint.color = colorRowAlt
            canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
            strokePaint.color = colorBorder
            strokePaint.strokeWidth = 1f
            canvas.drawRoundRect(rect, 8f, 8f, strokePaint)

            bodyPaint.color = colorSlate600
            bodyPaint.textSize = 8f
            canvas.drawText(label, left + 9f, y + 18f, bodyPaint)
            titlePaint.color = accent
            titlePaint.textSize = 11.5f
            canvas.drawText(ellipsize(value, titlePaint, tileW - 16f), left + 9f, y + 39f, titlePaint)
        }
        y += 68f

        // 3. Spending Breakdown Donut Chart + Legend
        titlePaint.color = colorSlate900
        titlePaint.textSize = 12.5f
        canvas.drawText("1. Cơ cấu chi tiêu theo danh mục", MARGIN, y + 12f, titlePaint)
        y += 20f

        if (data.categoryBreakdown.isEmpty()) {
            bodyPaint.color = colorSlate600
            bodyPaint.textSize = 10f
            canvas.drawText("Chưa có khoản chi tiêu nào trong tháng này.", MARGIN, y + 14f, bodyPaint)
            y += 28f
        } else {
            val chartBoxH = maxOf(128f, data.categoryBreakdown.take(6).size * 22f + 16f)
            val boxRect = RectF(MARGIN, y, PAGE_W - MARGIN, y + chartBoxH)
            fillPaint.color = Color.WHITE
            canvas.drawRoundRect(boxRect, 10f, 10f, fillPaint)
            strokePaint.color = colorBorder
            strokePaint.strokeWidth = 1f
            canvas.drawRoundRect(boxRect, 10f, 10f, strokePaint)

            // Donut on left
            val donutCx = MARGIN + 68f
            val donutCy = y + chartBoxH / 2f
            val donutR = 46f
            val arcRect = RectF(donutCx - donutR, donutCy - donutR, donutCx + donutR, donutCy + donutR)
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 18f
            }
            var startAngle = -90f
            for (item in data.categoryBreakdown) {
                val sweep = (item.percentage * 360f).coerceAtLeast(2f)
                arcPaint.color = categoryColorInt(item.category)
                canvas.drawArc(arcRect, startAngle, sweep - 1f, false, arcPaint)
                startAngle += sweep
            }
            bodyPaint.color = colorSlate600
            bodyPaint.textSize = 7.5f
            bodyPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("Tổng chi", donutCx, donutCy - 2f, bodyPaint)
            titlePaint.color = colorSlate900
            titlePaint.textSize = 9.5f
            titlePaint.textAlign = Paint.Align.CENTER
            canvas.drawText(CurrencyFormatter.formatCompact(data.monthExpense), donutCx, donutCy + 11f, titlePaint)
            bodyPaint.textAlign = Paint.Align.LEFT
            titlePaint.textAlign = Paint.Align.LEFT

            // Legend + horizontal bars on right
            val legX = MARGIN + 142f
            val legW = CONTENT_W - 156f
            var ly = y + 18f
            for (item in data.categoryBreakdown.take(6)) {
                val catColor = categoryColorInt(item.category)
                fillPaint.color = catColor
                canvas.drawCircle(legX + 5f, ly - 3f, 4f, fillPaint)

                bodyPaint.color = colorSlate900
                bodyPaint.textSize = 9.5f
                canvas.drawText(item.category.displayName, legX + 15f, ly, bodyPaint)

                val pctInt = (item.percentage * 100f).toInt()
                val rightText = "${CurrencyFormatter.formatVnd(item.totalAmount)} ($pctInt%)"
                bodyPaint.textAlign = Paint.Align.RIGHT
                bodyPaint.color = colorSlate600
                canvas.drawText(rightText, legX + legW, ly, bodyPaint)
                bodyPaint.textAlign = Paint.Align.LEFT

                // Thin mini bar
                val barY = ly + 4f
                fillPaint.color = colorBorder
                canvas.drawRoundRect(RectF(legX + 15f, barY, legX + legW, barY + 4.5f), 2f, 2f, fillPaint)
                fillPaint.color = catColor
                val fillW = ((legW - 15f) * item.percentage.coerceIn(0f, 1f)).coerceAtLeast(4f)
                canvas.drawRoundRect(RectF(legX + 15f, barY, legX + 15f + fillW, barY + 4.5f), 2f, 2f, fillPaint)

                ly += 21f
            }
            y += chartBoxH + 14f
        }

        // 4. Budget Progress
        if (data.budgetProgress.isNotEmpty()) {
            titlePaint.color = colorSlate900
            titlePaint.textSize = 12.5f
            canvas.drawText("2. Tình hình hạn mức ngân sách tháng", MARGIN, y + 12f, titlePaint)
            y += 22f

            for (bp in data.budgetProgress.take(6)) {
                val barColor = when {
                    bp.isOverBudget -> colorExpense
                    bp.isWarning -> colorWarning
                    else -> colorPrimary
                }
                bodyPaint.color = colorSlate900
                bodyPaint.textSize = 9.5f
                canvas.drawText(bp.budget.category.displayName, MARGIN, y + 9f, bodyPaint)

                bodyPaint.textAlign = Paint.Align.RIGHT
                bodyPaint.color = barColor
                canvas.drawText(
                    "${CurrencyFormatter.formatVnd(bp.spentAmount)} / ${CurrencyFormatter.formatVnd(bp.budget.limitAmount)} (${bp.percentInt}%)",
                    PAGE_W - MARGIN,
                    y + 9f,
                    bodyPaint,
                )
                bodyPaint.textAlign = Paint.Align.LEFT

                fillPaint.color = colorBorder
                canvas.drawRoundRect(RectF(MARGIN, y + 13f, PAGE_W - MARGIN, y + 19f), 3f, 3f, fillPaint)
                fillPaint.color = barColor
                val wFill = (CONTENT_W * bp.ratio.coerceIn(0f, 1f)).coerceAtLeast(3f)
                canvas.drawRoundRect(RectF(MARGIN, y + 13f, MARGIN + wFill, y + 19f), 3f, 3f, fillPaint)
                y += 26f
            }
            y += 6f
        }

        // 5. Open Debts summary strip (if any)
        if (data.openLendTotal > 0L || data.openBorrowTotal > 0L) {
            fillPaint.color = colorPrimaryLight
            canvas.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + 28f), 8f, 8f, fillPaint)
            bodyPaint.color = colorPrimary
            bodyPaint.textSize = 9.5f
            canvas.drawText(
                "Sổ nợ đang mở:  Họ nợ mình ${CurrencyFormatter.formatVnd(data.openLendTotal)}   |   Mình nợ họ ${CurrencyFormatter.formatVnd(data.openBorrowTotal)}",
                MARGIN + 12f,
                y + 18f,
                bodyPaint,
            )
            y += 38f
        }

        // 6. Transaction Detail Table (auto-paginated)
        fun drawTableHeader(c: Canvas, topY: Float): Float {
            fillPaint.color = colorPrimary
            c.drawRoundRect(RectF(MARGIN, topY, PAGE_W - MARGIN, topY + 22f), 5f, 5f, fillPaint)
            titlePaint.color = Color.WHITE
            titlePaint.textSize = 8.8f
            c.drawText("Ngày", MARGIN + 8f, topY + 14.5f, titlePaint)
            c.drawText("Danh mục", MARGIN + 72f, topY + 14.5f, titlePaint)
            c.drawText("Ghi chú", MARGIN + 158f, topY + 14.5f, titlePaint)
            c.drawText("Nguồn", MARGIN + 372f, topY + 14.5f, titlePaint)
            titlePaint.textAlign = Paint.Align.RIGHT
            c.drawText("Số tiền", PAGE_W - MARGIN - 8f, topY + 14.5f, titlePaint)
            titlePaint.textAlign = Paint.Align.LEFT
            return topY + 24f
        }

        if (y > PAGE_H - 120f) {
            drawFooter(canvas, pageNum)
            doc.finishPage(page)
            pageNum++
            val next = startNewPage()
            page = next.first
            canvas = next.second
            y = MARGIN
        }

        val sectionNum = if (data.budgetProgress.isNotEmpty()) "3" else "2"
        titlePaint.color = colorSlate900
        titlePaint.textSize = 12.5f
        canvas.drawText("$sectionNum. Chi tiết giao dịch trong tháng (${data.transactions.size})", MARGIN, y + 12f, titlePaint)
        y += 20f
        y = drawTableHeader(canvas, y)

        val rowH = 20f
        data.transactions.forEachIndexed { idx, tx ->
            if (y + rowH > PAGE_H - 46f) {
                drawFooter(canvas, pageNum)
                doc.finishPage(page)
                pageNum++
                val next = startNewPage()
                page = next.first
                canvas = next.second
                y = MARGIN
                y = drawTableHeader(canvas, y)
            }

            if (idx % 2 == 1) {
                fillPaint.color = colorRowAlt
                canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + rowH, fillPaint)
            }

            bodyPaint.textSize = 8.5f
            bodyPaint.color = colorSlate600
            canvas.drawText(DateTimeUtils.formatShortDate(tx.timestamp), MARGIN + 8f, y + 13.5f, bodyPaint)
            bodyPaint.color = colorSlate900
            canvas.drawText(ellipsize(tx.category.displayName, bodyPaint, 80f), MARGIN + 72f, y + 13.5f, bodyPaint)
            canvas.drawText(ellipsize(tx.note.ifBlank { tx.category.displayName }, bodyPaint, 206f), MARGIN + 158f, y + 13.5f, bodyPaint)
            bodyPaint.color = colorSlate600
            canvas.drawText(tx.source.displayName, MARGIN + 372f, y + 13.5f, bodyPaint)

            val amountText = when (tx.type) {
                TransactionType.INCOME -> "+${CurrencyFormatter.formatVnd(tx.amount)}"
                TransactionType.EXPENSE -> "-${CurrencyFormatter.formatVnd(tx.amount)}"
                TransactionType.TRANSFER -> "⇄ ${CurrencyFormatter.formatVnd(tx.amount)}"
            }
            titlePaint.textSize = 8.8f
            titlePaint.textAlign = Paint.Align.RIGHT
            titlePaint.color = when (tx.type) {
                TransactionType.INCOME -> colorIncome
                TransactionType.EXPENSE -> colorExpense
                TransactionType.TRANSFER -> colorSlate600
            }
            canvas.drawText(amountText, PAGE_W - MARGIN - 8f, y + 13.5f, titlePaint)
            titlePaint.textAlign = Paint.Align.LEFT

            strokePaint.color = colorBorder
            strokePaint.strokeWidth = 0.5f
            canvas.drawLine(MARGIN, y + rowH, PAGE_W - MARGIN, y + rowH, strokePaint)
            y += rowH
        }

        drawFooter(canvas, pageNum)
        doc.finishPage(page)

        try {
            doc.writeTo(output)
        } finally {
            doc.close()
        }
        return pageNum
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    private fun categoryColorInt(cat: Category): Int = when (cat) {
        Category.AN_UONG -> Color.parseColor("#EA580C")
        Category.DI_CHUYEN -> Color.parseColor("#2563EB")
        Category.MUA_SAM -> Color.parseColor("#DB2777")
        Category.HOA_DON -> Color.parseColor("#CA8A04")
        Category.GIAI_TRI -> Color.parseColor("#7C3AED")
        Category.HOC_TAP -> Color.parseColor("#0891B2")
        Category.SUC_KHOE -> Color.parseColor("#E11D48")
        Category.THU_NHAP -> Color.parseColor("#059669")
        Category.KHAC -> Color.parseColor("#64748B")
    }
}
