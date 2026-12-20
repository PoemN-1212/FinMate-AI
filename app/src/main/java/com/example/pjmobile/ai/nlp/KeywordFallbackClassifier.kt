package com.example.pjmobile.ai.nlp

import com.example.pjmobile.domain.model.Category
import java.util.Locale

/**
 * Deterministic Vietnamese keyword & slang classifier (< 1 ms).
 * Acts both as the immediate working Fast Path before `.tflite` is bundled,
 * and as a category-mention / safety helper alongside `TfliteIntentClassifier`.
 */
class KeywordFallbackClassifier : IntentCategoryClassifier {
    override val engineType: NlpEngineType = NlpEngineType.KEYWORD_FALLBACK
    override val isReady: Boolean = true

    private val viLocale = Locale.forLanguageTag("vi-VN")

    private val adviceKeywords = listOf(
        "tư vấn", "tu van", "lời khuyên", "loi khuyen", "tiêu hoang", "tieu hoang",
        "tiết kiệm", "tiet kiem", "kế hoạch", "ke hoach", "cắt giảm", "cat giam",
        "phân tích", "phan tich", "đánh giá", "danh gia", "nên chi", "nen chi",
        "nên tiêu", "nen tieu", "gợi ý", "goi y", "vượt ngân sách", "vuot ngan sach",
        "tối ưu", "toi uu", "cân đối", "can doi", "làm sao để", "lam sao de",
    )

    private val queryKeywords = listOf(
        "bao nhiêu", "bao nhieu", "mấy triệu", "may trieu", "mấy trăm", "may tram",
        "hết bao", "het bao", "tổng chi", "tong chi", "tổng thu", "tong thu",
        "tổng kết", "tong ket", "thống kê", "thong ke", "đã tiêu", "da tieu",
        "đã chi", "da chi", "tiêu những gì", "tieu nhung gi", "chi những gì", "chi nhung gi",
        "còn bao nhiêu", "con bao nhieu", "số dư", "so du", "hết nhiều không",
        "chi nhiều nhất", "tốn nhất", "xem chi tiêu", "kiểm tra chi tiêu", "?",
    )

    private val incomeKeywords = listOf(
        "nhận lương", "nhan luong", "lương về", "luong ve", "lãnh lương", "tiền lương",
        "lương tháng", "luong thang", "được thưởng", "duoc thuong", "tiền thưởng", "thưởng tết",
        "thưởng dự án", "thu nhập", "thu nhap", "freelance", "làm thêm", "lam them",
        "part-time", "part time", "dạy thêm", "day them", "bán hàng", "ban hang",
        "bán đồ", "hoàn tiền", "hoan tien", "cashback", "lì xì", "li xi",
        "mẹ cho", "bố cho", "ba cho", "gia đình gửi", "chuyển khoản về",
        "học bổng", "hoc bong", "cổ tức", "tiền lãi", "lãi tiết kiệm", "thu hồi nợ",
        "bạn trả nợ", "được cho", "nhận được", "nhan duoc", "doanh thu", "ting ting",
    )

