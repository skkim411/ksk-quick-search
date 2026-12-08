package com.ksk.quicksearch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.20(성국님 지시 "숫자만 입력 시 연락처 없어도 바로 자동 전화 걸기") — 숫자 입력 판별과 폴백 행.
 *
 *  - 공백·하이픈을 뺀 나머지가 **숫자로만** 이루어지고 3자리 이상일 때만 폴백 행을 만듭니다.
 *  - 연락처 결과가 **0건**일 때만 만들고, 1건이라도 있으면 만들지 않습니다.
 */
class PhoneDialTest {

    // ---------------------------------------------------------------- 숫자만 입력 판별

    @Test
    fun `숫자만 입력하면 그 숫자를 그대로 돌려준다`() {
        assertEquals("01012345678", PhoneDial.digitsOnly("01012345678"))
        assertEquals("021234567", PhoneDial.digitsOnly("021234567"))
        assertEquals("119", PhoneDial.digitsOnly("119"))
    }

    @Test
    fun `공백과 하이픈은 빼고 숫자만 남는다`() {
        assertEquals("01012345678", PhoneDial.digitsOnly("010-1234-5678"))
        assertEquals("021234567", PhoneDial.digitsOnly("021 234 567"))
        assertEquals("01012345678", PhoneDial.digitsOnly("  010-1234-5678  "))
        assertEquals("01012345678", PhoneDial.digitsOnly("(010)1234.5678"))
    }

    @Test
    fun `두 자리 이하는 전화번호로 보지 않는다`() {
        assertNull(PhoneDial.digitsOnly("12"))
        assertNull(PhoneDial.digitsOnly("1"))
        assertNull(PhoneDial.digitsOnly(""))
        assertNull(PhoneDial.digitsOnly("   "))
    }

    @Test
    fun `숫자에 글자가 섞이면 숫자만 입력한 것이 아니다`() {
        assertNull(PhoneDial.digitsOnly("김성국"))
        assertNull(PhoneDial.digitsOnly("010abc"))
        assertNull(PhoneDial.digitsOnly("010-1234-567a"))
        assertNull(PhoneDial.digitsOnly("김01012345678"))
    }

    // ---------------------------------------------------------------- 폴백 행 노출 여부

    @Test
    fun `연락처 결과가 없으면 입력한 번호 행을 만든다`() {
        val hit = PhoneDial.fallbackHit("010-1234-5678", contactResults = 0)
        assertEquals("01012345678", hit?.title)
        assertEquals(PhoneDial.FALLBACK_SUBTITLE, hit?.subtitle)
        assertEquals("입력한 번호로 바로 전화 걸기", hit?.subtitle)
        assertEquals("01012345678", hit?.ref)
        assertEquals(Kind.CONTACT, hit?.kind)
        assertTrue(PhoneDial.isFallback(hit!!.sourceKey))
    }

    @Test
    fun `연락처 결과가 한 건이라도 있으면 폴백 행을 만들지 않는다`() {
        assertNull(PhoneDial.fallbackHit("01012345678", contactResults = 1))
        assertNull(PhoneDial.fallbackHit("01012345678", contactResults = 5))
    }

    @Test
    fun `숫자가 아닌 검색어로는 폴백 행을 만들지 않는다`() {
        assertNull(PhoneDial.fallbackHit("김성국", contactResults = 0))
        assertNull(PhoneDial.fallbackHit("12", contactResults = 0))
        assertNull(PhoneDial.fallbackHit("", contactResults = 0))
    }

    @Test
    fun `폴백 행의 sourceKey 로만 폴백임을 알아본다`() {
        assertTrue(PhoneDial.isFallback("dial:01012345678"))
        assertTrue(!PhoneDial.isFallback("contact:4821:01012345678"))
        assertTrue(!PhoneDial.isFallback("call:12"))
    }

    // ---------------------------------------------------------------- 권한에 따른 다음 동작

    @Test
    fun `권한이 있으면 바로 발신한다`() {
        assertEquals(PhoneDial.Step.CALL, PhoneDial.step(permissionGranted = true))
    }

    @Test
    fun `권한이 없으면 먼저 물어본다`() {
        assertEquals(PhoneDial.Step.ASK_PERMISSION, PhoneDial.step(permissionGranted = false))
    }

    @Test
    fun `권한을 허용하면 즉시 발신하고 거부했을 때만 다이얼 화면으로 내려간다`() {
        assertEquals(PhoneDial.Step.CALL, PhoneDial.afterPermission(granted = true))
        assertEquals(PhoneDial.Step.DIAL, PhoneDial.afterPermission(granted = false))
    }

    @Test
    fun `번호에서 숫자와 플러스만 남긴다`() {
        assertEquals("01012345678", PhoneDial.cleanNumber("010-1234-5678"))
        assertEquals("+821012345678", PhoneDial.cleanNumber("+82 10-1234-5678"))
        assertNull(PhoneDial.cleanNumber("번호없음"))
        assertNull(PhoneDial.cleanNumber(""))
    }
}
