package com.ksk.quicksearch.index

import android.content.ContentUris
import android.content.Context
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Telephony
import com.ksk.quicksearch.core.Formatters
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.Permissions
import com.ksk.quicksearch.data.HitSeed
import com.ksk.quicksearch.data.SearchDatabase

/**
 * 연락처 · 통화기록 · 문자를 로컬 FTS 색인에 넣습니다.
 * 번호는 하이픈 있는 원본과 숫자만 뽑은 값을 함께 body에 넣어,
 * "010-1234" 로도 "0101234" 로도 찾히게 합니다.
 *
 * v1.1.5: 연락처는 이제 **전체 연락처(Contacts)** 기준으로 색인합니다.
 *   - 번호가 없는 연락처도 이름 · 이메일 · 메모가 있으면 포함
 *   - 모든 전화번호 · 이메일 · 연락처 메모까지 검색 본문에 포함
 *   - 연락처 한 건 = 색인 한 건(`sourceKey = "contact:<contactId>"`)
 */
object DeviceIndexer {

    data class Counts(val contacts: Int, val calls: Int, val sms: Int) {
        val total: Int get() = contacts + calls + sms
    }

    private const val MAX_CALLS = 1200
    private const val MAX_SMS = 1200

    /** 카카오톡이 ContactsContract.Data에 심어 두는 행의 MIMETYPE 조각. */
    private const val KAKAO_MIME_LIKE = "%kakao%"

    fun indexAll(context: Context, db: SearchDatabase): Counts {
        if (!Permissions.hasDeviceAccess(context)) return Counts(0, 0, 0)
        val contacts = indexContacts(context, db)
        val calls = indexCalls(context, db)
        val sms = indexSms(context, db)
        return Counts(contacts, calls, sms)
    }

    // ---------------------------------------------------------------- 연락처 (v1.1.5)

