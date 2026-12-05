package com.ksk.quicksearch.net

import org.json.JSONObject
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
