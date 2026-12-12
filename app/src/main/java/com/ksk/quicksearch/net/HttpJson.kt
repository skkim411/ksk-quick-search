package com.ksk.quicksearch.net

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** 외부 라이브러리 없이 HttpURLConnection + org.json 만 쓰는 최소 HTTP 클라이언트. */
object HttpJson {

    fun getJson(url: String, headers: Map<String, String>): JSONObject =
        request("GET", url, headers, null, null)

    fun postJson(url: String, headers: Map<String, String>, body: JSONObject): JSONObject =
        request("POST", url, headers, body.toString(), "application/json")

    /**
     * v1.2.23: **리다이렉트를 직접 따라가는** JSON POST.
     *
     * Google Apps Script 웹앱은 `doPost` 결과를 바로 주지 않고 `302 Found` + `script.googleusercontent.com`
     * 주소로 답합니다. `HttpURLConnection` 은 기본값(`instanceFollowRedirects = true`)에서도 POST 를 따라갈 때
     * 본문을 잃거나 예외를 내는 경우가 있어, 여기서는 리다이렉트를 끄고 한 단계씩 직접 따라갑니다.
     *
     *  - 301 · 302 · 303: 브라우저와 같은 규칙으로 **GET** 으로 바꿔 따라갑니다(GAS 의 POST→GET 리다이렉트).
     *  - 307 · 308: 메서드(POST)와 본문을 그대로 유지해 다시 보냅니다.
     *  - 상대 주소(`Location: /macros/...`)도 현재 주소 기준으로 풀어 씁니다.
     *  - 최대 [MAX_REDIRECTS] 번까지. 그보다 많거나 Location 이 없으면 IOException.
     */
    fun postJsonFollow(url: String, headers: Map<String, String>, body: JSONObject): JSONObject =
        request("POST", url, headers, body.toString(), "application/json", followRedirects = true)

    /**
     * 본문을 바이트 그대로 받아 옵니다(bookmarks.html 같은 파일 내려받기용).
     * [maxBytes] 를 넘으면 그 자리에서 IOException 으로 멈춥니다.
     */
    fun getBytes(
        url: String,
        headers: Map<String, String>,
        maxBytes: Int = DEFAULT_MAX_BYTES
    ): ByteArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.setRequestProperty("Accept", "*/*")
            headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            val code = connection.responseCode
            if (code !in 200..299) {
                val text = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                throw IOException("HTTP $code: " + text.take(300))
            }
            val out = ByteArrayOutputStream(64 * 1024)
            connection.inputStream.use { stream ->
                val chunk = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = stream.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        throw IOException("파일이 너무 큽니다 (" + (maxBytes / 1024 / 1024) + "MB 초과)")
                    }
                    out.write(chunk, 0, read)
                }
            }
            return out.toByteArray()
        } finally {
            connection.disconnect()
        }
    }

    private const val DEFAULT_MAX_BYTES = 16 * 1024 * 1024

    /** v1.2.23: 따라갈 리다이렉트 최대 횟수. */
    const val MAX_REDIRECTS = 5

    /** 리다이렉트로 보는 응답 코드. */
    fun isRedirect(code: Int): Boolean = code == 301 || code == 302 || code == 303 || code == 307 || code == 308

    /**
     * v1.2.23: 리다이렉트 뒤에 다시 보낼 **메서드**. 301·302·303 은 GET(브라우저 규칙), 307·308 은 그대로.
     * 순수 함수라 서버 없이 단위 테스트로 확인합니다.
     */
    fun methodAfterRedirect(code: Int, method: String): String =
        if (code == 307 || code == 308) method else "GET"

    /**
     * v1.2.23: `Location` 값을 현재 주소 기준의 절대 주소로 풉니다. 빈 값이면 null.
     * 순수 함수라 서버 없이 단위 테스트로 확인합니다.
     */
    fun resolveLocation(currentUrl: String, location: String?): String? {
        val value = location?.trim().orEmpty()
        if (value.isEmpty()) return null
        return runCatching { URL(URL(currentUrl), value).toString() }.getOrNull()
    }

    private fun encodeForm(form: Map<String, String>): String =
        form.entries.joinToString("&") { (key, value) ->
            URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
        }

    /** 드라이브 refresh token 교환처럼 `application/x-www-form-urlencoded` 로 보내는 POST. */
    fun postForm(url: String, form: Map<String, String>): JSONObject =
        request("POST", url, emptyMap(), encodeForm(form), "application/x-www-form-urlencoded")

    private fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        contentType: String?,
        followRedirects: Boolean = false
    ): JSONObject {
        var target = url
        var verb = method
        var payload = body
        var type = contentType
        var hops = 0
        while (true) {
            var next: String? = null
            val connection = URL(target).openConnection() as HttpURLConnection
            try {
                // v1.2.23: 리다이렉트는 아래에서 직접 따라갑니다(자동 따라가기는 POST 본문을 잃을 수 있음).
                connection.instanceFollowRedirects = false
                connection.requestMethod = verb
                connection.connectTimeout = 15000
                connection.readTimeout = 25000
                connection.setRequestProperty("Accept", "application/json")
                headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
                if (payload != null) {
                    connection.doOutput = true
                    if (type != null) {
                        connection.setRequestProperty("Content-Type", type)
                    }
                    // v1.2.23: 본문 길이를 미리 알려 청크 전송을 피합니다(GAS·구글 엔드포인트가 안전).
                    val bytes = payload.toByteArray(Charsets.UTF_8)
                    connection.setFixedLengthStreamingMode(bytes.size)
                    connection.outputStream.use { stream ->
                        stream.write(bytes)
                    }
                }
                val code = connection.responseCode
                if (followRedirects && isRedirect(code)) {
                    val resolved = resolveLocation(target, connection.getHeaderField("Location"))
                    if (resolved == null || hops >= MAX_REDIRECTS) {
                        throw IOException("HTTP $code: 리다이렉트를 따라갈 수 없습니다")
                    }
                    hops++
                    next = resolved
                    val nextMethod = methodAfterRedirect(code, verb)
                    if (nextMethod != verb) {
                        verb = nextMethod
                        payload = null
                        type = null
                    }
                } else {
                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                    val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    if (code !in 200..299) {
                        throw IOException("HTTP $code: " + text.take(300))
                    }
                    if (text.isBlank()) return JSONObject()
                    return JSONObject(text)
                }
            } finally {
                connection.disconnect()
            }
            val hopTarget = next ?: throw IOException("HTTP 리다이렉트를 따라가지 못했습니다")
            target = hopTarget
        }
    }
}