    /**
     * 전체 연락처를 색인합니다.
     *
     * `Contacts.CONTENT_URI`로 모든 연락처(번호 없는 연락처 포함)를 훑고, 전화번호·이메일·메모·
     * 카톡 연동은 CONTACT_ID별 맵으로 붙입니다. 실제 색인 변환은 [ContactIndexer]가 합니다.
     */
    fun indexContacts(context: Context, db: SearchDatabase): Int {
        if (!Permissions.has(context, android.Manifest.permission.READ_CONTACTS)) return 0

        val kakaoLinks = kakaoLinks(context)
        val numbers = phoneNumbers(context)
        val emails = emailAddresses(context)
        val notes = contactNotes(context)
        val records = ArrayList<ContactIndexer.ContactRecord>(2048)
        var read = false

        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
        )
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            read = true
            val idxId = cursor.getColumnIndexOrThrow(ContactsContract.Contacts._ID)
            val idxName = cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
            while (cursor.moveToNext()) {
                val contactId = cursor.getLong(idxId)
                records.add(
                    ContactIndexer.ContactRecord(
                        contactId = contactId,
                        name = cursor.getString(idxName).orEmpty(),
                        numbers = numbers[contactId].orEmpty(),
                        emails = emails[contactId].orEmpty(),
                        note = notes[contactId].orEmpty(),
                        kakaoUri = kakaoLinks[contactId].orEmpty()
                    )
                )
            }
        }

        // 조회 자체가 실패했으면 기존 색인을 지우지 않고 그대로 둡니다.
        if (!read) return 0
        return db.replaceKind(Kind.CONTACT, ContactIndexer.seeds(records).asSequence())
    }

    /**
     * CONTACT_ID → 전화번호 목록. 슈퍼 주 번호 · 주 번호가 앞에 오도록 정렬해 읽습니다.
     * 번호 조회가 실패해도 이름 · 이메일 · 메모만으로 색인을 계속합니다.
     */
    private fun phoneNumbers(context: Context): Map<Long, List<ContactIndexer.PhoneNumber>> {
        val out = HashMap<Long, MutableList<ContactIndexer.PhoneNumber>>(2048)
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.IS_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY
        )
        val order = ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY + " DESC, " +
            ContactsContract.CommonDataKinds.Phone.IS_PRIMARY + " DESC"
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                order
            )?.use { cursor ->
                val idxId = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val idxNumber = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val idxPrimary = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.IS_PRIMARY)
                val idxSuper = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY)
                while (cursor.moveToNext()) {
                    val contactId = cursor.getLong(idxId)
                    val number = cursor.getString(idxNumber).orEmpty().trim()
                    if (number.isEmpty()) continue
                    out.getOrPut(contactId) { ArrayList(2) }.add(
                        ContactIndexer.PhoneNumber(
                            number = number,
                            primary = idxPrimary >= 0 && cursor.getInt(idxPrimary) != 0,
                            superPrimary = idxSuper >= 0 && cursor.getInt(idxSuper) != 0
                        )
                    )
                }
            }
        } catch (t: Throwable) {
            // 번호 조회 실패는 치명적이지 않습니다(이름 · 이메일 · 메모로 계속).
        }
        return out
    }

    /** CONTACT_ID → 이메일 목록. */
    private fun emailAddresses(context: Context): Map<Long, List<String>> {
        val out = HashMap<Long, MutableList<String>>(512)
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Email.CONTACT_ID,
            ContactsContract.CommonDataKinds.Email.ADDRESS
        )
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val idxId = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.CONTACT_ID)
                val idxAddress = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.ADDRESS)
                while (cursor.moveToNext()) {
                    val contactId = cursor.getLong(idxId)
                    val address = cursor.getString(idxAddress).orEmpty().trim()
                    if (address.isEmpty()) continue
                    out.getOrPut(contactId) { ArrayList(2) }.add(address)
                }
            }
        } catch (t: Throwable) {
            // 이메일 조회 실패는 치명적이지 않습니다.
        }
        return out
    }

    /**
     * CONTACT_ID → 연락처 메모(Note). 한 연락처에 메모가 여러 개면 ` / `로 이어 붙입니다.
     * 메모는 검색 본문과 카드 부제(`번호 · 메모 요약`)에 함께 쓰입니다.
     */
    private fun contactNotes(context: Context): Map<Long, String> {
        val out = HashMap<Long, String>(256)
        val projection = arrayOf(
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Data.DATA1
        )
        try {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                ContactsContract.Data.MIMETYPE + " = ?",
                arrayOf(ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                val idxId = cursor.getColumnIndexOrThrow(ContactsContract.Data.CONTACT_ID)
                val idxData = cursor.getColumnIndexOrThrow(ContactsContract.Data.DATA1)
                while (cursor.moveToNext()) {
                    val contactId = cursor.getLong(idxId)
                    val text = cursor.getString(idxData).orEmpty().trim()
                    if (text.isEmpty()) continue
                    val existing = out[contactId]
                    out[contactId] = if (existing.isNullOrEmpty()) text else existing + " / " + text
                }
            }
        } catch (t: Throwable) {
            // 메모 조회는 기기·계정에 따라 막혀 있을 수 있습니다. 그때는 메모 없이 색인합니다.
        }
        return out
    }

    fun indexCalls(context: Context, db: SearchDatabase): Int {
        if (!Permissions.has(context, android.Manifest.permission.READ_CALL_LOG)) return 0
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION
        )
        val seeds = ArrayList<HitSeed>(MAX_CALLS)
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            CallLog.Calls.DATE + " DESC"
        )?.use { cursor ->
            val idxId = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
            val idxNumber = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
            val idxName = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
            val idxType = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
            val idxDate = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
            val idxDuration = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
            while (cursor.moveToNext() && seeds.size < MAX_CALLS) {
                val number = cursor.getString(idxNumber).orEmpty().trim()
                if (number.isEmpty()) continue
                val digits = digitsOf(number)
                if (digits.length < 3) continue
                val name = cursor.getString(idxName).orEmpty().trim()
                val type = cursor.getInt(idxType)
                val date = cursor.getLong(idxDate)
                val duration = cursor.getLong(idxDuration)
                val title = if (name.isNotEmpty()) name else number
                val typeLabel = callTypeLabel(type)
                val durationLabel = if (duration > 0) " · ${duration / 60}분 ${duration % 60}초" else ""
                seeds.add(
                    HitSeed(
                        sourceKey = "call:${cursor.getLong(idxId)}",
                        title = title,
                        subtitle = "$typeLabel · ${Formatters.dateTime(date)}$durationLabel",
                        body = "$name $number $digits",
                        ref = number,
                        modified = date
                    )
                )
            }
        }
        return db.replaceKind(Kind.CALL, seeds.asSequence())
    }

    fun indexSms(context: Context, db: SearchDatabase): Int {
        if (!Permissions.has(context, android.Manifest.permission.READ_SMS)) return 0
        val projection = arrayOf("_id", "address", "body", "date", "type")
        val seeds = ArrayList<HitSeed>(MAX_SMS)
        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            projection,
            null,
            null,
            "date DESC"
        )?.use { cursor ->
            val idxId = cursor.getColumnIndexOrThrow("_id")
            val idxAddress = cursor.getColumnIndexOrThrow("address")
            val idxBody = cursor.getColumnIndexOrThrow("body")
            val idxDate = cursor.getColumnIndexOrThrow("date")
            while (cursor.moveToNext() && seeds.size < MAX_SMS) {
                val address = cursor.getString(idxAddress).orEmpty().trim()
                if (address.isEmpty()) continue
                val text = cursor.getString(idxBody).orEmpty().trim()
                val date = cursor.getLong(idxDate)
                val digits = digitsOf(address)
                val preview = text.replace('\n', ' ').take(90)
                seeds.add(
                    HitSeed(
                        sourceKey = "sms:${cursor.getLong(idxId)}",
                        title = if (digits.length >= 3) address else address.ifEmpty { "문자" },
                        subtitle = preview,
                        body = "$address $digits $text",
                        ref = address,
                        modified = date
                    )
                )
            }
        }
        return db.replaceKind(Kind.SMS, seeds.asSequence())
    }

    fun digitsOf(value: String): String = ContactIndexer.digitsOf(value)

    /**
     * 연락처별 카카오톡 채팅방 열기 URI를 모읍니다.
     *
     * 카카오톡은 친구 연락처마다 `ContactsContract.Data`에 자기 MIMETYPE 행
     * (`vnd.android.cursor.item/vnd.com.kakao.talk.chat` 등)을 심어 두고, 그 행의 data URI
     * (`content://com.android.contacts/data/<data_id>`)를 ACTION_VIEW로 열면 해당 친구와의
     * 채팅방이 바로 열립니다. 카톡에 연동되지 않은 연락처는 값이 없습니다.
     *
     * 한 연락처에 chat·profile·voip 행이 함께 있을 수 있어 **chat 행을 우선**합니다.
     */
    private fun kakaoLinks(context: Context): Map<Long, String> {
        val chat = HashMap<Long, String>(128)
        val other = HashMap<Long, String>(256)
        val projection = arrayOf(
            ContactsContract.Data._ID,
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Data.MIMETYPE
        )
        try {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                ContactsContract.Data.MIMETYPE + " LIKE ?",
                arrayOf(KAKAO_MIME_LIKE),
                null
            )?.use { cursor ->
                val idxId = cursor.getColumnIndexOrThrow(ContactsContract.Data._ID)
                val idxContact = cursor.getColumnIndexOrThrow(ContactsContract.Data.CONTACT_ID)
                val idxMime = cursor.getColumnIndexOrThrow(ContactsContract.Data.MIMETYPE)
                while (cursor.moveToNext()) {
                    val contactId = cursor.getLong(idxContact)
                    val mime = cursor.getString(idxMime).orEmpty()
                    val uri = ContentUris.withAppendedId(
                        ContactsContract.Data.CONTENT_URI,
                        cursor.getLong(idxId)
                    ).toString()
                    val bucket = if (isChatLink(mime)) chat else other
                    if (!bucket.containsKey(contactId)) bucket[contactId] = uri
                }
            }
        } catch (t: Throwable) {
            // 카톡 연동 조회가 실패해도 연락처 색인은 그대로 진행합니다(카톡 버튼은 복사·붙여넣기로 동작).
        }
        return other.apply { putAll(chat) }
    }

    /** 카톡 연동 행이 채팅방 행인지 구분합니다(프로필·보이스톡 행보다 우선). */
    fun isChatLink(mime: String): Boolean = mime.lowercase().contains("chat")

    private fun callTypeLabel(type: Int): String = when (type) {
        CallLog.Calls.INCOMING_TYPE -> "수신"
        CallLog.Calls.OUTGOING_TYPE -> "발신"
        CallLog.Calls.MISSED_TYPE -> "부재중"
        CallLog.Calls.VOICEMAIL_TYPE -> "음성사서함"
        CallLog.Calls.REJECTED_TYPE -> "거절"
        CallLog.Calls.BLOCKED_TYPE -> "차단"
        else -> "통화"
    }
}
