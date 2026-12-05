package com.ksk.quicksearch.bookmark

import android.content.Context
import java.io.File
import java.io.IOException

/**
 * 마지막으로 불러온 `bookmarks.html` 사본을 앱 안(`filesDir`)에 남겨 둡니다 (v1.1.4).
 *
 * 드라이브 연결이 잠시 끊기거나 토큰이 만료돼도, 다음 색인에서 이 사본으로 북마크 목록을
 * 그대로 유지할 수 있습니다. 기기 밖으로 나가지 않습니다.
 */
object BookmarkStore {

    private const val LOCAL_FILE = "bookmarks_local.html"
    private const val MAX_BYTES = 24L * 1024 * 1024

    fun file(context: Context): File = File(context.filesDir, LOCAL_FILE)

    /** 사본을 새로 씁니다. 실패하면 IOException. */
    fun save(context: Context, html: String): File {
        val target = file(context)
        val temp = File(context.filesDir, LOCAL_FILE + ".tmp")
        temp.writeText(html, Charsets.UTF_8)
        if (target.exists() && !target.delete()) throw IOException("이전 사본을 지우지 못했습니다")
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        return target
    }

    /** 저장된 사본(없거나 읽지 못하면 null). */
    fun read(context: Context): String? = try {
        val target = file(context)
        if (!target.isFile || target.length() <= 0L || target.length() > MAX_BYTES) {
            null
        } else {
            target.readText(Charsets.UTF_8)
        }
    } catch (t: Throwable) {
        null
    }

    fun savedAt(context: Context): Long = try {
        file(context).lastModified()
    } catch (t: Throwable) {
        0L
    }
}
