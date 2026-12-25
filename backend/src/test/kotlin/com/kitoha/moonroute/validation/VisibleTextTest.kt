package com.kitoha.moonroute.validation

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VisibleTextTest {
    @ParameterizedTest
    @ValueSource(
        strings = [
            "민지",
            "\u1106\u1175\u11AB\u110C\u1175",
            "ㅋㅋ ㅠ",
            "강남역 2번 출구 (신분당선)!",
            "李民智",
            "\u845B\uDB40\uDD00飾区",
            "さくら・ガーデン",
            "Zoë",
            "ना",
            "👨\u200D👩\u200D👧\u200D👦 모임",
            "👩🏽\u200D💻",
            "❤\uFE0F\u200D🔥",
            "🏃🏻\u200D♀\uFE0F\u200D➡\uFE0F",
            "🙂\u200D↔\uFE0F",
            "🏳\uFE0F\u200D🌈",
            "🇰🇷",
            "👍🏿",
            "1\uFE0F\u20E3차",
            "🏴\uDB40\uDC67\uDB40\uDC62\uDB40\uDC65\uDB40\uDC6E\uDB40\uDC67\uDB40\uDC7F",
        ],
    )
    fun acceptsTextPeopleCanSee(text: String) {
        assertTrue(isVisibleText(text))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "",
            " ",
            "\u00A0\u3000",
            "\uFE0F",
            "\u0301",
            "\u200B",
            "\u200D",
            "\u3164",
            "\u115F\u1160",
            "\uFFA0",
            "\u2800",
            "민\u3164지",
            "민\u200B지",
            "민\u200D지",
            "👩\u200D",
            "\u200D👩",
            "👩\u200D\u200D👩",
            "민지\u202E",
            "\u2066민지\u2069",
            "민지\u200F",
            "\uFEFF민지",
            "민\u00AD지",
            "민\u0000지",
            "민\n지",
            "민\u0085지",
            "민\u2028지",
            "민\u2029지",
            "\uD800민지",
            "민지\uDB40\uDC67\uDB40\uDC62\uDB40\uDC7F",
            "🏴\uDB40\uDC67\uDB40\uDC62",
        ],
    )
    fun rejectsInvisibleOrReorderedText(text: String) {
        assertFalse(isVisibleText(text))
    }

    @Test
    fun checksLongTextWithoutExhaustingTheStack() {
        assertTrue(isVisibleText("👩\u200D💻".repeat(2_000)))
        assertFalse(isVisibleText("👩\u200D💻".repeat(2_000) + "\u200D"))
    }
}
