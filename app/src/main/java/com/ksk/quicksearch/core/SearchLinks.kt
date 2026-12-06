package com.ksk.quicksearch.core

import java.net.URLEncoder

/**
 * 검색창 위 버튼 바가 여는 주소를 만듭니다 (v1.2.1).
 *
 * 안드로이드 API(Uri 등)를 쓰지 않고 문자열만 다루므로, 앱을 띄우지 않고 JVM 단위 테스트로
 * 인코딩 결과까지 확인합니다. 화면에서 실제로 인텐트를 보내는 일은 [Openers] 가 맡습니다.
 *
 * 네이버 앱 안 브라우저(`naversearchapp://inappbrowser`)는 `url` 값이 **한 번 더 인코딩**되어야
 * 네이버 앱이 안쪽 주소를 제대로 풀어 줍니다. 그래서 증권·쇼핑은 웹 주소를 먼저 만들고
 * 그 주소를 통째로 인코딩해 딥링크에 넣습니다.
 */
object SearchLinks {

    /** 구글 검색(크롬). */
    fun google(query: String): String =
        "https://www.google.com/search?q=" + encode(query)

    /** 네이버 지도 앱 딥링크. `appname` 은 앱을 구분하는 값입니다. */
    fun naverMapApp(query: String, appName: String): String =
        "nmap://search?query=" + encode(query) + "&appname=" + appName

    /** 네이버 지도 앱이 없을 때 여는 웹 주소. */
    fun naverMapWeb(query: String): String =
        "https://map.naver.com/p/search/" + encode(query)

    /** 네이버 증권 검색 웹 주소. */
    fun naverStockWeb(query: String): String =
        "https://m.stock.naver.com/search?keyword=" + encode(query)

    /** 네이버 쇼핑 검색 웹 주소. */
    fun naverShopWeb(query: String): String =
        "https://msearch.shopping.naver.com/search/all?query=" + encode(query)

    /**
     * v1.2.4: 국가법령정보센터(law.go.kr) 법령 검색.
     * 법령명·조문으로 바로 찾는 `lsSc.do` 검색 화면을 엽니다.
     */
    fun lawGoKr(query: String): String =
        "https://www.law.go.kr/LSW/lsSc.do?menuId=1&query=" + encode(query)

    /** 네이버 앱 안 브라우저로 주소를 여는 딥링크. */
    fun naverInApp(url: String): String =
        "naversearchapp://inappbrowser?url=" + encode(url) + "&target=inapp&version=11"

    /** 증권: 네이버 앱 안 브라우저 딥링크. */
    fun naverStockApp(query: String): String = naverInApp(naverStockWeb(query))

    /** 쇼핑: 네이버 앱 안 브라우저 딥링크. */
    fun naverShopApp(query: String): String = naverInApp(naverShopWeb(query))

    /**
     * 검색어를 주소에 넣을 수 있는 형태로 바꿉니다.
     * 앞뒤 공백은 지우고, 띄어쓰기는 `+` 대신 `%20` 으로 씁니다(앱·브라우저 공통).
     */
    fun encode(value: String): String =
        URLEncoder.encode(value.trim(), "UTF-8").replace("+", "%20")
}
