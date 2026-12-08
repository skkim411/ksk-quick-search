package com.ksk.quicksearch.core

import kotlin.math.abs

/**
 * v1.2.11: 켤 때 **키보드가 올라오는 동안 아이콘 줄이 맨 아래에서 검색창 위까지 밀려 올라오며
 * 잔상처럼 깜빡이던 것**을 없애는 계산.
 *
 * v1.2.10까지 검색 화면은 `WindowInsets.ime` 만큼 위아래가 줄어드는 상자 안에 아이콘 줄을
 * `BottomEnd` 로 붙여 두었습니다. 그래서 앱을 켜면 첫 프레임에는 아이콘 줄이 화면 맨 아래에 있다가,
 * 키보드가 올라오는 매 프레임마다 검색창 위로 조금씩 밀려 올라갔습니다(잔상처럼 깜빡임).
 *
 * v1.2.11은 마지막으로 확인한 키보드 높이를 기억해 두었다가([Prefs.imeBottomPx]), 키보드가 다 올라오기
 * 전까지는 그 높이만큼 화면 아래를 **미리 비워** 아이콘 줄을 최종 자리에 그대로 둡니다.
 *
 *  - 고정 높이 = `max(지금 키보드 높이, 기억한 키보드 높이)`  → [fixedExtraPx]
 *  - 비워 둘 여백 = 고정 높이 − 지금 키보드 높이        → [holdPadPx]
 *
 * 키보드가 올라오는 동안 `지금 높이` 가 커지는 만큼 `비워 둘 여백` 이 줄어들어 둘의 합이 일정하고,
 * 결과 목록·아이콘 줄이 쓰는 상자의 높이도 일정합니다. 그래서 아이콘 줄의 Y 좌표와
 * [RailFit] 이 계산하는 버튼 크기·간격이 **1px도 바뀌지 않습니다**.
 *
 * 안드로이드 API를 쓰지 않는 순수 계산이라 `testDebugUnitTest` 에서 그대로 확인합니다.
 */
object ImeHold {

    /** 아직 키보드 높이를 모를 때의 값(px). 이때는 비워 둘 여백 없이 예전처럼 그립니다. */
    const val UNKNOWN_PX = 0

    /**
     * 시스템 바(내비게이션 바) 위로 **더 올라온** 순수 키보드 높이(px).
     *
     * `WindowInsets.ime` 의 아래값에는 내비게이션 바 높이가 함께 들어 있어, 시스템 바 아래값을 빼야
     * 키보드가 실제로 더 차지한 높이가 됩니다(키보드가 없으면 0).
     */
    fun extraImePx(imeBottomPx: Int, systemBarsBottomPx: Int): Int =
        (imeBottomPx - systemBarsBottomPx).coerceAtLeast(0)

    /**
     * 아이콘 줄이 붙는 **아래 기준 높이**(px).
     * 아직 키보드가 다 올라오지 않았으면([reachedTarget] = false) 지금 높이와 기억한 높이 중 큰 값,
     * 다 올라온 뒤에는 지금 높이를 그대로 따릅니다(키보드를 내리면 함께 내려옴).
     */
    fun fixedExtraPx(currentExtraImePx: Int, cachedExtraImePx: Int, reachedTarget: Boolean): Int =
        if (reachedTarget) {
            currentExtraImePx.coerceAtLeast(0)
        } else {
            maxOf(currentExtraImePx, cachedExtraImePx).coerceAtLeast(0)
        }

    /**
     * 아이콘 줄을 최종 자리에 두기 위해 화면 아래에 **더 비워 둘 여백**(px) = 고정 높이 − 지금 높이.
     * 키보드가 다 올라오면 0이 됩니다.
     */
    fun holdPadPx(currentExtraImePx: Int, cachedExtraImePx: Int, reachedTarget: Boolean): Int =
        (fixedExtraPx(currentExtraImePx, cachedExtraImePx, reachedTarget) - currentExtraImePx)
            .coerceAtLeast(0)

    /** 기억해 둔 높이와 실제 높이가 달라 새로 저장할 만한가. 1px 흔들림은 버립니다. */
    fun shouldRemember(currentExtraImePx: Int, cachedExtraImePx: Int): Boolean =
        currentExtraImePx > 0 && abs(currentExtraImePx - cachedExtraImePx) > 1
}
