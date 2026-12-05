package com.ksk.quicksearch.bookmark

import com.ksk.quicksearch.data.HitSeed

/**
 * 파싱한 북마크를 검색 색인(HitSeed)으로 바꿉니다 (v1.1.4).
 *
 *  - 제목이 비어 있으면 주소를 제목으로 씁니다(`<A HREF="..."></A>`).
 *  - 부제는 `북마크 · 폴더/경로` 라서 결과 카드에서 어느 폴더의 북마크인지 바로 보입니다.
 *  - 본문에는 제목·주소·폴더를 모두 넣어, `ㄱㅅㄱ` 같은 초성(제목)과 `github` 같은 주소 조각 모두 걸립니다.
 *  - 같은 주소가 여러 폴더에 있어도 색인은 한 건만 만듭니다(색인 유일키: kind + source_key).
 */
object BookmarkIndexer {

    fun seeds(bookmarks: List<Bookmark>): List<HitSeed> {
        if (bookmarks.isEmpty()) return emptyList()
        val out = ArrayList<HitSeed>(bookmarks.size)
        val seen = HashSet<String>(bookmarks.size * 2)
        for (bookmark in bookmarks) {
            val url = bookmark.url.trim()
            if (url.isEmpty()) continue
            if (!seen.add(url)) continue
            val title = bookmark.title.trim().ifEmpty { url }
            val folder = bookmark.folderPath.trim()
            out.add(
                HitSeed(
                    sourceKey = "bookmark:" + url,
                    title = title,
                    subtitle = if (folder.isEmpty()) "북마크" else "북마크 · " + folder,
                    body = title + " " + url + " " + folder,
                    ref = url,
                    extra = folder,
                    modified = bookmark.addDateMillis
                )
            )
        }
        return out
    }
}
