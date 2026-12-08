package com.ksk.quicksearch.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.ksk.quicksearch.core.IconTrim
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * v1.2.10: 우측 세로 버튼 줄 아이콘을 **프로세스에 한 번만** 읽어 두는 기억 장치.
 *
 * 성국님 증상: "앱 실행시 초기화 되어서 그런지 켤 때 아이콘 잔상이 깜빡임".
 *
 * v1.2.9까지는 레일 버튼을 그릴 때마다 `PackageManager.getApplicationIcon` 을 **화면 그리는 중(메인 스레드)**
 * 에 그때그때 불렀습니다. 그래서
 *
 *  - 앱을 처음 켜면 버튼마다 아이콘을 새로 읽어, 읽는 동안 빈 자리(또는 글자 폴백)가 보였다가 아이콘으로 바뀌었고,
 *  - 화면이 다시 만들어지면(프로세스는 살아 있는데 액티비티만 재생성) **같은 아이콘을 또 읽어** 같은 깜빡임이 반복됐습니다.
 *
 * 이제는 읽은 아이콘과 "이 패키지에는 아이콘이 없다"는 사실까지 프로세스 수명 동안 기억합니다. 그래서
 *
 *  - 한 번 읽은 아이콘은 **첫 프레임부터** 바로 그립니다(재로딩 없음 → 깜빡임 없음).
 *  - 아직 읽지 않은 패키지는 [RailIconState.pending] = true 로 알려, 화면이 글자·심볼 폴백을 잠깐 그렸다가
 *    아이콘으로 바뀌는 "잔상"을 그리지 않고 **빈 자리만** 두었다가 아이콘이 오면 그립니다.
 *  - 미설치 앱처럼 정말 아이콘이 없으면 [RailIconState.pending] = false 로 확정해, 기존 글자·심볼 폴백을 씁니다.
 *
 * 아이콘을 읽는 일은 반드시 백그라운드 스레드에서만 합니다([load] · [preload]).
 */
object AppIconStore {

    /** 아이콘 비트맵 한 변(px). 예전 `rememberAppIcon` 과 같은 크기로, 모양이 달라지지 않습니다. */
    const val ICON_PX = 144

    /** v1.2.13: AdaptiveIcon 배경 레이어의 대표 색을 볼 때 그리는 크기(px). */
    private const val LAYER_PROBE_PX = 48

    /** v1.2.13: 무채색(흰색·회색·검정) 판정 허용 폭 — [IconTrim] 과 같은 기준입니다. */
    private const val NEUTRAL_SPREAD = IconTrim.NEUTRAL_SPREAD

    /** v1.2.13: 이 알파보다 진한 픽셀이 하나라도 있어야 그린 것이 있다고 봅니다. */
    private const val ALPHA_SOLID = 8

    /** 패키지명 → 읽어 둔 아이콘. */
    private val icons = ConcurrentHashMap<String, ImageBitmap>()

    /** 아이콘을 읽었지만 없었던 패키지(미설치 등). 다시 읽지 않습니다. */
    private val missing = ConcurrentHashMap.newKeySet<String>()

    /** 캐시에 있는 아이콘. 없으면 null. */
    fun icon(packageName: String): ImageBitmap? {
        val key = key(packageName)
        return if (key.isEmpty()) null else icons[key]
    }

    /** 이 패키지의 아이콘을 이미 읽어 봤는가(있든 없든). */
    fun isKnown(packageName: String): Boolean {
        val key = key(packageName)
        if (key.isEmpty()) return true
        return icons.containsKey(key) || missing.contains(key)
    }

    /** 아이콘이 없다고 확정된 패키지인가. */
    fun isMissing(packageName: String): Boolean {
        val key = key(packageName)
        return key.isNotEmpty() && missing.contains(key)
    }

    /** [packages] 중 캐시에 이미 있는 첫 아이콘(앞에서부터). */
    fun firstIcon(packages: List<String>): ImageBitmap? {
        for (raw in packages) {
            val key = key(raw)
            if (key.isEmpty()) continue
            icons[key]?.let { return it }
        }
        return null
    }

