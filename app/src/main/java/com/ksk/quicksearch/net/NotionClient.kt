package com.ksk.quicksearch.net

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

data class NotionPage(
    val id: String,
    val title: String,
    val url: String,
    val editedAt: Long
)

/**
 * 노션 검색 API로 integration에 공유된 페이지 목록을 가져옵니다.
 * 토큰은 설정 화면에서 입력한 Internal Integration Token.
 */
class NotionClient(private val token: String) {

    fun listPages(): List<NotionPage> {
        val pages = ArrayList<NotionPage>(256)
        var cursor: String? = null
        var page = 0
        while (page < MAX_PAGES) {
            val body = JSONObject().apply {
                put("filter", JSONObject().put("value", "page").put("property", "object"))
                put("sort", JSONObject().put("direction", "descending").put("timestamp", "last_edited_time"))
                put("page_size", 100)
                if (cursor != null) put("start_cursor", cursor)
            }
            val response = HttpJson.postJson(
                ENDPOINT,
                mapOf(
                    "Authorization" to "Bearer $token",
                    "Notion-Version" to NOTION_VERSION
                ),
                body
            )
            val results: JSONArray = response.optJSONArray("results") ?: break
            for (index in 0 until results.length()) {
                val item = results.optJSONObject(index) ?: continue
                val id = item.optString("id")
                if (id.isBlank()) continue
                pages.add(
                    NotionPage(
                        id = id,
                        title = titleOf(item),
                        url = item.optString("url"),
                        editedAt = parseTime(item.optString("last_edited_time"))
                    )
                )
            }
            val hasMore = response.optBoolean("has_more")
            val next = response.optString("next_cursor")
            cursor = if (hasMore && next.isNotBlank()) next else null
            page++
            if (cursor == null) break
        }
        return pages
    }

    /** 토큰이 살아 있는지 확인 (설정 화면의 "연결 확인"용). */
    fun whoAmI(): String {
        val response = HttpJson.getJson(
            "https://api.notion.com/v1/users/me",
            mapOf("Authorization" to "Bearer $token", "Notion-Version" to NOTION_VERSION)
        )
        val name = response.optString("name")
        return name.ifBlank { response.optString("id") }
    }

    private fun titleOf(page: JSONObject): String {
        val properties = page.optJSONObject("properties")
        if (properties != null) {
            val keys = properties.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val property = properties.optJSONObject(key) ?: continue
                if (property.optString("type") != "title") continue
                val array = property.optJSONArray("title") ?: continue
                val text = plainText(array)
                if (text.isNotBlank()) return text.trim()
            }
        }
        val childPage = page.optJSONObject("child_page")
        if (childPage != null) {
            val title = childPage.optString("title")
            if (title.isNotBlank()) return title.trim()
        }
        return "(제목 없음)"
    }

    private fun plainText(array: JSONArray): String {
        val builder = StringBuilder()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            builder.append(item.optString("plain_text"))
        }
        return builder.toString()
    }

    private fun parseTime(value: String): Long {
        if (value.isBlank()) return 0L
        return try {
            Instant.parse(value).toEpochMilli()
        } catch (t: Throwable) {
            0L
        }
    }

    companion object {
        private const val ENDPOINT = "https://api.notion.com/v1/search"
        private const val NOTION_VERSION = "2022-06-28"
        private const val MAX_PAGES = 30
    }
}
