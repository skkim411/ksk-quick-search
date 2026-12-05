package com.ksk.quicksearch.core

/**
 * 한글 초성(자모) 검색 유틸.
 *
 * - 한글 음절(0xAC00~0xD7A3)은 `중성 21 × 종성 28 = 588` 가지가 한 초성에 붙어 있으므로
 *   `(code - 0xAC00) / 588` 로 초성 인덱스(0..18)를 바로 구할 수 있습니다.
 * - 초성 문자열은 공백을 지워 `ㄱㅅㄱ`처럼 띄어쓰기 없이도 `김 성국`·`김성국` 모두에 걸리게 합니다.
 * - `김ㅅㄱ`처럼 음절과 자모를 섞어 쳐도 `ㄱㅅㄱ`로 바꿔 비교합니다.
 * - 검색어는 `SearchQueryParser`에서 NFKC 정규화를 거치므로 호환 자모 `ㄱ`(U+3131)이
 *   조합용 초성 자모 `ᄀ`(U+1100)으로 바뀌어 들어옵니다. 두 표기를 모두 호환 자모로
 *   통일해야 `CHO` 배열과 비교가 맞습니다(이 통일이 없어 v1.1.0 초성 검색이 전부 빗나갔습니다).
 */
object Chosung {

    private const val SYLLABLE_START = 0xAC00
    private const val SYLLABLE_LAST = 0xD7A3
    private const val SYLLABLES_PER_CHO = 21 * 28
    private const val CHOSEONG_START = 0x1100

    private val CHO = charArrayOf(
        'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ', 'ㅅ',
        'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
    )

    /** 자모(호환 자모·조합용 자모)인가 */
    fun isJamo(c: Char): Boolean =
        c in '\u3131'..'\u318E' || c in '\u1100'..'\u11FF'

    /** NFKC가 만들어 내는 조합용 초성 자모(ᄀ U+1100 ~ ᄒ U+1112)인가 */
    fun isCompatibilityChoseong(c: Char): Boolean = c in '\u1100'..'\u1112'

    /** 검색어에 자모가 섞였는가 → 초성 질의로 판단 */
    fun containsJamo(text: String): Boolean {
        for (c in text) {
            if (isJamo(c)) return true
        }
        return false
    }

    /** 조합용 초성 자모(ᄀ U+1100 ~ ᄒ U+1112)를 호환 자모(ㄱ)로 통일합니다. 그 밖의 문자는 그대로. */
    fun unifyJamo(c: Char): Char =
        if (c in '\u1100'..'\u1112') CHO[c.code - CHOSEONG_START] else c

    /**
     * 비교용 압축 문자열 (v1.1.5).
     * - 공백 제거, 소문자화, 조합용 자모 → 호환 자모 통일
     * - **한 글자 → 한 글자** 를 유지합니다. [toAlignedChosung]과 같은 인덱스로 맞추기 위해서입니다.
     */
    fun compact(text: String, limit: Int = 200): String {
        if (text.isEmpty()) return ""
        val sb = StringBuilder(minOf(text.length, limit))
        for (c in text) {
            if (sb.length >= limit) break
            if (c.isWhitespace()) continue
            sb.append(unifyJamo(if (c.isUpperCase()) c.lowercaseChar() else c))
        }
        return sb.toString()
    }

    /** 검색어 압축: 공백 제거 · 소문자화 · 자모 통일 (초성 질의 비교용) */
    fun compactQuery(text: String): String = compact(text, limit = 64)

    /**
     * 압축 문자열과 **1:1 길이**의 초성 문자열 (v1.1.5).
     * 한글 음절 → 초성 자모, 자모 → 호환 자모, 그 밖의 문자는 그대로 한 글자로 둡니다.
     * [compact] 결과에 그대로 적용하면 `compactText[i]` 와 `choText[i]` 가 같은 글자를 가리킵니다.
     */
    fun toAlignedChosung(compact: String, limit: Int = 200): String {
        if (compact.isEmpty()) return ""
        val sb = StringBuilder(minOf(compact.length, limit))
        for (c in compact) {
            if (sb.length >= limit) break
            sb.append(
                when {
                    c in '\uAC00'..'\uD7A3' -> CHO[(c.code - SYLLABLE_START) / SYLLABLES_PER_CHO]
                    c in '\u1100'..'\u1112' -> CHO[c.code - CHOSEONG_START]
                    else -> c
                }
            )
        }
        return sb.toString()
    }

    /**
     * **혼합 초성 정밀 매칭** (v1.1.5).
     *
     * `ㅇㄱ영` 처럼 초성과 완성형 글자를 섞어 친 검색어를, 같은 길이로 맞춰 둔
     * `compactText`(공백 제거·소문자) 위에서 비교합니다.
     *
     *  - 검색어 글자가 자모(`ㅇ`)면 → `choText[pos + i] == 그 자모`  (그 자리의 초성이 맞는지만)
     *  - 검색어 글자가 음절(`영`)이면 → `compactText[pos + i] == 영`  (**정확히 같은 글자**)
     *
     * 그래서 `ㅇㄱ영` 은 `이경영` 에 걸리고 `안기용`·`이규원` 은 걸리지 않습니다.
     * `ㄱㅅㄱ` 처럼 전부 자모면 지금까지의 순수 초성 검색과 같습니다.
     *
     * @param compactText [compact] 로 만든 본문
     * @param choText [toAlignedChosung] 로 만든 같은 길이의 초성 문자열
     * @param query [compactQuery] 로 정규화한 검색어
     */
    fun matchesMixed(compactText: String, choText: String, query: String): Boolean {
        val n = compactText.length
        val m = query.length
        if (n == 0 || m == 0 || m > n) return false
        if (choText.length != n) return false
        var pos = 0
        while (pos + m <= n) {
            var i = 0
            while (i < m) {
                val q = query[i]
                val ok = if (isJamo(q)) {
                    choText[pos + i] == unifyJamo(q)
                } else {
                    compactText[pos + i] == q
                }
                if (!ok) break
                i++
            }
            if (i == m) return true
            pos++
        }
        return false
    }

    /**
     * 문자열 전체를 초성 문자열로 바꿉니다.
     * - 한글 음절 → 초성 자모
     * - 조합용 초성 자모(ᄀ U+1100 등) → 호환 자모(ㄱ U+3131)로 통일
     * - 그 밖의 자모·영문·숫자 → 소문자 그대로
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
                c in '\u1100'..'\u1112' ->
                    sb.append(CHO[c.code - CHOSEONG_START])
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
