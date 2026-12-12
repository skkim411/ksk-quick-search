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
    fun `여울과 구글 할 일 버튼은 쇼핑 뒤에 붙는다`() {
        assertEquals(
            listOf(
                SearchButtons.GOOGLE, SearchButtons.MAP, SearchButtons.STOCK, SearchButtons.SHOP,
                SearchButtons.PICKLE, SearchButtons.GOOGLE_TASKS
            ),
            SearchButtons.active(
                google = true, map = true, stock = true, shop = true,
                pickle = true, googleTasks = true
            )
        )
        assertEquals(
            listOf(SearchButtons.PICKLE),
            SearchButtons.active(
                google = false, map = false, stock = false, shop = false,
                pickle = true, googleTasks = false
            )
        )
        // 기본값(옛 호출)은 여울·구글 할 일을 그리지 않습니다.
        assertEquals(4, SearchButtons.active(true, true, true, true).size)
    }

    @Test
    fun `고정 버튼 뒤에 감지된 앱 버튼이 켠 순서대로 붙는다`() {
        val fixed = SearchButtons.active(true, true, true, true, pickle = true, googleTasks = true)
        val rail = SearchButtons.rail(
            fixed,
            listOf("com.google.android.youtube", "com.coupang.mobile")
        )
        assertEquals(8, rail.size)
        assertEquals(SearchButtons.PICKLE, rail[4])
        assertEquals(SearchButtons.GOOGLE_TASKS, rail[5])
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
    fun `모두 끄면 아무것도 그리지 않고 버튼도 없다`() {
        val buttons = SearchButtons.active(false, false, false, false, false, false)
        assertTrue(buttons.isEmpty())
        assertEquals(0, SearchButtons.rail(emptyList(), emptyList()).size)
    }

    @Test
    fun `v128부터는 켜 둔 버튼을 개수 제한 없이 모두 그린다`() {
        // v1.2.8: `···` 더보기와 10개 제한이 없어졌습니다. 목록을 자르지 않고 그대로 그립니다.
        val fixed = SearchButtons.active(true, true, true, true, true, true)
        val packages = (1..12).map { "pkg$it" }
        val rail = SearchButtons.rail(fixed, packages)
        assertEquals(6 + 12, rail.size)
        assertEquals(SearchButtons.appId("pkg1"), rail[6])
        assertEquals(rail, SearchButtons.order(rail, emptyList()))
    }

    @Test
    fun `음수나 0 같은 비정상 값에도 터지지 않는다`() {
        assertEquals(0, SearchButtons.rail(emptyList(), emptyList()).size)
        assertEquals(emptyList<String>(), SearchButtons.order(emptyList(), listOf("spacer:1")))
    }

    // ---------------------------------------------------------------- v1.2.4 순서 · 빈 공간 · 국가법령정보

    @Test
    fun `국가법령정보 버튼은 쇼핑 뒤 여울 앞에 붙는다`() {
        assertEquals(
            listOf(
                SearchButtons.GOOGLE, SearchButtons.MAP, SearchButtons.STOCK, SearchButtons.SHOP,
                SearchButtons.LAW, SearchButtons.PICKLE, SearchButtons.GOOGLE_TASKS
            ),
            SearchButtons.active(
                google = true, map = true, stock = true, shop = true,
                law = true, pickle = true, googleTasks = true
            )
        )
        assertEquals("law_go_kr", SearchButtons.LAW)
        assertEquals("국가법령정보", SearchButtons.fixedLabel(SearchButtons.LAW))
        // 기본값(옛 호출)에는 법령 버튼이 들어가지 않습니다.
        assertEquals(4, SearchButtons.active(true, true, true, true).size)
    }

    @Test
    fun `저장한 순서를 먼저 따르고 없는 버튼은 기본 순서 뒤에 붙는다`() {
        val ids = SearchButtons.rail(
            SearchButtons.active(true, true, true, true, true, true, true),
            listOf("com.google.android.youtube")
        )
        val saved = listOf(
            SearchButtons.PICKLE, SearchButtons.GOOGLE_TASKS, SearchButtons.GOOGLE
        )
        assertEquals(
            listOf(
                SearchButtons.PICKLE, SearchButtons.GOOGLE_TASKS, SearchButtons.GOOGLE,
                SearchButtons.MAP, SearchButtons.STOCK, SearchButtons.SHOP, SearchButtons.LAW,
                "app:com.google.android.youtube"
            ),
            SearchButtons.order(ids, saved)
        )
    }

    @Test
    fun `순서에 남아 있어도 꺼진 버튼과 모르는 id 는 그리지 않는다`() {
        // 증권을 끈 상태: 저장 순서에 stock 이 있어도 빠집니다.
        val ids = SearchButtons.rail(
            SearchButtons.active(true, true, false, true, true, true, true),
            emptyList()
        )
        val saved = listOf(
            SearchButtons.STOCK, SearchButtons.GOOGLE, "app:com.gone.app", SearchButtons.MAP
        )
        assertEquals(
            listOf(SearchButtons.GOOGLE, SearchButtons.MAP, SearchButtons.SHOP, SearchButtons.LAW, SearchButtons.PICKLE, SearchButtons.GOOGLE_TASKS),
            SearchButtons.order(ids, saved)
        )
        // 켜진 버튼이 하나도 없으면 빈 공간만 있어도 아무것도 그리지 않습니다.
        val spacer = SearchButtons.newSpacerId(emptyList(), 7L)
        assertTrue(SearchButtons.order(emptyList(), listOf(spacer)).isEmpty())
    }

    @Test
    fun `저장된 옛 솔이 자리는 구글 할 일 자리로 옮겨진다`() {
        // v1.2.23: v1.2.22까지는 `securefolder` 가 저장 순서에 남아 있었습니다. 그 자리에 그대로 구글 할 일을 둡니다.
        val ids = SearchButtons.rail(
            SearchButtons.active(true, true, true, true, law = true, pickle = true, googleTasks = true),
            emptyList()
        )
        val saved = listOf(
            SearchButtons.GOOGLE, SearchButtons.LEGACY_SECURE_FOLDER,
            SearchButtons.MAP, SearchButtons.PICKLE
        )
        assertEquals(
            listOf(
                SearchButtons.GOOGLE, SearchButtons.GOOGLE_TASKS, SearchButtons.MAP,
                SearchButtons.PICKLE, SearchButtons.STOCK, SearchButtons.SHOP, SearchButtons.LAW
            ),
            SearchButtons.order(ids, saved)
        )
        assertEquals(SearchButtons.GOOGLE_TASKS, SearchButtons.migrate(" securefolder "))
        assertEquals(SearchButtons.GOOGLE, SearchButtons.migrate(SearchButtons.GOOGLE))
        assertEquals("구글 할 일", SearchButtons.fixedLabel(SearchButtons.GOOGLE_TASKS))
        assertEquals("google_tasks", SearchButtons.GOOGLE_TASKS)
        // 옛 솔이는 이제 어느 순서에 있어도 그리지 않습니다(옮겨진 id 만 남습니다).
        assertTrue(SearchButtons.order(ids, listOf(SearchButtons.LEGACY_SECURE_FOLDER)).first() == SearchButtons.GOOGLE_TASKS)
    }

    @Test
    fun `빈 공간 id 는 겹치지 않고 같은 자리에 남는다`() {
        val first = SearchButtons.newSpacerId(emptyList(), 1_700_000_000_000L)
        assertEquals("spacer:1700000000000", first)
        val second = SearchButtons.newSpacerId(listOf(first), 1_700_000_000_000L)
        assertEquals("spacer:1700000000001", second)
        assertTrue(SearchButtons.isSpacer(first))
        assertFalse(SearchButtons.isSpacer(SearchButtons.GOOGLE))

        val ids = SearchButtons.rail(SearchButtons.active(true, true, true, true), emptyList())
        val saved = listOf(SearchButtons.GOOGLE, first, SearchButtons.MAP, second)
        assertEquals(
            listOf(SearchButtons.GOOGLE, first, SearchButtons.MAP, second, SearchButtons.STOCK, SearchButtons.SHOP),
            SearchButtons.order(ids, saved)
        )
    }

    @Test
    fun `순서 이동과 빈 공간 삭제가 목록에 그대로 반영된다`() {
        val spacer = SearchButtons.newSpacerId(emptyList(), 42L)
        val ids = listOf(SearchButtons.GOOGLE, SearchButtons.MAP, spacer, SearchButtons.STOCK)

        assertEquals(
            listOf(SearchButtons.GOOGLE, spacer, SearchButtons.MAP, SearchButtons.STOCK),
            SearchButtons.move(ids, SearchButtons.MAP, 1)
        )
        assertEquals(
            listOf(SearchButtons.MAP, spacer, SearchButtons.GOOGLE, SearchButtons.STOCK),
            SearchButtons.move(ids, SearchButtons.GOOGLE, 2)
        )
        // 0칸 이동은 그대로
        assertEquals(ids, SearchButtons.move(ids, SearchButtons.GOOGLE, 0))
        // 맨 위에서 더 올리거나 맨 아래에서 더 내리면 그대로 둡니다.
        assertEquals(ids, SearchButtons.move(ids, SearchButtons.GOOGLE, -1))
        assertEquals(ids, SearchButtons.move(ids, SearchButtons.STOCK, 1))
        // 없는 id 는 아무 일도 하지 않습니다.
        assertEquals(ids, SearchButtons.move(ids, "spacer:404", 1))

        assertEquals(
            listOf(SearchButtons.GOOGLE, SearchButtons.MAP, SearchButtons.STOCK),
            SearchButtons.remove(ids, spacer)
        )
        assertEquals(ids, SearchButtons.remove(ids, "spacer:404"))
    }

    @Test
    fun `결과 카드는 세로 버튼 줄 폭(최대 54dp) 만큼 오른쪽을 비운다`() {
        // v1.2.5: 연락처의 전화·문자·카톡 버튼이 우측 세로 아이콘 밑에 깔리지 않게 하는 여백.
        // v1.2.8: 버튼 최대 36dp + 오른쪽 여백 8dp + 여유 10dp = 54dp 입니다.
        assertEquals(36, RailFit.MAX_BUTTON_DP.toInt())
        assertEquals(7, RailFit.DEFAULT_GAP_DP.toInt())
        assertEquals(8, SearchButtons.RAIL_END_DP)
        assertEquals(10, SearchButtons.RAIL_CLEARANCE_DP)
        assertEquals(54, SearchButtons.RESULT_END_INSET_DP)
        assertEquals(54, RailFit.fit(3, 500f).endInsetDp)
        assertEquals(
            SearchButtons.RAIL_END_DP + SearchButtons.RAIL_CLEARANCE_DP,
            SearchButtons.RESULT_END_INSET_DP - RailFit.MAX_BUTTON_DP.toInt()
        )
    }
}
