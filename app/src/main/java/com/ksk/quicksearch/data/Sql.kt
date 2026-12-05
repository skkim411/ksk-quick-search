package com.ksk.quicksearch.data

/**
 * 모든 SQL 문을 한 곳에 모아 두고, 빌드 전 정적 검증(sqlite3로 실제 실행)을 쉽게 합니다.
 */
internal object Sql {

    const val DB_NAME = "ksk_search.db"
    const val DB_VERSION = 1

    const val CREATE_ENTRIES = """
        CREATE TABLE IF NOT EXISTS entries (
            _id INTEGER PRIMARY KEY AUTOINCREMENT,
            kind TEXT NOT NULL,
            source_key TEXT NOT NULL,
            title TEXT NOT NULL,
            subtitle TEXT NOT NULL DEFAULT '',
            body TEXT NOT NULL DEFAULT '',
            ref TEXT NOT NULL DEFAULT '',
            extra TEXT NOT NULL DEFAULT '',
            modified INTEGER NOT NULL DEFAULT 0
        )
    """

    const val CREATE_STATS = """
        CREATE TABLE IF NOT EXISTS stats (
            kind TEXT NOT NULL,
            source_key TEXT NOT NULL,
            search_count INTEGER NOT NULL DEFAULT 0,
            last_used INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY (kind, source_key)
        )
    """

    const val CREATE_META = """
        CREATE TABLE IF NOT EXISTS meta (
            key TEXT PRIMARY KEY,
            value TEXT NOT NULL
        )
    """

    const val CREATE_INDEX_KIND = """
        CREATE INDEX IF NOT EXISTS idx_entries_kind ON entries(kind)
    """

    const val CREATE_INDEX_KEY = """
        CREATE UNIQUE INDEX IF NOT EXISTS idx_entries_key ON entries(kind, source_key)
    """

    /** 안드로이드 5.0(API 21)+ 에는 FTS5가 들어 있지만, 혹시 없는 기기를 위해 FTS4로 대체합니다. */
    const val CREATE_FTS5 = """
        CREATE VIRTUAL TABLE IF NOT EXISTS search_index USING fts5(title, body, tokenize='unicode61')
    """

    const val CREATE_FTS4 = """
        CREATE VIRTUAL TABLE IF NOT EXISTS search_index USING fts4(title, body)
    """

    const val TRIGGER_INSERT = """
        CREATE TRIGGER IF NOT EXISTS entries_ai AFTER INSERT ON entries BEGIN
            INSERT INTO search_index(rowid, title, body) VALUES (new._id, new.title, new.body);
        END
    """

    const val TRIGGER_DELETE = """
        CREATE TRIGGER IF NOT EXISTS entries_ad AFTER DELETE ON entries BEGIN
            DELETE FROM search_index WHERE rowid = old._id;
        END
    """

    const val TRIGGER_UPDATE = """
        CREATE TRIGGER IF NOT EXISTS entries_au AFTER UPDATE ON entries BEGIN
            DELETE FROM search_index WHERE rowid = old._id;
            INSERT INTO search_index(rowid, title, body) VALUES (new._id, new.title, new.body);
        END
    """

    const val INSERT_ENTRY = """
        INSERT INTO entries(kind, source_key, title, subtitle, body, ref, extra, modified)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
    """

    const val DELETE_INDEX_BY_KIND = """
        DELETE FROM search_index WHERE rowid IN (SELECT _id FROM entries WHERE kind = ?)
    """

    const val DELETE_ENTRIES_BY_KIND = """
        DELETE FROM entries WHERE kind = ?
    """

    private const val HIT_COLUMNS = """
        SELECT e._id, e.kind, e.source_key, e.title, e.subtitle, e.body, e.ref, e.extra, e.modified,
               IFNULL(s.search_count, 0) AS sc, IFNULL(s.last_used, 0) AS lu,
    """

    const val HITS_FTS = HIT_COLUMNS + """
               {RANK} AS rk
        FROM search_index
        JOIN entries e ON e._id = search_index.rowid
        LEFT JOIN stats s ON s.kind = e.kind AND s.source_key = e.source_key
        WHERE search_index MATCH ? AND e.kind = ?
        ORDER BY {ORDER}
        LIMIT ?
    """

    const val COUNT_FTS = """
        SELECT COUNT(*)
        FROM search_index
        JOIN entries e ON e._id = search_index.rowid
        WHERE search_index MATCH ? AND e.kind = ?
    """

    const val HITS_LIKE = HIT_COLUMNS + """
               0 AS rk
        FROM entries e
        LEFT JOIN stats s ON s.kind = e.kind AND s.source_key = e.source_key
        WHERE e.kind = ? AND {PREDICATE}
        ORDER BY IFNULL(s.last_used, 0) DESC, e.modified DESC
        LIMIT ?
    """

    const val COUNT_LIKE = """
        SELECT COUNT(*)
        FROM entries e
        WHERE e.kind = ? AND {PREDICATE}
    """

    const val HITS_PHONE = HIT_COLUMNS + """
               0 AS rk
        FROM entries e
        LEFT JOIN stats s ON s.kind = e.kind AND s.source_key = e.source_key
        WHERE e.kind IN ('contact', 'call', 'sms')
          AND (e.body LIKE ? ESCAPE '\' OR e.title LIKE ? ESCAPE '\')
        ORDER BY CASE e.kind WHEN 'contact' THEN 0 WHEN 'call' THEN 1 ELSE 2 END,
                 IFNULL(s.last_used, 0) DESC,
                 e.modified DESC
        LIMIT ?
    """

    const val COUNT_PHONE = """
        SELECT COUNT(*)
        FROM entries e
        WHERE e.kind IN ('contact', 'call', 'sms')
          AND (e.body LIKE ? ESCAPE '\' OR e.title LIKE ? ESCAPE '\')
    """

    const val HITS_RECENT = HIT_COLUMNS + """
               0 AS rk
        FROM stats s
        JOIN entries e ON e.kind = s.kind AND e.source_key = s.source_key
        WHERE s.last_used > 0
        ORDER BY s.last_used DESC
        LIMIT ?
    """

    /** 메모리 프리로드: 전체 색인을 한 번에 읽습니다(정렬 불필요). */
    const val HITS_ALL = HIT_COLUMNS + """
               0 AS rk
        FROM entries e
        LEFT JOIN stats s ON s.kind = e.kind AND s.source_key = e.source_key
    """

    const val COUNTS_BY_KIND = """
        SELECT kind, COUNT(*) AS cnt FROM entries GROUP BY kind
    """

    const val STATS_TOUCH = """
        UPDATE stats SET search_count = search_count + 1, last_used = ? WHERE kind = ? AND source_key = ?
    """

    const val STATS_INSERT = """
        INSERT INTO stats(kind, source_key, search_count, last_used) VALUES (?, ?, 1, ?)
    """

    const val META_GET = """
        SELECT value FROM meta WHERE key = ?
    """

    const val META_SET = """
        INSERT OR REPLACE INTO meta(key, value) VALUES (?, ?)
    """
}
