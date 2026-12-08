package com.ksk.quicksearch.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.ksk.quicksearch.R
import com.ksk.quicksearch.core.RailFit
import com.ksk.quicksearch.ui.theme.AccentColor
import com.ksk.quicksearch.ui.theme.KskTheme
import com.ksk.quicksearch.ui.theme.LawIndigo
import com.ksk.quicksearch.ui.theme.NaverGreen
import com.ksk.quicksearch.ui.theme.SoliSky
import com.ksk.quicksearch.ui.theme.YeoulPink
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * v1.2.12(성국님 지시): 오른쪽 레일 아이콘의 **크기·배경** 규칙을 실제로 그려 확인합니다.
 *
 *  "원형은 아이콘 크기에 맞게 늘리면 되고 원형이 아닌 것은 비율을 아이콘안에 최대 크기로
 *   늘렸을때 모양이 망가지지 않을 만큼 늘리고 배경색을 없애면 될 것 같아"
 *
 * 폰에서 읽는 앱 아이콘은 AdaptiveIcon 이라 흰 여백이 넓어 36dp 버튼에서 심볼이 작아 보였습니다.
 * [AppIconStore.prepare] 가 여백을 걷어내므로
 *  - 원형 심볼(크롬)은 버튼 지름을 가득 채우고,
 *  - 원형이 아닌 심볼(유튜브)은 흰 배경 없이 비율 그대로 가로를 가득 채우며,
 *  - 정부 상징은 흰 원 없이 버튼을 가득 채웁니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RailIconSizeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /** xxhdpi: 1dp = 3px. */
    private val pxPerDp = 3f
    private val bg = 0xFF121212.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val red = 0xFFE4032E.toInt()
    private val blue = 0xFF003764.toInt()

    /** 버튼 하나를 담는 띠의 높이(dp). */
    private val bandDp = 120

    @After
    fun tearDown() {
        AppIconStore.clear()
    }

    // ── 가짜 설치 앱 아이콘 (AdaptiveIcon 처럼 흰 여백이 넓은 모양) ──────────────────────

    /**
     * 크롬 모양: 144×144 흰 바탕 가운데에 지름 84(58%) 의 원.
     * AdaptiveIcon 의 배경 레이어(흰색) + 작은 전경 심볼을 흉내 냅니다.
     */
    private fun fakeChrome(): Bitmap {
        val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(white)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFF4285F4.toInt()
        canvas.drawCircle(72f, 72f, 42f, paint)
        paint.color = 0xFFEA4335.toInt()
        canvas.drawArc(RectF(30f, 30f, 114f, 114f), 200f, 140f, true, paint)
        paint.color = white
        canvas.drawCircle(72f, 72f, 17f, paint)
        return bitmap
    }

    /** 유튜브 모양: 흰 바탕 + 가로로 긴 빨간 둥근 사각형 + 흰 재생 삼각형. */
    private fun fakeYouTube(): Bitmap {
        val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(white)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFFFF0000.toInt()
        canvas.drawRoundRect(RectF(22f, 44f, 122f, 100f), 16f, 16f, paint)
        val triangle = android.graphics.Path().apply {
            moveTo(64f, 59f)
            lineTo(64f, 85f)
            lineTo(86f, 72f)
            close()
        }
        paint.color = white
        canvas.drawPath(triangle, paint)
        return bitmap
    }

    /** 네이버지도 모양: 초록이 아이콘 자체(배경을 지우면 안 되는 경우). */
    private fun fakeNaverMap(): Bitmap {
        val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF03C75A.toInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = white
        canvas.drawCircle(72f, 72f, 34f, paint)
        return bitmap
    }

    // ── 화면 긁어 오는 도구 ────────────────────────────────────────────────────────

    private fun captureFull(name: String): Bitmap {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val full = Bitmap.createBitmap(
            view.width.coerceAtLeast(1),
            view.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        view.draw(Canvas(full))
        File("build/test-artifacts/$name.png").apply { parentFile?.mkdirs() }
            .let { file -> FileOutputStream(file).use { full.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return full
    }

    /**
     * 버튼을 세로로 [icons] 개 만큼 쌓아 그립니다. 한 테스트에서 setContent 는 한 번만 부를 수 있어
     * (Compose 테스트 규칙) 여러 버튼을 한 화면에 담고, [band] 로 잘라 봅니다.
     */
    private fun renderStack(
        name: String,
        icons: List<ImageBitmap?>,
        iconRes: Int? = null,
        fullBleed: Boolean = false
    ): Bitmap {
        composeRule.setContent {
            KskTheme {
                Column(modifier = Modifier.fillMaxWidth().background(Color(bg))) {
                    icons.forEach { icon ->
                        Box(
                            modifier = Modifier.fillMaxWidth().height(bandDp.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            RailButton(
                                label = "테스트 버튼",
                                color = Color(0xFFD84315),
                                sizeDp = 36f,
                                onClick = {},
                                iconRes = iconRes,
                                appIcon = icon,
                                iconTint = Color.Unspecified,
                                fullBleed = fullBleed
                            )
                        }
                    }
                }
            }
        }
        return captureFull(name)
    }

    /** [band] 번째 띠 안에서 그려진(배경이 아닌) 부분의 경계. band < 0 이면 그림 전체. */
    private fun drawnBox(bitmap: Bitmap, band: Int = 0): IntArray {
        val top = if (band < 0) 0 else band * bandDp * pxPerDp.toInt()
        val bottom = if (band < 0) bitmap.height else minOf(bitmap.height, top + bandDp * pxPerDp.toInt())
        var left = -1
        var topEdge = -1
        var right = -1
        var bottomEdge = -1
        for (y in top until bottom) {
            for (x in 0 until bitmap.width) {
                if (bitmap.getPixel(x, y) != bg) {
                    if (left < 0 || x < left) left = x
                    if (right < x) right = x
                    if (topEdge < 0) topEdge = y
                    if (bottomEdge < y) bottomEdge = y
                }
            }
        }
        return intArrayOf(left, topEdge, right, bottomEdge)
    }

    private fun near(pixel: Int, rgb: Int, tolerance: Int): Boolean {
        val r = (rgb shr 16) and 0xFF
        val g = (rgb shr 8) and 0xFF
        val b = rgb and 0xFF
        return abs(((pixel shr 16) and 0xFF) - r) <= tolerance &&
            abs(((pixel shr 8) and 0xFF) - g) <= tolerance &&
            abs((pixel and 0xFF) - b) <= tolerance
    }

    private fun hasNear(bitmap: Bitmap, rgb: Int, tolerance: Int, band: Int = 0): Boolean {
        val top = band * bandDp * pxPerDp.toInt()
        val bottom = minOf(bitmap.height, top + bandDp * pxPerDp.toInt())
        for (y in top until bottom) {
            for (x in 0 until bitmap.width) {
                if (near(bitmap.getPixel(x, y), rgb, tolerance)) return true
            }
        }
        return false
    }

    /** 그림 전체(어느 높이든)에서 지정 색 계열 픽셀이 있는지. */
    private fun anyNear(bitmap: Bitmap, rgb: Int, tolerance: Int): Boolean {
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (near(bitmap.getPixel(x, y), rgb, tolerance)) return true
            }
        }
        return false
    }

    /** 파랑·빨강(크롬 심볼) 픽셀의 경계 — 흰 배경을 뺀 실제 심볼 크기. */
    private fun coloredBox(bitmap: Bitmap, band: Int = 0): IntArray {
        val top = if (band < 0) 0 else band * bandDp * pxPerDp.toInt()
        val bottom = if (band < 0) bitmap.height else minOf(bitmap.height, top + bandDp * pxPerDp.toInt())
        var left = -1
        var topEdge = -1
        var right = -1
        var bottomEdge = -1
        for (y in top until bottom) {
            for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val colored = near(pixel, 0xFF4285F4.toInt(), 30) || near(pixel, 0xFFEA4335.toInt(), 30)
                if (!colored) continue
                if (left < 0 || x < left) left = x
                if (right < x) right = x
                if (topEdge < 0) topEdge = y
                if (bottomEdge < y) bottomEdge = y
            }
        }
        return intArrayOf(left, topEdge, right, bottomEdge)
    }

    /** [box] 안의 흰색 픽셀 수. */
    private fun whiteCount(bitmap: Bitmap, box: IntArray): Int {
        var count = 0
        for (y in box[1]..box[3]) {
            for (x in box[0]..box[2]) {
                if (near(bitmap.getPixel(x, y), white, 8)) count++
            }
        }
        return count
    }

    /** 크리처 색(연분홍=r 쪽, 하늘색=b 쪽) 픽셀의 경계 — 캐릭터가 실제로 그려진 영역. */
    private fun colorBox(bitmap: Bitmap, blue: Boolean): IntArray {
        var left = -1
        var top = -1
        var right = -1
        var bottom = -1
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                val match = if (blue) b > r + 20 && b > g + 10 else r > g + 15 && r > b + 10
                if (!match) continue
                if (left < 0 || x < left) left = x
                if (right < x) right = x
                if (top < 0) top = y
                if (bottom < y) bottom = y
            }
        }
        return intArrayOf(left, top, right, bottom)
    }

    private fun sidePx(box: IntArray): Int =
        if (box[0] < 0) 0 else maxOf(box[2] - box[0] + 1, box[3] - box[1] + 1)

    // ── 테스트 ────────────────────────────────────────────────────────────────

    @Test
    fun `크롬처럼 원형인 아이콘은 흰 여백을 걷어내고 버튼 지름을 가득 채운다`() {
        val raw = fakeChrome().asImageBitmap()
        val prepared = AppIconStore.prepare(raw.asAndroidBitmap())
        val bitmap = renderStack("v1212_chrome_before_after", listOf(raw, prepared))

        // 다듬기 전에는 흰 사각형이 버튼을 덮으므로, 흰색을 뺀 **심볼(파랑·빨강)의 지름**을 잽니다.
        val before = coloredBox(bitmap, band = 0)
        val beforeWhite = drawnBox(bitmap, band = 0)
        val after = drawnBox(bitmap, band = 1)
        val buttonPx = 36f * pxPerDp
        assertTrue(
            "다듬기 전 심볼 지름 ${sidePx(before)}px — 흰 여백 때문에 작아야 합니다(대조군)",
            sidePx(before) < buttonPx * 0.8f
        )
        assertTrue(
            "다듬기 전에는 흰 사각형 배경이 ${sidePx(beforeWhite)}px 로 버튼을 덮습니다",
            sidePx(beforeWhite) >= buttonPx * 0.98f
        )
        assertTrue(
            "다듬은 뒤 지름 ${sidePx(after)}px — 36dp(108px)를 거의 가득 채워야 합니다",
            sidePx(after) >= 100
        )
        // 배경(흰 사각형)은 지워지고 **크롬 원 안의 흰 중심만** 남아야 합니다.
        val y = after[1] + 1
        val x = after[0] + 1
        assertTrue("아이콘 모서리에 흰 배경이 남아 있습니다", near(bitmap.getPixel(x, y), bg, 12))
        val area = (after[2] - after[0] + 1) * (after[3] - after[1] + 1)
        var whitePixels = 0
        for (py in after[1]..after[3]) {
            for (px in after[0]..after[2]) {
                if (near(bitmap.getPixel(px, py), white, 8)) whitePixels++
            }
        }
        assertTrue("흰 배경이 남아 있습니다(흰 픽셀 $whitePixels / $area)", whitePixels < area / 5)
    }

    @Test
    fun `유튜브처럼 원형이 아닌 아이콘은 흰 배경 없이 비율 그대로 최대 크기로 그린다`() {
        val prepared = AppIconStore.prepare(fakeYouTube())
        val bitmap = renderStack("v1212_youtube", listOf(prepared))
        val box = drawnBox(bitmap)

        assertTrue("아무것도 그려지지 않았습니다", box[0] >= 0)
        val width = box[2] - box[0] + 1
        val height = box[3] - box[1] + 1
        assertTrue("가로 ${width}px — 36dp(108px)를 채워야 합니다", width >= 100)
        // 원본 비율 (100 : 56) 을 지켜야 합니다 — 늘려서 찌그러뜨리지 않음.
        val ratio = width.toFloat() / height
        assertTrue("가로세로 비율이 $ratio 입니다(1.79 근처여야 함)", abs(ratio - 100f / 56f) <= 0.35f)
        // 배경(흰색)은 지워지고 **재생 삼각형(아이콘 안쪽 흰색)만** 남아야 합니다.
        val cornerY = box[1] + 1
        val cornerX = box[0] + 1
        assertTrue(
            "아이콘 네 모서리에 흰 배경이 남아 있습니다",
            near(bitmap.getPixel(cornerX, cornerY), bg, 12)
        )
        val drawnArea = width * height
        assertTrue("흰 배경이 남아 있습니다(흰 픽셀이 너무 많음)", whiteCount(bitmap, box) < drawnArea / 5)
        assertTrue("빨강(아이콘 자체)이 보이지 않습니다", hasNear(bitmap, 0xFFFF0000.toInt(), 20))
    }

    @Test
    fun `브랜드 색이 아이콘 자체인 앱은 배경을 지우지 않고 그대로 채운다`() {
        val prepared = AppIconStore.prepare(fakeNaverMap())
        val bitmap = renderStack("v1212_naver_map", listOf(prepared))
        val box = drawnBox(bitmap)

        val side = sidePx(box)
        assertTrue("한 변 ${side}px — 36dp(108px)를 채워야 합니다", side >= 100)
        assertTrue("네이버 초록(#03C75A)이 보이지 않습니다", hasNear(bitmap, 0xFF03C75A.toInt(), 12))
    }

    @Test
    fun `36dp 레일에서도 정부 상징은 흰 원 없이 가득 찬다`() {
        val bitmap = renderStack("v1212_gov_36dp", listOf(null), iconRes = R.drawable.ic_gov_kr, fullBleed = true)
        val box = drawnBox(bitmap)
        assertTrue("아무것도 그려지지 않았습니다", box[0] >= 0)
        assertTrue("가로 ${box[2] - box[0] + 1}px — 36dp(108px)를 채워야 합니다", box[2] - box[0] + 1 >= 100)
        assertFalse("흰 바탕이 남아 있습니다", hasNear(bitmap, white, 10))
        assertTrue("정부적색(#E4032E)이 보이지 않습니다", hasNear(bitmap, red, 24))
        assertTrue("정부청색(#003764)이 보이지 않습니다", hasNear(bitmap, blue, 24))
    }

    /**
     * 성국님께 보여 드리는 최종 확인용 그림 — 실제 기본 레일(구글·지도·증권·쇼핑·법령·여울·솔이·유튜브)을
     * 36dp 로 그립니다. 설치 앱 자리에는 AdaptiveIcon 처럼 흰 여백이 있는 가짜 아이콘을 넣어,
     * v1.2.12 규칙(여백 제거 · 최대 크기)이 적용된 결과를 그대로 보여 줍니다.
     * v1.2.14: 여울·솔이는 **앱에 내장한 캐릭터 아이콘**([R.drawable.ic_pickle_yeoul] · [R.drawable.ic_pickle_sol])을
     * 그대로 그립니다.
     * v1.2.15: 그 아이콘에서 흰 원형 배경까지 지웠으므로, 이 그림에서 여울·솔이 뒤에 흰 원이 없고
     * 캐릭터만 크게 차 있는지 눈으로 확인합니다(`build/test-artifacts/allinone-v1215-rail.png`).
     */
    @Test
    fun `v1215 기본 레일 전체를 그려 남긴다`() {
        AppIconStore.put("com.android.chrome", AppIconStore.prepare(fakeChrome()))
        AppIconStore.put("com.nhn.android.nmap", AppIconStore.prepare(fakeNaverMap()))
        AppIconStore.put("com.google.android.youtube", AppIconStore.prepare(fakeYouTube()))
        AppIconStore.putMissing("com.nhn.android.stock")
        AppIconStore.putMissing("com.nhn.android.shopping")

        val specs = listOf(
            SearchButtonSpec("google", "구글 검색", AccentColor, R.drawable.ic_google, appPackages = listOf("com.android.chrome")),
            SearchButtonSpec("map", "네이버 지도 검색", NaverGreen, R.drawable.ic_naver_map, appPackages = listOf("com.nhn.android.nmap")),
            SearchButtonSpec("stock", "네이버 증권 검색", NaverGreen, R.drawable.ic_naver_stock, appPackages = listOf("com.nhn.android.stock")),
            SearchButtonSpec("shop", "네이버 쇼핑 검색", NaverGreen, R.drawable.ic_naver_shop, appPackages = listOf("com.nhn.android.shopping")),
            SearchButtonSpec("law_go_kr", "국가법령정보 검색", LawIndigo, R.drawable.ic_gov_kr, iconTint = Color.Unspecified, fullBleed = true),
            SearchButtonSpec("pickle", "여울(Pickle) 열기", YeoulPink, R.drawable.ic_pickle_yeoul, iconTint = Color.Unspecified, fullBleed = true),
            SearchButtonSpec("securefolder", "솔이(보안폴더) 열기", SoliSky, R.drawable.ic_pickle_sol, iconTint = Color.Unspecified, fullBleed = true),
            SearchButtonSpec("app:youtube", "유튜브 검색", Color(0xFFFF0000), R.drawable.ic_youtube, letter = "유", appPackages = listOf("com.google.android.youtube"))
        )
        val fit = RailFit.fit(count = specs.size, maxHeightDp = 420f)
        composeRule.setContent {
            KskTheme {
                Box(modifier = Modifier.size(140.dp, 440.dp).background(Color(bg))) {
                    Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                        SearchButtonRail(specs = specs, fit = fit)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        repeat(3) { composeRule.waitForIdle() }
        val full = captureFull("v1215_rail_installed")
        // 왼쪽 위 140dp × 440dp 영역 안에서, 버튼 줄 주변만 여유를 두고 잘라 확인용 그림으로 남깁니다.
        val areaWidth = minOf(full.width, 140 * pxPerDp.toInt())
        val areaHeight = minOf(full.height, 440 * pxPerDp.toInt())
        val area = Bitmap.createBitmap(full, 0, 0, areaWidth, areaHeight)
        val box = drawnBox(area, band = -1)
        assertTrue("아무것도 그려지지 않았습니다", box[0] >= 0)
        val pad = (10 * pxPerDp).toInt()
        val left = (box[0] - pad).coerceAtLeast(0)
        val top = (box[1] - pad).coerceAtLeast(0)
        val right = (box[2] + pad).coerceAtMost(area.width - 1)
        val bottom = (box[3] + pad).coerceAtMost(area.height - 1)
        val crop = Bitmap.createBitmap(area, left, top, right - left + 1, bottom - top + 1)
        val out = File("build/test-artifacts/allinone-v1215-rail.png")
        FileOutputStream(out).use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(out.length() > 0)

        // v1.2.15: 여울(연분홍)·솔이(하늘색) 크리처가 그려졌는지, 그리고 그 뒤에 흰 원판이 남았는지 확인합니다.
        assertTrue("여울 크리처의 연분홍(#FFB6C1 계열)이 보이지 않습니다", anyNear(area, 0xFFFFB6C1.toInt(), 30))
        assertTrue("솔이 크리처의 하늘색(#4FC3F7 계열)이 보이지 않습니다", anyNear(area, 0xFF4FC3F7.toInt(), 30))
        // 흰 원판이 남았는지는 아래 `v1215 여울·솔이는 36dp 에서 흰 원 없이...` 테스트가 버튼 단위로 확인합니다.

        assertTrue(
            "레일 높이가 ${(box[3] - box[1] + 1) / pxPerDp}dp 입니다(계산값 ${fit.heightDp}dp)",
            abs((box[3] - box[1] + 1) / pxPerDp - fit.heightDp) <= 12f
        )
    }

    /**
     * v1.2.15(성국님 지시): 여울(`ㅍ`)·솔이(`ㄹ`) 아이콘에서 **흰 원형 배경을 지우고** 캐릭터만 최대 크기로
     * 그렸는지, 실제 36dp 레일 버튼으로 그려 확인합니다.
     *
     *  - 버튼에 그려진 영역의 긴 축은 36dp(108px)를 채웁니다(캐릭터가 최대 크기).
     *  - 그 영역 안의 순백 픽셀은 눈 하이라이트뿐입니다 — 흰 원판이 남아 있었다면 약 9,160px 입니다.
     */
    @Test
    fun `v1215 여울·솔이는 36dp 에서 흰 원 없이 캐릭터만 크게 그려진다`() {
        val avatars = listOf("여울" to R.drawable.ic_pickle_yeoul, "솔이" to R.drawable.ic_pickle_sol)
        composeRule.setContent {
            KskTheme {
                Column(modifier = Modifier.fillMaxWidth().background(Color(bg))) {
                    avatars.forEach { (label, res) ->
                        Box(
                            modifier = Modifier.fillMaxWidth().height(bandDp.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            RailButton(
                                label = label,
                                color = Color(0xFFD84315),
                                sizeDp = 36f,
                                onClick = {},
                                iconRes = res,
                                iconTint = Color.Unspecified,
                                fullBleed = true
                            )
                        }
                    }
                }
            }
        }
        val full = captureFull("v1215_avatars_36dp")
        avatars.forEachIndexed { band, (label, _) ->
            val box = drawnBox(full, band)
            assertTrue("$label 이 그려지지 않았습니다", box[0] >= 0)
            val width = box[2] - box[0] + 1
            val height = box[3] - box[1] + 1
            val white = whiteCount(full, box)
            println("v1.2.15 $label 36dp 영역 ${width}×${height}px · 흰 픽셀 ${white}px")
            assertTrue("$label 캐릭터의 긴 축 ${maxOf(width, height)}px — 36dp(108px)를 채워야 합니다", maxOf(width, height) >= 100)
            assertTrue("$label 뒤에 흰 원판이 남아 있습니다(${white}px)", white < 150)
        }
    }

    /** 정부 상징만 크게 그린 확인용 그림. */
    @Test
    fun `v1212 정부 상징 확대 그림을 남긴다`() {
        composeRule.setContent {
            KskTheme {
                Box(
                    modifier = Modifier.size(240.dp, 240.dp).background(Color(bg)),
                    contentAlignment = Alignment.Center
                ) {
                    RailButton(
                        label = "국가법령정보 검색",
                        color = LawIndigo,
                        sizeDp = 180f,
                        onClick = {},
                        iconRes = R.drawable.ic_gov_kr,
                        iconTint = Color.Unspecified,
                        fullBleed = true
                    )
                }
            }
        }
        val full = captureFull("v1212_gov_icon")
        // Box 는 화면 왼쪽 위에 놓이므로 그 영역을 그대로 자릅니다.
        val side = minOf(full.width, full.height, 240 * pxPerDp.toInt())
        val crop = Bitmap.createBitmap(full, 0, 0, side, side)
        val box = drawnBox(crop)
        assertTrue("아무것도 그려지지 않았습니다", box[0] >= 0)
        assertTrue("확대 그림이 180dp(540px)를 채워야 합니다", sidePx(box) >= 520)
        val out = File("build/test-artifacts/allinone-v1212-gov-icon.png")
        FileOutputStream(out).use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(out.length() > 0)
    }
}
