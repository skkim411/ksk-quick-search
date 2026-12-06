package com.ksk.quicksearch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ksk.quicksearch.R
import com.ksk.quicksearch.core.AppSettings
import com.ksk.quicksearch.core.Formatters
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.Openers
import com.ksk.quicksearch.core.Prefs
import com.ksk.quicksearch.core.SearchButtons
import com.ksk.quicksearch.core.SearchableAppScanner
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.data.HitSort
import com.ksk.quicksearch.data.SearchDatabase
import com.ksk.quicksearch.search.SearchEngine
import com.ksk.quicksearch.search.SearchOutcome
import com.ksk.quicksearch.sync.SyncEngine
import com.ksk.quicksearch.ui.theme.AccentColor
import com.ksk.quicksearch.ui.theme.AppLinkBlue
import com.ksk.quicksearch.ui.theme.BgColor
import com.ksk.quicksearch.ui.theme.CardColor
import com.ksk.quicksearch.ui.theme.LawIndigo
import com.ksk.quicksearch.ui.theme.NaverGreen
import com.ksk.quicksearch.ui.theme.SoliPurple
import com.ksk.quicksearch.ui.theme.TextMain
import com.ksk.quicksearch.ui.theme.TextSub
import com.ksk.quicksearch.ui.theme.YeoulCyan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 검색 화면.
 *
 *  - 결과 목록은 위쪽을 가득 채우고, 검색창은 **맨 아래**에 붙습니다.
 *  - 키보드가 올라오면 ime 인셋만큼 화면이 줄어 검색창이 키보드 바로 위에 붙고,
 *    키보드가 내려가면 시스템 내비게이션 바 위(=화면 최하단)에 붙습니다.
 *  - 검색어 바로 위 **오른쪽 끝**에 **원형 라인 버튼**(구글 · 지도 · 증권 · 쇼핑 · 여울 · 솔이 · 감지된 앱)을 세로로 쌓습니다(v1.2.2).
 *    결과 목록 위에 떠 있어 목록 높이를 줄이지 않고, 엄지로 누르기 쉬운 자리입니다.
 *    버튼은 배경 없이 외곽선과 아이콘(또는 글자)만 포인트 색으로 그리고, 검색어가 비어 있어도 모양·색이 그대로입니다.
 *    v1.2.3: 10개까지는 `···` 없이 전부 보이고, 그보다 많으면 위 10개 아래 `···` 버튼이 붙어 나머지를 펼치고 접습니다.
 *    레일은 34dp 버튼 · 6dp 간격으로 조밀하게 쌓고, 화면이 작으면 레일 안에서 위아래로 스크롤됩니다.
 *  - 검색어가 비어 있을 때는 결과를 그리지 않습니다(색인 현황·최근 검색 없음).
 *  - v1.2.5: 앱이 다시 앞으로 나올 때마다 검색어가 비고(keyboard 포함) 빈 검색창으로 시작합니다.
 *    결과 카드는 오른쪽으로 [SearchButtons.RESULT_END_INSET_DP]만큼 비워, 연락처의 전화·문자·카톡 버튼이
 *    세로 버튼 줄과 겹치지 않습니다. 연락처를 뺀 결과의 오른쪽 바로가기 아이콘은 없앴습니다(행 전체 탭).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchRoute(
    initialQuery: String,
    resumeTick: Int,
    clearTick: Int = 0,
    incomingQuery: String = "",
    incomingQueryTick: Int = 0,
    onSettings: () -> Unit,
    onClose: () -> Unit,
    onShowKeyboard: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember(context) { SearchDatabase.get(context) }
    val engine = remember(database) { SearchEngine(database) }
    val focusRequester = remember { FocusRequester() }

    // v1.2.5: 프로세스가 살아 있든(화면만 다시 열림) 아니든 항상 빈 검색창으로 시작하도록
    // rememberSaveable 대신 remember 를 씁니다(프로세스 재생성 때 이전 검색어가 되살아나지 않게).
    var query by remember { mutableStateOf(initialQuery) }
    var outcome by remember { mutableStateOf<SearchOutcome?>(null) }
    var totalIndexed by remember { mutableIntStateOf(0) }
    var readyTick by remember { mutableIntStateOf(0) }
    var sheetKind by remember { mutableStateOf<String?>(null) }

    // v1.2.1: 설정에서 켜 둔 검색 버튼만 그립니다. 설정 화면에서 돌아오면 다시 읽습니다.
    var settings by remember { mutableStateOf(AppSettings()) }
    // v1.2.2: 활성 버튼이 접힘 기준을 넘을 때 `···`로 나머지를 펼쳤는지(v1.2.3: 10개 초과).
    var buttonsExpanded by rememberSaveable { mutableStateOf(false) }

    fun refreshIndexInfo() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { database.counts() }
            totalIndexed = loaded.values.sum()
        }
    }

    fun openHit(hit: Hit) {
        scope.launch {
            withContext(Dispatchers.IO) { database.noteUsed(hit.kind, hit.sourceKey) }
        }
        when (hit.kind) {
            Kind.NOTION, Kind.DRIVE, Kind.BOOKMARK -> Openers.url(context, hit.ref)
            Kind.APP -> Openers.app(context, hit.ref)
            Kind.FILE -> Openers.file(context, hit.ref, hit.extra, hit.title)
            // v1.1.3: 연락처 카드를 누르면 전화앱이 아니라 연락처 앱의 상세 화면을 엽니다.
            Kind.CONTACT -> Openers.contact(context, hit.sourceKey, hit.ref)
            Kind.CALL, Kind.SMS -> Openers.dial(context, hit.ref)
            else -> Unit
        }
    }

    fun callHit(hit: Hit) {
        scope.launch {
            withContext(Dispatchers.IO) { database.noteUsed(hit.kind, hit.sourceKey) }
        }
        Openers.dial(context, hit.ref)
    }

    fun smsHit(hit: Hit) {
        scope.launch {
            withContext(Dispatchers.IO) { database.noteUsed(hit.kind, hit.sourceKey) }
        }
        Openers.sms(context, hit.ref)
    }

    /**
     * 카톡 버튼. 연락처에 카톡 연동이 있으면 채팅방을 바로 열고,
     * 없으면 이름을 복사한 뒤 카카오톡을 실행합니다(Openers가 판단).
     */
    fun kakaoHit(hit: Hit) {
        scope.launch {
            withContext(Dispatchers.IO) { database.noteUsed(hit.kind, hit.sourceKey) }
        }
        Openers.kakao(context, hit.title, hit.ref, hit.extra)
    }

    LaunchedEffect(resumeTick) {
        // 설정을 바꾸고 돌아왔을 때 버튼 바가 바로 따라 바뀌도록 매번 읽습니다.
        settings = Prefs.settings(context)
        refreshIndexInfo()
    }

    LaunchedEffect(Unit) {
        delay(160)
        focusRequester.requestFocus()
        onShowKeyboard()
    }

    // v1.2.5: 백그라운드/다른 앱에서 돌아올 때마다 검색어를 비우고 키보드를 바로 올립니다.
    // 색인·프로세스는 그대로라 다시 여는 속도는 v1.2.4와 같습니다.
    LaunchedEffect(clearTick) {
        if (clearTick == 0) return@LaunchedEffect
        query = ""
        outcome = null
        sheetKind = null
        delay(40)
        focusRequester.requestFocus()
        onShowKeyboard()
    }

    // v1.2.5: 이미 떠 있는 상태에서 딥링크·검색 인텐트로 검색어가 들어오면 그 검색어로 시작합니다.
    LaunchedEffect(incomingQueryTick) {
        if (incomingQueryTick == 0) return@LaunchedEffect
        query = incomingQuery
        if (incomingQuery.isBlank()) {
            outcome = null
        }
        delay(30)
        focusRequester.requestFocus()
        onShowKeyboard()
    }

    // 앱이 뜬 직후 백그라운드로 색인을 메모리에 올립니다. 끝나면 한 번 더 검색을 겁니다.
    LaunchedEffect(Unit) {
        engine.preload()
        // v1.1.2: 이전 버전 색인에는 연락처 카톡 연동 URI가 없어, 처음 한 번만 기기 색인을 다시 돌립니다.
        if (SyncEngine.ensureKakaoLinks(context)) engine.preload()
        // v1.1.5: 이전 색인에는 번호 없는 연락처 · 이메일 · 메모가 없어, 처음 한 번만 다시 돌립니다.
        if (SyncEngine.ensureFullContacts(context)) engine.preload()
        // v1.1.5: 앱 색인이 없으면 처음 한 번 설치 앱을 색인합니다.
        if (SyncEngine.ensureApps(context)) engine.preload()
        refreshIndexInfo()
        readyTick++
    }

    LaunchedEffect(query, readyTick) {
        if (query.isBlank()) {
            outcome = null
            return@LaunchedEffect
        }
        delay(12)
        outcome = engine.search(query)
    }

    // v1.2.3: 설정에서 켠 고정 버튼(구글·지도·증권·쇼핑·여울·솔이)과 감지된 앱 버튼을 한 줄로 모읍니다.
    fun buildRailSpecs(): List<SearchButtonSpec> {
        val fixed = SearchButtons.active(
            google = settings.googleBarEnabled,
            map = settings.mapBarEnabled,
            stock = settings.stockBarEnabled,
            shop = settings.shopBarEnabled,
            law = settings.lawBarEnabled,
            pickle = settings.pickleBarEnabled,
            secureFolder = settings.secureFolderBarEnabled
        )
        val ids = SearchButtons.order(
            SearchButtons.rail(fixed, settings.searchApps.map { it.packageName }),
            settings.buttonOrder
        )
        return ids.mapNotNull { id ->
            // v1.2.4: 설정에서 넣은 빈 공간 — 아이콘 사이를 띄우는 자리입니다.
            if (SearchButtons.isSpacer(id)) {
                return@mapNotNull SearchButtonSpec(id, "빈 공간", TextSub, spacer = true)
            }
            when (id) {
                // 구글은 앱 포인트 색(#D84315), 네이버 계열은 네이버 초록(#03C75A) — 배경 없이 선과 아이콘에만 색을 넣습니다.
                SearchButtons.GOOGLE -> SearchButtonSpec(
                    id, "구글 검색", AccentColor, R.drawable.ic_google
                ) { Openers.googleSearch(context, query) }
                SearchButtons.MAP -> SearchButtonSpec(
                    id, "네이버 지도 검색", NaverGreen, R.drawable.ic_naver_map
                ) { Openers.naverMap(context, query) }
                SearchButtons.STOCK -> SearchButtonSpec(
                    id, "네이버 증권 검색", NaverGreen, R.drawable.ic_naver_stock
                ) { Openers.naverStock(context, query) }
                SearchButtons.SHOP -> SearchButtonSpec(
                    id, "네이버 쇼핑 검색", NaverGreen, R.drawable.ic_naver_shop
                ) { Openers.naverShop(context, query) }
                // v1.2.4: 국가법령정보(law.go.kr) — 인디고 #5C6BC0 에 '법' 글자.
                SearchButtons.LAW -> SearchButtonSpec(
                    id, "국가법령정보 검색", LawIndigo, letter = "법"
                ) { Openers.lawGoKr(context, query) }
                // v1.2.3: 여울(메인 Pickle) · 솔이(보안폴더) — 아이콘 대신 글자로 구분합니다.
                SearchButtons.PICKLE -> SearchButtonSpec(
                    id, "여울(Pickle) 열기", YeoulCyan, letter = "여"
                ) { Openers.yeoul(context, query) }
                SearchButtons.SECURE_FOLDER -> SearchButtonSpec(
                    id, "솔이(보안폴더) 열기", SoliPurple, letter = "솔"
                ) { Openers.soli(context, query) }
                else -> {
                    val packageName = SearchButtons.packageOf(id) ?: return@mapNotNull null
                    val app = settings.searchApps.firstOrNull { it.packageName == packageName }
                        ?: return@mapNotNull null
                    SearchButtonSpec(
                        id,
                        app.label + " 검색",
                        AppLinkBlue,
                        letter = SearchableAppScanner.initial(app.label)
                    ) { Openers.openSearchApp(context, app, query) }
                }
            }
        }
    }
    val railSpecs = buildRailSpecs()
    val railInsetDp = buttonRailHeightDp(railSpecs, buttonsExpanded)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgColor)
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val current = outcome
            when {
                query.isBlank() -> Unit
                current == null -> {
                    Text(
                        text = "검색 중",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSub,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 18.dp)
                    )
                }
                else -> ResultList(
                    modifier = Modifier.fillMaxSize(),
                    outcome = current,
                    // v1.2.2: 세로 버튼 줄에 마지막 결과 카드가 가리지 않도록 그 높이만큼 아래 여백을 둡니다.
                    bottomInset = railInsetDp,
                    // v1.2.5: 연락처 전화·문자·카톡 버튼이 세로 버튼 줄과 겹치지 않게 오른쪽을 비웁니다.
                    endInsetDp = if (railSpecs.isEmpty()) 12 else SearchButtons.RESULT_END_INSET_DP,
                    onOpen = { openHit(it) },
                    onCall = { callHit(it) },
                    onSms = { smsHit(it) },
                    onKakao = { kakaoHit(it) },
                    onSeeAll = { sheetKind = it }
                )
            }

            // v1.2.2: 검색창 바로 위 오른쪽 끝에 뜨는 세로 버튼 줄(결과 목록 위에 겹쳐 목록 높이를 줄이지 않음).
            if (railSpecs.isNotEmpty()) {
                SearchButtonRail(
                    specs = railSpecs,
                    expanded = buttonsExpanded,
                    onToggle = { buttonsExpanded = !buttonsExpanded },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 8.dp)
                )
            }
        }

        if (query.isNotBlank()) {
            StatusLine(
                engine = outcome?.engine ?: "메모리",
                elapsedMs = outcome?.elapsedMs ?: 0L,
                totalIndexed = totalIndexed
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 2.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SearchField(
                value = query,
                onValueChange = { query = it },
                focusRequester = focusRequester,
                onSubmit = { onShowKeyboard() },
                modifier = Modifier.weight(1f)
            )
            IconAction(R.drawable.ic_settings, "설정", onSettings, tint = TextSub, boxSize = 34, iconSize = 17)
            IconAction(R.drawable.ic_close, "닫기", onClose, tint = TextSub, boxSize = 34, iconSize = 17)
        }
    }

    val selectedKind = sheetKind
    if (selectedKind != null) {
        val all = outcome?.full?.get(selectedKind).orEmpty()
        // v1.1.5: 전체 보기는 검색 점수 대신 이름순(가나다·ABC)으로 보여 줍니다.
        val sorted = remember(selectedKind, all) { HitSort.byName(all) }
        AllResultsSheet(
            kind = selectedKind,
            hits = sorted,
            onDismiss = { sheetKind = null },
            onOpen = { openHit(it) },
            onCall = { callHit(it) },
            onSms = { smsHit(it) },
            onKakao = { kakaoHit(it) }
        )
    }
}

