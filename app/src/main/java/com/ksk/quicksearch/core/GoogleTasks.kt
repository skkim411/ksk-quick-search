package com.ksk.quicksearch.core

import org.json.JSONObject

/**
 * v1.2.23(성국님 지시 "1번 방법으로 솔이를 빼고 그 자리에 넣어줘"): 검색창의 **구글 할 일(Google Tasks)
 * 자동 등록** 버튼이 여울이 배포하는 **Google Apps Script 웹앱**과 주고받는 규격입니다.
 *
 * 창을 바꾸지 않고(브라우저·앱 전환 없이) 백그라운드 HTTP POST 한 번으로 할 일을 등록하고,
 * 결과 토스트만 띄웁니다. 2026-12-12에 여울이 보내온 GAS 스펙(본문 키 `key`·`title`, 오류 코드)에
 * 1:1로 맞춰 두었습니다. 안드로이드 API를 쓰지 않는 순수 규격이라 JVM 단위 테스트로 그대로 확인합니다.
 *
 * [요청]  POST {웹앱 URL}
 *  - Content-Type: application/json; charset=utf-8
 *  - 본문: {"key":"<인증키>","title":"<할일 제목>"}
 *  - (선택) Authorization: Bearer {인증 키} — 키가 있을 때만 답니다. GAS 는 본문 `key` 로 인증합니다.
 *
 * [응답]  HTTP 200 + JSON
 *  - 성공: {"ok":true,"id":"<구글 할 일 ID>","title":"<등록된 제목>"}
 *  - 실패: {"ok":false,"error":"unauthorized" | "empty_title" | ...}
 *  - GAS 는 POST 에 302 Found 로 답하고 `script.googleusercontent.com` 으로 넘기므로, 앱은 리다이렉트를
 *    따라가며(POST → GET) 그 GET 응답의 JSON 을 읽습니다([com.ksk.quicksearch.net.HttpJson.postJsonFollow]).
 */
object GoogleTasks {

    /**
     * v1.2.23: 여울이 배포한 웹앱 주소 — 설정 화면 기본값입니다.
     * 성국님이 설정에서 다른 주소로 바꿀 수 있습니다.
     */
    const val DEFAULT_URL =
        "https://script.google.com/macros/s/AKfycbyn1DWKY8utelp2s7wFNWdSPTzltzwFq0bNeaJouDLBpePkbTWdnrTHWrt9vmaKpqEz/exec"

    /** 레일 버튼 id. [SearchButtons.GOOGLE_TASKS] 와 같은 값입니다. */
    const val BUTTON_ID = "google_tasks"

    /** 요청 JSON 키 — GAS 가 읽는 이름 그대로(`body.key` · `body.title`). */
    const val KEY_TITLE = "title"
    const val KEY_TOKEN = "key"

    /** 요청 Content-Type. */
    const val CONTENT_TYPE = "application/json; charset=utf-8"

    /** 구글 할 일 제목 길이 한도(구글 쪽 한도 1024자). 넘치면 잘라 보냅니다. */
    const val TITLE_MAX = 1024

    /** 화면에 띄우는 안내 문구 — 테스트에서도 같은 값을 씁니다. */
    const val NO_QUERY = "검색어가 없습니다"
    const val NO_URL = "설정 › 구글 할 일에 웹앱 주소를 먼저 넣어 주세요"
    const val BUSY = "할 일을 등록하는 중입니다"
    const val SUCCESS = "할 일에 등록했습니다"
    const val DEFAULT_FAILURE = "등록하지 못했습니다"

    /** GAS 가 돌려주는 오류 코드 → 성국님께 보여 줄 한 줄. */
    const val ERROR_UNAUTHORIZED = "인증 키를 확인해 주세요"
    const val ERROR_EMPTY_TITLE = "할 일 내용을 입력해 주세요"

    /** 등록 결과. [ok] 가 false 면 [message] 에 이유가 담깁니다. */
    data class Result(
        val ok: Boolean,
        val message: String,
        val title: String = "",
        val taskId: String = ""
    )

    /**
     * 붙여 넣은 웹앱 주소를 정리합니다. 앞뒤 공백을 지우고, 주소가 아닌 값이면 빈 문자열을 돌려줍니다.
     * (`script.google.com/macros/s/.../exec` 처럼 `https://` 를 빠뜨린 경우에도 붙여 줍니다.)
     */
    fun normalizeUrl(raw: String): String {
        val value = raw.trim()
        if (value.isEmpty()) return ""
        // 주소 중간에 공백이 있으면 주소가 아닙니다(주소가 아닌 값을 저장해 두고 계속 실패하지 않게).
        if (value.any { it.isWhitespace() }) return ""
        val withScheme = when {
            value.startsWith("http://", ignoreCase = true) -> value
            value.startsWith("https://", ignoreCase = true) -> value
            value.startsWith("script.google.com", ignoreCase = true) ||
                value.startsWith("script.googleusercontent.com", ignoreCase = true) -> "https://" + value
            else -> return ""
        }
        val schemeEnd = withScheme.indexOf("://")
        if (schemeEnd <= 0 || schemeEnd + 3 >= withScheme.length) return ""
        return withScheme
    }

