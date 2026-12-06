package com.ksk.quicksearch.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.kskStore: DataStore<Preferences> by preferencesDataStore(name = "ksk_prefs")

data class AppSettings(
    val notionToken: String = "",
    val driveAccessToken: String = "",
    val driveRefreshToken: String = "",
    val driveClientId: String = "",
    val driveClientSecret: String = "",
    /** v1.1.4: 드라이브에서 찾을 북마크 파일 이름(비어 있으면 bookmarks.html). */
    val bookmarkFileName: String = "",
    /** v1.1.5: 앱 단축어 맵(packageName -> alias). 설정 화면에서 읽고 씀. */
    val appAliases: Map<String, String> = emptyMap(),
    /** v1.2.0: 네이버 외부 검색 토글 */
    val naverMapEnabled: Boolean = true,
    val naverStockEnabled: Boolean = true,
    val naverShopEnabled: Boolean = true,
    /** v1.2.0: 네이버 오픈 API Client ID / Secret (지도·쇼핑에 사용) */
    val naverClientId: String = "",
    val naverClientSecret: String = ""
) {
    val hasDriveCredentials: Boolean
        get() = driveAccessToken.isNotBlank() ||
            (driveRefreshToken.isNotBlank() && driveClientId.isNotBlank())

    /** 네이버 지도·쇼핑 API를 부를 수 있는 상태인가. */
    val hasNaverCredentials: Boolean
        get() = naverClientId.isNotBlank() && naverClientSecret.isNotBlank()
}

object Prefs {
    private val NOTION_TOKEN = stringPreferencesKey("notion_token")
    private val DRIVE_ACCESS = stringPreferencesKey("drive_access_token")
    private val DRIVE_REFRESH = stringPreferencesKey("drive_refresh_token")
    private val DRIVE_CLIENT_ID = stringPreferencesKey("drive_client_id")
    private val DRIVE_CLIENT_SECRET = stringPreferencesKey("drive_client_secret")
    private val BOOKMARK_FILE_NAME = stringPreferencesKey("bookmark_file_name")

    /** v1.1.5: 앱 단축어. `패키지\t단축어` 를 줄바꿈으로 이어 저장합니다. */
    private val APP_ALIASES = stringPreferencesKey("app_aliases")

    // ---------------------------------------------------------------- 네이버 (v1.2.0)
    private val NAVER_MAP_ON = booleanPreferencesKey("naver_map_enabled")
    private val NAVER_STOCK_ON = booleanPreferencesKey("naver_stock_enabled")
    private val NAVER_SHOP_ON = booleanPreferencesKey("naver_shop_enabled")
    private val NAVER_CLIENT_ID = stringPreferencesKey("naver_client_id")
    private val NAVER_CLIENT_SECRET = stringPreferencesKey("naver_client_secret")

    suspend fun settings(context: Context): AppSettings {
        val prefs = context.kskStore.data.first()
        return AppSettings(
            notionToken = prefs[NOTION_TOKEN].orEmpty(),
            driveAccessToken = prefs[DRIVE_ACCESS].orEmpty(),
            driveRefreshToken = prefs[DRIVE_REFRESH].orEmpty(),
            driveClientId = prefs[DRIVE_CLIENT_ID].orEmpty(),
            driveClientSecret = prefs[DRIVE_CLIENT_SECRET].orEmpty(),
            bookmarkFileName = prefs[BOOKMARK_FILE_NAME].orEmpty(),
            appAliases = parseAliases(prefs[APP_ALIASES].orEmpty()),
            naverMapEnabled = prefs[NAVER_MAP_ON] ?: true,
            naverStockEnabled = prefs[NAVER_STOCK_ON] ?: true,
            naverShopEnabled = prefs[NAVER_SHOP_ON] ?: true,
            naverClientId = prefs[NAVER_CLIENT_ID].orEmpty(),
            naverClientSecret = prefs[NAVER_CLIENT_SECRET].orEmpty()
        )
    }