    /** [packages] 중 아직 읽어 보지 않은 패키지가 있는가. */
    fun hasUnknown(packages: List<String>): Boolean =
        packages.any { val key = key(it); key.isNotEmpty() && !isKnown(key) }

    /**
     * 지금 그릴 수 있는 상태로 정리합니다. **패키지를 읽지 않으므로** 화면 그리는 중에 불러도 됩니다.
     *
     *  - 캐시에 아이콘이 있으면 → 그 아이콘(첫 프레임부터 바로 그림, pending=false)
     *  - 아직 읽지 않은 패키지가 있으면 → pending=true (호출한 쪽이 빈 자리만 그리고, 읽고 나서 다시 물어봅니다)
     *  - 전부 "아이콘 없음"으로 확정됐으면 → pending=false, 아이콘 null (글자·심볼 폴백)
     */
    fun resolve(packages: List<String>): RailIconState {
        val clean = packages.map { key(it) }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return RailIconState.NONE
        firstIcon(clean)?.let { return RailIconState(it, pending = false) }
        return RailIconState(bitmap = null, pending = clean.any { !isKnown(it) })
    }

    /** 읽은 아이콘을 기억합니다(테스트·미리 읽기용). */
    fun put(packageName: String, icon: ImageBitmap) {
        val key = key(packageName)
        if (key.isEmpty()) return
        missing.remove(key)
        icons[key] = icon
    }

    /** "이 패키지에는 아이콘이 없다"를 기억합니다. */
    fun putMissing(packageName: String) {
        val key = key(packageName)
        if (key.isEmpty()) return
        icons.remove(key)
        missing.add(key)
    }

    /**
     * 캐시에 없는 패키지의 아이콘을 **지금 읽어** 캐시에 넣고, [packages] 에서 처음 읽힌 아이콘을 돌려줍니다.
     * `PackageManager` 를 부르므로 **백그라운드 스레드에서만** 부르세요.
     */
    fun load(context: Context, packages: List<String>): ImageBitmap? {
        var found: ImageBitmap? = null
        for (raw in packages) {
            val key = key(raw)
            if (key.isEmpty()) continue
            val cached = icons[key]
            if (cached != null) {
                if (found == null) found = cached
                continue
            }
            if (missing.contains(key)) continue
            val icon = read(context, key)
            if (icon != null) {
                if (found == null) found = icon
            }
        }
        return found
    }

    /**
     * [packages] 의 아이콘을 **모두** 읽어 캐시에 넣어 둡니다(앱 시작 때 미리 읽기).
     * 이미 아는 패키지는 다시 읽지 않습니다. 백그라운드 스레드에서만 부르세요.
     */
    fun preload(context: Context, packages: List<String>) {
        for (raw in packages) {
            val key = key(raw)
            if (key.isEmpty() || isKnown(key)) continue
            read(context, key)
        }
    }

    /** 캐시를 비웁니다(테스트용). */
    fun clear() {
        icons.clear()
        missing.clear()
    }

    /** 이미 기억한 패키지 수(테스트·진단용). */
    fun knownCount(): Int = icons.size + missing.size

    /**
     * 패키지 하나의 아이콘을 읽어 캐시에 넣습니다. 읽지 못하면 "없음"으로 기억하고 null.
     *
     * 실행 중인 기기에서 설치·삭제로 결과가 달라질 수 있지만, 한 번 정한 값을 화면이 그려지는 동안
     * 흔들리지 않게 하는 편이 깜빡임을 없애는 데 중요하므로 프로세스가 끝날 때까지 그대로 둡니다.
     */
    private fun read(context: Context, packageName: String): ImageBitmap? {
        val icon = runCatching {
            prepare(context.packageManager.getApplicationIcon(packageName))
        }.getOrNull()
        if (icon != null) put(packageName, icon) else putMissing(packageName)
        return icon
    }

