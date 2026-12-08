package com.ksk.quicksearch.search

import com.ksk.quicksearch.core.Chosung
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.PhoneDial
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.data.SearchDatabase
import com.ksk.quicksearch.data.Section
import com.ksk.quicksearch.index.AppIndexer
import com.ksk.quicksearch.search.SearchQueryParser.Plan
import kotlin.math.exp
import kotlin.math.ln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
 * 속도 설계 (v1.1)
 *  1. 앱이 뜨면(그리고 색인이 바뀌면) `entries` + `stats`를 **메모리 배열**로 한 번만 읽어 둡니다.
 *  2. 검색은 그 배열을 **단 1회 패스**하며 모든 kind를 동시에 Everything AND 규칙으로 훑습니다.
 *     DB를 kind마다 두드리던 12회 질의가 사라져 1~5ms 안에 결과가 나옵니다.
 *  3. 초성 검색: 색인 시 만들어 둔 초성 문자열과 비교하므로 `ㄱㅅㄱ`·`김ㅅㄱ` 모두 즉시 걸립니다.
 *  4. 메모리 로딩 전(앱 시작 직후 0.1초 남짓)에는 기존 SQLite FTS 경로로 폴백합니다.
 */
class SearchEngine(private val db: SearchDatabase) {

    @Volatile
    private var index: Array<IndexedEntry>? = null

    @Volatile
    private var indexGeneration: Int = -1

    @Volatile
    private var loadedCount: Int = 0

    private val loadLock = Any()

    /** 메모리에 올라온 색인 건수(준비 전이면 0) */
    fun indexedCount(): Int = loadedCount

    fun isReady(): Boolean = index != null && indexGeneration == db.generation()

    /** 앱 시작 시 백그라운드에서 호출: 메모리 색인을 미리 올립니다. */
    suspend fun preload(): Boolean = withContext(Dispatchers.IO) { ensureLoaded(db.generation()) }

    private fun ensureLoaded(generation: Int): Boolean {
        val current = index
        if (current != null && indexGeneration == generation) return true
        synchronized(loadLock) {
            val again = index
            if (again != null && indexGeneration == generation) return true
            return try {
                val loaded = InMemoryIndex.load(db)
                index = loaded
                loadedCount = loaded.size
                indexGeneration = generation
                true
            } catch (t: Throwable) {
                // 메모리 로딩 실패는 치명적이지 않습니다. DB 폴백으로 계속 동작합니다.
                false
            }
        }
    }

    suspend fun search(raw: String): SearchOutcome = withContext(Dispatchers.IO) {
        val started = System.nanoTime()
        val plan = SearchQueryParser.parse(raw)
        if (plan.tokens.isEmpty()) {
            return@withContext SearchOutcome(raw, emptyList(), emptyMap(), 0L, engineLabel(), null)
        }

        val generation = db.generation()
        val entries = index
        if (entries != null && indexGeneration == generation) {
            return@withContext searchMemory(raw, plan, entries, started)
        }
        if (ensureLoaded(generation)) {
            val loaded = index
            if (loaded != null) {
                return@withContext searchMemory(raw, plan, loaded, started)
            }
        }
        searchDb(raw, plan, started)
    }

    // ---------------------------------------------------------------- 메모리 검색

