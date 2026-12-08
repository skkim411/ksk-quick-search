package com.ksk.quicksearch.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.index.AppIndexer
import com.ksk.quicksearch.index.ContactIndexer
import com.ksk.quicksearch.ui.theme.KskTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v1.2.19: 결과 줄 왼쪽 자리가 **실제 그림**으로 바뀌는 규칙을 실제 Compose 화면으로 확인합니다.
 *
 *  - 앱 결과: 아이콘을 읽기 전·미설치·실패면 기존 [KindMark] 폴백, 캐시에 있으면 27dp 실제 아이콘.
 *  - 연락처 결과: 사진이 없으면 [KindMark] 폴백, 있으면 27dp **원형** 사진.
 *  - 그 밖의 종류는 v1.2.18 과 같은 [KindMark].
 *  - 색인 함수는 아이콘도 사진도 읽지 않는다(색인 속도 영향 없음).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HitMarkTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        AppIconStore.clear()
        ContactPhotoStore.clear()
    }

    @After
    fun tearDown() {
        AppIconStore.clear()
        ContactPhotoStore.clear()
    }

    private fun hit(
        kind: String,
        title: String,
        sourceKey: String,
        ref: String = ""
    ) = Hit(
        id = 1L,
        kind = kind,
        sourceKey = sourceKey,
        title = title,
        subtitle = "",
        body = "",
        ref = ref,
        extra = "",
        modified = 0L,
        searchCount = 0,
        lastUsed = 0L,
        rank = 1.0
    )

    private fun show(hit: Hit) {
        composeRule.setContent {
            KskTheme {
                HitCard(hit = hit, onClick = {})
            }
        }
        composeRule.waitForIdle()
    }

    private val RED = 0xFFFF0000.toInt()

    private fun icon(): androidx.compose.ui.graphics.ImageBitmap =
        Bitmap.createBitmap(27, 27, Bitmap.Config.ARGB_8888).asImageBitmap()

    @Test
    fun `앱_결과는_아이콘을_읽기_전에는_기존_KindMark`() {
        show(hit(Kind.APP, "카카오톡", "app:com.kakao.talk", ref = "com.kakao.talk"))
        composeRule.onNodeWithTag(TAG_KIND_MARK, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(TAG_HIT_APP_ICON, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `앱_결과는_기억한_아이콘을_27dp_자리에_그린다`() {
        AppIconStore.put("com.example.cached", icon())
        show(hit(Kind.APP, "캐시앱", "app:com.example.cached", ref = "com.example.cached"))
        composeRule.onNodeWithTag(TAG_HIT_APP_ICON, useUnmergedTree = true)
            .assertExists()
            .assertWidthIsEqualTo(KIND_MARK_DP.dp)
            .assertHeightIsEqualTo(KIND_MARK_DP.dp)
        composeRule.onNodeWithTag(TAG_KIND_MARK, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `미설치_앱은_한_번_확인한_뒤_KindMark_폴백을_유지한다`() {
        val packageName = "com.ksk.v1219.not.installed"
        show(hit(Kind.APP, "없는앱", "app:$packageName", ref = packageName))
        // LaunchedEffect 가 백그라운드에서 아이콘을 읽고 "없음"을 확정할 때까지 화면을 돌립니다.
        var waited = 0
        while (!AppIconStore.isMissing(packageName) && waited < 5_000) {
            Thread.sleep(50)
            composeRule.waitForIdle()
            waited += 50
        }
        assertTrue("미설치 앱은 읽고 나서 '없음'으로 확정돼야 합니다", AppIconStore.isMissing(packageName))
        composeRule.onNodeWithTag(TAG_KIND_MARK, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(TAG_HIT_APP_ICON, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `사진이_없는_연락처는_KindMark_폴백`() {
        ContactPhotoStore.putMissing(77L)
        show(hit(Kind.CONTACT, "사진없는사람", "contact:77", ref = "010-0000-0000"))
        composeRule.onNodeWithTag(TAG_KIND_MARK, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(TAG_HIT_CONTACT_PHOTO, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `사진이_있는_연락처는_27dp_원형_사진`() {
        val redPhoto = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply {
            eraseColor(RED)
        }
        ContactPhotoStore.put(88L, redPhoto.asImageBitmap())
        show(hit(Kind.CONTACT, "사진있는사람", "contact:88", ref = "010-1111-2222"))

        composeRule.onNodeWithTag(TAG_HIT_CONTACT_PHOTO, useUnmergedTree = true)
            .assertExists()
            .assertWidthIsEqualTo(KIND_MARK_DP.dp)
            .assertHeightIsEqualTo(KIND_MARK_DP.dp)
        composeRule.onNodeWithTag(TAG_KIND_MARK, useUnmergedTree = true).assertDoesNotExist()

        // 원형(CircleShape) 확인: 화면을 실제로 그려 사진(빨강) 픽셀의 분포를 봅니다.
        //  - 사진 상자는 27dp(81px) 정사각형이지만 원으로 잘려 모서리는 비어 있어야 하고,
        //  - 빨강이 차지하는 비율은 원 넓이(π/4 ≈ 78.5%)에 가까워야 합니다.
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val screen = Bitmap.createBitmap(view.width, maxOf(1, view.height), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(screen))
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = -1
        var maxY = -1
        var red = 0
        for (y in 0 until screen.height) {
            for (x in 0 until screen.width) {
                if (screen.getPixel(x, y) == RED) {
                    red++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        assertTrue("프로필 사진(빨강)이 화면에 그려지지 않았습니다", red > 0)
        val side = maxX - minX + 1
        val height = maxY - minY + 1
        // 원 가장자리는 안티에일리어싱으로 반투명해져, 꽉 찬 빨강만 세면 79~81px 이 나옵니다.
        assertTrue("사진 자리는 27dp(81px) 정사각형이어야 합니다: $side", side in 79..81)
        assertTrue("사진 자리는 27dp(81px) 정사각형이어야 합니다: $height", height in 79..81)
        assertTrue(
            "원으로 잘려 모서리는 사진이 비어 있어야 합니다",
            screen.getPixel(minX, minY) != RED && screen.getPixel(maxX, minY) != RED
        )
        assertEquals("가운데는 프로필 사진이어야 합니다", RED, screen.getPixel((minX + maxX) / 2, (minY + maxY) / 2))
        val ratio = red.toDouble() / (side * side)
        assertTrue("빨강 비율이 원(78.5%)에 가까워야 합니다: $ratio", ratio in 0.72..0.85)
    }

    @Test
    fun `그_밖의_종류는_v1218과_같은_KindMark`() {
        show(hit(Kind.NOTION, "노션 페이지", "notion:abc"))
        composeRule.onNodeWithTag(TAG_KIND_MARK, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(TAG_HIT_APP_ICON, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag(TAG_HIT_CONTACT_PHOTO, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `v1219_결과_줄_그림_남기기`() {
        // 앱 아이콘(삼성 기본 아이콘 모양) + 연락처 프로필 사진 + 폴백을 한 화면에 남겨 눈으로 확인합니다.
        val appIcon = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFFFFEB3B.toInt())
            val canvas = Canvas(this)
            canvas.drawCircle(72f, 72f, 54f, android.graphics.Paint().apply {
                color = 0xFF43A047.toInt()
                isAntiAlias = true
            })
            canvas.drawRect(30f, 60f, 114f, 84f, android.graphics.Paint().apply {
                color = 0xFFFFFFFF.toInt()
                isAntiAlias = true
            })
        }
        AppIconStore.put("com.example.demo", AppIconStore.prepare(appIcon))
        val photo = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFF1E88E5.toInt())
            Canvas(this).drawCircle(100f, 78f, 42f, android.graphics.Paint().apply {
                color = 0xFFFFE0B2.toInt(); isAntiAlias = true
            })
        }
        ContactPhotoStore.put(9001L, photo.asImageBitmap())
        composeRule.setContent {
            KskTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                ) {
                    HitCard(hit = hit(Kind.APP, "카카오톡", "app:com.example.demo", ref = "com.example.demo"), onClick = {})
                    HitCard(hit = hit(Kind.CONTACT, "홍길동", "contact:9001", ref = "010-1234-5678"), onClick = {})
                    HitCard(hit = hit(Kind.CONTACT, "사진없는사람", "contact:9002", ref = "010-0000-1111"), onClick = {})
                    HitCard(hit = hit(Kind.NOTION, "회의록", "notion:abc"), onClick = {})
                }
            }
        }
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, maxOf(1, view.height), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val file = java.io.File("build/test-artifacts/v1219_hit_icons.png").apply { parentFile?.mkdirs() }
        java.io.FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(file.length() > 0)
    }

    @Test
    fun `색인은_앱_아이콘도_연락처_사진도_읽지_않는다`() {
        val appSeeds = AppIndexer.seeds(
            listOf(AppIndexer.InstalledApp("카카오톡", "com.kakao.talk")),
            emptyMap()
        )
        val contactSeeds = ContactIndexer.seeds(
            listOf(
                ContactIndexer.ContactRecord(
                    contactId = 1234L,
                    name = "홍길동",
                    numbers = listOf(ContactIndexer.PhoneNumber("010-1234-5678")),
                    emails = emptyList(),
                    note = "",
                    kakaoUri = ""
                )
            )
        )
        assertEquals(1, appSeeds.size)
        assertEquals(1, contactSeeds.size)
        assertEquals("앱 색인은 아이콘을 읽지 않아야 합니다", 0, AppIconStore.knownCount())
        assertEquals("연락처 색인은 사진을 읽지 않아야 합니다", 0, ContactPhotoStore.knownCount())
        assertTrue(contactSeeds.first().sourceKey.startsWith("contact:"))
    }
}
