package com.ksk.quicksearch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.2: 검색창 위 세로 버튼 목록의 구성·접기·펼치기 규칙을 앱 없이 검증합니다.
 * 지금은 버튼이 4개뿐이라 `···`가 화면에 나오지 않지만, 5개가 되는 순간의 동작을 여기서 고정합니다.
 */
class SearchButtonsTest {

    @Test
    fun `켜 둔 버튼만 정해진 순서대로 돌려준다`() {
        assertEquals(
            listOf(SearchButtons.GOOGLE, SearchButtons.MAP, SearchButtons.STOCK, SearchButtons.SHOP),
            SearchButtons.active(google = true, map = true, stock = true, shop = true)
        )
        // 순서는 설정값과 상관없이 항상 구글 → 지도 → 증권 → 쇼핑
        assertEquals(
            listOf(SearchButtons.GOOGLE, SearchButtons.STOCK),
            SearchButtons.active(google = true, map = false, stock = true, shop = false)
        )
        assertEquals(
            listOf(SearchButtons.SHOP),
            SearchButtons.active(google = false, map = false, stock = false, shop = true)
        )
    }

    @Test
    fun `모두 끄면 아무것도 그리지 않고 더보기 버튼도 없다`() {
        val buttons = SearchButtons.active(google = false, map = false, stock = false, shop = false)
        assertTrue(buttons.isEmpty())
        assertFalse(SearchButtons.showsMore(buttons.size))
        assertEquals(0, SearchButtons.visibleCount(0, expanded = false))
        assertEquals(0, SearchButtons.hiddenCount(0, expanded = false))
    }

    @Test
    fun `4개 이하면 펼침 상태와 상관없이 전부 보이고 더보기가 없다`() {
        for (total in 0..SearchButtons.COLLAPSED_VISIBLE) {
            assertFalse("total=$total", SearchButtons.showsMore(total))
            assertEquals("total=$total", total, SearchButtons.visibleCount(total, expanded = false))
            assertEquals("total=$total", total, SearchButtons.visibleCount(total, expanded = true))
            assertEquals("total=$total", 0, SearchButtons.hiddenCount(total, expanded = false))
        }
    }

    @Test
    fun `5개 이상이면 접힌 상태에서 4개만 보이고 나머지는 더보기 뒤에 숨는다`() {
        assertTrue(SearchButtons.showsMore(5))
        assertEquals(4, SearchButtons.visibleCount(5, expanded = false))
        assertEquals(1, SearchButtons.hiddenCount(5, expanded = false))

        assertTrue(SearchButtons.showsMore(7))
        assertEquals(4, SearchButtons.visibleCount(7, expanded = false))
        assertEquals(3, SearchButtons.hiddenCount(7, expanded = false))
    }

    @Test
    fun `더보기를 누르면 전부 펼쳐지고 다시 누르면 4개로 접힌다`() {
        val total = 6
        assertEquals(total, SearchButtons.visibleCount(total, expanded = true))
        assertEquals(0, SearchButtons.hiddenCount(total, expanded = true))
        // 같은 상태를 두 번 접었다 펴도 값이 흔들리지 않는다.
        assertEquals(4, SearchButtons.visibleCount(total, expanded = false))
        assertEquals(2, SearchButtons.hiddenCount(total, expanded = false))
        assertEquals(total, SearchButtons.visibleCount(total, expanded = true))
    }

    @Test
    fun `목록 앞 4개는 접힌 상태에서도 그대로 남는다`() {
        // 화면 코드는 active.take(visibleCount) 로 그리므로, 앞 4개가 잘리지 않는지 확인합니다.
        val active = SearchButtons.active(true, true, true, true) + listOf("news", "image")
        val collapsed = active.take(SearchButtons.visibleCount(active.size, expanded = false))
        assertEquals(4, collapsed.size)
        assertEquals(active.subList(0, 4), collapsed)
    }

    @Test
    fun `음수나 0 같은 비정상 값에도 터지지 않는다`() {
        assertEquals(0, SearchButtons.visibleCount(-3, expanded = false))
        assertEquals(0, SearchButtons.hiddenCount(-3, expanded = false))
        assertFalse(SearchButtons.showsMore(-1))
    }
}
