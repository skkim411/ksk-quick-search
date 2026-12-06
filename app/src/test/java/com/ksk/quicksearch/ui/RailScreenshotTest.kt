package com.ksk.quicksearch.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.ksk.quicksearch.core.RailFit
import com.ksk.quicksearch.ui.theme.KskTheme
import com.ksk.quicksearch.ui.theme.SoliSky
import com.ksk.quicksearch.ui.theme.YeoulPink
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
 * v1.2.8: 검색창 위 **세로 아이콘 줄**을 실제로 그려 확인합니다.
 *
 *  - `···` 없이 켜 둔 버튼이 **모두** 그려지고, 그려진 전체 높이가 [RailFit] 이 계산한 값과 같은지
 *  - 개수가 많아 버튼이 작아져도 화면(박스) 안에 다 들어오는지
 *  - 여울(`ㅍ` 연분홍) · 솔이(`ㄹ` 하늘색) 캐릭터가 지정 색으로 그려지는지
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
    fun `여울은 ㅍ 연분홍 솔이는 ㄹ 하늘색으로 그린다`() {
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
}
