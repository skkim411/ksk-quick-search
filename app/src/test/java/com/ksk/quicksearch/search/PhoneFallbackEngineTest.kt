package com.ksk.quicksearch.search

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.PhoneDial
import com.ksk.quicksearch.data.HitSeed
import com.ksk.quicksearch.data.SearchDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.2.20(성국님 지시 "숫자만 입력 시 연락처 없어도 바로 자동 전화 걸기") — 실제 검색 파이프라인 확인.
 *
 *  - 연락처에 **없는** 번호를 치면 연락처 섹션에 "입력한 번호" 폴백 행이 생깁니다.
 *  - 연락처에 **있는** 번호를 치면(전화·문자 섹션에 그 연락처가 뜨면) 폴백 행을 만들지 않습니다.
 *  - 숫자가 아닌 검색어에는 폴백 행이 없습니다.
 */
@RunWith(RobolectricTestRunner::class)
// 앱 클래스(QuickSearchApp)를 그대로 띄우면 WorkManager 초기화가 없어 실패하므로, 색인 DB만 쓰는
// 다른 Robolectric 테스트처럼 순수 Application 으로 띄웁니다.
@Config(sdk = [34], application = Application::class)
class PhoneFallbackEngineTest {

    private lateinit var database: SearchDatabase
    private lateinit var engine: SearchEngine

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = SearchDatabase.get(context)
        engine = SearchEngine(database)
        database.replaceKind(Kind.CONTACT, emptySequence())
    }

    /** 연락처 색인을 `이름 to 번호` 목록으로 새로 채웁니다. */
    private fun indexContacts(vararg contacts: Pair<String, String>) {
        database.replaceKind(
            Kind.CONTACT,
            contacts.asSequence().mapIndexed { index, (name, number) ->
                val digits = number.filter { it.isDigit() }
                HitSeed(
                    sourceKey = "contact:" + (index + 1) + ":" + digits,
                    title = name,
                    subtitle = number,
                    body = number,
                    ref = number
                )
            }
        )
    }

    private fun fallbackHits(outcome: SearchOutcome) =
        outcome.sections.flatMap { it.hits }.filter { PhoneDial.isFallback(it.sourceKey) }

    @Test
    fun `연락처에 없는 번호를 치면 입력한 번호 행이 생긴다`() = runBlocking {
        indexContacts("김철수" to "010-1111-2222")

        val outcome = engine.search("01099998888")

        val section = outcome.sections.firstOrNull { it.kind == Kind.CONTACT }
        assertNotNull("연락처 섹션에 폴백 행이 있어야 합니다", section)
        val hit = section!!.hits.first()
        assertEquals("01099998888", hit.title)
        assertEquals("입력한 번호로 바로 전화 걸기", hit.subtitle)
        assertEquals("01099998888", hit.ref)
        assertTrue(PhoneDial.isFallback(hit.sourceKey))
        // 번호가 연락처에 없으니 전화·문자 섹션은 비어 있어야 합니다.
        assertEquals(null, outcome.sections.firstOrNull { it.kind == Kind.PHONE_SECTION })
    }

    @Test
    fun `하이픈을 넣어 쳐도 숫자만 남겨 폴백 행을 만든다`() = runBlocking {
        indexContacts("김철수" to "010-1111-2222")

        val outcome = engine.search("010-9999-8888")

        val hit = fallbackHits(outcome).single()
        assertEquals("01099998888", hit.title)
        assertEquals("01099998888", hit.ref)
    }

    @Test
    fun `연락처에 있는 번호를 치면 폴백 행을 만들지 않는다`() = runBlocking {
        indexContacts("김철수" to "010-9999-8888")

        val outcome = engine.search("01099998888")

        assertTrue("연락처가 있으면 폴백 행이 없어야 합니다", fallbackHits(outcome).isEmpty())
        val phone = outcome.sections.firstOrNull { it.kind == Kind.PHONE_SECTION }
        assertNotNull("연락처가 걸린 전화·문자 섹션이 있어야 합니다", phone)
        assertTrue(phone!!.hits.any { it.kind == Kind.CONTACT })
    }

    @Test
    fun `연락처가 있어도 그 숫자와 다른 번호면 폴백 행이 생긴다`() = runBlocking {
        indexContacts("김철수" to "010-1111-2222", "이영희" to "010-3333-4444")

        val outcome = engine.search("01099998888")

        assertEquals("01099998888", fallbackHits(outcome).single().title)
    }

    @Test
    fun `숫자가 아닌 검색어에는 폴백 행이 없다`() = runBlocking {
        indexContacts("김철수" to "010-1111-2222")

        val outcome = engine.search("김철수")

        assertFalse(fallbackHits(outcome).isNotEmpty())
        assertTrue(outcome.sections.any { it.kind == Kind.CONTACT })
    }

    @Test
    fun `두 자리 숫자에는 폴백 행이 없다`() = runBlocking {
        indexContacts("김철수" to "010-1111-2222")

        val outcome = engine.search("12")

        assertTrue(fallbackHits(outcome).isEmpty())
    }
}
