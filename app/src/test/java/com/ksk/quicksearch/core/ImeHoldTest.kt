package com.ksk.quicksearch.core

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * v1.2.17: 아이콘 줄을 키보드와 무관하게 고정하면서, 키보드가 실제로 **더 올라온 높이**를 구하는 계산만
 * 확인합니다(검색창을 키보드 바로 위에 붙이는 데 씁니다).
 *
 * v1.2.11~v1.2.16에 있던 "키보드 높이를 기억해 아이콘 줄을 붙잡아 두는" 계산([ImeHold.holdPadPx] 등)은
 * v1.2.17에서 모두 없어졌습니다(아이콘 줄은 [RailAnchor] 의 절대 좌표에 그립니다).
 */
class ImeHoldTest {

    @Test
    fun `시스템 바 위로 더 올라온 키보드 높이만 센다`() {
        assertEquals(900, ImeHold.extraImePx(imeBottomPx = 1050, systemBarsBottomPx = 150))
        assertEquals(
            "키보드가 없으면 0 입니다",
            0,
            ImeHold.extraImePx(imeBottomPx = 150, systemBarsBottomPx = 150)
        )
        assertEquals(
            "내비게이션 바보다 낮아도 음수가 되지 않습니다",
            0,
            ImeHold.extraImePx(imeBottomPx = 100, systemBarsBottomPx = 150)
        )
    }
}
