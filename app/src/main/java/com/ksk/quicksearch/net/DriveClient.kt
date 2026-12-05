package com.ksk.quicksearch.net

import org.json.JSONArray
import java.io.IOException
import java.net.URLEncoder
import java.time.Instant

data class DriveFile(
    val id: String,
    val name: String,
    val mimeType: String,
    val webViewLink: String,
    val modifiedAt: Long
)

/**
 * 구글 드라이브 파일 목록(이름·링크·수정일)만 가져와 로컬 FTS에 캐시합니다.
 * 드라이브 전체를 검색하는 대신 로컬 색인을 조회하므로 로컬 파일과 같은 속도가 나옵니다.
 */
class DriveClient(private val accessToken: String) {

    fun listFiles(): List<DriveFile> {
        val files = ArrayList<DriveFile>(1024)
        var pageToken: String? = null
        var page = 0
        while (page < MAX_PAGES) {
            val response = HttpJson.getJson(
                buildUrl(pageToken),
                mapOf("Authorization" to "Bearer $accessToken")
            )
            val array: JSONArray = response.optJSONArray("files") ?: break
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id")
                if (id.isBlank()) continue
                files.add(
                    DriveFile(
                        id = id,
                        name = item.optString("name"),
                        mimeType = item.optString("mimeType"),
                        webViewLink = item.optString("webViewLink"),
                        modifiedAt = parseTime(item.optString("modifiedTime"))
                    )
                )
            }
            val next = response.optString("nextPageToken")
            pageToken = if (next.isNotBlank()) next else null
            page++
            if (pageToken == null) break
        }
        return files
    }

    private fun buildUrl(pageToken: String?): String {
        val builder = StringBuilder(BASE)
        builder.append("?q=").append(encode("trashed = false"))
        builder.append("&pageSize=1000")
        builder.append("&fields=").append(encode("nextPageToken,files(id,name,mimeType,webViewLink,modifiedTime)"))
        builder.append("&orderBy=").append(encode("modifiedTime desc"))
        builder.append("&spaces=drive")
        builder.append("&corpora=allDrives")
        builder.append("&includeItemsFromAllDrives=true")
        builder.append("&supportsAllDrives=true")
        if (pageToken != null) builder.append("&pageToken=").append(encode(pageToken))
        return builder.toString()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun parseTime(value: String): Long {
        if (value.isBlank()) return 0L
        return try {
            Instant.parse(value).toEpochMilli()
        } catch (t: Throwable) {
            0L
        }
    }

    companion object {
        private const val BASE = "https://www.googleapis.com/drive/v3/files"
        private const val MAX_PAGES = 40
    }
}

/** refresh_token 으로 access_token 을 새로 받아옵니다. */
object GoogleAuth {
    fun refreshAccessToken(clientId: String, clientSecret: String, refreshToken: String): String {
        val response = HttpJson.postForm(
            "https://oauth2.googleapis.com/token",
            mapOf(
                "client_id" to clientId,
                "client_secret" to clientSecret,
                "refresh_token" to refreshToken,
                "grant_type" to "refresh_token"
            )
        )
        val token = response.optString("access_token")
        if (token.isBlank()) {
            throw IOException("구글 토큰 갱신 실패: " + response.toString().take(200))
        }
        return token
    }
}
