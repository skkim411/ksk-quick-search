package com.ksk.quicksearch.core

import android.content.Intent
import android.net.Uri
import com.ksk.quicksearch.data.Hit

/**
 * v1.2.20 (성국님 지시: "숫자만 입력 시 연락처 없어도 바로 자동 전화 걸기").
 *
 *  - 검색창에 숫자만 쳤는데 **연락처에 그 번호가 하나도 없을 때**, 검색 결과의 연락처 섹션에
 *    "입력한 번호" 한 줄([fallbackHit])을 만들어 바로 전화를 걸 수 있게 합니다.
 *  - 그 줄을 누르거나 오른쪽 전화 버튼을 누르면 다이얼 화면이 아니라 **곧바로 발신**합니다.
 *    `CALL_PHONE` 권한이 있으면 `ACTION_CALL`, 없으면 런타임 권한을 물은 뒤
 *    허용하면 `ACTION_CALL`, 거부했을 때만 `ACTION_DIAL`(다이얼 화면)로 내려갑니다([step]·[afterPermission]).
 *
 * 화면·엔진에서 같이 쓰는 규칙이라 안드로이드 API 없이 셀 수 있는 부분(숫자 판별·인텐트 모양)을
 * 이 파일에 모아 두고, 단위 테스트로 그대로 확인합니다.
 */
object PhoneDial {

    /** 이 자릿수부터 전화번호로 봅니다(119 같은 짧은 번호도 걸 수 있게 3자리). */
    const val MIN_DIGITS = 3

    /** 폴백 행의 보조 설명. */
    const val FALLBACK_SUBTITLE = "입력한 번호로 바로 전화 걸기"

    /** 폴백 행의 sourceKey 접두어. 색인에 없는 번호임을 이 값으로 구분합니다. */
    const val FALLBACK_SOURCE_PREFIX = "dial:"

    /** 폴백 행은 한 번에 하나뿐이라 고정 id를 씁니다(색인 id와 겹치지 않게 음수). */
    const val FALLBACK_HIT_ID = -1L

    /** 전화번호에서 흔히 쓰는 구분자 — 이 글자들은 빼고 숫자만 남깁니다. (`+`는 남겨 국제번호를 지킵니다) */
    private val SEPARATORS = charArrayOf(' ', '\t', '-', '.', '(', ')')

    /**
     * 검색어에서 공백·하이픈 같은 구분자를 뺀 값이 **숫자로만** 이루어지고 [MIN_DIGITS]자리 이상이면
     * 그 숫자들을 돌려줍니다. 아니면 null.
     *
     *  `01012345678` → "01012345678" · `010-1234-5678` → "01012345678" · `021 234 567` → "021234567"
     *  `119` → "119" · `010` → "010" · `12` → null(2자리) · `김성국` → null · `010abc` → null
     */
    fun digitsOnly(query: String): String? {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return null
        val sb = StringBuilder(trimmed.length)
        for (c in trimmed) {
            if (c.isWhitespace() || c in SEPARATORS) continue
            if (!c.isDigit()) return null
            sb.append(c)
        }
        return if (sb.length >= MIN_DIGITS) sb.toString() else null
    }

    /**
     * 숫자만 입력했는데 연락처 결과가 **0건**일 때 띄울 폴백 행.
     * 연락처 결과가 1건이라도 있으면([contactResults] > 0) 만들지 않습니다(기존 결과를 가리지 않게).
     */
    fun fallbackHit(query: String, contactResults: Int): Hit? {
        if (contactResults > 0) return null
        val digits = digitsOnly(query) ?: return null
        return Hit(
            id = FALLBACK_HIT_ID,
            kind = Kind.CONTACT,
            sourceKey = FALLBACK_SOURCE_PREFIX + digits,
            title = digits,
            subtitle = FALLBACK_SUBTITLE,
            body = digits,
            ref = digits,
            extra = "",
            modified = 0L,
            searchCount = 0,
            lastUsed = 0L,
            rank = 0.0
        )
    }

    /** 이 결과 줄이 "입력한 번호" 폴백 행인가(연락처 상세가 아니라 바로 발신). */
    fun isFallback(sourceKey: String): Boolean = sourceKey.startsWith(FALLBACK_SOURCE_PREFIX)

    /** 권한을 이미 가졌는지에 따라 지금 할 일. */
    enum class Step {
        /** 바로 발신(ACTION_CALL). */
        CALL,

        /** 런타임 권한 요청을 띄운다. */
        ASK_PERMISSION,

        /** 다이얼 화면만 연다(ACTION_DIAL). */
        DIAL
    }

    /** 권한 보유 여부 → 지금 할 일. 없으면 먼저 물어봅니다. */
    fun step(permissionGranted: Boolean): Step =
        if (permissionGranted) Step.CALL else Step.ASK_PERMISSION

    /** 권한 요청 결과 → 할 일. 허용하면 발신, 거부하면 다이얼 화면으로만. */
    fun afterPermission(granted: Boolean): Step =
        if (granted) Step.CALL else Step.DIAL

    /** 숫자와 `+`만 남긴 번호. 남는 게 없으면 null. */
    fun cleanNumber(number: String): String? {
        val cleaned = number.filter { it.isDigit() || it == '+' }
        return if (cleaned.isEmpty()) null else cleaned
    }

    /** 곧바로 거는 인텐트(`ACTION_CALL` · `tel:`). 번호가 비면 null. */
    fun callIntent(number: String): Intent? {
        val cleaned = cleanNumber(number) ?: return null
        return Intent(Intent.ACTION_CALL, Uri.parse("tel:$cleaned"))
    }

    /** 다이얼 화면만 여는 인텐트(`ACTION_DIAL` · `tel:`). 번호가 비면 null. */
    fun dialIntent(number: String): Intent? {
        val cleaned = cleanNumber(number) ?: return null
        return Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned"))
    }
}