    /**
     * 요청 본문 JSON — `key` 와 `title` **둘만** 넣습니다(2026-12-12 여울 스펙).
     * 제목은 앞뒤 공백을 지우고 [TITLE_MAX] 자로 자릅니다.
     */
    fun payload(title: String, token: String): JSONObject {
        val text = title.trim().let { if (it.length > TITLE_MAX) it.substring(0, TITLE_MAX) else it }
        return JSONObject()
            .put(KEY_TOKEN, token.trim())
            .put(KEY_TITLE, text)
    }

    /** 요청 헤더. 키가 있을 때만 Bearer 인증을 답니다(보조 — 인증은 본문 `key`). */
    fun headers(token: String): Map<String, String> {
        val key = token.trim()
        if (key.isEmpty()) return emptyMap()
        return mapOf("Authorization" to "Bearer " + key)
    }

    /**
     * GAS 가 돌려준 JSON 을 결과로 풉니다.
     *  - `ok == true` → 성공(`id`·`title` 보관).
     *  - `ok == false` → 실패. `error` 코드를 한국어 안내로 바꿉니다([errorText]).
     *  - `ok` 가 없으면 `error` 가 있으면 실패, `id`·`title` 이 있으면 성공, 둘 다 없으면 성공(HTTP 2xx 전제).
     */
    fun parseResponse(json: JSONObject): Result {
        val title = json.optString(KEY_TITLE).trim()
        val id = json.optString("id").trim()
        if (json.has("ok")) {
            val ok = json.optBoolean("ok", false)
            return if (ok) {
                Result(true, SUCCESS, title, id)
            } else {
                Result(false, errorText(json))
            }
        }
        val error = json.optString("error").trim()
        if (error.isNotEmpty()) return Result(false, errorText(json))
        if (id.isNotEmpty() || title.isNotEmpty()) return Result(true, SUCCESS, title, id)
        return Result(true, SUCCESS)
    }

    /** 본문 문자열을 그대로 풀어 봅니다. 빈 본문은 성공(HTTP 2xx 전제)으로 봅니다. */
    fun parseResponseText(raw: String): Result {
        val text = raw.trim()
        if (text.isEmpty()) return Result(true, SUCCESS)
        val json = runCatching { JSONObject(text) }.getOrNull()
            ?: return Result(false, "웹앱 응답을 읽지 못했습니다 · 주소와 '액세스 권한: 모든 사용자' 설정을 확인해 주세요")
        return parseResponse(json)
    }

    /**
     * 실패 응답의 `error` 코드를 성국님이 바로 알아볼 문구로 바꿉니다.
     * 모르는 코드는 코드 그대로(160자까지) 보여 줍니다.
     */
    fun errorText(json: JSONObject): String {
        val code = json.optString("error").trim()
        val message = json.optString("message").trim()
        return when (code) {
            "unauthorized" -> ERROR_UNAUTHORIZED
            "empty_title" -> ERROR_EMPTY_TITLE
            "invalid_json" -> "요청 형식을 웹앱이 읽지 못했습니다"
            "" -> message.ifEmpty { DEFAULT_FAILURE }.take(160)
            else -> (code + if (message.isEmpty()) "" else " · " + message).take(160)
        }
    }

    /** 예외를 사용자에게 보여 줄 한 줄로 바꿉니다. */
    fun failureMessage(error: Throwable): String {
        val raw = error.message.orEmpty().trim()
        val text = when {
            raw.contains("HTTP 401") || raw.contains("HTTP 403") ->
                "웹앱이 요청을 거부했습니다(" + statusOf(raw) + ") · 공개 범위와 인증 키를 확인해 주세요"
            raw.startsWith("HTTP 5") ->
                "웹앱에서 오류가 났습니다(" + statusOf(raw) + ")"
            raw.contains("JSONException") || raw.contains("Value ") || raw.contains("Unterminated") ->
                "웹앱 응답을 읽지 못했습니다 · 주소와 공개 설정을 확인해 주세요"
            raw.isEmpty() -> "연결하지 못했습니다"
            else -> raw
        }
        return text.take(160)
    }

    /** "HTTP 403: ..." 에서 "HTTP 403" 만 뽑습니다. */
    private fun statusOf(message: String): String {
        val end = message.indexOf(':')
        return if (end > 0) message.substring(0, end).trim() else message.take(24)
    }

    /** 실패 토스트에 붙일 문구. */
    fun failureToast(detail: String): String = "할 일 등록 실패 · " + detail
}
