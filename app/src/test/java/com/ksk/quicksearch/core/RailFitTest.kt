package com.ksk.quicksearch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.8: 세로 아이콘 줄의 **개수에 따른 가변 크기** 계산 검증.
 *
 * 최대 36dp · 간격 7dp 로 다 들어가면 그대로 쓰고, 넘치면 N개가 화면 높이 안에 모두
 * 들어가도록 버튼·간격·아이콘·글자를 같은 비율로 줄이는지 확인합니다.
 */
class RailFitTest {

    private val eps = 0.01f

    @Test
    fun `자리가 넉넉하면 최대 36dp 간격 7dp 를 그대로 쓴다`() {
        val fit = RailFit.fit(count = 3, maxHeightDp = 500f)
        assertEquals(36f, fit.buttonDp, eps)
        assertEquals(7f, fit.gapDp, eps)
        // 3 × 36 + 2 × 7 = 122dp
        assertEquals(122f, fit.heightDp, eps)
    }

    @Test
    fun `딱 맞는 높이에서도 최대 크기를 유지한다`() {
        // N × 36 + (N − 1) × 7 = maxHeight 인 경계값
        for (n in 1..12) {
            val needed = n * 36f + (n - 1) * 7f
            val fit = RailFit.fit(count = n, maxHeightDp = needed)
            assertEquals("n=$n", 36f, fit.buttonDp, eps)
            assertEquals("n=$n", needed, fit.heightDp, eps)
        }
    }

    @Test
    fun `넘치면 N개가 모두 maxHeight 안에 들어오도록 줄인다`() {
        for (n in 2..20) {
            for (max in listOf(120f, 200f, 320f, 480f)) {
                val fit = RailFit.fit(count = n, maxHeightDp = max)
                assertTrue("n=$n max=$max", fit.buttonDp > 0f)
                assertTrue("n=$n max=$max", fit.buttonDp <= 36f)
                assertTrue(
                    "n=$n max=$max height=${fit.heightDp}",
                    fit.heightDp <= max + eps
                )
                // 넘치는 경우에는 딱 맞춰 줄어듭니다(여유를 남기지 않음).
                if (n * 36f + (n - 1) * 7f > max) {
                    assertEquals("n=$n max=$max", max, fit.heightDp, 0.5f)
                }
            }
        }
    }

    @Test
    fun `간격과 안쪽 아이콘 글자도 같은 비율로 줄어든다`() {
        val fit = RailFit.fit(count = 8, maxHeightDp = 300f)
        assertTrue(fit.buttonDp < 36f)
        assertEquals(fit.buttonDp * 7f / 36f, fit.gapDp, eps)
        assertEquals(fit.buttonDp * 18f / 34f, fit.iconDp, eps)
        assertEquals(fit.buttonDp * 13f / 34f, fit.textDp, eps)
        assertTrue("외곽선은 1dp 아래로 내려가지 않습니다", fit.strokeDp >= 1f)
    }

    @Test
    fun `빈 공간도 한 칸으로 세고 그 높이는 버튼 크기와 함께 줄어든다`() {
        val noSpacer = RailFit.fit(count = 6, maxHeightDp = 400f)
        val withSpacer = RailFit.fit(count = 6, maxHeightDp = 400f, spacerCount = 2)
        // 빈 공간은 버튼보다 낮아서, 같은 칸 수라도 전체 높이가 작습니다.
        assertTrue(withSpacer.heightDp < noSpacer.heightDp)
        assertEquals(withSpacer.buttonDp * RailFit.SPACER_RATIO, withSpacer.spacerDp, eps)
        // 아주 좁아져도 6칸이 모두 들어갑니다.
        val tight = RailFit.fit(count = 6, maxHeightDp = 150f, spacerCount = 2)
        assertTrue(tight.heightDp <= 150f + eps)
    }

    @Test
    fun `칸이 없거나 높이를 못 재도 터지지 않는다`() {
        val none = RailFit.fit(count = 0, maxHeightDp = 300f)
        assertEquals(0f, none.heightDp, eps)
        assertEquals(0, none.bottomInsetDp)

        val unknown = RailFit.fit(count = 4, maxHeightDp = 0f)
        assertEquals(36f, unknown.buttonDp, eps)

        val negative = RailFit.fit(count = -5, maxHeightDp = -10f)
        assertEquals(0f, negative.heightDp, eps)
    }

    @Test
    fun `결과 목록 여백은 줄어든 버튼 크기를 따라간다`() {
        val wide = RailFit.fit(count = 3, maxHeightDp = 400f)
        assertEquals(54, wide.endInsetDp)
        assertEquals(122, wide.bottomInsetDp)

        val tight = RailFit.fit(count = 12, maxHeightDp = 260f)
        assertTrue(tight.endInsetDp < 54)
        assertTrue(tight.bottomInsetDp <= 260)
    }
}
