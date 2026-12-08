package com.ksk.quicksearch.core

/**
 * v1.2.11~v1.2.16에 쓰던 "키보드 높이를 기억해 아이콘 줄을 붙잡아 두는" 계산.
 *
 * v1.2.17(성국님 확정안 — 상단 기준 절대 Y좌표 고정)부터는 아이콘 줄이 키보드와 완전히 무관하게
 * [RailAnchor] 에 저장한 절대 좌표에 그려지므로, 붙잡아 두는 계산([fixedExtraPx] · [holdPadPx] ·
 * [isReachedTarget] · [shouldRemember])은 모두 없앴습니다. 여기에는 **키보드가 실제로 더 올라온 높이**를
 * 구하는 [extraImePx] 만 남아 있습니다(검색창을 키보드 바로 위에 붙이는 데 씁니다).
 *
 * 안드로이드 API를 쓰지 않는 순수 계산이라 `testDebugUnitTest` 에서 그대로 확인합니다.
 */
object ImeHold {

    /**
     * 시스템 바(내비게이션 바) 위로 **더 올라온** 순수 키보드 높이(px).
     *
     * `WindowInsets.ime` 의 아래값에는 내비게이션 바 높이가 함께 들어 있어, 시스템 바 아래값을 빼야
     * 키보드가 실제로 더 차지한 높이가 됩니다(키보드가 없으면 0).
     */
    fun extraImePx(imeBottomPx: Int, systemBarsBottomPx: Int): Int =
        (imeBottomPx - systemBarsBottomPx).coerceAtLeast(0)
}
