package com.ksk.quicksearch.core

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.2.17(성국님 확정안 — 상단 기준 절대 Y좌표 고정): 오른쪽 아이콘 줄의 자리를 **한 번 재서 저장하고,
 * 다음부터는 키보드·검색창과 상관없이 그 자리에 그리는** 규칙을 확인합니다.
 *
 *  - 키보드가 열린 상태에서 잰 값으로 줄의 위쪽 좌표를 계산한다(줄의 최하단 = 검색창 바로 위).
 *  - 버튼 구성(버튼 수·빈 공간 수)이나 화면 높이가 달라지면 저장값을 쓰지 않는다([RailAnchor.key]).
 *  - 저장한 값은 앱을 다시 켜도 그대로 남아 있고, 잊으라면 잊는다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RailAnchorTest {

    private val context: Application = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        Prefs.forgetRailAnchor(context)
    }

    @After
    fun tearDown() {
        Prefs.forgetRailAnchor(context)
    }

    @Test
    fun `줄의 최하단이 검색창 바로 위에 오는 위쪽 좌표를 구한다`() {
        // 화면 891dp(xxhdpi = 3배) · 검색창 46dp · 키보드가 다 올라온 상태의 검색창 위 공간이 2000px.
        // 줄 높이 882px(7버튼 294dp) · 아래 여백 24px(8dp) → 위쪽 = 2000 − 24 − 882 = 1094.
        assertEquals(1094, RailAnchor.targetTopPx(boxHeightPx = 2000, railHeightPx = 882, bottomPadPx = 24, minTopPx = 24))
    }

    @Test
    fun `화면이 아주 낮아도 맨 위 여백보다 위로 올라가지 않는다`() {
        assertEquals(
            "위로 넘치면 맨 위 여백에서 멈춥니다",
            24,
            RailAnchor.targetTopPx(boxHeightPx = 300, railHeightPx = 882, bottomPadPx = 24, minTopPx = 24)
        )
    }

    @Test
    fun `버튼 구성이나 화면 높이가 달라지면 다른 키가 된다`() {
        val key = RailAnchor.key(count = 7, spacerCount = 0, screenHeightDp = 891)
        assertEquals(key, RailAnchor.key(count = 7, spacerCount = 0, screenHeightDp = 891))
        assertEquals("버튼이 하나 늘면 다시 잽니다", false, key == RailAnchor.key(8, 0, 891))
        assertEquals("빈 공간이 늘어도 다시 잽니다", false, key == RailAnchor.key(7, 1, 891))
        assertEquals("화면 높이(회전·분할 화면)가 바뀌어도 다시 잽니다", false, key == RailAnchor.key(7, 0, 411))
    }

    @Test
    fun `저장한 적이 없으면 null 이다`() {
        assertNull("최초 실행에는 저장값이 없습니다", Prefs.railAnchor(context))
    }

    @Test
    fun `잰 자리를 저장해 두었다가 다음 실행에서 그대로 쓴다`() {
        val anchor = Prefs.RailAnchorState(topPx = 1094, availDp = 666, key = RailAnchor.key(7, 0, 891))
        Prefs.saveRailAnchor(context, anchor)

        assertEquals(anchor, Prefs.railAnchor(context))
        // 디스크에도 남습니다 — 다음 실행은 이 값을 첫 프레임에 그대로 씁니다.
        val disk = context.getSharedPreferences("ksk_rail", Context.MODE_PRIVATE)
        assertEquals(1094, disk.getInt("rail_top_px", -1))
        assertEquals(666, disk.getInt("rail_avail_dp", -1))
        assertEquals(anchor.key, disk.getString("rail_key", null))
    }

    @Test
    fun `잊으라면 저장값도 지운다`() {
        Prefs.saveRailAnchor(
            context,
            Prefs.RailAnchorState(topPx = 1094, availDp = 666, key = RailAnchor.key(7, 0, 891))
        )
        Prefs.forgetRailAnchor(context)
        assertNull(Prefs.railAnchor(context))
        val disk = context.getSharedPreferences("ksk_rail", Context.MODE_PRIVATE)
        assertEquals(-1, disk.getInt("rail_top_px", -1))
    }
}
