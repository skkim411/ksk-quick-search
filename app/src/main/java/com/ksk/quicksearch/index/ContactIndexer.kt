package com.ksk.quicksearch.index

import com.ksk.quicksearch.data.HitSeed

/**
 * 연락처 색인 변환 (v1.1.5).
 *
 * v1.1.4까지는 `Phone.CONTENT_URI`(전화번호가 있는 행)만 훑어서 **번호가 없는 연락처**가
 * 통째로 빠졌습니다. v1.1.5부터는 `Contacts.CONTENT_URI`(전체 연락처)를 기준으로
 * 이름 · 모든 전화번호 · 이메일 · 메모 · 카톡 연동을 모아 **연락처 한 건 = 색인 한 건**으로
 * 만듭니다(`sourceKey = "contact:<contactId>"`).
 *
 * 안드로이드 API를 직접 만지지 않는 순수 함수만 두어 JVM 단위 테스트로 그대로 검증합니다.
 * `DeviceIndexer`가 ContactsContract에서 읽은 값을 [ContactRecord]로 모아 넘깁니다.
 */
object ContactIndexer {

    /** 메모는 이 길이까지만 본문에 담습니다(검색 대상 · 메모리 부담 상한). */
    const val NOTE_LIMIT = 300

    /** 결과 카드 부제에 보일 메모 요약 길이. */
    const val NOTE_SUMMARY_LIMIT = 40

    /** 본문(이름 · 번호 · 이메일 · 메모) 전체 상한. */
    const val BODY_LIMIT = 700

    /** 전화번호 한 건. 주 번호 판단에 쓰는 플래그를 함께 둡니다. */
    data class PhoneNumber(
        val number: String,
        val primary: Boolean = false,
        val superPrimary: Boolean = false
    )

    /**
     * ContactsContract에서 읽은 연락처 한 건.
     * `numbers`는 슈퍼 주 번호 → 주 번호 순으로 정렬해 넘기는 것을 권장합니다.
     */
    data class ContactRecord(
        val contactId: Long,
        val name: String = "",
        val numbers: List<PhoneNumber> = emptyList(),
        val emails: List<String> = emptyList(),
        val note: String = "",
        val kakaoUri: String = ""
    )

    fun seeds(records: List<ContactRecord>): List<HitSeed> {
        val out = ArrayList<HitSeed>(records.size)
        for (record in records) {
            val seed = seed(record) ?: continue
            out.add(seed)
        }
        return out
    }

    /**
     * 연락처 한 건 → 검색 색인 한 건.
     * 이름 · 번호 · 이메일 · 메모가 **모두 비어 있으면** null(색인하지 않음).
     */
    fun seed(record: ContactRecord): HitSeed? {
        val name = record.name.trim()
        val numbers = record.numbers.map { it.number.trim() }.filter { it.isNotEmpty() }.distinct()
        val digits = numbers.map { digitsOf(it) }.filter { it.length >= 3 }.distinct()
        val emails = record.emails.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val note = normalizeNote(record.note)

        if (name.isEmpty() && numbers.isEmpty() && emails.isEmpty() && note.isEmpty()) {
            return null
        }

        val primary = primaryNumberOf(record.numbers)
        val title = when {
            name.isNotEmpty() -> name
            primary.isNotEmpty() -> primary
            emails.isNotEmpty() -> emails.first()
            else -> "(이름 없음)"
        }
        val subtitle = subtitleOf(primary, numbers.size, note, emails)

        return HitSeed(
            sourceKey = "contact:${record.contactId}",
            title = title,
            subtitle = subtitle,
            body = bodyOf(name, numbers, digits, note, emails),
            ref = primary,
            extra = record.kakaoUri.trim()
        )
    }

    /** 슈퍼 주 번호 → 주 번호 → 첫 번호 순으로 **대표 번호**를 고릅니다. */
    fun primaryNumberOf(numbers: List<PhoneNumber>): String {
        val usable = numbers.filter { it.number.trim().isNotEmpty() }
        if (usable.isEmpty()) return ""
        val superPrimary = usable.firstOrNull { it.superPrimary }
        if (superPrimary != null) return superPrimary.number.trim()
        val primary = usable.firstOrNull { it.primary }
        if (primary != null) return primary.number.trim()
        return usable.first().number.trim()
    }

    /**
     * 부제: `번호 · 메모 요약` (v1.1.5).
     * 번호가 없으면 이메일이나 메모를 보여 주고, 그것도 없으면 "번호 없음".
     */
    fun subtitleOf(primary: String, numberCount: Int, note: String, emails: List<String>): String {
        val parts = ArrayList<String>(3)
        if (primary.isNotEmpty()) {
            parts.add(if (numberCount > 1) "$primary 외 ${numberCount - 1}" else primary)
        }
        val summary = noteSummary(note)
        if (summary.isNotEmpty()) parts.add(summary)
        if (parts.isEmpty() && emails.isNotEmpty()) parts.add(emails.first())
        return parts.joinToString(" · ").ifEmpty { "번호 없음" }
    }

    /** 메모를 한 줄로 다듬고 [NOTE_SUMMARY_LIMIT]자까지만 보여 줍니다. */
    fun noteSummary(note: String): String {
        val flat = normalizeNote(note)
        if (flat.isEmpty()) return ""
        return if (flat.length > NOTE_SUMMARY_LIMIT) flat.substring(0, NOTE_SUMMARY_LIMIT).trimEnd() + "…" else flat
    }

    /** 메모의 줄바꿈·연속 공백을 한 칸으로 줄이고 [NOTE_LIMIT]자까지 자릅니다. */
    fun normalizeNote(note: String): String {
        if (note.isEmpty()) return ""
        val sb = StringBuilder(note.length)
        var lastSpace = false
        for (c in note) {
            val ch = if (c == '\n' || c == '\r' || c == '\t') ' ' else c
            if (ch == ' ') {
                if (lastSpace || sb.isEmpty()) continue
                lastSpace = true
            } else {
                lastSpace = false
            }
            sb.append(ch)
            if (sb.length >= NOTE_LIMIT) break
        }
        return sb.toString().trim()
    }

    /** 이름 · 번호 · 숫자열 · 메모 · 이메일을 모두 담은 검색 본문. */
    fun bodyOf(name: String, numbers: List<String>, digits: List<String>, note: String, emails: List<String>): String {
        val sb = StringBuilder(name.length + note.length + 96)
        fun append(value: String) {
            if (value.isEmpty()) return
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(value)
        }
        append(name)
        numbers.forEach { append(it) }
        digits.forEach { append(it) }
        append(note)
        emails.forEach { append(it) }
        val body = sb.toString().trim()
        return if (body.length > BODY_LIMIT) body.substring(0, BODY_LIMIT) else body
    }

    /** 하이픈·공백을 뺀 숫자열. "010-1234-5678" → "01012345678" */
    fun digitsOf(value: String): String {
        val sb = StringBuilder(value.length)
        for (c in value) {
            if (c.isDigit()) sb.append(c)
        }
        return sb.toString()
    }
}
