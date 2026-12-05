package com.ksk.quicksearch.bookmark

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** 북마크 한 건. 크롬이 내보낸 `bookmarks.html` 의 `<DT><A HREF=...>` 하나에 해당합니다. */
data class Bookmark(
    val title: String,
    val url: String,
    /** `북마크바/업무/2026` 처럼 폴더를 위에서 아래로 이은 경로. 최상위면 빈 값. */
    val folderPath: String,
    /** ADD_DATE(초 단위) → 밀리초. 값이 없으면 0. */
    val addDateMillis: Long
)

/**
 * 크롬·엣지·파이어폭스가 내보내는 Netscape 형식 북마크 HTML 파서 (v1.1.4).
 *
 * ```
 * <DL><p>
 *   <DT><H3 ADD_DATE="1699...">북마크바</H3>
 *   <DL><p>
 *     <DT><A HREF="https://github.com" ADD_DATE="1699...">깃허브</A>
 *   </DL><p>
 * </DL><p>
 * ```
 *
 * 수천 건짜리 파일도 한 번만 훑도록 정규식 없이 `indexOf` 로 태그 경계를 찾아 나갑니다.
 * `<H3>` 를 만나면 폴더 이름을 기억해 두었다가 바로 뒤의 `<DL>` 에서 스택에 넣고,
 * `</DL>` 에서 하나씩 빼면서 지금 폴더 경로를 만듭니다.
 * 앱 코드(안드로이드)에 기대지 않아 JVM 단위 테스트로 그대로 검증할 수 있습니다.
 */
object BookmarkParser {

    const val DEFAULT_FILE_NAME = "bookmarks.html"

    /** 한 파일에서 읽을 최대 건수(색인 폭주 방지). */
    const val MAX_BOOKMARKS = 100_000

    private const val MAX_ENTITY_LENGTH = 12

    /** bookmarks.html 문자열을 북마크 목록으로 파싱합니다. */
    fun parse(html: String, limit: Int = MAX_BOOKMARKS): List<Bookmark> {
        if (html.isEmpty() || limit <= 0) return emptyList()
        val text = if (html[0] == '\uFEFF') html.substring(1) else html
        val out = ArrayList<Bookmark>(512)
        val folders = ArrayList<String>(16)
        var pendingFolder: String? = null
        var pos = 0
        val length = text.length

        while (pos < length && out.size < limit) {
            val lt = text.indexOf('<', pos)
            if (lt < 0) break

            // 주석은 통째로 건너뜁니다.
            if (text.startsWith("<!--", lt)) {
                val end = text.indexOf("-->", lt + 4)
                pos = if (end < 0) length else end + 3
                continue
            }

            var nameStart = lt + 1
            var closing = false
            if (nameStart < length && text[nameStart] == '/') {
                closing = true
                nameStart++
            }
            var nameEnd = nameStart
            while (nameEnd < length && text[nameEnd].isLetterOrDigit()) nameEnd++
            val tag = text.substring(nameStart, nameEnd).lowercase()

            when {
                tag == "dl" -> {
                    if (closing) {
                        if (folders.isNotEmpty()) folders.removeAt(folders.size - 1)
                    } else {
                        folders.add(pendingFolder ?: "")
                        pendingFolder = null
                    }
                    pos = afterTag(text, nameEnd)
                }

                tag == "h3" && !closing -> {
                    val gt = tagEnd(text, nameEnd)
                    if (gt < 0) break
                    val close = indexOfIgnoreCase(text, "</h3", gt + 1)
                    val end = if (close < 0) length else close
                    pendingFolder = decodeEntities(stripTags(text.substring(gt + 1, end))).trim()
                    pos = if (close < 0) length else afterTag(text, close + 4)
                }

                tag == "a" && !closing -> {
                    val gt = tagEnd(text, nameEnd)
                    if (gt < 0) break
                    val href = attribute(text, nameEnd, gt, "href")
                    if (href.isNullOrBlank()) {
                        pos = gt + 1
                    } else {
                        val addDate = attribute(text, nameEnd, gt, "add_date")
                        // `</a` 는 3글자라 `>` 위치(close + 3)부터 태그 끝을 찾습니다.
                        val close = indexOfIgnoreCase(text, "</a", gt + 1)
                        val end = if (close < 0) length else close
                        val title = decodeEntities(stripTags(text.substring(gt + 1, end))).trim()
                        out.add(
                            Bookmark(
                                title = title,
                                url = decodeEntities(href).trim(),
                                folderPath = folderPathOf(folders),
                                addDateMillis = parseAddDate(addDate)
                            )
                        )
                        pos = if (close < 0) length else afterTag(text, close + 3)
                    }
                }

                else -> pos = lt + 1
            }
        }
        return out
    }

