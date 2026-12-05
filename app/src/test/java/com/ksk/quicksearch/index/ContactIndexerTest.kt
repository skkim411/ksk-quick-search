package com.ksk.quicksearch.index

import com.ksk.quicksearch.core.Chosung
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.data.HitSeed
import com.ksk.quicksearch.index.ContactIndexer.ContactRecord
import com.ksk.quicksearch.index.ContactIndexer.PhoneNumber
import com.ksk.quicksearch.search.IndexedEntry
import com.ksk.quicksearch.search.QueryMatcher
import com.ksk.quicksearch.search.SearchQueryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.1.5 연락처 색인 단위 테스트.
 *
 *  - 번호가 없는 연락처도 이름 · 이메일 · 메모가 있으면 색인된다
 *  - 모든 번호 · 이메일 · 메모가 검색 본문에 들어간다
 *  - 주 번호가 `ref`(전화 · 문자 버튼용)로, 카톡 URI가 `extra`로 간다
 *  - 만든 색인이 실제 검색 파이프라인(IndexedEntry + QueryMatcher)에서 걸린다
 */
class ContactIndexerTest {

    private fun record(
        id: Long = 1L,
        name: String = "",
        numbers: List<PhoneNumber> = emptyList(),
        emails: List<String> = emptyList(),
        note: String = "",
        kakao: String = ""
    ) = ContactRecord(id, name, numbers, emails, note, kakao)

    // ---------------------------------------------------------------- 1) 색인 대상

    @Test
    fun `번호가 없어도 이름이 있으면 색인한다`() {
        val seed = ContactIndexer.seed(record(id = 11, name = "김철수"))
        assertNotNull(seed)
        assertEquals("contact:11", seed!!.sourceKey)
        assertEquals("김철수", seed.title)
        assertEquals("", seed.ref)
        assertEquals("번호 없음", seed.subtitle)
    }

    @Test
    fun `번호가 없어도 이메일만 있으면 색인한다`() {
        val seed = ContactIndexer.seed(record(id = 12, name = "이영희", emails = listOf("yh@example.com")))
        assertNotNull(seed)
        assertEquals("", seed!!.ref)
        assertTrue(seed.body.contains("yh@example.com"))
        assertEquals("yh@example.com", seed.subtitle)
    }

    @Test
    fun `번호가 없어도 메모만 있으면 색인한다`() {
        val seed = ContactIndexer.seed(record(id = 13, name = "박민수", note = "협력사 담당자, 오후 연락"))
        assertNotNull(seed)
        assertEquals("", seed!!.ref)
        assertTrue(seed.body.contains("협력사 담당자"))
        assertTrue(seed.subtitle.contains("협력사 담당자"))
    }

    @Test
    fun `이름 번호 이메일 메모가 모두 비면 색인하지 않는다`() {
        assertNull(ContactIndexer.seed(record(id = 14, name = "   ")))
        assertNull(ContactIndexer.seed(record(id = 15, name = "", numbers = listOf(PhoneNumber("  ")))))
        assertEquals(0, ContactIndexer.seeds(listOf(record(id = 16), record(id = 17))).size)
    }

    // ---------------------------------------------------------------- 2) 번호 · 이메일 · 메모

    @Test
    fun `모든 번호와 숫자열이 본문에 들어간다`() {
        val seed = ContactIndexer.seed(
            record(
                id = 21,
                name = "홍길동",
                numbers = listOf(
                    PhoneNumber("010-1111-2222", primary = true, superPrimary = true),
                    PhoneNumber("02-333-4444")
                )
            )
        )!!
        assertEquals("010-1111-2222", seed.ref)
        assertTrue(seed.body.contains("010-1111-2222"))
        assertTrue(seed.body.contains("02-333-4444"))
        assertTrue(seed.body.contains("01011112222"))
        assertTrue(seed.body.contains("023334444"))
        assertEquals("010-1111-2222 외 1", seed.subtitle)
    }

    @Test
    fun `슈퍼 주 번호가 주 번호보다 먼저 대표 번호가 된다`() {
        val primary = ContactIndexer.primaryNumberOf(
            listOf(
                PhoneNumber("010-0000-0001", primary = true, superPrimary = false),
                PhoneNumber("010-0000-0002", primary = false, superPrimary = true)
            )
        )
        assertEquals("010-0000-0002", primary)
    }

    @Test
    fun `주 번호가 없으면 첫 번호를 대표 번호로 쓴다`() {
        assertEquals(
            "010-9999-0000",
            ContactIndexer.primaryNumberOf(listOf(PhoneNumber("010-9999-0000"), PhoneNumber("010-8888-0000")))
        )
    }

    @Test
    fun `이메일도 본문에 들어간다`() {
        val seed = ContactIndexer.seed(
            record(id = 22, name = "최수진", numbers = listOf(PhoneNumber("010-5555-6666")), emails = listOf("sj@corp.co.kr"))
        )!!
        assertTrue(seed.body.contains("sj@corp.co.kr"))
    }

    @Test
    fun `메모는 줄바꿈을 한 칸으로 줄이고 300자까지만 담는다`() {
        val longNote = "첫째 줄\n둘째   줄\t셋째 " + "가".repeat(400)
        val seed = ContactIndexer.seed(record(id = 23, name = "메모많음", note = longNote))!!
        val stored = seed.body.removePrefix("메모많음").trim()
        assertEquals(ContactIndexer.NOTE_LIMIT, stored.length)
        assertTrue(stored.startsWith("첫째 줄 둘째 줄 셋째 가"))
        assertTrue(!stored.contains("\n"))
    }

