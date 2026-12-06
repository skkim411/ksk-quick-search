package com.ksk.quicksearch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.5: 자동 입력이 눌러도 되는 버튼인지 판단하는 규칙을 앱 없이 검증합니다.
 * 특히 **녹음(마이크) 버튼을 절대 누르지 않는지**를 여러 표기로 확인합니다.
 */
class AutoFillRulesTest {

    @Test
    fun `녹음 마이크 음성 표기는 모두 마이크 버튼으로 본다`() {
        assertTrue(AutoFillRules.isMicLike("녹음", null))
        assertTrue(AutoFillRules.isMicLike(null, "음성 메시지 녹음"))
        assertTrue(AutoFillRules.isMicLike("마이크", null))
        assertTrue(AutoFillRules.isMicLike(null, "MIC"))
        assertTrue(AutoFillRules.isMicLike(null, "Record voice message"))
        assertTrue(AutoFillRules.isMicLike("음성", "voice"))
        assertTrue(AutoFillRules.isMicLike(" 음성 보내기 ", null))
        assertFalse(AutoFillRules.isMicLike("보내기", null))
        assertFalse(AutoFillRules.isMicLike(null, null))
    }

    @Test
    fun `전송 버튼은 보내기 전송 send 로만 인정한다`() {
        assertEquals(AutoFillRules.STRONG, AutoFillRules.score(PendingAutoFill.Action.SEND, "보내기", null))
        assertEquals(AutoFillRules.STRONG, AutoFillRules.score(PendingAutoFill.Action.SEND, null, "전송"))
        assertEquals(AutoFillRules.STRONG, AutoFillRules.score(PendingAutoFill.Action.SEND, "Send", null))
        assertEquals(AutoFillRules.WEAK, AutoFillRules.score(PendingAutoFill.Action.SEND, "메시지 보내기", null))
        assertEquals(AutoFillRules.WEAK, AutoFillRules.score(PendingAutoFill.Action.SEND, null, "Send message"))

        assertTrue(AutoFillRules.isSendLike("보내기", null))
        // 전송과 상관없는 버튼은 후보가 아닙니다.
        assertFalse(AutoFillRules.isSendLike("더보기", null))
        assertFalse(AutoFillRules.isSendLike(null, "첨부"))
        assertFalse(AutoFillRules.isSendLike(null, null))
        assertFalse(AutoFillRules.isSendLike("", ""))
    }

    @Test
    fun `녹음 버튼은 설명에 보내기가 섞여 있어도 후보에서 빠진다`() {
        assertEquals(AutoFillRules.NONE, AutoFillRules.score(PendingAutoFill.Action.SEND, "음성 메시지 보내기", null))
        assertEquals(
            AutoFillRules.NONE,
            AutoFillRules.score(PendingAutoFill.Action.SEND, null, "record and send voice")
        )
        assertFalse(AutoFillRules.isSendLike(null, "마이크"))
        assertFalse(AutoFillRules.canClick(PendingAutoFill.Action.SEND, null, "녹음"))
    }

    @Test
    fun `법령 앱은 검색 으로 적힌 버튼만 누른다`() {
        assertEquals(AutoFillRules.STRONG, AutoFillRules.score(PendingAutoFill.Action.SEARCH, "검색", null))
        assertEquals(AutoFillRules.STRONG, AutoFillRules.score(PendingAutoFill.Action.SEARCH, null, "Search"))
        assertEquals(AutoFillRules.WEAK, AutoFillRules.score(PendingAutoFill.Action.SEARCH, "법령 검색", null))
        assertTrue(AutoFillRules.isSearchLike(null, "검색하기"))

        // 검색 동작으로 보내기 버튼을 누르지는 않습니다.
        assertFalse(AutoFillRules.canClick(PendingAutoFill.Action.SEARCH, "보내기", null))
        // 반대로 전송 동작으로 검색 버튼을 누르지도 않습니다.
        assertFalse(AutoFillRules.canClick(PendingAutoFill.Action.SEND, "검색", null))
    }

    @Test
    fun `입력만 하는 요청은 어떤 버튼도 누르지 않는다`() {
        assertEquals(
            AutoFillRules.NONE,
            AutoFillRules.score(PendingAutoFill.Action.NONE, "보내기", "전송")
        )
        assertFalse(AutoFillRules.canClick(PendingAutoFill.Action.NONE, "검색", null))
    }
}