/**
 * 검색창 바로 위 오른쪽 끝의 **세로 버튼 줄** (v1.2.2, v1.2.3에서 10개까지 확장).
 *
 * 설정에서 켠 버튼만 `구글 → 지도 → 증권 → 쇼핑 → 여울 → 솔이 → 감지된 앱` 순서로 위에서 아래로 쌓입니다.
 * 모든 버튼이 **배경 없이 1.5dp 원형 외곽선 + 같은 색 아이콘(또는 글자)** 이라, 검색어가 비어 있어도
 * 색·모양·클릭 여부가 바뀌지 않습니다(빈 검색어로 누르면 Openers 가 “검색어가 없습니다” 안내만 띄웁니다).
 * 10개 이하면 전부 보이고, 10개를 넘으면 위 [SearchButtons.COLLAPSED_VISIBLE]개 아래에 `···` 버튼이 붙습니다.
 * 버튼을 34dp · 간격 6dp 로 조밀하게 쌓고, 화면이 작아 다 들어가지 않으면 레일 안에서 위아래로 스크롤됩니다.
 */
@Composable
private fun SearchButtonRail(
    specs: List<SearchButtonSpec>,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (specs.isEmpty()) return

    val shown = SearchButtons.visibleCount(specs.size, expanded)
    val scroll = rememberScrollState()
    // 화면에 다 들어가지 않을 때는 검색창에 가까운(아래) 버튼이 먼저 보이도록 맨 아래로 내려 둡니다.
    LaunchedEffect(specs.size, expanded) {
        if (scroll.maxValue > 0) scroll.scrollTo(scroll.maxValue)
    }
    Column(
        modifier = modifier
            .padding(end = RAIL_END_DP.dp)
            .verticalScroll(scroll),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(RAIL_GAP_DP.dp)
    ) {
        specs.take(shown).forEach { spec ->
            if (spec.spacer) {
                // v1.2.4: 설정에서 넣은 빈 공간 — 버튼 그룹 사이를 띄웁니다.
                Spacer(Modifier.height(SPACER_HEIGHT_DP.dp))
            } else {
                CircleLineButton(
                    label = spec.label,
                    color = spec.color,
                    iconRes = spec.iconRes,
                    letter = spec.letter,
                    onClick = spec.onClick
                )
            }
        }
        if (SearchButtons.showsMore(specs.size)) {
            val hidden = SearchButtons.hiddenCount(specs.size, expanded)
            CircleLineButton(
                label = if (expanded) "버튼 접기" else "$hidden 개 더 보기",
                color = TextSub,
                dots = true,
                onClick = onToggle
            )
        }
    }
}

