package com.ksk.quicksearch.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.ksk.quicksearch.core.Formatters
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.Openers
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.data.SearchDatabase
import com.ksk.quicksearch.data.SyncResult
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
    var recent by remember { mutableStateOf<List<Hit>>(emptyList()) }
    var counts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var engineName by remember { mutableStateOf("FTS5") }
    var syncMessage by remember { mutableStateOf("") }
    var busyKind by remember { mutableStateOf<String?>(null) }
    var sheetKind by remember { mutableStateOf<String?>(null) }

    val totalIndexed = counts.values.sum()

    fun refreshIndexInfo() {
        scope.launch {
            val loadedRecent = withContext(Dispatchers.IO) { database.recent(8) }
            val loadedCounts = withContext(Dispatchers.IO) { database.counts() }
            val loadedEngine = withContext(Dispatchers.IO) { database.engine() }
            recent = loadedRecent
            counts = loadedCounts
            engineName = loadedEngine.uppercase()
        }
    }

    fun runSync(kind: String) {
        if (busyKind != null) return
        val label = if (kind == "cloud") "노션·드라이브" else Kind.label(kind)
        busyKind = kind
        syncMessage = label + " 색인 중…"
        scope.launch {
            val result: SyncResult = when (kind) {
                Kind.DEVICE -> SyncEngine.runDevice(context)
                Kind.FILE -> SyncEngine.runFiles(context)
                else -> {
                    val notion = SyncEngine.runNotion(context)
                    val drive = SyncEngine.runDrive(context)
                    if (notion.ok || drive.ok) {
                        SyncResult(
                            Kind.NOTION, true, notion.count + drive.count,
                            notion.message + " / " + drive.message
                        )
                    } else {
                        notion
                    }
                }
            }
            syncMessage = if (result.ok) result.message else "실패 · " + result.message
            busyKind = null
            refreshIndexInfo()
        }
    }

    fun openHit(hit: Hit) {
        scope.launch {
            withContext(Dispatchers.IO) { database.noteUsed(hit.kind, hit.sourceKey) }
        }
        when (hit.kind) {
            Kind.NOTION, Kind.DRIVE -> Openers.url(context, hit.ref)
            Kind.FILE -> Openers.file(context, hit.ref, hit.extra, hit.title)
            Kind.CONTACT, Kind.CALL, Kind.SMS -> Openers.dial(context, hit.ref)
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

    LaunchedEffect(resumeTick) { refreshIndexInfo() }

    LaunchedEffect(Unit) {
        delay(160)
        focusRequester.requestFocus()
        onShowKeyboard()
    }

    LaunchedEffect(query) {
        if (query.isBlank()) {
            outcome = null
            return@LaunchedEffect
        }
        delay(15)
        outcome = withContext(Dispatchers.IO) { engine.search(query) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgColor.copy(alpha = 0.96f))
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(
                value = query,
                onValueChange = { query = it },
                focusRequester = focusRequester,
                onSubmit = { onShowKeyboard() },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            IconAction(R.drawable.ic_settings, "설정", onSettings, tint = TextSub, boxSize = 40)
            IconAction(R.drawable.ic_close, "닫기", onClose, tint = TextSub, boxSize = 40)
        }

        if (query.isBlank()) {
            EmptyState(
                modifier = Modifier.weight(1f),
                recent = recent,
                counts = counts,
                syncMessage = syncMessage,
                busy = busyKind != null,
                onSync = { runSync(it) },
                onOpen = { openHit(it) },
                onCall = { callHit(it) },
                onSms = { smsHit(it) }
            )
        } else {
            val current = outcome
            if (current == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Text(
                        "검색 중 · ${Formatters.count(totalIndexed)}건 색인",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSub,
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
            } else {
                ResultList(
                    modifier = Modifier.weight(1f),
                    outcome = current,
                    onOpen = { openHit(it) },
                    onCall = { callHit(it) },
                    onSms = { smsHit(it) },
                    onSeeAll = { sheetKind = it }
                )
            }
        }

        StatusLine(
            engine = engineName,
            elapsedMs = outcome?.elapsedMs ?: 0L,
            totalIndexed = totalIndexed,
            query = query
        )
    }

    val selectedKind = sheetKind
    if (selectedKind != null) {
        val all = outcome?.full?.get(selectedKind).orEmpty()
        AllResultsSheet(
            kind = selectedKind,
            hits = all,
            onDismiss = { sheetKind = null },
            onOpen = { openHit(it) },
            onCall = { callHit(it) },
            onSms = { smsHit(it) }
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
    onSeeAll: (String) -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        if (outcome.sections.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 40.dp),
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

        outcome.sections.forEach { section ->
            item(key = "header-" + section.kind) {
                SectionHeader(section.title, section.total)
            }
            items(items = section.hits, key = { hit -> section.kind + "-" + hit.id }) { hit ->
                val phoneActions = supportsPhoneActions(hit.kind)
                HitCard(
                    hit = hit,
                    onClick = { onOpen(hit) },
                    onCall = if (phoneActions) ({ onCall(hit) }) else null,
                    onSms = if (phoneActions) ({ onSms(hit) }) else null,
                    showOpenIcon = !phoneActions
                )
            }
            if (section.total > section.hits.size) {
                item(key = "more-" + section.kind) {
                    Spacer(Modifier.height(2.dp))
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
private fun EmptyState(
    modifier: Modifier = Modifier,
    recent: List<Hit>,
    counts: Map<String, Int>,
    syncMessage: String,
    busy: Boolean,
    onSync: (String) -> Unit,
    onOpen: (Hit) -> Unit,
    onCall: (Hit) -> Unit,
    onSms: (Hit) -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(if (busy) "색인 중…" else "기기 색인") { onSync(Kind.DEVICE) }
                StatusChip("파일") { onSync(Kind.FILE) }
                StatusChip("노션·드라이브") { onSync("cloud") }
            }
        }
        if (syncMessage.isNotBlank()) {
            item {
                Text(
                    text = syncMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSub,
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 6.dp)) {
                IndexSummary("노션", counts[Kind.NOTION] ?: 0)
                IndexSummary("드라이브", counts[Kind.DRIVE] ?: 0)
                IndexSummary("파일", counts[Kind.FILE] ?: 0)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 2.dp)) {
                IndexSummary("연락처", counts[Kind.CONTACT] ?: 0)
                IndexSummary("문자", counts[Kind.SMS] ?: 0)
                IndexSummary("통화", counts[Kind.CALL] ?: 0)
            }
        }

        if (recent.isNotEmpty()) {
            item(key = "recent-header") { SectionHeader("최근 사용", recent.size) }
            items(items = recent, key = { hit -> "recent-" + hit.kind + "-" + hit.id }) { hit ->
                val phoneActions = supportsPhoneActions(hit.kind)
                HitCard(
                    hit = hit,
                    onClick = { onOpen(hit) },
                    onCall = if (phoneActions) ({ onCall(hit) }) else null,
                    onSms = if (phoneActions) ({ onSms(hit) }) else null,
                    showOpenIcon = !phoneActions
                )
            }
        } else {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                        .background(CardColor, MaterialTheme.shapes.large)
                        .padding(16.dp)
                ) {
                    Text("빠르게 시작하기", style = MaterialTheme.typography.titleMedium, color = AccentColor)
                    Spacer(Modifier.height(8.dp))
                    TipLine("위 칩을 눌러 기기·파일 색인을 먼저 채우세요.")
                    TipLine("노션·드라이브는 설정에서 토큰을 넣으면 동기화됩니다.")
                    TipLine("숫자를 입력하면 연락처·통화·문자를 먼저 찾습니다.")
                    TipLine("갤럭시 One Hand Operation+ 제스처에 이 앱을 연결하면 어디서든 0.1초 검색.")
                }
            }
        }
    }
}

@Composable
private fun IndexSummary(label: String, count: Int) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSub)
        Text(
            Formatters.count(count),
            style = MaterialTheme.typography.titleMedium,
            color = TextMain
        )
    }
}

