package com.ksk.quicksearch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.23: 기존 사용자의 저장값을 옮기는 규칙.
 *
 *  - 버튼 순서에 남아 있는 옛 솔이 id(`securefolder`)는 **그 자리에서** 구글 할 일(`google_tasks`)이 됩니다.
 *  - 솔이 버튼 켜고 끄기 값(`bar_securefolder_enabled`)은 구글 할 일 버튼 값으로 이어받습니다
 *    (읽는 쪽은 [Prefs.settings] — 여기서는 순서·기본값만 앱 없이 확인).
 */
class PrefsButtonOrderTest {

    @Test
    fun `저장된 순서의 옛 솔이 id 는 구글 할 일 id 로 옮겨진다`() {
        val order = Prefs.parseButtonOrder("google\nsecurefolder\nmap\nspacer:1")
        assertEquals(
            listOf(SearchButtons.GOOGLE, SearchButtons.GOOGLE_TASKS, SearchButtons.MAP, "spacer:1"),
            order
        )
        assertTrue("옛 id 는 남지 않습니다", order.none { it == SearchButtons.LEGACY_SECURE_FOLDER })
    }

    @Test
    fun `저장할 때도 옛 솔이 id 를 구글 할 일로 바꾸고 중복을 지운다`() {
        assertEquals(
            listOf(SearchButtons.GOOGLE_TASKS, SearchButtons.GOOGLE),
            Prefs.normalizeOrder(
                listOf(SearchButtons.LEGACY_SECURE_FOLDER, SearchButtons.GOOGLE_TASKS, SearchButtons.GOOGLE)
            )
        )
        assertEquals(
            "탭·줄바꿈은 공백으로 바꿉니다",
            listOf("google_tasks"),
            Prefs.normalizeOrder(listOf(" google_tasks\t"))
        )
    }

    @Test
    fun `기본 설정에는 구글 할 일이 켜져 있고 주소는 여울 웹앱이다`() {
        val settings = AppSettings()
        assertTrue(settings.googleTasksBarEnabled)
        assertEquals(GoogleTasks.DEFAULT_URL, settings.googleTasksUrl)
        assertEquals("", settings.googleTasksToken)
    }

    @Test
    fun `레일 기본 순서는 솔이 대신 구글 할 일이 마지막에 온다`() {
        assertEquals(
            listOf(
                SearchButtons.GOOGLE, SearchButtons.MAP, SearchButtons.STOCK, SearchButtons.SHOP,
                SearchButtons.LAW, SearchButtons.PICKLE, SearchButtons.GOOGLE_TASKS
            ),
            SearchButtons.ALL
        )
        assertTrue("옛 솔이 id 는 기본 목록에 없습니다", !SearchButtons.ALL.contains(SearchButtons.LEGACY_SECURE_FOLDER))
    }
}