/** 세로 버튼 하나의 아이콘·글자·색·동작. 새 버튼을 붙일 때는 [SearchButtons.ALL]에 id를 넣고 여기에 한 줄을 더합니다. */
private class SearchButtonSpec(
    val id: String,
    val label: String,
    val color: Color,
    val iconRes: Int? = null,
    val letter: String? = null,
    /** v1.2.4: 버튼 대신 빈 공간을 그리는 자리. */
    val spacer: Boolean = false,
    val onClick: () -> Unit = {}
)

/** 버튼 지름 · 간격 · 오른쪽 여백(v1.2.3: 10개까지 들어가게 34dp · 6dp). 화면 폭 계산은 [SearchButtons]와 같은 값을 씁니다. */
private const val BUTTON_SIZE_DP = SearchButtons.RAIL_BUTTON_SIZE_DP
private const val RAIL_GAP_DP = 6
private const val RAIL_END_DP = SearchButtons.RAIL_END_DP

/** v1.2.4: 설정에서 넣은 빈 공간 하나의 높이. */
private const val SPACER_HEIGHT_DP = 22

/**
 * 레일이 차지하는 세로 높이(dp). 결과 목록 아래 여백을 이 값만큼 둡니다.
 * v1.2.3: 버튼이 10개까지 늘어도 목록을 밀어내지 않도록 여백은 [RAIL_MAX_INSET_DP]까지만 둡니다.
 */
