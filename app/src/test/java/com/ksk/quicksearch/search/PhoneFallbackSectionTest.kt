package com.ksk.quicksearch.search

import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.PhoneDial
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.data.Section
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.20: "입력한 번호" 폴백 행을 결과 섹션에 넣는 규칙([applyPhoneFallback]) 단위 테스트.
 *
 *  - 연락처 결과 0건 + 숫자만 입력 → 연락처 섹션에 폴백 행 1건
 *  - 연락처 결과가 1건이라도 있으면 → 아무것도 넣지 않는다
 *  - 섹션 순서([SectionOrder])가 폴백 행을 연락처 자리(앱 다음)에 둔다
 */
class PhoneFallbackSectionTest {

    private fun existingContact(): Section {
        val hit = Hit(
            id = 7L,
            kind = Kind.CONTACT,
            sourceKey = "contact:7:01011112222",
            title = "김철수",
            subtitle = "010-1111-2222",
            body = "010-1111-2222",
            ref = "010-1111-2222",
            extra = "",
            modified = 0L,
            searchCount = 0,
            lastUsed = 0L,
            rank = 0.0
        )
        return Section(Kind.CONTACT, "연락처", listOf(hit), 1)
    }

    @Test
    fun `연락처 결과가 없으면 연락처 섹션에 폴백 행을 넣는다`() {
        val sections = mutableListOf<Section>()
        val full = LinkedHashMap<String, List<Hit>>()

        val hit = applyPhoneFallback(sections, full, "01012345678", contactResults = 0)

        assertNotNull(hit)
        assertEquals(1, sections.size)
        assertEquals(Kind.CONTACT, sections[0].kind)
        assertEquals("연락처", sections[0].title)
        assertEquals(1, sections[0].total)
        assertEquals(1, sections[0].hits.size)
        assertEquals("01012345678", sections[0].hits[0].title)
        assertEquals("입력한 번호로 바로 전화 걸기", sections[0].hits[0].subtitle)
        assertEquals(1, full[Kind.CONTACT]?.size)
    }

    @Test
    fun `연락처 결과가 있으면 폴백 행을 넣지 않는다`() {
        val sections = mutableListOf(existingContact())
        val full = LinkedHashMap<String, List<Hit>>()
        full[Kind.CONTACT] = sections[0].hits

        val hit = applyPhoneFallback(sections, full, "01012345678", contactResults = 1)

        assertNull(hit)
        assertEquals(1, sections.size)
        assertEquals(1, sections[0].hits.size)
        assertEquals("김철수", sections[0].hits[0].title)
    }

    @Test
    fun `숫자가 아닌 검색어에는 폴백 행을 넣지 않는다`() {
        val sections = mutableListOf<Section>()
        val full = LinkedHashMap<String, List<Hit>>()

        assertNull(applyPhoneFallback(sections, full, "김철수", contactResults = 0))
        assertTrue(sections.isEmpty())
        assertNull(full[Kind.CONTACT])
    }

    @Test
    fun `폴백 행은 섹션 순서에서 연락처 자리에 선다`() {
        val sections = mutableListOf<Section>()
        val full = LinkedHashMap<String, List<Hit>>()
        // 앱 섹션이 먼저 있는 상태에서 폴백 행을 넣고 정렬합니다.
        sections.add(Section(Kind.APP, "앱", emptyList(), 0))
        applyPhoneFallback(sections, full, "119", contactResults = 0)

        SectionOrder.sort(sections)

        assertEquals(listOf(Kind.APP, Kind.CONTACT), sections.map { it.kind })
        assertEquals("119", sections[1].hits[0].title)
        assertTrue(PhoneDial.isFallback(sections[1].hits[0].sourceKey))
        assertFalse(PhoneDial.isFallback(existingContact().hits[0].sourceKey))
    }
}
