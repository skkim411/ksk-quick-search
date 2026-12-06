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
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.Permissions
import com.ksk.quicksearch.core.Prefs
import com.ksk.quicksearch.data.IndexStat
import com.ksk.quicksearch.data.SearchDatabase
import com.ksk.quicksearch.data.SyncResult
import com.ksk.quicksearch.index.AppIndexer
import com.ksk.quicksearch.naver.NaverApi
import com.ksk.quicksearch.naver.NaverText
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

    // v1.2.0: 네이버 외부 검색 토글과 API 키
    var naverMap by remember { mutableStateOf(true) }
    var naverStock by remember { mutableStateOf(true) }
    var naverShop by remember { mutableStateOf(true) }
    var naverClientId by remember { mutableStateOf("") }
    var naverSecret by remember { mutableStateOf("") }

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
                naverMap = loaded.naverMapEnabled
                naverStock = loaded.naverStockEnabled
                naverShop = loaded.naverShopEnabled
                naverClientId = loaded.naverClientId
                naverSecret = loaded.naverClientSecret
                loadedOnce = true
            }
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
        }
    }

    fun currentSettings() = AppSettings(
        notionToken = notionToken.trim(),
        driveAccessToken = driveAccess.trim(),
        driveRefreshToken = driveRefresh.trim(),
        driveClientId = driveClientId.trim(),
        driveClientSecret = driveSecret.trim(),
        bookmarkFileName = bookmarkFileName.trim(),
        naverMapEnabled = naverMap,
        naverStockEnabled = naverStock,
        naverShopEnabled = naverShop,
        naverClientId = naverClientId.trim(),
        naverClientSecret = naverSecret.trim()
    )

    /** v1.2.0: 토글은 누르는 즉시 저장해 검색 화면에 바로 반영합니다. */
    fun toggleNaver(kind: String, enabled: Boolean) {
        when (kind) {
            "map" -> naverMap = enabled
            "stock" -> naverStock = enabled
            "shop" -> naverShop = enabled
        }
        scope.launch { Prefs.setNaverToggle(context, kind, enabled) }
    }

    /** v1.2.0: 입력한 Client ID·Secret 으로 네이버 API를 한 번 불러 보고 결과를 알려 줍니다. */
    fun testNaver() {
        if (busy != null) return
        val id = naverClientId.trim()
        val secret = naverSecret.trim()
        scope.launch {
            busy = "naver"
            Prefs.save(context, currentSettings())
            val report = withContext(Dispatchers.IO) {
                val parts = ArrayList<String>(3)
                val stock = try {
                    NaverApi.searchStock("삼성전자", 3)
                } catch (t: Throwable) {
                    emptyList()
                }
                parts.add("증권 " + stock.size + "건")
                if (id.isEmpty() || secret.isEmpty()) {
                    parts.add("지도·쇼핑은 Client ID/Secret 입력 필요")
                } else {
                    val map = try {
                        NaverApi.searchLocal("강남역", id, secret, 3)
                    } catch (t: Throwable) {
                        if (NaverText.isAuthError(t.message.orEmpty())) {
                            parts.add("지도 인증 실패(401)")
                        } else {
                            parts.add("지도 실패 · " + (t.message ?: "응답 없음").take(40))
                        }
                        emptyList()
                    }
                    if (map.isNotEmpty()) parts.add("지도 " + map.size + "건")
                    val shop = try {
                        NaverApi.searchShop("무선이어폰", id, secret, 3)
                    } catch (t: Throwable) {
                        emptyList()
                    }
                    if (shop.isNotEmpty()) parts.add("쇼핑 " + shop.size + "건")
                }
                parts
            }
            message = "네이버 확인 · " + report.joinToString(" · ")
            busy = null
        }
    }

    fun saveNaver() {
        if (busy != null) return
        scope.launch {
            busy = "naver"
            Prefs.save(context, currentSettings())
            message = "네이버 설정을 저장했습니다"
            busy = null
        }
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
                SettingCard("카톡 자동 입력 (접근성)") {
                    PermissionRow(
                        title = "카카오톡 접근성 서비스",
                        detail = "카톡 검색창을 찾아 이름을 자동 입력",
                        granted = kakaoAssist,
                        actionLabel = "설정 열기",
                        onAction = { Permissions.openAccessibilitySettings(context) }
                    )
                    Text(
                        "켜 두면 퀵서치에서 카톡 버튼을 누른 뒤 15초 안에 카톡이 열릴 때, 친구 검색창을 찾아 이름을 자동으로 넣습니다. 그 밖의 때는 카톡 화면을 읽지도 건드리지도 않습니다.",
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

            // v1.2.0: 네이버 외부 검색 — 토글 3개와 오픈 API 키
            item {
                SettingCard("네이버 검색") {
                    Text(
                        "기기 색인 결과 아래에 네이버 지도 → 네이버 증권 → 네이버 쇼핑 순서로 덧붙입니다. " +
                            "입력을 멈춘 1.5초 뒤에 백그라운드로 찾으므로 기기 검색 속도는 그대로입니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    ToggleRow(
                        title = "네이버 지도",
                        detail = "장소·주소·음식점 (지역 검색)",
                        checked = naverMap
                    ) { toggleNaver("map", it) }
                    ToggleRow(
                        title = "네이버 증권",
                        detail = "주식·지수 종목과 코드",
                        checked = naverStock
                    ) { toggleNaver("stock", it) }
                    ToggleRow(
                        title = "네이버 쇼핑",
                        detail = "상품과 최저가",
                        checked = naverShop
                    ) { toggleNaver("shop", it) }
                    Text(
                        "네이버 지도·쇼핑은 네이버 오픈 API를 씁니다. developers.naver.com → 내 애플리케이션 → " +
                            "애플리케이션 등록 → 사용 API에서 '검색'을 고르면 Client ID와 Client Secret이 나옵니다. " +
                            "네이버 증권은 키 없이 동작합니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                    LabeledField(
                        label = "Naver Client ID",
                        value = naverClientId,
                        onValueChange = { naverClientId = it },
                        hint = "예: AbCdEfGhIjK_12345678",
                        password = false
                    )
                    LabeledField(
                        label = "Naver Client Secret",
                        value = naverSecret,
                        onValueChange = { naverSecret = it },
                        hint = "보안 비밀 값"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            PrimaryButton(
                                text = if (busy == "naver") "확인 중…" else "저장",
                                enabled = busy == null
                            ) { saveNaver() }
                        }
                        Box(Modifier.weight(1f)) {
                            SecondaryButton(text = "연결 확인", enabled = busy == null) { testNaver() }
                        }
                    }
                    Text(
                        "키는 이 기기 안에만 저장되고, 검색할 때 네이버 서버로만 전달됩니다.",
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
                    InfoRow("외부 검색", "네이버 지도·증권·쇼핑 (1.5초 뒤)")
                    InfoRow("동기화 주기", "6시간마다 (백그라운드)")
                    Text(
                        "검색은 전부 기기 안 색인에서 처리됩니다. 노션·드라이브는 제목과 링크만 받아 로컬에 저장합니다. " +
                            "예외로 북마크 파일(bookmarks.html)만 본문을 받아 제목·주소·폴더를 색인합니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                }
            }
        }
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
