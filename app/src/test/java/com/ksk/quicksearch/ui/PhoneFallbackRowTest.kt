package com.ksk.quicksearch.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.PhoneDial
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.data.Section
import com.ksk.quicksearch.search.SearchOutcome
import com.ksk.quicksearch.ui.theme.BgColor
import com.ksk.quicksearch.ui.theme.KskTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v1.2.20(성국님 지시 "숫자만 입력 시 연락처 없어도 바로 자동 전화 걸기") — 결과 목록의 폴백 행 화면 확인.
 *
 *  - 제목은 입력한 번호, 보조 설명은 `입력한 번호로 전화 걸기`.
 *  - 오른쪽에는 **전화 버튼만** 달립니다(문자·카톡 없음).
 *  - 줄을 눌러도, 오른쪽 전화 버튼을 눌러도 같은 번호로 다이얼 화면을 여는 동작(onOpen/onCall)이 불립니다.
 *    (v1.2.21: `CALL_PHONE` 권한 없이 `ACTION_DIAL` 로만 엽니다.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhoneFallbackRowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val fallback: Hit = PhoneDial.fallbackHit("01012345678", contactResults = 0)!!

    private var opened: Hit? = null
    private var called: Hit? = null

    private fun render(hit: Hit) {
        val outcome = SearchOutcome(
            query = "01012345678",
            sections = listOf(Section(Kind.CONTACT, "연락처", listOf(hit), 1)),
            full = mapOf(Kind.CONTACT to listOf(hit)),
            elapsedMs = 1L,
            engine = "메모리",
            phoneDigits = null
        )
        composeRule.setContent {
            KskTheme {
                ResultList(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BgColor),
                    outcome = outcome,
                    onOpen = { opened = it },
                    onCall = { called = it },
                    onSms = {},
                    onKakao = {},
                    onSeeAll = {}
                )
            }
        }
    }

    @Test
    fun `입력한 번호와 안내 문구가 연락처 섹션에 보인다`() {
        render(fallback)

        composeRule.onNodeWithText("연락처").assertExists()
        composeRule.onNodeWithText("01012345678").assertExists()
        composeRule.onNodeWithText("입력한 번호로 전화 걸기").assertExists()
    }

    @Test
    fun `오른쪽에는 전화 버튼만 있고 문자와 카톡 버튼은 없다`() {
        render(fallback)

        composeRule.onNodeWithContentDescription("전화 걸기").assertExists()
        composeRule.onAllNodesWithContentDescription("문자 보내기").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("카카오톡 열기").assertCountEquals(0)
    }

    @Test
    fun `줄을 누르면 그 번호로 바로 거는 동작이 불린다`() {
        render(fallback)

        composeRule.onNodeWithText("01012345678").performClick()

        assertEquals(fallback, opened)
    }

    @Test
    fun `오른쪽 전화 버튼을 눌러도 같은 동작이 불린다`() {
        render(fallback)

        composeRule.onNodeWithContentDescription("전화 걸기").performClick()

        assertEquals(fallback, called)
    }
}