private const val RAIL_MAX_INSET_DP = 120

private fun buttonRailHeightDp(specs: List<SearchButtonSpec>, expanded: Boolean): Int {
    val shown = specs.take(SearchButtons.visibleCount(specs.size, expanded))
    if (shown.isEmpty()) return 0
    var total = 0
    shown.forEach { spec -> total += if (spec.spacer) SPACER_HEIGHT_DP else BUTTON_SIZE_DP }
    total += (shown.size - 1) * RAIL_GAP_DP
    if (SearchButtons.showsMore(specs.size)) total += RAIL_GAP_DP + BUTTON_SIZE_DP
    return total.coerceAtMost(RAIL_MAX_INSET_DP)
}

@Composable
internal fun ResultList(
    modifier: Modifier = Modifier,
    outcome: SearchOutcome,
    bottomInset: Int = 0,
    endInsetDp: Int = 12,
    onOpen: (Hit) -> Unit,
    onCall: (Hit) -> Unit,
    onSms: (Hit) -> Unit,
    onKakao: (Hit) -> Unit,
    onSeeAll: (String) -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(start = 12.dp, end = endInsetDp.dp, top = 8.dp, bottom = 6.dp + bottomInset.dp)
    ) {
        if (outcome.sections.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "결과 없음",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextMain
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "다른 낱말로 찾아보거나, 설정에서 색인을 새로 고쳐 보세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                }
            }
        }

        // v1.2.1: 기기 색인 섹션만 그립니다(네이버 목록 섹션은 버튼으로 바뀌어 없어졌습니다).
        // v1.2.6: 1번째 섹션은 구분선 없이, 2번째 섹션부터 소제목 위에 구분선을 그립니다.
        // v1.2.7: 첫 번째 섹션을 포함한 모든 섹션 머리글에 전체 너비 구분선을 그립니다.
        outcome.sections.forEach { section ->
            item(key = "header-" + section.kind) {
                SectionHeader(
                    title = section.title,
                    total = section.total,
                    kind = section.kind,
                    showTopLine = true
                )
            }
            items(items = section.hits, key = { hit -> section.kind + "-" + hit.id }) { hit ->
                val phoneActions = canDial(hit)
                val kakaoAction = supportsKakao(hit.kind)
                HitCard(
                    hit = hit,
                    onClick = { onOpen(hit) },
                    onCall = if (phoneActions) ({ onCall(hit) }) else null,
                    onSms = if (phoneActions) ({ onSms(hit) }) else null,
                    onKakao = if (kakaoAction) ({ onKakao(hit) }) else null
                )
            }
            if (section.total > section.hits.size) {
                item(key = "more-" + section.kind) {
                    SeeAllPill(
                        label = "전체 보기 (${Formatters.count(section.total)}건)"
                    ) { onSeeAll(section.kind) }
                }
            }
        }
    }
}

