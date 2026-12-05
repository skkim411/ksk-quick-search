package com.ksk.quicksearch.index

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
 */
object DeviceIndexer {

    data class Counts(val contacts: Int, val calls: Int, val sms: Int) {
        val total: Int get() = contacts + calls + sms
    }

    private const val MAX_CALLS = 1200
    private const val MAX_SMS = 1200

    fun indexAll(context: Context, db: SearchDatabase): Counts {
        if (!Permissions.hasDeviceAccess(context)) return Counts(0, 0, 0)
        val contacts = indexContacts(context, db)
        val calls = indexCalls(context, db)
        val sms = indexSms(context, db)
        return Counts(contacts, calls, sms)
    }

    fun indexContacts(context: Context, db: SearchDatabase): Int {
        if (!Permissions.has(context, android.Manifest.permission.READ_CONTACTS)) return 0
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val seeds = ArrayList<HitSeed>(1024)
        val seen = HashSet<String>(2048)
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idxId = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val idxName = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val idxNumber = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext()) {
                val contactId = cursor.getLong(idxId)
                val name = cursor.getString(idxName).orEmpty().trim()
                val number = cursor.getString(idxNumber).orEmpty().trim()
                val digits = digitsOf(number)
                if (digits.length < 3) continue
                val key = "contact:$contactId:$digits"
                if (!seen.add(key)) continue
                val title = if (name.isNotEmpty()) name else number
                seeds.add(
                    HitSeed(
                        sourceKey = key,
                        title = title,
                        subtitle = number,
                        body = "$name $number $digits",
                        ref = number,
                        extra = contactId.toString()
                    )
                )
            }
        }
        return db.replaceKind(Kind.CONTACT, seeds.asSequence())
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

    fun digitsOf(value: String): String = value.filter { it.isDigit() }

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
