package com.ksk.quicksearch.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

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
    /** v1.2.1: 검색창 위 버튼 바 — 구글 · 지도 · 증권 · 쇼핑을 각각 켜고 끕니다(기본 모두 켜짐). */
    val googleBarEnabled: Boolean = true,
    val mapBarEnabled: Boolean = true,
    val stockBarEnabled: Boolean = true,
    val shopBarEnabled: Boolean = true,
    /** v1.2.4: 국가법령정보(law.go.kr) 바로 검색 버튼(기본 켜짐). */
    val lawBarEnabled: Boolean = true,
    /** v1.2.3: 여울(메인 Pickle) 바로 실행 버튼. */
    val pickleBarEnabled: Boolean = true,
    /**
     * v1.2.23: 구글 할 일(Google Tasks) 자동 등록 버튼 — v1.2.22까지의 솔이(보안폴더) 자리입니다.
     * 옛 저장값(`bar_securefolder_enabled`)이 있으면 그 값을 그대로 이어받습니다.
     */
    val googleTasksBarEnabled: Boolean = true,
    /**
     * v1.2.23: 구글 할 일을 등록할 **Google Apps Script 웹앱 주소**.
     * 여울이 배포한 주소([GoogleTasks.DEFAULT_URL])를 기본값으로 두고, 설정에서 바꿀 수 있습니다.
     */
    val googleTasksUrl: String = GoogleTasks.DEFAULT_URL,
    /** v1.2.23: 그 웹앱의 인증 키. 비어 있으면 빈 `key` 로 보내며 웹앱이 `unauthorized` 로 거절합니다. */
    val googleTasksToken: String = "",
    /** v1.2.3: 설정에서 켠 '검색 가능 앱' 버튼(켠 순서대로 레일에 붙습니다). */
    val searchApps: List<SearchableAppScanner.App> = emptyList(),
    /**
     * v1.2.4: 우측 레일의 순서. 고정 버튼 id · `app:<패키지명>` · `spacer:<고유값>` 이 섞여 있습니다.
     * 비어 있으면 [SearchButtons.ALL] 기본 순서(뒤에 감지 앱)로 그립니다.
     */
    val buttonOrder: List<String> = emptyList()
) {
    val hasDriveCredentials: Boolean
        get() = driveAccessToken.isNotBlank() ||
            (driveRefreshToken.isNotBlank() && driveClientId.isNotBlank())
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

    // ---------------------------------------------------------------- 검색 버튼 바 (v1.2.1)
    // 지도·증권·쇼핑은 v1.2.0에 쓰던 키를 그대로 이어 써서, 그때 꺼 둔 버튼은 꺼진 채로 남습니다.
    private val BAR_GOOGLE_ON = booleanPreferencesKey("bar_google_enabled")
    private val BAR_MAP_ON = booleanPreferencesKey("naver_map_enabled")
    private val BAR_STOCK_ON = booleanPreferencesKey("naver_stock_enabled")
    private val BAR_SHOP_ON = booleanPreferencesKey("naver_shop_enabled")
    // v1.2.4: 국가법령정보(law.go.kr)
    private val BAR_LAW_ON = booleanPreferencesKey("bar_law_enabled")

    // v1.2.3: 여울 · 솔이 바로 실행 버튼
    private val BAR_PICKLE_ON = booleanPreferencesKey("bar_pickle_enabled")
    // v1.2.23: 구글 할 일 버튼. 옛 솔이 버튼 키를 기기에 그대로 둔 사용자는 그 값을 이어받습니다.
    private val BAR_GOOGLE_TASKS_ON = booleanPreferencesKey("bar_google_tasks_enabled")
    private val BAR_SECURE_FOLDER_LEGACY_ON = booleanPreferencesKey("bar_securefolder_enabled")

    // v1.2.23: 구글 할 일(GAS 웹앱) 주소·인증 키
    private val GOOGLE_TASKS_URL = stringPreferencesKey("google_tasks_url")
    private val GOOGLE_TASKS_TOKEN = stringPreferencesKey("google_tasks_token")

    /** v1.2.3: 켜 둔 '검색 가능 앱'. `패키지\t방식\t딥링크\t이름` 줄을 줄바꿈으로 잇습니다. */
    private val SEARCH_APPS = stringPreferencesKey("search_apps_enabled")

    /** v1.2.4: 우측 레일 순서(빈 공간 포함). 한 줄에 id 하나씩 저장합니다. */
    private val BUTTON_ORDER = stringPreferencesKey("button_order")

    suspend fun settings(context: Context): AppSettings {
        val prefs = context.kskStore.data.first()
        val settings = AppSettings(
            notionToken = prefs[NOTION_TOKEN].orEmpty(),
            driveAccessToken = prefs[DRIVE_ACCESS].orEmpty(),
            driveRefreshToken = prefs[DRIVE_REFRESH].orEmpty(),
            driveClientId = prefs[DRIVE_CLIENT_ID].orEmpty(),
            driveClientSecret = prefs[DRIVE_CLIENT_SECRET].orEmpty(),
            bookmarkFileName = prefs[BOOKMARK_FILE_NAME].orEmpty(),
            appAliases = parseAliases(prefs[APP_ALIASES].orEmpty()),
            googleBarEnabled = prefs[BAR_GOOGLE_ON] ?: true,
            mapBarEnabled = prefs[BAR_MAP_ON] ?: true,
            stockBarEnabled = prefs[BAR_STOCK_ON] ?: true,
            shopBarEnabled = prefs[BAR_SHOP_ON] ?: true,
            lawBarEnabled = prefs[BAR_LAW_ON] ?: true,
            pickleBarEnabled = prefs[BAR_PICKLE_ON] ?: true,
            googleTasksBarEnabled = prefs[BAR_GOOGLE_TASKS_ON]
                ?: prefs[BAR_SECURE_FOLDER_LEGACY_ON]
                ?: true,
            googleTasksUrl = prefs[GOOGLE_TASKS_URL] ?: GoogleTasks.DEFAULT_URL,
            googleTasksToken = prefs[GOOGLE_TASKS_TOKEN].orEmpty(),
            searchApps = parseSearchApps(prefs[SEARCH_APPS].orEmpty()),
            buttonOrder = parseButtonOrder(prefs[BUTTON_ORDER].orEmpty())
        )
        cachedSettings = settings
        return settings
    }

    // ---------------------------------------------------------------- 첫 화면용 설정 기억 (v1.2.10)

    /**
     * v1.2.10: 마지막으로 읽은 설정. 아직 읽은 적이 없으면 null.
     *
     * 앱을 켤 때 검색 화면이 **기본값 레일을 한 번 그렸다가 실제 설정으로 다시 그리는** 일을 없애기 위해,
     * 앱이 뜨는 즉시(QuickSearchApp) 백그라운드에서 [settings] 를 한 번 읽어 두고, 검색 화면은
     * 이 값이 있으면 첫 프레임부터 그 값으로 그립니다. 화면 그리는 중에 불러도 됩니다(디스크를 읽지 않음).
     */
    @Volatile
    private var cachedSettings: AppSettings? = null

    /** 이미 읽어 둔 설정(없으면 null). */
    fun cached(): AppSettings? = cachedSettings

    /** 설정을 바꾼 뒤에는 기억한 값을 비워, 다음에 읽을 때 디스크에서 새로 읽게 합니다. */
    private fun forgetCached() {
        cachedSettings = null
    }

    /**
     * v1.2.14: 검색 화면이 뜨기 **전에** 설정을 미리 읽어 둡니다(동기).
     *
     * 성국님 증상: "아직도 깜빡임이 고쳐지지 않았어". 콜드 스타트 때는 설정을 읽기 전이라 첫 프레임부터
     * 몇 프레임동안 버튼 줄이 **비어 있다가** 나타났습니다(팝인). `SearchActivity.onCreate` 가
     * `setContent` 전에 이 함수를 부르면, 첫 프레임부터 이미 실제 버튼 구성으로 그려집니다.
     *
     * 작은 파일 하나(수 KB)를 읽으므로 보통 수 ms 입니다. [timeoutMs] 는 그조차 늦는 기기를 위한
     * 안전장치로, 시간을 넘기면 포기하고 기존처럼 백그라운드 읽기로 넘어갑니다(화면은 예전과 같이 동작).
     *
     * @return 읽어 둔 설정이 준비됐으면 true.
     */
    fun primeSettingsBlocking(context: Context, timeoutMs: Long = PRIME_TIMEOUT_MS): Boolean {
        if (cachedSettings != null) return true
        val loaded = runCatching {
            runBlocking { withTimeoutOrNull(timeoutMs) { settings(context) } }
        }.getOrNull()
        return loaded != null
    }

    /**
     * v1.2.17: 기억해 둔 **아이콘 줄의 절대 위치**를 화면을 그리기 전에 메모리에 올려 둡니다.
     * (SharedPreferences 동기 읽기 — 작은 값 세 개라 앱 시작을 막지 않으며, 이걸 불러 두면 첫 프레임부터
     * 저장한 자리에 그릴 수 있습니다.)
     */
    fun primeRailAnchor(context: Context): RailAnchorState? = railAnchor(context)

    /** [primeSettingsBlocking] 이 기다려 주는 최대 시간(ms). */
    const val PRIME_TIMEOUT_MS = 400L

    suspend fun save(context: Context, settings: AppSettings) {
        context.kskStore.edit { prefs ->
            prefs[NOTION_TOKEN] = settings.notionToken
            prefs[DRIVE_ACCESS] = settings.driveAccessToken
            prefs[DRIVE_REFRESH] = settings.driveRefreshToken
            prefs[DRIVE_CLIENT_ID] = settings.driveClientId
            prefs[DRIVE_CLIENT_SECRET] = settings.driveClientSecret
            prefs[BOOKMARK_FILE_NAME] = settings.bookmarkFileName
            prefs[BAR_GOOGLE_ON] = settings.googleBarEnabled
            prefs[BAR_MAP_ON] = settings.mapBarEnabled
            prefs[BAR_STOCK_ON] = settings.stockBarEnabled
            prefs[BAR_SHOP_ON] = settings.shopBarEnabled
            prefs[BAR_LAW_ON] = settings.lawBarEnabled
            prefs[BAR_PICKLE_ON] = settings.pickleBarEnabled
            prefs[BAR_GOOGLE_TASKS_ON] = settings.googleTasksBarEnabled
            prefs[GOOGLE_TASKS_URL] = settings.googleTasksUrl.trim()
            prefs[GOOGLE_TASKS_TOKEN] = settings.googleTasksToken.trim()
            // 앱 단축어 · 검색 가능 앱 · 버튼 순서는 설정 화면의 전용 함수로만 바꿉니다.
            // 다른 항목 저장 때 덮어쓰지 않습니다.
        }
        cachedSettings = settings
    }

    /**
     * v1.2.1: 버튼 바 토글은 누르는 즉시 저장해, 설정 화면을 나가지 않아도 검색 화면에 바로 반영합니다.
     * [key] 는 `google` · `map` · `stock` · `shop` 입니다.
     */
    suspend fun setBarToggle(context: Context, key: String, enabled: Boolean) {
        context.kskStore.edit { prefs ->
            when (key) {
                "google" -> prefs[BAR_GOOGLE_ON] = enabled
                "map" -> prefs[BAR_MAP_ON] = enabled
                "stock" -> prefs[BAR_STOCK_ON] = enabled
                "shop" -> prefs[BAR_SHOP_ON] = enabled
                SearchButtons.LAW -> prefs[BAR_LAW_ON] = enabled
                SearchButtons.PICKLE -> prefs[BAR_PICKLE_ON] = enabled
                SearchButtons.GOOGLE_TASKS -> prefs[BAR_GOOGLE_TASKS_ON] = enabled
            }
        }
        forgetCached()
    }

    // ---------------------------------------------------------------- 검색 가능 앱 (v1.2.3)

    /** 켜 둔 앱 버튼 목록을 읽습니다(켠 순서 유지). */
    suspend fun searchApps(context: Context): List<SearchableAppScanner.App> {
        val prefs = context.kskStore.data.first()
        return parseSearchApps(prefs[SEARCH_APPS].orEmpty())
    }

    /**
     * 앱 버튼 하나를 켜거나 끄고, 바뀐 전체 목록을 돌려줍니다.
     * 켜면 목록 맨 뒤에 붙어 레일에서도 그 순서대로 놓입니다.
     */
    suspend fun setSearchAppEnabled(
        context: Context,
        app: SearchableAppScanner.App,
        enabled: Boolean
    ): List<SearchableAppScanner.App> {
        var updated: List<SearchableAppScanner.App> = emptyList()
        context.kskStore.edit { prefs ->
            val current = parseSearchApps(prefs[SEARCH_APPS].orEmpty()).toMutableList()
            current.removeAll { it.packageName == app.packageName }
            if (enabled) current.add(app.copy(label = sanitizeField(app.label)))
            prefs[SEARCH_APPS] = formatSearchApps(current)
            updated = current
        }
        forgetCached()
        return updated
    }

    /** ---------------------------------------------------------------- 레일 순서 (v1.2.4) */

    /** 설정에서 정한 우측 레일 순서를 읽습니다(빈 공간 포함). */
    suspend fun buttonOrder(context: Context): List<String> {
        val prefs = context.kskStore.data.first()
        return parseButtonOrder(prefs[BUTTON_ORDER].orEmpty())
    }

    /** 우측 레일 순서를 저장하고, 저장된 목록을 돌려줍니다. */
    suspend fun setButtonOrder(context: Context, order: List<String>): List<String> {
        val value = normalizeOrder(order)
        context.kskStore.edit { prefs -> prefs[BUTTON_ORDER] = value.joinToString("\n") }
        forgetCached()
        return value
    }

    /** 한 줄에 id 하나씩. 빈 줄·중복은 버리고 앞뒤 공백을 지웁니다. */
    fun parseButtonOrder(raw: String): List<String> {
        if (raw.isEmpty()) return emptyList()
        return normalizeOrder(raw.split('\n'))
    }

    /** 순서 목록을 저장 가능한 모양으로 다듬습니다. 옛 솔이 id 는 구글 할 일 id 로 옮깁니다(v1.2.23). */
    fun normalizeOrder(order: List<String>): List<String> =
        order.map { SearchButtons.migrate(sanitizeField(it)) }
            .filter { it.isNotEmpty() }
            .distinct()

    /** `패키지\t방식\t딥링크\t이름` 줄 목록을 앱 목록으로. 깨진 줄은 건너뜁니다. */
    fun parseSearchApps(raw: String): List<SearchableAppScanner.App> {
        if (raw.isEmpty()) return emptyList()
        val out = ArrayList<SearchableAppScanner.App>()
        val seen = HashSet<String>()
        for (line in raw.split('\n')) {
            if (line.isBlank()) continue
            val parts = line.split('\t')
            if (parts.size < 2) continue
            val pkg = parts[0].trim()
            val mode = parts[1].trim()
            if (pkg.isEmpty() || mode.isEmpty()) continue
            if (!seen.add(pkg)) continue
            val deepLink = parts.getOrNull(2)?.trim().orEmpty()
            val label = parts.getOrNull(3)?.trim().orEmpty().ifEmpty { pkg }
            out.add(SearchableAppScanner.App(label, pkg, mode, deepLink))
        }
        return out
    }

    /** 앱 목록을 저장 형식으로. 들어온 순서를 그대로 지킵니다. */
    fun formatSearchApps(apps: List<SearchableAppScanner.App>): String =
        apps.filter { it.packageName.isNotBlank() && it.mode.isNotBlank() }
            .joinToString("\n") { app ->
                listOf(
                    sanitizeField(app.packageName),
                    sanitizeField(app.mode),
                    sanitizeField(app.deepLink),
                    sanitizeField(app.label)
                ).joinToString("\t")
            }

    /** 저장 형식(탭·줄바꿈)을 깨는 글자는 공백으로 바꿉니다. */
    fun sanitizeField(value: String): String =
        value.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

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
        forgetCached()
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
        forgetCached()
    }

    // ---------------------------------------------------------------- 아이콘 줄 절대 위치 (v1.2.17)

    /**
     * v1.2.17: 아이콘 줄의 **절대 Y좌표**(화면 위 기준, px)와 그때의 가용 높이(dp), 그리고
     * 어떤 버튼 구성에서 잰 값인지([key])를 함께 둡니다.
     *
     * 화면을 그리는 **첫 프레임**에 바로 읽어야 해서, 비동기로 읽는 DataStore 가 아니라
     * SharedPreferences(동기 읽기)에 따로 둡니다. 앱이 뜰 때 [primeRailAnchor] 가 한 번 읽어
     * 메모리에 기억해 두므로, 그 뒤로는 디스크를 읽지 않습니다.
     *
     * @param topPx 저장한 아이콘 줄의 위쪽 좌표(px). 화면 위에서 잰 절대값입니다.
     * @param availDp 잴 때의 "검색창 위 공간" 높이(dp). 이 값으로 [RailFit] 을 계산해, 다음 실행부터는
     *   키보드가 오르는 동안에도 버튼 크기가 매 프레임 바뀌지 않습니다.
     * @param key [RailAnchor.key] — 버튼 수·빈 공간 수·화면 높이. 다르면 다시 잽니다.
     */
    data class RailAnchorState(val topPx: Int, val availDp: Int, val key: String)

    private const val RAIL_STORE = "ksk_rail"
    private const val RAIL_TOP_KEY = "rail_top_px"
    private const val RAIL_AVAIL_KEY = "rail_avail_dp"
    private const val RAIL_FIT_KEY = "rail_key"

    /** 프로세스가 기억한 아이콘 줄 위치. 아직 읽은 적이 없으면 [railAnchorRead] 가 false. */
    @Volatile
    private var rememberedRailAnchor: RailAnchorState? = null

    @Volatile
    private var railAnchorRead = false

    /**
     * 저장해 둔 아이콘 줄 위치. 처음 부를 때만 디스크에서 읽고, 그 뒤로는 기억한 값을 씁니다.
     * 저장한 적이 없으면(최초 실행) null 입니다.
     */
    fun railAnchor(context: Context): RailAnchorState? {
        if (railAnchorRead) return rememberedRailAnchor
        val prefs = runCatching {
            context.applicationContext.getSharedPreferences(RAIL_STORE, Context.MODE_PRIVATE)
        }.getOrNull()
        val top = prefs?.getInt(RAIL_TOP_KEY, -1) ?: -1
        val avail = prefs?.getInt(RAIL_AVAIL_KEY, -1) ?: -1
        val key = prefs?.getString(RAIL_FIT_KEY, null).orEmpty()
        rememberedRailAnchor = if (top >= 0 && avail > 0 && key.isNotEmpty()) {
            RailAnchorState(top, avail, key)
        } else {
            null
        }
        railAnchorRead = true
        return rememberedRailAnchor
    }

    /** 측정한 아이콘 줄 위치를 기억해 둡니다(다음에 켤 때 첫 프레임부터 이 자리에 그립니다). */
    fun saveRailAnchor(context: Context, anchor: RailAnchorState) {
        rememberedRailAnchor = anchor
        railAnchorRead = true
        runCatching {
            context.applicationContext
                .getSharedPreferences(RAIL_STORE, Context.MODE_PRIVATE)
                .edit()
                .putInt(RAIL_TOP_KEY, anchor.topPx.coerceAtLeast(0))
                .putInt(RAIL_AVAIL_KEY, anchor.availDp.coerceAtLeast(0))
                .putString(RAIL_FIT_KEY, anchor.key)
                .apply()
        }
    }

    /** 기억한 아이콘 줄 위치를 잊습니다(테스트·버튼 구성 초기화 때). */
    fun forgetRailAnchor(context: Context) {
        rememberedRailAnchor = null
        railAnchorRead = true
        runCatching {
            context.applicationContext
                .getSharedPreferences(RAIL_STORE, Context.MODE_PRIVATE)
                .edit()
                .remove(RAIL_TOP_KEY)
                .remove(RAIL_AVAIL_KEY)
                .remove(RAIL_FIT_KEY)
                .apply()
        }
    }

    // ------------------------------------------------------- 키보드 높이 기억 (v1.2.18)

    /**
     * v1.2.18(성국님 지시 "검색창도 키보드가 펼쳐진 상태를 기준으로 위치해줘"):
     * **키보드가 완전히 펼쳐졌을 때의 순수 높이(px)** 를 화면 높이(dp)별로 기억합니다.
     *
     * 검색창을 앱을 켠 **첫 프레임부터** 키보드 위 최종 자리에 그리려면, 키보드가 실제로 올라오기 전에
     * 그 높이를 알아야 합니다. 아이콘 줄 위치와 같은 파일(SharedPreferences `ksk_rail`)에 두어
     * `setContent` 전에 **동기로** 읽습니다(디스크를 비동기로 읽는 DataStore 와 달리 첫 프레임에 쓸 수 있음).
     *
     * 화면 높이별로 따로 두는 이유: 회전·분할 화면처럼 화면이 달라지면 키보드 높이도 달라지므로,
     * 다른 화면에서 잰 값으로 붙잡아 두면 검색창이 엉뚱한 자리에 서게 됩니다. 없으면 0(붙잡지 않음).
     */
    private const val IME_PX_PREFIX = "ime_px_"

    /** 프로세스가 기억한 화면 높이별 키보드 높이. 아직 읽은 적이 없으면 null. */
    @Volatile
    private var rememberedImePx: Map<Int, Int>? = null

    /** 화면 높이별 키보드 높이 표(처음 부를 때만 디스크에서 읽습니다). */
    private fun imePxMap(context: Context): Map<Int, Int> {
        rememberedImePx?.let { return it }
        val prefs = runCatching {
            context.applicationContext.getSharedPreferences(RAIL_STORE, Context.MODE_PRIVATE)
        }.getOrNull()
        val out = HashMap<Int, Int>()
        prefs?.all?.forEach { (name, value) ->
            if (!name.startsWith(IME_PX_PREFIX) || value !is Int) return@forEach
            val screenDp = name.removePrefix(IME_PX_PREFIX).toIntOrNull() ?: return@forEach
            if (value > 0 && screenDp > 0) out[screenDp] = value
        }
        rememberedImePx = out
        return out
    }

    /** 이 화면 높이에서 마지막으로 확인한 키보드가 완전히 펼쳐진 높이(px). 모르면 0. */
    fun savedImePx(context: Context, screenHeightDp: Int): Int =
        imePxMap(context)[screenHeightDp] ?: 0

    /** 화면을 그리기 전에 키보드 높이 표를 메모리에 올려 둡니다(동기 · 작은 값 몇 개). */
    fun primeSavedImePx(context: Context) {
        imePxMap(context)
    }

    /**
     * 이번에 확인한 키보드가 완전히 펼쳐진 높이를 기억합니다.
     * 붙잡아 두기를 풀 때 실제 높이가 저장 값과 다르면 이 함수로 갱신합니다.
     */
    fun saveSavedImePx(context: Context, screenHeightDp: Int, imePx: Int) {
        if (imePx <= 0 || screenHeightDp <= 0) return
        val current = imePxMap(context)
        if (current[screenHeightDp] == imePx) return
        rememberedImePx = HashMap(current).apply { put(screenHeightDp, imePx) }
        runCatching {
            context.applicationContext
                .getSharedPreferences(RAIL_STORE, Context.MODE_PRIVATE)
                .edit()
                .putInt(IME_PX_PREFIX + screenHeightDp, imePx)
                .apply()
        }
    }
}
