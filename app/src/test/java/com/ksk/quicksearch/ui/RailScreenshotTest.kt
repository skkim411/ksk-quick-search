package com.ksk.quicksearch.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.ksk.quicksearch.core.RailFit
import com.ksk.quicksearch.ui.theme.KskTheme
import com.ksk.quicksearch.ui.theme.SoliSky
import com.ksk.quicksearch.ui.theme.YeoulPink
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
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
 * v1.2.8: 검색창 위 **세로 아이콘 줄**을 실제로 그려 확인합니다.
 *
 *  - `···` 없이 켜 둔 버튼이 **모두** 그려지고, 그려진 전체 높이가 [RailFit] 이 계산한 값과 같은지
 *  - 개수가 많아 버튼이 작아져도 화면(박스) 안에 다 들어오는지
 *  - 여울(`ㅍ` 연분홍) · 솔이(`ㄹ` 하늘색) 캐릭터가 지정 색으로 그려지는지
 *  - v1.2.9: 피클 앱 원본 아이콘을 색만 입혀 그릴 때(Modulate) 눈·명암이 남고 색만 바뀌는지
 * 를 픽셀과 PNG 로 확인합니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RailScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /** 이 화면 밀도(xxhdpi)에서 1dp = 3px. */
    private val pxPerDp = 3f

    private val bg = 0xFF121212.toInt()

    private fun capture(name: String): Bitmap {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(
            view.width.coerceAtLeast(1),
            view.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        view.draw(Canvas(bitmap))
        val file = File("build/test-artifacts/$name.png").apply { parentFile?.mkdirs() }
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(file.length() > 0)
        return bitmap
    }

    private fun specs(count: Int): List<SearchButtonSpec> = (0 until count).map { index ->
        SearchButtonSpec(
            id = "button$index",
            label = "버튼 $index",
            color = Color(0xFFD84315),
            letter = ('A' + index).toString()
        )
    }

    /** 배경색이 아닌(=그려진) 픽셀이 있는 y 구간. */
    private fun drawnRows(bitmap: Bitmap): IntRange? {
        var top = -1
        var bottom = -1
        for (y in 0 until bitmap.height) {
            var drawn = false
            for (x in 0 until bitmap.width) {
                if (bitmap.getPixel(x, y) != bg) {
                    drawn = true
                    break
                }
            }
            if (drawn) {
                if (top < 0) top = y
                bottom = y
            }
        }
        return if (top < 0) null else top..bottom
    }

    /** 지정한 색 계열 픽셀이 있는지(안티에일리어싱 여유). */
    private fun hasNear(bitmap: Bitmap, rgb: Int, tolerance: Int): Boolean {
        val r = (rgb shr 16) and 0xFF
        val g = (rgb shr 8) and 0xFF
        val b = rgb and 0xFF
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (abs(((pixel shr 16) and 0xFF) - r) <= tolerance &&
                    abs(((pixel shr 8) and 0xFF) - g) <= tolerance &&
                    abs((pixel and 0xFF) - b) <= tolerance
                ) {
                    return true
                }
            }
        }
        return false
    }

    @Composable
    private fun rail(count: Int, heightDp: Float, filename: String) {
        KskTheme {
            Box(
                modifier = Modifier
                    .size(120.dp, heightDp.dp)
                    .background(Color(bg))
            ) {
                SearchButtonRail(
                    specs = specs(count),
                    fit = RailFit.fit(count = count, maxHeightDp = heightDp),
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }
    }

    @Test
    fun `일곱 개는 36dp 로 그려도 다 들어온다`() {
        val fit = RailFit.fit(count = 7, maxHeightDp = 320f)
        composeRule.setContent { rail(count = 7, heightDp = 320f, filename = "v128_rail_7") }
        val bitmap = capture("v128_rail_7")
        val rows = drawnRows(bitmap) ?: error("아무것도 그려지지 않았습니다")
        val drawnDp = (rows.last - rows.first + 1) / pxPerDp
        assertTrue("그려진 높이가 ${drawnDp}dp 입니다(계산값 ${fit.heightDp}dp)", abs(drawnDp - fit.heightDp) <= 3f)
        assertTrue("줄이 박스 아래로 넘쳤습니다", rows.last <= 320 * pxPerDp)
    }

    @Test
    fun `열두 개는 작아져서 전부 화면 안에 들어온다`() {
        val fit = RailFit.fit(count = 12, maxHeightDp = 300f)
        assertTrue("열두 개는 36dp 로는 들어가지 않아야 합니다", fit.buttonDp < 36f)
        composeRule.setContent { rail(count = 12, heightDp = 300f, filename = "v128_rail_12") }
        val bitmap = capture("v128_rail_12")
        val rows = drawnRows(bitmap) ?: error("아무것도 그려지지 않았습니다")
        val drawnDp = (rows.last - rows.first + 1) / pxPerDp
        assertTrue("그려진 높이가 ${drawnDp}dp 입니다(계산값 ${fit.heightDp}dp)", abs(drawnDp - fit.heightDp) <= 3f)
        assertTrue("줄이 박스 아래로 넘쳤습니다", rows.last <= 300 * pxPerDp)
    }

    @Test
    fun `여울은 ㅍ ᄋ연분홍·솔이는 ㄹ 하늘색으로 그린다`() {
        composeRule.setContent {
            KskTheme {
                Box(
                    modifier = Modifier
                        .size(120.dp, 160.dp)
                        .background(Color(bg))
                ) {
                    SearchButtonRail(
                        specs = listOf(
                            SearchButtonSpec("yeoul", "여울 열기", YeoulPink, character = "ㅍ"),
                            SearchButtonSpec("soli", "솔이 열기", SoliSky, character = "ㄹ")
                        ),
                        fit = RailFit.fit(count = 2, maxHeightDp = 160f),
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
            }
        }
        val bitmap = capture("v128_characters")
        assertTrue("여울 연분홍(#FFB6C1)이 보이지 않습니다", hasNear(bitmap, 0xFFFFB6C1.toInt(), 24))
        assertTrue("솔이 하늘색(#4FC3F7)이 보이지 않습니다", hasNear(bitmap, 0xFF4FC3F7.toInt(), 24))
    }

    /**
     * v1.2.23: 솔이 자리에 들어온 **구글 할 일** 버튼이 구글 할 일 파랑(#2684FC) 원형 체크로 그려지는지 봅니다.
     * (잘못된 벡터면 아무것도 그려지지 않거나 다른 색만 남습니다.)
     */
    @Test
    fun `구글 할 일 버튼은 파란 원형 체크로 그려진다`() {
        val specs = listOf(
            SearchButtonSpec(
                com.ksk.quicksearch.core.SearchButtons.GOOGLE_TASKS,
                "구글 할 일에 등록",
                com.ksk.quicksearch.ui.theme.GoogleTasksBlue,
                com.ksk.quicksearch.R.drawable.ic_google_tasks
            )
        )
        composeRule.setContent {
            KskTheme {
                Box(
                    modifier = Modifier
                        .size(120.dp, 120.dp)
                        .background(Color(bg))
                ) {
                    SearchButtonRail(
                        specs = specs,
                        fit = RailFit.fit(count = 1, maxHeightDp = 120f),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }
        val bitmap = capture("v1223_google_tasks")
        assertTrue("구글 할 일 파랑(#2684FC)이 보이지 않습니다", hasNear(bitmap, 0xFF2684FC.toInt(), 24))
    }

    /**
     * v1.2.12: 실제 기본 레일(구글·지도·증권·쇼핑·법령·여울·솔이)을 36dp 로 그려,
     * 국가법령정보 버튼 자리에 **대한민국 정부 상징**이 흰 원 없이 또렷하게 보이는지 확인합니다.
     */
    @Test
    fun `기본 레일 36dp 에서 국가법령정보는 정부 상징으로 그려진다`() {
        AppIconStore.clear()
        // 설치 앱 아이콘이 없는 환경(테스트)을 확정해, 버튼이 빈 자리(pending)로 남지 않게 합니다.
        com.ksk.quicksearch.core.SearchButtons.ALL
            .flatMap { com.ksk.quicksearch.core.SearchButtons.iconPackages(it) }
            .forEach { AppIconStore.putMissing(it) }
        val specs = buildRailSpecs(
            context = composeRule.activity,
            // v1.2.14: 여울·솔이는 흰 원형 아바타 아이콘을 쓰므로, 이 테스트(정부 상징에 흰 바탕이 없는지)는
            //  그 두 버튼을 끈 레일로 확인합니다. 아이콘 렌더는 PickleAvatarIconTest 가 따로 봅니다.
            settings = com.ksk.quicksearch.core.AppSettings(
                pickleBarEnabled = false,
                googleTasksBarEnabled = false
            ),
            query = ""
        )
        val fit = RailFit.fit(count = specs.size, maxHeightDp = 360f)
        composeRule.setContent {
            KskTheme {
                Box(
                    modifier = Modifier
                        .size(120.dp, 360.dp)
                        .background(Color(bg))
                ) {
                    SearchButtonRail(
                        specs = specs,
                        fit = fit,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
            }
        }
        val bitmap = capture("v1212_rail_gov")
        assertTrue("정부적색(#E4032E)이 보이지 않습니다", hasNear(bitmap, 0xFFE4032E.toInt(), 18))
        assertTrue("정부청색(#003764)이 보이지 않습니다", hasNear(bitmap, 0xFF003764.toInt(), 18))
        assertFalse("정부 상징에 흰 바탕이 남아 있습니다", hasNear(bitmap, 0xFFFFFFFF.toInt(), 8))
        val rows = drawnRows(bitmap) ?: error("아무것도 그려지지 않았습니다")
        val drawnDp = (rows.last - rows.first + 1) / pxPerDp
        assertTrue("레일 높이가 ${drawnDp}dp 입니다(계산값 ${fit.heightDp}dp)", abs(drawnDp - fit.heightDp) <= 3f)
    }

    /**
     * v1.2.9: 피클 앱 원본 아이콘을 흉내 낸 그림.
     * 초록 바탕(브랜드 색) + 흰 그림 + 어두운 눈 — 색이 있는 아이콘도 지정 색 계열로 바뀌는지 보기 위해.
     */
    private fun fakePickleIcon(): ImageBitmap {
        val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val background = android.graphics.Paint().apply {
            color = 0xFF7CB342.toInt()
            isAntiAlias = true
        }
        canvas.drawRect(0f, 0f, 144f, 144f, background)
        val face = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            isAntiAlias = true
        }
        canvas.drawCircle(72f, 72f, 44f, face)
        val eyes = android.graphics.Paint().apply {
            color = 0xFF3C3C3C.toInt()
            isAntiAlias = true
        }
        canvas.drawCircle(58f, 66f, 9f, eyes)
        canvas.drawCircle(86f, 66f, 9f, eyes)
        return bitmap.asImageBitmap()
    }

    /**
     * v1.2.9: 피클 앱 원본 아이콘에 **색만** 입혀 그리는지 확인합니다.
     * 밝기만 남기고 색을 곱해, 흰 그림은 연분홍·하늘색이 되고 색이 있는 바탕도 같은 계열로 바뀌며,
     * 어두운 눈은 그대로 남습니다(단색으로 덮는 SrcIn 이었다면 눈 픽셀이 사라집니다).
     */
    @Test
    fun `피클 원본 아이콘은 여울 연분홍·솔이 하늘색으로 색만 바꾸고 눈은 남긴다`() {
        assertNotNull("여울 색 필터를 만들지 못했습니다", appIconColorFilter(YeoulPink))
        assertNotNull("솔이 색 필터를 만들지 못했습니다", appIconColorFilter(SoliSky))
        val pickleIcon = fakePickleIcon()
        composeRule.setContent {
            KskTheme {
                Box(
                    modifier = Modifier
                        .size(160.dp, 200.dp)
                        .background(Color.White)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RailButton(
                            label = "여울 열기",
                            color = YeoulPink,
                            sizeDp = 48f,
                            onClick = {},
                            character = "ㅍ",
                            appIcon = pickleIcon,
                            appIconTint = YeoulPink
                        )
                        RailButton(
                            label = "솔이 열기",
                            color = SoliSky,
                            sizeDp = 48f,
                            onClick = {},
                            character = "ㄹ",
                            appIcon = pickleIcon,
                            appIconTint = SoliSky
                        )
                    }
                }
            }
        }
        val bitmap = capture("v129_pickle_tinted")
        assertTrue("여울 연분홍(#FFB6C1)으로 물든 픽셀이 없습니다", hasNear(bitmap, 0xFFFFB6C1.toInt(), 10))
        assertTrue("솔이 하늘색(#4FC3F7)으로 물든 픽셀이 없습니다", hasNear(bitmap, 0xFF4FC3F7.toInt(), 10))
        // 초록 바탕(#7CB342)도 밝기만 남아 연분홍 계열(0xFF9F7178)로 바뀌어야 합니다.
        // (원본 색을 그대로 곱하는 Modulate 였다면 올리브색 0xFF7C7F31 이 나옵니다.)
        assertTrue("초록 바탕이 연분홍 계열로 바뀌지 않았습니다", hasNear(bitmap, 0xFF9F7178.toInt(), 16))
        assertTrue("원본 아이콘의 눈이 남지 않았습니다(단색으로 덮었습니다)", hasNear(bitmap, 0xFF3C2A2D.toInt(), 20))
    }
}
