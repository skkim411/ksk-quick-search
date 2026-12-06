package com.ksk.quicksearch.naver

import android.content.Context
import com.ksk.quicksearch.core.AppSettings
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.Prefs
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.data.Section
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 네이버 외부 검색 (v1.2.0).
 *
 * 입력을 멈춘 뒤 [DEBOUNCE_MS] 만큼 지나면 화면이 이 객체를 부릅니다.
 * 기기 색인 검색(1~5ms)은 이미 끝난 뒤라, 네트워크가 느려도 로컬 결과는 그대로 먼저 보입니다.
 * 결과가 0건인 섹션은 아예 만들지 않아 화면에 빈 제목이 남지 않습니다.
 */
object NaverRemote {

    const val DEBOUNCE_MS = 1_500L

    /** 섹션당 보여 줄 최대 건수. */
    private const val PER_SECTION = 5

    data class Result(
        val sections: List<Section>,
        /** 결과가 비었을 때 이유를 화면 아래에 한 줄로 알려 주기 위한 문구. */
        val notes: List<String>
    )

    suspend fun search(context: Context, query: String): Result = withContext(Dispatchers.IO) {
        val text = query.trim()
        if (text.isEmpty()) return@withContext Result(emptyList(), emptyList())

        val settings = Prefs.settings(context)
        val notes = ArrayList<String>(3)
        val sections = ArrayList<Section>(3)

        // 순서: 네이버 지도 → 네이버 증권 → 네이버 쇼핑
        if (settings.naverMapEnabled) {
            val hits = mapHits(settings, text, notes)
            if (hits.isNotEmpty()) sections.add(Section(Kind.NAVER_MAP, "네이버 지도", hits, hits.size))
        }
        if (settings.naverStockEnabled) {
            val hits = stockHits(text)
            if (hits.isNotEmpty()) sections.add(Section(Kind.NAVER_STOCK, "네이버 증권", hits, hits.size))
        }
        if (settings.naverShopEnabled) {
            val hits = shopHits(settings, text, notes)
            if (hits.isNotEmpty()) sections.add(Section(Kind.NAVER_SHOP, "네이버 쇼핑", hits, hits.size))
        }

        Result(sections, notes.distinct())
    }

    // ---------------------------------------------------------------- 지도

    private fun mapHits(settings: AppSettings, query: String, notes: MutableList<String>): List<Hit> {
        if (!settings.hasNaverCredentials) {
            notes.add("네이버 Client ID·Secret 을 설정에 넣으면 지도·쇼핑 결과가 함께 나옵니다")
            return emptyList()
        }
        val items = try {
            NaverApi.searchLocal(query, settings.naverClientId, settings.naverClientSecret, PER_SECTION)
        } catch (t: Throwable) {
            notes.add(noteFor("네이버 지도", t))
            return emptyList()
        }
        return items.mapIndexed { index, item ->
            Hit(
                id = MAP_ID_BASE - index,
                kind = Kind.NAVER_MAP,
                sourceKey = "naver:map:" + query + ":" + index,
                title = item.title,
                subtitle = item.subtitle,
                body = item.telephone,
                ref = item.link,
                // 누르면 네이버 지도 앱에서 이 장소 이름으로 다시 찾습니다.
                extra = item.title,
                modified = 0L,
                searchCount = 0,
                lastUsed = 0L,
                rank = 0.0
            )
        }
    }

    // ---------------------------------------------------------------- 증권

    private fun stockHits(query: String): List<Hit> {
        val items = try {
            NaverApi.searchStock(query, PER_SECTION)
        } catch (t: Throwable) {
            return emptyList()
        }
        return items.mapIndexed { index, item ->
            Hit(
                id = STOCK_ID_BASE - index,
                kind = Kind.NAVER_STOCK,
                sourceKey = "naver:stock:" + item.code,
                title = item.name,
                subtitle = item.subtitle,
                body = item.category,
                ref = item.url,
                extra = item.code,
                modified = 0L,
                searchCount = 0,
                lastUsed = 0L,
                rank = 0.0
            )
        }
    }

    // ---------------------------------------------------------------- 쇼핑

    private fun shopHits(settings: AppSettings, query: String, notes: MutableList<String>): List<Hit> {
        if (!settings.hasNaverCredentials) return emptyList()
        val items = try {
            NaverApi.searchShop(query, settings.naverClientId, settings.naverClientSecret, PER_SECTION)
        } catch (t: Throwable) {
            notes.add(noteFor("네이버 쇼핑", t))
            return emptyList()
        }
        return items.mapIndexed { index, item ->
            Hit(
                id = SHOP_ID_BASE - index,
                kind = Kind.NAVER_SHOP,
                sourceKey = "naver:shop:" + query + ":" + index,
                title = item.title,
                subtitle = item.subtitle,
                body = item.brand,
                ref = item.link,
                extra = item.image,
                modified = 0L,
                searchCount = 0,
                lastUsed = 0L,
                rank = 0.0
            )
        }
    }

    private fun noteFor(label: String, t: Throwable): String {
        val message = t.message.orEmpty()
        return if (NaverText.isAuthError(message)) {
            label + " · 인증 실패 — Client ID·Secret 을 확인해 주세요"
        } else {
            label + " · " + (if (message.isBlank()) "응답 없음" else message.take(60))
        }
    }

    // 기기 색인 id 와 겹치지 않도록 음수 영역을 나눠 씁니다.
    private const val MAP_ID_BASE = -1_000_000L
    private const val STOCK_ID_BASE = -2_000_000L
    private const val SHOP_ID_BASE = -3_000_000L
}
