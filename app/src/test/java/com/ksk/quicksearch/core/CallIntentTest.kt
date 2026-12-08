package com.ksk.quicksearch.core

import android.Manifest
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
 * v1.2.20(성국님 지시 "숫자만 입력 시 연락처 없어도 바로 자동 전화 걸기") — 발신 인텐트 확인(Robolectric).
 *
 *  - `CALL_PHONE` 권한이 있을 때: `ACTION_CALL` + `tel:` 로 **곧바로** 발신 인텐트를 띄웁니다.
 *  - 폴백(권한 거부): `ACTION_DIAL` + `tel:` 로 다이얼 화면만 엽니다.
 *  - 번호에서 하이픈·공백은 떼고 숫자만 URI 에 넣습니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CallIntentTest {

    private val context: Application
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `바로 거는 인텐트는 ACTION_CALL 과 tel 주소를 쓴다`() {
        val intent = PhoneDial.callIntent("010-1234-5678")
        assertNotNull(intent)
        assertEquals(Intent.ACTION_CALL, intent!!.action)
        assertEquals("tel:01012345678", intent.dataString)
    }

    @Test
    fun `다이얼 인텐트는 ACTION_DIAL 을 쓴다`() {
        val intent = PhoneDial.dialIntent("119")
        assertEquals(Intent.ACTION_DIAL, intent!!.action)
        assertEquals("tel:119", intent.dataString)
    }

    @Test
    fun `번호가 없으면 인텐트를 만들지 않는다`() {
        assertNull(PhoneDial.callIntent(""))
        assertNull(PhoneDial.callIntent("번호없음"))
    }

    @Test
    fun `권한이 있으면 바로 발신 인텐트를 띄운다`() {
        shadowOf(context).grantPermissions(Manifest.permission.CALL_PHONE)

        assertTrue(Openers.callDirect(context, "010-1234-5678"))

        val started = shadowOf(context).nextStartedActivity
        assertNotNull("발신 인텐트가 떠야 합니다", started)
        assertEquals(Intent.ACTION_CALL, started.action)
        assertEquals("tel:01012345678", started.dataString)
    }

    @Test
    fun `권한을 거부했을 때의 폴백은 다이얼 화면을 연다`() {
        assertTrue(Openers.dial(context, "010-1234-5678"))

        val started = shadowOf(context).nextStartedActivity
        assertNotNull(started)
        assertEquals(Intent.ACTION_DIAL, started.action)
        assertEquals("tel:01012345678", started.dataString)
    }
}
