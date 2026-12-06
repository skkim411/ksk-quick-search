package com.ksk.quicksearch.core

import kotlin.math.ceil

/**
 * v1.2.8: 검색창 위 오른쪽 **세로 아이콘 줄**의 크기 계산.
 *
 * v1.2.7까지는 버튼 지름 34dp · 간격 6dp 로 고정하고, 10개를 넘으면 `···` 로 접었습니다.
 * v1.2.8부터는 `···` 를 없애고 **켜 둔 버튼(빈 공간 포함)을 항상 전부** 그립니다.
 * 대신 실제로 쓸 수 있는 세로 높이([fit] 의 maxHeightDp)를 재서, 다 들어가면
 * 최대 36dp · 간격 7dp 를 그대로 쓰고, 넘치면 **버튼·간격·안쪽 아이콘·글자를 같은 비율로 줄여**
 * N개가 모두 화면 안에 들어오게 합니다.
 *
 *  - 버튼 하나의 높이 = [Fit.buttonDp] × 1, 빈 공간 하나의 높이 = [Fit.spacerDp] (= buttonDp × [SPACER_RATIO])
 *  - 이웃한 칸 사이 간격 = [Fit.gapDp] = buttonDp × ([DEFAULT_GAP_DP] / [MAX_BUTTON_DP]) — 항상 7:36 비율 유지
 *  - 전체 높이 = buttonDp × (칸 높이 합) + gapDp × (칸 수 − 1) ≤ maxHeightDp
 *
 * 안드로이드 API를 쓰지 않는 순수 계산이라 `testDebugUnitTest` 에서 그대로 확인합니다.
 */
object RailFit {

    /** 버튼 지름의 최대값(dp). */
    const val MAX_BUTTON_DP = 36f

    /** 최대 크기일 때 이웃한 버튼 사이 간격(dp). */
    const val DEFAULT_GAP_DP = 7f

    /** 줄 오른쪽 여백(dp) — 화면 오른쪽 끝에서 이만큼 띄웁니다. */
    const val END_DP = 8f

    /** 결과 카드와 버튼 줄 사이에 두는 여유(dp). */
    const val CLEARANCE_DP = 10f

    /** 빈 공간 높이의 비율(예전 34dp 버튼에서 빈 공간 22dp 였던 비율). */
    const val SPACER_RATIO = 22f / 34f

    /** 최대 크기일 때 아이콘 지름 비율(예전 34dp 버튼 · 18dp 아이콘). */
    const val ICON_RATIO = 18f / 34f

    /** 최대 크기일 때 자음·글자 크기 비율(예전 34dp 버튼 · 13sp). */
    const val TEXT_RATIO = 13f / 34f

    /** 최대 크기일 때 원형 외곽선 굵기 비율(예전 34dp 버튼 · 1.5dp). */
    const val STROKE_RATIO = 1.5f / 34f

    /**
     * 한 화면에 들어가도록 계산한 버튼 줄의 치수.
     *
     * @param count 칸 수(버튼 + 빈 공간)
     * @param buttonDp 버튼 지름
     * @param gapDp 이웃한 칸 사이 간격
     * @param spacerDp 빈 공간 한 칸의 높이
     * @param weightSum 칸 높이 합(버튼 1.0 · 빈 공간 [SPACER_RATIO] 의 합)
     */
    data class Fit(
        val count: Int,
        val buttonDp: Float,
        val gapDp: Float,
        val spacerDp: Float,
        val weightSum: Float
    ) {
        /** 줄 전체가 차지하는 세로 높이(dp). 칸이 없으면 0. */
        val heightDp: Float
            get() = if (count <= 0) 0f else buttonDp * weightSum + gapDp * (count - 1)

        /** 버튼 안쪽 아이콘 지름(dp). */
        val iconDp: Float get() = buttonDp * ICON_RATIO

        /** 자음·글자 크기(dp — Compose 에서 sp 로 그대로 씁니다). */
        val textDp: Float get() = buttonDp * TEXT_RATIO

        /** 원형 외곽선 굵기(dp). 아주 작아져도 1dp 아래로는 내리지 않습니다. */
        val strokeDp: Float get() = (buttonDp * STROKE_RATIO).coerceAtLeast(1f)

        /** 결과 카드가 비워 둘 오른쪽 폭(dp) = 버튼 + 오른쪽 여백 + 여유. */
        val endInsetDp: Int get() = ceil(buttonDp + END_DP + CLEARANCE_DP).toInt()

        /** 결과 목록 아래에 비워 둘 높이(dp). */
        val bottomInsetDp: Int get() = ceil(heightDp).toInt()
    }

    /** 칸 [count]개 중 빈 공간이 [spacerCount]개일 때의 칸 높이 합. */
    fun weightSum(count: Int, spacerCount: Int = 0): Float {
        val n = count.coerceAtLeast(0)
        val spacers = spacerCount.coerceIn(0, n)
        return (n - spacers) * 1f + spacers * SPACER_RATIO
    }

    /**
     * [count]칸(빈 공간 [spacerCount]개 포함)을 높이 [maxHeightDp] 안에 모두 넣는 치수를 구합니다.
     *
     *  - `count × 36 + (count − 1) × 7 ≤ maxHeightDp` 이면 36dp · 7dp 를 그대로 씁니다.
     *  - 넘치면 위 높이 식을 buttonDp 에 대해 풀어, 간격·아이콘·글자까지 같은 비율로 줄입니다.
     *  - 높이를 잴 수 없거나(maxHeightDp ≤ 0) 칸이 없으면 최대값을 돌려줍니다.
     */
    fun fit(count: Int, maxHeightDp: Float, spacerCount: Int = 0): Fit {
        val n = count.coerceAtLeast(0)
        val weights = weightSum(n, spacerCount)
        if (n == 0) {
            return Fit(0, MAX_BUTTON_DP, DEFAULT_GAP_DP, MAX_BUTTON_DP * SPACER_RATIO, 0f)
        }
        val gapRatio = DEFAULT_GAP_DP / MAX_BUTTON_DP
        val needed = MAX_BUTTON_DP * weights + DEFAULT_GAP_DP * (n - 1)
        val buttonDp = when {
            maxHeightDp <= 0f -> MAX_BUTTON_DP
            needed <= maxHeightDp -> MAX_BUTTON_DP
            // buttonDp × (칸 높이 합) + buttonDp × gapRatio × (칸 수 − 1) = maxHeightDp
            else -> maxHeightDp / (weights + gapRatio * (n - 1))
        }
        val safe = buttonDp.coerceAtLeast(0f)
        return Fit(n, safe, safe * gapRatio, safe * SPACER_RATIO, weights)
    }
}
