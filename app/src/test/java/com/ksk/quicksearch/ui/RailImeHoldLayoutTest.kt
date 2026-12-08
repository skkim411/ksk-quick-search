package com.ksk.quicksearch.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.ksk.quicksearch.core.ImeHold
import com.ksk.quicksearch.ui.theme.KskTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/**
 * v1.2.11: **켤 때 아이콘 줄이 키보드 애니메이션을 따라 밀려 올라오며 깜빡이던 것**을 실제 배치로 확인합니다.
 *
 * 성국님 증상: 앱을 켜면 아이콘 줄이 화면 맨 아래에서 검색창 위까지 매 프레임 올라오며 잔상처럼 깜빡임.
 * 고친 방법: 마지막 키보드 높이를 기억해, 키보드가 다 올라오기 전까지 그 높이만큼 아래를 미리 비워
 * **첫 프레임부터 최종 자리**에 그립니다([SearchScaffold] · [ImeHold]).
 *
 * 그래서 여기서는 화면을 실제로 그려, 키보드가 오르는 여러 프레임(`0 → 기억한 높이`)에서
 * 아이콘 줄의 **Y 좌표·아래 위치·버튼 크기가 0px 도 달라지지 않는지** 못 박아 둡니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RailImeHoldLayoutTest {

    private companion object {
        const val SEARCH_ROW_TAG = "searchRow"
    }

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /** 지난번에 확인해 기억해 둔 키보드 높이(px). 약 300dp — 흔한 키보드 높이. */
    private val cached = 900

    private val specs = (0 until 7).map { index ->
        SearchButtonSpec(
            id = "button$index",
            label = "버튼 $index",
            color = Color(0xFFD84315),
            letter = ('A' + index).toString()
        )
    }

    /** 그려 둔 화면에서 바꿔 볼 수 있는 값들. */
    private class Scene(
        val ime: MutableState<Int>,
        val cached: MutableState<Int>,
        val reached: MutableState<Boolean>
    )

    /** 검색 화면과 같은 배치를 그리고, 키보드 높이·기억값·고정 해제 여부를 바꿀 수 있는 상태를 돌려줍니다. */
    private fun showScene(cachedExtraImePx: Int = cached, reachedTarget: Boolean = false): Scene {
        val scene = Scene(
            ime = mutableStateOf(0),
            cached = mutableStateOf(cachedExtraImePx),
            reached = mutableStateOf(reachedTarget)
        )
        val holder = scene
        composeRule.setContent {
            val s = holder
            KskTheme {
                SearchScaffold(
                    railSpecs = specs,
                    imeExtraPx = s.ime.value,
                    holdPadPx = ImeHold.holdPadPx(s.ime.value, s.cached.value, s.reached.value),
                    results = {},
                    searchRow = { Box(Modifier.fillMaxWidth().height(46.dp).testTag(SEARCH_ROW_TAG)) }
                )
            }
        }
        composeRule.waitForIdle()
        return scene
    }

    /**
     * 그려진 아이콘 줄의 위치 — 첫 버튼의 위쪽(px), 마지막 버튼의 아래쪽(px), 줄 전체 높이(px).
     * 버튼은 각각 누를 수 있는(clickable) 노드라, 줄에 놓인 순서대로 정렬해 잽니다.
     */
    private fun railBounds(): Triple<Int, Int, Int> {
        val nodes = composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue("아이콘 줄 버튼이 그려지지 않았습니다", nodes.size == specs.size)
        val tops = nodes.map { it.boundsInRoot.top }.sorted()
        val bottoms = nodes.map { it.boundsInRoot.bottom }.sorted()
        return Triple(
            tops.first().roundToInt(),
            bottoms.last().roundToInt(),
            (bottoms.last() - tops.first()).roundToInt()
        )
    }

    /** 키보드 높이를 [extraImePx] 로 바꿔 다시 그리고, 그때의 아이콘 줄 위치를 잽니다. */
    private fun Scene.at(extraImePx: Int): Triple<Int, Int, Int> {
        ime.value = extraImePx
        composeRule.waitForIdle()
        return railBounds()
    }

    /** 맨 아래 검색창의 위쪽 좌표(px). */
    private fun searchRowTop(): Int =
        composeRule.onNodeWithTag(SEARCH_ROW_TAG).fetchSemanticsNode().boundsInRoot.top.roundToInt()

    /**
     * v1.2.14(성국님 "아직도 깜빡임이 고쳐지지 않았어"): 키보드가 올라오는 동안 아이콘 줄만 위에 떠 있고
     * 검색창이 맨 아래에서 위로 기어 올라오면 화면 하단이 흔들려 보입니다.
     * 이제 비워 둘 여백을 Column 전체에 넣어 **검색창도 첫 프레임부터 최종 자리**에 있습니다.
     */
    @Test
    fun `키보드가 오르는 모든 프레임에서 검색창도 1px 움직이지 않는다`() {
        val scene = showScene()
        val first = searchRowTop()
        // 다 올라온 뒤(고정 해제)의 자리도 같아야 합니다.
        val frames = listOf(0, 1, 60, 300, 450, 750, cached - 1, cached)
        for (current in frames) {
            scene.ime.value = current
            composeRule.waitForIdle()
            assertEquals(
                "currentExtraImePx=$current 에서 검색창이 움직였습니다(첫 프레임 ${first}px → ${searchRowTop()}px)",
                first,
                searchRowTop()
            )
        }
        // 고정을 풀어도(키보드 높이 = 기억한 높이) 같은 자리입니다.
        scene.reached.value = true
        composeRule.waitForIdle()
        assertEquals("고정을 푼 뒤 검색창이 움직였습니다", first, searchRowTop())
        println("v1.2.14 searchRow top=$first (고정 해제 후에도 같음)")
    }

    @Test
    fun `키보드가 오르는 모든 프레임에서 아이콘 줄의 자리와 크기가 0px 같다`() {
        val scene = showScene()
        // 첫 프레임(currentExtraImePx = 0)부터 다 올라온 프레임(cached)까지.
        val frames = listOf(0, 1, 60, 300, 450, 750, cached - 1, cached)
        val first = scene.at(0)
        println("v1.2.11 rail bounds(ime=0): top=${first.first} bottom=${first.second} height=${first.third}")
        for (current in frames) {
            val bounds = scene.at(current)
            println("v1.2.11 rail bounds(ime=$current): top=${bounds.first} bottom=${bounds.second} height=${bounds.third}")
            assertEquals(
                "currentExtraImePx=$current 에서 아이콘 줄 위쪽이 움직였습니다(첫 프레임 ${first.first}px → ${bounds.first}px)",
                first.first,
                bounds.first
            )
            assertEquals(
                "currentExtraImePx=$current 에서 아이콘 줄 아래쪽이 움직였습니다",
                first.second,
                bounds.second
            )
            assertEquals(
                "currentExtraImePx=$current 에서 아이콘 크기·간격이 바뀌었습니다",
                first.third,
                bounds.third
            )
        }
    }

    @Test
    fun `첫 프레임부터 키보드가 다 올라온 자리에 아이콘이 있다`() {
        val scene = showScene()
        // 고정 없이(예전처럼) 그리면 첫 프레임에는 아이콘 줄이 검색창 바로 위(화면 아래)에 있습니다.
        scene.cached.value = ImeHold.UNKNOWN_PX
        val atBottom = scene.at(0)

        // 기억한 키보드 높이만큼 아래를 미리 비우면, 첫 프레임부터 그만큼 위(=최종 자리)에 있습니다.
        scene.cached.value = cached
        val firstFrame = scene.at(0)
        assertEquals(
            "첫 프레임이 최종 자리에서 ${firstFrame.first - (atBottom.first - cached)}px 벗어났습니다",
            atBottom.first - cached,
            firstFrame.first
        )
        assertEquals("아이콘 크기는 그대로여야 합니다", atBottom.third, firstFrame.third)
        println("v1.2.11 no-hold top=${atBottom.first} · first frame top=${firstFrame.first} · diff=${atBottom.first - firstFrame.first}px (cached=$cached)")
        assertTrue("기억한 키보드 높이는 화면 아래에 비워 둘 만큼이어야 합니다", cached > 0)
    }

    @Test
    fun `키보드를 내리면 아이콘 줄이 검색창 바로 위로 내려온다`() {
        // 다 올라온 뒤에는 고정이 풀려, 지금 키보드 높이를 그대로 따라갑니다.
        val scene = showScene(reachedTarget = false)
        val up = scene.at(cached)
        scene.reached.value = true
        val down = scene.at(0)
        assertEquals(
            "키보드를 내렸는데 아이콘 줄이 키보드 높이만큼 내려오지 않았습니다",
            cached,
            down.first - up.first
        )
        assertEquals("내려온 자리는 검색창 바로 위입니다", up.second, down.second - cached)
    }

    @Test
    fun `아이콘 줄은 검색창 자리를 침범하지 않고 화면 안에 들어온다`() {
        val scene = showScene()
        val bounds = scene.at(0)
        // 411×891dp 화면, 아래 46dp 검색창.
        val screenHeightPx = 891 * 3
        val rowPx = 46 * 3
        assertTrue("아이콘 줄이 검색창 자리를 침범했습니다", bounds.second <= screenHeightPx - rowPx)
        assertTrue("아이콘 줄이 화면 위로 넘쳤습니다", bounds.first >= 0)
        // 버튬 36dp · 간격 7dp × 7칸 = 294dp.
        assertEquals("일곱 개는 36dp 로 그려집니다", 294 * 3, bounds.third)
    }
}
