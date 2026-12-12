package com.ksk.quicksearch.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ksk.quicksearch.BuildConfig
import com.ksk.quicksearch.R
import com.ksk.quicksearch.bookmark.BookmarkParser
import com.ksk.quicksearch.core.AppSettings
import com.ksk.quicksearch.core.Formatters
import com.ksk.quicksearch.core.GoogleTasks
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.Permissions
import com.ksk.quicksearch.core.Prefs
import com.ksk.quicksearch.core.SearchButtons
import com.ksk.quicksearch.core.SearchableAppScanner
import com.ksk.quicksearch.data.IndexStat
import com.ksk.quicksearch.data.SearchDatabase
import com.ksk.quicksearch.data.SyncResult
import com.ksk.quicksearch.index.AppIndexer
import com.ksk.quicksearch.sync.SyncEngine
import com.ksk.quicksearch.ui.theme.AccentColor
import com.ksk.quicksearch.ui.theme.BgColor
import com.ksk.quicksearch.ui.theme.ChipColor
import com.ksk.quicksearch.ui.theme.TextMain
import com.ksk.quicksearch.ui.theme.TextSub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsRoute(resumeTick: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember(context) { SearchDatabase.get(context) }

    var stats by remember { mutableStateOf<List<IndexStat>>(emptyList()) }
    var allFiles by remember { mutableStateOf(false) }
    var deviceGranted by remember { mutableStateOf(false) }
    var kakaoAssist by remember { mutableStateOf(false) }
    var engineName by remember { mutableStateOf("FTS5") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var loadedOnce by remember { mutableStateOf(false) }

    var notionToken by remember { mutableStateOf("") }
    var driveAccess by remember { mutableStateOf("") }
    var driveRefresh by remember { mutableStateOf("") }
    var driveClientId by remember { mutableStateOf("") }
    var driveSecret by remember { mutableStateOf("") }
    var bookmarkFileName by remember { mutableStateOf("") }

    // v1.2.1: 검색 버튼 바 토글 4개 (구글 · 지도 · 증권 · 쇼핑)
    var googleBar by remember { mutableStateOf(true) }
    var mapBar by remember { mutableStateOf(true) }
    var stockBar by remember { mutableStateOf(true) }
    var shopBar by remember { mutableStateOf(true) }

    // v1.2.4: 국가법령정보(law.go.kr) 버튼 · 우측 레일 순서(빈 공간 포함)
    var lawBar by remember { mutableStateOf(true) }
    var buttonOrder by remember { mutableStateOf<List<String>>(emptyList()) }

    // v1.2.3: 여울(메인 Pickle) 바로 실행 버튼 토글
    var pickleBar by remember { mutableStateOf(true) }

    // v1.2.23: 구글 할 일(Google Tasks) 자동 등록 버튼·GAS 웹앱 주소·인증 키
    var googleTasksBar by remember { mutableStateOf(true) }
    var googleTasksUrl by remember { mutableStateOf("") }
    var googleTasksToken by remember { mutableStateOf("") }

    // v1.2.3: 기기에서 감지한 '검색 가능 앱'과 그중 켜 둔 앱
    var detectedApps by remember { mutableStateOf<List<SearchableAppScanner.App>>(emptyList()) }
    var enabledApps by remember { mutableStateOf<List<SearchableAppScanner.App>>(emptyList()) }
    var appsScanned by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }

    // v1.1.5: 앱 단축어 (설치 앱 목록 · 단축어 맵 · 선택한 앱 · 입력 중인 단축어)
    var installedApps by remember { mutableStateOf<List<AppIndexer.InstalledApp>>(emptyList()) }
    var appAliases by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var appsLoaded by remember { mutableStateOf(false) }
    var appFilter by remember { mutableStateOf("") }
    var selectedPackage by remember { mutableStateOf("") }
    var aliasInput by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        deviceGranted = Permissions.hasDeviceAccess(context)
    }

    /**
     * v1.1.4: 드라이브를 쓰지 않아도 되도록 bookmarks.html 을 기기에서 직접 한 번 불러옵니다.
     * 고른 파일을 읽어 곧바로 색인하고, 다음 동기화에 다시 쓸 수 있게 앱 안에 사본을 둡니다.
     */
    val bookmarkPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = "bookmarkfile"
            message = "북마크 파일 읽는 중…"
            val result = withContext(Dispatchers.IO) {
                try {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    if (bytes == null || bytes.isEmpty()) {
                        SyncResult(Kind.BOOKMARK, false, 0, "파일을 읽지 못했습니다")
                    } else if (bytes.size > 24 * 1024 * 1024) {
                        SyncResult(Kind.BOOKMARK, false, 0, "파일이 너무 큽니다(24MB 초과)")
                    } else {
                        SyncEngine.importLocalBookmarks(context, BookmarkParser.decodeBytes(bytes))
                    }
                } catch (t: Throwable) {
                    SyncResult(Kind.BOOKMARK, false, 0, t.message ?: "북마크 파일 읽기 실패")
                }
            }
            message = if (result.ok) result.message else "실패 · " + result.message
            stats = withContext(Dispatchers.IO) { database.stats() }
            busy = null
        }
    }

    fun loadStats() {
        scope.launch {
            stats = withContext(Dispatchers.IO) { database.stats() }
            engineName = withContext(Dispatchers.IO) { database.engine().uppercase() }
        }
    }

    fun reload() {
        scope.launch {
            val loaded = Prefs.settings(context)
            if (!loadedOnce) {
                notionToken = loaded.notionToken
                driveAccess = loaded.driveAccessToken
                driveRefresh = loaded.driveRefreshToken
                driveClientId = loaded.driveClientId
                driveSecret = loaded.driveClientSecret
                bookmarkFileName = loaded.bookmarkFileName
                googleBar = loaded.googleBarEnabled
                mapBar = loaded.mapBarEnabled
                stockBar = loaded.stockBarEnabled
                shopBar = loaded.shopBarEnabled
                lawBar = loaded.lawBarEnabled
                buttonOrder = loaded.buttonOrder
                pickleBar = loaded.pickleBarEnabled
                googleTasksBar = loaded.googleTasksBarEnabled
                googleTasksUrl = loaded.googleTasksUrl
                googleTasksToken = loaded.googleTasksToken
                loadedOnce = true
            }
            enabledApps = loaded.searchApps
            stats = withContext(Dispatchers.IO) { database.stats() }
            engineName = withContext(Dispatchers.IO) { database.engine().uppercase() }
            allFiles = Permissions.hasAllFilesAccess(context)
            deviceGranted = Permissions.hasDeviceAccess(context)
            kakaoAssist = Permissions.hasKakaoAssistAccess(context)
            appAliases = Prefs.appAliases(context)
            if (!appsLoaded) {
                installedApps = withContext(Dispatchers.IO) { AppIndexer.installedApps(context) }
                appsLoaded = true
            }
            if (!appsScanned) {
                scanning = true
                detectedApps = withContext(Dispatchers.IO) { SearchableAppScanner.scan(context) }
                appsScanned = true
                scanning = false
            }
        }
    }

    fun currentSettings() = AppSettings(
        notionToken = notionToken.trim(),
        driveAccessToken = driveAccess.trim(),
        driveRefreshToken = driveRefresh.trim(),
        driveClientId = driveClientId.trim(),
        driveClientSecret = driveSecret.trim(),
        bookmarkFileName = bookmarkFileName.trim(),
        googleBarEnabled = googleBar,
        mapBarEnabled = mapBar,
        stockBarEnabled = stockBar,
        shopBarEnabled = shopBar,
        lawBarEnabled = lawBar,
        pickleBarEnabled = pickleBar,
        googleTasksBarEnabled = googleTasksBar,
        googleTasksUrl = googleTasksUrl.trim(),
        googleTasksToken = googleTasksToken.trim()
    )

    /** v1.2.1: 버튼 토글은 누르는 즉시 저장해 검색 화면에 바로 반영합니다. */
    fun toggleBar(key: String, enabled: Boolean) {
        when (key) {
            "google" -> googleBar = enabled
            "map" -> mapBar = enabled
            "stock" -> stockBar = enabled
            "shop" -> shopBar = enabled
            "law" -> lawBar = enabled
            SearchButtons.LAW -> lawBar = enabled
            SearchButtons.PICKLE -> pickleBar = enabled
            SearchButtons.GOOGLE_TASKS -> googleTasksBar = enabled
        }
        scope.launch { Prefs.setBarToggle(context, key, enabled) }
    }

    /** v1.2.3: 검색 가능 앱 버튼을 켜고 끄면 바로 저장해 검색 화면 레일에 반영합니다. */
    fun toggleSearchApp(app: SearchableAppScanner.App, enabled: Boolean) {
        scope.launch {
            enabledApps = Prefs.setSearchAppEnabled(context, app, enabled)
            message = if (enabled) {
                app.label + " 버튼을 검색창 위 줄에 더했습니다"
            } else {
                app.label + " 버튼을 뺐습니다"
            }
        }
    }

    /**
     * v1.2.23: 구글 할 일 웹앱 주소·인증 키를 저장합니다.
     * 검색 화면은 설정에서 돌아올 때 설정을 다시 읽으므로, 저장만 하면 그 자리에서 바로 버튼이 동작합니다.
     */
    fun saveGoogleTasks() {
        if (busy != null) return
        scope.launch {
            busy = "googletasks"
            Prefs.save(context, currentSettings())
            message = if (GoogleTasks.normalizeUrl(googleTasksUrl).isEmpty()) {
                "저장했습니다 · 웹앱 주소를 넣어야 버튼이 동작합니다"
            } else {
                "구글 할 일 설정을 저장했습니다"
            }
            busy = null
        }
    }

    /**
     * v1.2.4: 지금 켜진 버튼과 빈 공간을 레일에 보이는 순서대로 모읍니다.
     * 설정에서 끈 버튼은 목록에서 빠집니다.
     */
    fun currentRailIds(): List<String> {
        val fixed = SearchButtons.active(
            google = googleBar,
            map = mapBar,
            stock = stockBar,
            shop = shopBar,
            law = lawBar,
            pickle = pickleBar,
            googleTasks = googleTasksBar
        )
        return SearchButtons.order(
            SearchButtons.rail(fixed, enabledApps.map { it.packageName }),
            buttonOrder
        )
    }

    /** 순서 목록 한 줄에 보여 줄 이름. */
    fun rowLabel(id: String): String {
        if (SearchButtons.isSpacer(id)) return "빈 공간"
        SearchButtons.fixedLabel(id)?.let { return it }
        val pkg = SearchButtons.packageOf(id) ?: return id
        val app = enabledApps.firstOrNull { it.packageName == pkg }
            ?: detectedApps.firstOrNull { it.packageName == pkg }
        return app?.label ?: pkg
    }

    /** 바뀐 순서를 화면에 바로 반영하고 저장합니다. */
    fun saveOrder(next: List<String>) {
        val value = Prefs.normalizeOrder(next)
        buttonOrder = value
        scope.launch { buttonOrder = Prefs.setButtonOrder(context, value) }
    }

    fun moveButton(id: String, delta: Int) {
        saveOrder(SearchButtons.move(currentRailIds(), id, delta))
    }

    fun addSpacer() {
        val current = currentRailIds()
        saveOrder(current + SearchButtons.newSpacerId(current))
    }

    fun removeSpacer(id: String) {
        saveOrder(SearchButtons.remove(currentRailIds(), id))
    }

    fun sync(kind: String) {
        if (busy != null) return
        scope.launch {
            busy = kind
            Prefs.save(context, currentSettings())
            message = if (kind == "all") "전체 색인 중…" else Kind.label(kind) + " 동기화 중…"
            val result: SyncResult = when (kind) {
                Kind.NOTION -> SyncEngine.runNotion(context)
                Kind.DRIVE -> SyncEngine.runDrive(context)
                Kind.BOOKMARK -> SyncEngine.runBookmarks(context)
                Kind.APP -> SyncEngine.runApps(context)
                Kind.FILE -> SyncEngine.runFiles(context)
                Kind.DEVICE -> SyncEngine.runDevice(context)
                "devicefiles" -> {
                    val device = SyncEngine.runDevice(context)
                    val files = SyncEngine.runFiles(context)
                    SyncResult(
                        "devicefiles",
                        device.ok || files.ok,
                        device.count + files.count,
                        device.message + " / " + files.message
                    )
                }
                else -> {
                    val a = SyncEngine.runDevice(context)
                    val b = SyncEngine.runFiles(context)
                    val c = SyncEngine.runNotion(context)
                    val d = SyncEngine.runDrive(context)
                    val e = SyncEngine.runBookmarks(context)
                    val f = SyncEngine.runApps(context)
                    SyncResult(
                        "all",
                        a.ok || b.ok || c.ok || d.ok || e.ok || f.ok,
                        a.count + b.count + c.count + d.count + e.count + f.count,
                        "기기 " + a.count + " · 파일 " + b.count + " · 노션 " + c.count +
                            " · 드라이브 " + d.count + " · 북마크 " + e.count + " · 앱 " + f.count
                    )
                }
            }
            message = if (result.ok) result.message else "실패 · " + result.message
            stats = withContext(Dispatchers.IO) { database.stats() }
            busy = null
        }
    }

    /**
     * v1.1.5: 앱 단축어 저장 · 삭제.
     * 저장한 뒤에는 앱 색인을 한 번 다시 돌려 검색에 바로 반영합니다.
     */
    fun saveAlias(remove: Boolean) {
        if (busy != null) return
        val pkg = selectedPackage.trim()
        if (pkg.isEmpty()) {
            message = "먼저 아래에서 앱을 골라 주세요"
            return
        }
        scope.launch {
            busy = "appalias"
            val updated = if (remove) {
                Prefs.removeAppAlias(context, pkg)
            } else {
                Prefs.setAppAlias(context, pkg, aliasInput)
            }
            appAliases = updated
            aliasInput = updated[pkg].orEmpty()
            val result = SyncEngine.runApps(context)
            message = (if (remove) "단축어 삭제 · " else "단축어 저장 · ") + result.message
            stats = withContext(Dispatchers.IO) { database.stats() }
            busy = null
        }
    }

    LaunchedEffect(resumeTick) { reload() }
    LaunchedEffect(Unit) { loadStats() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconAction(R.drawable.ic_arrow_back, "뒤로", onBack, tint = TextMain, boxSize = 44)
            Text(
                "설정",
                style = MaterialTheme.typography.titleLarge,
                color = TextMain,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (message.isNotBlank()) {
                item {
                    Text(
                        message,
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentColor,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }

            item {
                SettingCard("권한") {
                    PermissionRow(
                        title = "모든 파일 접근",
                        detail = "기기 안 모든 파일 이름 검색",
                        granted = allFiles,
                        actionLabel = "설정 열기",
                        onAction = { Permissions.openAllFilesSettings(context) }
                    )
                    PermissionRow(
                        title = "연락처 · 통화기록 · 문자",
                        detail = "전화번호 검색과 바로 걸기",
                        granted = deviceGranted,
                        actionLabel = "권한 요청",
                        onAction = { permissionLauncher.launch(Permissions.runtime) }
                    )
                }
            }

            item {
                SettingCard("자동 입력 (접근성 · 카톡·여울)") {
                    PermissionRow(
                        title = "자동 입력 접근성 서비스",
                        detail = "카톡 검색창·Pickle 입력창에 검색어를 넣고 전송",
                        granted = kakaoAssist,
                        actionLabel = "설정 열기",
                        onAction = { Permissions.openAccessibilitySettings(context) }
                    )
                    Text(
                        "켜 두면 퀵서치에서 카톡 버튼을 누른 뒤 15초 안에 카톡이 열릴 때 친구 검색창에 이름을 넣고, " +
                            "여울(Pickle) 버튼을 누른 뒤 8초 안에 Pickle 창이 열리면 입력창에 검색어를 넣고 보내기까지 합니다. " +
                            "그 밖의 때는 다른 앱 화면을 읽지도 건드리지도 않습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    Text(
                        "안드로이드 13 이상에서는 직접 설치한 앱의 접근성이 회색으로 막혀 있을 수 있습니다. 그때는 앱 정보 → 오른쪽 위 ⋮ → 제한된 설정 허용 을 먼저 눌러 주세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    SecondaryButton(text = "앱 정보 열기") { Permissions.openAppSettings(context) }
                }
            }

            item {
                SettingCard("노션") {
                    Text(
                        "notion.so/my-integrations 에서 Integration을 만들고 토큰을 붙여 넣으세요. 검색할 페이지를 Integration에 공유(Connect)해야 목록에 나옵니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    LabeledField(
                        label = "Integration Token",
                        value = notionToken,
                        onValueChange = { notionToken = it },
                        hint = "secret_... 또는 ntn_..."
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            PrimaryButton(
                                text = if (busy == Kind.NOTION) "동기화 중…" else "저장 후 동기화",
                                enabled = busy == null
                            ) { sync(Kind.NOTION) }
                        }
                    }
                }
            }

            item {
                SettingCard("구글 드라이브") {
                    Text(
                        "OAuth 클라이언트(ID/보안 비밀)와 refresh token을 넣으면 자동 갱신됩니다. access token(1시간)만 넣어도 동기화됩니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    LabeledField(
                        label = "Access Token (선택)",
                        value = driveAccess,
                        onValueChange = { driveAccess = it },
                        hint = "ya29..."
                    )
                    LabeledField(
                        label = "Refresh Token (선택)",
                        value = driveRefresh,
                        onValueChange = { driveRefresh = it },
                        hint = "1//..."
                    )
                    LabeledField(
                        label = "Client ID (선택)",
                        value = driveClientId,
                        onValueChange = { driveClientId = it },
                        hint = "....apps.googleusercontent.com",
                        password = false
                    )
                    LabeledField(
                        label = "Client Secret (선택)",
                        value = driveSecret,
                        onValueChange = { driveSecret = it },
                        hint = "GOCSPX-..."
                    )
                    PrimaryButton(
                        text = if (busy == Kind.DRIVE) "동기화 중…" else "저장 후 드라이브 동기화",
                        enabled = busy == null
                    ) { sync(Kind.DRIVE) }
                }
            }

            item {
                SettingCard("크롬 북마크") {
                    Text(
                        "크롬 점 세개 → 북마크 및 목록 → 북마크 관리자 → 점 세개 → 북마크 내보내기 로 만든 " +
                            "bookmarks.html 을 구글 드라이브에 올려 두면, 드라이브 동기화 때와 6시간마다 자동으로 색인합니다. " +
                            "드라이브를 쓰지 않으면 아래에서 기기 파일을 한 번 직접 불러오세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    LabeledField(
                        label = "드라이브 파일 이름",
                        value = bookmarkFileName,
                        onValueChange = { bookmarkFileName = it },
                        hint = "bookmarks.html (비워 두면 기본값)",
                        password = false
                    )
                    PrimaryButton(
                        text = if (busy == Kind.BOOKMARK) "북마크 색인 중…" else "북마크 색인 (드라이브)",
                        enabled = busy == null
                    ) { sync(Kind.BOOKMARK) }
                    SecondaryButton(
                        text = if (busy == "bookmarkfile") "파일 읽는 중…" else "bookmarks.html 직접 불러오기",
                        enabled = busy == null
                    ) { bookmarkPicker.launch(arrayOf("*/*")) }
                    Text(
                        "불러온 파일은 제목·주소·폴더만 색인하고, 원본은 다음 동기화에 다시 쓰도록 앱 안에 사본으로 남깁니다(기기 밖으로 나가지 않습니다).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                }
            }

            item {
                SettingCard("앱 단축어") {
                    Text(
                        "설치 앱을 검색 대상에 넣고, 짧은 단축어를 붙여 둡니다. 단축어가 검색어와 같거나 앞부분이 맞으면 " +
                            "그 앱이 결과 맨 위에 나옵니다(예: 카카오톡 → ㅋ, KB국민은행 → 국민).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    if (installedApps.isEmpty()) {
                        Text(
                            "설치 앱 목록을 아직 읽지 못했습니다. 아래 앱 색인 동기화를 눌러 주세요.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSub
                        )
                    } else {
                        Text(
                            "설치 앱 " + Formatters.count(installedApps.size) + "개 · 단축어 " +
                                Formatters.count(appAliases.size) + "개",
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentColor
                        )
                        LabeledField(
                            label = "앱 찾기",
                            value = appFilter,
                            onValueChange = { appFilter = it },
                            hint = "예: 카카오, kb, 유튜브",
                            password = false
                        )
                        val filter = appFilter.trim()
                        val choices = if (filter.isEmpty()) {
                            installedApps.filter { appAliases.containsKey(it.packageName) } +
                                installedApps.filter { !appAliases.containsKey(it.packageName) }
                        } else {
                            installedApps.filter {
                                it.label.contains(filter, ignoreCase = true) ||
                                    it.packageName.contains(filter, ignoreCase = true)
                            }
                        }
                        if (choices.isEmpty()) {
                            Text(
                                "'" + filter + "' 가 들어간 앱이 없습니다.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSub
                            )
                        }
                        choices.take(6).forEach { app ->
                            val selected = app.packageName == selectedPackage
                            val alias = appAliases[app.packageName].orEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) AccentColor else ChipColor)
                                    .clickable {
                                        selectedPackage = app.packageName
                                        aliasInput = alias
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        app.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) Color.White else TextMain
                                    )
                                    Text(
                                        app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) Color.White else TextSub,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (alias.isNotEmpty()) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "단축어 " + alias,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) Color.White else AccentColor
                                    )
                                }
                            }
                        }
                        if (selectedPackage.isNotEmpty()) {
                            val selectedLabel = installedApps.firstOrNull { it.packageName == selectedPackage }?.label
                                ?: selectedPackage
                            LabeledField(
                                label = selectedLabel + " 단축어",
                                value = aliasInput,
                                onValueChange = { aliasInput = it },
                                hint = "예: ㅋ (비우고 저장하면 삭제)",
                                password = false
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.weight(1f)) {
                                    PrimaryButton(
                                        text = if (busy == "appalias") "저장 중…" else "단축어 저장",
                                        enabled = busy == null
                                    ) { saveAlias(false) }
                                }
                                Box(Modifier.weight(1f)) {
                                    SecondaryButton(text = "단축어 삭제", enabled = busy == null) { saveAlias(true) }
                                }
                            }
                        }
                    }
                    PrimaryButton(
                        text = if (busy == Kind.APP) "앱 색인 중…" else "앱 색인 동기화",
                        enabled = busy == null
                    ) { sync(Kind.APP) }
                    Text(
                        "앱을 새로 설치하거나 지웠으면 앱 색인을 다시 눌러 주세요. 단축어는 이 기기 안에만 저장됩니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                }
            }

            // v1.2.23: 구글 할 일 — 검색어를 Google Tasks 에 등록하는 GAS 웹앱 주소·인증 키
            item {
                SettingCard("구글 할 일 (Google Tasks)") {
                    Text(
                        "검색창 위 구글 할 일 버튼을 누르면 창을 바꾸지 않고 검색어를 구글 할 일에 등록합니다. " +
                            "웹앱 주소는 여울이 배포한 주소가 미리 들어 있으니, 인증 키만 붙여 넣고 저장하세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    LabeledField(
                        label = "웹앱 URL",
                        value = googleTasksUrl,
                        onValueChange = { googleTasksUrl = it },
                        hint = "https://script.google.com/macros/s/.../exec",
                        password = false
                    )
                    LabeledField(
                        label = "인증 키",
                        value = googleTasksToken,
                        onValueChange = { googleTasksToken = it },
                        hint = "스크립트에 넣은 KEY 와 같은 값"
                    )
                    PrimaryButton(
                        text = if (busy == "googletasks") "저장 중…" else "저장",
                        enabled = busy == null
                    ) { saveGoogleTasks() }
                    Text(
                        "보내는 형식 · POST {웹앱 URL} · Content-Type: application/json · " +
                            "{\"key\":\"인증 키\",\"title\":\"검색어\"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    Text(
                        "주소·키는 이 기기 안에만 저장되고, 버튼을 누를 때만 그 문구가 웹앱으로 나갑니다. " +
                            "인증 키가 틀리면 웹앱이 unauthorized 로 답하고, 앱은 '인증 키를 확인해 주세요'를 띄웁니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                }
            }

            // v1.2.2: 검색 버튼 — 검색창 바로 위 오른쪽에 세로로 쌓이는 버튼의 ON/OFF
            item {
                SettingCard("검색 버튼") {
                    Text(
                        "검색창 바로 위 오른쪽 끝에 세로로 쌓이는 원형 버튼입니다. 검색어를 넣고 누르면 구글 · 네이버 지도 · 네이버 증권 · 네이버 쇼핑으로 넘깁니다. " +
                            "v1.2.8부터는 버튼 안쪽에 폰에 설치된 그 앱의 실제 아이콘을 그대로 넣고(크롬 · 유튜브 · 국가법령정보 · 네이버 지도 등), 아이콘을 읽지 못할 때만 원형 라인 심볼로 그립니다. " +
                            "켜 둔 버튼은 `···` 없이 항상 전부 보이고, 화면이 좁으면 버튼이 조금씩 작아져 다 들어갑니다. 검색어가 비어 있으면 \"검색어가 없습니다\" 안내만 띄웁니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    ToggleRow(
                        title = "구글 검색",
                        detail = "크롬으로 구글 검색",
                        checked = googleBar
                    ) { toggleBar("google", it) }
                    ToggleRow(
                        title = "네이버 지도",
                        detail = "네이버 지도 앱에서 장소 검색",
                        checked = mapBar
                    ) { toggleBar("map", it) }
                    ToggleRow(
                        title = "네이버 증권",
                        detail = "네이버 앱에서 종목·지수 검색",
                        checked = stockBar
                    ) { toggleBar("stock", it) }
                    ToggleRow(
                        title = "네이버 쇼핑",
                        detail = "네이버 앱에서 상품 검색",
                        checked = shopBar
                    ) { toggleBar("shop", it) }
                    // v1.2.4: 국가법령정보(law.go.kr) 바로 검색
                    ToggleRow(
                        title = "국가법령정보",
                        detail = "법령명·조문을 law.go.kr 에서 바로 검색 · 공식 앱 아이콘(없으면 인디고 저울)",
                        checked = lawBar
                    ) { toggleBar(SearchButtons.LAW, it) }
                    // v1.2.3: Pickle 바로 실행 버튼 2개
                    ToggleRow(
                        title = "여울 (메인 Pickle)",
                        detail = "라벨이 Pickle 인 앱을 찾아 바로 실행 · 연분홍 \"ㅍ\" 캐릭터",
                        checked = pickleBar
                    ) { toggleBar(SearchButtons.PICKLE, it) }
                    ToggleRow(
                        title = "구글 할 일",
                        detail = "검색어를 Google Tasks 에 등록 · 파란 원형 체크",
                        checked = googleTasksBar
                    ) { toggleBar(SearchButtons.GOOGLE_TASKS, it) }
                    Text(
                        "여울(Pickle)은 폰의 Pickle 앱을 찾아 열고, 구글 할 일은 설정에 넣은 웹앱으로 검색어를 보내 등록합니다. " +
                            "주소·키가 비어 있으면 안내만 띄우고, 등록되면 검색창을 비웁니다. " +
                            "끈 버튼은 검색창 위 줄에서 바로 사라집니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )

                    // v1.2.4: 순서 이동 + 아이콘 사이 빈 공간
                    Text(
                        "순서 · 빈 공간",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMain
                    )
                    Text(
                        "위 · 아래로 순서를 바꾸고, '빈 공간 추가' 로 아이콘 사이를 띄웁니다. 빈 공간도 한 칸으로 세어, 켜 둔 버튼은 몇 개든 `···` 없이 레일에 전부 나옵니다(자리가 모자라면 크기가 줄어듭니다).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    val orderIds = currentRailIds()
                    if (orderIds.isEmpty()) {
                        Text(
                            "켜 둔 버튼이 없습니다. 위에서 버튼을 켜면 여기에 순서대로 나옵니다.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSub
                        )
                    } else {
                        orderIds.forEachIndexed { index, id ->
                            OrderRow(
                                label = rowLabel(id),
                                isSpacer = SearchButtons.isSpacer(id),
                                canMoveUp = index > 0,
                                canMoveDown = index < orderIds.lastIndex,
                                onUp = { moveButton(id, -1) },
                                onDown = { moveButton(id, 1) },
                                onDelete = { removeSpacer(id) }
                            )
                        }
                    }
                    SecondaryButton(text = "빈 공간 추가") { addSpacer() }
                }
            }

            // v1.2.3: 설치 앱 중 '검색 바로가기'를 받아 주는 앱을 찾아 스위치로 보여 줍니다.
            item {
                SettingCard("감지된 검색 가능 앱") {
                    Text(
                        "기기에 설치된 앱 중 검색어를 넘겨받을 수 있는 앱을 자동으로 찾았습니다. 스위치를 켜면 검색창 위 오른쪽 줄에 그 앱의 원형 버튼(그 앱의 실제 아이콘)이 생기고, " +
                            "검색어를 넣고 누르면 앱 안 검색 화면이 바로 열립니다. 크롬 · 네이버 지도 · 네이버(증권·쇼핑)는 위 고정 버튼과 겹쳐 제외했습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    when {
                        scanning -> Text(
                            "설치 앱을 살펴보는 중…",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSub
                        )
                        detectedApps.isEmpty() -> Text(
                            "검색어를 넘겨받는 앱을 찾지 못했습니다. 아래 '다시 감지'를 눌러 보세요.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSub
                        )
                        else -> Text(
                            "감지 " + Formatters.count(detectedApps.size) + "개 · 켬 " +
                                Formatters.count(enabledApps.size) + "개",
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentColor
                        )
                    }
                    detectedApps.forEach { app ->
                        val on = enabledApps.any { it.packageName == app.packageName }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ChipColor, MaterialTheme.shapes.small)
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        app.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextMain,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    ModeBadge(app.modeLabel)
                                }
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSub,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = on,
                                onCheckedChange = { toggleSearchApp(app, it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = AccentColor,
                                    uncheckedThumbColor = TextSub,
                                    uncheckedTrackColor = ChipColor,
                                    uncheckedBorderColor = TextSub
                                )
                            )
                        }
                    }
                    SecondaryButton(
                        text = if (scanning) "감지 중…" else "다시 감지",
                        enabled = !scanning
                    ) {
                        scope.launch {
                            scanning = true
                            detectedApps = withContext(Dispatchers.IO) { SearchableAppScanner.scan(context) }
                            scanning = false
                            message = "검색 가능 앱 " + Formatters.count(detectedApps.size) + "개를 찾았습니다"
                        }
                    }
                    Text(
                        "감지는 이 기기 안에서만 합니다(설치 앱 목록을 읽어 검색 인텐트에 응답하는지 확인). 결과는 기기 밖으로 나가지 않습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                }
            }

            item {
                SettingCard("색인 현황") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            SecondaryButton(
                                text = if (busy == "all") "색인 중…" else "전체 다시 색인",
                                enabled = busy == null
                            ) { sync("all") }
                        }
                        Box(Modifier.weight(1f)) {
                            SecondaryButton(text = "기기+파일 다시", enabled = busy == null) { sync("devicefiles") }
                        }
                    }
                    stats.forEach { stat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ChipColor, MaterialTheme.shapes.small)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                Kind.label(stat.kind),
                                style = MaterialTheme.typography.labelMedium,
                                color = TextMain,
                                modifier = Modifier.width(74.dp)
                            )
                            Text(
                                Formatters.count(stat.count) + "건",
                                style = MaterialTheme.typography.labelMedium,
                                color = AccentColor
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                if (stat.lastSync > 0L) Formatters.relativeTime(stat.lastSync) else "미동기화",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSub,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item {
                SettingCard("정보") {
                    InfoRow("앱 버전", BuildConfig.VERSION_NAME)
                    InfoRow("검색 엔진", "메모리 색인 · " + engineName)
                    InfoRow("특징", "초성 검색 · 1회 패스 · 1~5ms")
                    InfoRow("검색 버튼", "구글 · 지도 · 증권 · 쇼핑 · 법령 · 여울 · 구글 할 일 · 감지 앱")
                    InfoRow("동기화 주기", "6시간마다 (백그라운드)")
                    Text(
                        "검색은 전부 기기 안 색인에서 처리됩니다. 노션·드라이브는 제목과 링크만 받아 로컬에 저장합니다. " +
                            "예외로 북마크 파일(bookmarks.html)만 본문을 받아 제목·주소·폴더를 색인하고, " +
                            "검색창 위 버튼을 눌렀을 때만 그 검색어를 구글·네이버로 넘깁니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderRow(
    label: String,
    isSpacer: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ChipColor, MaterialTheme.shapes.small)
            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSpacer) {
            Text("↕", style = MaterialTheme.typography.labelMedium, color = TextSub)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isSpacer) TextSub else TextMain,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        OrderIconButton("▲", canMoveUp, TextMain, onUp)
        OrderIconButton("▼", canMoveDown, TextMain, onDown)
        if (isSpacer) OrderIconButton("✕", true, AccentColor, onDelete)
    }
}

@Composable
private fun OrderIconButton(text: String, enabled: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 9.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) color else TextSub.copy(alpha = 0.35f)
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ChipColor, MaterialTheme.shapes.small)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = TextMain)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = TextSub)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AccentColor,
                uncheckedThumbColor = TextSub,
                uncheckedTrackColor = ChipColor,
                uncheckedBorderColor = TextSub
            )
        )
    }
}

@Composable
private fun ModeBadge(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = TextSub,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(BgColor)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    )
}

@Composable
private fun PermissionRow(
    title: String,
    detail: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ChipColor, MaterialTheme.shapes.small)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = TextMain)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = TextSub)
        }
        if (granted) {
            Text("허용됨", style = MaterialTheme.typography.labelMedium, color = AccentColor)
        } else {
            StatusChip(actionLabel, onAction)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSub, modifier = Modifier.width(84.dp))
        Text(value, style = MaterialTheme.typography.labelMedium, color = TextMain)
    }
    Spacer(Modifier.height(2.dp))
}
