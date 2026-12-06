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
import com.ksk.quicksearch.data.Section
import com.ksk.quicksearch.search.SearchOutcome
import com.ksk.quicksearch.ui.theme.KskTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * v1.2.7: 실제 검색 결과 목록([ResultList])을 그대로 Compose 로 그려 PNG 로 남기고,
 *  - **첫 번째 소제목부터** 모든 소제목 위에 좌측 끝~우측 끝 전체 너비 구분선이 있는지,
 *  - 그 선과 소제목 아이콘 위쪽 끝 사이가 약 2dp(이 화면 밀도에서 6px)인지,
 *  - 결과 항목 사이 간격이 v1.2.6(6dp 간격 + 카드 상하 9dp)의 1/3 수준으로 줄었는지
 * 를 픽셀 값으로 확인합니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ResultListScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /** 이 화면 밀도(xxhdpi)에서 1dp = 3px. */
    private val pxPerDp = 3f

    private val accent = 0xFFD84315.toInt()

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

    private fun capture(name: String): Bitmap {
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
        return bitmap
    }

    private fun sections(): List<Section> {
        val spec = listOf(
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
        return spec.mapIndexed { index, (kind, title) ->
            Section(
                kind = kind,
                title = title,
                hits = listOf(
                    hit(kind, index * 10L + 1, "$title 결과 하나", "010-1234-5678 · 3일 전"),
                    hit(kind, index * 10L + 2, "$title 결과 둘", "메모 · 조회 4"),
                    hit(kind, index * 10L + 3, "$title 결과 셋", "3일 전")
                ),
                total = 12
            )
        }
    }

    private fun outcome(): SearchOutcome = SearchOutcome(
        query = "테스트",
        sections = sections(),
        full = sections().associate { it.kind to it.hits },
        elapsedMs = 1L,
        engine = "테스트",
        phoneDigits = null
    )

    /** 한 행에서 강조색(구분선) 픽셀이 차지하는 가로 구간(px). 2px 이하이면 null. */
    private fun accentRun(bitmap: Bitmap, y: Int): IntRange? {
        var first = -1
        var last = -1
        for (x in 0 until bitmap.width) {
            if (bitmap.getPixel(x, y) == accent) {
                if (first < 0) first = x
                last = x
            }
        }
        return if (first < 0 || last - first < 2) null else first..last
    }

    /** 구분선으로 보이는 행(강조색이 화면 폭의 70% 이상 이어진 행)을 위에서부터 굵기 단위로 묶습니다. */
    private fun lineBands(bitmap: Bitmap): List<IntRange> {
        val bands = ArrayList<IntRange>()
        val minRun = (bitmap.width * 0.7).toInt()
        var start = -1
        var prev = -1
        for (y in 0 until bitmap.height) {
            val run = accentRun(bitmap, y)
            val isLine = run != null && run.last - run.first + 1 >= minRun
            if (isLine) {
                if (start < 0) start = y
                prev = y
            } else if (start >= 0) {
                bands.add(start..prev)
                start = -1
            }
        }
        if (start >= 0) bands.add(start..prev)
        return bands
    }

    /** 지정한 x 구간 안에서 [rgb] 색 픽셀이 한 개라도 있는 y 인지. */
    private fun hasColor(bitmap: Bitmap, y: Int, rgb: Int, x0: Int = 0, x1: Int = bitmap.width): Boolean {
        for (x in x0 until x1) {
            if (bitmap.getPixel(x, y) == rgb) return true
        }
        return false
    }

    /** v1.2.8: 강조색(주황) 계열인가 — 가장자리 안티에일리어싱 픽셀까지 포함합니다. */
    private fun isAccentish(pixel: Int): Boolean {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return r > 90 && r >= g + 30 && g >= b
    }

    /** v1.2.8: 한 행에서 강조색 계열 픽셀이 처음 나타나는 x(없으면 -1). */
    private fun firstAccent(bitmap: Bitmap, y: Int, x1: Int = bitmap.width): Int {
        for (x in 0 until x1) {
            if (isAccentish(bitmap.getPixel(x, y))) return x
        }
        return -1
    }

    /** v1.2.8: 한 행에서 밝기(회색) 30 이상인 픽셀이 처음 나타나는 x(결과 카드의 아이콘 칸 배경을 찾습니다). */
    private fun firstBright(bitmap: Bitmap, y: Int): Int {
        for (x in 0 until bitmap.width) {
            val pixel = bitmap.getPixel(x, y)
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            if (r >= 30 && g >= 30 && b >= 30) return x
        }
        return -1
    }

    private fun lineRows(bitmap: Bitmap): List<IntRange> = lineBands(bitmap)

    @Test
    fun `첫 소제목부터 전체 너비 구분선`() {
        composeRule.setContent {
            KskTheme {
                ResultList(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF121212)),
                    outcome = outcome(),
                    bottomInset = 0,
                    endInsetDp = 12,
                    onOpen = {},
                    onCall = {},
                    onSms = {},
                    onKakao = {},
                    onSeeAll = {}
                )
            }
        }
        val bitmap = capture("v127_result_list")

        val lines = lineRows(bitmap)
        assertTrue("소제목 구분선이 하나도 그려지지 않았습니다", lines.isNotEmpty())

        // 첫 번째 구분선: 행 상단(여백) 부근에 있어야 하고, 목록 좌우 여백(12dp)을 뺀 폭 전체를 차지해야 합니다.
        val firstLine = lines.first().first
        assertTrue("첫 소제목 위에 구분선이 없습니다 (첫 선 y=$firstLine)", firstLine < 24 * pxPerDp)
        val run = accentRun(bitmap, firstLine + 1) ?: accentRun(bitmap, firstLine)!!
        val expectedLeft = 12 * pxPerDp
        val expectedRight = bitmap.width - 12 * pxPerDp
        assertTrue(
            "구분선이 좌측 끝(${run.first}px)에서 시작하지 않았습니다",
            abs(run.first - expectedLeft) <= 2
        )
        assertTrue(
            "구분선이 우측 끝(${run.last}px)까지 닿지 않았습니다",
            abs(run.last - expectedRight) <= 2
        )
    }

    @Test
    fun `소제목 확대 - 선과 아이콘 2dp`() {
        composeRule.setContent {
            KskTheme {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF121212))
                        .padding(start = 12.dp, end = 12.dp)
                ) {
                    SectionHeader(title = "전화·문자", total = 12, kind = Kind.PHONE_SECTION)
                    SectionHeader(title = "연락처", total = 12, kind = Kind.CONTACT)
                    SectionHeader(title = "노션", total = 12, kind = Kind.NOTION)
                    SectionHeader(title = "북마크", total = 12, kind = Kind.BOOKMARK)
                }
            }
        }
        val bitmap = capture("v127_section_zoom")

        val lines = lineRows(bitmap)
        assertEquals("소제목 4개 모두에 구분선이 있어야 합니다", 4, lines.size)

        // 구분선 아래에서 소제목 아이콘(강조색)이 다시 시작하는 y 까지의 간격.
        // 선은 Spacer(2.dp) 를 두고 아이콘 칸(20dp) 위에 놓이고, 아이콘 벡터 자체의 위쪽 여백이 더해집니다.
        val lineBottom = lines.first().last + 1
        var iconTop = -1
        for (y in lineBottom until bitmap.height) {
            if (hasColor(bitmap, y, accent, 40, 120)) {
                iconTop = y
                break
            }
        }
        assertTrue("구분선 아래에서 소제목 아이콘을 찾지 못했습니다", iconTop > 0)
        val gapPx = iconTop - lineBottom
        assertTrue(
            "선과 아이콘 위쪽 끝 간격이 ${gapPx}px 입니다(2dp 여백 + 아이콘 내부 여백으로 20px 아래여야 함)",
            gapPx in 6..20
        )
        assertTrue("구분선 굵기가 ${lines.first().last - lines.first().first + 1}px 입니다(1dp=3px)", lines.first().last - lines.first().first + 1 == 3)
    }

    @Test
    fun `v128 좌측 정렬 - 구분선 아이콘 결과값이 같은 선에서 시작한다`() {
        composeRule.setContent {
            KskTheme {
                ResultList(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF121212)),
                    outcome = outcome(),
                    bottomInset = 0,
                    endInsetDp = 12,
                    onOpen = {},
                    onCall = {},
                    onSms = {},
                    onKakao = {},
                    onSeeAll = {}
                )
            }
        }
        val bitmap = capture("v128_left_alignment")

        val line = lineRows(bitmap).first()
        val lineLeft = firstAccent(bitmap, (line.first + line.last) / 2).coerceAtLeast(0)

        // 소제목 아이콘: 구분선 바로 아래(2dp + 아이콘 20dp) 띠 안에서 강조색이 처음 나타나는 x
        val iconScanFrom = line.last + 3
        val iconScanTo = line.last + (18 * pxPerDp).toInt()
        var iconLeft = Int.MAX_VALUE
        for (y in iconScanFrom..iconScanTo) {
            val x = firstAccent(bitmap, y, lineLeft + (14 * pxPerDp).toInt())
            if (x >= 0) iconLeft = minOf(iconLeft, x)
        }
        assertTrue("소제목 아이콘을 찾지 못했습니다", iconLeft != Int.MAX_VALUE)

        // 결과값(KindMark) 아이콘 칸의 왼쪽 끝: 머리글 아래 카드부터 첫 밝은 픽셀
        val cardTop = line.last + (26 * pxPerDp).toInt()
        var cardLeft = Int.MAX_VALUE
        for (y in cardTop until bitmap.height) {
            val x = firstBright(bitmap, y)
            if (x >= 0) cardLeft = minOf(cardLeft, x)
        }
        assertTrue("결과 카드 아이콘 칸을 찾지 못했습니다", cardLeft != Int.MAX_VALUE)

        val tolerancePx = 4 // 1.3dp — 안티에일리어싱 여유
        assertTrue(
            "소제목 아이콘 왼쪽 끝(${iconLeft}px)이 구분선 시작(${lineLeft}px)과 ${tolerancePx}px 이상 떨어져 있습니다",
            abs(iconLeft - lineLeft) <= tolerancePx
        )
        assertTrue(
            "결과값 아이콘 칸 왼쪽 끝(${cardLeft}px)이 구분선 시작(${lineLeft}px)과 ${tolerancePx}px 이상 떨어져 있습니다",
            abs(cardLeft - lineLeft) <= tolerancePx
        )
    }

    @Test
    fun `결과 간격 1-3 축소`() {
        composeRule.setContent {
            KskTheme {
                ResultList(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF121212)),
                    outcome = SearchOutcome(
                        query = "테스트",
                        sections = listOf(
                            Section(
                                kind = Kind.NOTION,
                                title = "노션",
                                hits = (1L..6L).map { hit(Kind.NOTION, it, "노션 문서 $it", "페이지") },
                                total = 6
                            )
                        ),
                        full = emptyMap(),
                        elapsedMs = 1L,
                        engine = "테스트",
                        phoneDigits = null
                    ),
                    bottomInset = 0,
                    endInsetDp = 12,
                    onOpen = {},
                    onCall = {},
                    onSms = {},
                    onKakao = {},
                    onSeeAll = {}
                )
            }
        }
        val bitmap = capture("v127_spacing")

        // 결과 한 줄의 제목 글자(TextMain)가 있는 y 구간을 카드 단위로 묶어 카드 사이 간격(피치)을 잽니다.
        // 카드 높이 = 제목·부제 글줄(약 35dp) + 위아래 패딩 3dp×2 + 항목 간격 2dp = 8dp 의 빈줄.
        // v1.2.6 은 위아래 패딩 9dp×2 + 간격 6dp = 24dp 의 빈줄이었습니다.
        // v1.2.8: 결과 카드의 왼쪽 들여쓰기가 11dp → 0dp 로 줄어 제목이 27+9dp 만큼 앞에서 시작합니다.
        val titleX0 = ((12 + 0 + 27 + 9) * pxPerDp).toInt()
        val titleX1 = ((12 + 0 + 27 + 9) * pxPerDp).toInt() + 400
        val groups = ArrayList<IntRange>()
        var start = -1
        var prev = -1
        for (y in 0 until bitmap.height) {
            if (hasColor(bitmap, y, 0xFFF2F2F2.toInt(), titleX0, titleX1)) {
                if (start < 0) start = y
                prev = y
            } else if (start >= 0) {
                groups.add(start..prev)
                start = -1
            }
        }
        if (start >= 0) groups.add(start..prev)
        assertTrue("결과 제목을 찾지 못했습니다", groups.size >= 4)
        val pitch = groups[1].first - groups[0].first
        // 8dp×3px 빈줄 + 글줄 105px = 129px (v1.2.6 은 24dp×3px + 105px = 177px)
        assertTrue("결과 한 줄의 피치가 ${pitch}px 입니다(129px 근처 = v1.2.6 의 1/3 빈줄이어야 함)", abs(pitch - 129) <= 4)
    }
}
