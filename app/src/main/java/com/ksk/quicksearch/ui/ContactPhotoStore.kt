package com.ksk.quicksearch.ui

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.ContactsContract
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/**
 * v1.2.19: 연락처 검색 결과에 **등록된 프로필 사진**을 보여 주기 위한 기억 장치.
 *
 * 성국님 지시: "연락처 검색 결과에 프로필 사진 표출".
 *
 *  - **색인할 때는 사진을 읽지 않습니다.** [com.ksk.quicksearch.index.ContactIndexer] 는 이름·번호·메모만
 *    색인하고, 사진은 결과 줄을 그릴 때 여기서 필요할 때만 읽습니다(색인 속도 영향 없음).
 *  - 읽은 사진과 "사진 없음"을 프로세스 수명 동안 기억해, 같은 연락처를 다시 그릴 때(스크롤·재진입)
 *    디스크를 다시 읽지 않습니다.
 *  - 읽기는 반드시 **백그라운드 스레드**에서 합니다([load]). 화면 그리는 중에는 [photo] · [isKnown] 처럼
 *    이미 읽어 둔 값만 봅니다.
 *  - 사진이 없거나 읽기 실패·권한 없음이면 null 을 돌려주고, 호출한 쪽은 기존 [KindMark] 폴백을 그립니다.
 */
object ContactPhotoStore {

    /** 사진을 담아 둘 한 변(px). 27dp 원형 자리에 3배 밀도로도 충분한 크기입니다. */
    const val PHOTO_PX = 128

    /** 연락처 id → 읽어 둔 프로필 사진. */
    private val photos = ConcurrentHashMap<Long, ImageBitmap>()

    /** 사진이 없다고 확정한 연락처 id. 다시 읽지 않습니다. */
    private val missing = ConcurrentHashMap.newKeySet<Long>()

    /**
     * 색인의 `sourceKey`(`contact:<contactId>`)에서 연락처 id 를 꺼냅니다.
     * 연락처가 아니거나 id 가 숫자가 아니면 null.
     */
    fun contactIdOf(sourceKey: String): Long? {
        val key = sourceKey.trim()
        if (!key.startsWith(PREFIX)) return null
        val raw = key.substring(PREFIX.length).trim()
        if (raw.isEmpty()) return null
        val id = raw.toLongOrNull() ?: return null
        return if (id > 0L) id else null
    }

    private const val PREFIX = "contact:"

    /** 캐시에 있는 사진. 없으면 null(아직 안 읽었거나 사진이 없음). */
    fun photo(contactId: Long): ImageBitmap? =
        if (contactId > 0L) photos[contactId] else null

    /** 이 연락처의 사진을 이미 읽어 봤는가(있든 없든). */
    fun isKnown(contactId: Long): Boolean =
        contactId > 0L && (photos.containsKey(contactId) || missing.contains(contactId))

    /** 사진이 없다고 확정된 연락처인가. */
    fun isMissing(contactId: Long): Boolean = contactId > 0L && missing.contains(contactId)

    /** 읽은 사진을 기억합니다(테스트·미리 읽기용). */
    fun put(contactId: Long, photo: ImageBitmap) {
        if (contactId <= 0L) return
        missing.remove(contactId)
        photos[contactId] = photo
    }

    /** "이 연락처에는 사진이 없다"를 기억합니다. */
    fun putMissing(contactId: Long) {
        if (contactId <= 0L) return
        photos.remove(contactId)
        missing.add(contactId)
    }

    /**
     * 연락처 프로필 사진을 **지금 읽어** 캐시에 넣고 돌려줍니다.
     * `ContentResolver` 를 부르므로 **백그라운드 스레드에서만** 부르세요.
     *
     *  - 이미 캐시에 있으면 그대로 돌려줍니다(다시 읽지 않음).
     *  - 사진이 없거나 읽지 못하면 "없음"으로 기억하고 null.
     */
    fun load(context: Context, contactId: Long): ImageBitmap? {
        if (contactId <= 0L) return null
        photos[contactId]?.let { return it }
        if (missing.contains(contactId)) return null
        val photo = runCatching { read(context, contactId) }.getOrNull()
        if (photo != null) put(contactId, photo) else putMissing(contactId)
        return photo
    }

    /** 캐시를 비웁니다(테스트용). */
    fun clear() {
        photos.clear()
        missing.clear()
    }

    /** 이미 기억한 연락처 수(테스트·진단용). */
    fun knownCount(): Int = photos.size + missing.size

    /**
     * 연락처 id 로 사진 스트림을 엽니다.
     *
     * 1) `Contacts.openContactPhotoInputStream` — 연락처 썸네일(작은 사진)을 바로 줍니다.
     * 2) 그래도 없으면 `PHOTO_THUMBNAIL_URI` 열을 조회해 그 주소로 한 번 더 시도합니다.
     *    (기기에 따라 1)이 비어 있고 썸네일 주소만 있는 경우가 있습니다.)
     */
    private fun read(context: Context, contactId: Long): ImageBitmap? {
        val resolver = context.contentResolver
        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        val direct = runCatching {
            ContactsContract.Contacts.openContactPhotoInputStream(resolver, uri, false)
        }.getOrNull()
        if (direct != null) {
            val photo = direct.use { decode(it) }
            if (photo != null) return photo
        }
        val thumbnailUri = runCatching { thumbnailUriOf(context, contactId) }.getOrNull() ?: return null
        val stream = runCatching { resolver.openInputStream(thumbnailUri) }.getOrNull() ?: return null
        return stream.use { decode(it) }
    }

    private fun thumbnailUriOf(context: Context, contactId: Long): android.net.Uri? {
        val projection = arrayOf(ContactsContract.Contacts.PHOTO_THUMBNAIL_URI)
        val selection = ContactsContract.Contacts._ID + " = ?"
        val args = arrayOf(contactId.toString())
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            projection,
            selection,
            args,
            null
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            val index = cursor.getColumnIndex(ContactsContract.Contacts.PHOTO_THUMBNAIL_URI)
            if (index < 0 || cursor.isNull(index)) return null
            val value = cursor.getString(index)?.trim().orEmpty()
            if (value.isEmpty()) return null
            return android.net.Uri.parse(value)
        }
        return null
    }

    /** PNG·JPEG 바이트를 사진으로 읽습니다(테스트에서 그대로 씁니다). */
    fun decode(bytes: ByteArray): ImageBitmap? = decode(ByteArrayInputStream(bytes))

    /** 사진 스트림을 [PHOTO_PX] 정사각형(가운데 기준)으로 다듬어 읽습니다. 읽지 못하면 null. */
    fun decode(stream: InputStream?): ImageBitmap? {
        if (stream == null) return null
        val bitmap = runCatching { BitmapFactory.decodeStream(stream) }.getOrNull() ?: return null
        return square(bitmap)
    }

    /** 가운데를 기준으로 정사각형으로 자르고, 너무 크면 [PHOTO_PX] 로 줄입니다. */
    private fun square(source: Bitmap): ImageBitmap {
        if (source.width <= 0 || source.height <= 0) return source.asImageBitmap()
        val side = min(source.width, source.height)
        val left = (source.width - side) / 2
        val top = (source.height - side) / 2
        val cropped = if (source.width == side && source.height == side) {
            source
        } else {
            Bitmap.createBitmap(source, left, top, side, side)
        }
        if (cropped.width <= PHOTO_PX) return cropped.asImageBitmap()
        val scaled = Bitmap.createScaledBitmap(cropped, PHOTO_PX, PHOTO_PX, true)
        return scaled.asImageBitmap()
    }
}
