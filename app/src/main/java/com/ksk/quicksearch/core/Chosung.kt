package com.ksk.quicksearch.core

/**
 * 한글 초성(자모) 검색 유틸.
 *
 * - 한글 음절(0xAC00~0xD7A3)은 `중성 21 × 종성 28 = 588` 가지가 한 초성에 붙어 있으므로
 *   `(code - 0xAC00) / 588` 로 초성 인덱스(0..18)를 바로 구할 수 있습니다.
 * - 초성 문자열은 공백을 지워 `ㄱㅅㄱ`처럼 띄어쓰기 없이도 `김 성국`·`김성국` 모두에 걸리게 합니다.
 * - `김ㅅㄱ`처럼 음절과 자모를 섞어 쳐도 `ㄱㅅㄱ`로 바꿔 비교합니다.
 */
object Chosung {

    private const val SYLLABLE_START = 0xAC00
    private const val SYLLABLE_LAST = 0xD7A3
    private const val SYLLABLES_PER_CHO = 21 * 28

    private val CHO = charArrayOf(
        'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ', 'ㅅ',
        'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
    )

    /** 자모(호환 자모·조합용 자모)인가 */
    fun isJamo(c: Char): Boolean =
        c in '\u3131'..'\u318E' || c in '\u1100'..'\u11FF'

    /** 검색어에 자모가 섞였는가 → 초성 질의로 판단 */
    fun containsJamo(text: String): Boolean {
        for (c in text) {
            if (isJamo(c)) return true
        }
        return false
    }

    /**
     * 문자열 전체를 초성 문자열로 바꿉니다.
     * - 한글 음절 → 초성 자모
     * - 자모·영문·숫자 → 소문자 그대로
     * - 공백 → 제거
     */
    fun toChosung(text: String, limit: Int = 160): String {
        if (text.isEmpty()) return ""
        val sb = StringBuilder(minOf(text.length, limit))
        for (c in text) {
            if (sb.length >= limit) break
            when {
                c in '\uAC00'..'\uD7A3' ->
                    sb.append(CHO[(c.code - SYLLABLE_START) / SYLLABLES_PER_CHO])
                c.isWhitespace() -> Unit
                else -> sb.append(c.lowercaseChar())
            }
        }
        return sb.toString()
    }

    /** 검색어 한 토큰을 초성 질의 문자열로 (자모는 그대로, 음절은 초성으로) */
    fun toQuery(token: String): String = toChosung(token, limit = 64)

    /** 음절 범위인지 (테스트·검증용) */
    fun isSyllable(c: Char): Boolean = c in '\uAC00'..SYLLABLE_LAST.toChar()
}