    suspend fun save(context: Context, settings: AppSettings) {
        context.kskStore.edit { prefs ->
            prefs[NOTION_TOKEN] = settings.notionToken
            prefs[DRIVE_ACCESS] = settings.driveAccessToken
            prefs[DRIVE_REFRESH] = settings.driveRefreshToken
            prefs[DRIVE_CLIENT_ID] = settings.driveClientId
            prefs[DRIVE_CLIENT_SECRET] = settings.driveClientSecret
            prefs[BOOKMARK_FILE_NAME] = settings.bookmarkFileName
            prefs[NAVER_MAP_ON] = settings.naverMapEnabled
            prefs[NAVER_STOCK_ON] = settings.naverStockEnabled
            prefs[NAVER_SHOP_ON] = settings.naverShopEnabled
            prefs[NAVER_CLIENT_ID] = settings.naverClientId
            prefs[NAVER_CLIENT_SECRET] = settings.naverClientSecret
            // 앱 단축어는 설정 화면의 전용 함수로만 바꾸므로, 다른 항목 저장 때 덮어쓰지 않습니다.
        }
    }

    /** v1.2.0: 토글은 누르는 즉시 저장해, 설정 화면을 나가지 않아도 검색에 바로 반영합니다. */
    suspend fun setNaverToggle(context: Context, kind: String, enabled: Boolean) {
        context.kskStore.edit { prefs ->
            when (kind) {
                "map" -> prefs[NAVER_MAP_ON] = enabled
                "stock" -> prefs[NAVER_STOCK_ON] = enabled
                "shop" -> prefs[NAVER_SHOP_ON] = enabled
            }
        }
    }

    // ---------------------------------------------------------------- 앱 단축어 (v1.1.5)

    /** 앱 단축어 맵을 읽습니다. `packageName -> alias` */
    suspend fun appAliases(context: Context): Map<String, String> {
        val prefs = context.kskStore.data.first()
        return parseAliases(prefs[APP_ALIASES].orEmpty())
    }

    /** 단축어 하나를 저장하고, 저장된 전체 맵을 돌려줍니다. (빈 값이면 삭제와 같음) */
    suspend fun setAppAlias(context: Context, packageName: String, alias: String): Map<String, String> {
        val pkg = packageName.trim()
        val value = alias.trim()
        var updated: Map<String, String> = emptyMap()
        context.kskStore.edit { prefs ->
            val current = parseAliases(prefs[APP_ALIASES].orEmpty()).toMutableMap()
            if (pkg.isEmpty()) {
                updated = current
                return@edit
            }
            if (value.isEmpty()) current.remove(pkg) else current[pkg] = value
            prefs[APP_ALIASES] = formatAliases(current)
            updated = current
        }
        return updated
    }

    /** 단축어 하나를 지우고, 남은 맵을 돌려줍니다. */
    suspend fun removeAppAlias(context: Context, packageName: String): Map<String, String> =
        setAppAlias(context, packageName, "")

    /** `패키지\t단축어` 줄 목록을 맵으로. 깨진 줄은 건너뜁니다. */
    fun parseAliases(raw: String): Map<String, String> {
        if (raw.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (line in raw.split('\n')) {
            if (line.isEmpty()) continue
            val tab = line.indexOf('\t')
            if (tab <= 0 || tab >= line.length - 1) continue
            val pkg = line.substring(0, tab).trim()
            val alias = line.substring(tab + 1).trim()
            if (pkg.isEmpty() || alias.isEmpty()) continue
            out[pkg] = alias
        }
        return out
    }

    /** 맵을 저장 형식으로. 패키지 이름 순으로 고정해 같은 값이면 같은 문자열이 됩니다. */
    fun formatAliases(aliases: Map<String, String>): String =
        aliases.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .sortedBy { it.key }
            .joinToString("\n") { it.key.trim() + "\t" + it.value.trim() }

    suspend fun setDriveAccessToken(context: Context, token: String) {
        context.kskStore.edit { prefs -> prefs[DRIVE_ACCESS] = token }
    }
}
