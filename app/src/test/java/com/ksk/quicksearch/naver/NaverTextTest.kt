package com.ksk.quicksearch.naver

import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.search.SectionOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.0 네이버 외부 검색의 순수 로직 테스트.
 * 실제 네트워크 호출 없이, 응답 문자열 다듬기와 섹션 순서·주소 조합만 확인합니다.
 */
class NaverTextTest {

    @Test
    fun `검색어 강조 태그를 지운다`() {
        assertEquals("삼성전자", NaverText.clean("<b>삼성</b>전자"))
        assertEquals("무선 이어폰", NaverText.clean("<b>무선</b> 이어폰"))
    }

    @Test
    fun `HTML 엔티티를 풀어 준다`() {
        assertEquals("A&B <특가>", NaverText.clean("A&amp;B &lt;특가&gt;"))
        assertEquals("따옴표 '표시'", NaverText.clean("따옴표 &#39;표시&#39;"))
    }

    @Test
    fun `가격은 세 자리마다 쉼표와 원을 붙인다`() {
        assertEquals("1,234,000원", NaverText.price(1234000))
        assertEquals("890원", NaverText.price(890))
        assertEquals("", NaverText.price(0))
    }

    @Test
    fun `인증 오류를 구분한다`() {
        assertTrue(NaverText.isAuthError("HTTP 401: {\"errorCode\":\"024\"}"))
        assertTrue(NaverText.isAuthError("HTTP 403: forbidden"))
        assertTrue(!NaverText.isAuthError("HTTP 500: server error"))
    }

    @Test
    fun `네이버 섹션은 기기 섹션 뒤에 지도-증권-쇼핑 순으로 온다`() {
        assertEquals(
            listOf(Kind.NAVER_MAP, Kind.NAVER_STOCK, Kind.NAVER_SHOP),
            SectionOrder.ORDER.takeLast(3)
        )
        assertTrue(SectionOrder.indexOf(Kind.NAVER_MAP) > SectionOrder.indexOf(Kind.CALL))
        assertTrue(SectionOrder.indexOf(Kind.NAVER_STOCK) > SectionOrder.indexOf(Kind.NAVER_MAP))
        assertTrue(SectionOrder.indexOf(Kind.NAVER_SHOP) > SectionOrder.indexOf(Kind.NAVER_STOCK))
    }

    @Test
    fun `증권 종목 주소는 증권 호스트와 경로를 합친다`() {
        val stock = NaverStockItem(
            name = "삼성전자",
            code = "005930",
            market = "코스피",
            category = "stock",
            path = "/domestic/stock/005930/total"
        )
        assertEquals("코스피 · 005930", stock.subtitle)
        assertEquals("https://m.stock.naver.com/domestic/stock/005930/total", stock.url)
    }

    @Test
    fun `지도 결과 부제는 카테고리와 도로명 주소를 붙인다`() {
        val map = NaverMapItem(
            title = "강남역",
            category = "지하철역",
            address = "서울 강남구 강남대로 396",
            roadAddress = "서울 강남구 강남대로 396",
            telephone = "",
            link = ""
        )
        assertEquals("지하철역 · 서울 강남구 강남대로 396", map.subtitle)
    }

    @Test
    fun `쇼핑 결과 부제는 판매처와 가격을 붙인다`() {
        val shop = NaverShopItem(
            title = "무선 이어폰",
            mall = "네이버",
            price = 39900,
            link = "",
            image = "",
            brand = ""
        )
        assertEquals("네이버 · 39,900원", shop.subtitle)
    }

    @Test
    fun `외부 검색 종류만 원격으로 구분된다`() {
        assertTrue(Kind.isRemote(Kind.NAVER_MAP))
        assertTrue(Kind.isRemote(Kind.NAVER_STOCK))
        assertTrue(Kind.isRemote(Kind.NAVER_SHOP))
        assertTrue(!Kind.isRemote(Kind.CONTACT))
        assertTrue(!Kind.isRemote(Kind.FILE))
    }
}
