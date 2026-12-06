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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ksk.quicksearch.R
import com.ksk.quicksearch.core.Formatters
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.Openers
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.data.HitSort
import com.ksk.quicksearch.data.SearchDatabase
import com.ksk.quicksearch.data.Section
import com.ksk.quicksearch.naver.NaverRemote
import com.ksk.quicksearch.search.SearchEngine
import com.ksk.quicksearch.search.SearchOutcome
import com.ksk.quicksearch.sync.SyncEngine
import com.ksk.quicksearch.ui.theme.AccentColor
import com.ksk.quicksearch.ui.theme.BgColor
import com.ksk.quicksearch.ui.theme.CardColor
import com.ksk.quicksearch.ui.theme.TextMain
import com.ksk.quicksearch.ui.theme.TextSub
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
 *  - 검색어가 비어 있을 때는 아무것도 그리지 않습니다(색인 현황·최근 검색 없음).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchRoute(
    initialQuery: String,
    resumeTick: Int,
    onSettings: () -> Unit,
    onClose: () -> Unit,
    onShowKeyboard: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember(context) { SearchDatabase.get(context) }
    val engine = remember(database) { SearchEngine(database) }
    val focusRequester = remember { FocusRequester() }

    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var outcome by remember { mutableStateOf<SearchOutcome?>(null) }
    var totalIndexed by remember { mutableIntStateOf(0) }
    var readyTick by remember { mutableIntStateOf(0) }
    var sheetKind by remember { mutableStateOf<String?>(null) }

    // v1.2.0: 네이버 외부 검색 결과(입력을 멈춘 1.5초 뒤에 채워집니다).
    var remoteSections by remember { mutableStateOf<List<Section>>(emptyList()) }
    var remoteNotes by remember { mutableStateOf<List<String>>(emptyList()) }
    var remoteLoading by remember { mutableStateOf(false) }

    fun refreshIndexInfo() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { database.counts() }
            totalIndexed = loaded.values.sum()
        }
    }

    fun openHit(hit: Hit) {
        // 네이버 결과는 기기 색인이 아니므로 사용 기록을 남기지 않습니다.
        if (!Kind.isRemote(hit.kind)) {
            scope.launch {
                withContext(Dispatchers.IO) { database.noteUsed(hit.kind, hit.sourceKey) }
            }
        }
        when (hit.kind) {
            Kind.NOTION, Kind.DRIVE, Kind.BOOKMARK -> Openers.url(context, hit.ref)
            Kind.APP -> Openers.app(context, hit.ref)
            Kind.FILE -> Openers.file(context, hit.ref, hit.extra, hit.title)
            // v1.1.3: 연락처 카드를 누르면 전화앱이 아니라 연락처 앱의 상세 화면을 엽니다.
            Kind.CONTACT -> Openers.contact(context, hit.sourceKey, hit.ref)
            Kind.CALL, Kind.SMS -> Openers.dial(context, hit.ref)
            // v1.2.0: 네이버 지도는 장소 이름으로 지도 앱 검색, 증권·쇼핑은 네이버 앱 안 브라우저로.
            Kind.NAVER_MAP -> Openers.naverMap(context, hit.extra.ifBlank { hit.title })
            Kind.NAVER_STOCK, Kind.NAVER_SHOP -> Openers.naverApp(context, hit.ref)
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

    LaunchedEffect(resumeTick) { refreshIndexInfo() }

    LaunchedEffect(Unit) {
        delay(160)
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

    // v1.2.0: 입력을 멈추고 1.5초가 지나면 네이버 지도·증권·쇼핑을 백그라운드로 부릅니다.
    // 키를 칠 때마다 이 효과가 취소되므로, 타자가 끝난 검색어에만 요청이 나갑니다.
    LaunchedEffect(query) {
        remoteSections = emptyList()
        remoteNotes = emptyList()
        if (query.isBlank()) {
            remoteLoading = false
            return@LaunchedEffect
        }
        remoteLoading = true
        delay(NaverRemote.DEBOUNCE_MS)
        val loaded = NaverRemote.search(context, query)
        if (query.isNotBlank()) {
            remoteSections = loaded.sections
            remoteNotes = loaded.notes
        }
        remoteLoading = false
    }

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
                    remoteSections = remoteSections,
                    remoteLoading = remoteLoading,
                    remoteNotes = remoteNotes,
                    onOpen = { openHit(it) },
                    onCall = { callHit(it) },
                    onSms = { smsHit(it) },
                    onKakao = { kakaoHit(it) },
                    onSeeAll = { sheetKind = it }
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
                .padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SearchField(
                value = query,
                onValueChange = { query = it },
                focusRequester = focusRequester,
                onSubmit = { onShowKeyboard() },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(2.dp))
            GoogleSearchButton(
                query = query,
                onClick = { Openers.googleSearch(context, query) }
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

@Composable
private fun ResultList(
    modifier: Modifier = Modifier,
    outcome: SearchOutcome,
    remoteSections: List<Section> = emptyList(),
    remoteLoading: Boolean = false,
    remoteNotes: List<String> = emptyList(),
    onOpen: (Hit) -> Unit,
    onCall: (Hit) -> Unit,
    onSms: (Hit) -> Unit,
    onKakao: (Hit) -> Unit,
    onSeeAll: (String) -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)
    ) {
        if (outcome.sections.isEmpty() && remoteSections.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (remoteLoading) "네이버에서도 찾는 중" else "결과 없음",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextMain
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (remoteLoading) {
                            "기기 색인에 없어 네이버 지도·증권·쇼핑을 확인하고 있습니다."
                        } else {
                            "다른 낱말로 찾아보거나, 설정에서 색인을 새로 고쳐 보세요."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub
                    )
                }
            }
        }

        // 기기 색인 섹션 → (그 아래) 네이버 지도 → 증권 → 쇼핑
        outcome.sections.forEach { section ->
            item(key = "header-" + section.kind) {
                SectionHeader(section.title, section.total, section.kind)
            }
            items(items = section.hits, key = { hit -> section.kind + "-" + hit.id }) { hit ->
                val phoneActions = canDial(hit)
                val kakaoAction = supportsKakao(hit.kind)
                HitCard(
                    hit = hit,
                    onClick = { onOpen(hit) },
                    onCall = if (phoneActions) ({ onCall(hit) }) else null,
                    onSms = if (phoneActions) ({ onSms(hit) }) else null,
                    onKakao = if (kakaoAction) ({ onKakao(hit) }) else null,
                    // v1.1.5: 번호가 없는 연락처는 전화·문자 버튼 없이 "열기"(연락처 상세)만 노출합니다.
                    showOpenIcon = !phoneActions
                )
            }
            if (section.total > section.hits.size) {
                item(key = "more-" + section.kind) {
                    SeeAllPill(
                        label = "전체 보기 (${Formatters.count(section.total)}건)",
                        accent = section.kind == Kind.NOTION
                    ) { onSeeAll(section.kind) }
                }
            }
        }

        // v1.2.0: 네이버 지도 → 증권 → 쇼핑 (결과가 있는 섹션만 들어옵니다)
        remoteSections.forEach { section ->
            item(key = "header-" + section.kind) {
                SectionHeader(section.title, section.total, section.kind)
            }
            items(items = section.hits, key = { hit -> section.kind + "-" + hit.id }) { hit ->
                HitCard(
                    hit = hit,
                    onClick = { onOpen(hit) }
                )
            }
        }

        if (remoteLoading) {
            item(key = "remote-loading") {
                Text(
                    "네이버 검색 중…",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSub,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    textAlign = TextAlign.Center
                )
            }
        } else if (remoteSections.isEmpty() && remoteNotes.isNotEmpty()) {
            item(key = "remote-note") {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    remoteNotes.forEach { note ->
                        Text(
                            note,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSub
                        )
                    }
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
                verticalArrangement = Arrangement.spacedBy(6.dp),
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
                        onKakao = if (kakaoAction) ({ onKakao(hit) }) else null,
                        showOpenIcon = !phoneActions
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
