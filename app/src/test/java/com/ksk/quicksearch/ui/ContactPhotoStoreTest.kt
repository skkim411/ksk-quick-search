package com.ksk.quicksearch.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

/**
 * v1.2.19: 연락처 프로필 사진 기억 장치의 규칙을 못 박아 둡니다.
 *
 *  - 색인 `sourceKey`(`contact:<id>`)에서 연락처 id 를 정확히 꺼낸다.
 *  - 한 번 읽은 사진은 다시 읽지 않고 그대로 돌려준다.
 *  - "사진 없음"은 확정해서 매번 다시 읽지 않는다(폴백 유지).
 *  - 읽지 못하는 스트림·빈 스트림은 null(화면은 [KindMark] 폴백).
 *  - 큰 사진은 정사각형으로 잘라 [ContactPhotoStore.PHOTO_PX] 이하로 줄인다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ContactPhotoStoreTest {

    private fun bitmap(width: Int, height: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

    private fun png(width: Int, height: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap(width, height).compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    @Before
    fun setUp() {
        ContactPhotoStore.clear()
    }

    @After
    fun tearDown() {
        ContactPhotoStore.clear()
    }

    @Test
    fun `colorIndex_sourceKey_에서_연락처_id_를_꺼낸다`() {
        assertEquals(123L, ContactPhotoStore.contactIdOf("contact:123"))
        assertEquals(7L, ContactPhotoStore.contactIdOf(" contact:7 "))
    }

    @Test
    fun `연락처가_아니거나_id_가_숫자가_아니면_null`() {
        assertNull(ContactPhotoStore.contactIdOf("app:com.kakao.talk"))
        assertNull(ContactPhotoStore.contactIdOf("contact:"))
        assertNull(ContactPhotoStore.contactIdOf("contact:abc"))
        assertNull(ContactPhotoStore.contactIdOf("contact:0"))
        assertNull(ContactPhotoStore.contactIdOf("contact:-3"))
        assertNull(ContactPhotoStore.contactIdOf(""))
    }

    @Test
    fun `한_번_읽은_사진은_다시_읽지_않고_그대로_돌려준다`() {
        val photo = bitmap(8, 8).asImageBitmap()
        ContactPhotoStore.put(5L, photo)
        assertSame(photo, ContactPhotoStore.photo(5L))
        assertTrue(ContactPhotoStore.isKnown(5L))
        assertFalse(ContactPhotoStore.isMissing(5L))
    }

    @Test
    fun `사진_없음은_확정해서_다시_읽지_않는다`() {
        ContactPhotoStore.putMissing(9L)
        assertNull(ContactPhotoStore.photo(9L))
        assertTrue(ContactPhotoStore.isKnown(9L))
        assertTrue(ContactPhotoStore.isMissing(9L))
        assertEquals(1, ContactPhotoStore.knownCount())
    }

    @Test
    fun `사진을_기억하면_없음_표시가_풀린다`() {
        ContactPhotoStore.putMissing(11L)
        val photo = bitmap(4, 4).asImageBitmap()
        ContactPhotoStore.put(11L, photo)
        assertFalse(ContactPhotoStore.isMissing(11L))
        assertSame(photo, ContactPhotoStore.photo(11L))
    }

    @Test
    fun `PNG_바이트를_사진으로_읽는다`() {
        val photo = ContactPhotoStore.decode(png(40, 40))
        assertNotNull(photo)
        assertEquals(40, photo!!.width)
        assertEquals(40, photo.height)
    }

    @Test
    fun `큰_사진은_정사각형으로_잘라_줄인다`() {
        val photo = ContactPhotoStore.decode(png(400, 200))!!
        assertEquals(ContactPhotoStore.PHOTO_PX, photo.width)
        assertEquals(ContactPhotoStore.PHOTO_PX, photo.height)
    }

    @Test
    fun `스트림이_없으면_null_이다`() {
        assertNull(ContactPhotoStore.decode(null as java.io.InputStream?))
    }

    @Test
    fun `사진이_없는_연락처는_폴백을_위해_null_과_없음_표시를_남긴다`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        assertNull(ContactPhotoStore.load(context, 424242L))
        assertTrue(ContactPhotoStore.isMissing(424242L))
        // 두 번째 호출은 읽지 않고 바로 null (앱 로그·성능 보호).
        assertNull(ContactPhotoStore.load(context, 424242L))
    }

    @Test
    fun `잘못된_id_는_읽지_않는다`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        assertNull(ContactPhotoStore.load(context, 0L))
        assertNull(ContactPhotoStore.load(context, -1L))
        assertEquals(0, ContactPhotoStore.knownCount())
    }
}