@Composable
private fun TipLine(text: String) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Text("•", style = MaterialTheme.typography.bodySmall, color = AccentColor)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = TextSub)
    }
}

@Composable
private fun StatusLine(engine: String, elapsedMs: Long, totalIndexed: Int, query: String) {
    val text = if (query.isBlank()) {
        "$engine · 색인 ${Formatters.count(totalIndexed)}건"
    } else {
        "$engine · ${elapsedMs}ms · 색인 ${Formatters.count(totalIndexed)}건"
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp, top = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = TextSub)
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
    onSms: (Hit) -> Unit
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
                .padding(horizontal = 16.dp)
                .padding(top = 18.dp, bottom = 10.dp)
        ) {
            Text(
                text = Kind.label(kind) + " 전체 ${Formatters.count(hits.size)}건",
                style = MaterialTheme.typography.titleMedium,
                color = AccentColor
            )
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(items = hits, key = { hit -> "sheet-" + hit.id }) { hit ->
                    val phoneActions = supportsPhoneActions(hit.kind)
                    HitCard(
                        hit = hit,
                        onClick = { onOpen(hit) },
                        onCall = if (phoneActions) ({ onCall(hit) }) else null,
                        onSms = if (phoneActions) ({ onSms(hit) }) else null,
                        showOpenIcon = !phoneActions
                    )
                }
            }
        }
    }
}

private fun supportsPhoneActions(kind: String): Boolean =
    kind == Kind.CONTACT || kind == Kind.CALL || kind == Kind.SMS || kind == Kind.PHONE_SECTION
