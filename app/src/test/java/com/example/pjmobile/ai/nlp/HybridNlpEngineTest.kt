package com.example.pjmobile.ai.nlp

import com.example.pjmobile.domain.model.Category
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridNlpEngineTest {

    private val engine = HybridNlpEngine(tfliteClassifier = null)

    @Test fun classify_food_expense_with_abbreviations() {
        val res = engine.analyze("cf sữa 29k")
        assertEquals(NlpIntent.LOG_EXPENSE, res.classification.intent)
        assertEquals(Category.AN_UONG, res.classification.category)
        assertEquals(29_000L, res.parsed.amount)
    }

    @Test fun classify_bhx_supermarket_as_food() {
        val res = engine.analyze("đi bhx mua đồ ăn 185k")
        assertEquals(NlpIntent.LOG_EXPENSE, res.classification.intent)
        assertEquals(Category.AN_UONG, res.classification.category)
        assertEquals(185_000L, res.parsed.amount)
    }

    @Test fun classify_transport_grab_and_gas() {
        assertEquals(Category.DI_CHUYEN, engine.analyze("đổ xăng 60k").classification.category)
        assertEquals(Category.DI_CHUYEN, engine.analyze("đi grab đi làm 42k").classification.category)
    }

    @Test fun classify_bills_and_shopping() {
        assertEquals(Category.HOA_DON, engine.analyze("đóng tiền điện 1tr2").classification.category)
        assertEquals(Category.MUA_SAM, engine.analyze("mua tai nghe shopee 350k").classification.category)
    }

    @Test fun classify_entertainment_education_health() {
        assertEquals(Category.GIAI_TRI, engine.analyze("xem phim cgv 180k").classification.category)
        assertEquals(Category.HOC_TAP, engine.analyze("mua khóa học udemy 300k").classification.category)
        assertEquals(Category.SUC_KHOE, engine.analyze("mua thuốc long châu 95k").classification.category)
    }

    @Test fun classify_income_salary_and_freelance() {
        val salary = engine.analyze("nhận lương 12tr5")
        assertEquals(NlpIntent.LOG_INCOME, salary.classification.intent)
        assertEquals(Category.THU_NHAP, salary.classification.category)
        assertEquals(12_500_000L, salary.parsed.amount)

        val freelance = engine.analyze("làm freelance được 2 củ")
        assertEquals(NlpIntent.LOG_INCOME, freelance.classification.intent)
        assertEquals(2_000_000L, freelance.parsed.amount)
    }

    @Test fun classify_general_query_has_no_explicit_category() {
        val res = engine.analyze("hôm nay tiêu bao nhiêu?")
        assertEquals(NlpIntent.QUERY_SUMMARY, res.classification.intent)
        assertFalse(res.classification.hasExplicitCategoryMention)
    }

    @Test fun classify_category_specific_query() {
        val res = engine.analyze("tháng này ăn uống hết bao nhiêu?")
        assertEquals(NlpIntent.QUERY_SUMMARY, res.classification.intent)
        assertEquals(Category.AN_UONG, res.classification.category)
        assertTrue(res.classification.hasExplicitCategoryMention)
    }

    @Test fun classify_advice_request() {
        val res = engine.analyze("Tháng này tôi tiêu hoang mục nào? Lập kế hoạch tiết kiệm")
        assertEquals(NlpIntent.ADVICE_REQUEST, res.classification.intent)
    }

    @Test fun vocab_tokenizer_matches_contract() {
        val json = """
            {
              "max_len": 6,
              "pad_token": "<PAD>",
              "unk_token": "<UNK>",
              "word2idx": {
                "<PAD>": 0,
                "<UNK>": 1,
                "<num>": 2,
                "sáng": 3,
                "ăn": 4,
                "bún": 5,
                "bò": 6
              }
            }
        """.trimIndent()
        val tokenizer = VocabTokenizer.fromJson(json)
        val encoded = tokenizer.encode("Sáng ăn bún bò 45k!")
        assertArrayEquals(intArrayOf(3, 4, 5, 6, 2, 0), encoded)
    }

    @Test fun benchmark_runs_cleanly_under_50ms() {
        val report = engine.runLatencyBenchmark()
        assertEquals(10, report.sampleCount)
        assertEquals(NlpEngineType.KEYWORD_FALLBACK, report.engine)
        assertTrue(report.avgLatencyMs < 50f)
    }
}
