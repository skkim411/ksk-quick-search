package com.ksk.quicksearch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.1: 검색 버튼 바가 여는 주소를 앱 없이 검증합니다.
 * 네이버 앱 딥링크는 안쪽 주소를 한 번 더 인코딩하므로, 그 결과까지 그대로 확인합니다.
 */
class SearchLinksTest {

    @Test
    fun `구글 검색 주소는 검색어를 UTF-8 로 인코딩한다`() {
        assertEquals(
            "https://www.google.com/search?q=%EC%82%BC%EC%84%B1%EC%A0%84%EC%9E%90",
            SearchLinks.google("삼성전자")
        )
    }

    @Test
    fun `검색어 앞뒤 공백은 지우고 띄어쓰기는 %20 으로 쓴다`() {
        assertEquals(
            "https://www.google.com/search?q=%EB%AC%B4%EC%84%A0%20%EC%9D%B4%EC%96%B4%ED%8F%B0",
            SearchLinks.google("  무선 이어폰 ")
        )
        assertEquals("iPhone%2015", SearchLinks.encode(" iPhone 15 "))
    }

    @Test
    fun `네이버 지도는 앱 딥링크와 웹 주소를 모두 만든다`() {
        assertEquals(
            "nmap://search?query=%EA%B0%95%EB%82%A8%EC%97%AD&appname=com.ksk.quicksearch",
            SearchLinks.naverMapApp("강남역", "com.ksk.quicksearch")
        )
        assertEquals(
            "https://map.naver.com/p/search/%EA%B0%95%EB%82%A8%EC%97%AD",
            SearchLinks.naverMapWeb("강남역")
        )
    }

    @Test
    fun `네이버 증권은 앱 안 브라우저 딥링크 안에 웹 주소를 한 번 더 인코딩해 넣는다`() {
        assertEquals(
            "https://m.stock.naver.com/search?keyword=%EC%82%BC%EC%84%B1%EC%A0%84%EC%9E%90",
            SearchLinks.naverStockWeb("삼성전자")
        )
        assertEquals(
            "naversearchapp://inappbrowser?url=" +
                "https%3A%2F%2Fm.stock.naver.com%2Fsearch%3Fkeyword%3D" +
                "%25EC%2582%25BC%25EC%2584%25B1%25EC%25A0%2584%25EC%259E%2590" +
                "&target=inapp&version=11",
            SearchLinks.naverStockApp("삼성전자")
        )
    }

    @Test
    fun `네이버 쇼핑은 앱 안 브라우저 딥링크 안에 웹 주소를 한 번 더 인코딩해 넣는다`() {
        assertEquals(
            "https://msearch.shopping.naver.com/search/all?query=%EB%AC%B4%EC%84%A0%20%EC%9D%B4%EC%96%B4%ED%8F%B0",
            SearchLinks.naverShopWeb("무선 이어폰")
        )
        val deep = SearchLinks.naverShopApp("무선 이어폰")
        assertTrue(deep.startsWith("naversearchapp://inappbrowser?url=https%3A%2F%2Fmsearch.shopping.naver.com%2Fsearch%2Fall%3Fquery%3D"))
        assertTrue(deep.endsWith("&target=inapp&version=11"))
    }

    @Test
    fun `국가법령정보는 법령 검색 주소로 검색어를 인코딩한다`() {
        assertEquals(
            "https://www.law.go.kr/LSW/lsSc.do?menuId=1&query=%EA%B1%B4%EC%B6%95%EB%B2%95",
            SearchLinks.lawGoKr("건축법")
        )
        assertEquals(
            "https://www.law.go.kr/LSW/lsSc.do?menuId=1&query=%EA%B0%9C%EC%9D%B8%EC%A0%95%EB%B3%B4%20%EB%B3%B4%ED%98%B8%EB%B2%95",
            SearchLinks.lawGoKr("  개인정보 보호법 ")
        )
    }

    @Test
    fun `네이버 앱 딥링크는 target 과 version 을 항상 붙인다`() {
        assertEquals(
            "naversearchapp://inappbrowser?url=https%3A%2F%2Fexample.com%2Fa%3Fb%3D1&target=inapp&version=11",
            SearchLinks.naverInApp("https://example.com/a?b=1")
        )
    }
}
