package com.ksk.quicksearch.data

/** 검색 결과 한 건. */
data class Hit(
    val id: Long,
    val kind: String,
    val sourceKey: String,
    val title: String,
    val subtitle: String,
    val body: String,
    val ref: String,
    val extra: String,
    val modified: Long,
    val searchCount: Int,
    val lastUsed: Long,
    val rank: Double
)

/** 색인에 넣을 원본 데이터. */
data class HitSeed(
    val sourceKey: String,
    val title: String,
    val subtitle: String = "",
    val body: String = "",
    val ref: String = "",
    val extra: String = "",
    val modified: Long = 0L
)

/** 화면에 보여줄 한 섹션. total은 전체 건수, hits는 화면에 보일 만큼만 잘라 담습니다. */
data class Section(
    val kind: String,
    val title: String,
    val hits: List<Hit>,
    val total: Int
)

data class IndexStat(
    val kind: String,
    val count: Int,
    val lastSync: Long
)

/** 동기화 결과 */
data class SyncResult(
    val kind: String,
    val ok: Boolean,
    val count: Int,
    val message: String
)
