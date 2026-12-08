package com.ksk.quicksearch.core

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.2.14~v1.2.17: 검색 화면이 **그려지기 전에** 설정·아이콘 줄 위치를 동기로 읽어 두는지 확인합니다.
 *
 * 성국님 증상: "아직도 깜빡임이 고쳐지지 않았어". 콜드 스타트에서 설정을 읽기 전 첫 프레임들에는
 * 버튼 줄이 비었다가 나타나고(팝인), 아이콘 줄의 자리를 모른 채 그리면 위에서 아래로 튀었습니다.
 * `SearchActivity.onCreate` 가 `setContent` 전에 이 값들을 읽습니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PrefsPrimeTest {

    private val context: Application = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        Prefs.forgetRailAnchor(context)
    }

    @Test
    fun `그리기 전에 설정을 미리 읽어 두고 첫 프레임부터 쓸 수 있다`() {
        // 새 프로세스처럼 아직 읽은 적이 없는 상태에서, 화면을 그리기 전에 부르는 것과 같습니다.
        assertTrue("설정을 미리 읽지 못했습니다", Prefs.primeSettingsBlocking(context))
        assertNotNull("첫 프레임에 쓸 설정이 준비되지 않았습니다", Prefs.cached())
    }

    @Test
    fun `저장해 둔 아이콘 줄 위치를 그리기 전에 바로 돌려준다`() {
        Prefs.forgetRailAnchor(context)
        assertNull("최초 실행에는 저장값이 없습니다", Prefs.primeRailAnchor(context))

        val anchor = Prefs.RailAnchorState(topPx = 812, availDp = 545, key = RailAnchor.key(7, 0, 891))
        Prefs.saveRailAnchor(context, anchor)
        assertEquals("그리기 전에 바로 쓸 수 있어야 합니다", anchor, Prefs.primeRailAnchor(context))
    }
}
