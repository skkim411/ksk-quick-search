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
 *  1. 아이콘 **가장자리에서 이어지는 한 가지 배경색**(모서리 색, 또는 마스크 안쪽 테두리 색)을 찾아 투명하게 지우고,
 *  2. 남은 그림(심볼)의 **경계 상자**를 구해,
 *  3. 그 상자만 잘라 쓰면 버튼 안에서 심볼이 **최대 크기**가 되게 합니다.
 *
 * 배경색 지우기는 **가장자리에서 이어진 영역만** 지웁니다(안쪽 흰색 — 예: 유튜브 재생 삼각형,
 * 크롬 가운데 원 — 은 그대로 남습니다). 그래서 모양이 망가지지 않습니다.
 *
 * v1.2.13 (실기기 버그): 삼성 One UI 처럼 `getApplicationIcon` 이 **스쿼클(둥근 사각형) 마스크가
 * 씌워진** 아이콘을 돌려주는 기기에서는 네 모서리가 **항상 투명**합니다. 그래서 모서리 색으로는
 * 배경을 못 찾아(v1.2.12 는 여기서 포기) 크롬·유튜브·네이버맵이 하나도 커지지 않았습니다.
 * 이제는 모서리가 투명해도 **마스크 테두리 바로 안쪽의 첫 불투명 픽셀 색**을 보고, 그 색이
 * 무채색이면 **바깥 투명 영역과 이어진 무채색 배경 판만** flood-fill 로 지웁니다.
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
     * 마스크(스쿼클·원형) 안의 배경 판을 지울 때, 배경 판이 아이콘을 **거의 다 덮고 있어야**
     * 한다는 기준. 배경 판은 마스크를 꽉 채우지만, 투명 바탕 위에 그려진 낱개 심볼(검정 테두리
     * 그림 등)은 그렇지 않습니다. 이 조건으로 "심볼을 배경으로 잘못 보고 지우는 일"을 막습니다.
     */
    const val PLATE_COVERAGE = 0.85f

    /**
     * 모서리에서 이어진 배경 한 가지 색을 지우고 남은 그림의 경계 상자를 돌려줍니다.
     *
     * 네 모서리가 모두 투명하면(스쿼클·원형 마스크) 마스크 테두리 안쪽 색을 대신 봅니다.
     *
     * @param tolerance 같은 배경색으로 볼 채널 차이(0~255). 아이콘 가장자리의 미세한 그라데이션·
     *   안티에일리어싱을 함께 지우려면 16~32 사이가 알맞습니다.
     */
    fun trim(pixels: IntArray, width: Int, height: Int, tolerance: Int = 24): Result {
        if (width <= 0 || height <= 0 || pixels.size < width * height) {
            return Result(pixels, width, height, Box(0, 0, width, height), false, false)
        }

        val corners = intArrayOf(
            pixels[0],
            pixels[width - 1],
            pixels[(height - 1) * width],
            pixels[height * width - 1]
        )
        val opaqueCorners = corners.filter { alpha(it) > ALPHA_EMPTY }
        val cleared = pixels.copyOf()
        val removed = if (opaqueCorners.isNotEmpty()) {
            val background = dominantColor(opaqueCorners)
            // 무채색 여백만 지웁니다 — 브랜드 색이 아이콘 자체이면 건드리지 않습니다.
            if (background != null && isNeutral(background)) {
                floodFromEdges(cleared, width, height, background, tolerance)
            } else {
                0
            }
        } else {
            // v1.2.13: 네 모서리가 투명한 마스크 아이콘 — 안쪽 배경 판을 봅니다.
            clearMaskPlate(cleared, width, height, tolerance)
        }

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
     * v1.2.13: 네 모서리가 투명한 아이콘(스쿼클·원형 마스크) 안의 **무채색 배경 판**을 지웁니다.
     *
     *  - 마스크 테두리 바로 안쪽의 첫 불투명 픽셀들(스쿼클 테두리) 색을 모아 대표 색을 구하고,
     *  - 그 색이 무채색(흰색·회색·검정)이고 배경 판이 아이콘을 거의 다 덮고 있으면,
     *  - **바깥 투명 영역과 이어진** 무채색만 flood-fill 로 지웁니다.
     *
     * 그래서 유튜브 재생 삼각형·크롬 가운데 흰 원처럼 **색깔 심볼 안쪽에 갇힌 흰색**은 지워지지
     * 않습니다(바깥 투명 영역과 이어져 있지 않으므로).
     *
     * @return 지운 픽셀 수
     */
    private fun clearMaskPlate(pixels: IntArray, width: Int, height: Int, tolerance: Int): Int {
        if (!plateCoversImage(pixels, width, height)) return 0
        val plate = maskBorderColor(pixels, width, height) ?: return 0
        if (!isNeutral(plate)) return 0
        // 배경 판의 안티에일리어싱(테두리 반투명)까지 한 번에 지우도록 조금 넉넉하게 봅니다.
        return floodNeutralFromOutside(pixels, width, height, plate, maxOf(tolerance, PLATE_TOLERANCE))
    }

    /** 마스크 테두리 색과 안쪽 배경 판 색을 같은 배경으로 묶는 채널 오차. */
    private const val PLATE_TOLERANCE = 48

    /** 불투명 픽셀의 경계 상자가 그림 전체를 [PLATE_COVERAGE] 이상 덮는가. */
    private fun plateCoversImage(pixels: IntArray, width: Int, height: Int): Boolean {
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if (alpha(pixels[row + x]) <= ALPHA_EMPTY) continue
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        if (right < 0) return false
        return right - left + 1 >= width * PLATE_COVERAGE &&
            bottom - top + 1 >= height * PLATE_COVERAGE
    }

    /**
     * 스쿼클·원형 마스크 테두리 **바로 안쪽의 첫 불투명 픽셀들** 색 중 가장 많은 색.
     *
     * 마스크 아이콘은 네 모서리가 투명하므로 모서리 색을 쓸 수 없습니다. 대신 투명 픽셀과
     * 맞닿은(또는 그림 바깥 테두리에 있는) 첫 불투명 픽셀이 곧 배경 판의 색입니다.
     *
     * 배경 판이라고 부를 만한 비중(절반 이상)일 때만 그 색을 돌려줍니다 — 브랜드 색이 마스크
     * 끝까지 찬 아이콘이면 여기서 null 이 되어 아무것도 지우지 않습니다.
     */
    private fun maskBorderColor(pixels: IntArray, width: Int, height: Int): Int? {
        val samples = ArrayList<Int>(width * 2 + height * 2)
        val solid = ArrayList<Int>(samples.size)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val pixel = pixels[row + x]
                if (alpha(pixel) <= ALPHA_EMPTY) continue
                val touchesEmpty = x == 0 || y == 0 || x == width - 1 || y == height - 1 ||
                    alpha(pixels[row + x - 1]) <= ALPHA_EMPTY ||
                    alpha(pixels[row + x + 1]) <= ALPHA_EMPTY ||
                    alpha(pixels[row + x - width]) <= ALPHA_EMPTY ||
                    alpha(pixels[row + x + width]) <= ALPHA_EMPTY
                if (!touchesEmpty) continue
                samples.add(pixel)
                // 테두리 안쪽의 **불투명한** 픽셀이 배경 판의 진짜 색입니다(가장자리 반투명 혼합색이 아니라).
                if (alpha(pixel) >= 200) solid.add(pixel)
            }
        }
        val usable = if (solid.isNotEmpty()) solid else samples
        if (usable.isEmpty()) return null
        val dominant = dominantColor(usable) ?: return null
        val votes = usable.count { similar(it, dominant, 24) }
        return if (votes * 2 >= usable.size) dominant else null
    }

    /**
     * 가장자리(그림 테두리)에서 시작해 **아직 투명한 곳을 지나가며**, [plate] 와 같은 무채색으로
     * 이어진 곳을 알파 0 으로 지웁니다.
     *
     * 투명 영역을 지나갈 수 있어야 스쿼클 모서리 바깥 → 안쪽 흰 배경 판으로 이어집니다.
     * 색깔 심볼 안쪽에 갇힌 흰색은 바깥 투명 영역과 이어져 있지 않으므로 남습니다.
     *
     * @return 지운 픽셀 수
     */
    private fun floodNeutralFromOutside(
        pixels: IntArray,
        width: Int,
        height: Int,
        plate: Int,
        tolerance: Int
    ): Int {
        val queue = IntArray(width * height)
        val seen = BooleanArray(width * height)
        var head = 0
        var tail = 0
        var removed = 0

        fun push(index: Int) {
            if (seen[index]) return
            val pixel = pixels[index]
            val empty = alpha(pixel) <= ALPHA_EMPTY
            if (!empty && !(isNeutral(pixel) && similarColor(pixel, plate, tolerance))) return
            seen[index] = true
            if (!empty) {
                pixels[index] = 0
                removed++
            }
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
        return removed
    }

    /** [colors] 중 가장 많이 겹치는 색(채널 오차 24). */
    private fun dominantColor(colors: List<Int>): Int? {
        if (colors.isEmpty()) return null
        var best: Int? = null
        var bestCount = 0
        for (candidate in colors) {
            if (alpha(candidate) <= ALPHA_EMPTY) continue
            val count = colors.count { similar(it, candidate, 24) }
            if (count > bestCount) {
                bestCount = count
                best = candidate
            }
        }
        return best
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

    /** 색만 비교합니다(알파 무시) — 마스크 테두리의 반투명 안티에일리어싱까지 배경으로 보기 위해. */
    private fun similarColor(a: Int, b: Int, tolerance: Int): Boolean {
        val dr = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)
        val dg = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)
        val db = (a and 0xFF) - (b and 0xFF)
        return kotlin.math.abs(dr) <= tolerance &&
            kotlin.math.abs(dg) <= tolerance &&
            kotlin.math.abs(db) <= tolerance
    }

    private fun similar(a: Int, b: Int, tolerance: Int): Boolean {
        if (alpha(a) <= ALPHA_EMPTY && alpha(b) <= ALPHA_EMPTY) return true
        if (alpha(a) != alpha(b)) return false
        return similarColor(a, b, tolerance)
    }
}