    /**
     * v1.2.12: 읽은 아이콘을 **버튼에 꼭 맞는 그림**으로 다듬습니다.
     *
     *  - 원본 비율을 지켜 [ICON_PX] 정사각형 가운데에 그립니다(늘려서 찌그러뜨리지 않음).
     *  - 가장자리에서 이어진 배경색(AdaptiveIcon 의 흰색·회색 여백)을 투명하게 지우고,
     *    남은 심볼의 경계 상자만 잘라 다시 정사각형 가운데에 채웁니다.
     *
     * 그래서 크롬처럼 **원형**인 심볼은 버튼 원을 가득 채우고, 유튜브·네이버지도처럼 **원형이 아닌**
     * 심볼은 흰 배경 없이 비율 그대로 버튼 안 최대 크기로 그려집니다(성국님 v1.2.12 지시).
     */
    fun prepare(drawable: Drawable): ImageBitmap {
        // v1.2.13: AdaptiveIcon 은 **전경(foreground) 레이어만** 따로 그리면 스쿼클 마스크·흰 배경 판 없이
        //  순수 심볼만 나옵니다. 배경 레이어가 무채색(흰색·회색·검정)일 때만 그렇게 하고, 브랜드 색
        //  배경(네이버지도 초록 등)이면 아이콘 자체이므로 기존처럼 전체를 그려 테두리만 정리합니다.
        if (drawable is AdaptiveIconDrawable) {
            prepareAdaptive(drawable)?.let { return it }
        }

        val canvasBitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: ICON_PX
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: ICON_PX
        val scale = min(ICON_PX.toFloat() / width, ICON_PX.toFloat() / height)
        val drawnWidth = max(1, (width * scale).toInt())
        val drawnHeight = max(1, (height * scale).toInt())
        val left = (ICON_PX - drawnWidth) / 2
        val top = (ICON_PX - drawnHeight) / 2
        drawable.setBounds(left, top, left + drawnWidth, top + drawnHeight)
        drawable.draw(canvas)
        return prepare(canvasBitmap)
    }

    /**
     * v1.2.13: AdaptiveIcon 전용 — 배경 레이어가 무채색이면 **전경 심볼만** 그려 최대 크기로 담습니다.
     *
     * 삼성 One UI 등 실제 기기에서는 `getApplicationIcon` 이 스쿼클 마스크가 씌워진 아이콘을 돌려주어
     * 네 모서리가 항상 투명합니다. 그래서 배경 판이 안쪽에 숨어 v1.2.12 의 모서리 검사로는 지울 수
     * 없었습니다(크롬·유튜브·네이버맵이 하나도 커지지 않음). 전경 레이어만 그리면 마스크도 흰 판도
     * 없이 심볼만 남아, 여백을 잘라 [ICON_PX] 를 가득 채웁니다.
     *
     * @return 전경 레이어를 그릴 수 없으면 null(호출한 쪽이 기존 방식으로 그립니다).
     */
    private fun prepareAdaptive(drawable: AdaptiveIconDrawable): ImageBitmap? {
        val background = drawable.background ?: return null
        val foreground = drawable.foreground ?: return null
        if (!isNeutralPlate(background)) return null
        return drawLayer(foreground)
    }

