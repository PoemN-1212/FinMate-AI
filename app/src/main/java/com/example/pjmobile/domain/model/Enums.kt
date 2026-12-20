package com.example.pjmobile.domain.model

enum class Category(
    val displayName: String,
    val isIncome: Boolean = false,
) {
    AN_UONG("Ăn uống"),
    DI_CHUYEN("Di chuyển"),
    MUA_SAM("Mua sắm"),
    HOA_DON("Hóa đơn"),
    GIAI_TRI("Giải trí"),
    HOC_TAP("Học tập"),
    SUC_KHOE("Sức khỏe"),
    THU_NHAP("Thu nhập", isIncome = true),
    KHAC("Khác");

    companion object {
        val expenseCategories: List<Category> = entries.filterNot { it.isIncome }
        val incomeCategories: List<Category> = listOf(THU_NHAP, KHAC)

        fun forType(type: TransactionType): List<Category> = when (type) {
            TransactionType.EXPENSE -> expenseCategories
            TransactionType.INCOME -> incomeCategories
            TransactionType.TRANSFER -> listOf(KHAC)
        }

        fun fromCode(code: String?): Category =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: KHAC
    }
}

enum class TransactionType(val displayName: String) {
    EXPENSE("Chi tiêu"),
    INCOME("Thu nhập"),
    TRANSFER("Chuyển ví");

    companion object {
        fun fromCode(code: String?): TransactionType =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: EXPENSE
    }
}

enum class TransactionSource(val displayName: String) {
    MANUAL("Thủ công"),
    CHAT("AI Chat"),
    OCR("OCR"),
    RECURRING("Định kỳ"),
    GOAL("Tiết kiệm"),
    DEBT("Sổ nợ"),
    AUTO_BANK("Ngân hàng");

    companion object {
        fun fromCode(code: String?): TransactionSource =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: MANUAL
    }
}

enum class TransactionMood(val displayName: String, val emoji: String) {
    ESSENTIAL("Thiết yếu", "🎯"),
    HAPPY("Vui vẻ", "😊"),
    SOCIAL("Xã giao", "🥂"),
    STRESS("Stress", "😤");

    companion object {
        fun fromCode(code: String?): TransactionMood? =
            if (code.isNullOrBlank()) null else entries.firstOrNull { it.name.equals(code, ignoreCase = true) }
    }
}

enum class AiPersona(val displayName: String, val tagline: String) {
    EXPERT("Chuyên gia", "Điềm đạm, chuẩn xác, phân tích bài bản"),
    BESTIE("Bạn thân Gen Z", "Gần gũi, vui tính, khích lệ mỗi ngày"),
    STRICT_COACH("Nghiêm khắc", "Thẳng thắn, nhắc mạnh tay khi tiêu lố");

    companion object {
        fun fromCode(code: String?): AiPersona =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: EXPERT
    }
}

enum class DebtType(val displayName: String, val actionVerb: String) {
    LEND("Họ nợ mình", "Đã thu"),
    BORROW("Mình nợ họ", "Đã trả");

    companion object {
        fun fromCode(code: String?): DebtType =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: LEND
    }
}

enum class WalletType(val displayName: String) {
    CASH("Tiền mặt"),
    BANK("Ngân hàng"),
    E_WALLET("Ví điện tử"),
    CREDIT("Thẻ tín dụng");

    companion object {
        fun fromCode(code: String?): WalletType =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: CASH
    }
}

enum class RecurringFrequency(val displayName: String) {
    DAILY("Hàng ngày"),
    WEEKLY("Hàng tuần"),
    MONTHLY("Hàng tháng"),
    YEARLY("Hàng năm");

    companion object {
        fun fromCode(code: String?): RecurringFrequency =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: MONTHLY
    }
}

enum class SyncStatus {
    SYNCED,
    PENDING,
    FAILED;

    companion object {
        fun fromCode(code: String?): SyncStatus =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: PENDING
    }
}

enum class UserRole(val displayName: String) {
    USER("Người dùng"),
    ADMIN("Quản trị viên");

    companion object {
        fun fromCode(code: String?): UserRole =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: USER
    }
}

enum class AccountStatus(val displayName: String) {
    ACTIVE("Hoạt động"),
    LOCKED("Đã khóa");

    companion object {
        fun fromCode(code: String?): AccountStatus =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: ACTIVE
    }
}

enum class ChatSender {
    USER,
    BOT;

    companion object {
        fun fromCode(code: String?): ChatSender =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: BOT
    }
}

enum class TimeRange(val displayName: String) {
    TODAY("Hôm nay"),
    YESTERDAY("Hôm qua"),
    THIS_WEEK("Tuần này"),
    THIS_MONTH("Tháng này");
}
