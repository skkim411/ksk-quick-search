package com.ksk.quicksearch.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.ksk.quicksearch.R
import com.ksk.quicksearch.ui.theme.KskTheme
import com.ksk.quicksearch.ui.theme.LawIndigo
import com.ksk.quicksearch.ui.theme.YeoulPink
import org.junit.Assert.assertEquals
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
 * v1.2.12: 국가법령정보 버튼이 쓰는 **대한민국 정부 상징(2016~현재)** 을 실제로 그려 확인합니다.
 *
 * v1.2.10 은 국기(태극기)의 태극을 세워 그린 것이라 성국님이 "지금 정부문양 다른거 같아"라고
 * 하셨습니다. v1.2.12 부터는 Wikimedia Commons 의 **공식 정부상징 SVG**(정부청색 #003764 ·
 * 정부적색 #E4032E)의 path 를 그대로 옮긴 벡터를 씁니다. 이 테스트는
 *
 *  - 두 공식 색이 실제로 그려지는지,
 *  - 빨강이 **위·오른쪽을 감아 도는 띠**, 파랑이 **왼쪽·아래를 받치는 덩어리**인지(국기 태극과 다른 점),
 *  - 가운데가 비어 있는(투명) 정부 상징 특유의 흐름인지,
 *  - 흰 바탕 원이 **없는지**(v1.2.12 지시: 배경색 없이 투명 배경),
 *  - 버튼 36~90dp 영역을 **가득** 채우는지
 * 를 픽셀로 확인합니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GovKrIconTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val bg = 0xFF121212.toInt()
    private val red = 0xFFE4032E.toInt()
    private val blue = 0xFF003764.toInt()
    private val white = 0xFFFFFFFF.toInt()

    /** 화면 가운데를 [sidePx] 정사각형으로 잘라 봅니다(버튼 90dp = 270px 를 담습니다). */
    private fun captureCenter(name: String, sidePx: Int = 300): Bitmap {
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
        val side = minOf(sidePx, full.width, full.height)
        return Bitmap.createBitmap(
            full,
            (full.width - side) / 2,
            (full.height - side) / 2,
            side,
            side
        )
    }

    private fun near(pixel: Int, rgb: Int, tolerance: Int): Boolean {
        val r = (rgb shr 16) and 0xFF
        val g = (rgb shr 8) and 0xFF
        val b = rgb and 0xFF
        return abs(((pixel shr 16) and 0xFF) - r) <= tolerance &&
            abs(((pixel shr 8) and 0xFF) - g) <= tolerance &&
            abs((pixel and 0xFF) - b) <= tolerance
    }

    private fun hasNear(bitmap: Bitmap, rgb: Int, tolerance: Int): Boolean {
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (near(bitmap.getPixel(x, y), rgb, tolerance)) return true
            }
        }
        return false
    }

    /** 그려진(배경이 아닌) 부분의 가로·세로 범위. */
    private fun drawnBox(bitmap: Bitmap): IntArray {
        var left = -1
        var top = -1
        var right = -1
        var bottom = -1
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (bitmap.getPixel(x, y) != bg) {
                    if (left < 0 || x < left) left = x
                    if (right < x) right = x
                    if (top < 0) top = y
                    if (bottom < y) bottom = y
                }
            }
        }
        return intArrayOf(left, top, right, bottom)
    }

    /** [fx]·[fy] 는 그려진 원의 지름에 대한 비율(0 = 가운데). */
    private fun sample(bitmap: Bitmap, box: IntArray, fx: Float, fy: Float): Int {
        val w = (box[2] - box[0] + 1).toFloat()
        val h = (box[3] - box[1] + 1).toFloat()
        val x = (box[0] + w * (0.5f + fx)).toInt().coerceIn(0, bitmap.width - 1)
        val y = (box[1] + h * (0.5f + fy)).toInt().coerceIn(0, bitmap.height - 1)
        return bitmap.getPixel(x, y)
    }

    private fun renderEmblem() {
        composeRule.setContent {
            KskTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(bg)),
                    contentAlignment = Alignment.Center
                ) {
                    RailButton(
                        label = "국가법령정보 검색",
                        color = LawIndigo,
                        sizeDp = 90f,
                        onClick = {},
                        iconRes = R.drawable.ic_gov_kr,
                        iconTint = Color.Unspecified,
                        fullBleed = true
                    )
                }
            }
        }
    }

    @Test
    fun `정부 상징은 빨강이 위 오른쪽을 감고 파랑이 왼쪽 아래를 받친다`() {
        renderEmblem()
        val bitmap = captureCenter("v1212_gov_kr")
        val box = drawnBox(bitmap)
        assertTrue("아무것도 그려지지 않았습니다", box[0] >= 0)

        // 빨강 띠: 위쪽 오른편과 오른쪽 가장자리 (정부 상징에서 빨강이 감아 도는 자리)
        assertTrue("위 오른쪽이 정부적색(#E4032E)이 아닙니다", near(sample(bitmap, box, 0.30f, -0.30f), red, 40))
        assertTrue("오른쪽 가장자리가 정부적색(#E4032E)이 아닙니다", near(sample(bitmap, box, 0.40f, -0.10f), red, 40))

        // 파랑 덩어리: 왼쪽 가운데와 아래쪽 가운데 (국기 태극과 달리 빨강이 왼쪽을 덮지 않음)
        assertTrue("왼쪽 가운데가 정부청색(#003764)이 아닙니다", near(sample(bitmap, box, -0.40f, 0.05f), blue, 40))
        assertTrue("아래 가운데가 정부청색(#003764)이 아닙니다", near(sample(bitmap, box, 0f, 0.35f), blue, 40))

        // 두 색이 한 화면에 함께
        assertTrue("정부적색이 보이지 않습니다", hasNear(bitmap, red, 20))
        assertTrue("정부청색이 보이지 않습니다", hasNear(bitmap, blue, 20))
    }

    @Test
    fun `정부 상징에는 흰 바탕 원이 없고 가운데가 비어 있다`() {
        renderEmblem()
        val bitmap = captureCenter("v1212_gov_kr_transparent")
        val box = drawnBox(bitmap)
        assertTrue("아무것도 그려지지 않았습니다", box[0] >= 0)

        assertFalse("흰 바탕(또는 흰색 픽셀)이 남아 있습니다", hasNear(bitmap, white, 18))
        // 정부 상징 특유의 비어 있는 흐름(가운데) — 화면 배경이 그대로 비칩니다.
        assertTrue(
            "가운데가 투명하지 않습니다(흰 원이 깔렸거나 색이 찼습니다)",
            near(sample(bitmap, box, 0f, 0f), bg, 12)
        )
    }

    @Test
    fun `정부 상징은 버튼 영역을 가득 채운다`() {
        renderEmblem()
        val bitmap = captureCenter("v1212_gov_kr_fill")
        val box = drawnBox(bitmap)
        assertTrue("아무것도 그려지지 않았습니다", box[0] >= 0)
        // 90dp 버튼 = 270px (xxhdpi). 여백 없이 거의 꽉 차야 합니다.
        val width = box[2] - box[0] + 1
        val height = box[3] - box[1] + 1
        assertTrue("그려진 가로가 ${width}px 입니다(270px 이어야 함)", width >= 264)
        // 문양 자체의 가로:세로 = 1.035 (원본 SVG 의 문양 경계 그대로, 찌그러뜨리지 않음)
        assertTrue("그려진 세로가 ${height}px 입니다", height >= 250)
        val ratio = width.toFloat() / height
        assertTrue("가로세로 비율이 $ratio 입니다(1.035 근처여야 함)", abs(ratio - 1.035f) <= 0.06f)
    }

    /**
     * v1.2.10: 아이콘을 읽는 동안([RailButton] 의 `pending`)에는 `ㅍ` 같은 폴백 글자를 그리지 않습니다.
     * 그려지면 켤 때 글자 잔상이 번쩍입니다. 읽고 나면(같은 버튼, pending=false) 정상적으로 나옵니다.
     */
    @Test
    fun `아이콘을 읽는 동안에는 글자 잔상을 그리지 않는다`() {
        var pending by mutableStateOf(true)
        composeRule.setContent {
            KskTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(bg)),
                    contentAlignment = Alignment.Center
                ) {
                    RailButton(
                        label = "여울 열기",
                        color = YeoulPink,
                        sizeDp = 120f,
                        onClick = {},
                        character = "ㅍ",
                        pending = pending
                    )
                }
            }
        }
        val waiting = captureCenter("v1212_pending")
        assertFalse(
            "읽는 중인데 폴백 글자(연분홍)가 그려졌습니다",
            hasNear(waiting, 0xFFFFB6C1.toInt(), 20)
        )

        pending = false
        composeRule.waitForIdle()
        val fallback = captureCenter("v1212_fallback")
        assertTrue(
            "읽고 나서도 글자 폴백이 그려지지 않았습니다(대조군 실패)",
            hasNear(fallback, 0xFFFFB6C1.toInt(), 20)
        )
    }
}
