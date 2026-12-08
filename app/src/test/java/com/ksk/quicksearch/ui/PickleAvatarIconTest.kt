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
 * v1.2.14 → v1.2.15(성국님 지시): 노션 `📥 Raw > 11` 에 올린 **솔이·여울이 아이콘**을 앱에 넣어 그대로 그리는지 확인합니다.
 *
 * 원본은 피클 앱 대화창의 원형 아바타를 캡처한 JPEG 입니다. v1.2.14 는 원 밖(#121212)만 지워
 * **36dp 버튼에 흰 원판이 그대로** 보였습니다. v1.2.15 는 `tools/make_pickle_icons.py` 를 고쳐
 * ① 원 안쪽 흰 배경까지 모두 지우고(눈 하이라이트만 보존) ② 캐릭터 경계 상자를 원본 비율로
 * 192px 캔버스에 꽉 채웠습니다. 여기서 그 결과를 못 박아 둡니다.
 *
 *  - 두 아이콘은 192×192 이고 네 모서리가 완전히 투명하다(검정 사각형도, 흰 원판도 없음).
 *  - 흰 원판이 남아 있으면 원래 캔버스의 78%(약 29,000px)가 흰색이 됩니다 → 지금은 눈 하이라이트뿐이다.
 *  - 솔이는 하늘색(#4FC3F7 계열) 크리처만, 여울은 연분홍(#FFB6C1 계열) 크리처만 들어 있다.
 *  - 캐릭터는 캔버스 긴 축을 거의 채운다(잘라 낸 원이 아니라 캐릭터가 최대 크기).
 *  - 36dp 버튼에서 아이콘이 버튼을 가득 채우고, 네 모서리에는 앱 배경이 비친다.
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

    /** 거의 흰색(흰 원판·배경이 남았는지 보는 기준)인 불투명 픽셀의 수와 경계. */
    private fun whiteOpaque(bitmap: Bitmap): Pair<Int, IntArray?> {
        var count = 0
        var minX = bitmap.width
        var minY = bitmap.height
        var maxX = -1
        var maxY = -1
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (((pixel ushr 24) and 0xFF) < 200) continue
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                val min = minOf(r, g, b)
                val max = maxOf(r, g, b)
                if (min < 235 || max - min > 14) continue
                count++
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
        return if (maxX < 0) count to null else count to intArrayOf(minX, minY, maxX, maxY)
    }

    /** 알파가 살아 있는(그려진) 부분의 경계 [left, top, right, bottom]. */
    private fun opaqueBox(bitmap: Bitmap): IntArray {
        var left = bitmap.width
        var top = bitmap.height
        var right = -1
        var bottom = -1
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (alpha(bitmap, x, y) <= 16) continue
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        return intArrayOf(left, top, right, bottom)
    }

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
            // 캐릭터 한가운데는 불투명해야 합니다(캐릭터가 비어 있으면 안 됨).
            assertTrue(
                "아이콘 한가운데가 비어 있습니다",
                alpha(icon, icon.width / 2, icon.height / 2) > 200
            )
            // v1.2.15: 잘라 낸 원이 아니라 캐릭터가 캔버스 긴 축을 거의 채웁니다.
            val box = opaqueBox(icon)
            val width = box[2] - box[0] + 1
            val height = box[3] - box[1] + 1
            println("v1.2.15 ${id} 캐릭터 ${width}×${height}px")
            assertTrue("캐릭터가 가로를 채우지 못했습니다(${width}px)", width >= 190)
            assertTrue("캐릭터가 세로를 채우지 못했습니다(${height}px)", height >= 170)
        }
    }

    @Test
    fun `흰 원형 배경이 남아 있지 않다`() {
        for (id in listOf(solRes, yeoulRes)) {
            val icon = decode(id)
            val (count, box) = whiteOpaque(icon)
            println("v1.2.15 $id 흰 픽셀 ${count}px box=${box?.toList()}")
            // 흰 원판이 남으면 192×192 원판만큼(약 29,000px) 흰 픽셀이 잡힙니다.
            // 지금 남는 흰색은 눈 하이라이트 두 점뿐입니다.
            assertTrue("흰 원형 배경이 남아 있습니다(${count}px)", count < 300)
            if (box != null) {
                // 눈 하이라이트는 캔버스 가운데(눈 자리)에만 있어야 합니다 — 가장자리에 흰 점이 있으면 원판 잔여물입니다.
                assertTrue("가장자리에 흰색이 남아 있습니다 — ${box.toList()}", box[0] > 20 && box[2] < icon.width - 20)
                assertTrue("가장자리에 흰색이 남아 있습니다 — ${box.toList()}", box[1] > 20 && box[3] < icon.height - 20)
            }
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
    fun `36dp 버튼에서 캐릭터가 가득 차고 흰 원이 없으며 네 모서리는 배경이 비친다`() {
        val bitmap = renderButton(yeoulRes, 36f)
        val box = drawnBox(bitmap)
        assertTrue("아무것도 그려지지 않았습니다", box[0] >= 0)
        val width = box[2] - box[0] + 1
        val height = box[3] - box[1] + 1
        println("v1.2.15 36dp 여울이 그려진 영역 ${width}×${height}px")
        // v1.2.15: 캐릭터가 버튼(108px)을 가득 채웁니다 — 잘라 낸 원이 아니라 캐릭터의 긴 축이 36dp 입니다.
        assertTrue("아이콘 긴 축 ${maxOf(width, height)}px — 36dp(108px)를 채워야 합니다", maxOf(width, height) >= 100)
        // 원 밖(모서리)은 투명해서 앱 배경이 그대로 보입니다 — 흰/검정 사각형이 남지 않습니다.
        assertEquals(
            "아이콘 모서리에 배경이 아닌 것이 남아 있습니다",
            bg,
            bitmap.getPixel(box[0] + 1, box[1] + 1)
        )
        // 크리처 색이 실제로 그려졌는지 + 흰 원판이 그려지지 않았는지.
        var pink = 0
        var white = 0
        for (y in box[1]..box[3]) {
            for (x in box[0]..box[2]) {
                val pixel = bitmap.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                if (r > g + 15 && r > b + 10) pink++
                if (r >= 235 && g >= 235 && b >= 235) white++
            }
        }
        println("v1.2.15 36dp 여울이 연분홍 ${pink}px · 흰색 ${white}px")
        assertTrue("여울 크리처의 연분홍이 그려지지 않았습니다($pink)", pink > 500)
        // 흰 원판이 남아 있었다면 지름 108px 원판(약 9,160px)이 흰색으로 잡힙니다. 지금은 눈 하이라이트뿐입니다.
        assertTrue("버튼에 흰 원판이 남아 있습니다(${white}px)", white < 150)
    }
}
