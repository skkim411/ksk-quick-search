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
 * v1.2.4: 여울 버튼이 남기는 자동 입력·전송 대기열을 앱 없이 검증합니다.
 * 시계를 직접 넣어 8초 만료와 대상 패키지 판단을 그대로 확인합니다.
 */
class PicklePendingFillTest {

    private var now = 1_000L

    @Before
    fun setUp() {
        PicklePendingFill.clock = { now }
        PicklePendingFill.clear()
    }

    @After
    fun tearDown() {
        PicklePendingFill.clear()
    }

    @Test
    fun `검색어를 걸면 대상 패키지에서만 꺼낼 수 있다`() {
        val pending = PicklePendingFill.setPending("  김성국  ", "ai.pickle.app")
        assertNotNull(pending)
        assertEquals("김성국", pending?.text)
        assertTrue(pending?.autoSend == true)
        assertEquals(listOf("ai.pickle.app"), pending?.packageNames)

        assertEquals("김성국", PicklePendingFill.peekFor("ai.pickle.app")?.text)
        // 퀵서치가 찾은 패키지가 아니어도 이름에 pickle 이 들어 있으면 대상입니다.
        assertEquals("김성국", PicklePendingFill.peekFor("com.example.pickle")?.text)
        // 다른 앱(카톡·브라우저) 창에서는 꺼내지 않습니다.
        assertNull(PicklePendingFill.peekFor("com.kakao.talk"))
        assertNull(PicklePendingFill.peekFor("com.android.chrome"))
        assertNull(PicklePendingFill.peekFor(""))
    }

    @Test
    fun `8초가 지나면 스스로 사라진다`() {
        PicklePendingFill.setPending("건축법")
        now += PicklePendingFill.DEFAULT_TIMEOUT_MS
        assertNotNull(PicklePendingFill.peek())

        now += 1L
        assertNull(PicklePendingFill.peek())
        assertNull(PicklePendingFill.peekFor("ai.pickle"))
        // 만료된 뒤에는 다시 불러도 값이 살아나지 않습니다.
        assertNull(PicklePendingFill.peek())
    }

    @Test
    fun `시계가 뒤로 가도 엉뚱한 입력을 하지 않는다`() {
        PicklePendingFill.setPending("민원")
        now -= 5L
        assertNull(PicklePendingFill.peek())
    }

    @Test
    fun `빈 검색어는 대기열을 지우고 아무것도 만들지 않는다`() {
        assertNull(PicklePendingFill.setPending("   "))
        assertNull(PicklePendingFill.peek())

        PicklePendingFill.setPending("가은")
        assertNotNull(PicklePendingFill.peek())
        PicklePendingFill.setPending("")
        assertNull(PicklePendingFill.peek())
    }

    @Test
    fun `처리한 뒤 비우면 같은 글자를 다시 넣지 않는다`() {
        PicklePendingFill.setPending("나은", null, autoSend = false)
        val pending = PicklePendingFill.peekFor("ai.pickle")
        assertEquals(false, pending?.autoSend)
        // 퀵서치가 패키지를 못 찾았어도 이름에 pickle 이 들면 대상입니다.
        assertTrue(pending?.packageNames?.isEmpty() == true)

        PicklePendingFill.clear()
        assertNull(PicklePendingFill.peek())
        assertNull(PicklePendingFill.peekFor("ai.pickle"))
    }

    @Test
    fun `패키지 판단은 이름에 pickle 이 들어가는지만 본다`() {
        assertTrue(PicklePendingFill.matchesPackage("ai.pickle.app"))
        assertTrue(PicklePendingFill.matchesPackage("com.pickle"))
        assertTrue(PicklePendingFill.matchesPackage(" PICKLE "))
        assertTrue(PicklePendingFill.matchesPackage("com.my.Pickle.app"))
        assertTrue(PicklePendingFill.matchesPackage("com.other", listOf("com.other")))
        assertFalse(PicklePendingFill.matchesPackage("com.kakao.talk"))
        assertFalse(PicklePendingFill.matchesPackage(""))
    }
}
