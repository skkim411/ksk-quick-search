package com.ksk.quicksearch.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.2.10: 켤 때 아이콘 잔상 깜빡임을 없애는 **아이콘 기억 장치**의 규칙을 못 박아 둡니다.
 *
 *  - 이미 읽은 아이콘은 첫 프레임부터 바로 나온다(다시 읽지 않는다).
 *  - 아직 안 읽은 패키지는 `pending` 으로 알려, 화면이 글자·심볼 잔상을 그리지 않게 한다.
 *  - "아이콘 없음"(미설치 등)은 확정해서 글자·심볼 폴백을 안정적으로 쓴다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppIconStoreTest {

    private fun icon(): ImageBitmap =
        Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).asImageBitmap()

    @Before
    fun setUp() {
        AppIconStore.clear()
    }

    @After
    fun tearDown() {
        AppIconStore.clear()
    }

    @Test
    fun `처음 보는 패키지는 읽는 중이라 글자 대신 빈 자리를 그린다`() {
        val state = AppIconStore.resolve(listOf("com.example.not.seen.yet"))
        assertTrue("아직 안 읽은 패키지는 pending 이어야 합니다", state.pending)
        assertNull(state.bitmap)
    }

    @Test
    fun `한 번 읽은 아이콘은 첫 프레임부터 바로 쓴다`() {
        val bitmap = icon()
        AppIconStore.put("com.example.app", bitmap)
        val state = AppIconStore.resolve(listOf("com.example.app"))
        assertFalse("기억한 아이콘은 다시 읽지 않습니다", state.pending)
        assertSame(bitmap, state.bitmap)
    }

    @Test
    fun `아이콘이 없다고 확인된 앱은 재로딩 없이 글자 폴백으로 확정한다`() {
        AppIconStore.putMissing("com.example.uninstalled")
        val state = AppIconStore.resolve(listOf("com.example.uninstalled"))
        assertFalse("없음이 확정되면 pending 이 아닙니다", state.pending)
        assertNull(state.bitmap)
        assertTrue(AppIconStore.isMissing("com.example.uninstalled"))
    }

    @Test
    fun `앞 후보가 없어도 뒤 후보의 아이콘을 쓴다`() {
        val bitmap = icon()
        AppIconStore.putMissing("com.example.first")
        AppIconStore.put("com.example.second", bitmap)
        val state = AppIconStore.resolve(listOf("com.example.first", "com.example.second"))
        assertFalse(state.pending)
        assertSame(bitmap, state.bitmap)
    }

    @Test
    fun `앞 후보가 아직 안 읽었으면 뒤 후보 아이콘으로 기다리지 않고 바로 그린다`() {
        val bitmap = icon()
        AppIconStore.put("com.example.second", bitmap)
        val state = AppIconStore.resolve(listOf("com.example.first", "com.example.second"))
        assertFalse(state.pending)
        assertSame(bitmap, state.bitmap)
    }

    @Test
    fun `읽지 못한 패키지는 없음으로 기억해 두 번 다시 읽지 않는다`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val unknown = "com.example.definitely.not.installed"
        assertNull(AppIconStore.load(context, listOf(unknown)))
        assertTrue(AppIconStore.isMissing(unknown))
        assertFalse(AppIconStore.resolve(listOf(unknown)).pending)

        val known = AppIconStore.knownCount()
        assertNull(AppIconStore.load(context, listOf(unknown)))
        assertEquals("두 번째는 패키지를 다시 조회하지 않습니다", known, AppIconStore.knownCount())
    }

    @Test
    fun `캐시에 있는 아이콘은 패키지 조회 없이 그대로 돌려준다`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val bitmap = icon()
        AppIconStore.put("com.example.cached", bitmap)
        assertSame(bitmap, AppIconStore.load(context, listOf("com.example.cached")))
    }

    @Test
    fun `빈 목록은 아이콘도 기다림도 아니다`() {
        assertEquals(RailIconState.NONE, AppIconStore.resolve(emptyList()))
        assertEquals(RailIconState.NONE, AppIconStore.resolve(listOf("", "  ")))
    }
}
