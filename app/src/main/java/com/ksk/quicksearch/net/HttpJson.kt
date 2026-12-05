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

    fun postForm(url: String, form: Map<String, String>): JSONObject =
        request("POST", url, emptyMap(), encodeForm(form), "application/x-www-form-urlencoded")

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

    private fun encodeForm(form: Map<String, String>): String =
        form.entries.joinToString("&") { (key, value) ->
            URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
        }

    private fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        contentType: String?
    ): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15000
            connection.readTimeout = 25000
            connection.setRequestProperty("Accept", "application/json")
            headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            if (body != null) {
                connection.doOutput = true
                if (contentType != null) {
                    connection.setRequestProperty("Content-Type", contentType)
                }
                connection.outputStream.use { stream ->
                    stream.write(body.toByteArray(Charsets.UTF_8))
                }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IOException("HTTP $code: " + text.take(300))
            }
            if (text.isBlank()) return JSONObject()
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }
}
