package com.ksk.quicksearch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.12: 레일 아이콘에서 **군더더기 배경을 걷어내는 계산**([IconTrim])을 픽셀 단위로 확인합니다.
 *
 * 성국님 지시: 원형 아닌 아이콘은 배경색을 없애고 최대 크기로, 원형 아이콘은 버튼 원에 꽉 차게.
 * AdaptiveIcon 이 흰 여백을 크게 깔고 있어 36dp 버튼에서 심볼이 작아 보이던 문제를 여기서 잡습니다.
 */
class IconTrimTest {

    private val white = 0xFFFFFFFF.toInt()
    private val red = 0xFFE4032E.toInt()
    private val green = 0xFF03C75A.toInt()

    /** [w]×[h] 흰 바탕에 [draw] 로 그림을 그린 픽셀 배열. */
    private fun canvas(w: Int, h: Int, background: Int = white, draw: (x: Int, y: Int) -> Int?): IntArray {
        val pixels = IntArray(w * h) { background }
        for (y in 0 until h) {
            for (x in 0 until w) {
                draw(x, y)?.let { pixels[y * w + x] = it }
            }
        }
        return pixels
    }

    private fun alpha(pixel: Int) = (pixel ushr 24) and 0xFF

    @Test
    fun `흰 여백 둘레의 원형 심볼은 원 경계까지만 남는다`() {
        // 100×100 흰 바탕 가운데에 지름 44 인 빨간 원 (AdaptiveIcon 의 크롬 모양)
        val pixels = canvas(100, 100) { x, y ->
            val dx = x - 49.5
            val dy = y - 49.5
            if (dx * dx + dy * dy <= 22.0 * 22.0) red else null
        }
        val result = IconTrim.trim(pixels, 100, 100)

        assertTrue("가장자리 흰 배경을 지워야 합니다", result.backgroundRemoved)
        assertTrue("심볼 경계까지만 잘라야 합니다", result.cropped)
        assertEquals("모서리 흰색은 투명해져야 합니다", 0, alpha(result.pixels[0]))
        assertEquals("가운데 심볼은 남아야 합니다", red, result.pixels[49 * 100 + 49])
        // 지름 44 → 경계 상자 44 안팎
        assertTrue("가로 ${result.content.width}", result.content.width in 42..46)
        assertTrue("세로 ${result.content.height}", result.content.height in 42..46)
        // 잘라 낸 뒤에는 심볼이 경계 상자를 꽉 채웁니다(여백 없음).
        assertEquals(result.content.width, result.content.right - result.content.left)
    }

    @Test
    fun `심볼 안쪽의 흰색은 배경이 아니므로 지우지 않는다`() {
        // 흰 바탕 + 빨간 둥근 사각형 + 그 안의 흰 재생 삼각형 (유튜브 모양)
        val pixels = canvas(120, 120) { x, y ->
            val inRect = x in 18..101 && y in 30..89
            val inTriangle = x in 50..74 && y in 46..73
            when {
                inTriangle -> white
                inRect -> red
                else -> null
            }
        }
        val result = IconTrim.trim(pixels, 120, 120)

        assertTrue(result.backgroundRemoved)
        assertEquals("모서리 흰 배경은 지워져야 합니다", 0, alpha(result.pixels[0]))
        assertEquals("재생 삼각형(안쪽 흰색)은 남아야 합니다", white, result.pixels[60 * 120 + 60])
        // 사각형 경계(18..101, 30..89)만 남습니다.
        assertEquals(18, result.content.left)
        assertEquals(30, result.content.top)
        assertEquals(102, result.content.right)
        assertEquals(90, result.content.bottom)
    }

    @Test
    fun `브랜드 색이 꽉 찬 아이콘은 통째로 지우지 않는다`() {
        // 네이버지도처럼 초록이 아이콘 자체인 경우 — 지우면 빈 버튼이 되므로 원본 그대로.
        val pixels = IntArray(80 * 80) { green }
        val result = IconTrim.trim(pixels, 80, 80)

        assertFalse("전부 배경색이면 아무것도 지우지 않습니다", result.backgroundRemoved)
        assertFalse(result.cropped)
        assertEquals(green, result.pixels[40 * 80 + 40])
        assertEquals("지우지 않았으니 알파도 그대로입니다", 0xFF, alpha(result.pixels[0]))
    }

    @Test
    fun `브랜드 색 배경 안의 흰 심볼은 배경을 지우지 않는다`() {
        // 네이버지도: 초록 바탕 + 흰 나침반. 초록은 아이콘 자체(브랜드)라 지우면 안 됩니다.
        val pixels = canvas(100, 100, background = green) { x, y ->
            val dx = x - 49.5
            val dy = y - 49.5
            if (dx * dx + dy * dy <= 20.0 * 20.0) white else null
        }
        val result = IconTrim.trim(pixels, 100, 100)
        assertFalse("브랜드 색은 배경으로 보지 않습니다", result.backgroundRemoved)
        assertFalse(result.cropped)
        assertEquals(green, result.pixels[0])
        assertEquals(green, result.pixels[50 * 100 + 5])
    }

    @Test
    fun `투명 여백이 있는 아이콘은 여백을 걷어내고 심볼만 남긴다`() {
        val transparent = 0x00000000
        val pixels = canvas(60, 60, background = transparent) { x, y ->
            if (x in 10..49 && y in 20..39) red else null
        }
        val result = IconTrim.trim(pixels, 60, 60)

        assertTrue(result.cropped)
        assertEquals(10, result.content.left)
        assertEquals(20, result.content.top)
        assertEquals(50, result.content.right)
        assertEquals(40, result.content.bottom)
    }

    @Test
    fun `전부 투명한 아이콘은 원본을 그대로 돌려준다`() {
        val pixels = IntArray(10 * 10) { 0 }
        val result = IconTrim.trim(pixels, 10, 10)
        assertFalse(result.backgroundRemoved)
        assertFalse(result.cropped)
        assertEquals(0, result.content.left)
        assertEquals(10, result.content.right)
    }

    @Test
    fun `가장자리에 닿지 않은 안쪽 색은 지우지 않는다`() {
        // 바깥 4px 회색 테두리(무채색 배경) 안에 흰 바탕 + 초록 점 — 가장자리 색만 지웁니다.
        val gray = 0xFF9E9E9E.toInt()
        val pixels = canvas(40, 40, background = gray) { x, y ->
            if (x in 4..35 && y in 4..35) {
                if (x in 18..21 && y in 18..21) green else white
            } else null
        }
        val result = IconTrim.trim(pixels, 40, 40)
        assertEquals("바깥 회색 테두리는 지워져야 합니다", 0, alpha(result.pixels[0]))
        assertEquals("안쪽 흰색은 남아야 합니다", white, result.pixels[10 * 40 + 10])
        assertEquals("가운데 초록 점도 남아야 합니다", green, result.pixels[19 * 40 + 19])
        assertEquals(4, result.content.left)
    }
}
