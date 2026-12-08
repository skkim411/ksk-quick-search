package com.ksk.quicksearch.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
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
 * v1.2.18(성국님 지시): "검색창도 키보드가 펼쳐진 상태를 기준으로 위치해줘. 깜빡임을 보다 보니
 * 검색창이 최하단에서 올라오는게 보여서 그런 이유도 있는거 같아"
 *
 * 그래서 확인하는 것:
 *  1. 저장된 키보드 높이(`savedImePx = 900`)가 있으면, 키보드가 `0 → 120 → 450 → 900` 으로 올라오는
 *     **모든 프레임**에서 검색창([SEARCH_ROW_TAG])의 위쪽 좌표와 아이콘 줄([SearchButtonRail])의
 *     위쪽 좌표가 **0px 도 움직이지 않는다**(첫 프레임부터 최종 자리).
 *  2. 저장 값이 없으면(최초 실행) 예전처럼 검색창이 키보드를 그대로 따라 올라간다(붙잡지 않음).
 *  3. 키보드가 저장 값의 85%까지 올라와 조용해지면 붙잡아 둔 것을 풀어, 다시 키보드를 따라간다.
 *  4. 풀 때 실제 키보드 높이가 저장 값과 다르면 새 값으로 저장한다.
 *  5. 키보드가 아예 안 떠도(하드웨어 키보드 등) 안전 시간이 지나면 비워 둔 자리를 풀어 준다.
 *
 * 대기 시간(180ms · 1500ms)은 상수로 고정돼 있고, 테스트는 `imeSettleMs` · `imeTimeoutMs` 로
 * 기다리지 않고 같은 판단만 확인합니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchImeHoldLayoutTest {

    private companion object {
        const val SEARCH_ROW_TAG = "searchRow"
        const val ROW_HEIGHT_DP = 46
        const val SAVED_IME_PX = 900
        const val SCREEN_HEIGHT_DP = 891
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
        screenHeightDp = SCREEN_HEIGHT_DP
    )

    private val density: Float
        get() = composeRule.activity.resources.displayMetrics.density

    private fun px(dp: Int): Int = (dp * density).roundToInt()

    @Before
    fun setUp() {
        Prefs.forgetRailAnchor(composeRule.activity)
    }

    /** 화면 하나를 그립니다. 돌려주는 상태로 키보드 높이를 바꿀 수 있습니다. */
    private fun showScene(
        savedImePx: Int,
        imeSettleMs: Long = 180L,
        imeTimeoutMs: Long = 1_000_000_000L
    ): MutableState<Int> {
        val ime = mutableStateOf(0)
        val holdResetTick = mutableIntStateOf(0)
        composeRule.setContent {
            KskTheme {
                SearchScaffold(
                    railSpecs = specs,
                    imeExtraPx = ime.value,
                    // 아이콘 줄도 고정된 상태(두 번째 실행부터)를 기준으로 함께 봅니다.
                    railAnchor = RailAnchorState(topPx = px(120), availDp = 545, key = restKey),
                    railRestKey = restKey,
                    savedImePx = savedImePx,
                    imeHoldResetTick = holdResetTick.value,
                    railSettleMs = 0,
                    imeSettleMs = imeSettleMs,
                    imeTimeoutMs = imeTimeoutMs,
                    results = {},
                    searchRow = {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(ROW_HEIGHT_DP.dp)
                                .testTag(SEARCH_ROW_TAG)
                        )
                    }
                )
            }
        }
        composeRule.waitForIdle()
        return ime
    }

    /** 아이콘 줄에서 가장 위에 있는 버튼의 위쪽 좌표(px). */
    private fun railTop(): Int {
        val nodes = composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertEquals("아이콘 줄 버튼이 모두 그려져야 합니다", specs.size, nodes.size)
        return nodes.map { it.boundsInRoot.top }.minOf { it }.roundToInt()
    }

    /** 맨 아래 검색창의 위쪽 좌표(px). */
    private fun searchRowTop(): Int =
        composeRule.onNodeWithTag(SEARCH_ROW_TAG).fetchSemanticsNode().boundsInRoot.top.roundToInt()

    private fun MutableState<Int>.at(extraImePx: Int): Pair<Int, Int> {
        value = extraImePx
        composeRule.waitForIdle()
        return searchRowTop() to railTop()
    }

    @Test
    fun `저장된 키보드 높이가 있으면 0에서 900까지 모든 프레임에서 검색창과 아이콘 줄이 0px 고정된다`() {
        val ime = showScene(savedImePx = SAVED_IME_PX)
        val first = searchRowTop() to railTop()
        println("v1.2.18 first frame searchRow=${first.first} rail=${first.second}")

        // 첫 프레임(키보드 0)부터 이미 최종 자리 — 화면 아래를 900px 미리 비워 둡니다.
        val screenBottom = composeRule.activity.resources.displayMetrics.heightPixels
        assertTrue(
            "첫 프레임 검색창이 최하단에 있습니다(top=${first.first}, 화면아래=$screenBottom)",
            first.first <= screenBottom - SAVED_IME_PX
        )

        for (frame in listOf(0, 120, 450, SAVED_IME_PX)) {
            val bounds = ime.at(frame)
            println("v1.2.18 ime=$frame searchRow=${bounds.first} rail=${bounds.second}")
            assertEquals(
                "ime=$frame 에서 검색창이 움직였습니다(첫 프레임 ${first.first} → ${bounds.first})",
                first.first,
                bounds.first
            )
            assertEquals(
                "ime=$frame 에서 아이콘 줄이 움직였습니다(첫 프레임 ${first.second} → ${bounds.second})",
                first.second,
                bounds.second
            )
        }
    }

    @Test
    fun `저장된 값이 없으면 키보드가 다 올라온 높이를 재서 저장한다`() {
        val ime = showScene(savedImePx = 0, imeSettleMs = 0L)
        ime.at(SAVED_IME_PX)
        assertEquals(
            "다음에 켜는 첫 프레임부터 최종 자리에 두려면 키보드 높이를 저장해야 합니다",
            SAVED_IME_PX,
            Prefs.savedImePx(composeRule.activity, SCREEN_HEIGHT_DP)
        )
    }

    @Test
    fun `저장된 값이 없으면 검색창은 예전처럼 키보드를 따라 올라간다`() {
        val ime = showScene(savedImePx = 0)
        val atRest = searchRowTop()
        for (frame in listOf(120, 450, SAVED_IME_PX)) {
            val actual = ime.at(frame).first
            assertTrue(
                "ime=$frame 에서 검색창이 키보드를 따라가지 않았습니다(기대 ${atRest - frame} · 실제 $actual)",
                abs(actual - (atRest - frame)) <= 1
            )
        }
    }

    @Test
    fun `키보드가 85퍼센트에 못 미치는 중간 높이에서는 붙잡아 둔 것을 풀지 않는다`() {
        val ime = showScene(savedImePx = SAVED_IME_PX)
        val held = searchRowTop()
        // 700px 은 85%(765px) 에 못 미칩니다 — 중간 높이에서 멈춰도 검색창은 최종 자리 그대로입니다.
        assertEquals("중간 높이에서 검색창이 내려갔습니다", held, ime.at(700).first)
    }

    @Test
    fun `키보드가 다 펼쳐지면 붙잡아 둔 것을 풀고 그 뒤로는 키보드를 따라간다`() {
        val ime = showScene(savedImePx = SAVED_IME_PX, imeSettleMs = 0L)
        val held = ime.at(SAVED_IME_PX).first

        // 붙잡아 두기를 풀었는지 — 키보드가 내려가면 검색창도 함께 내려와야 합니다.
        val lowered = ime.at(0).first
        assertEquals(
            "붙잡아 둔 것을 풀지 않았습니다(최종 자리 $held → $lowered)",
            SAVED_IME_PX,
            lowered - held
        )
    }

    @Test
    fun `풀 때 실제 키보드 높이가 저장 값과 다르면 새 값으로 저장한다`() {
        val ime = showScene(savedImePx = SAVED_IME_PX, imeSettleMs = 0L)
        ime.at(1000)
        assertEquals(
            "새 키보드 높이가 저장되지 않았습니다",
            1000,
            Prefs.savedImePx(composeRule.activity, SCREEN_HEIGHT_DP)
        )
    }

    @Test
    fun `키보드가 아예 안 떠도 안전 시간이 지나면 비워 둔 자리를 풀어 준다`() {
        val ime = showScene(savedImePx = SAVED_IME_PX, imeTimeoutMs = 0L)
        val bottom = ime.at(0).first
        // 붙잡아 두기를 풀었으므로 키보드가 없으면 검색창은 화면 맨 아래(최하단)에 있습니다.
        val screenBottom = composeRule.activity.resources.displayMetrics.heightPixels
        assertTrue(
            "안전 시간이 지났는데도 자리를 비워 둔 채입니다(top=$bottom, 화면아래=$screenBottom)",
            bottom >= screenBottom - px(ROW_HEIGHT_DP) - px(4)
        )

        // 저장 값은 그대로 둡니다(키보드가 안 떴으므로 갱신하지 않음).
        assertEquals(0, Prefs.savedImePx(composeRule.activity, SCREEN_HEIGHT_DP))
    }
}
