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

    // ── v1.2.13: 실기기(스쿼클·원형 마스크) 아이콘 ────────────────────────────────────
    //  삼성 One UI 등에서는 getApplicationIcon 이 **스쿼클 마스크가 씌워진** 아이콘을 돌려줘
    //  네 모서리가 항상 투명합니다. 그 안쪽에 흰 배경 판이 들어 있어 v1.2.12 로는 지울 수 없었습니다.

    /**
     * 스쿼클(둥근 사각형) 마스크 **안쪽만** [plate] 로 채우고, [draw] 로 심볼을 그린 픽셀 배열.
     * 마스크 바깥은 투명합니다(실기기에서 마스크가 씌워진 아이콘과 같은 모양).
     */
    private fun masked(
        w: Int,
        h: Int,
        plate: Int,
        radius: Float = w * 0.30f,
        draw: (x: Int, y: Int) -> Int? = { _, _ -> null }
    ): IntArray {
        val pixels = IntArray(w * h) { 0 }
        val r = radius
        for (y in 0 until h) {
            for (x in 0 until w) {
                val px = x + 0.5f
                val py = y + 0.5f
                val cx = px.coerceIn(r, w - r)
                val cy = py.coerceIn(r, h - r)
                val dx = px - cx
                val dy = py - cy
                if (dx * dx + dy * dy > r * r) continue
                pixels[y * w + x] = draw(x, y) ?: plate
            }
        }
        return pixels
    }

    /** [pixels] 에서 투명하지 않은 픽셀 수. */
    private fun opaqueCount(pixels: IntArray) = pixels.count { alpha(it) > 8 }

    /** [pixels] 에서 불투명한 흰색 픽셀 수. */
    private fun whiteCount(pixels: IntArray) =
        pixels.count { alpha(it) > 8 && (it and 0xFFFFFF) == 0xFFFFFF }

    @Test
    fun `스쿼클 마스크 안의 흰 배경 판을 지우고 심볼만 남긴다 - 크롬형`() {
        val size = 200
        val blue = 0xFF4285F4.toInt()
        // 흰 배경 판 + 파란 원(지름 124) + 가운데 흰 원(지름 60). 가운데 흰 원은 지우면 안 됩니다.
        val pixels = masked(size, size, white) { x, y ->
            val dx = x - 99.5
            val dy = y - 99.5
            val d2 = dx * dx + dy * dy
            when {
                d2 <= 30.0 * 30.0 -> white
                d2 <= 62.0 * 62.0 -> blue
                else -> null
            }
        }
        val result = IconTrim.trim(pixels, size, size)

        assertTrue("스쿼클 안쪽 흰 배경 판을 지워야 합니다", result.backgroundRemoved)
        assertEquals("마스크 바깥 모서리는 원래도 투명합니다", 0, alpha(result.pixels[0]))
        assertEquals("위 가장자리 안쪽의 흰 배경 판이 남아 있습니다", 0, alpha(result.pixels[3 * size + 100]))
        assertEquals("파란 심볼은 남아야 합니다", blue, result.pixels[45 * size + 100])
        assertEquals("가운데 흰 원(심볼 안쪽)은 남아야 합니다", white, result.pixels[100 * size + 100])
        // 남은 그림은 파란 원(지름 124)까지만 — 흰 배경 판(스쿼클 전체, 200px)이 아니라.
        assertTrue("경계 상자 가로 ${result.content.width}", result.content.width in 118..130)
        assertTrue("경계 상자 세로 ${result.content.height}", result.content.height in 118..130)
    }

    @Test
    fun `스쿼클 마스크 안 흰 배경을 지워도 유튜브 재생 삼각형은 남는다`() {
        val size = 200
        val tubeRed = 0xFFFF0000.toInt()
        val pixels = masked(size, size, white) { x, y ->
            val inRect = x in 40..159 && y in 70..129
            val inTriangle = x in 88..127 && y in 84..115
            when {
                inTriangle -> white
                inRect -> tubeRed
                else -> null
            }
        }
        val result = IconTrim.trim(pixels, size, size)

        assertTrue("스쿼클 안쪽 흰 배경 판을 지워야 합니다", result.backgroundRemoved)
        assertEquals("위쪽 흰 배경 판이 남아 있습니다", 0, alpha(result.pixels[5 * size + 100]))
        assertEquals("빨간 아이콘 몸통은 남아야 합니다", tubeRed, result.pixels[75 * size + 50])
        assertEquals("재생 삼각형(안쪽 흰색)은 남아야 합니다", white, result.pixels[100 * size + 108])
        assertEquals(40, result.content.left)
        assertEquals(70, result.content.top)
        assertEquals(160, result.content.right)
        assertEquals(130, result.content.bottom)
    }

    @Test
    fun `스쿼클 마스크 안이라도 배경 판이 브랜드 색이면 지우지 않는다 - 네이버맵형`() {
        val size = 160
        // 초록 판이 아이콘 자체(브랜드)인 경우 — 지우면 빈 버튼이 됩니다.
        val pixels = masked(size, size, green) { x, y ->
            val dx = x - 79.5
            val dy = y - 79.5
            if (dx * dx + dy * dy <= 26.0 * 26.0) white else null
        }
        val result = IconTrim.trim(pixels, size, size)

        assertFalse("브랜드 색 판은 배경으로 보지 않습니다", result.backgroundRemoved)
        assertFalse(result.cropped)
        assertEquals(green, result.pixels[79 * size + 20])
    }

    @Test
    fun `스쿼클 안의 흰 판이 반투명 테두리를 가져도 끝까지 지운다`() {
        val size = 120
        val pixels = masked(size, size, white) { x, y ->
            val dx = x - 59.5
            val dy = y - 59.5
            if (dx * dx + dy * dy <= 20.0 * 20.0) red else null
        }
        // 마스크 가장자리 1px 을 반투명(안티에일리어싱 흉내)으로 바꿉니다.
        for (y in 1 until size - 1) {
            for (x in 1 until size - 1) {
                val i = y * size + x
                if (alpha(pixels[i]) <= 8) continue
                val touchesEmpty = alpha(pixels[i - 1]) <= 8 ||
                    alpha(pixels[i + 1]) <= 8 ||
                    alpha(pixels[i - size]) <= 8 ||
                    alpha(pixels[i + size]) <= 8
                if (touchesEmpty) pixels[i] = 0x78FFFFFF
            }
        }
        val result = IconTrim.trim(pixels, size, size)

        assertTrue("반투명 테두리가 있어도 배경 판을 지워야 합니다", result.backgroundRemoved)
        assertEquals("흰 배경 판이 남아 있습니다", 0, whiteCount(result.pixels))
        assertEquals("심볼(빨강)은 남아야 합니다", red, result.pixels[60 * size + 60])
        assertTrue(
            "남은 그림은 심볼(빨간 원, 1256px)까지만이어야 하는데 ${opaqueCount(result.pixels)}px 입니다",
            opaqueCount(result.pixels) in 1100..1400
        )
    }

    @Test
    fun `투명 바탕의 검은 테두리 그림은 배경 판으로 오해해 지우지 않는다`() {
        // 배경 판이 아이콘을 거의 덮지 않으므로(테두리만) 지우지 않고 원본 비율을 지킵니다.
        val size = 120
        val pixels = IntArray(size * size) { 0 }
        for (y in 40..79) {
            for (x in 30..89) {
                val edge = x == 30 || x == 89 || y == 40 || y == 79
                if (edge) pixels[y * size + x] = 0xFF000000.toInt()
            }
        }
        val result = IconTrim.trim(pixels, size, size)
        assertFalse("낱개 그림은 배경 판이 아닙니다", result.backgroundRemoved)
        assertEquals(30, result.content.left)
        assertEquals(90, result.content.right)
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
