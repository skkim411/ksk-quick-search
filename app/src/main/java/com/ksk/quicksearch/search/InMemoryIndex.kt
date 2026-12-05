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

    /** 초성 비교용 (연락처·노션·드라이브·북마크 제목만) */
    val choTitle: String
    val choSubtitle: String

    /** 전화번호 검색용 숫자열 (연락처·통화·문자만) */
    val digits: String

    val hasPhoneKind: Boolean = kind == Kind.CONTACT || kind == Kind.CALL || kind == Kind.SMS

    init {
        // v1.1.4: 북마크도 초성 검색 대상에 넣습니다(ㄱㅅㄱ → 깃허브 등).
        val chosungKind = kind == Kind.NOTION || kind == Kind.DRIVE ||
            kind == Kind.BOOKMARK || kind == Kind.CONTACT
        choTitle = if (chosungKind) Chosung.toChosung(hit.title) else ""
        choSubtitle = if (chosungKind) Chosung.toChosung(hit.subtitle) else ""
        digits = if (hasPhoneKind) {
            val sb = StringBuilder(hit.body.length)
            for (c in hit.body) {
                if (c.isDigit()) sb.append(c)
            }
            sb.toString()
        } else {
            ""
        }
    }

    fun matchesPlain(token: String): Boolean =
        lowerTitle.contains(token) || lowerSubtitle.contains(token) || lowerBody.contains(token)

    fun matchesChosung(token: String): Boolean =
        (choTitle.isNotEmpty() && choTitle.contains(token)) ||
            (choSubtitle.isNotEmpty() && choSubtitle.contains(token))

    fun titleContains(token: String, chosung: Boolean): Boolean =
        if (chosung) choTitle.contains(token) else lowerTitle.contains(token)

    fun toHit(): Hit = hit

    private companion object {
        const val BODY_LIMIT = 400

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
