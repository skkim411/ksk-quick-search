package com.ksk.quicksearch.search

import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.data.SearchDatabase
import com.ksk.quicksearch.data.Section
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln

data class SearchOutcome(
    val query: String,
    val sections: List<Section>,
    /** "전체 보기" 시트에서 쓸 전체 목록(종류별) */
    val full: Map<String, List<Hit>>,
    val elapsedMs: Long,
    val engine: String,
    val phoneDigits: String?
)

/**
 * 한 번의 입력에 대해 모든 소스를 검색해 섹션으로 묶습니다.
 *
 * 속도 설계
 *  - FTS5 역색인 + 접두어 AND 검색만 사용 (LIKE는 결과가 없을 때만 1회)
 *  - 최근 검색 결과 24개를 메모리에 유지(LRU). 한 글자 지웠다 다시 치는 흐름에서 0ms대 응답.
 *  - 색인이 갱신되면(generation 변경) 캐시를 즉시 비웁니다.
 */
class SearchEngine(private val db: SearchDatabase) {

    private val lock = Any()

    private val cache = object : LinkedHashMap<String, SearchOutcome>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SearchOutcome>?): Boolean =
            size > CACHE_SIZE
    }

    private var cacheGeneration = -1

    fun search(raw: String): SearchOutcome {
        val started = System.nanoTime()
        val generation = db.generation()
        val key = raw.trim().lowercase(Locale.ROOT)

        if (key.isNotEmpty()) {
            val cached = synchronized(lock) {
                if (generation != cacheGeneration) {
                    cache.clear()
                    cacheGeneration = generation
                }
                cache[key]
            }
            if (cached != null) {
                return cached.copy(elapsedMs = (System.nanoTime() - started) / 1_000_000L)
            }
        }

        val outcome = compute(raw, started)
        if (key.isNotEmpty()) {
            synchronized(lock) { cache[key] = outcome }
        }
        return outcome
    }

    private fun compute(raw: String, started: Long): SearchOutcome {
        val engineName = db.engine()
        val plan = SearchQueryParser.parse(raw)
        if (plan.tokens.isEmpty()) {
            return SearchOutcome(raw, emptyList(), emptyMap(), 0L, engineName, null)
        }

        val sections = ArrayList<Section>(6)
        val full = LinkedHashMap<String, List<Hit>>()
        var phoneDigits: String? = null

        if (plan.isPhone) {
            val (hits, total) = db.searchPhone(plan.digits, PHONE_FETCH)
            if (hits.isNotEmpty()) {
                phoneDigits = plan.digits
                full[Kind.PHONE_SECTION] = hits
                sections.add(Section(Kind.PHONE_SECTION, "전화·문자", hits.take(4), total))
            }
        }

        val notion = db.searchKind(Kind.NOTION, plan.tokens, FETCH)
        if (notion.first.isNotEmpty()) {
            val ranked = notion.first.sortedWith(
                compareByDescending<Hit> { notionScore(it) }.thenByDescending { it.modified }
            )
            full[Kind.NOTION] = ranked
            // 노션은 최근성 + 조회 빈도 점수로 상위 3개만
            sections.add(Section(Kind.NOTION, "노션", ranked.take(3), notion.second))
        }

        addKind(sections, full, Kind.DRIVE, "드라이브", plan.tokens, 4)
        addKind(sections, full, Kind.FILE, "파일", plan.tokens, 4)

        if (!plan.isPhone || phoneDigits == null) {
            addKind(sections, full, Kind.CONTACT, "연락처", plan.tokens, 4)
            addKind(sections, full, Kind.SMS, "문자", plan.tokens, 3)
            addKind(sections, full, Kind.CALL, "통화기록", plan.tokens, 3)
        }

        val elapsed = (System.nanoTime() - started) / 1_000_000L
        return SearchOutcome(raw, sections, full, elapsed, engineName, phoneDigits)
    }

    private fun addKind(
        sections: MutableList<Section>,
        full: MutableMap<String, List<Hit>>,
        kind: String,
        label: String,
        tokens: List<String>,
        displayLimit: Int
    ) {
        val (hits, total) = db.searchKind(kind, tokens, FETCH)
        if (hits.isEmpty()) return
        full[kind] = hits
        sections.add(Section(kind, label, hits.take(displayLimit), total))
    }

    /**
     * 노션 전용 정렬 점수.
     * score = 0.6 × 최근성(14일 반감) + 0.4 × 조회빈도(10회에서 1.0)
     */
    fun notionScore(hit: Hit): Double {
        val now = System.currentTimeMillis()
        val ageDays = ((now - hit.modified).coerceAtLeast(0L)) / 86_400_000.0
        val recent = if (hit.modified <= 0L) 0.0 else exp(-ageDays / 14.0)
        val rawCount = if (hit.searchCount <= 0) 0.0 else ln(1.0 + hit.searchCount) / ln(11.0)
        val count = rawCount.coerceIn(0.0, 1.0)
        return RECENT_WEIGHT * recent + COUNT_WEIGHT * count
    }

    companion object {
        private const val FETCH = 60
        private const val PHONE_FETCH = 60
        private const val CACHE_SIZE = 24
        private const val RECENT_WEIGHT = 0.6
        private const val COUNT_WEIGHT = 0.4
    }
}
