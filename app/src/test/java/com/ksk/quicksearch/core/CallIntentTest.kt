package com.ksk.quicksearch.core

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * v1.2.21(성국님 지시: Play 프로텍트/보안 차단 해소 — `CALL_PHONE` 제거) — 전화 인텐트 확인(Robolectric).
 *
 *  - 전화는 `ACTION_DIAL` + `tel:` 로만 엽니다(다이얼 화면에 번호가 채워짐).
 *  - `ACTION_CALL` 은 어디서도 쓰지 않습니다(권한 요청 없음).
 *  - 번호에서 하이픈·공백은 떼고 숫자만 URI 에 넣습니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CallIntentTest {

    private val context: Application
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `다이얼 인텐트는 ACTION_DIAL 과 tel 주소를 쓴다`() {
        val intent = PhoneDial.dialIntent("010-1234-5678")
        assertNotNull(intent)
        assertEquals(Intent.ACTION_DIAL, intent!!.action)
        assertEquals("tel:01012345678", intent.dataString)
    }

    @Test
    fun `짧은 번호도 그대로 다이얼 인텐트가 된다`() {
        val intent = PhoneDial.dialIntent("119")
        assertEquals(Intent.ACTION_DIAL, intent!!.action)
        assertEquals("tel:119", intent.dataString)
    }

    @Test
    fun `번호가 없으면 인텐트를 만들지 않는다`() {
        assertNull(PhoneDial.dialIntent(""))
        assertNull(PhoneDial.dialIntent("번호없음"))
    }

    @Test
    fun `Openers 는 ACTION_DIAL 로 다이얼 화면을 연다`() {
        assertTrue(Openers.dial(context, "010-1234-5678"))

        val started = shadowOf(context).nextStartedActivity
        assertNotNull("다이얼 인텐트가 떠야 합니다", started)
        assertEquals(Intent.ACTION_DIAL, started.action)
        assertEquals("tel:01012345678", started.dataString)
    }

    @Test
    fun `발신 인텐트는 어디서도 쓰지 않는다`() {
        assertTrue(Openers.dial(context, "119"))
        val started = shadowOf(context).nextStartedActivity
        assertNotNull(started)
        assertTrue(
            "ACTION_CALL 은 CALL_PHONE 권한이 필요해 쓰지 않습니다",
            Intent.ACTION_CALL != started.action
        )
    }
}