    /**
     * v1.2.13: 배경 레이어의 **대표 색(안쪽 픽셀)** 이 무채색인가.
     *
     * 흰색·회색·검정 판이면 군더더기 배경이므로 전경만 씁니다. 색이 있으면(브랜드 색) 아이콘
     * 자체일 수 있어 건드리지 않습니다. 사진·그라데이션 배경도 색이 있는 것으로 봅니다(90% 이상 무채색일 때만 참).
     */
    private fun isNeutralPlate(background: Drawable): Boolean {
        val size = LAYER_PROBE_PX
        val probe = runCatching {
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap)
                background.setBounds(0, 0, size, size)
                background.draw(canvas)
            }
        }.getOrNull() ?: return false
        val pixels = IntArray(size * size)
        probe.getPixels(pixels, 0, size, 0, 0, size, size)
        var opaque = 0
        var neutral = 0
        for (y in size / 5 until size * 4 / 5) {
            for (x in size / 5 until size * 4 / 5) {
                val pixel = pixels[y * size + x]
                val alpha = (pixel ushr 24) and 0xFF
                if (alpha <= 8) continue
                opaque++
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                if (maxOf(r, g, b) - minOf(r, g, b) <= NEUTRAL_SPREAD) neutral++
            }
        }
        return opaque > 0 && neutral * 10 >= opaque * 9
    }

    /**
     * v1.2.13: 레이어 하나만(전경 심볼) 그려 여백을 걷어내고 [ICON_PX] 최대 크기로 담습니다.
     *
     * @return 그린 것이 없으면 null(빈 아이콘을 만들지 않습니다).
     */
    private fun drawLayer(layer: Drawable): ImageBitmap? {
        val size = ICON_PX * 2
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val width = layer.intrinsicWidth.takeIf { it > 0 } ?: size
        val height = layer.intrinsicHeight.takeIf { it > 0 } ?: size
        val scale = min(size.toFloat() / width, size.toFloat() / height)
        val drawnWidth = max(1, (width * scale).toInt())
        val drawnHeight = max(1, (height * scale).toInt())
        val left = (size - drawnWidth) / 2
        val top = (size - drawnHeight) / 2
        layer.setBounds(left, top, left + drawnWidth, top + drawnHeight)
        layer.draw(canvas)

        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        if (pixels.none { ((it ushr 24) and 0xFF) > ALPHA_SOLID }) return null
        return prepare(bitmap)
    }

    /** v1.2.12: 이미 그린 비트맵에서 배경 여백을 걷어내고 심볼만 최대 크기로 다시 담습니다. */
    fun prepare(source: Bitmap): ImageBitmap {
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return source.asImageBitmap()
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val trimmed = IconTrim.trim(pixels, width, height)
        if (!trimmed.backgroundRemoved && !trimmed.cropped) return source.asImageBitmap()

        val box = trimmed.content
        val content = Bitmap.createBitmap(box.width, box.height, Bitmap.Config.ARGB_8888)
        val row = IntArray(box.width)
        for (y in 0 until box.height) {
            val start = (box.top + y) * width + box.left
            System.arraycopy(trimmed.pixels, start, row, 0, box.width)
            content.setPixels(row, 0, box.width, 0, y, box.width, 1)
        }

        // 남은 심볼을 [ICON_PX] 정사각형 가운데에 비율 그대로 꽉 차게 그립니다.
        val out = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        val side = max(box.width, box.height).toFloat()
        val scale = ICON_PX / side
        val dstWidth = max(1, (box.width * scale).toInt())
        val dstHeight = max(1, (box.height * scale).toInt())
        val dstLeft = (ICON_PX - dstWidth) / 2
        val dstTop = (ICON_PX - dstHeight) / 2
        Canvas(out).drawBitmap(
            content,
            Rect(0, 0, box.width, box.height),
            Rect(dstLeft, dstTop, dstLeft + dstWidth, dstTop + dstHeight),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        )
        return out.asImageBitmap()
    }

    private fun key(packageName: String): String = packageName.trim()
}

/**
 * v1.2.10: 레일 버튼 아이콘의 지금 상태.
 *
 * @param bitmap 그릴 아이콘. null 이면 [pending] 값에 따라 빈 자리(아직 모름) 또는 글자·심볼 폴백(없음 확정)입니다.
 * @param pending 아직 아이콘을 읽는 중인가. true 인 동안에는 글자·심볼을 그리지 않습니다(잔상 방지).
 */
data class RailIconState(val bitmap: ImageBitmap?, val pending: Boolean) {
    companion object {
        /** 아이콘을 쓰지 않는 버튼(벡터 심볼·자음 캐릭터)의 상태. */
        val NONE = RailIconState(bitmap = null, pending = false)
    }
}
