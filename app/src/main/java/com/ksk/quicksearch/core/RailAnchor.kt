package com.ksk.quicksearch.core

/**
 * v1.2.17(성국님 확정안 — 상단 기준 절대 Y좌표 고정): 오른쪽 아이콘 줄의 세로 위치를
 * **화면 위에서 잰 절대 Y좌표**로 한 번 정해 두고, 그 뒤로는 키보드·검색창과 완전히 무관하게
 * 그 자리에 그립니다.
 *
 * v1.2.16까지는 줄을 검색창 바로 위(`BottomEnd`)에 붙여 두고, 키보드가 오르는 동안
 * 기억한 키보드 높이만큼 아래를 미리 비워 최종 자리에 붙잡아 두는 방식([ImeHold])이었습니다.
 * 그래도 켤 때마다 키보드·검색창과 함께 움직이는 것이 눈에 띄었습니다.
 *
 * 성국님 지시: "앱 최초 실행 시 크롬 아이콘을 상단 기준으로 고정해서 열고 이 때 아이콘의 최하단 위치를
 * 검색창 바로 위로 확인하고 다음 열 때는 키보드와 검색창 위치와 상관없이 최초 확인된 위치에 고정해서
 * 아이콘이 열리게 하는 것은 어때?"
 *
 * 그래서 v1.2.17은 이렇게 동작합니다.
 *  1. 처음 한 번은 아이콘 줄을 **화면 맨 위([TOP_PAD_DP])** 에 그립니다(그 실행 중에는 움직이지 않음).
 *  2. 키보드가 다 올라와 검색창 위 공간이 잡히면, 그때 잰 값으로 줄의 위쪽 좌표를 계산해
 *     [Prefs.saveRailAnchor] 로 저장만 합니다. **이번 화면은 그 자리에서 움직이지 않습니다.**
 *  3. 다음부터는 앱을 열자마자(첫 프레임부터) 저장한 좌표에 그대로 그립니다.
 *     키보드가 오르든 내리든, 백그라운드에서 돌아오든 Y좌표와 크기가 1px도 변하지 않습니다.
 *
 * 저장 값은 버튼 구성이 바뀌면 쓸 수 없으므로, [key] 로 "버튼 수 · 빈 공간 수 · 화면 높이"를 함께
 * 남겨 두고 다르면 다시 잽니다.
 *
 * 안드로이드 API를 쓰지 않는 순수 계산이라 `testDebugUnitTest` 에서 그대로 확인합니다.
 */
object RailAnchor {

    /** 고정 자리로 삼을 수 있는 가장 위 좌표(dp). 화면 맨 위에서 이만큼 띄웁니다. */
    const val TOP_PAD_DP = 8

    /** 아이콘 줄 아래와 검색창 사이에 두는 여백(dp). */
    const val BOTTOM_PAD_DP = 8

    /**
     * 저장한 값을 지금 화면에 그대로 써도 되는지 가르는 키.
     * 버튼 수나 빈 공간 수(구성)가 바뀌거나 화면 높이(회전·분할 화면)가 바뀌면 다시 재야 합니다.
     */
    fun key(count: Int, spacerCount: Int, screenHeightDp: Int): String =
        "$count/$spacerCount/$screenHeightDp"

    /**
     * 키보드가 열린 상태에서 잰 값으로 정하는 **아이콘 줄의 위쪽 좌표**(px).
     *
     * 아이콘 줄의 **최하단**이 검색창 바로 위([bottomPadPx] 만큼 띄운 자리)에 오도록 위쪽 좌표를
     * 거꾸로 계산합니다. 화면이 아주 낮아 계산값이 화면 밖으로 나가면 [minTopPx] 에서 멈춥니다.
     *
     * @param boxHeightPx 키보드가 열린 상태의 "검색창 위 공간" 높이(px)
     * @param railHeightPx 그때 실제로 그려진 아이콘 줄 높이(px)
     * @param bottomPadPx  줄 아래에 둘 여백(px)
     * @param minTopPx     허용하는 가장 위 좌표(px)
     */
    fun targetTopPx(
        boxHeightPx: Int,
        railHeightPx: Int,
        bottomPadPx: Int,
        minTopPx: Int
    ): Int = (boxHeightPx - bottomPadPx - railHeightPx).coerceAtLeast(minTopPx)
}
