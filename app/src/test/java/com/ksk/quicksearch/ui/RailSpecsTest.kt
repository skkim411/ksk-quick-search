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
    fun `솔이는 내장한 캐릭터 아이콘을 그대로 쓴다`() {
        val soli = spec(specs(), SearchButtons.SECURE_FOLDER)
        assertEquals("노션에서 받은 솔이 아이콘", R.drawable.ic_pickle_sol, soli.iconRes)
        assertTrue("원형 아이콘을 버튼 가득 그려야 합니다", soli.fullBleed)
        assertEquals("색을 입히지 않고 원본 그대로", Color.Unspecified, soli.iconTint)
        assertTrue("폰의 피클 앱 아이콘을 읽지 않습니다", soli.appPackages.isEmpty())
        assertFalse("아이콘을 기다리지 않습니다(첫 프레임부터 그림)", soli.iconPending)
        assertEquals("솔이 포인트 색은 그대로 둡니다", com.ksk.quicksearch.ui.theme.SoliSky, soli.color)
    }

    @Test
    fun `여울·솔이 아이콘은 서로 다르고 다른 버튼과 겹치지 않는다`() {
        val all = specs()
        val yeoul = spec(all, SearchButtons.PICKLE).iconRes
        val soli = spec(all, SearchButtons.SECURE_FOLDER).iconRes
        assertTrue("여울·솔이 아이콘이 서로 달라야 합니다", yeoul != soli)
        val sameAsAvatars = all.filter { it.iconRes == yeoul || it.iconRes == soli }
        assertEquals("캐릭터 아이콘을 쓰는 버튼은 여울·솔이 둘뿐입니다", 2, sameAsAvatars.size)
    }

    @Test
    fun `국가법령정보 버튼은 기본 순서를 그대로 지킨다`() {
        val ids = specs().map { it.id }
        assertEquals(
            listOf(
                SearchButtons.GOOGLE, SearchButtons.MAP, SearchButtons.STOCK, SearchButtons.SHOP,
                SearchButtons.LAW, SearchButtons.PICKLE, SearchButtons.SECURE_FOLDER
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
    fun `여울·솔이를 끄면 레일에서 빠진다`() {
        val ids = specs(AppSettings(pickleBarEnabled = false, secureFolderBarEnabled = false)).map { it.id }
        assertFalse(ids.contains(SearchButtons.PICKLE))
        assertFalse(ids.contains(SearchButtons.SECURE_FOLDER))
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
