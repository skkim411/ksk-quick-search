package com.ksk.quicksearch.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.ksk.quicksearch.R
import com.ksk.quicksearch.ui.theme.KskTheme
import com.ksk.quicksearch.ui.theme.LawIndigo
import com.ksk.quicksearch.ui.theme.YeoulPink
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
 * v1.2.10: 국가법령정보 버튼이 쓰는 **대한민국 정부 상징(태극)** 을 실제로 그려 확인합니다.
 *
 *  - 태극의 위는 빨강(#CD2E3A), 아래는 파랑(#0047A0)인지
 *  - 왼쪽은 빨강이 아래로 내려오고 오른쪽은 파랑이 올라오는(국기 태극과 같은 방향) 모양인지
 *  - 흰 바탕 원이 있어 어두운 배경에서도 두 색의 경계가 또렷한지
 *  - 설치 앱 아이콘 색(tint)에 물들지 않고 벡터 색 그대로 그려지는지
 * 를 픽셀로 확인합니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GovKrIconTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val bg = 0xFF121212.toInt()
    private val red = 0xFFCD2E3A.toInt()
    private val blue = 0xFF0047A0.toInt()
    private val white = 0xFFFFFFFF.toInt()

    /** 화면 가운데 300px(100dp) 정사각형만 잘라 봅니다(버튼 120dp 가운데 부분). */
    private fun captureCenter(name: String): Bitmap {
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
        val side = minOf(300, full.width, full.height)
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

    @Test
    fun `정부 상징은 위가 빨강 아래가 파랑이고 왼쪽 빨강이 아래로 내려온다`() {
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
                        sizeDp = 120f,
                        onClick = {},
                        iconRes = R.drawable.ic_gov_kr,
                        iconTint = Color.Unspecified,
                        fullBleed = true
                    )
                }
            }
        }
        val bitmap = captureCenter("v1210_gov_kr")
        val box = drawnBox(bitmap)
        assertTrue("아무것도 그려지지 않았습니다", box[0] >= 0)

        // 위는 빨강(양), 아래는 파랑(음).
        assertTrue("태극 위쪽이 빨강이 아닙니다", near(sample(bitmap, box, 0f, -0.22f), red, 20))
        assertTrue("태극 아래쪽이 파랑이 아닙니다", near(sample(bitmap, box, 0f, 0.22f), blue, 20))

        // 가운데 줄: 왼쪽은 빨강이 내려오고, 오른쪽은 파랑이 올라옵니다(국기 태극과 같은 방향).
        assertTrue("가운데 줄 왼쪽이 빨강이 아닙니다", near(sample(bitmap, box, -0.22f, 0f), red, 20))
        assertTrue("가운데 줄 오른쪽이 파랑이 아닙니다", near(sample(bitmap, box, 0.22f, 0f), blue, 20))

        // 두 색이 실제로 함께 그려지고, 흰 바탕 원이 있습니다.
        assertTrue("빨강이 보이지 않습니다", hasNear(bitmap, red, 10))
        assertTrue("파랑이 보이지 않습니다", hasNear(bitmap, blue, 10))
        assertTrue("흰 바탕 원이 보이지 않습니다", near(sample(bitmap, box, 0f, -0.46f), white, 24))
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
        val waiting = captureCenter("v1210_pending")
        assertFalse(
            "읽는 중인데 폴백 글자(연분홍)가 그려졌습니다",
            hasNear(waiting, 0xFFFFB6C1.toInt(), 20)
        )

        pending = false
        composeRule.waitForIdle()
        val fallback = captureCenter("v1210_fallback")
        assertTrue(
            "읽고 나서도 글자 폴백이 그려지지 않았습니다(대조군 실패)",
            hasNear(fallback, 0xFFFFB6C1.toInt(), 20)
        )
    }
}
