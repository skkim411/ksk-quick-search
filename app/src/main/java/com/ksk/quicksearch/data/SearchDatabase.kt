package com.ksk.quicksearch.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.search.SearchQueryParser

/**
 * FTS5(없으면 FTS4) 색인 + 통계를 담는 단일 DB.
 *
 * 구조
 *  - entries : 실제 데이터(제목/부제/본문/참조). kind + source_key가 유일키.
 *  - search_index : FTS 가상 테이블. entries의 트리거로 자동 동기화(rowid = entries._id).
 *  - stats : 클릭/조회 빈도. 재색인해도 유지되어 노션 점수 계산에 쓰입니다.
 *  - meta : 마지막 동기화 시각, 건수, FTS 엔진 종류 저장.
 */
class SearchDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, Sql.DB_NAME, null, Sql.DB_VERSION) {

    @Volatile
    private var engineCache: String? = null

    /** 색인이 바뀔 때마다 1씩 증가. 검색 캐시 무효화에 쓰입니다. */
    @Volatile
    private var generation = 0

    init {
        // 색인 쓰기(동기화)와 검색 읽기가 서로를 막지 않도록 WAL 모드를 켭니다.
        try {
            setWriteAheadLoggingEnabled(true)
        } catch (t: Throwable) {
            // WAL을 지원하지 않는 기기에서는 기본 모드로 동작합니다.
        }
    }

