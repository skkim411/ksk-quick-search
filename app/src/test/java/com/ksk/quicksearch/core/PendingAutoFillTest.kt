package com.ksk.quicksearch.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * v1.2.4 → v1.2.5: 여울·국가법령정보 앱 버튼이 남기는 자동 입력 대기열을 앱 없이 검증합니다.
 * 시계를 직접 넣어 만료 시간과 대상 패키지 판단을 그대로 확인합니다.
 */
class PendingAutoFillTest {

    private var now = 1_000L

    @Before
    fun setUp() {
        PendingAutoFill.clock = { now }
        PendingAutoFill.clear()
    }

    @After
    fun tearDown() {
        PendingAutoFill.clear()
    }

    @Test
    fun `검색어를 걸면 대상 패키지에서만 꺼낼 수 있다`() {
        val pending = PendingAutoFill.submit("  김성국  ", "ai.pickle.app")
        assertNotNull(pending)
        assertEquals("김성국", pending?.text)
        assertEquals(PendingAutoFill.Action.SEND, pending?.action)
        assertTrue(pending?.autoSend == true)
        assertEquals(listOf("ai.pickle.app"), pending?.packageNames)

        assertEquals("김성국", PendingAutoFill.peekFor("ai.pickle.app")?.text)
        // 다른 앱(카톡·브라우저·법령 앱) 창에서는 꺼내지 않습니다.
        assertNull(PendingAutoFill.peekFor("com.kakao.talk"))
        assertNull(PendingAutoFill.peekFor("com.android.chrome"))
        assertNull(PendingAutoFill.peekFor("com.insideinfo.KoreaLawHybrid"))
        assertNull(PendingAutoFill.peekFor(""))
    }

    @Test
    fun `대상 패키지를 못 찾았을 때만 이름에 pickle 이 든 앱을 대상으로 본다`() {
        PendingAutoFill.submit("민원", null)
        assertEquals("민원", PendingAutoFill.peekFor("com.example.pickle")?.text)
        assertNull(PendingAutoFill.peekFor("com.kakao.talk"))
    }

    @Test
    fun `법령 앱 요청은 법령 앱 창에서만 꺼내지고 검색 버튼을 누른다`() {
        val pending = PendingAutoFill.submit(
            "건축법",
            Openers.LAW_APP_PACKAGE,
            PendingAutoFill.Action.SEARCH,
            PendingAutoFill.APP_TIMEOUT_MS
        )
        assertEquals(PendingAutoFill.Action.SEARCH, pending?.action)
        assertTrue(pending?.autoSend == true)
        assertEquals(Openers.LAW_APP_PACKAGE, pending?.packageNames?.first())

        assertEquals("건축법", PendingAutoFill.peekFor("com.insideinfo.KoreaLawHybrid")?.text)
        // 이름에 pickle 이 들어 있어도, 대상 패키지를 알고 있으면 그 앱에는 입력하지 않습니다.
        assertNull(PendingAutoFill.peekFor("ai.pickle.app"))
        assertNull(PendingAutoFill.peekFor("com.example.pickle"))
    }

    @Test
    fun `8초가 지나면 스스로 사라진다`() {
        PendingAutoFill.submit("건축법")
        now += PendingAutoFill.DEFAULT_TIMEOUT_MS
        assertNotNull(PendingAutoFill.peek())

        now += 1L
        assertNull(PendingAutoFill.peek())
        assertNull(PendingAutoFill.peekFor("ai.pickle"))
        // 만료된 뒤에는 다시 불러도 값이 살아나지 않습니다.
        assertNull(PendingAutoFill.peek())
    }

    @Test
    fun `법령 앱 요청은 15초까지 살아 있다`() {
        PendingAutoFill.submit(
            "관세법",
            Openers.LAW_APP_PACKAGE,
            PendingAutoFill.Action.SEARCH,
            PendingAutoFill.APP_TIMEOUT_MS
        )
        now += PendingAutoFill.DEFAULT_TIMEOUT_MS + 1L
        // 기본 8초를 넘겨도 앱 요청은 아직 유효합니다.
        assertNotNull(PendingAutoFill.peek())
        now += PendingAutoFill.APP_TIMEOUT_MS - PendingAutoFill.DEFAULT_TIMEOUT_MS - 2L
        // 15초 직전까지 유효합니다.
        assertNotNull(PendingAutoFill.peek())
        now += 1L
        assertNotNull(PendingAutoFill.peek())
        now += 1L
        assertNull(PendingAutoFill.peek())
    }

    @Test
    fun `시계가 뒤로 가도 엉뚱한 입력을 하지 않는다`() {
        PendingAutoFill.submit("민원")
        now -= 5L
        assertNull(PendingAutoFill.peek())
    }

    @Test
    fun `빈 검색어는 대기열을 지우고 아무것도 만들지 않는다`() {
        assertNull(PendingAutoFill.submit("   "))
        assertNull(PendingAutoFill.peek())

        PendingAutoFill.submit("가은")
        assertNotNull(PendingAutoFill.peek())
        PendingAutoFill.submit("")
        assertNull(PendingAutoFill.peek())
    }

    @Test
    fun `입력만 하는 요청은 autoSend 가 false 다`() {
        PendingAutoFill.submit("나은", null, PendingAutoFill.Action.NONE)
        val pending = PendingAutoFill.peekFor("ai.pickle")
        assertEquals(PendingAutoFill.Action.NONE, pending?.action)
        assertEquals(false, pending?.autoSend)

        PendingAutoFill.clear()
        assertNull(PendingAutoFill.peek())
        assertNull(PendingAutoFill.peekFor("ai.pickle"))
    }

    @Test
    fun `패키지 판단은 대소문자와 앞뒤 공백을 무시한다`() {
        assertTrue(PendingAutoFill.matchesPackage(" PICKLE "))
        assertTrue(PendingAutoFill.matchesPackage("com.my.Pickle.app"))
        assertTrue(PendingAutoFill.matchesPackage("com.other", listOf("com.other")))
        assertTrue(PendingAutoFill.matchesPackage(" COM.other ", listOf("com.other")))
        assertFalse(PendingAutoFill.matchesPackage("com.kakao.talk"))
        assertFalse(PendingAutoFill.matchesPackage(""))
        // 대상 패키지를 알고 있으면 이름에 pickle 이 들어도 대상이 아닙니다.
        assertFalse(PendingAutoFill.matchesPackage("com.example.pickle", listOf("com.other")))
    }
}
