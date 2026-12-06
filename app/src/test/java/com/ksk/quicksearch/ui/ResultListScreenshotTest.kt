package com.ksk.quicksearch.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.ui.theme.KskTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * v1.2.6: 소제목(구분선이 아이콘 끝선에 붙는지)·결과 행(박스 없음)·전체 보기(박스 없이 우측 정렬)를
 * 실제 Compose 로 그려 PNG 로 남겨 눈과 픽셀 값으로 확인합니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ResultListScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun hit(kind: String, id: Long, title: String, sub: String) = Hit(
        id = id,
        kind = kind,
        sourceKey = kind + "-" + id,
        title = title,
        subtitle = sub,
        body = "",
        ref = "",
        extra = "",
        modified = 0L,
        searchCount = 0,
        lastUsed = 0L,
        rank = 1.0
    )

    private fun save(name: String) {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(
            view.width.coerceAtLeast(1),
            view.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        view.draw(Canvas(bitmap))
        val file = File("build/test-artifacts/$name.png").apply { parentFile?.mkdirs() }
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(file.length() > 0)
    }

    @Test
    fun `소제목 구분선과 결과 행`() {
        val sections = listOf(
            Kind.PHONE_SECTION to "전화·문자",
            Kind.APP to "앱",
            Kind.CONTACT to "연락처",
            Kind.NOTION to "노션",
            Kind.DRIVE to "드라이브",
            Kind.BOOKMARK to "북마크",
            Kind.FILE to "파일",
            Kind.SMS to "문자",
            Kind.CALL to "통화기록"
        )
        composeRule.setContent {
            KskTheme {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF121212))
                        .padding(start = 12.dp, end = 12.dp)
                ) {
                    sections.forEachIndexed { index, (kind, title) ->
                        SectionHeader(
                            title = title,
                            total = 12,
                            kind = kind,
                            showTopLine = index > 0
                        )
                        HitCard(
                            hit = hit(kind, index * 10L + 1, title + " 결과 하나", "010-1234-5678 · 3일 전"),
                            onClick = {},
                            onCall = if (kind == Kind.PHONE_SECTION || kind == Kind.CONTACT) ({}) else null,
                            onSms = if (kind == Kind.PHONE_SECTION || kind == Kind.CONTACT) ({}) else null,
                            onKakao = if (kind == Kind.CONTACT) ({}) else null
                        )
                        HitCard(
                            hit = hit(kind, index * 10L + 2, title + " 결과 둘", "메모 · 조회 4"),
                            onClick = {}
                        )
                        if (index == 0) {
                            SeeAllPill(label = "전체 보기 (12건)", onClick = {})
                        }
                    }
                }
            }
        }
        save("v126_result_list")
    }

    /** 구분선과 아이콘 사이 간격을 픽셀로 재기 위한 확대 컷(2번째 섹션 머리글). */
    @Test
    fun `소제목 확대`() {
        composeRule.setContent {
            KskTheme {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF121212))
                        .padding(start = 12.dp, end = 12.dp)
                ) {
                    SectionHeader(title = "연락처", total = 12, kind = Kind.CONTACT, showTopLine = true)
                    SectionHeader(title = "앱", total = 12, kind = Kind.APP, showTopLine = true)
                    SectionHeader(title = "노션", total = 12, kind = Kind.NOTION, showTopLine = true)
                    SectionHeader(title = "북마크", total = 12, kind = Kind.BOOKMARK, showTopLine = true)
                }
            }
        }
        save("v126_section_zoom")
    }
}