    private fun searchMemory(
        raw: String,
        plan: Plan,
        entries: Array<IndexedEntry>,
        started: Long
    ): SearchOutcome {
        val tokens = QueryMatcher.tokens(plan)
        if (tokens.isEmpty()) {
            return SearchOutcome(raw, emptyList(), emptyMap(), (System.nanoTime() - started) / 1_000_000L, engineLabel(), null)
        }

        val wantPhone = plan.isPhone && plan.digits.length >= 3
        // v1.2.20: 숫자로 걸린 연락처 수를 따로 셉니다 — 이게 0이면 "입력한 번호로 바로 전화" 폴백 행을 띄웁니다.
        var contactDigitHits = 0
        // v1.1.5: 앱 단축어 비교용 검색어(공백 제거·소문자·자모 통일)
        val compactQuery = Chosung.compactQuery(raw)
        val buckets = HashMap<String, ArrayList<Candidate>>(9)
        val totals = HashMap<String, Int>(9)
        val phone = ArrayList<Candidate>(PHONE_FETCH)
        var phoneTotal = 0

        for (entry in entries) {
            if (wantPhone && entry.hasPhoneKind && entry.digits.contains(plan.digits)) {
                phoneTotal++
                if (entry.kind == Kind.CONTACT) contactDigitHits++
                if (phone.size < PHONE_FETCH) phone.add(Candidate(entry, true))
            }

            // v1.1.5: 앱 단축어가 검색어와 같거나 접두 일치하면, 본문이 걸리지 않아도 앱을 올립니다.
            val aliasHit = entry.kind == Kind.APP && entry.appAlias.isNotEmpty() &&
                AppIndexer.aliasMatches(entry.appAlias, compactQuery)
            val matched = QueryMatcher.matchesAll(entry, tokens)
            if (!matched && !aliasHit) continue

            val count = (totals[entry.kind] ?: 0) + 1
            totals[entry.kind] = count
            if (count <= PER_KIND_CAP) {
                val titleHit = QueryMatcher.hitsTitle(entry, tokens)
                buckets.getOrPut(entry.kind) { ArrayList(PER_KIND_CAP) }.add(Candidate(entry, titleHit, aliasHit))
            }
        }

        val sections = ArrayList<Section>(9)
        val full = LinkedHashMap<String, List<Hit>>()
        var phoneDigits: String? = null

        if (wantPhone && phoneTotal > 0) {
            phone.sortWith(phoneComparator)
            val hits = phone.map { it.entry.toHit() }
            phoneDigits = plan.digits
            full[Kind.PHONE_SECTION] = hits
            sections.add(Section(Kind.PHONE_SECTION, "전화·문자", hits.take(4), phoneTotal))
        }

        // v1.1.5 섹션 순서: 전화·문자 → 앱 → 연락처 → 노션 → 드라이브 → 북마크 → 파일 → 문자 → 통화기록
        addAppKind(sections, full, buckets, totals)
        if (phoneDigits == null) {
            addMemoryKind(sections, full, buckets, totals, Kind.CONTACT, "연락처", 4)
        }
        // v1.2.20: 숫자만 쳤는데 그 번호가 연락처에 없으면(= 연락처 결과 0건) 입력한 번호로 바로 거는 행을 놓습니다.
        applyPhoneFallback(
            sections = sections,
            full = full,
            query = raw,
            contactResults = contactDigitHits + (totals[Kind.CONTACT] ?: 0)
        )

        val notionBucket = buckets[Kind.NOTION]
        if (notionBucket != null && notionBucket.isNotEmpty()) {
            val sorted = notionBucket.sortedWith(
                compareByDescending<Candidate> { notionScore(it.entry) }.thenByDescending { it.entry.modified }
            )
            val hits = sorted.map { it.entry.toHit() }
            full[Kind.NOTION] = hits
            // 노션은 최근성 + 조회 빈도 점수로 상위 3개만
            sections.add(Section(Kind.NOTION, "노션", hits.take(3), totals[Kind.NOTION] ?: hits.size))
        }

        addMemoryKind(sections, full, buckets, totals, Kind.DRIVE, "드라이브", 4)
        addMemoryKind(sections, full, buckets, totals, Kind.BOOKMARK, "북마크", 4)
        addMemoryKind(sections, full, buckets, totals, Kind.FILE, "파일", 4)

        // 숫자 하나만 친 경우에는 연락처·문자·통화를 각각 늘어놓지 않고 "전화·문자" 한 묶음으로 보여 줍니다.
        if (phoneDigits == null) {
            addMemoryKind(sections, full, buckets, totals, Kind.SMS, "문자", 3)
            addMemoryKind(sections, full, buckets, totals, Kind.CALL, "통화기록", 3)
        }

        // 섹션 순서: 전화·문자 → 앱 → 연락처 → 노션 → 드라이브 → 북마크 → 파일 → 문자 → 통화기록
        SectionOrder.sort(sections)
        val elapsed = (System.nanoTime() - started) / 1_000_000L
        return SearchOutcome(raw, sections, full, elapsed, engineLabel(), phoneDigits)
    }

