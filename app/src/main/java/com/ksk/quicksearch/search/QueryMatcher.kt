package com.ksk.quicksearch.search

import com.ksk.quicksearch.core.Chosung
import com.ksk.quicksearch.search.SearchQueryParser.Plan

/** 검색어 토큰 하나: 색인과 비교할 문자열과 초성 질의인지 여부. */
internal class QueryToken(val text: String, val chosung: Boolean) {
    override fun toString(): String = if (chosung) "$text(초성)" else text
}

/**
 * 파싱된 검색어 한 벌을 색인 항목과 대조하는 규칙.
 *
 * `SearchEngine`의 메모리 검색과 검증 테스트가 같은 코드를 지나도록 따로 떼어 두었습니다.
 * (파서 → 초성 변환 → `IndexedEntry` 비교가 한 줄로 이어지는지 테스트에서 그대로 확인할 수 있습니다.)
 */
internal object QueryMatcher {

    /**
     * `SearchQueryParser.parse()`가 만든 토큰을 비교용 토큰으로 바꿉니다.
     * 자모가 섞인 토큰은 초성 문자열(`ㄱㅅㄱ`)로, 그 밖의 토큰은 소문자 그대로 씁니다.
     */
    fun tokens(plan: Plan): List<QueryToken> {
        if (plan.tokens.isEmpty()) return emptyList()
        val out = ArrayList<QueryToken>(plan.tokens.size)
        for (token in plan.tokens) {
            val chosung = Chosung.containsJamo(token)
            out.add(QueryToken(if (chosung) Chosung.toQuery(token) else token, chosung))
        }
        return out
    }

    /** 모든 토큰이 걸려야 참 (AND). */
    fun matchesAll(entry: IndexedEntry, tokens: List<QueryToken>): Boolean {
        for (token in tokens) {
            val ok = if (token.chosung) entry.matchesChosung(token.text) else entry.matchesPlain(token.text)
            if (!ok) return false
        }
        return tokens.isNotEmpty()
    }

    /** 토큰 하나라도 제목에서 걸렸는가 (정렬 가중치용). */
    fun hitsTitle(entry: IndexedEntry, tokens: List<QueryToken>): Boolean {
        for (token in tokens) {
            if (entry.titleContains(token.text, token.chosung)) return true
        }
        return false
    }
}
