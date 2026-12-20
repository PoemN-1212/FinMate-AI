package com.example.pjmobile.ai.ocr

import com.example.pjmobile.ai.nlp.HybridNlpEngine
import com.example.pjmobile.domain.model.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReceiptParserTest {

    private val tz: TimeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
    private val nlp = HybridNlpEngine(tfliteClassifier = null)

    @Test fun parse_bach_hoa_xanh_ignores_cash_tendered_and_change() {
        val raw = """
            HÓA ĐƠN BÁN LẺ
            BÁCH HÓA XANH
            Số 123 Đường Cách Mạng Tháng 8, Q.3, TP.HCM
            MST: 0310471746
            Hotline: 1900 1908
            Ngày: 19/12/2026 14:25
            Thịt heo ba rọi          125.000
            Rau cải xanh              22.000
            Sữa tươi Vinamilk         38.000
            TỔNG CỘNG                185.000
            TIỀN KHÁCH ĐƯA           500.000
            TIỀN THỪA                315.000
            Cảm ơn quý khách!
        """.trimIndent()

        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals("BÁCH HÓA XANH", parsed.merchantName)
        assertEquals(185_000L, parsed.totalAmount)
        assertEquals("19/12/2026", parsed.dateLabel)
        assertNotNull(parsed.receiptTimestampMs)
        assertEquals(Category.AN_UONG, nlp.analyze(parsed.buildClassificationQuery()).classification.category)
    }

    @Test fun parse_highlands_coffee_two_column_split_lines() {
        val raw = """
            HIGHLANDS COFFEE
            26 Lê Lợi, Q.1, TP.HCM
            18/12/2026 08:40
            Phin Sua Da (M)
            39.000
            Banh Mi Que
            19.000
            TONG THANH TOAN
            58.000 VND
            TIEN MAT NHAN
            100.000 VND
            TRA LAI
            42.000 VND
        """.trimIndent()

        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals("HIGHLANDS COFFEE", parsed.merchantName)
        assertEquals(58_000L, parsed.totalAmount)
        assertEquals("18/12/2026", parsed.dateLabel)
        assertEquals(Category.AN_UONG, nlp.analyze(parsed.buildClassificationQuery()).classification.category)
    }

    @Test fun parse_winmart_prefers_grand_total_over_subtotal_and_discount() {
        val raw = """
            SIÊU THỊ WINMART
            Số HĐ: WM202612159988
            15-12-2026
            Gạo ST25 5kg             180.000
            Nước mắm Nam Ngư          45.000
            Tạm tính                 225.000
            Giảm giá thành viên       25.000
            KHÁCH PHẢI TRẢ           200.000
            Tiền khách đưa           500.000
            Tiền thối                300.000
        """.trimIndent()

        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals("SIÊU THỊ WINMART", parsed.merchantName)
        assertEquals(200_000L, parsed.totalAmount)
        assertEquals("15/12/2026", parsed.dateLabel)
    }

    @Test fun parse_pharmacity_health_category() {
        val raw = """
            NHÀ THUỐC PHARMACITY
            MST: 0311770883
            Ngày 12/12/2026
            Panadol Extra vỉ          32.000
            Vitamin C 500mg           65.000
            Tổng thanh toán: 97.000đ
        """.trimIndent()

        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals("NHÀ THUỐC PHARMACITY", parsed.merchantName)
        assertEquals(97_000L, parsed.totalAmount)
        assertEquals(Category.SUC_KHOE, nlp.analyze(parsed.buildClassificationQuery()).classification.category)
    }

    @Test fun parse_uniqlo_shopping_category_with_comma_separator() {
        val raw = """
            UNIQLO VIETNAM
            TTTM Vincom Đồng Khởi
            2026-12-10 18:15
            Áo khoác gió Pocketable   784,000
            Tổng cộng: 784,000 VND
        """.trimIndent()

        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals("UNIQLO VIETNAM", parsed.merchantName)
        assertEquals(784_000L, parsed.totalAmount)
        assertEquals("10/12/2026", parsed.dateLabel)
        assertEquals(Category.MUA_SAM, nlp.analyze(parsed.buildClassificationQuery()).classification.category)
    }

    @Test fun parse_petrolimex_gas_station_space_separated_ocr() {
        val raw = """
            CỬA HÀNG XĂNG DẦU PETROLIMEX
            Xăng RON 95-III   3.2 lít
            TỔNG TIỀN        75 000 đ
        """.trimIndent()

        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals(75_000L, parsed.totalAmount)
        assertEquals(Category.DI_CHUYEN, nlp.analyze(parsed.buildClassificationQuery()).classification.category)
    }

    @Test fun parse_cgv_cinema_english_total_not_subtotal() {
        val raw = """
            CGV CINEMAS VIETNAM
            Date: 14/12/2026 19:30
            2D Ticket x2              180,000
            My Combo                   85,000
            Subtotal                  265,000
            Discount                   20,000
            GRAND TOTAL               245,000
            Cash Tendered             300,000
            Change                     55,000
        """.trimIndent()

        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals("CGV CINEMAS VIETNAM", parsed.merchantName)
        assertEquals(245_000L, parsed.totalAmount)
        assertEquals(Category.GIAI_TRI, nlp.analyze(parsed.buildClassificationQuery()).classification.category)
    }

    @Test fun parse_evn_electricity_bill_millions() {
        val raw = """
            HÓA ĐƠN TIỀN ĐIỆN EVN
            Mã KH: PE01000123456
            Tổng tiền thanh toán: 1.245.000 đ
            Ngày: 05/12/2026
        """.trimIndent()

        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals(1_245_000L, parsed.totalAmount)
        assertEquals(Category.HOA_DON, nlp.analyze(parsed.buildClassificationQuery()).classification.category)
    }

    @Test fun parse_fahasa_bookstore_education_category() {
        val raw = """
            NHÀ SÁCH FAHASA
            Sách Lập Trình Kotlin     215.000
            Bút bi Thiên Long          15.000
            Cộng tiền hàng: 230.000đ
        """.trimIndent()

        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals(230_000L, parsed.totalAmount)
        assertEquals(Category.HOC_TAP, nlp.analyze(parsed.buildClassificationQuery()).classification.category)
    }

    @Test fun parse_total_line_with_quantity_picks_rightmost_amount() {
        val raw = """
            QUÁN PHỞ HÒA
            Phở tái nạm x2            130.000
            TỔNG CỘNG    2            130.000
        """.trimIndent()

        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals(130_000L, parsed.totalAmount)
    }

    @Test fun parse_torn_receipt_without_total_keyword_uses_safe_fallback() {
        val raw = """
            KATINAT COFFEE
            Trà sữa chôm chôm         65.000
            MST: 0315999888
            Hotline: 02873001009
        """.trimIndent()

        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals(65_000L, parsed.totalAmount)
        assertEquals("KATINAT COFFEE", parsed.merchantName)
    }

    @Test fun parse_decimal_zero_cents_stripped_cleanly() {
        val raw = """
            STARBUCKS COFFEE
            Iced Caramel Macchiato   95,000.00
            TOTAL                    95,000.00 VND
        """.trimIndent()

        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals(95_000L, parsed.totalAmount)
    }

    @Test fun parse_date_populates_exact_calendar_day() {
        val raw = "HIGHLANDS COFFEE\nNgày: 19/12/2026 09:15\nTổng cộng: 45.000"
        val parsed = ReceiptParser.parse(raw, tz)
        assertNotNull(parsed.receiptTimestampMs)
        val cal = Calendar.getInstance(tz).apply { timeInMillis = parsed.receiptTimestampMs!! }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(19, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(15, cal.get(Calendar.MINUTE))
    }

    @Test fun parse_branch_name_with_district_keeps_merchant() {
        val raw = """
            HÓA ĐƠN BÁN LẺ
            BÁCH HÓA XANH - CHI NHÁNH Q.3
            Số 123 Cách Mạng Tháng 8, Q.3, TP.HCM
            Thịt heo ba rọi          125.000
            TỔNG CỘNG                185.000
        """.trimIndent()
        val parsed = ReceiptParser.parse(raw, tz)
        assertEquals("BÁCH HÓA XANH - CHI NHÁNH Q.3", parsed.merchantName)
        assertEquals(185_000L, parsed.totalAmount)
    }

    @Test fun parse_empty_text_handles_gracefully() {
        val parsed = ReceiptParser.parse("   \n  ", tz)
        assertEquals(null, parsed.totalAmount)
        assertTrue(parsed.itemHints.isEmpty())
    }
}
