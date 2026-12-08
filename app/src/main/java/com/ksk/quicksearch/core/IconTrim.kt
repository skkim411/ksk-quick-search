package com.ksk.quicksearch.core

/**
 * v1.2.12: 레일 버튼에 쓰는 **앱 아이콘에서 군더더기 배경을 걷어내는** 계산.
 *
 * 성국님 지시(2026-12-08):
 *  "올인원에 크롬, 유튜브, 네이버맵, 정부 문양 아이콘을 보면 원형이고 기존에 이미지들이 있어서
 *   크기를 조금 크게하면 원형은 아이콘 크기에 맞게 늘리면 되고 원형이 아닌것은 비율을 아이콘안에
 *   최대 크기로 늘렸을때 모양이 망가지지 않을 만큼 늘리고 배경색을 없애면 될 것 같아"
 *
 * 폰에서 `PackageManager.getApplicationIcon` 으로 읽은 아이콘은 대부분 **AdaptiveIcon** 이라
 * 바깥에 흰색·회색 여백(배경 레이어)이 넓게 깔려 있습니다. 그래서 36dp 버튼에 그대로 넣으면
 * 가운데 심볼만 조그맣게 보입니다. 이 계산은
 *
 *  1. 아이콘 **가장자리에서 이어지는 한 가지 배경색**(모서리 색)을 찾아 투명하게 지우고,
 *  2. 남은 그림(심볼)의 **경계 상자**를 구해,
 *  3. 그 상자만 잘라 쓰면 버튼 안에서 심볼이 **최대 크기**가 되게 합니다.
 *
 * 배경색 지우기는 **가장자리에서 이어진 영역만** 지웁니다(안쪽 흰색 — 예: 유튜브 재생 삼각형,
 * 크롬 가운데 원 — 은 그대로 남습니다). 그래서 모양이 망가지지 않습니다.
 *
 * 안드로이드 API를 쓰지 않는 순수 계산이라 JVM 단위 테스트로 픽셀 단위까지 확인합니다.
 */
object IconTrim {

