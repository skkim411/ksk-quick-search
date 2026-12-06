package com.ksk.quicksearch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.3: 검색창 위 세로 버튼 목록의 구성 · 10개 기준 · 감지 앱 버튼 규칙을 앱 없이 검증합니다.
 * v1.2.2에서는 4개에서 접혔지만, v1.2.3은 **10개까지 그대로 노출**하는 것이 기준입니다.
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
    fun `여울과 솔이 버튼은 쇼핑 뒤에 붙는다`() {
        assertEquals(
            listOf(
                SearchButtons.GOOGLE, SearchButtons.MAP, SearchButtons.STOCK, SearchButtons.SHOP,
                SearchButtons.PICKLE, SearchButtons.SECURE_FOLDER
            ),
            SearchButtons.active(
                google = true, map = true, stock = true, shop = true,
                pickle = true, secureFolder = true
            )
        )
        assertEquals(
            listOf(SearchButtons.PICKLE),
            SearchButtons.active(
                google = false, map = false, stock = false, shop = false,
                pickle = true, secureFolder = false
            )
        )
        // 기본값(옛 호출)은 여울·솔이를 그리지 않습니다.
        assertEquals(4, SearchButtons.active(true, true, true, true).size)
    }

    @Test
    fun `고정 버튼 뒤에 감지된 앱 버튼이 켠 순서대로 붙는다`() {
        val fixed = SearchButtons.active(true, true, true, true, pickle = true, secureFolder = true)
        val rail = SearchButtons.rail(
            fixed,
            listOf("com.google.android.youtube", "com.coupang.mobile")
        )
        assertEquals(8, rail.size)
        assertEquals(SearchButtons.PICKLE, rail[4])
        assertEquals(SearchButtons.SECURE_FOLDER, rail[5])
        assertEquals("app:com.google.android.youtube", rail[6])
        assertEquals("com.coupang.mobile", SearchButtons.packageOf(rail[7]))
        assertNull(SearchButtons.packageOf(SearchButtons.GOOGLE))
        assertNull(SearchButtons.packageOf("app:"))
    }

    @Test
    fun `빈 패키지와 중복 버튼은 버린다`() {
        val rail = SearchButtons.rail(
            listOf(SearchButtons.GOOGLE, SearchButtons.GOOGLE),
            listOf("", "  ", "com.google.android.youtube", "com.google.android.youtube", " com.google.android.youtube ")
        )
        assertEquals(
            listOf(SearchButtons.GOOGLE, "app:com.google.android.youtube"),
            rail
        )
    }

    @Test
    fun `모두 끄면 아무것도 그리지 않고 더보기 버튼도 없다`() {
        val buttons = SearchButtons.active(false, false, false, false, false, false)
        assertTrue(buttons.isEmpty())
        assertFalse(SearchButtons.showsMore(buttons.size))
        assertEquals(0, SearchButtons.visibleCount(0, expanded = false))
        assertEquals(0, SearchButtons.hiddenCount(0, expanded = false))
    }

    @Test
    fun `10개까지는 펼침 상태와 상관없이 전부 보이고 더보기가 없다`() {
        for (total in 0..SearchButtons.COLLAPSED_VISIBLE) {
            assertFalse("total=$total", SearchButtons.showsMore(total))
            assertEquals("total=$total", total, SearchButtons.visibleCount(total, expanded = false))
            assertEquals("total=$total", total, SearchButtons.visibleCount(total, expanded = true))
            assertEquals("total=$total", 0, SearchButtons.hiddenCount(total, expanded = false))
        }
        // v1.2.3 기준값 자체를 고정합니다.
        assertEquals(10, SearchButtons.COLLAPSED_VISIBLE)
    }

    @Test
    fun `11개부터는 접힌 상태에서 10개만 보이고 나머지는 더보기 뒤에 숨는다`() {
        assertTrue(SearchButtons.showsMore(11))
        assertEquals(10, SearchButtons.visibleCount(11, expanded = false))
        assertEquals(1, SearchButtons.hiddenCount(11, expanded = false))

        assertTrue(SearchButtons.showsMore(15))
        assertEquals(10, SearchButtons.visibleCount(15, expanded = false))
        assertEquals(5, SearchButtons.hiddenCount(15, expanded = false))
    }

    @Test
    fun `더보기를 누르면 전부 펼쳐지고 다시 누르면 10개로 접힌다`() {
        val total = 13
        assertEquals(total, SearchButtons.visibleCount(total, expanded = true))
        assertEquals(0, SearchButtons.hiddenCount(total, expanded = true))
        // 같은 상태를 두 번 접었다 펴도 값이 흔들리지 않는다.
        assertEquals(10, SearchButtons.visibleCount(total, expanded = false))
        assertEquals(3, SearchButtons.hiddenCount(total, expanded = false))
        assertEquals(total, SearchButtons.visibleCount(total, expanded = true))
    }

    @Test
    fun `목록 앞 10개는 접힌 상태에서도 그대로 남는다`() {
        // 화면 코드는 specs.take(visibleCount) 로 그리므로, 앞 10개가 잘리지 않는지 확인합니다.
        val active = SearchButtons.active(true, true, true, true, true, true) +
            listOf(
                SearchButtons.appId("a"), SearchButtons.appId("b"), SearchButtons.appId("c"),
                SearchButtons.appId("d"), SearchButtons.appId("e"), SearchButtons.appId("f")
            )
        val collapsed = active.take(SearchButtons.visibleCount(active.size, expanded = false))
        assertEquals(10, collapsed.size)
        assertEquals(active.subList(0, 10), collapsed)
        // 11번째부터는 펼쳐야 보입니다.
        assertEquals(SearchButtons.appId("e"), active[10])
    }

    @Test
    fun `음수나 0 같은 비정상 값에도 터지지 않는다`() {
        assertEquals(0, SearchButtons.visibleCount(-3, expanded = false))
        assertEquals(0, SearchButtons.hiddenCount(-3, expanded = false))
        assertFalse(SearchButtons.showsMore(-1))
        assertEquals(0, SearchButtons.rail(emptyList(), emptyList()).size)
    }
}
