package com.ksk.quicksearch.ui

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.ksk.quicksearch.R
import com.ksk.quicksearch.core.AppSettings
import com.ksk.quicksearch.core.SearchButtons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.2.10: 우측 레일 버튼 목록을 만드는 규칙을 화면 없이 확인합니다.
 *
 *  - 국가법령정보 버튼은 **설치 앱 아이콘·글자 대신 대한민국 정부 상징(태극)** 을 씁니다.
 *  - v1.2.14: 여울·솔이 버튼은 폰의 피클 앱 아이콘을 읽지 않고 **앱에 내장한 캐릭터 아이콘**을 씁니다.
 *    (설치 여부·색 변환·읽는 중 대기와 무관하게 첫 프레임부터 같은 그림)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RailSpecsTest {

    private val context: Application = ApplicationProvider.getApplicationContext()

    private fun specs(
        settings: AppSettings = AppSettings(),
        query: String = "민원"
    ): List<SearchButtonSpec> = buildRailSpecs(context, settings, query)

    private fun spec(specs: List<SearchButtonSpec>, id: String): SearchButtonSpec =
        specs.first { it.id == id }

    @Test
    fun `국가법령정보는 설치 앱 아이콘 대신 정부 상징 태극을 쓴다`() {
        val law = spec(specs(), SearchButtons.LAW)
        assertEquals("태극 벡터를 써야 합니다", R.drawable.ic_gov_kr, law.iconRes)
        assertTrue("설치 앱 아이콘 후보를 두면 앱 아이콘이 이깁니다", law.appPackages.isEmpty())
        assertTrue("원형 버튼을 가득 채워 그려야 합니다", law.fullBleed)
        assertEquals("벡터의 빨강·파랑 그대로 그려야 합니다", Color.Unspecified, law.iconTint)
        assertEquals("설정 화면 이름은 그대로입니다", "국가법령정보 검색", law.label)
    }

    @Test
    fun `여울은 내장한 캐릭터 아이콘을 그대로 쓴다`() {
        val yeoul = spec(specs(), SearchButtons.PICKLE)
        assertEquals("노션에서 받은 여울이 아이콘", R.drawable.ic_pickle_yeoul, yeoul.iconRes)
        assertTrue("원형 아이콘을 버튼 가득 그려야 합니다", yeoul.fullBleed)
        assertEquals("색을 입히지 않고 원본 그대로", Color.Unspecified, yeoul.iconTint)
        assertTrue("폰의 피클 앱 아이콘을 읽지 않습니다", yeoul.appPackages.isEmpty())
        assertFalse("아이콘을 기다리지 않습니다(첫 프레임부터 그림)", yeoul.iconPending)
        assertEquals("여울 포인트 색은 그대로 둡니다", com.ksk.quicksearch.ui.theme.YeoulPink, yeoul.color)
    }

    @Test
    fun `구글 할 일은 솔이 자리에 들어가고 다른 버튼과 아이콘이 다르다`() {
        val task = spec(specs(), SearchButtons.GOOGLE_TASKS)
        assertEquals("구글 할 일 벡터를 써야 합니다", R.drawable.ic_google_tasks, task.iconRes)
        assertTrue("설치 앱 아이콘을 읽지 않습니다", task.appPackages.isEmpty())
        assertEquals("구글 할 일 파랑", com.ksk.quicksearch.ui.theme.GoogleTasksBlue, task.color)
        assertEquals("버튼 색을 그대로 입힙니다", task.color, task.iconTint)
        assertFalse("외곽선 없는 가득 채우기가 아닙니다(다른 버튼과 같은 원형 라인)", task.fullBleed)
        assertEquals("버튼 설명", "구글 할 일에 등록", task.label)
        // 누르면 검색어가 그대로 넘어갑니다(화면은 그 문구를 백그라운드로 보냅니다).
        var sent: String? = null
        val pushed = buildRailSpecs(context, AppSettings(), "수도요금 납부") { sent = it }
        pushed.first { it.id == SearchButtons.GOOGLE_TASKS }.onClick()
        assertEquals("수도요금 납부", sent)
    }

    @Test
    fun `여울과 구글 할 일 아이콘은 서로 다르고 다른 버튼과 겹치지 않는다`() {
        val all = specs()
        val yeoul = spec(all, SearchButtons.PICKLE).iconRes
        val task = spec(all, SearchButtons.GOOGLE_TASKS).iconRes
        assertTrue("여울·구글 할 일 아이콘이 서로 달라야 합니다", yeoul != task)
        val same = all.filter { it.iconRes == yeoul || it.iconRes == task }
        assertEquals("이 두 아이콘을 쓰는 버튼만 둘입니다", 2, same.size)
    }

    @Test
    fun `국가법령정보 버튼은 기본 순서를 그대로 지킨다`() {
        val ids = specs().map { it.id }
        assertEquals(
            listOf(
                SearchButtons.GOOGLE, SearchButtons.MAP, SearchButtons.STOCK, SearchButtons.SHOP,
                SearchButtons.LAW, SearchButtons.PICKLE, SearchButtons.GOOGLE_TASKS
            ),
            ids
        )
    }

    @Test
    fun `국가법령정보만 정부 상징을 쓰고 다른 버튼은 그대로다`() {
        val all = specs()
        val government = all.filter { it.iconRes == R.drawable.ic_gov_kr }
        assertEquals("태극을 쓰는 버튼은 국가법령정보 하나뿐이어야 합니다", 1, government.size)
        assertEquals(SearchButtons.LAW, government.first().id)
        // 다른 버튼들의 아이콘·색은 그대로입니다.
        assertEquals(R.drawable.ic_google, spec(all, SearchButtons.GOOGLE).iconRes)
        assertEquals(R.drawable.ic_naver_map, spec(all, SearchButtons.MAP).iconRes)
    }

    @Test
    fun `국가법령정보를 끄면 레일에서 빠진다`() {
        val ids = specs(AppSettings(lawBarEnabled = false)).map { it.id }
        assertFalse(ids.contains(SearchButtons.LAW))
    }

    @Test
    fun `여울·구글 할 일을 끄면 레일에서 빠진다`() {
        val ids = specs(AppSettings(pickleBarEnabled = false, googleTasksBarEnabled = false)).map { it.id }
        assertFalse(ids.contains(SearchButtons.PICKLE))
        assertFalse(ids.contains(SearchButtons.GOOGLE_TASKS))
    }

    @Test
    fun `설정에서 켠 검색 앱은 레일 뒤에 붙는다`() {
        val settings = AppSettings(
            searchApps = listOf(
                com.ksk.quicksearch.core.SearchableAppScanner.App(
                    label = "유튜브",
                    packageName = SearchButtons.YOUTUBE_PACKAGE,
                    mode = "query",
                    deepLink = ""
                )
            )
        )
        val ids = specs(settings).map { it.id }
        assertEquals(SearchButtons.appId(SearchButtons.YOUTUBE_PACKAGE), ids.last())
    }
}
