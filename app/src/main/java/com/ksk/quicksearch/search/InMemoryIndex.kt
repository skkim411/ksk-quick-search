package com.ksk.quicksearch.search

import com.ksk.quicksearch.core.Chosung
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.data.SearchDatabase

/**
 * 메모리에 상주하는 색인 한 건.
 *
 * 검색할 때마다 `lowercase()`·초성 변환을 다시 하지 않도록, 프리로드 시점에
 * 비교용 문자열(소문자·초성·숫자)을 미리 만들어 둡니다.
 * 대소문자가 없는 문자열(한글 위주)은 원본을 그대로 참조해 메모리를 아낍니다.
 *
 * v1.1.5 혼합 초성 정밀 매칭
 *  - `compactTitle`(공백 제거·소문자) 과 `choTitle`(초성) 을 **같은 길이**로 만들어 둡니다.
 *  - `ㅇㄱ영` 처럼 초성과 글자를 섞어 쳐도, 자리마다 "초성은 자모로 · 글자는 정확히" 비교할 수 있습니다.
 */
internal class IndexedEntry(private val hit: Hit) {

    val id: Long = hit.id
    val kind: String = hit.kind
    val modified: Long = hit.modified
    val searchCount: Int = hit.searchCount
    val lastUsed: Long = hit.lastUsed

    val lowerTitle: String = lowerOf(hit.title)
    val lowerSubtitle: String = lowerOf(hit.subtitle)
    val lowerBody: String = lowerOf(if (hit.body.length > BODY_LIMIT) hit.body.substring(0, BODY_LIMIT) else hit.body)

    /** 혼합 초성 비교용: 공백 제거·소문자화한 제목/부제 (v1.1.5) */
    val compactTitle: String
    val compactSubtitle: String

    /** 위와 **1:1 같은 길이**의 초성 문자열 (v1.1.5) */
    val choTitle: String
    val choSubtitle: String

    /** 전화번호 검색용 숫자열 (연락처·통화·문자만) */
    val digits: String

    /** 앱 단축어 (v1.1.5, 앱 항목만). 비어 있으면 단축어 없음. */
    val appAlias: String

    val hasPhoneKind: Boolean = kind == Kind.CONTACT || kind == Kind.CALL || kind == Kind.SMS

    init {
        // v1.1.4: 북마크, v1.1.5: 앱 · 파일(제목 한정)까지 초성 검색 대상에 넣습니다.
        val chosungKind = kind == Kind.APP || kind == Kind.NOTION || kind == Kind.DRIVE ||
            kind == Kind.BOOKMARK || kind == Kind.CONTACT || kind == Kind.FILE
        // 파일은 이름이 곧 검색어라 제목만 봅니다(경로 · 부제는 초성 대상 아님).
        val titleOnly = kind == Kind.FILE
        compactTitle = if (chosungKind) Chosung.compact(hit.title) else ""
        choTitle = if (chosungKind) Chosung.toAlignedChosung(compactTitle) else ""
        compactSubtitle = if (chosungKind && !titleOnly) Chosung.compact(hit.subtitle) else ""
        choSubtitle = if (chosungKind && !titleOnly) Chosung.toAlignedChosung(compactSubtitle) else ""

        digits = if (hasPhoneKind) {
            val sb = StringBuilder(hit.body.length)
            for (c in hit.body) {
                if (c.isDigit()) sb.append(c)
            }
            sb.toString()
        } else {
            ""
        }

        appAlias = if (kind == Kind.APP) Chosung.compactQuery(hit.extra) else ""
    }

    fun matchesPlain(token: String): Boolean =
        lowerTitle.contains(token) || lowerSubtitle.contains(token) || lowerBody.contains(token)

    /** 혼합 초성 질의(`ㅇㄱ영` · `ㄱㅅㄱ`)와 제목/부제를 비교합니다. */
    fun matchesMixed(token: String): Boolean =
        titleMatchesMixed(token) ||
            (compactSubtitle.isNotEmpty() && Chosung.matchesMixed(compactSubtitle, choSubtitle, token))

    fun titleMatchesMixed(token: String): Boolean =
        compactTitle.isNotEmpty() && Chosung.matchesMixed(compactTitle, choTitle, token)

    fun titleContains(token: String, chosung: Boolean): Boolean =
        if (chosung) titleMatchesMixed(token) else lowerTitle.contains(token)

    fun toHit(): Hit = hit

    private companion object {
        // v1.1.5: 연락처 본문에 메모(최대 300자) · 번호 · 이메일이 함께 들어가 400자로는 모자랍니다.
        const val BODY_LIMIT = 600

        /** 대문자가 없으면 원본 문자열을 그대로 씁니다(복사 없음). */
        fun lowerOf(value: String): String {
            if (value.isEmpty()) return value
            var hasUpper = false
            for (c in value) {
                if (c.isUpperCase()) {
                    hasUpper = true
                    break
                }
            }
            return if (hasUpper) value.lowercase() else value
        }
    }
}

/** 색인 전체를 메모리로 올리고, 검색에 필요한 파생 문자열을 만들어 둡니다. */
internal object InMemoryIndex {

    fun load(db: SearchDatabase): Array<IndexedEntry> = build(db.allHits())

    fun build(hits: List<Hit>): Array<IndexedEntry> {
        val out = ArrayList<IndexedEntry>(hits.size)
        for (hit in hits) {
            out.add(IndexedEntry(hit))
        }
        return out.toTypedArray()
    }
}
