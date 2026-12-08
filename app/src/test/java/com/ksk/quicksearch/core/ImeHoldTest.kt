package com.ksk.quicksearch.core

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.2.11: 켤 때 아이콘 줄이 키보드 애니메이션을 따라 밀려 올라오지 않도록 하는 계산과 저장을 확인합니다.
 *
 *  - 키보드가 오르는 모든 프레임에서 **아래를 비워 둔 여백 + 지금 키보드 높이**가 늘 같다(=아이콘 줄이 앉는 자리).
 *  - 다 올라온 뒤에는 지금 높이를 그대로 따라, 키보드를 내리면 함께 내려온다.
 *  - 확인한 높이를 기억해 두었다가 다음에 켤 때 첫 프레임부터 쓴다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ImeHoldTest {

    private val context: Application = ApplicationProvider.getApplicationContext()

    /** xxhdpi 411×891dp 화면에서 흔한 키보드 높이(약 300dp)를 px 로. */
    private val cached = 900

    @After
    fun tearDown() {
        Prefs.forgetImeBottomPx()
        context.getSharedPreferences("ksk_ime", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun `시스템 바 위로 더 올라온 키보드 높이만 센다`() {
        assertEquals(900, ImeHold.extraImePx(imeBottomPx = 1050, systemBarsBottomPx = 150))
        assertEquals("키보드가 없으면 0 입니다", 0, ImeHold.extraImePx(imeBottomPx = 150, systemBarsBottomPx = 150))
        assertEquals("내비게이션 바보다 낮아도 음수가 되지 않습니다", 0, ImeHold.extraImePx(imeBottomPx = 100, systemBarsBottomPx = 150))
    }

    @Test
    fun `키보드가 오르는 모든 프레임에서 아이콘 줄이 앉는 자리가 같다`() {
        val frames = listOf(0, 1, 60, 300, 450, 700, cached - 1, cached)
        for (current in frames) {
            val pad = ImeHold.holdPadPx(current, cached, reachedTarget = false)
            assertEquals(
                "프레임 current=$current 에서 아이콘 줄이 앉는 자리가 달라졌습니다",
                cached,
                current + pad
            )
        }
    }

    @Test
    fun `첫 프레임은 아래를 키보드 높이만큼 비우고 다 올라오면 비우지 않는다`() {
        assertEquals("첫 프레임(키보드 0)", cached, ImeHold.holdPadPx(0, cached, reachedTarget = false))
        assertEquals("다 올라온 프레임", 0, ImeHold.holdPadPx(cached, cached, reachedTarget = false))
        assertEquals("고정이 풀린 뒤에도 그 자리", cached, ImeHold.fixedExtraPx(cached, cached, reachedTarget = true))
    }

    @Test
    fun `고정이 풀린 뒤에는 키보드를 내리면 함께 내려온다`() {
        assertEquals(0, ImeHold.holdPadPx(0, cached, reachedTarget = true))
        assertEquals(400, ImeHold.fixedExtraPx(400, cached, reachedTarget = true))
        // 내리다 만 프레임도 비워 두는 여백 없이 그대로 따라갑니다.
        assertEquals(120, ImeHold.fixedExtraPx(120, cached, reachedTarget = true))
        assertEquals(0, ImeHold.holdPadPx(120, cached, reachedTarget = true))
    }

    @Test
    fun `기억한 높이를 모르면 예전처럼 그린다`() {
        assertEquals(0, ImeHold.holdPadPx(0, ImeHold.UNKNOWN_PX, reachedTarget = false))
        // 기억값이 없으면 비워 둘 여백 없이 지금 키보드 높이를 그대로 따릅니다.
        assertEquals(0, ImeHold.holdPadPx(200, ImeHold.UNKNOWN_PX, reachedTarget = false))
        assertEquals(200, ImeHold.fixedExtraPx(200, ImeHold.UNKNOWN_PX, reachedTarget = false))
    }

    @Test
    fun `실제 키보드가 기억보다 크면 지금 높이를 따라간다`() {
        // 키보드를 바꿔 더 커진 경우 — 비워 둘 여백 없이 지금 높이로 그리고, 다 올라오면 새로 기억합니다.
        assertEquals(0, ImeHold.holdPadPx(1100, cached, reachedTarget = false))
        assertEquals(1100, ImeHold.fixedExtraPx(1100, cached, reachedTarget = false))
        assertTrue(ImeHold.shouldRemember(1100, cached))
    }

    @Test
    fun `1px 흔들림은 다시 저장하지 않는다`() {
        assertFalse(ImeHold.shouldRemember(cached, cached))
        assertFalse(ImeHold.shouldRemember(cached + 1, cached))
        assertTrue(ImeHold.shouldRemember(cached + 2, cached))
        assertFalse("키보드가 없을 때는 저장하지 않습니다", ImeHold.shouldRemember(0, cached))
    }

    @Test
    fun `확인한 키보드 높이를 저장해 두었다가 다음에 그대로 쓴다`() {
        Prefs.forgetImeBottomPx()
        assertEquals("처음에는 모름(0)", ImeHold.UNKNOWN_PX, Prefs.imeBottomPx(context))

        Prefs.saveImeBottomPx(context, 918)
        assertEquals(918, Prefs.cachedImeBottomPx())

        // 앱을 다시 켠 것처럼 프로세스 기억을 지워도 디스크에서 그대로 읽습니다.
        Prefs.forgetImeBottomPx()
        assertEquals(918, Prefs.imeBottomPx(context))
    }
}