    /**
     * 내려받은 바이트를 문자열로 바꿉니다.
     * BOM 을 떼고, UTF-8 로 읽히지 않으면 옛 한글 내보내기(EUC-KR)로 한 번 더 시도합니다.
     */
    fun decodeBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        val utf8 = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (t: Throwable) {
            null
        }
        if (utf8 != null) return if (utf8.startsWith("\uFEFF")) utf8.substring(1) else utf8
        return try {
            String(bytes, charset("EUC-KR"))
        } catch (t: Throwable) {
            String(bytes, Charsets.ISO_8859_1)
        }
    }

    /** 설정에 적힌 파일 이름(비어 있으면 기본값). */
    fun normalizedFileName(configured: String): String {
        val value = configured.trim()
        return if (value.isEmpty()) DEFAULT_FILE_NAME else value
    }

    /**
     * 드라이브 파일 이름이 북마크 파일인지 판단합니다.
     * 대소문자를 가리지 않고(`Bookmarks.HTML`), 확장자를 빼고 적은 이름(`bookmarks`)도 받아 줍니다.
     */
    fun matchesFileName(name: String, expected: String = DEFAULT_FILE_NAME): Boolean {
        val actual = name.trim()
        if (actual.isEmpty()) return false
        val target = normalizedFileName(expected)
        if (actual.equals(target, ignoreCase = true)) return true
        return stripHtmlExtension(actual).equals(stripHtmlExtension(target), ignoreCase = true)
    }

    /** HTML 엔티티(`&amp;` `&lt;` `&gt;` `&quot;` `&#39;` `&#x27;` 숫자 엔티티)를 글자로 되돌립니다. */
    fun decodeEntities(text: String): String {
        val amp = text.indexOf('&')
        if (amp < 0) return text
        val sb = StringBuilder(text.length)
        sb.append(text, 0, amp)
        var i = amp
        while (i < text.length) {
            val c = text[i]
            if (c != '&') {
                sb.append(c)
                i++
                continue
            }
            val semi = text.indexOf(';', i + 1)
            if (semi < 0 || semi - i > MAX_ENTITY_LENGTH) {
                sb.append(c)
                i++
                continue
            }
            val decoded = entityOf(text.substring(i + 1, semi))
            if (decoded == null) {
                sb.append(c)
                i++
            } else {
                sb.append(decoded)
                i = semi + 1
            }
        }
        return sb.toString()
    }

    /** 제목 안에 섞인 태그(`<IMG ...>` 등)를 지웁니다. */
    fun stripTags(text: String): String {
        if (text.indexOf('<') < 0) return text
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            if (text[i] == '<') {
                val gt = text.indexOf('>', i + 1)
                i = if (gt < 0) text.length else gt + 1
            } else {
                sb.append(text[i])
                i++
            }
        }
        return sb.toString()
    }

    // ---------------------------------------------------------------- 내부

    private fun entityOf(name: String): String? {
        when (name) {
            "amp", "AMP" -> return "&"
            "lt", "LT" -> return "<"
            "gt", "GT" -> return ">"
            "quot", "QUOT" -> return "\""
            "apos" -> return "'"
            "nbsp" -> return "\u00A0"
        }
        if (name.length < 2 || name[0] != '#') return null
        val code = if (name[1] == 'x' || name[1] == 'X') {
            name.substring(2).toIntOrNull(16)
        } else {
            name.substring(1).toIntOrNull()
        }
        if (code == null || code <= 0 || code > 0x10FFFF) return null
        return String(Character.toChars(code))
    }

    /** 태그 이름 뒤에서 따옴표 밖의 `>` 를 찾습니다. */
    private fun tagEnd(text: String, from: Int): Int {
        var i = from
        var quote = 0.toChar()
        while (i < text.length) {
            val c = text[i]
            if (quote != 0.toChar()) {
                if (c == quote) quote = 0.toChar()
            } else if (c == '"' || c == '\'') {
                quote = c
            } else if (c == '>') {
                return i
            }
            i++
        }
        return -1
    }

    private fun afterTag(text: String, from: Int): Int {
        val gt = text.indexOf('>', from)
        return if (gt < 0) text.length else gt + 1
    }

    /** `<A HREF="..." ADD_DATE="...">` 하나에서 속성 값을 읽습니다(이름 대소문자 무시). */
    private fun attribute(text: String, from: Int, to: Int, name: String): String? {
        var i = from
        while (i < to) {
            while (i < to && (text[i].isWhitespace() || text[i] == '/')) i++
            if (i >= to) break
            val nameStart = i
            while (i < to && text[i] != '=' && !text[i].isWhitespace()) i++
            val attrName = text.substring(nameStart, i)
            while (i < to && text[i].isWhitespace()) i++
            var value = ""
            if (i < to && text[i] == '=') {
                i++
                while (i < to && text[i].isWhitespace()) i++
                if (i < to && (text[i] == '"' || text[i] == '\'')) {
                    val quote = text[i]
                    i++
                    val valueStart = i
                    while (i < to && text[i] != quote) i++
                    value = text.substring(valueStart, i)
                    if (i < to) i++
                } else {
                    val valueStart = i
                    while (i < to && !text[i].isWhitespace() && text[i] != '>') i++
                    value = text.substring(valueStart, i)
                }
            }
            if (attrName.equals(name, ignoreCase = true)) return value
            if (i == nameStart) i++
        }
        return null
    }

    private fun indexOfIgnoreCase(text: String, needle: String, from: Int): Int {
        val last = text.length - needle.length
        var i = if (from < 0) 0 else from
        while (i <= last) {
            if (text.regionMatches(i, needle, 0, needle.length, ignoreCase = true)) return i
            i++
        }
        return -1
    }

    private fun folderPathOf(folders: List<String>): String {
        var first = -1
        for (index in folders.indices) {
            if (folders[index].isNotBlank()) {
                first = index
                break
            }
        }
        if (first < 0) return ""
        val sb = StringBuilder()
        for (index in first until folders.size) {
            val folder = folders[index]
            if (folder.isBlank()) continue
            if (sb.isNotEmpty()) sb.append('/')
            sb.append(folder)
        }
        return sb.toString()
    }

    /** ADD_DATE 는 초 단위입니다. 이미 밀리초로 들어 있으면 그대로 둡니다. */
    private fun parseAddDate(raw: String?): Long {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return 0L
        val seconds = value.toLongOrNull() ?: return 0L
        if (seconds <= 0L) return 0L
        return if (seconds < 100_000_000_000L) seconds * 1000L else seconds
    }

    private fun stripHtmlExtension(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".html") -> name.substring(0, name.length - 5)
            lower.endsWith(".htm") -> name.substring(0, name.length - 4)
            else -> name
        }
    }
}