@Composable
private fun StatusLine(engine: String, elapsedMs: Long, totalIndexed: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "$engine · ${elapsedMs}ms · 색인 ${Formatters.count(totalIndexed)}건",
            style = MaterialTheme.typography.labelSmall,
            color = TextSub
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllResultsSheet(
    kind: String,
    hits: List<Hit>,
    onDismiss: () -> Unit,
    onOpen: (Hit) -> Unit,
    onCall: (Hit) -> Unit,
    onSms: (Hit) -> Unit,
    onKakao: (Hit) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CardColor,
        contentColor = TextMain,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(top = 16.dp, bottom = 8.dp)
        ) {
            Text(
                text = Kind.label(kind) + " 전체 " + Formatters.count(hits.size) + "건 · 이름순",
                style = MaterialTheme.typography.titleMedium,
                color = AccentColor
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(items = hits, key = { hit -> "sheet-" + hit.id }) { hit ->
                    val phoneActions = canDial(hit)
                    val kakaoAction = supportsKakao(hit.kind)
                    HitCard(
                        hit = hit,
                        onClick = { onOpen(hit) },
                        onCall = if (phoneActions) ({ onCall(hit) }) else null,
                        onSms = if (phoneActions) ({ onSms(hit) }) else null,
                        onKakao = if (kakaoAction) ({ onKakao(hit) }) else null
                    )
                }
            }
        }
    }
}

private fun supportsPhoneActions(kind: String): Boolean =
    kind == Kind.CONTACT || kind == Kind.CALL || kind == Kind.SMS || kind == Kind.PHONE_SECTION

/**
 * 전화 · 문자 버튼을 달 수 있는 항목인가.
 * v1.1.5: 번호(`ref`)가 없는 연락처(이메일·메모만 있는 연락처)는 버튼을 숨깁니다.
 */
private fun canDial(hit: Hit): Boolean = supportsPhoneActions(hit.kind) && hit.ref.isNotBlank()

/** 카톡 버튼은 연락처 항목에만 달립니다(통화기록·문자는 번호만 있어 친구를 특정할 수 없음). */
private fun supportsKakao(kind: String): Boolean = kind == Kind.CONTACT
