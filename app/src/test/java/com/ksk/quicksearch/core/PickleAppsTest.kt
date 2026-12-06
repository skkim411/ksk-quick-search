package com.ksk.quicksearch.core

import com.ksk.quicksearch.index.AppIndexer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * v1.2.3: 우측 레일의 여울(메인 Pickle) 버튼이 찾을 앱을 고르는 규칙을 검증합니다.
 * 실제 기기의 설치 앱 목록 대신 이름/패키지 목록으로 확인합니다.
 */
class PickleAppsTest {

    private fun app(label: String, pkg: String) = AppIndexer.InstalledApp(label, pkg)

    @Test
    fun `라벨 점수 - 정확히 Pickle이 가장 높다`() {
        assertEquals(3, PickleApps.labelScore("Pickle"))
        assertEquals(3, PickleApps.labelScore("pickle"))
        assertEquals(3, PickleApps.labelScore("  Pickle  "))
        assertEquals(2, PickleApps.labelScore("Pickle AI 비서"))
        assertEquals(1, PickleApps.labelScore("My Pickle"))
        assertEquals(0, PickleApps.labelScore("카카오톡"))
        assertEquals(0, PickleApps.labelScore(""))
    }

    @Test
    fun `라벨이 Pickle인 앱을 찾는다`() {
        val found = PickleApps.findPackage(
            listOf(
                app("카카오톡", "com.kakao.talk"),
                app("Pickle", "com.example.mainpickle"),
                app("YouTube", "com.google.android.youtube")
            )
        )
        assertEquals("com.example.mainpickle", found)
    }

    @Test
    fun `정확히 Pickle인 앱이 여럿이면 먼저 나온 것을 고른다`() {
        val found = PickleApps.findPackage(
            listOf(
                app("Pickle", "com.first.pickle"),
                app("Pickle", "com.second.pickle")
            )
        )
        assertEquals("com.first.pickle", found)
    }

    @Test
    fun `라벨에 Pickle이 들어간 앱도 찾는다`() {
        val found = PickleApps.findPackage(listOf(app("Pickle - AI 비서", "ai.pickle.client")))
        assertEquals("ai.pickle.client", found)
    }

    @Test
    fun `라벨로 못 찾으면 패키지명에 pickle이 들어간 앱을 쓴다`() {
        val found = PickleApps.findPackage(
            listOf(
                app("비서", "com.my.pickle.app"),
                app("카카오톡", "com.kakao.talk")
            )
        )
        assertEquals("com.my.pickle.app", found)
    }

    @Test
    fun `자기 자신(올인원)은 제외한다`() {
        val found = PickleApps.findPackage(
            listOf(
                app("올인원", "com.ksk.quicksearch"),
                app("Pickle", "com.example.mainpickle")
            ),
            selfPackage = "com.ksk.quicksearch"
        )
        assertEquals("com.example.mainpickle", found)
    }

    @Test
    fun `라벨이 한글로 피클이어도 찾는다`() {
        assertEquals(3, PickleApps.labelScore("피클"))
        assertEquals(2, PickleApps.labelScore("피클 - AI 비서"))
        assertEquals("com.example.mainpickle", PickleApps.findPackage(listOf(app("피클", "com.example.mainpickle"))))
    }

    @Test
    fun `Pickle 앱이 없으면 null이다`() {
        assertNull(PickleApps.findPackage(listOf(app("카카오톡", "com.kakao.talk"))))
        assertNull(PickleApps.findPackage(emptyList()))
        assertNull(PickleApps.findPackage(listOf(app("Pickle", "com.ksk.quicksearch")), selfPackage = "com.ksk.quicksearch"))
    }

    @Test
    fun `보안폴더 패키지명은 삼성 녹스 보안폴더다`() {
        assertEquals("com.samsung.knox.securefolder", PickleApps.SECURE_FOLDER_PACKAGE)
    }
}
