package com.ksk.quicksearch.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.1.5 "전체 보기" 기본 이름순 정렬 테스트.
 *  - 한글은 가나다, 영문은 ABC 순
 *  - 같은 제목은 부제로 순서를 고정(결정적)
 *  - 결과 목록이 작으면 그대로 돌려준다
 */
class HitSortTest {

    private fun hit(id: Long, title: String, subtitle: String = "", kind: String = "contact"): Hit =
        Hit(id, kind, "contact:$id", title, subtitle, title + " " + subtitle, "", "", 0L, 0, 0L, 0.0)

    private fun titles(hits: List<Hit>): List<String> = hits.map { it.title }

    @Test
    fun `한글 이름은 가나다 순으로 정렬된다`() {
        val hits = listOf(
            hit(1, "김성국"),
            hit(2, "강나래"),
            hit(3, "나은"),
            hit(4, "가은"),
            hit(5, "박민수")
        )
        assertEquals(listOf("가은", "강나래", "김성국", "나은", "박민수"), titles(HitSort.byName(hits)))
    }

    @Test
    fun `영문 이름은 ABC 순으로 정렬되고 대소문자는 무시된다`() {
        val hits = listOf(hit(1, "charlie"), hit(2, "Alice"), hit(3, "bob"), hit(4, "David"))
        assertEquals(listOf("Alice", "bob", "charlie", "David"), titles(HitSort.byName(hits)))
    }

    @Test
    fun `같은 이름은 부제로 순서가 고정된다`() {
        val hits = listOf(
            hit(1, "김성국", "010-3333-3333"),
            hit(2, "김성국", "010-1111-1111"),
            hit(3, "김성국", "010-2222-2222")
        )
        val sorted = HitSort.byName(hits)
        assertEquals(listOf("010-1111-1111", "010-2222-2222", "010-3333-3333"), sorted.map { it.subtitle })
    }

    @Test
    fun `한글과 영문이 섞여도 순서가 안정적이다`() {
        val hits = listOf(hit(1, "Kim"), hit(2, "김성국"), hit(3, "가은"), hit(4, "Alice"))
        val sorted = HitSort.byName(hits)
        assertEquals(4, sorted.size)
        // 두 번 정렬해도 결과가 같아야 합니다(Comparator가 일관적).
        assertEquals(titles(sorted), titles(HitSort.byName(sorted)))
        assertTrue(sorted.indexOf(hit(3, "가은")) >= 0)
    }

    @Test
    fun `한 건 이하 목록은 그대로 돌려준다`() {
        val empty = emptyList<Hit>()
        assertSame(empty, HitSort.byName(empty))
        val one = listOf(hit(1, "하나"))
        assertSame(one, HitSort.byName(one))
    }

    @Test
    fun `3000건 전체 보기 정렬이 빠르다`() {
        val hits = (0 until 3000).map { index ->
            hit(index.toLong() + 1, "연락처" + index.toString().padStart(4, '0'))
        }.reversed()
        val started = System.nanoTime()
        val sorted = HitSort.byName(hits)
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertEquals(3000, sorted.size)
        assertTrue("정렬 ${elapsedMs}ms", elapsedMs < 1500)
        assertEquals("연락처0000", sorted.first().title)
        assertEquals("연락처2999", sorted.last().title)
    }
}