    /**
     * 앱 섹션 (v1.1.5).
     * 단축어가 맞은 앱을 맨 위에 올리고, 그 다음 제목이 맞은 앱 · 최근 쓴 앱 순으로 정렬합니다.
     */
    private fun addAppKind(
        sections: MutableList<Section>,
        full: MutableMap<String, List<Hit>>,
        buckets: Map<String, ArrayList<Candidate>>,
        totals: Map<String, Int>
    ) {
        val list = buckets[Kind.APP] ?: return
        if (list.isEmpty()) return
        val sorted = list.sortedWith(appComparator)
        val hits = sorted.map { it.entry.toHit() }
        full[Kind.APP] = hits
        sections.add(Section(Kind.APP, "앱", hits.take(4), totals[Kind.APP] ?: hits.size))
    }

    private fun addMemoryKind(
        sections: MutableList<Section>,
        full: MutableMap<String, List<Hit>>,
        buckets: Map<String, ArrayList<Candidate>>,
        totals: Map<String, Int>,
        kind: String,
        label: String,
        displayLimit: Int
    ) {
        val list = buckets[kind] ?: return
        if (list.isEmpty()) return
        val sorted = list.sortedWith(defaultComparator)
        val hits = sorted.map { it.entry.toHit() }
        full[kind] = hits
        sections.add(Section(kind, label, hits.take(displayLimit), totals[kind] ?: hits.size))
    }

    // ---------------------------------------------------------------- DB 폴백

    private fun searchDb(raw: String, plan: Plan, started: Long): SearchOutcome {
        val engineName = engineLabel()
        val sections = ArrayList<Section>(6)
        val full = LinkedHashMap<String, List<Hit>>()
        var phoneDigits: String? = null
        // v1.2.20: 숫자로 걸린 연락처 수(0이면 폴백 행 노출).
        var contactResults = 0

        if (plan.isPhone) {
            val (hits, total) = db.searchPhone(plan.digits, PHONE_FETCH)
            if (hits.isNotEmpty()) {
                phoneDigits = plan.digits
                contactResults = hits.count { it.kind == Kind.CONTACT }
                full[Kind.PHONE_SECTION] = hits
                sections.add(Section(Kind.PHONE_SECTION, "전화·문자", hits.take(4), total))
            }
        }

        // v1.1.5 섹션 순서: 전화·문자 → 앱 → 연락처 → 노션 → 드라이브 → 북마크 → 파일 → 문자 → 통화기록
        addDbKind(sections, full, Kind.APP, "앱", plan.tokens, 4)

        if (!plan.isPhone || phoneDigits == null) {
            val (contactHits, contactTotal) = db.searchKind(Kind.CONTACT, plan.tokens, FETCH)
            contactResults = contactTotal
            if (contactHits.isNotEmpty()) {
                full[Kind.CONTACT] = contactHits
                sections.add(Section(Kind.CONTACT, "연락처", contactHits.take(4), contactTotal))
            }
        }
        // v1.2.20: 연락처 결과가 0건인 숫자 입력이면 입력한 번호로 바로 거는 행을 놓습니다.
        applyPhoneFallback(sections, full, raw, contactResults)

        val notion = db.searchKind(Kind.NOTION, plan.tokens, FETCH)
        if (notion.first.isNotEmpty()) {
            val ranked = notion.first.sortedWith(
                compareByDescending<Hit> { notionScore(it) }.thenByDescending { it.modified }
            )
            full[Kind.NOTION] = ranked
            sections.add(Section(Kind.NOTION, "노션", ranked.take(3), notion.second))
        }

        addDbKind(sections, full, Kind.DRIVE, "드라이브", plan.tokens, 4)
        addDbKind(sections, full, Kind.BOOKMARK, "북마크", plan.tokens, 4)
        addDbKind(sections, full, Kind.FILE, "파일", plan.tokens, 4)

        if (!plan.isPhone || phoneDigits == null) {
            addDbKind(sections, full, Kind.SMS, "문자", plan.tokens, 3)
            addDbKind(sections, full, Kind.CALL, "통화기록", plan.tokens, 3)
        }

        SectionOrder.sort(sections)
        val elapsed = (System.nanoTime() - started) / 1_000_000L
        return SearchOutcome(raw, sections, full, elapsed, engineName, phoneDigits)
    }

