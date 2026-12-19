package com.example.pjmobile.ai.slm

import com.example.pjmobile.domain.model.AiPersona
import com.example.pjmobile.domain.usecase.FinancialRagContext
import com.example.pjmobile.domain.util.CurrencyFormatter
import java.util.Locale

/**
 * Zero-hallucination structured Vietnamese financial advisor driven directly by `FinancialRagContext`.
 * Supports 3 selectable AI Personas (Chuyên gia / Bạn thân Gen Z / Nghiêm khắc).
 */
object RuleBasedAdvisorFallback {

    fun generateAdvice(
        ctx: FinancialRagContext,
        userQuestion: String,
        persona: AiPersona = AiPersona.EXPERT,
    ): String {
        val sb = StringBuilder()
        val daysLeft = ctx.daysRemaining.coerceAtLeast(1)

        val openingLine = when (persona) {
            AiPersona.EXPERT -> "📊 Tư vấn tài chính ${ctx.monthDisplay} (số liệu thật từ Room DB):"
            AiPersona.BESTIE -> "✨ Ê bạn ơi, mình xem nhanh sổ ${ctx.monthDisplay} giúp bạn rồi nè:"
            AiPersona.STRICT_COACH -> "🔥 Báo cáo kỷ luật tài chính ${ctx.monthDisplay} (nói thẳng từ số liệu thật):"
        }

        // 1) If user mentioned a specific remaining amount (e.g. "lập kế hoạch tiết kiệm với 800k còn lại")
        val targetBudget = ctx.userMentionedBudgetVnd
        if (targetBudget != null && targetBudget > 0L) {
            val dailyCap = targetBudget / daysLeft
            val essential = (targetBudget * 60L) / 100L
            val transportFlex = (targetBudget * 25L) / 100L
            val reserve = targetBudget - essential - transportFlex

            val intro = when (persona) {
                AiPersona.EXPERT -> "Kế hoạch chi tiêu với ${CurrencyFormatter.formatVnd(targetBudget)} cho $daysLeft ngày còn lại (${ctx.monthDisplay}):"
                AiPersona.BESTIE -> "Cầm ${CurrencyFormatter.formatVnd(targetBudget)} đi qua $daysLeft ngày còn lại quá ổn luôn nếu chia kiểu này nè:"
                AiPersona.STRICT_COACH -> "Kỷ luật thép với ${CurrencyFormatter.formatVnd(targetBudget)} trong $daysLeft ngày tới — tuyệt đối không tiêu lố:"
            }
            sb.append("$intro\n")
            sb.append("• Hạn mức an toàn mỗi ngày: ~${CurrencyFormatter.formatVnd(dailyCap)}/ngày\n")
            sb.append("• Ăn uống & thiết yếu (60%): ${CurrencyFormatter.formatVnd(essential)}\n")
            sb.append("• Di chuyển & phát sinh (25%): ${CurrencyFormatter.formatVnd(transportFlex)}\n")
            sb.append("• Quỹ dự phòng giữ lại (15%): ${CurrencyFormatter.formatVnd(reserve)}")
            if (ctx.overBudget.isNotEmpty()) {
                val names = ctx.overBudget.joinToString(", ") { it.category }
                val warn = when (persona) {
                    AiPersona.STRICT_COACH -> "\n\n🚨 DỪNG NGAY chi thêm cho: $names (đã vượt trần rồi đấy!)."
                    AiPersona.BESTIE -> "\n\n⚠️ Nhớ kiềm lại nhóm $names một xíu nha (đang vượt hạn mức rồi á)."
                    AiPersona.EXPERT -> "\n\n⚠️ Ưu tiên tạm dừng chi thêm cho: $names (đã vượt hạn mức tháng)."
                }
                sb.append(warn)
            }
            return sb.toString()
        }

        // 2) Cold start (no income & no expense yet)
        if (ctx.monthExpenseVnd == 0L && ctx.monthIncomeVnd == 0L) {
            sb.append("$openingLine\n")
            sb.append("• Điểm sức khỏe tài chính: ${ctx.healthScore}/100 (${ctx.healthGrade})\n")
            sb.append("• Hiện chưa có giao dịch nào trong ${ctx.monthDisplay}.\n\n")
            sb.append("Gợi ý bắt đầu:\n")
            sb.append("1. Ghi khoản thu/chi đầu tiên ngay trong khung chat (VD: \"nhận lương 10tr\", \"ăn sáng 35k\").\n")
            sb.append("2. Đặt hạn mức Ngân sách cho Ăn uống & Mua sắm ở tab Sổ & Mục để FinMate AI cảnh báo sớm.")
            return sb.toString()
        }

        // 3) Full personalized diagnosis based on real Room SQLite numbers
        sb.append("$openingLine\n")
        sb.append("• Điểm sức khỏe: ${ctx.healthScore}/100 (${ctx.healthGrade})")
        if (ctx.monthIncomeVnd > 0L) {
            sb.append(" · Tỷ lệ tiết kiệm: ${ctx.savingsRatePercent}%")
        }
        sb.append("\n• Tổng thu: ${CurrencyFormatter.formatVnd(ctx.monthIncomeVnd)} · Tổng chi: ${CurrencyFormatter.formatVnd(ctx.monthExpenseVnd)}")
        sb.append("\n• Tốc độ chi TB: ${CurrencyFormatter.formatVnd(ctx.avgDailyExpenseVnd)}/ngày")

        if (ctx.topCategories.isNotEmpty()) {
            sb.append("\n\nDanh mục tốn nhiều nhất:")
            ctx.topCategories.forEachIndexed { idx, c ->
                sb.append("\n${idx + 1}. ${c.category}: ${CurrencyFormatter.formatVnd(c.amountVnd)} (${c.sharePercent}% · ${c.txCount} GD)")
            }
        }

        if (ctx.overBudget.isNotEmpty()) {
            val header = when (persona) {
                AiPersona.STRICT_COACH -> "\n\n🚨 CẢNH BÁO ĐỎ — BẠN ĐÃ VƯỢT NGÂN SÁCH:"
                AiPersona.BESTIE -> "\n\n😅 Ôi hơi lố nhẹ ở mấy mục này rồi nha:"
                AiPersona.EXPERT -> "\n\n⚠️ Đã vượt ngân sách:"
            }
            sb.append(header)
            ctx.overBudget.forEach { b ->
                sb.append("\n• ${b.category}: ${CurrencyFormatter.formatVnd(b.spentVnd)} / ${CurrencyFormatter.formatVnd(b.limitVnd)} (${b.usedPercent}%)")
            }
        } else if (ctx.nearBudget.isNotEmpty()) {
            sb.append("\n\n💡 Sắp chạm trần ngân sách:")
            ctx.nearBudget.forEach { b ->
                sb.append("\n• ${b.category}: đã dùng ${b.usedPercent}% (${CurrencyFormatter.formatVnd(b.spentVnd)} / ${CurrencyFormatter.formatVnd(b.limitVnd)})")
            }
        }

        if (ctx.anomalies.isNotEmpty()) {
            sb.append("\n\n🔎 Điểm bất thường phát hiện:")
            ctx.anomalies.forEach { msg -> sb.append("\n• $msg") }
        }

        sb.append("\n\nKế hoạch hành động ($daysLeft ngày còn lại):")
        if (ctx.safeToSpendPerDayVnd > 0L) {
            val line = when (persona) {
                AiPersona.STRICT_COACH -> "\n• Khóa trần chi tối đa ${CurrencyFormatter.formatVnd(ctx.safeToSpendPerDayVnd)}/ngày — không ngoại lệ!"
                AiPersona.BESTIE -> "\n• Mỗi ngày giữ quanh mức ${CurrencyFormatter.formatVnd(ctx.safeToSpendPerDayVnd)} là cuối tháng dư dả xinh xẻo luôn!"
                AiPersona.EXPERT -> "\n• Giữ chi tiêu tối đa ${CurrencyFormatter.formatVnd(ctx.safeToSpendPerDayVnd)}/ngày để cân đối cuối tháng."
            }
            sb.append(line)
        } else {
            sb.append("\n• Chi tiêu đang vượt ngưỡng an toàn — nên cắt giảm ít nhất 20% nhóm không thiết yếu trong $daysLeft ngày tới.")
        }

        if (ctx.projectedDepletionDay != null) {
            sb.append("\n• Cảnh báo Burn-Rate: nếu giữ tốc độ hiện tại, ngân sách có thể cạn vào khoảng ngày ${ctx.projectedDepletionDay}.")
        }

        val topCat = ctx.topCategories.firstOrNull()
        if (topCat != null && topCat.sharePercent >= 35) {
            val cut15 = (topCat.amountVnd * 15L) / 100L
            sb.append("\n• Cắt giảm 15% mục ${topCat.category} giúp bạn giữ lại thêm ~${CurrencyFormatter.formatVnd(cut15)}/tháng.")
        }

        val firstGoal = ctx.activeGoals.firstOrNull()
        if (firstGoal != null && firstGoal.remainingVnd > 0L) {
            val qLower = userQuestion.lowercase(Locale.forLanguageTag("vi-VN"))
            if (qLower.contains("tiết kiệm") || qLower.contains("mục tiêu") || qLower.contains("kế hoạch") || ctx.overBudget.isEmpty()) {
                val dailyForGoal = (firstGoal.remainingVnd / 90L).coerceAtLeast(10_000L)
                sb.append(
                    "\n• Mục tiêu \"${firstGoal.name}\" (${firstGoal.percent}%): còn thiếu ${CurrencyFormatter.formatVnd(firstGoal.remainingVnd)} " +
                        "(gợi ý trích ~${CurrencyFormatter.formatVnd(dailyForGoal)}/ngày hoặc dùng AI Goal Coach ở tab Kế hoạch để xem lộ trình chi tiết!).",
                )
            }
        }

        return sb.toString()
    }
}
