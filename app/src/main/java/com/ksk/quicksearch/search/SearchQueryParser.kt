package com.ksk.quicksearch.search

import java.text.Normalizer
import java.util.Locale

/**
 * 검색어 → FTS 질의 변환.
 *
 * - 공백으로 토큰을 나누고, FTS 문법에 쓰이는 특수문자는 모두 지웁니다(이스케이프).
 * - 각 토큰은 접두어 검색("토큰"*)으로 바꿔 AND로 묶습니다 → 모든 토큰이 들어간 항목만 반환.
 * - 숫자·하이픈 위주면 전화번호 검색으로 판단해 연락처/통화/문자를 우선 노출합니다.
 */
object SearchQueryParser {

    private val WHITESPACE = Regex("\\s+")
    private val FTS_UNSAFE = Regex("[\"*()\\[\\]{}^~:\\\\/|!@#%&+=<>?`',;._-]")
    private val PHONE_SEPARATORS = charArrayOf('-', '.', '(', ')', '+', ' ', '\t')

    data class Plan(
        val raw: String,
        val tokens: List<String>,
        val digits: String,
        val isPhone: Boolean
    )

    fun parse(raw: String): Plan {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return Plan(raw, emptyList(), "", false)

        val normalized = Normalizer.normalize(trimmed, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val tokens = normalized
            .replace(FTS_UNSAFE, " ")
            .split(WHITESPACE)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(8)

        val digits = trimmed.filter { it.isDigit() }
        val withoutSeparators = trimmed.filterNot { it.isWhitespace() || it in PHONE_SEPARATORS }
        val isPhone = digits.length >= 3 && withoutSeparators.isNotEmpty() && withoutSeparators.all { it.isDigit() }

        return Plan(raw, tokens, digits, isPhone)
    }

    /** FTS5/FTS4 공통으로 쓸 수 있는 MATCH 식. 토큰이 없으면 null.
     *  토큰은 parse()에서 특수문자를 모두 제거했으므로 따옴표 없이 접두어(*)로 붙여도 안전합니다. */
    fun buildMatch(tokens: List<String>): String? {
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" AND ") { "$it*" }
    }

    /** LIKE 부분일치 패턴(% 와 _ 는 이스케이프). */
    fun likePattern(token: String): String {
        val escaped = token
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return "%$escaped%"
    }
}