    private fun addDbKind(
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

    // ---------------------------------------------------------------- 점수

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

    private fun notionScore(entry: IndexedEntry): Double = notionScore(entry.toHit())

    private fun engineLabel(): String = if (index != null) "메모리" else db.engine().uppercase()

    private class Candidate(val entry: IndexedEntry, val titleHit: Boolean, val aliasHit: Boolean = false)

    private companion object {
        const val FETCH = 60
        const val PHONE_FETCH = 60
        const val PER_KIND_CAP = 300
        const val RECENT_WEIGHT = 0.6
        const val COUNT_WEIGHT = 0.4

        val defaultComparator: Comparator<Candidate> = Comparator { a, b ->
            if (a.titleHit != b.titleHit) {
                if (a.titleHit) -1 else 1
            } else if (a.entry.lastUsed != b.entry.lastUsed) {
                if (a.entry.lastUsed > b.entry.lastUsed) -1 else 1
            } else {
                if (a.entry.modified > b.entry.modified) -1 else if (a.entry.modified < b.entry.modified) 1 else 0
            }
        }

        val appComparator: Comparator<Candidate> = Comparator { a, b ->
            AppIndexer.compareRank(
                a.aliasHit, a.titleHit, a.entry.lastUsed, a.entry.modified,
                b.aliasHit, b.titleHit, b.entry.lastUsed, b.entry.modified
            )
        }

        val phoneComparator: Comparator<Candidate> = Comparator { a, b ->
            val ka = phoneOrder(a.entry.kind)
            val kb = phoneOrder(b.entry.kind)
            if (ka != kb) ka - kb
            else if (a.entry.lastUsed != b.entry.lastUsed) {
                if (a.entry.lastUsed > b.entry.lastUsed) -1 else 1
            } else {
                if (a.entry.modified > b.entry.modified) -1 else if (a.entry.modified < b.entry.modified) 1 else 0
            }
        }

        fun phoneOrder(kind: String): Int = when (kind) {
            Kind.CONTACT -> 0
            Kind.CALL -> 1
            else -> 2
        }
    }
}

/**
 * v1.2.20(성국님 지시 "숫자만 입력 시 연락처 없어도 바로 자동 전화 걸기"):
 * 숫자만 입력했는데 **연락처 결과가 0건**이면, 결과 목록의 연락처 섹션에
 * "입력한 번호" 폴백 행([PhoneDial.fallbackHit])을 넣습니다.
 *
 *  - 연락처 결과가 1건이라도 있으면 아무것도 하지 않습니다(기존 결과를 가리지 않게).
 *  - 숫자가 아닌 검색어·2자리 이하 숫자도 아무것도 하지 않습니다([PhoneDial.digitsOnly]).
 *  - 넣었으면 그 행을 돌려줍니다(테스트용).
 */
internal fun applyPhoneFallback(
    sections: MutableList<Section>,
    full: MutableMap<String, List<Hit>>,
    query: String,
    contactResults: Int
): Hit? {
    val hit = PhoneDial.fallbackHit(query, contactResults) ?: return null
    val hits = listOf(hit)
    full[Kind.CONTACT] = hits
    sections.add(Section(Kind.CONTACT, "연락처", hits, 1))
    return hit
}
