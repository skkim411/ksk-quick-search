package com.ksk.quicksearch.core

/**
 * v1.2.2: 검색창 위 오른쪽에 세로로 쌓이는 원형 라인 버튼들의 **구성 규칙**.
 *
 * 화면(SearchScreen)은 이 규칙만 보고 무엇을 몇 개 그릴지 정합니다.
 * 안드로이드 API를 쓰지 않으므로 `testDebugUnitTest`에서 그대로 검증합니다.
 *
 *  - 켜 둔 버튼은 [ALL] 순서대로 위에서 아래로 쌓입니다(구글 → 지도 → 증권 → 쇼핑 → …).
 *  - 4개 이하면 전부 보이고, 5개 이상이면 접힌 상태에서 위 4개만 보이며 그 아래에 `···` 버튼이 붙습니다.
 *  - `···`를 누르면 [expanded]가 켜져 나머지가 펼쳐지고, 다시 누르면 접힙니다.
 *
 * 새 외부 검색 버튼을 붙일 때는 [ALL]에 id를 하나 더 넣고, 화면 쪽 `searchButtonSpec`에
 * 아이콘·색만 적으면 이 확장 규칙에 그대로 얹힙니다. (켜고 끄는 토글은 Prefs에 키를 하나 더 둡니다.)
 */
object SearchButtons {

    const val GOOGLE = "google"
    const val MAP = "map"
    const val STOCK = "stock"
    const val SHOP = "shop"

    /** 버튼이 놓이는 순서(위 → 아래). 추가 버튼은 여기 뒤에 붙입니다. */
    val ALL: List<String> = listOf(GOOGLE, MAP, STOCK, SHOP)

    /** 접힌 상태에서 보이는 버튼 수. 이보다 많으면 `···` 버튼이 생깁니다. */
    const val COLLAPSED_VISIBLE = 4

    /** 설정에서 켜 둔 버튼 id를 [ALL] 순서대로 돌려줍니다. */
    fun active(google: Boolean, map: Boolean, stock: Boolean, shop: Boolean): List<String> {
        val enabled = mapOf(
            GOOGLE to google,
            MAP to map,
            STOCK to stock,
            SHOP to shop
        )
        return ALL.filter { enabled[it] == true }
    }

    /** `···` 버튼이 필요한가(= 활성 버튼이 5개 이상인가). */
    fun showsMore(total: Int): Boolean = total > COLLAPSED_VISIBLE

    /** 지금 보여 줄 버튼 수. 4개 이하이거나 펼친 상태면 전부입니다. */
    fun visibleCount(total: Int, expanded: Boolean): Int {
        val count = total.coerceAtLeast(0)
        if (!showsMore(count)) return count
        return if (expanded) count else COLLAPSED_VISIBLE
    }

    /** `···` 뒤에 숨어 있는 버튼 수(접힌 상태에서만 0보다 큽니다). */
    fun hiddenCount(total: Int, expanded: Boolean): Int =
        total.coerceAtLeast(0) - visibleCount(total, expanded)
}