    fun generation(): Int = generation

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(Sql.CREATE_ENTRIES)
        db.execSQL(Sql.CREATE_STATS)
        db.execSQL(Sql.CREATE_META)
        db.execSQL(Sql.CREATE_INDEX_KIND)
        db.execSQL(Sql.CREATE_INDEX_KEY)
        createSearchIndex(db)
        db.execSQL(Sql.TRIGGER_INSERT)
        db.execSQL(Sql.TRIGGER_DELETE)
        db.execSQL(Sql.TRIGGER_UPDATE)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TRIGGER IF EXISTS entries_ai")
        db.execSQL("DROP TRIGGER IF EXISTS entries_ad")
        db.execSQL("DROP TRIGGER IF EXISTS entries_au")
        db.execSQL("DROP TABLE IF EXISTS search_index")
        db.execSQL("DROP TABLE IF EXISTS stats")
        db.execSQL("DROP TABLE IF EXISTS entries")
        db.execSQL("DROP TABLE IF EXISTS meta")
        onCreate(db)
    }

    private fun createSearchIndex(db: SQLiteDatabase) {
        var fts5 = true
        try {
            db.execSQL(Sql.CREATE_FTS5)
        } catch (t: Throwable) {
            fts5 = false
        }
        if (!fts5) {
            db.execSQL(Sql.CREATE_FTS4)
        }
        db.execSQL(Sql.META_SET, arrayOf("engine", if (fts5) "fts5" else "fts4"))
        engineCache = if (fts5) "fts5" else "fts4"
    }

    fun engine(): String {
        engineCache?.let { return it }
        val value = try {
            readableDatabase.rawQuery(Sql.META_GET, arrayOf("engine")).use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (t: Throwable) {
            null
        }
        val resolved = value ?: "fts5"
        engineCache = resolved
        return resolved
    }

    // ---------------------------------------------------------------- 쓰기

    /** 한 종류(kind)를 통째로 새로 색인합니다. 통계(stats)는 그대로 유지됩니다. */
    @Synchronized
    fun replaceKind(kind: String, seeds: Sequence<HitSeed>): Int {
        val db = writableDatabase
        var count = 0
        db.beginTransaction()
        try {
            db.execSQL(Sql.DELETE_INDEX_BY_KIND, arrayOf(kind))
            db.execSQL(Sql.DELETE_ENTRIES_BY_KIND, arrayOf(kind))
            val statement = db.compileStatement(Sql.INSERT_ENTRY)
            try {
                seeds.forEach { seed ->
                    statement.clearBindings()
                    statement.bindString(1, kind)
                    statement.bindString(2, seed.sourceKey)
                    statement.bindString(3, seed.title)
                    statement.bindString(4, seed.subtitle)
                    statement.bindString(5, seed.body)
                    statement.bindString(6, seed.ref)
                    statement.bindString(7, seed.extra)
                    statement.bindLong(8, seed.modified)
                    statement.executeInsert()
                    count++
                }
            } finally {
                statement.close()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        generation++
        return count
    }

    /** 클릭/조회 1회 기록. */
    @Synchronized
    fun noteUsed(kind: String, sourceKey: String) {
        val now = System.currentTimeMillis()
        val db = writableDatabase
        val updated = try {
            val statement = db.compileStatement(Sql.STATS_TOUCH)
            statement.bindLong(1, now)
            statement.bindString(2, kind)
            statement.bindString(3, sourceKey)
            val rows = statement.executeUpdateDelete()
            statement.close()
            rows
        } catch (t: Throwable) {
            0
        }
        if (updated == 0) {
            try {
                val statement = db.compileStatement(Sql.STATS_INSERT)
                statement.bindString(1, kind)
                statement.bindString(2, sourceKey)
                statement.bindLong(3, now)
                statement.executeInsert()
                statement.close()
            } catch (t: Throwable) {
                // 통계 기록 실패는 검색 기능에 영향을 주지 않음
            }
        }
    }

    @Synchronized
    fun putMeta(key: String, value: String) {
        writableDatabase.execSQL(Sql.META_SET, arrayOf(key, value))
    }

    fun getMeta(key: String): String? = try {
        readableDatabase.rawQuery(Sql.META_GET, arrayOf(key)).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (t: Throwable) {
        null
    }

    // ---------------------------------------------------------------- 검색

    /**
     * 한 종류 안에서 AND 검색. FTS 결과가 없으면 부분일치(LIKE)로 한 번 더 찾습니다.
     * @return (화면에 보일 결과, 전체 건수)
     */
    fun searchKind(kind: String, tokens: List<String>, limit: Int): Pair<List<Hit>, Int> {
        if (tokens.isEmpty()) return emptyList<Hit>() to 0
        val match = SearchQueryParser.buildMatch(tokens)
        if (match != null) {
            val hits = try {
                ftsHits(kind, match, limit)
            } catch (t: RuntimeException) {
                emptyList()
            }
            if (hits.isNotEmpty()) {
                val total = try {
                    ftsCount(kind, match)
                } catch (t: RuntimeException) {
                    hits.size
                }
                return hits to maxOf(total, hits.size)
            }
        }
        val partial = try {
            likeHits(kind, tokens, limit)
        } catch (t: RuntimeException) {
            emptyList()
        }
        if (partial.isEmpty()) return emptyList<Hit>() to 0
        val total = try {
            likeCount(kind, tokens)
        } catch (t: RuntimeException) {
            partial.size
        }
        return partial to maxOf(total, partial.size)
    }

    /** 숫자(전화번호) 검색: 연락처 → 통화기록 → 문자 순으로 우선 노출. */
    fun searchPhone(digits: String, limit: Int): Pair<List<Hit>, Int> {
        if (digits.length < 3) return emptyList<Hit>() to 0
        val pattern = "%" + digits + "%"
        val hits = try {
            readableDatabase.rawQuery(
                Sql.HITS_PHONE,
                arrayOf(pattern, pattern, limit.toString())
            ).use { cursor -> readHits(cursor) }
        } catch (t: RuntimeException) {
            emptyList()
        }
        if (hits.isEmpty()) return emptyList<Hit>() to 0
        val total = try {
            readableDatabase.rawQuery(Sql.COUNT_PHONE, arrayOf(pattern, pattern)).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else hits.size
            }
        } catch (t: RuntimeException) {
            hits.size
        }
        return hits to maxOf(total, hits.size)
    }

    /** 메모리 색인 프리로드용: entries 전체 + stats를 한 번에 읽습니다. */
    fun allHits(): List<Hit> = try {
        readableDatabase.rawQuery(Sql.HITS_ALL, null).use { cursor -> readHits(cursor) }
    } catch (t: RuntimeException) {
        emptyList()
    }

    fun recent(limit: Int): List<Hit> = try {
        readableDatabase.rawQuery(Sql.HITS_RECENT, arrayOf(limit.toString())).use { cursor ->
            readHits(cursor)
        }
    } catch (t: RuntimeException) {
        emptyList()
    }

    fun counts(): Map<String, Int> {
        val result = LinkedHashMap<String, Int>()
        try {
            readableDatabase.rawQuery(Sql.COUNTS_BY_KIND, null).use { cursor ->
                while (cursor.moveToNext()) {
                    result[cursor.getString(0)] = cursor.getInt(1)
                }
            }
        } catch (t: RuntimeException) {
            // 무시: 아직 색인이 없으면 빈 값
        }
        return result
    }

    fun total(): Int = counts().values.sum()

    fun stats(): List<IndexStat> {
        val counts = counts()
        return listOf(
            IndexStat(Kind.APP, counts[Kind.APP] ?: 0, metaLong("sync.app.last")),
            IndexStat(Kind.NOTION, counts[Kind.NOTION] ?: 0, metaLong("sync.notion.last")),
            IndexStat(Kind.DRIVE, counts[Kind.DRIVE] ?: 0, metaLong("sync.drive.last")),
            IndexStat(Kind.BOOKMARK, counts[Kind.BOOKMARK] ?: 0, metaLong("sync.bookmark.last")),
            IndexStat(Kind.FILE, counts[Kind.FILE] ?: 0, metaLong("sync.file.last")),
            IndexStat(Kind.CONTACT, counts[Kind.CONTACT] ?: 0, metaLong("sync.device.last")),
            IndexStat(Kind.CALL, counts[Kind.CALL] ?: 0, metaLong("sync.device.last")),
            IndexStat(Kind.SMS, counts[Kind.SMS] ?: 0, metaLong("sync.device.last"))
        )
    }

    fun metaLong(key: String): Long = getMeta(key)?.toLongOrNull() ?: 0L

    // ---------------------------------------------------------------- 내부

    private fun ftsHits(kind: String, match: String, limit: Int): List<Hit> {
        val fts5 = engine() == "fts5"
        val sql = Sql.HITS_FTS
            .replace("{RANK}", if (fts5) "bm25(search_index)" else "0")
            .replace("{ORDER}", if (fts5) "rk ASC, e.modified DESC" else "e.modified DESC")
        return readableDatabase.rawQuery(sql, arrayOf(match, kind, limit.toString())).use { cursor ->
            readHits(cursor)
        }
    }

    private fun ftsCount(kind: String, match: String): Int =
        readableDatabase.rawQuery(Sql.COUNT_FTS, arrayOf(match, kind)).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }

    private fun likeHits(kind: String, tokens: List<String>, limit: Int): List<Hit> {
        val predicate = predicateFor(tokens.size)
        val sql = Sql.HITS_LIKE.replace("{PREDICATE}", predicate)
        val args = ArrayList<String>(tokens.size * 2 + 2)
        args.add(kind)
        tokens.forEach { token ->
            val pattern = SearchQueryParser.likePattern(token)
            args.add(pattern)
            args.add(pattern)
        }
        args.add(limit.toString())
        return readableDatabase.rawQuery(sql, args.toTypedArray()).use { cursor ->
            readHits(cursor)
        }
    }

    private fun likeCount(kind: String, tokens: List<String>): Int {
        val sql = Sql.COUNT_LIKE.replace("{PREDICATE}", predicateFor(tokens.size))
        val args = ArrayList<String>(tokens.size * 2 + 1)
        args.add(kind)
        tokens.forEach { token ->
            val pattern = SearchQueryParser.likePattern(token)
            args.add(pattern)
            args.add(pattern)
        }
        return readableDatabase.rawQuery(sql, args.toTypedArray()).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    private fun predicateFor(tokenCount: Int): String {
        val one = "(e.title LIKE ? ESCAPE '\\' OR e.body LIKE ? ESCAPE '\\')"
        return (0 until maxOf(tokenCount, 1)).joinToString(" AND ") { one }
    }

    private fun readHits(cursor: Cursor): List<Hit> {
        val out = ArrayList<Hit>(cursor.count)
        val idxId = cursor.getColumnIndexOrThrow("_id")
        val idxKind = cursor.getColumnIndexOrThrow("kind")
        val idxKey = cursor.getColumnIndexOrThrow("source_key")
        val idxTitle = cursor.getColumnIndexOrThrow("title")
        val idxSubtitle = cursor.getColumnIndexOrThrow("subtitle")
        val idxBody = cursor.getColumnIndexOrThrow("body")
        val idxRef = cursor.getColumnIndexOrThrow("ref")
        val idxExtra = cursor.getColumnIndexOrThrow("extra")
        val idxModified = cursor.getColumnIndexOrThrow("modified")
        val idxCount = cursor.getColumnIndexOrThrow("sc")
        val idxUsed = cursor.getColumnIndexOrThrow("lu")
        val idxRank = cursor.getColumnIndexOrThrow("rk")
        while (cursor.moveToNext()) {
            out.add(
                Hit(
                    id = cursor.getLong(idxId),
                    kind = cursor.getString(idxKind),
                    sourceKey = cursor.getString(idxKey),
                    title = cursor.getString(idxTitle),
                    subtitle = cursor.getString(idxSubtitle),
                    body = cursor.getString(idxBody),
                    ref = cursor.getString(idxRef),
                    extra = cursor.getString(idxExtra),
                    modified = cursor.getLong(idxModified),
                    searchCount = cursor.getInt(idxCount),
                    lastUsed = cursor.getLong(idxUsed),
                    rank = cursor.getDouble(idxRank)
                )
            )
        }
        return out
    }

    companion object {
        @Volatile
        private var instance: SearchDatabase? = null

        fun get(context: Context): SearchDatabase {
            return instance ?: synchronized(this) {
                instance ?: SearchDatabase(context.applicationContext).also { instance = it }
            }
        }
    }
}