    private val categoryLexicon: Map<Category, List<String>> = mapOf(
        Category.AN_UONG to listOf(
            "ăn uống", "an uong", "ăn sáng", "ăn trưa", "ăn tối", "ăn vặt", "ăn đêm",
            "bún bò", "bun bo", "bún chả", "bún riêu", "bún đậu", "phở", " pho ", "cơm", " com ",
            "hủ tiếu", "hu tieu", "bánh mì", "banh mi", "bánh cuốn", "xôi", "mì quảng", "mì cay",
            "lẩu", "nướng", "bbq", "gà rán", "pizza", "sushi", "nhậu", "bia", "ốc",
            "cà phê", "ca phe", "cafe", "coffee", " cf ", "highlands", "highland", "phúc long", "starbucks", "katinat",
            "trà sữa", "tra sua", " ts ", "matcha", "mixue", "tocotoco", "gs25", "circle k", "nước mía", "nước ép", "sinh tố", "trà chanh",
            "siêu thị", "bhx", "bách hóa xanh", "winmart", "coopmart", "đi chợ", "di cho",
            "rau", "thịt", "cá", "trái cây", "sữa", "bánh", "kẹo", "đồ ăn", "quán ăn", "uống nước",
            "ăn ", "uống ",
        ),
        Category.DI_CHUYEN to listOf(
            "di chuyển", "di chuyen", "đi lại", "di lai", "đổ xăng", "do xang", "xăng", "xang",
            "grab", "grabbike", "grabcar", "be ", "bebike", "xanh sm", "xanhsm", "taxi", "mai linh",
            "xe ôm", "xe buýt", "xe bus", "bus", "metro", "gửi xe", "gui xe", "giữ xe", "đậu xe",
            "vé xe", "vé tàu", "vé máy bay", "vietjet", "vietnam airlines", "sửa xe", "sua xe",
            "rửa xe", "rua xe", "thay nhớt", "thay nhot", "bơm xe", "phí cầu đường", "etc",
        ),
        Category.MUA_SAM to listOf(
            "mua sắm", "mua sam", "shopping", "shopee", "lazada", "tiki", "tiktok shop",
            "quần áo", "quan ao", "áo", "quần", "váy", "giày", "dép", "túi xách", "balo",
            "mỹ phẩm", "my pham", "son", "kem chống nắng", "sữa rửa mặt", "nước hoa", "skincare",
            "điện thoại", "tai nghe", "bàn phím", "chuột", "sạc", "ốp lưng", "đồng hồ",
            "đồ gia dụng", "chăn ga", "bàn chải", "dầu gội", "sữa tắm", "quà tặng", "mua quà",
            "nước rửa chén", "rửa chén", "sunlight", "nước giặt", "bột giặt", "nước xả", "khăn giấy",
            "uniqlo", "zara", "mua đồ",
        ),
        Category.HOA_DON to listOf(
            "hóa đơn", "hoa don", "tiền điện", "tien dien", "điện nước", "tiền nước", "tien nuoc",
            "tiền nhà", "tien nha", "tiền trọ", "tien tro", "tiền phòng", "thuê nhà", "thue nha",
            "wifi", "wi-fi", "internet", "mạng", "cáp quang", "fpt", "vnpt", "viettel",
            "cước điện thoại", "tiền điện thoại", "nạp card", "nạp tiền đt", "4g", "5g", "data", "phí quản lý", "phí dịch vụ",
            "rác", "tiền gas", "đóng tiền", "thanh toán hóa đơn", "bảo hiểm",
        ),
        Category.GIAI_TRI to listOf(
            "giải trí", "giai tri", "xem phim", "cgv", "cinema", "ticket", "movie", "lotte cinema", "galaxy", "bhd", "vé phim",
            "netflix", "spotify", "youtube premium", "icloud", "game", "nạp game", "steam",
            "karaoke", "bida", "billiards", "bowling", "du lịch", "du lich", "khách sạn", "homestay",
            "concert", "vé ca nhạc", "khu vui chơi", "công viên", "đi chơi", "hẹn hò", "date",
        ),
        Category.HOC_TAP to listOf(
            "học tập", "hoc tap", "học phí", "hoc phi", "khóa học", "khoa hoc", "udemy", "coursera",
            "sách", "sach", "giáo trình", "giao trinh", "nhà sách", "fahasa", "vở", "bút",
            "in ấn", "photocopy", "photo", "đóng tài liệu", "lệ phí thi", "ielts", "toeic",
            "tiếng anh", "tieng anh", "văn phòng phẩm", "chatgpt", "copilot",
        ),
        Category.SUC_KHOE to listOf(
            "sức khỏe", "suc khoe", "khám bệnh", "kham benh", "bệnh viện", "benh vien", "phòng khám",
            "nha khoa", "khám răng", "lấy cao răng", "mua thuốc", "thuốc", "thuoc", "nhà thuốc",
            "long châu", "pharmacity", "vitamin", "thực phẩm chức năng", "xét nghiệm", "tiêm ngừa",
            "gym", "tập gym", "yoga", "cầu lông", "đá bóng", "bơi", "thể thao", "massage", "cắt tóc",
        ),
        Category.THU_NHAP to incomeKeywords,
    )

    override fun classify(rawText: String, parsedAmount: Long?): NlpClassificationResult {
        val startNs = System.nanoTime()
        val padded = " ${rawText.trim().lowercase(viLocale)} "

        val adviceScore = countHits(padded, adviceKeywords)
        val queryScore = countHits(padded, queryKeywords)
        val incomeScore = countHits(padded, incomeKeywords)

        val (bestCategory, bestCatScore) = detectBestCategory(padded)

        val intent = when {
            adviceScore > 0 && parsedAmount == null -> NlpIntent.ADVICE_REQUEST
            adviceScore >= 2 -> NlpIntent.ADVICE_REQUEST
            queryScore > 0 && parsedAmount == null -> NlpIntent.QUERY_SUMMARY
            incomeScore > 0 && (parsedAmount != null || queryScore == 0) -> NlpIntent.LOG_INCOME
            queryScore > 0 -> NlpIntent.QUERY_SUMMARY
            else -> NlpIntent.LOG_EXPENSE
        }

        val finalCategory = when (intent) {
            NlpIntent.LOG_INCOME -> Category.THU_NHAP
            else -> if (bestCategory == Category.THU_NHAP && intent == NlpIntent.LOG_EXPENSE) {
                Category.KHAC
            } else {
                bestCategory
            }
        }

        val intentConf = when {
            adviceScore > 0 || queryScore > 0 || incomeScore > 0 -> 0.88f
            parsedAmount != null -> 0.84f
            else -> 0.65f
        }
        val catConf = when {
            bestCatScore >= 2 -> 0.90f
            bestCatScore == 1 -> 0.82f
            intent == NlpIntent.LOG_INCOME -> 0.88f
            else -> 0.55f
        }

        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000.0).toFloat()
        return NlpClassificationResult(
            intent = intent,
            category = finalCategory,
            intentConfidence = intentConf,
            categoryConfidence = catConf,
            latencyMs = elapsedMs,
            engine = NlpEngineType.KEYWORD_FALLBACK,
            hasExplicitCategoryMention = bestCatScore > 0 && bestCategory != Category.KHAC,
        )
    }

    fun detectExplicitCategory(rawText: String): Category? {
        val padded = " ${rawText.trim().lowercase(viLocale)} "
        val (cat, score) = detectBestCategory(padded)
        return if (score > 0 && cat != Category.KHAC) cat else null
    }

    private fun detectBestCategory(paddedLower: String): Pair<Category, Int> {
        var bestCat = Category.KHAC
        var bestScore = 0
        for ((cat, words) in categoryLexicon) {
            var score = 0
            for (kw in words) {
                if (paddedLower.contains(kw)) {
                    score += if (kw.contains(' ')) 2 else 1
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestCat = cat
            }
        }
        return bestCat to bestScore
    }

    private fun countHits(paddedLower: String, keywords: List<String>): Int {
        var hits = 0
        for (kw in keywords) {
            if (paddedLower.contains(kw)) hits++
        }
        return hits
    }
}