    /** 그림의 경계 상자(오른쪽·아래는 **포함하지 않는** 끝 좌표). */
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
        val isEmpty: Boolean get() = width <= 0 || height <= 0
    }

    /**
     * @param pixels 배경을 지운 픽셀(ARGB). 배경으로 판정된 곳은 알파 0 입니다.
     * @param width·height 원본 크기
     * @param content 남은 그림의 경계 상자. 그림이 하나도 없으면 원본 전체입니다.
     * @param backgroundRemoved 가장자리 배경을 실제로 지웠는가
     * @param cropped 경계 상자가 원본보다 작은가(잘라 쓸 수 있는가)
     */
    data class Result(
        val pixels: IntArray,
        val width: Int,
        val height: Int,
        val content: Box,
        val backgroundRemoved: Boolean,
        val cropped: Boolean
    )

    /** 투명으로 볼 알파 값(0~255). 이보다 흐리면 이미 빈 곳입니다. */
    const val ALPHA_EMPTY = 8

    /**
     * 배경으로 보고 지워도 되는 **무채색**(흰색·회색·검정)의 허용 폭.
     *
     * v1.2.12: 브랜드 색이 아이콘 자체인 경우(네이버지도 초록 #03C75A 같은)에는 가장자리가
     * 그 색으로 꽉 차 있습니다. 이런 색을 지우면 아이콘이 통째로 사라지거나(흰 심볼만 남거나)
     * 브랜드가 사라지므로, **무채색 여백(AdaptiveIcon 의 흰·회색 배경 패딩)만** 지웁니다.
     */
    const val NEUTRAL_SPREAD = 26

    /**
     * 모서리에서 이어진 배경 한 가지 색을 지우고 남은 그림의 경계 상자를 돌려줍니다.
     *
     * @param tolerance 같은 배경색으로 볼 채널 차이(0~255). 아이콘 가장자리의 미세한 그라데이션·
     *   안티에일리어싱을 함께 지우려면 16~32 사이가 알맞습니다.
     */
    fun trim(pixels: IntArray, width: Int, height: Int, tolerance: Int = 24): Result {
        if (width <= 0 || height <= 0 || pixels.size < width * height) {
            return Result(pixels, width, height, Box(0, 0, width, height), false, false)
        }

        val background = cornerBackground(pixels, width, height)
        val cleared = pixels.copyOf()
        val removed = if (background == null) 0 else floodFromEdges(cleared, width, height, background, tolerance)
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if (alpha(cleared[row + x]) <= ALPHA_EMPTY) continue
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }

        // 그림이 하나도 안 남았으면(전부 배경) 원본을 그대로 씁니다 — 빈 버튼을 만들지 않습니다.
        if (right < 0) {
            return Result(pixels, width, height, Box(0, 0, width, height), false, false)
        }

        val box = Box(left, top, right + 1, bottom + 1)
        return Result(
            pixels = cleared,
            width = width,
            height = height,
            content = box,
            backgroundRemoved = removed > 0,
            cropped = box.width < width || box.height < height
        )
    }

    /**
     * 네 모서리에서 가장 많이 겹치는 색. 네 모서리가 모두 투명하면 null(=지울 배경 없음).
     *
     * 모서리 색을 쓰는 이유: AdaptiveIcon 은 배경 레이어가 모서리까지 꽉 차 있고, 심볼은 가운데에
     * 있어 모서리가 곧 배경색입니다.
     */
    private fun cornerBackground(pixels: IntArray, width: Int, height: Int): Int? {
        val corners = intArrayOf(
            pixels[0],
            pixels[width - 1],
            pixels[(height - 1) * width],
            pixels[height * width - 1]
        )
        if (corners.all { alpha(it) <= ALPHA_EMPTY }) return null
        var best = corners[0]
        var bestCount = 0
        for (candidate in corners) {
            if (alpha(candidate) <= ALPHA_EMPTY) continue
            val count = corners.count { similar(it, candidate, 24) }
            if (count > bestCount) {
                bestCount = count
                best = candidate
            }
        }
        // 무채색 여백만 지웁니다 — 브랜드 색이 아이콘 자체이면 건드리지 않습니다.
        return if (isNeutral(best)) best else null
    }

    /** 흰색·회색·검정처럼 색기가 없는 배경인가. */
    private fun isNeutral(color: Int): Boolean {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        val spread = maxOf(r, g, b) - minOf(r, g, b)
        return spread <= NEUTRAL_SPREAD
    }

    /**
     * 가장자리에서 시작해 [background] 와 같은 색으로 이어진 곳을 알파 0 으로 지웁니다.
     * 안쪽 흰색(심볼의 일부)은 가장자리와 이어져 있지 않으므로 남습니다.
     *
     * @return 지운 픽셀 수
     */
    private fun floodFromEdges(
        pixels: IntArray,
        width: Int,
        height: Int,
        background: Int,
        tolerance: Int
    ): Int {
        val queue = IntArray(width * height)
        var head = 0
        var tail = 0

        fun push(index: Int) {
            val pixel = pixels[index]
            if (alpha(pixel) <= ALPHA_EMPTY) return
            if (!similar(pixel, background, tolerance)) return
            pixels[index] = 0
            queue[tail++] = index
        }

        for (x in 0 until width) {
            push(x)
            push((height - 1) * width + x)
        }
        for (y in 0 until height) {
            push(y * width)
            push(y * width + width - 1)
        }

        while (head < tail) {
            val index = queue[head++]
            val x = index % width
            val y = index / width
            if (x > 0) push(index - 1)
            if (x < width - 1) push(index + 1)
            if (y > 0) push(index - width)
            if (y < height - 1) push(index + width)
        }
        return tail
    }

    private fun alpha(color: Int): Int = (color ushr 24) and 0xFF

    private fun similar(a: Int, b: Int, tolerance: Int): Boolean {
        if (alpha(a) <= ALPHA_EMPTY && alpha(b) <= ALPHA_EMPTY) return true
        if (alpha(a) != alpha(b)) return false
        val dr = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)
        val dg = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)
        val db = (a and 0xFF) - (b and 0xFF)
        return kotlin.math.abs(dr) <= tolerance &&
            kotlin.math.abs(dg) <= tolerance &&
            kotlin.math.abs(db) <= tolerance
    }
}
