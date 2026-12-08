package com.ksk.quicksearch.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.ksk.quicksearch.R
import com.ksk.quicksearch.core.SearchButtons
import com.ksk.quicksearch.ui.theme.KskTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * v1.2.14(성국님 요청): 노션 `📥 Raw > 11` 에 올린 **솔이·여울이 아이콘**을 앱에 넣어 그대로 그리는지 확인합니다.
 *
 * 원본은 피클 앱 대화창의 원형 아바타를 캡처한 JPEG 라, 원 밖이 화면 배경(#121212)이라 그대로 쓰면
 * 네 모서리에 검정 사각형이 남습니다. `tools/make_pickle_icons.py` 가 ① 원을 찾아 ② 원 밖을 투명하게
 * 지우고 ③ 원에 꼭 맞게 잘라 192px PNG 로 저장했고, 여기서 그 결과를 못 박아 둡니다.
 *
 *  - 두 아이콘은 192×192 이고 네 모서리가 완전히 투명하다(검정 사각형이 남지 않음).
 *  - 솔이는 하늘색(#4FC3F7 계열) 크리처만, 여울은 연분홍(#FFB6C1 계열) 크리처만 들어 있다.
 *  - 36dp 원형 버튼에서 아이콘이 버튼을 가득 채우고, 네 모서리에는 앱 배경이 비친다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PickleAvatarIconTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Application = ApplicationProvider.getApplicationContext()

    /** xxhdpi: 1dp = 3px. */
    private val pxPerDp = 3f
    private val bg = 0xFF121212.toInt()

    private val solRes = R.drawable.ic_pickle_sol
    private val yeoulRes = R.drawable.ic_pickle_yeoul

    private fun decode(resId: Int): Bitmap {
        val bytes = context.resources.openRawResource(resId).use { it.readBytes() }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: error("아이콘을 읽지 못했습니다: $resId")
    }

    private fun alpha(bitmap: Bitmap, x: Int, y: Int): Int = (bitmap.getPixel(x, y) ushr 24) and 0xFF

    /** 투명하지 않은 픽셀 중 하늘색(blue=true) 또는 연분홍(blue=false) 계열의 수. */
    private fun countTint(bitmap: Bitmap, blue: Boolean): Int {
        var count = 0
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (((pixel ushr 24) and 0xFF) < 200) continue
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                if (blue && b > r + 20 && b > g + 10) count++
                if (!blue && r > g + 15 && r > b + 10) count++
            }
        }
        return count
    }

    @Test
    fun `두 아이콘은 192px 이고 네 모서리가 투명하다`() {
        for (id in listOf(solRes, yeoulRes)) {
            val icon = decode(id)
            assertEquals("아이콘 크기", 192, icon.width)
            assertEquals("아이콘 크기", 192, icon.height)
            val corners = listOf(0 to 0, icon.width - 1 to 0, 0 to icon.height - 1, icon.width - 1 to icon.height - 1)
            for ((x, y) in corners) {
                assertEquals("모서리($x,$y)가 투명하지 않습니다 — 검정 사각형이 남습니다", 0, alpha(icon, x, y))
            }
            // 원의 한가운데는 불투명해야 합니다(캐릭터가 비어 있으면 안 됨).
            assertTrue(
                "아이콘 한가운데가 비어 있습니다",
                alpha(icon, icon.width / 2, icon.height / 2) > 200
            )
            // 원 가장자리(위·왼쪽 중앙)는 원 안이라 불투명합니다 — 잘라 낸 원 모양이 살아 있는지.
            assertTrue("원이 잘려 나갔습니다", alpha(icon, icon.width / 2, 2) > 60)
            assertTrue("원이 잘려 나갔습니다", alpha(icon, 2, icon.height / 2) > 60)
        }
    }

    @Test
    fun `솔이는 하늘색 크리처 여울은 연분홍 크리처가 들어 있다`() {
        val sol = decode(solRes)
        val yeoul = decode(yeoulRes)
        val solBlue = countTint(sol, blue = true)
        val solPink = countTint(sol, blue = false)
        val yeoulPink = countTint(yeoul, blue = false)
        val yeoulBlue = countTint(yeoul, blue = true)
        println("v1.2.14 sol blue=$solBlue pink=$solPink · yeoul pink=$yeoulPink blue=$yeoulBlue")
        assertTrue("솔이 아이콘에 하늘색 크리처가 없습니다($solBlue)", solBlue > 8000)
        assertTrue("여울 아이콘에 연분홍 크리처가 없습니다($yeoulPink)", yeoulPink > 8000)
        assertEquals("솔이 아이콘에 연분홍이 섞여 있습니다", 0, solPink)
        assertEquals("여울 아이콘에 하늘색이 섞여 있습니다", 0, yeoulBlue)
    }

    @Test
    fun `아이콘 두 개는 서로 다른 그림이다`() {
        assertEquals(solRes, SearchButtons.builtInIcon(SearchButtons.SECURE_FOLDER))
        assertEquals(yeoulRes, SearchButtons.builtInIcon(SearchButtons.PICKLE))
        assertNotEquals(SearchButtons.builtInIcon(SearchButtons.SECURE_FOLDER), SearchButtons.builtInIcon(SearchButtons.PICKLE))
        assertEquals("내장 아이콘을 쓰지 않는 버튼은 null 입니다", null, SearchButtons.builtInIcon(SearchButtons.LAW))
    }

    /** 버튼 하나를 120dp 띠 가운데에 그리고 화면을 긁어 옵니다. */
    private fun renderButton(resId: Int, sizeDp: Float): Bitmap {
        composeRule.setContent {
            KskTheme {
                Box(
                    modifier = Modifier.fillMaxWidth().height(120.dp).background(Color(bg)),
                    contentAlignment = Alignment.Center
                ) {
                    RailButton(
                        label = "테스트 아이콘",
                        color = Color(0xFFD84315),
                        sizeDp = sizeDp,
                        onClick = {},
                        iconRes = resId,
                        iconTint = Color.Unspecified,
                        fullBleed = true
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(
            view.width.coerceAtLeast(1),
            view.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        view.draw(Canvas(bitmap))
        File("build/test-artifacts/v1214_pickle_avatar_${resId}.png")
            .apply { parentFile?.mkdirs() }
            .let { file -> FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return bitmap
    }

    /** 배경이 아닌(=그려진) 부분의 경계 [left, top, right, bottom]. */
    private fun drawnBox(bitmap: Bitmap): IntArray {
        var left = -1
        var top = -1
        var right = -1
        var bottom = -1
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (bitmap.getPixel(x, y) == bg) continue
                if (left < 0 || x < left) left = x
                if (right < x) right = x
                if (top < 0) top = y
                if (bottom < y) bottom = y
            }
        }
        return intArrayOf(left, top, right, bottom)
    }

    @Test
    fun `36dp 버튼에서 아이콘이 가득 차고 네 모서리는 배경이 비친다`() {
        val bitmap = renderButton(yeoulRes, 36f)
        val box = drawnBox(bitmap)
        assertTrue("아무것도 그려지지 않았습니다", box[0] >= 0)
        val width = box[2] - box[0] + 1
        val height = box[3] - box[1] + 1
        assertTrue("아이콘 폭 ${width}px — 36dp(108px)를 채워야 합니다", width >= 100)
        assertTrue("아이콘 높이 ${height}px — 정사각형이어야 합니다", kotlin.math.abs(width - height) <= 2)
        // 원 밖(모서리)은 투명해서 앱 배경이 그대로 보입니다 — 흰/검정 사각형이 남지 않습니다.
        assertEquals(
            "아이콘 모서리에 배경이 아닌 것이 남아 있습니다",
            bg,
            bitmap.getPixel(box[0] + 1, box[1] + 1)
        )
        // 크리처 색이 실제로 그려졌는지.
        var pink = 0
        for (y in box[1]..box[3]) {
            for (x in box[0]..box[2]) {
                val pixel = bitmap.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                if (r > g + 15 && r > b + 10) pink++
            }
        }
        assertTrue("여울 크리처의 연분홍이 그려지지 않았습니다($pink)", pink > 500)
    }
}
