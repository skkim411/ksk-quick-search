package com.ksk.quicksearch.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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

/**
 * v1.2.12(성국님 지적): "열 때마다 검색창 초기화해서 그런지 깜빡임이 있는데 이것은 해결할 수 없을까?"
 *
 *  - 원인: 비우기를 `LaunchedEffect(clearTick)` 에 맡기면 효과가 **첫 프레임(첫 재구성) 뒤**에 돌아,
 *    이전 검색어·결과가 그려진 프레임이 한 번 더 생겼습니다 → 깜빡임.
 *  - 수정: [rememberReopenCleared] 가 **컴포지션 중에** 바로 알려 주고, 검색 화면이 그 자리에서 비웁니다.
 *
 * 이 테스트는 **재구성마다 화면에 그려진 검색어를 기록**해, 다시 열린 뒤 첫 재구성부터 이미 비어 있는지 봅니다.
 * 예전 방식(대조군)은 첫 재구성에서 이전 검색어가 그대로 그려집니다 — 그것이 성국님이 보신 깜빡임입니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReopenClearTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val query = "가나다라"
    private val result = "결과 3건"

    /** 검색 화면(SearchRoute)과 같은 방식으로 [clearTick] 을 처리하는 최소 화면. */
    @Composable
    private fun Harness(clearTick: Int, legacyEffect: Boolean, onDrawn: (String) -> Unit) {
        var text by remember { mutableStateOf(query) }
        var results by remember { mutableStateOf(result) }
        if (!legacyEffect && rememberReopenCleared(clearTick)) {
            text = ""
            results = ""
        }
        if (legacyEffect) {
            LaunchedEffect(clearTick) {
                if (clearTick > 0) {
                    text = ""
                    results = ""
                }
            }
        }
        onDrawn(text)
        Column {
            Text(text)
            Text(results)
        }
    }

    private fun exists(text: String): Boolean =
        composeRule.onAllNodesWithText(text, substring = false).fetchSemanticsNodes().isNotEmpty()

    /** 다시 연 뒤 **첫 재구성에서 그려진 값**. */
    private fun firstDrawnAfterReopen(legacyEffect: Boolean): Pair<String, List<String>> {
        var tick by mutableStateOf(0)
        val drawn = ArrayList<String>()
        composeRule.setContent {
            KskTheme { Harness(clearTick = tick, legacyEffect = legacyEffect) { drawn.add(it) } }
        }
        composeRule.waitForIdle()
        assertTrue("처음에는 검색어가 보여야 합니다", exists(query))
        val before = drawn.size
        assertTrue("처음 구성이 기록되지 않았습니다", before > 0)

        tick = 1
        composeRule.waitForIdle()

        val after = drawn.drop(before)
        assertTrue("다시 연 뒤 재구성이 없었습니다", after.isNotEmpty())
        return after.first() to after
    }

    @Test
    fun `다시 열린 첫 재구성부터 검색어와 결과가 비어 있다`() {
        val (first, all) = firstDrawnAfterReopen(legacyEffect = false)
        assertEquals("검색어가 첫 재구성에 비워지지 않았습니다(기록: $all)", "", first)
        assertTrue("이전 검색어가 화면에 남아 있습니다", !exists(query))
        assertTrue("이전 결과가 화면에 남아 있습니다", !exists(result))
    }

    /** 대조군: v1.2.11 방식은 첫 재구성에서 이전 검색어가 한 번 더 그려집니다(깜빡임의 정체). */
    @Test
    fun `예전 LaunchedEffect 방식은 첫 재구성에 이전 검색어가 남는다`() {
        val (first, all) = firstDrawnAfterReopen(legacyEffect = true)
        assertEquals(
            "예전 방식은 첫 재구성에 이전 검색어가 남아 깜빡입니다(기록: $all)",
            query,
            first
        )
    }

    // ── v1.2.13: 복귀 때 아이콘 줄이 맨 아래에서 키보드 높이만큼 점프하던 깜빡임 ──────────────
    //  성국님: "그리고 실행 시 깜빡임도 계속되는데 왜일까?"
    //  이전 세션에서 imeReachedTarget = true 로 남아 있는데, 복귀 첫 프레임은 키보드가 아직 안 올라와
    //  currentExtraImePx = 0 → holdPadPx = 0 (아이콘 줄이 화면 맨 아래). 그 뒤 LaunchedEffect 가
    //  imeReachedTarget 을 내리면 다음 프레임에 키보드 높이만큼 위로 점프했습니다.

    private val cachedImePx = 900

    /** 검색 화면이 [clearTick] 과 키보드 고정을 처리하는 방식만 그대로 옮긴 최소 화면. */
    @Composable
    private fun ImeHarness(
        reopenTick: Int,
        currentImePx: Int,
        legacyEffect: Boolean,
        onHold: (Int) -> Unit
    ) {
        // 이전 세션에서는 키보드가 다 올라와 true 였던 상태로 시작합니다.
        var imeReachedTarget by remember { mutableStateOf(true) }
        if (!legacyEffect && rememberReopenCleared(reopenTick)) {
            imeReachedTarget = false
        }
        if (legacyEffect) {
            LaunchedEffect(reopenTick) {
                if (reopenTick > 0) imeReachedTarget = false
            }
        }
        val hold = ImeHold.holdPadPx(currentImePx, cachedImePx, imeReachedTarget)
        onHold(hold)
        Text("hold $hold")
    }

    /** 백그라운드에서 돌아온 뒤 **재구성마다 그려진 holdPadPx** 기록. */
    private fun holdsAfterReopen(legacyEffect: Boolean): List<Int> {
        var tick by mutableStateOf(0)
        var keyboardUp by mutableStateOf(true)
        val holds = ArrayList<Int>()
        composeRule.setContent {
            KskTheme {
                ImeHarness(
                    reopenTick = tick,
                    currentImePx = if (keyboardUp) cachedImePx else 0,
                    legacyEffect = legacyEffect
                ) { holds.add(it) }
            }
        }
        composeRule.waitForIdle()
        val before = holds.size
        assertTrue("처음 구성이 기록되지 않았습니다", before > 0)

        // 돌아온 첫 프레임: 키보드는 아직 안 올라왔고, clearTick 이 올라갑니다.
        keyboardUp = false
        tick = 1
        composeRule.waitForIdle()

        val after = holds.drop(before)
        assertTrue("복귀 뒤 재구성이 없습니다", after.isNotEmpty())
        return after
    }

    @Test
    fun `복귀 첫 재구성부터 키보드 높이를 붙잡아 아이콘 줄이 맨 아래로 떨어지지 않는다`() {
        val holds = holdsAfterReopen(legacyEffect = false)
        assertEquals(
            "복귀 첫 재구성에 아이콘 줄이 맨 아래(holdPadPx=0)로 떨어졌습니다(기록: $holds)",
            cachedImePx,
            holds.first()
        )
        assertTrue(
            "복귀 뒤 아이콘 줄이 제자리에 고정되지 않았습니다(기록: $holds)",
            holds.all { it == cachedImePx }
        )
    }

    /** 대조군: v1.2.12 방식은 첫 재구성 holdPadPx 가 0 이었다가 다음 재구성에 키보드 높이만큼 점프합니다. */
    @Test
    fun `예전 방식은 복귀 첫 재구성에 아이콘 줄이 맨 아래였다가 점프한다`() {
        val holds = holdsAfterReopen(legacyEffect = true)
        assertEquals("대조군은 첫 재구성에 holdPadPx 가 0 이어야 합니다(기록: $holds)", 0, holds.first())
        assertTrue("대조군은 다음 재구성에 키보드 높이로 점프해야 합니다(기록: $holds)", holds.drop(1).contains(cachedImePx))
    }
}
