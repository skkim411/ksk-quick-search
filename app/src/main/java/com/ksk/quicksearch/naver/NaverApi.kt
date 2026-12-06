package com.ksk.quicksearch.naver

import com.ksk.quicksearch.net.HttpJson
import org.json.JSONObject
import java.net.URLEncoder

/** 네이버 지도(지역) 검색 한 건. */
data class NaverMapItem(
    val title: String,
    val category: String,
    val address: String,
    val roadAddress: String,
    val telephone: String,
    val link: String
) {
    /** 카드 부제: `음식점 · 경기 고양시 일산동구 ...` */
    val subtitle: String
        get() {
            val place = roadAddress.ifBlank { address }
            return listOf(category, place).filter { it.isNotBlank() }.joinToString(" · ")
        }
}

/** 네이버 쇼핑 검색 한 건. */
data class NaverShopItem(
    val title: String,
    val mall: String,
    val price: Int,
    val link: String,
    val image: String,
    val brand: String
) {
    val subtitle: String
        get() = listOf(mall, NaverText.price(price)).filter { it.isNotBlank() }.joinToString(" · ")
}

/** 네이버 증권(주식·지수) 검색 한 건. */
data class NaverStockItem(
    val name: String,
    val code: String,
    val market: String,
    val category: String,
    val path: String
) {
    val subtitle: String
        get() = listOf(market, code).filter { it.isNotBlank() }.joinToString(" · ")

    /** 네이버 증권 앱·웹에서 열 주소. */
    val url: String
        get() = if (path.startsWith("http")) path else STOCK_HOST + path

    companion object {
        const val STOCK_HOST = "https://m.stock.naver.com"
    }
}

/**
 * 네이버 검색 API 묶음 (v1.2.0).
 *
 * - 지도(지역)·쇼핑: 네이버 오픈 API. 설정에 넣은 Client ID / Secret 을 헤더로 보냅니다.
 * - 증권: 오픈 API에 증권 검색이 없어, 네이버 증권(m.stock.naver.com) 검색창이 실제로 쓰는
 *   자동완성 JSON(`autocomplete.stock.naver.com/ac`)을 그대로 부릅니다. 이 주소는 키 없이 열립니다.
 *
 * 모두 `org.json` + `HttpJson` 만 쓰고, 실패는 예외로 던져 호출한 쪽이 안내 문구로 바꿉니다.
 */
object NaverApi {

    private const val LOCAL_URL = "https://openapi.naver.com/v1/search/local.json"
    private const val SHOP_URL = "https://openapi.naver.com/v1/search/shop.json"

    /** v1.2.0 확인 결과: 예전에 쓰던 ac.finance.naver.com 은 더 이상 이름이 풀리지 않아(없는 주소) 이 주소를 씁니다. */
    private const val STOCK_URL = "https://autocomplete.stock.naver.com/ac"

    /** 네이버 지도(지역) 검색. */
    fun searchLocal(
        query: String,
        clientId: String,
        clientSecret: String,
        display: Int = 5
    ): List<NaverMapItem> {
        val url = LOCAL_URL + "?query=" + encode(query) + "&display=" + display + "&start=1&sort=random"
        val json = HttpJson.getJson(url, credentials(clientId, clientSecret))
        val items = json.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<NaverMapItem>(items.length())
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            out.add(
                NaverMapItem(
                    title = NaverText.clean(item.optString("title")),
                    category = NaverText.clean(item.optString("category")),
                    address = NaverText.clean(item.optString("address")),
                    roadAddress = NaverText.clean(item.optString("roadAddress")),
                    telephone = NaverText.clean(item.optString("telephone")),
                    link = item.optString("link")
                )
            )
        }
        return out
    }

    /** 네이버 쇼핑 검색. */
    fun searchShop(
        query: String,
        clientId: String,
        clientSecret: String,
        display: Int = 5
    ): List<NaverShopItem> {
        val url = SHOP_URL + "?query=" + encode(query) + "&display=" + display + "&start=1&sort=sim"
        val json = HttpJson.getJson(url, credentials(clientId, clientSecret))
        val items = json.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<NaverShopItem>(items.length())
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            out.add(
                NaverShopItem(
                    title = NaverText.clean(item.optString("title")),
                    mall = NaverText.clean(item.optString("mallName")),
                    price = item.optString("lprice").toIntOrNull() ?: 0,
                    link = item.optString("link"),
                    image = item.optString("image"),
                    brand = NaverText.clean(item.optString("brand"))
                )
            )
        }
        return out
    }

    /**
     * 네이버 증권 검색. 주식·지수·ETF 이름을 받아 코드와 종목 주소를 돌려줍니다.
     * 키가 필요 없는 공개 자동완성 API 라 설정의 Client ID 없이도 동작합니다.
     */
    fun searchStock(query: String, display: Int = 5): List<NaverStockItem> {
        val url = STOCK_URL + "?q=" + encode(query) + "&target=stock,index&except="
        val json = HttpJson.getJson(url, mapOf("Referer" to "https://m.stock.naver.com/"))
        val items = json.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<NaverStockItem>(items.length())
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val name = NaverText.clean(item.optString("name"))
            val path = item.optString("url")
            if (name.isBlank() || path.isBlank()) continue
            out.add(
                NaverStockItem(
                    name = name,
                    code = item.optString("code"),
                    market = NaverText.clean(item.optString("typeName")),
                    category = item.optString("category"),
                    path = path
                )
            )
            if (out.size >= display) break
        }
        return out
    }

    private fun credentials(clientId: String, clientSecret: String): Map<String, String> = mapOf(
        "X-Naver-Client-Id" to clientId.trim(),
        "X-Naver-Client-Secret" to clientSecret.trim()
    )

    private fun encode(value: String): String = URLEncoder.encode(value.trim(), "UTF-8")

    /** 테스트·안내용: 응답에서 오류 코드(024 = 인증 실패)를 꺼냅니다. */
    fun errorCodeOf(json: JSONObject): String = json.optString("errorCode")
}

/** 네이버 응답 문자열 다듬기. 검색어가 `<b>` 로 감싸져 오는 것을 그대로 보여 주지 않습니다. */
object NaverText {

    /** `<b>삼성</b>전자` → `삼성전자`, `&amp;` 같은 엔티티도 풀어 줍니다. */
    fun clean(raw: String): String {
        if (raw.isEmpty()) return ""
        var text = raw.replace(Regex("<[^>]*>"), "")
        text = text.replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
        return text.trim()
    }

    /** 1234000 → `1,234,000원`. 0 이면 빈 문자열. */
    fun price(value: Int): String {
        if (value <= 0) return ""
        val digits = value.toString()
        val out = StringBuilder(digits.length + digits.length / 3)
        for ((index, ch) in digits.withIndex()) {
            if (index > 0 && (digits.length - index) % 3 == 0) out.append(',')
            out.append(ch)
        }
        return out.toString() + "원"
    }

    /** 401/403 처럼 인증에서 막혔는지. 설정 안내에 씁니다. */
    fun isAuthError(message: String): Boolean =
        message.contains("HTTP 401") || message.contains("HTTP 403")
}
