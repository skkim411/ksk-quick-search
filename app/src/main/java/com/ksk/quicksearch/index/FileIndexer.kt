package com.ksk.quicksearch.index

import android.content.ContentUris
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.ksk.quicksearch.core.Formatters
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.Permissions
import com.ksk.quicksearch.data.HitSeed
import com.ksk.quicksearch.data.SearchDatabase
import java.io.File

/**
 * 기기 안의 모든 파일명·경로를 FTS 색인에 넣습니다.
 * 1) MediaStore 전체 파일 (content:// 로 바로 열 수 있음)
 * 2) 내부 저장소 직접 탐색 (MediaStore가 놓친 파일 보완)
 * 두 경로를 합치고 경로 기준으로 중복을 제거합니다.
 */
object FileIndexer {

    private const val MAX_FILES = 80000
    private val SKIP_DIRS = setOf(
        "Android/data",
        "Android/obb",
        "LOST.DIR",
        ".thumbnails",
        ".trash",
        ".cache"
    )

    /** @return 색인된 파일 수, 권한이 없으면 -1 */
    fun index(context: Context, db: SearchDatabase): Int {
        if (!Permissions.hasAllFilesAccess(context)) return -1
        val seen = HashSet<String>(8192)
        val counter = intArrayOf(0)
        val seeds = mediaStoreSeeds(context, seen, counter) + walkSeeds(seen, counter)
        return db.replaceKind(Kind.FILE, seeds)
    }

    private fun mediaStoreSeeds(
        context: Context,
        seen: MutableSet<String>,
        counter: IntArray
    ): Sequence<HitSeed> = sequence {
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED
        )
        val cursor = try {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                MediaStore.Files.FileColumns.DATE_MODIFIED + " DESC"
            )
        } catch (t: Throwable) {
            null
        }
        if (cursor == null) return@sequence

        cursor.use { c ->
            val idxId = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val idxName = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val idxData = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
            val idxSize = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
            val idxModified = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
            while (c.moveToNext()) {
                if (counter[0] >= MAX_FILES) break
                val path = c.getString(idxData).orEmpty()
                if (path.isEmpty()) continue
                val name = c.getString(idxName).orEmpty().ifEmpty { path.substringAfterLast('/') }
                if (name.isEmpty() || name.startsWith(".")) continue
                if (!seen.add(path)) continue
                val id = c.getLong(idxId)
                val size = c.getLong(idxSize)
                val modified = c.getLong(idxModified) * 1000L
                counter[0]++
                yield(
                    HitSeed(
                        sourceKey = "file:$path",
                        title = name,
                        subtitle = locationLabel(path) + sizeSuffix(size),
                        body = path,
                        ref = path,
                        extra = ContentUris.withAppendedId(collection, id).toString(),
                        modified = modified
                    )
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun walkSeeds(seen: MutableSet<String>, counter: IntArray): Sequence<HitSeed> = sequence {
        val root = try {
            Environment.getExternalStorageDirectory()
        } catch (t: Throwable) {
            null
        }
        if (root == null) return@sequence
        val rootPath = root.absolutePath
        val queue = ArrayDeque<File>()
        queue.add(root)
        while (queue.isNotEmpty() && counter[0] < MAX_FILES) {
            val dir = queue.removeFirst()
            val children = try {
                dir.listFiles()
            } catch (t: Throwable) {
                null
            } ?: continue
            for (child in children) {
                if (counter[0] >= MAX_FILES) break
                val name = child.name
                if (name.startsWith(".")) continue
                if (child.isDirectory) {
                    val relative = child.absolutePath.removePrefix("$rootPath/")
                    if (relative in SKIP_DIRS) continue
                    if (relative.startsWith("Android/data") || relative.startsWith("Android/obb")) continue
                    queue.add(child)
                } else {
                    val path = child.absolutePath
                    if (!seen.add(path)) continue
                    val size = try {
                        child.length()
                    } catch (t: Throwable) {
                        0L
                    }
                    counter[0]++
                    yield(
                        HitSeed(
                            sourceKey = "file:$path",
                            title = name,
                            subtitle = locationLabel(path) + sizeSuffix(size),
                            body = path,
                            ref = path,
                            extra = "",
                            modified = child.lastModified()
                        )
                    )
                }
            }
        }
    }

    private fun sizeSuffix(size: Long): String = if (size > 0) " · " + Formatters.fileSize(size) else ""

    private fun locationLabel(path: String): String {
        var relative = path
        val prefixes = listOf("/storage/emulated/0/", "/sdcard/", "/storage/")
        for (prefix in prefixes) {
            if (relative.startsWith(prefix)) {
                relative = relative.removePrefix(prefix)
                break
            }
        }
        val index = relative.lastIndexOf('/')
        return if (index <= 0) "내부 저장소" else relative.substring(0, index)
    }
}
