package com.ksk.quicksearch.core

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.2.14: 검색 화면이 **그려지기 전에** 설정·키보드 높이를 동기로 읽어 두는지 확인합니다.
 *
 * 성국님 증상: "아직도 깜빡임이 고쳐지지 않았어". 콜드 스타트에서 설정을 읽기 전 첫 프레임들에는
 * 버튼 줄이 비었다가 나타나고(팝인), 기억한 키보드 높이를 모른 채 그려 아이콘 줄이 아래에서
 * 위로 올라왔습니다. `SearchActivity.onCreate` 가 `setContent` 전에 이 두 값을 읽습니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PrefsPrimeTest {

    private val context: Application = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        Prefs.forgetImeBottomPx()
        context.getSharedPreferences("ksk_ime", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `그리기 전에 설정을 미리 읽어 두고 첫 프레임부터 쓸 수 있다`() {
        // 새 프로세스처럼 아직 읽은 적이 없는 상태에서, 화면을 그리기 전에 부르는 것과 같습니다.
        assertTrue("설정을 미리 읽지 못했습니다", Prefs.primeSettingsBlocking(context))
        assertNotNull("첫 프레임에 쓸 설정이 준비되지 않았습니다", Prefs.cached())
    }

    @Test
    fun `기억해 둔 키보드 높이를 그리기 전에 바로 돌려준다`() {
        Prefs.forgetImeBottomPx()
        Prefs.saveImeBottomPx(context, 903)
        assertEquals("기억한 키보드 높이(px)", 903, Prefs.primeImeBottomPx(context))
    }
}
