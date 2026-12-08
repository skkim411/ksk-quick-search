package com.ksk.quicksearch.ui

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.ksk.quicksearch.R
import com.ksk.quicksearch.core.AppSettings
import com.ksk.quicksearch.core.SearchButtons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.2.10: 우측 레일 버튼 목록을 만드는 규칙을 화면 없이 확인합니다.
 *
 * 성국님 요청 1) 국가법령정보 버튼은 **설치 앱 아이콘·글자 대신 대한민국 정부 상징(태극)** 을 써야 합니다.
 * 이 규칙이 [SearchRoute] 안에만 있으면 화면을 띄우지 않고는 확인할 수 없어, 같은 규칙을
 * [buildRailSpecs] 로 꺼내 여기서 못 박아 둡니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RailSpecsTest {

    private val context: Application = ApplicationProvider.getApplicationContext()

    private fun specs(
        settings: AppSettings = AppSettings(),
        query: String = "민원",
        picklePackage: String? = null,
        pickleKnown: Boolean = false
    ): List<SearchButtonSpec> =
        buildRailSpecs(context, settings, query, picklePackage, pickleKnown)

    private fun law(specs: List<SearchButtonSpec>): SearchButtonSpec =
        specs.first { it.id == SearchButtons.LAW }

    @Test
    fun `국가법령정보는 설치 앱 아이콘 대신 정부 상징 태극을 쓴다`() {
        val spec = law(specs())
        assertEquals("태극 벡터를 써야 합니다", R.drawable.ic_gov_kr, spec.iconRes)
        assertTrue("설치 앱 아이콘 후보를 두면 앱 아이콘이 이깁니다", spec.appPackages.isEmpty())
        assertTrue("원형 버튼을 가득 채워 그려야 합니다", spec.fullBleed)
        assertEquals("벡터의 빨강·파랑 그대로 그려야 합니다", Color.Unspecified, spec.iconTint)
        assertEquals("설정 화면 이름은 그대로입니다", "국가법령정보 검색", spec.label)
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
        val government = specs().filter { it.iconRes == R.drawable.ic_gov_kr }
        assertEquals("태극을 쓰는 버튼은 국가법령정보 하나뿐이어야 합니다", 1, government.size)
        assertEquals(SearchButtons.LAW, government.first().id)
        // 다른 버튼들의 아이콘·색은 v1.2.9 그대로입니다.
        assertEquals(R.drawable.ic_google, specs().first { it.id == SearchButtons.GOOGLE }.iconRes)
        assertEquals(R.drawable.ic_naver_map, specs().first { it.id == SearchButtons.MAP }.iconRes)
    }

    @Test
    fun `국가법령정보를 끄면 레일에서 빠진다`() {
        val ids = specs(AppSettings(lawBarEnabled = false)).map { it.id }
        assertFalse(ids.contains(SearchButtons.LAW))
    }

    @Test
    fun `피클 앱을 찾기 전에는 여울·솔이가 빈 자리로 기다린다`() {
        val pending = specs(pickleKnown = false)
        assertTrue(pending.first { it.id == SearchButtons.PICKLE }.iconPending)
        assertTrue(pending.first { it.id == SearchButtons.SECURE_FOLDER }.iconPending)

        // 찾았지만 미설치(picklePackage = null)면 기다리지 않고 `ㅍ`·`ㄹ` 폴백을 씁니다.
        val known = specs(pickleKnown = true)
        assertFalse(known.first { it.id == SearchButtons.PICKLE }.iconPending)
        assertFalse(known.first { it.id == SearchButtons.SECURE_FOLDER }.iconPending)
    }

    @Test
    fun `피클 앱을 찾으면 여울·솔이 아이콘 패키지로 그 앱을 쓴다`() {
        val spec = specs(picklePackage = "com.pickle.app", pickleKnown = true)
            .first { it.id == SearchButtons.PICKLE }
        assertEquals(listOf("com.pickle.app"), spec.appPackages)
        assertNotNull("여울 색(연분홍)을 그대로 씁니다", spec.appIconTint)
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
