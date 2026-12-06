package com.ksk.quicksearch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.3: '검색 바로가기' 앱 스캔의 순수 부분(중복 제외 · 정리 · 검색어 URL · 첫 글자)을 검증합니다.
 * 실제 `PackageManager` 스캔은 기기에서만 돌므로 여기서는 규칙만 고정합니다.
 */
class SearchableAppScannerTest {

    @Test
    fun `후보 딥링크 6종이 지시한 목록 그대로다`() {
        assertEquals(6, SearchableAppScanner.DEEP_LINKS.size)
        val pairs = SearchableAppScanner.DEEP_LINKS.map { it.label to it.template }
        assertTrue(pairs.contains("YouTube" to "vnd.youtube://results?search_query=%s"))
        assertTrue(pairs.contains("쿠팡" to "coupang://search?q=%s"))
        assertTrue(pairs.contains("네이버" to "naversearchapp://"))
        assertTrue(pairs.contains("X" to "twitter://search?query=%s"))
        assertTrue(pairs.contains("당근" to "daangn://"))
        assertTrue(pairs.contains("인스타그램" to "instagram://"))
    }

    @Test
    fun `고정 버튼 앱과 시스템은 감지에서 뺀다`() {
        assertTrue(SearchableAppScanner.isExcluded("com.android.chrome"))
        assertTrue(SearchableAppScanner.isExcluded("com.nhn.android.search"))
        assertTrue(SearchableAppScanner.isExcluded("com.nhn.android.nmap"))
        assertTrue(SearchableAppScanner.isExcluded("com.google.android.googlequicksearchbox"))
        assertTrue(SearchableAppScanner.isExcluded("android"))
        assertTrue(SearchableAppScanner.isExcluded("  "))
        assertFalse(SearchableAppScanner.isExcluded("com.google.android.youtube"))
        assertFalse(SearchableAppScanner.isExcluded("com.coupang.mobile"))
        // 대소문자가 섞여도 같은 규칙으로 뺍니다.
        assertTrue(SearchableAppScanner.isExcluded("COM.ANDROID.CHROME"))
    }

    @Test
    fun `패키지가 같으면 먼저 온 방식을 남기고 이름순으로 정리한다`() {
        val merged = SearchableAppScanner.merge(
            listOf(
                SearchableAppScanner.App("유튜브", "com.google.android.youtube", SearchableAppScanner.Mode.ACTION_SEARCH),
                SearchableAppScanner.App("YouTube", "com.google.android.youtube", SearchableAppScanner.Mode.DEEP_LINK, "vnd.youtube://results?search_query=%s"),
                SearchableAppScanner.App("쿠팡", "com.coupang.mobile", SearchableAppScanner.Mode.DEEP_LINK, "coupang://search?q=%s")
            )
        )
        assertEquals(2, merged.size)
        // 이름순(유튜브 < 쿠팡)
        assertEquals("com.google.android.youtube", merged[0].packageName)
        assertEquals(SearchableAppScanner.Mode.ACTION_SEARCH, merged[0].mode)
        assertEquals("com.coupang.mobile", merged[1].packageName)
    }

    @Test
    fun `이름을 못 읽어 패키지명으로 채운 항목은 이름이 있는 항목으로 바꾼다`() {
        val merged = SearchableAppScanner.merge(
            listOf(
                SearchableAppScanner.App("com.coupang.mobile", "com.coupang.mobile", SearchableAppScanner.Mode.DEEP_LINK, "coupang://search?q=%s"),
                SearchableAppScanner.App("쿠팡", "com.coupang.mobile", SearchableAppScanner.Mode.DEEP_LINK, "coupang://search?q=%s")
            )
        )
        assertEquals(1, merged.size)
        assertEquals("쿠팡", merged[0].label)
    }

    @Test
    fun `검색어는 URL 인코딩해서 넣는다`() {
        assertEquals("%EC%95%84%EC%9D%B4%EC%9C%A0", SearchableAppScanner.encodeQuery("아이유"))
        assertEquals("a%20b", SearchableAppScanner.encodeQuery("a b"))
        assertEquals("C%2B%2B", SearchableAppScanner.encodeQuery("C++"))
        // 앞뒤 공백은 지우고 넣습니다.
        assertEquals("%EC%85%80%ED%94%84", SearchableAppScanner.encodeQuery("  셀프  "))

        assertEquals(
            "vnd.youtube://results?search_query=%EC%95%84%EC%9D%B4%EC%9C%A0",
            SearchableAppScanner.searchUri("vnd.youtube://results?search_query=%s", "아이유")
        )
    }

    @Test
    fun `검색어 자리가 없는 딥링크는 검색어를 넘기지 않는다`() {
        assertNull(SearchableAppScanner.searchUri("daangn://", "당근"))
        assertNull(SearchableAppScanner.searchUri("instagram://", "인스타"))
        assertNull(SearchableAppScanner.searchUri("", "쿼리"))
        assertNull(SearchableAppScanner.searchUri("   ", "쿼리"))
    }

    @Test
    fun `버튼 글자는 앱 이름 첫 글자다`() {
        assertEquals("Y", SearchableAppScanner.initial("YouTube"))
        assertEquals("쿠", SearchableAppScanner.initial("쿠팡"))
        assertEquals("X", SearchableAppScanner.initial("x"))
        assertEquals("?", SearchableAppScanner.initial("   "))
        assertEquals("?", SearchableAppScanner.initial(""))
    }

    @Test
    fun `배지에 쓸 방식 이름이 비어 있지 않다`() {
        val app = SearchableAppScanner.App("테스트", "com.test", SearchableAppScanner.Mode.ACTION_WEB_SEARCH)
        assertEquals("ACTION_WEB_SEARCH", app.modeLabel)
        assertEquals("딥링크", SearchableAppScanner.App("테스트", "com.test", SearchableAppScanner.Mode.DEEP_LINK).modeLabel)
    }
}
