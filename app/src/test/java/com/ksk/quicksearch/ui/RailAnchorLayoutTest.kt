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
import com.ksk.quicksearch.core.Prefs
import com.ksk.quicksearch.core.Prefs.RailAnchorState
import com.ksk.quicksearch.core.RailAnchor
import com.ksk.quicksearch.ui.theme.KskTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * v1.2.17(성국님 확정안 — 상단 기준 절대 Y좌표 고정): 아이콘 줄의 자리를 실제 배치로 확인합니다.
 *
 * 성국님 지시: "앱 최초 실행 시 크롬 아이콘을 상단 기준으로 고정해서 열고 이 때 아이콘의 최하단 위치를
 * 검색창 바로 위로 확인하고 다음 열 때는 키보드와 검색창 위치와 상관없이 최초 확인된 위치에 고정해서
 * 아이콘이 열리게 하는 것은 어때?"
 *
 * 그래서 확인하는 것:
 *  1. 저장된 좌표가 있으면 키보드가 `0 → 900 → 0` 으로 오르내려도 **위·아래·높이가 0px 도 같다**.
 *  2. 저장된 좌표가 있으면 **첫 프레임부터** 그 자리에 있다(키보드가 없어도 그 자리).
 *  3. 저장된 좌표가 없으면(최초 실행) **화면 맨 위(8dp)** 에 그려지고 이번 화면에서는 움직이지 않는다.
 *     키보드가 다 올라와 자리가 잡히면 그때 잰 값(줄의 최하단 = 검색창 바로 위)이 저장된다.
 *  4. 검색창은 예전처럼 키보드를 그대로 따라 올라간다(아이콘 줄과 무관).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RailAnchorLayoutTest {

    private companion object {
        const val SEARCH_ROW_TAG = "searchRow"
        const val ROW_HEIGHT_DP = 46
        const val CACHED_IME_PX = 900
    }

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val specs = (0 until 7).map { index ->
        SearchButtonSpec(
            id = "button$index",
            label = "버튼 $index",
            color = Color(0xFFD84315),
            letter = ('A' + index).toString()
        )
    }

    private val restKey = RailAnchor.key(
        count = 7,
        spacerCount = 0,
        screenHeightDp = 891
    )

    private val density: Float
        get() = composeRule.activity.resources.displayMetrics.density

    private fun px(dp: Int): Int = (dp * density).roundToInt()

    @Before
    fun setUp() {
        // 최초 실행 상태에서 시작합니다(앞선 테스트가 저장해 둔 값 제거).
        Prefs.forgetRailAnchor(composeRule.activity)
    }

    /** 그려 둔 화면에서 키보드 높이를 바꿀 수 있는 상태. */
    private fun showScene(anchor: RailAnchorState?): MutableState<Int> {
        val ime = mutableStateOf(0)
        composeRule.setContent {
            KskTheme {
                SearchScaffold(
                    railSpecs = specs,
                    imeExtraPx = ime.value,
                    railAnchor = anchor,
                    railRestKey = restKey,
                    // 테스트에서는 180ms 를 기다리지 않고 바로 잽니다(대기 시간 자체는 상수로 고정).
                    railSettleMs = 0,
                    results = {},
                    searchRow = { Box(Modifier.fillMaxWidth().height(ROW_HEIGHT_DP.dp).testTag(SEARCH_ROW_TAG)) }
                )
            }
        }
        composeRule.waitForIdle()
        return ime
    }

    /**
     * 그려진 아이콘 줄의 위치 — 첫 버튼의 위쪽(px), 마지막 버튼의 아래쪽(px), 줄 전체 높이(px).
     * 버튼은 각각 누를 수 있는(clickable) 노드라, 줄에 놓인 순서대로 정렬해 잽니다.
     */
    private fun railBounds(): Triple<Int, Int, Int> {
        val nodes = composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertEquals("아이콘 줄 버튼이 모두 그려져야 합니다", specs.size, nodes.size)
        val tops = nodes.map { it.boundsInRoot.top }.sorted()
        val bottoms = nodes.map { it.boundsInRoot.bottom }.sorted()
        return Triple(
            tops.first().roundToInt(),
            bottoms.last().roundToInt(),
            (bottoms.last() - tops.first()).roundToInt()
        )
    }

    private fun MutableState<Int>.at(extraImePx: Int): Triple<Int, Int, Int> {
        value = extraImePx
        composeRule.waitForIdle()
        return railBounds()
    }

    /** 맨 아래 검색창의 위쪽 좌표(px). */
    private fun searchRowTop(): Int =
        composeRule.onNodeWithTag(SEARCH_ROW_TAG).fetchSemanticsNode().boundsInRoot.top.roundToInt()

    @Test
    fun `저장된 좌표가 있으면 키보드가 오르내려도 위 아래 높이가 0px 같다`() {
        val saved = RailAnchorState(topPx = 700, availDp = 545, key = restKey)
        val ime = showScene(saved)

        val first = railBounds()
        for (frame in listOf(1, 120, 300, 600, CACHED_IME_PX, 0)) {
            val bounds = ime.at(frame)
            println("v1.2.17 ime=$frame rail top=${bounds.first} bottom=${bounds.second} height=${bounds.third}")
            assertEquals("ime=$frame 에서 아이콘 줄 위쪽이 움직였습니다", first.first, bounds.first)
            assertEquals("ime=$frame 에서 아이콘 줄 아래쪽이 움직였습니다", first.second, bounds.second)
            assertEquals("ime=$frame 에서 아이콘 크기·간격이 바뀌었습니다", first.third, bounds.third)
        }
        assertEquals("높이는 일곱 개 36dp 기준입니다", px(294), first.third)
    }

    @Test
    fun `저장된 좌표가 있으면 첫 프레임부터 그 자리에 있다`() {
        val saved = RailAnchorState(topPx = 700, availDp = 545, key = restKey)
        val ime = showScene(saved)
        // 키보드가 아직 없어도(첫 프레임) 저장한 절대 좌표 그대로입니다.
        val first = railBounds()
        println("v1.2.17 first frame rail top=${first.first} (저장값 ${saved.topPx})")
        assertTrue(
            "첫 프레임이 저장한 좌표에서 벗어났습니다(top=${first.first} · 저장=${saved.topPx})",
            abs(first.first - saved.topPx) <= px(1)
        )
        // 키보드가 올라와도 그대로입니다.
        assertEquals(saved.topPx, ime.at(CACHED_IME_PX).first)
    }

    @Test
    fun `최초 실행에는 화면 맨 위 8dp 에 고정되고 이번 화면은 움직이지 않는다`() {
        val ime = showScene(anchor = null)
        val first = railBounds()
        println("v1.2.17 first run rail top=${first.first} (기대 ${px(RailAnchor.TOP_PAD_DP)})")
        assertEquals("최초 실행은 화면 맨 위(8dp)에서 시작합니다", px(RailAnchor.TOP_PAD_DP), first.first)

        // 키보드가 올라와도 이번 화면은 저장 전까지 움직이지 않습니다.
        val raised = ime.at(CACHED_IME_PX)
        assertEquals("최초 실행 화면이 키보드를 따라 움직였습니다", first.first, raised.first)
        assertEquals(first.second, raised.second)
        assertEquals(first.third, raised.third)
    }

    @Test
    fun `최초 실행에서 키보드가 자리를 잡으면 줄의 최하단이 검색창 바로 위인 좌표를 저장한다`() {
        val ime = showScene(anchor = null)
        val raised = ime.at(CACHED_IME_PX)
        composeRule.waitForIdle()

        val saved = Prefs.railAnchor(composeRule.activity)
        assertNotNull("키보드가 다 올라왔는데 자리를 저장하지 않았습니다", saved)
        saved!!
        println("v1.2.17 saved top=${saved.topPx} avail=${saved.availDp}dp key=${saved.key}")
        assertEquals("저장한 키는 지금 버튼 구성·화면 높이와 같아야 합니다", restKey, saved.key)

        // 저장한 좌표로 그리면 줄의 최하단 + 아래 여백(8dp)이 검색창 위쪽과 만나야 합니다.
        //  (이번 화면은 아직 위쪽에 그대로 있고, 저장만 해 둔 상태입니다.)
        val gap = searchRowTop() - (saved.topPx + raised.third)
        assertEquals(
            "저장한 좌표로 그리면 줄의 최하단이 검색창 바로 위(8dp)에 와야 합니다(gap=${gap}px)",
            px(RailAnchor.BOTTOM_PAD_DP),
            gap
        )
        assertTrue("저장한 가용 높이는 키보드가 올라온 상태의 공간이어야 합니다", saved.availDp in 1..891)
    }

    @Test
    fun `검색창은 예전처럼 키보드를 그대로 따라 올라간다`() {
        val ime = showScene(RailAnchorState(topPx = 700, availDp = 545, key = restKey))
        val atRest = searchRowTop()
        for (frame in listOf(1, 300, CACHED_IME_PX)) {
            ime.value = frame
            composeRule.waitForIdle()
            val actual = searchRowTop()
            assertTrue(
                "ime=$frame 에서 검색창이 키보드를 따라가지 않았습니다(기대 ${atRest - frame}px · 실제 ${actual}px)",
                abs(actual - (atRest - frame)) <= 1
            )
        }
    }
}
