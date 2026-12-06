package com.ksk.quicksearch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.3: 설정에서 켠 '검색 가능 앱' 목록의 저장 형식을 검증합니다.
 * `패키지\t방식\t딥링크\t이름` 줄을 줄바꿈으로 잇고, 켠 순서를 그대로 지킵니다.
 */
class PrefsSearchAppsTest {

    private fun app(
        label: String,
        pkg: String,
        mode: String,
        deepLink: String = ""
    ) = SearchableAppScanner.App(label, pkg, mode, deepLink)

    @Test
    fun `저장했다 읽으면 값이 그대로 돌아온다`() {
        val apps = listOf(
            app("YouTube", "com.google.android.youtube", SearchableAppScanner.Mode.DEEP_LINK, "vnd.youtube://results?search_query=%s"),
            app("쿠팡", "com.coupang.mobile", SearchableAppScanner.Mode.DEEP_LINK, "coupang://search?q=%s")
        )
        val raw = Prefs.formatSearchApps(apps)
        assertEquals(apps, Prefs.parseSearchApps(raw))
    }

    @Test
    fun `켠 순서를 그대로 지킨다`() {
        val apps = listOf(
            app("쿠팡", "com.coupang.mobile", SearchableAppScanner.Mode.DEEP_LINK, "coupang://search?q=%s"),
            app("YouTube", "com.google.android.youtube", SearchableAppScanner.Mode.DEEP_LINK, "vnd.youtube://results?search_query=%s")
        )
        assertEquals(
            listOf("com.coupang.mobile", "com.google.android.youtube"),
            Prefs.parseSearchApps(Prefs.formatSearchApps(apps)).map { it.packageName }
        )
    }

    @Test
    fun `빈 값과 깨진 줄은 건너뛴다`() {
        assertTrue(Prefs.parseSearchApps("").isEmpty())
        assertTrue(Prefs.parseSearchApps("\n\n").isEmpty())
        // 방식이 없는 줄, 패키지가 없는 줄
        assertTrue(Prefs.parseSearchApps("com.test").isEmpty())
        assertTrue(Prefs.parseSearchApps("\tACTION_SEARCH\t\t이름").isEmpty())
        assertEquals(
            listOf("com.test", "com.test2"),
            Prefs.parseSearchApps(
                "com.test\tACTION_SEARCH\nbroken\n\ncom.test2\tACTION_SEARCH\t\t테스트"
            ).map { it.packageName }
        )
    }

    @Test
    fun `딥링크와 이름이 비어 있어도 패키지명으로 채운다`() {
        val parsed = Prefs.parseSearchApps("com.test\tACTION_SEARCH")
        assertEquals(1, parsed.size)
        assertEquals("com.test", parsed[0].label)
        assertEquals("", parsed[0].deepLink)
    }

    @Test
    fun `같은 패키지가 두 번 있으면 처음 것만 쓴다`() {
        val parsed = Prefs.parseSearchApps(
            "com.test\tACTION_SEARCH\t\t테스트\ncom.test\t딥링크\tx://%s\t테스트2"
        )
        assertEquals(1, parsed.size)
        assertEquals(SearchableAppScanner.Mode.ACTION_SEARCH, parsed[0].mode)
        assertEquals("테스트", parsed[0].label)
    }

    @Test
    fun `탭과 줄바꿈은 공백으로 바꿔 저장 형식을 깨지 않는다`() {
        val messy = app("유\t튜브\n앱", "com.test", SearchableAppScanner.Mode.DEEP_LINK, "x://a\tb")
        val raw = Prefs.formatSearchApps(listOf(messy))
        val parsed = Prefs.parseSearchApps(raw)
        assertEquals(1, parsed.size)
        assertEquals("유 튜브 앱", parsed[0].label)
        assertEquals("x://a b", parsed[0].deepLink)
        assertEquals("com.test", parsed[0].packageName)
    }

    @Test
    fun `패키지나 방식이 빈 항목은 저장하지 않는다`() {
        assertEquals(
            "",
            Prefs.formatSearchApps(
                listOf(
                    app("이름", "", SearchableAppScanner.Mode.DEEP_LINK),
                    app("이름", "com.test", "")
                )
            )
        )
    }
}