    @Test
    fun `부제의 메모 요약은 40자에서 자른다`() {
        val note = "가".repeat(60)
        val summary = ContactIndexer.noteSummary(note)
        assertEquals(ContactIndexer.NOTE_SUMMARY_LIMIT + 1, summary.length)
        assertTrue(summary.endsWith("…"))
    }

    @Test
    fun `메모가 짧으면 부제에 번호와 함께 보인다`() {
        val seed = ContactIndexer.seed(
            record(id = 24, name = "정다은", numbers = listOf(PhoneNumber("010-7777-8888")), note = "치과 예약")
        )!!
        assertEquals("010-7777-8888 · 치과 예약", seed.subtitle)
    }

    // ---------------------------------------------------------------- 3) 제목 · 참조

    @Test
    fun `이름이 없으면 번호를 제목으로 쓴다`() {
        val seed = ContactIndexer.seed(record(id = 31, numbers = listOf(PhoneNumber("010-1234-5678"))))!!
        assertEquals("010-1234-5678", seed.title)
        assertEquals("010-1234-5678", seed.ref)
    }

    @Test
    fun `이름도 번호도 없으면 이메일을 제목으로 쓴다`() {
        val seed = ContactIndexer.seed(record(id = 32, emails = listOf("only@mail.com")))!!
        assertEquals("only@mail.com", seed.title)
    }

    @Test
    fun `카톡 데이터 URI는 extra로 보존된다`() {
        val uri = "content://com.android.contacts/data/9876"
        val seed = ContactIndexer.seed(record(id = 33, name = "카톡친구", kakao = " $uri "))!!
        assertEquals(uri, seed.extra)
    }

    @Test
    fun `본문 상한을 넘지 않는다`() {
        val seed = ContactIndexer.seed(
            record(
                id = 34,
                name = "상한검사",
                numbers = (1..30).map { PhoneNumber("010-0000-" + it.toString().padStart(4, '0')) },
                emails = (1..10).map { "user$it@example.com" },
                note = "나".repeat(300)
            )
        )!!
        assertTrue(seed.body.length <= ContactIndexer.BODY_LIMIT)
    }

    // ---------------------------------------------------------------- 4) 실제 검색 파이프라인

    private fun entry(id: Long, seed: HitSeed): IndexedEntry = IndexedEntry(
        Hit(id, "contact", seed.sourceKey, seed.title, seed.subtitle, seed.body, seed.ref, seed.extra, 0L, 0, 0L, 0.0)
    )

    private fun matches(query: String, entry: IndexedEntry): Boolean {
        val tokens = QueryMatcher.tokens(SearchQueryParser.parse(query))
        return QueryMatcher.matchesAll(entry, tokens)
    }

    @Test
    fun `메모 낱말로 연락처가 검색된다`() {
        val seed = ContactIndexer.seed(record(id = 41, name = "김성국", note = "고양시청 행정민원팀"))!!
        val entry = entry(1, seed)
        assertTrue(matches("행정민원", entry))
        assertTrue(matches("고양시청", entry))
        assertTrue(matches("김성국", entry))
    }

    @Test
    fun `번호가 없는 연락처도 이름 초성으로 검색된다`() {
        val seed = ContactIndexer.seed(record(id = 42, name = "홍길동", emails = listOf("hd@mail.com")))!!
        val entry = entry(2, seed)
        assertEquals("ㅎㄱㄷ", Chosung.toChosung("홍길동"))
        assertTrue(matches("ㅎㄱㄷ", entry))
        assertTrue(matches("mail.com", entry))
    }

    @Test
    fun `두 번째 번호의 숫자열로도 검색된다`() {
        val seed = ContactIndexer.seed(
            record(
                id = 43,
                name = "번호둘",
                numbers = listOf(PhoneNumber("010-1111-2222", primary = true), PhoneNumber("031-777-8888"))
            )
        )!!
        assertTrue(matches("0317778888", entry(3, seed)))
    }

    @Test
    fun `여러 연락처를 한 번에 색인하고 순서를 유지한다`() {
        val seeds = ContactIndexer.seeds(
            listOf(
                record(id = 51, name = "가나다"),
                record(id = 52, name = ""),
                record(id = 53, name = "라마바", note = "메모만")
            )
        )
        assertEquals(2, seeds.size)
        assertEquals("contact:51", seeds[0].sourceKey)
        assertEquals("contact:53", seeds[1].sourceKey)
    }

    @Test
    fun `3000건 연락처 색인 변환이 빠르다`() {
        val records = (1..3000).map { index ->
            ContactRecord(
                contactId = index.toLong(),
                name = "연락처$index",
                numbers = listOf(
                    PhoneNumber("010-" + (1000 + index % 9000) + "-" + (1000 + index % 8000), primary = true),
                    PhoneNumber("02-" + (300 + index % 600) + "-" + (1000 + index % 9000))
                ),
                emails = listOf("user$index@example.com"),
                note = "메모 $index — 업무 연락처, 오후 통화"
            )
        }
        val started = System.nanoTime()
        val seeds = ContactIndexer.seeds(records)
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertEquals(3000, seeds.size)
        assertTrue("색인 변환 ${elapsedMs}ms", elapsedMs < 500)
        assertTrue(seeds.all { it.body.contains("user") && it.body.contains("메모") })
    }
}
