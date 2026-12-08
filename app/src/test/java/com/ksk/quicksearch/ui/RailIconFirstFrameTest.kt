package com.ksk.quicksearch.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v1.2.10: "켤 때 아이콘 잔상이 깜빡임"을 없애는 핵심 — **첫 구성(첫 프레임)** 에 무엇을 그리는지 확인합니다.
 *
 *  - 이미 읽어 둔 아이콘은 첫 구성에서 바로 나오고 기다리지 않는다(깜빡임 없음).
 *  - 아직 안 읽은 패키지는 첫 구성에서 `pending` 이라 글자·심볼 대신 빈 자리를 그린다(잔상 없음).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RailIconFirstFrameTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun icon(): ImageBitmap =
        Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).asImageBitmap()

    @After
    fun tearDown() {
        AppIconStore.clear()
    }

    /** 첫 구성에서 그린 상태를 그대로 잡습니다(이후 재구성은 보지 않음). */
    private fun firstComposition(packages: List<String>): RailIconState {
        val seen = ArrayList<RailIconState>()
        composeRule.setContent {
            if (seen.isEmpty()) seen.add(rememberRailIcon(packages))
        }
        return seen.first()
    }

    @Test
    fun `이미 읽은 아이콘은 첫 구성에서 바로 나온다`() {
        val bitmap = icon()
        AppIconStore.put("com.pickle.app", bitmap)
        val state = firstComposition(listOf("com.pickle.app"))
        assertFalse("첫 구성에서 기다리면 켤 때 깜빡입니다", state.pending)
        assertSame(bitmap, state.bitmap)
    }

    @Test
    fun `읽지 않은 아이콘은 첫 구성에서 빈 자리로 기다린다`() {
        AppIconStore.clear()
        val state = firstComposition(listOf("com.example.no.icon.yet"))
        assertTrue("처음 보는 패키지는 pending 이어야 합니다", state.pending)
        assertEquals(null, state.bitmap)
    }

    @Test
    fun `아이콘을 쓰지 않는 버튼은 기다리지 않는다`() {
        val state = firstComposition(emptyList())
        assertEquals(RailIconState.NONE, state)
    }
}
