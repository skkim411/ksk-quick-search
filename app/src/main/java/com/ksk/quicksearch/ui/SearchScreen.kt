package com.ksk.quicksearch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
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
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.data.HitSort
import com.ksk.quicksearch.data.SearchDatabase
import com.ksk.quicksearch.search.SearchEngine
import com.ksk.quicksearch.search.SearchOutcome
import com.ksk.quicksearch.sync.SyncEngine
import com.ksk.quicksearch.ui.theme.AccentColor
import com.ksk.quicksearch.ui.theme.BgColor
import com.ksk.quicksearch.ui.theme.CardColor
import com.ksk.quicksearch.ui.theme.GoogleBlue
import com.ksk.quicksearch.ui.theme.NaverGreen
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
 *  - 검색어 바로 위에 **검색 버튼 바**(구글 · 지도 · 증권 · 쇼핑)를 우측 정렬로 둡니다.
 *    엄지로 누르기 쉬운 자리이고, 검색어가 비어 있으면 흐리게 두어 눌리지 않습니다(v1.2.1).
 *  - 검색어가 비어 있을 때는 결과를 그리지 않습니다(색인 현황·최근 검색 없음).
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

    // v1.2.1: 설정에서 켜 둔 검색 버튼만 그립니다. 설정 화면에서 돌아오면 다시 읽습니다.
    var settings by remember { mutableStateOf(AppSettings()) }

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

        // v1.2.1: 검색창 바로 위 줄, 우측 정렬 버튼 바(엄지손가락 자리).
        SearchButtonBar(
            settings = settings,
            onGoogle = { Openers.googleSearch(context, query) },
            onMap = { Openers.naverMap(context, query) },
            onStock = { Openers.naverStock(context, query) },
            onShop = { Openers.naverShop(context, query) }
        )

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
 * 검색창 바로 위의 한 줄 버튼 바 (v1.2.1).
 *
 * 설정에서 켠 버튼만, `구글 · 지도 · 증권 · 쇼핑` 순서로 **오른쪽부터** 붙습니다.
 * 네 버튼 모두 처음부터 끝까지 같은 모양과 고정 색(구글 파랑 · 네이버 초록)으로 그립니다.
 * 검색어가 비어 있을 때 누르면 Openers 가 “검색어가 없습니다” 안내만 띄웁니다.
 */
@Composable
private fun SearchButtonBar(
    settings: AppSettings,
    onGoogle: () -> Unit,
    onMap: () -> Unit,
    onStock: () -> Unit,
    onShop: () -> Unit
) {
    val buttons = ArrayList<Triple<String, Color, () -> Unit>>(4)
    if (settings.googleBarEnabled) buttons.add(Triple("구글", GoogleBlue, onGoogle))
    if (settings.mapBarEnabled) buttons.add(Triple("지도", NaverGreen, onMap))
    if (settings.stockBarEnabled) buttons.add(Triple("증권", NaverGreen, onStock))
    if (settings.shopBarEnabled) buttons.add(Triple("쇼핑", NaverGreen, onShop))
    if (buttons.isEmpty()) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically
    ) {
        buttons.forEach { entry ->
            SearchBarPill(label = entry.first, background = entry.second, onClick = entry.third)
        }
    }
}

@Composable
private fun SearchBarPill(label: String, background: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
        )
    }
}

@Composable
private fun ResultList(
    modifier: Modifier = Modifier,
    outcome: SearchOutcome,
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
