package com.example.pjmobile.ai.nlp

import com.example.pjmobile.domain.model.TimeRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class VietnameseAmountParserTest {

    private val tz: TimeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")

    // Fixed reference date: 2026-12-19 10:30:00 GMT+7
    private val fixedNowMs: Long = Calendar.getInstance(tz).apply {
        clear()
        set(2026, Calendar.DECEMBER, 19, 10, 30, 0)
    }.timeInMillis

    @Test fun parse_45k() {
        val r = VietnameseAmountParser.parse("sáng ăn bún bò 45k", fixedNowMs, tz)
        assertEquals(45_000L, r.amount)
        assertEquals("Ăn bún bò", r.cleanNote)
    }

    @Test fun parse_uppercase_K() {
        assertEquals(60_000L, VietnameseAmountParser.parse("Đổ xăng 60K", fixedNowMs, tz).amount)
    }

    @Test fun parse_45k5_compound() {
        assertEquals(45_500L, VietnameseAmountParser.parse("trà sữa 45k5", fixedNowMs, tz).amount)
    }

    @Test fun parse_decimal_k_dot() {
        assertEquals(29_500L, VietnameseAmountParser.parse("cf sữa 29.5k", fixedNowMs, tz).amount)
    }

    @Test fun parse_decimal_k_comma() {
        assertEquals(35_500L, VietnameseAmountParser.parse("bánh mì 35,5k", fixedNowMs, tz).amount)
    }

    @Test fun parse_nghin_ngan_and_canh() {
        assertEquals(30_000L, VietnameseAmountParser.parse("gửi xe 30 nghìn", fixedNowMs, tz).amount)
        assertEquals(15_000L, VietnameseAmountParser.parse("nước mía 15 ngàn", fixedNowMs, tz).amount)
        assertEquals(50_000L, VietnameseAmountParser.parse("do xang 50 canh", fixedNowMs, tz).amount)
        assertEquals(45_000L, VietnameseAmountParser.parse("cf highland 45 cành", fixedNowMs, tz).amount)
    }

    @Test fun parse_thousand_half() {
        assertEquals(30_500L, VietnameseAmountParser.parse("mua rau 30 nghìn rưỡi", fixedNowMs, tz).amount)
    }

    @Test fun parse_1tr2_compound() {
        assertEquals(1_200_000L, VietnameseAmountParser.parse("đóng tiền điện 1tr2", fixedNowMs, tz).amount)
    }

    @Test fun parse_1tr25_compound() {
        assertEquals(1_250_000L, VietnameseAmountParser.parse("mua giày 1tr25", fixedNowMs, tz).amount)
    }

    @Test fun parse_1tr250_compound() {
        assertEquals(1_250_000L, VietnameseAmountParser.parse("mua bàn phím 1tr250", fixedNowMs, tz).amount)
    }

    @Test fun parse_decimal_tr_dot() {
        assertEquals(1_500_000L, VietnameseAmountParser.parse("đóng học phí 1.5tr", fixedNowMs, tz).amount)
    }

    @Test fun parse_decimal_trieu_comma() {
        assertEquals(12_500_000L, VietnameseAmountParser.parse("nhận lương 12,5 triệu", fixedNowMs, tz).amount)
    }

    @Test fun parse_cu_and_cu_ruoi() {
        assertEquals(2_000_000L, VietnameseAmountParser.parse("tiền nhà 2 củ", fixedNowMs, tz).amount)
        assertEquals(2_500_000L, VietnameseAmountParser.parse("mua tai nghe 2 củ rưỡi", fixedNowMs, tz).amount)
    }

    @Test fun parse_m_shorthand() {
        assertEquals(1_200_000L, VietnameseAmountParser.parse("freelance 1m2", fixedNowMs, tz).amount)
        assertEquals(3_000_000L, VietnameseAmountParser.parse("thưởng dự án 3m", fixedNowMs, tz).amount)
    }

    @Test fun parse_hundreds_and_half() {
        assertEquals(200_000L, VietnameseAmountParser.parse("đi siêu thị 2 trăm", fixedNowMs, tz).amount)
        assertEquals(250_000L, VietnameseAmountParser.parse("mua áo 2 trăm rưỡi", fixedNowMs, tz).amount)
        assertEquals(350_000L, VietnameseAmountParser.parse("khám răng 3 trăm 5", fixedNowMs, tz).amount)
    }

    @Test fun parse_formatted_vnd_dot_and_comma() {
        assertEquals(250_000L, VietnameseAmountParser.parse("hóa đơn internet 250.000đ", fixedNowMs, tz).amount)
        assertEquals(1_350_000L, VietnameseAmountParser.parse("tiền phòng 1,350,000 vnd", fixedNowMs, tz).amount)
    }

    @Test fun parse_plain_large_integer_not_year() {
        assertEquals(55_000L, VietnameseAmountParser.parse("ăn phở bò 55000", fixedNowMs, tz).amount)
        assertNull(VietnameseAmountParser.parse("thống kê năm 2026 thế nào?", fixedNowMs, tz).amount)
    }

    @Test fun parse_spoken_vietnamese_voice_numbers() {
        assertEquals(50_000L, VietnameseAmountParser.parse("đổ xăng năm mươi nghìn", fixedNowMs, tz).amount)
        assertEquals(45_000L, VietnameseAmountParser.parse("ăn bún bò bốn mươi lăm nghìn", fixedNowMs, tz).amount)
        assertEquals(1_500_000L, VietnameseAmountParser.parse("tiền nhà một triệu rưỡi", fixedNowMs, tz).amount)
    }

    @Test fun parse_does_not_misread_lit_as_money() {
        assertEquals(50_000L, VietnameseAmountParser.parse("đổ 2 lít xăng 50k", fixedNowMs, tz).amount)
    }

    @Test fun parse_query_without_amount_returns_null() {
        val r = VietnameseAmountParser.parse("tháng này ăn uống hết bao nhiêu?", fixedNowMs, tz)
        assertNull(r.amount)
        assertEquals(TimeRange.THIS_MONTH, r.timeWindow.range)
        assertTrue(r.timeWindow.hasExplicitTime)
    }

    @Test fun parse_time_today() {
        val r = VietnameseAmountParser.parse("hôm nay tiêu bao nhiêu rồi?", fixedNowMs, tz)
        assertEquals(TimeRange.TODAY, r.timeWindow.range)
        assertTrue(r.timeWindow.hasExplicitTime)
    }

    @Test fun parse_time_yesterday_adjusts_timestamp() {
        val r = VietnameseAmountParser.parse("hôm qua mua bánh 35k", fixedNowMs, tz)
        assertEquals(TimeRange.YESTERDAY, r.timeWindow.range)
        assertEquals(35_000L, r.amount)
        assertEquals("Mua bánh", r.cleanNote)
        assertTrue(r.timeWindow.suggestedTimestampMs < fixedNowMs - 12 * 3_600_000L)
    }

    @Test fun parse_time_this_week() {
        val r = VietnameseAmountParser.parse("tuần này di chuyển hết bao nhiêu", fixedNowMs, tz)
        assertEquals(TimeRange.THIS_WEEK, r.timeWindow.range)
        assertTrue(r.timeWindow.hasExplicitTime)
    }

    @Test fun parse_time_last_month() {
        val r = VietnameseAmountParser.parse("tháng trước chi bao nhiêu?", fixedNowMs, tz)
        assertEquals(11, r.timeWindow.explicitYearMonth?.month)
        assertEquals(2026, r.timeWindow.explicitYearMonth?.year)
        assertTrue(r.timeWindow.hasExplicitTime)
    }

    @Test fun parse_time_explicit_month() {
        val r = VietnameseAmountParser.parse("tháng 10 ăn uống hết mấy triệu?", fixedNowMs, tz)
        assertEquals(10, r.timeWindow.explicitYearMonth?.month)
        assertEquals(2026, r.timeWindow.explicitYearMonth?.year)
    }

    @Test fun parse_default_time_hasExplicitTime_false() {
        val r = VietnameseAmountParser.parse("cf sữa đá 29k", fixedNowMs, tz)
        assertFalse(r.timeWindow.hasExplicitTime)
        assertEquals(29_000L, r.amount)
        assertEquals("Cf sữa đá", r.cleanNote)
    }

    @Test fun normalizeForModel_replaces_amount_with_num_token() {
        val norm = VietnameseAmountParser.normalizeForModel("Sáng ăn bún bò 45k!")
        assertEquals("sáng ăn bún bò <num>", norm)
    }
}
