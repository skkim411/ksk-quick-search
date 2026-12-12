package com.ksk.quicksearch.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ksk.quicksearch.R
import com.ksk.quicksearch.core.AppSettings
import com.ksk.quicksearch.core.Formatters
import com.ksk.quicksearch.core.GoogleTasks
import com.ksk.quicksearch.core.ImeHold
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.Openers
import com.ksk.quicksearch.core.PhoneDial
import com.ksk.quicksearch.core.RailAnchor
import com.ksk.quicksearch.core.Prefs
import com.ksk.quicksearch.core.SearchButtons
import com.ksk.quicksearch.core.RailFit
import com.ksk.quicksearch.core.SearchableAppScanner
import com.ksk.quicksearch.data.Hit
import com.ksk.quicksearch.data.HitSort
import com.ksk.quicksearch.data.SearchDatabase
import com.ksk.quicksearch.search.SearchEngine
import com.ksk.quicksearch.search.SearchOutcome
import com.ksk.quicksearch.net.GoogleTasksClient
import com.ksk.quicksearch.sync.SyncEngine
import com.ksk.quicksearch.ui.theme.AccentColor
import com.ksk.quicksearch.ui.theme.AppLinkBlue
import com.ksk.quicksearch.ui.theme.BgColor
import com.ksk.quicksearch.ui.theme.CardColor
import com.ksk.quicksearch.ui.theme.GoogleTasksBlue
import com.ksk.quicksearch.ui.theme.LawIndigo
import com.ksk.quicksearch.ui.theme.NaverGreen
import com.ksk.quicksearch.ui.theme.TextMain
import com.ksk.quicksearch.ui.theme.TextSub
import com.ksk.quicksearch.ui.theme.YeoulPink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 토스트 한 줄. 화면·설정 어디서든 같은 방식으로 띄웁니다. */
internal fun toastMessage(context: Context, message: String) {
    Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
}

/**
 * 검색 화면.
 *
 *  - 결과 목록은 위쪽을 가득 채우고, 검색창은 **맨 아래**에 붙습니다.
 *  - 키보드가 올라오면 ime 인셋만큼 화면이 줄어 검색창이 키보드 바로 위에 붙고,
 *    키보드가 내려가면 시스템 내비게이션 바 위(=화면 최하단)에 붙습니다.
 *  - 검색어 바로 위 **오른쪽 끝**에 **원형 버튼**(구글 · 지도 · 증권 · 쇼핑 · 법령 · 여울 · 솔이 · 감지된 앱)을 세로로 쌓습니다(v1.2.2).
 *    결과 목록 위에 떠 있어 목록 높이를 줄이지 않고, 엄지로 누르기 쉬운 자리입니다.
 *    v1.2.8: 버튼 안쪽에는 가능하면 **폰에 설치된 그 앱의 실제 아이콘**을 쓰고, 없으면 원형 라인 심볼로 그립니다.
 *    여울은 `ㅍ` 연분홍, 솔이는 `ㄹ` 하늘색 캐릭터입니다.
 *    v1.2.8: `···` 더보기를 없애고, 켜 둔 버튼과 빈 공간을 **항상 전부** 그립니다.
 *    자리(세로 높이)가 모자라면 [RailFit] 이 버튼·간격·아이콘·글자를 같은 비율로 줄여 다 들어가게 합니다(최대 36dp · 간격 7dp).
 *    v1.2.9: 여울·솔이는 **피클 앱 원본 아이콘**을 원형으로 잘라 연분홍·하늘색만 입혀 그리고(ColorFilter Modulate),
 *    피클 앱이 없는 환경에서만 `ㅍ`·`ㄹ` 캐릭터로 돌아갑니다.
 *    v1.2.10: 국가법령정보 버튼은 설치 앱 아이콘·저울 대신 **대한민국 정부 상징(태극)** 을 그립니다.
 *    v1.2.10: 아이콘은 [AppIconStore] 에 기억해 두었다가 첫 프레임부터 그대로 그려, 켜거나 돌아올 때
 *    글자·심볼 잔상이 번쩍였다가 아이콘으로 바뀌는 깜박임이 없습니다.
 *  - 검색어가 비어 있을 때는 결과를 그리지 않습니다(색인 현황·최근 검색 없음).
 *  - v1.2.5: 앱이 다시 앞으로 나올 때마다 검색어가 비고(keyboard 포함) 빈 검색창으로 시작합니다.
 *    결과 카드는 오른쪽으로 [SearchButtons.RESULT_END_INSET_DP]만큼 비워, 연락처의 전화·문자·카톡 버튼이
 *    세로 버튼 줄과 겹치지 않습니다. 연락처를 뺀 결과의 오른쪽 바로가기 아이콘은 없앴습니다(행 전체 탭).
 *  - v1.2.11: 앱을 켜거나 다시 앞으로 나올 때, 키보드가 올라오는 동안 아이콘 줄이 화면 맨 아래에서
 *    검색창 위까지 매 프레임 밀려 올라오며 깜빡이던 것을 없앴습니다. 마지막으로 확인한 키보드 높이를
 *    기억해 두고([Prefs.imeBottomPx] · [ImeHold]), 다 올라오기 전까지 그 높이만큼 아래를 미리 비워
 *    **첫 프레임부터 최종 자리**에 그립니다. 아이콘 크기·간격([RailFit])도 같은 고정 높이로 계산합니다.
 *  - v1.2.14(성국님 "그리고 아직도 깜빡임이 고쳐지지 않았어"): 고정을 푸는 조건과 범위를 고쳤습니다.
 *    ① 키보드가 **기억한 높이의 85% 이상**에 닿고 값이 조용해진 뒤에만 고정을 풉니다(180ms 만에
 *      중간 높이에서 풀려 아이콘 줄이 떨어졌다가 튀던 문제).
 *    ② 아래 비워 둘 여백을 **검색창까지 포함한 Column 전체**에 넣어, 키보드가 오르는 동안 화면의
 *      어떤 요소도 1px 움직이지 않습니다.
 *    ③ 첫 프레임 160ms 지연을 없애자마자 포커스·키보드를 요청합니다.
 *    ④ 여울·솔이 버튼은 피클 앱 아이콘 대신 **앱에 내장한 캐릭터 아이콘**([SearchButtons.builtInIcon])을 씁니다.
 *  - v1.2.16(성국님 선택 2번 — v1.2.13 방식으로 복원): v1.2.14~v1.2.15는 ②처럼 비우는 여백을 Column
 *    전체에 줘 검색창까지 미리 띄웠는데, 그게 오히려 키보드와 겹쳐 깜빡임을 다시 만들었습니다.
 *    이제 **검색창은 키보드를 그대로 따라 올라가고, 아이콘 줄만 최종 자리에 고정**됩니다.
 *  - v1.2.17(성국님 확정안 — 상단 기준 절대 Y좌표 고정): 키보드 높이를 따라가며 붙잡아 두는 방식을
 *    모두 없앴습니다. 아이콘 줄은 **화면 위에서 잰 절대 Y좌표**에 그립니다([RailAnchor]).
 *    처음 한 번은 화면 맨 위에 그린 뒤, 키보드가 열려 자리가 잡히면 그 자리를 저장만 하고,
 *    다음부터는 앱을 열자마자 첫 프레임부터 그 자리에 고정해 키보드·검색창과 완전히 무관하게 둡니다.
 *  - v1.2.18(성국님 지시 "검색창도 키보드가 펼쳐진 상태를 기준으로 위치해줘"): **검색창도** 첫 프레임부터
 *    키보드 위 최종 자리에 둡니다. 마지막으로 확인한 "키보드가 완전히 펼쳐진 높이"([Prefs.savedImePx])를
 *    화면 아래에 미리 비워 두고, 키보드가 그 높이의 85%까지 올라와 180ms 조용해지면
 *    붙잡아 두기를 풀어 실제 키보드를 따라가게 합니다. 앱을 켜거나 다시 앞으로 나올 때(
 *    [rememberReopenCleared])는 **그 자리에서 곧바로** 다시 붙잡습니다(첫 프레임부터 최종 자리).
 *  - v1.2.20(성국님 지시 "숫자만 입력 시 연락처 없어도 바로 자동 전화 걸기"): 검색어가 숫자로만
 *    이루어졌는데(3자리 이상) 연락처 결과가 0건이면, 결과 목록의 연락처 섹션에 **입력한 번호**
 *    한 줄([PhoneDial.fallbackHit] — 보조 설명 `입력한 번호로 전화 걸기`)이 생깁니다.
 *    v1.2.21(성국님 지시: Play 프로텍트/보안 차단 해소): `CALL_PHONE` 권한을 없애고 발신은 `ACTION_DIAL`
 *    (다이얼 화면)로 통일했습니다. 폴백 행이나 오른쪽 전화 버튼을 누르면 다이얼 화면에 번호가 채워져 열리고,
 *    성국님이 통화 앱에서 발신 버튼만 누르면 됩니다(권한 요청 없음).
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

    // v1.2.21: `CALL_PHONE` 권한·런타임 권한 요청을 모두 없앴습니다. "입력한 번호" 폴백 행과 그 전화 버튼은
    //  `ACTION_DIAL` 로 다이얼 화면에 번호만 채워 엽니다(성국님이 통화 앱에서 발신 버튼을 누름).

    // v1.2.5: 프로세스가 살아 있든(화면만 다시 열림) 아니든 항상 빈 검색창으로 시작하도록
    // rememberSaveable 대신 remember 를 씁니다(프로세스 재생성 때 이전 검색어가 되살아나지 않게).
    var query by remember { mutableStateOf(initialQuery) }
    var outcome by remember { mutableStateOf<SearchOutcome?>(null) }
    var totalIndexed by remember { mutableIntStateOf(0) }
    var readyTick by remember { mutableIntStateOf(0) }
    var sheetKind by remember { mutableStateOf<String?>(null) }
    // v1.2.23: 구글 할 일로 보내는 중인지(같은 문구가 여러 번 등록되지 않게).
    var taskBusy by remember { mutableStateOf(false) }

    // v1.2.12: 앱으로 다시 들어온 프레임에 **그리기 전에** 검색어·결과를 비웁니다.
    //  (LaunchedEffect 는 첫 프레임 뒤에 돌아 이전 화면이 잠깐 보였습니다.)
    if (rememberReopenCleared(clearTick)) {
        query = ""
        outcome = null
        sheetKind = null
    }

    // v1.2.17(성국님 확정안 — 상단 기준 절대 Y좌표 고정): 아이콘 줄은 이제 키보드·검색창과 완전히
    //  무관합니다. 저장해 둔 절대 Y좌표([Prefs.railAnchor])가 있으면 첫 프레임부터 그 자리에 그대로
    //  그리고, 없으면(최초 실행 또는 버튼 구성 변경) 화면 맨 위에 그린 뒤 키보드가 다 올라온 순간의
    //  자리를 재서 저장만 합니다(이번 화면은 움직이지 않음). 자세한 규칙은 [RailAnchor].
    //  - currentExtraImePx: 검색창을 키보드 바로 위에 붙이는 데만 씁니다.
    val density = LocalDensity.current
    val systemBarsBottomPx = WindowInsets.systemBars.getBottom(density)
    val currentExtraImePx =
        ImeHold.extraImePx(WindowInsets.ime.getBottom(density), systemBarsBottomPx)
    // 저장 값은 버튼 구성·화면 높이가 같을 때만 씁니다(아니면 다시 잽니다).
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val storedRailAnchor = remember { Prefs.railAnchor(context) }

    // v1.2.18: 마지막으로 확인한 "키보드가 완전히 펼쳐진 높이"(px). 앱을 켠 **첫 프레임부터** 검색창을
    //  키보드 위 최종 자리에 두는 데 씁니다. 다시 열릴 때(clearTick)는 방금 갱신된 값을 읽도록
    //  메모리 캐시에서 한 번 더 읽습니다.
    val savedImePx = remember(screenHeightDp, clearTick) {
        Prefs.savedImePx(context, screenHeightDp)
    }

    // v1.2.14: 여울·솔이는 노션 `📥 Raw > 11` 의 캐릭터 아이콘을 **앱에 내장**해 그립니다.
    //  설치된 피클 앱 아이콘을 PackageManager 로 읽어 색만 입히던 v1.2.9~v1.2.13 과 달리,
    //  설치 여부·스쿼클 마스크와 무관하게 첫 프레임부터 늘 같은 그림입니다(기다릴 필요도 없음).

    // v1.2.1: 설정에서 켜 둔 검색 버튼만 그립니다. 설정 화면에서 돌아오면 다시 읽습니다.
    // v1.2.10: 앱 시작 때 미리 읽어 둔 설정([Prefs.cached])이 있으면 **첫 프레임부터** 그 값으로 그리고,
    //  아직 없으면(콜드 스타트) null 로 두어 기본값 레일을 한 번 그렸다가 실제 설정으로 바뀌는
    //  "아이콘이 자리를 옮기며 깜빡이는" 현상을 없앱니다.
    var settings by remember { mutableStateOf(Prefs.cached()) }

    fun refreshIndexInfo() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { database.counts() }
            totalIndexed = loaded.values.sum()
        }
    }

    fun openHit(hit: Hit) {
        // v1.2.20: "입력한 번호" 폴백 행은 연락처 상세가 아니라 **다이얼 화면**을 엽니다(v1.2.21: ACTION_DIAL).
        if (PhoneDial.isFallback(hit.sourceKey)) {
            Openers.dial(context, hit.ref)
            return
        }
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
        // v1.2.20: 폴백 행의 오른쪽 전화 버튼도 같은 규칙(다이얼 화면에 번호를 채워 열기)을 탑니다.
        if (PhoneDial.isFallback(hit.sourceKey)) {
            Openers.dial(context, hit.ref)
            return
        }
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

    /**
     * v1.2.23(성국님 "1번 방법으로 솔이를 빼고 그 자리에 넣어줘"): 검색어를 **구글 할 일**에 등록합니다.
     *
     * 창을 바꾸지 않고 여울이 배포한 GAS 웹앱에 백그라운드 HTTP POST 한 번을 보내고, 결과만 토스트로 알립니다.
     *  - 검색어가 비어 있으면 다른 버튼과 같이 "검색어가 없습니다".
     *  - 설정에 웹앱 주소가 없으면 등록하지 않고 설정 안내만 띄웁니다(창을 빼앗지 않음).
     *  - 성공하면 등록한 문구를 검색창에서 비우고 키보드를 그대로 둡니다(다음 검색을 바로 이어갈 수 있게).
     */
    fun addGoogleTask(raw: String) {
        val title = raw.trim()
        if (title.isEmpty()) {
            toastMessage(context, GoogleTasks.NO_QUERY)
            return
        }
        val loaded = settings
        if (GoogleTasks.normalizeUrl(loaded?.googleTasksUrl.orEmpty()).isEmpty()) {
            toastMessage(context, GoogleTasks.NO_URL)
            return
        }
        if (taskBusy) {
            toastMessage(context, GoogleTasks.BUSY)
            return
        }
        val endpoint = loaded?.googleTasksUrl.orEmpty()
        val token = loaded?.googleTasksToken.orEmpty()
        taskBusy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                GoogleTasksClient.addTask(endpoint, token, title)
            }
            taskBusy = false
            if (result.ok) {
                query = ""
                outcome = null
                onShowKeyboard()
                toastMessage(context, result.message.ifEmpty { GoogleTasks.SUCCESS })
            } else {
                toastMessage(context, GoogleTasks.failureToast(result.message))
            }
        }
    }

    LaunchedEffect(resumeTick) {
        // 설정을 바꾸고 돌아왔을 때 버튼 바가 바로 따라 바뀌도록 매번 읽습니다.
        settings = Prefs.settings(context)
        refreshIndexInfo()
    }

    // v1.2.14: 첫 프레임 지연(160ms)을 없앴습니다. 화면이 이미 그려진 뒤 160ms 동안 포커스가 없어
    //  키보드가 늦게 올라왔고, 그 사이 화면이 자리를 잡지 못했습니다. 이제 구성 직후 바로 요청합니다.
    LaunchedEffect(Unit) {
        requestSearchFocus(focusRequester)
        onShowKeyboard()
    }

    // v1.2.5: 백그라운드/다른 앱에서 돌아올 때마다 검색어를 비우고 키보드를 바로 올립니다.
    // 색인·프로세스는 그대로라 다시 여는 속도는 v1.2.4와 같습니다.
    // v1.2.12(성국님 지적 "열 때마다 검색창 초기화해서 그런지 깜빡임"): 비우는 일을 LaunchedEffect 에
    //  맡기면 효과는 **첫 프레임이 그려진 뒤**에 돌아, 이전 검색어와 결과가 1~2프레임 보였다가
    //  사라지는 깜빡임이 생깁니다. 그래서 비우기는 컴포지션 안에서 곧바로(아래 [rememberReopenCleared])
    //  처리하고, 이 효과는 포커스·키보드만 맡습니다.
    LaunchedEffect(clearTick) {
        if (clearTick == 0) return@LaunchedEffect
        // v1.2.17: 아이콘 줄은 저장한 절대 좌표에 있으므로 키보드가 올라와도 움직이지 않습니다.
        // v1.2.18: 검색창도 저장해 둔 키보드 높이에 미리 붙잡아 두므로(SearchScaffold) 첫 프레임부터
        //  최종 자리에 있습니다. 여기서는 포커스·키보드만 다시 요청합니다.
        requestSearchFocus(focusRequester)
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
    // v1.2.10: 같은 규칙을 화면 밖(테스트)에서도 확인할 수 있게 파일 아래의 함수로 옮겼습니다.
    //  설정을 아직 읽지 못했으면(null) 레일을 그리지 않습니다 — 기본값 레일이 잠깐 보였다가 실제
    //  설정으로 다시 그려지면 버튼 수·순서·크기가 바뀌어 아이콘이 깜빡이기 때문입니다.
    val railSpecs = settings?.let { loaded ->
        buildRailSpecs(context, loaded, query) { addGoogleTask(it) }
    } ?: emptyList()

    // v1.2.17: 저장한 절대 위치가 지금 버튼 구성·화면 높이에 그대로 쓸 수 있는 값인지 확인합니다.
    val railRestKey = RailAnchor.key(
        count = railSpecs.size,
        spacerCount = railSpecs.count { it.spacer },
        screenHeightDp = screenHeightDp
    )
    val railAnchor = storedRailAnchor?.takeIf { it.key == railRestKey }

    SearchScaffold(
        railSpecs = railSpecs,
        imeExtraPx = currentExtraImePx,
        savedImePx = savedImePx,
        imeHoldResetTick = clearTick,
        railAnchor = railAnchor,
        railRestKey = railRestKey,
        results = { railFit ->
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
                    // v1.2.17: 아이콘 줄이 검색창 위가 아니라 화면 위쪽 고정 자리로 옮겨졌으므로
                    //  목록 아래를 비워 둘 필요가 없습니다(오른쪽 자리만 계속 비워 둡니다).
                    bottomInset = 0,
                    // v1.2.5: 연락처 전화·문자·카톡 버튼이 세로 버튼 줄과 겹치지 않게 오른쪽을 비웁니다.
                    endInsetDp = railFit?.endInsetDp ?: 12,
                    onOpen = { openHit(it) },
                    onCall = { callHit(it) },
                    onSms = { smsHit(it) },
                    onKakao = { kakaoHit(it) },
                    onSeeAll = { sheetKind = it }
                )
            }
        },
        status = if (query.isNotBlank()) {
            {
                StatusLine(
                    engine = outcome?.engine ?: "메모리",
                    elapsedMs = outcome?.elapsedMs ?: 0L,
                    totalIndexed = totalIndexed
                )
            }
        } else {
            null
        },
        searchRow = {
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
    )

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
 * 오른쪽 끝의 **세로 버튼 줄** (v1.2.2 → v1.2.8 → v1.2.17).
 *
 * v1.2.16까지는 검색창 바로 위(`BottomEnd`)에 붙어 있었는데, v1.2.17부터는 화면 위에서 잰
 * **절대 Y좌표**([RailAnchor])에 그립니다(자리는 [SearchScaffold] 가 정해 넘깁니다).
 *
 * 설정에서 켠 버튼만 `구글 → 지도 → 증권 → 쇼핑 → 법령 → 여울 → 솔이 → 감지된 앱` 순서로 위에서 아래로 쌓입니다.
 * v1.2.8: `···` 더보기를 없앴습니다. 켜 둔 버튼과 빈 공간은 **항상 전부** 그려지고,
 * 세로 자리가 모자라면 [RailFit] 이 정한 만큼 버튼·간격·아이콘·글자를 같은 비율로 줄입니다.
 * 버튼 안쪽은 폰에 그 앱이 있으면 **실제 앱 아이콘**, 없으면 원형 라인 심볼(또는 여울 `ㅍ` · 솔이 `ㄹ` 캐릭터)입니다.
 * v1.2.9: 여울·솔이는 피클 앱 원본 아이콘에 색만 입혀 그리고, 미설치일 때만 캐릭터가 나옵니다.
 */
@Composable
internal fun SearchButtonRail(
    specs: List<SearchButtonSpec>,
    fit: RailFit.Fit,
    modifier: Modifier = Modifier
) {
    if (specs.isEmpty()) return

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(fit.gapDp.dp)
    ) {
        specs.forEach { spec ->
            if (spec.spacer) {
                // v1.2.4: 설정에서 넣은 빈 공간 — 버튼 그룹 사이를 띄웁니다(v1.2.8: 버튼 크기에 맞춰 함께 줄어듭니다).
                Spacer(Modifier.height(fit.spacerDp.dp))
            } else {
                RailspecButton(spec = spec, fit = fit)
            }
        }
    }
}

/**
 * 버튼 하나를 그립니다. 아이콘은 [AppIconStore] 가 기억한 것을 첫 프레임부터 그대로 쓰고,
 * 아직 읽지 않은 앱만 백그라운드에서 읽습니다(v1.2.10: 켤 때 잔상 깜빡임 제거).
 */
@Composable
private fun RailspecButton(spec: SearchButtonSpec, fit: RailFit.Fit) {
    val icon = rememberRailIcon(spec.appPackages)
    RailButton(
        label = spec.label,
        color = spec.color,
        sizeDp = fit.buttonDp,
        onClick = spec.onClick,
        iconRes = spec.iconRes,
        letter = spec.letter,
        character = spec.character,
        appIcon = icon.bitmap,
        appIconTint = if (icon.bitmap != null) spec.appIconTint else null,
        iconTint = spec.iconTint,
        fullBleed = spec.fullBleed,
        pending = spec.iconPending || icon.pending
    )
}

/** 세로 버튼 하나의 아이콘·글자·색·동작. 새 버튼을 붙일 때는 [SearchButtons.ALL]에 id를 넣고 여기에 한 줄을 더합니다. */
internal class SearchButtonSpec(
    val id: String,
    val label: String,
    val color: Color,
    val iconRes: Int? = null,
    val letter: String? = null,
    /** v1.2.8: 여울 `ㅍ` · 솔이 `ㄹ` 처럼 자음 캐릭터로 그리는 글자. (v1.2.14부터 실제 레일에서는 쓰지 않고,
     *  [RailButton] 의 캐릭터 그리기를 확인하는 테스트에서만 씁니다.) */
    val character: String? = null,
    /** v1.2.8: 버튼 안쪽에 쓸 실제 앱 아이콘의 패키지 후보(앞에서부터 시도). */
    val appPackages: List<String> = emptyList(),
    /** v1.2.9: 아이콘에 색만 입힐 때 쓸 색. null이면 원본 색 그대로.
     *  (v1.2.14부터 여울·솔이는 색을 입히지 않고 내장 아이콘을 그대로 그립니다.) */
    val appIconTint: Color? = null,
    /** v1.2.10: [iconRes] 벡터에 입힐 색. 기본은 버튼 색([color])이고 `Color.Unspecified` 면 벡터 색 그대로 그립니다. */
    val iconTint: Color = color,
    /** v1.2.10: 외곽선 없이 아이콘을 버튼 원형 가득 채웁니다(대한민국 정부 상징·여울·솔이 아이콘처럼
     *  그 자체가 원형인 그림). */
    val fullBleed: Boolean = false,
    /** v1.2.10: 앱 아이콘을 아직 읽는 중인가. true 인 동안에는 글자 대신 빈 자리만 그립니다. */
    val iconPending: Boolean = false,
    /** v1.2.4: 버튼 대신 빈 공간을 그리는 자리. */
    val spacer: Boolean = false,
    val onClick: () -> Unit = {}
)

/** 검색창과 버튼 줄 사이에 두는 아래 여백(dp). 최초 측정 때 줄의 최하단을 이만큼 띄웁니다. */
private const val RAIL_BOTTOM_PAD_DP = 8

/**
 * v1.2.17: 최초 실행에서 **키보드가 다 올라와 자리가 잡혔다**고 볼 때까지 기다리는 시간(ms).
 * 키보드는 150~250ms 에 걸쳐 올라오며 그동안 검색창 위 공간이 매 프레임 바뀌므로,
 * 값이 이만큼 조용해진 뒤에 한 번 재서 저장합니다.
 */
private const val RAIL_SETTLE_MS = 180L

/**
 * v1.2.18: 검색창을 붙잡아 둔 것을 풀어도 된다고 보는 키보드 높이의 비율.
 * 저장한 높이의 85%까지 올라오면 "다 펼쳐졌다"고 봅니다(기종에 따라 몇 px 작게 보고됩니다).
 */
private const val IME_HOLD_REACH_RATIO = 0.85f

/**
 * v1.2.18: 키보드가 그 높이에 닿은 뒤 **값이 이만큼 조용해져야** 붙잡아 둔 것을 풉니다(ms).
 * 중간 높이에서 180ms 멈췄다고 바로 풀면 검색창이 아래로 떨어졌다가 다시 튀어 오릅니다.
 */
private const val IME_HOLD_SETTLE_MS = 180L

/**
 * v1.2.18: 키보드가 아예 안 뜨는 환경(하드웨어 키보드 등)에서 영원히 붙잡아 두지 않도록 두는
 * 안전 시간(ms). 지나면 풀어, 비워 둔 자리가 빈 공간으로 남지 않게 합니다.
 */
private const val IME_HOLD_TIMEOUT_MS = 1500L

/**
 * v1.2.17(성국님 확정안 — 상단 기준 절대 Y좌표 고정): 검색 화면의 세로 배치 —
 * 위쪽 결과 영역(아이콘 줄 포함) + 상태줄 + 맨 아래 검색창.
 *
 * [imeExtraPx] 는 **시스템 바 위로 더 올라온 키보드 높이(px)** 로, 화면 아래를 그만큼 비워 검색창을
 * 키보드 바로 위에 붙입니다.
 *
 * v1.2.18부터는 검색창도 **앱을 켠 첫 프레임부터 최종 자리**에 있습니다.
 *  - [savedImePx] > 0 이면(지난번에 키보드가 완전히 펼쳐진 높이를 확인해 둔 경우) 그 높이만큼 화면
 *    아래를 **미리** 비우고 시작합니다. 키보드가 아직 올라오지 않아도 검색창이 최하단에서 위로
 *    올라오는 모습이 보이지 않습니다.
 *  - 키보드가 `savedImePx * 0.85` 이상으로 올라와 [imeSettleMs] 동안 값이 조용해지면 붙잡아 둔 것을
 *    풉니다(그 뒤로는 실제 키보드를 그대로 따라갑니다). 풀 때 실제 높이가 저장 값과 다르면 새 값으로
 *    저장합니다.
 *  - 저장 값이 아직 없으면(처음 켜는 날) 이번 화면은 예전처럼 검색창이 키보드를 따라가고, 키보드가
 *    다 올라온 높이를 **저장만** 해 둡니다. 다음에 켜는 첫 프레임부터 그 자리에 있습니다.
 *  - 키보드가 아예 안 뜨는 환경을 위해 [imeTimeoutMs] 안전 시간을 둡니다.
 *  - 앱이 다시 앞으로 나오면([imeHoldResetTick] 이 커지면) **그 자리에서** 다시 붙잡습니다.
 *
 * 아이콘 줄은 더 이상 검색창에 붙어 있지 않습니다([RailAnchor]).
 *  - [railAnchor] 가 있으면(두 번째 실행부터) 앱을 열자마자 **첫 프레임부터** 저장된 절대 Y좌표
 *    (`Alignment.TopEnd` + `offset`)에 그립니다. 키보드가 오르내려도 1px도 움직이지 않습니다.
 *  - 없으면(최초 실행) 화면 맨 위([RailAnchor.TOP_PAD_DP])에 그려 두고, 키보드가 다 올라와
 *    자리가 [railSettleMs] 동안 잡히면 그때 잰 값으로 저장만 합니다. **이번 화면은 움직이지 않습니다.**
 *
 * [railRestKey] 는 버튼 수·빈 공간 수·화면 높이로 만든 키입니다. 저장한 값이 지금 구성과 다르면
 * 쓰지 않고 새로니다(호출하는 쪽에서 `takeIf { it.key == railRestKey }` 로 걸러 넘깁니다).
 */
@Composable
internal fun SearchScaffold(
    railSpecs: List<SearchButtonSpec>,
    imeExtraPx: Int,
    railAnchor: Prefs.RailAnchorState?,
    railRestKey: String,
    savedImePx: Int = 0,
    imeHoldResetTick: Int = 0,
    modifier: Modifier = Modifier,
    railSettleMs: Long = RAIL_SETTLE_MS,
    imeSettleMs: Long = IME_HOLD_SETTLE_MS,
    imeTimeoutMs: Long = IME_HOLD_TIMEOUT_MS,
    results: @Composable BoxWithConstraintsScope.(RailFit.Fit?) -> Unit,
    status: (@Composable () -> Unit)? = null,
    searchRow: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val bottomPadPx = with(density) { RAIL_BOTTOM_PAD_DP.dp.roundToPx() }
    val minTopPx = with(density) { RailAnchor.TOP_PAD_DP.dp.roundToPx() }
    val screenHeightDp = LocalConfiguration.current.screenHeightDp

    // v1.2.18: 검색창을 키보드 위 최종 자리에 붙잡아 둘지.
    //  앱을 켜거나 다시 앞으로 나오면(imeHoldResetTick) 저장한 키보드 높이로 **동기 리셋**합니다.
    val holding = rememberSearchImeHolding(savedImePx, imeHoldResetTick)
    val reachPx = (savedImePx * IME_HOLD_REACH_RATIO).toInt()
    val latestImePx by rememberUpdatedState(imeExtraPx)
    // 붙잡아 두는 동안에는 **저장한 키보드 높이만큼 미리 비워** 두어, 키보드가 아직 없어도 검색창이
    //  최종 자리에 있습니다. 키보드가 그보다 더 올라오면(더 큰 키보드) 그쪽을 따라갑니다.
    val effectiveImePx =
        if (holding.value && savedImePx > 0) maxOf(imeExtraPx, savedImePx) else imeExtraPx

    // v1.2.18: 키보드가 다 펼쳐졌으면(85% 이상 닿고 · 값이 조용함) 붙잡아 두기를 풉니다.
    //  중간 높이에서 풀면 검색창이 아래로 떨어졌다 튀므로, "닿았고 조용해졌다"를 둘 다 봅니다.
    LaunchedEffect(imeExtraPx, savedImePx, holding.value) {
        if (!holding.value || savedImePx <= 0) return@LaunchedEffect
        if (imeExtraPx < reachPx) return@LaunchedEffect
        if (imeSettleMs > 0) delay(imeSettleMs)
        val reached = latestImePx
        if (!holding.value || reached < reachPx) return@LaunchedEffect
        holding.value = false
        if (reached != savedImePx) Prefs.saveSavedImePx(context, screenHeightDp, reached)
    }

    // v1.2.18: 저장 값이 아직 없으면(처음 켜는 날 · 이어받기 첫 실행) 키보드가 다 올라와 값이 조용해진
    //  순간의 높이를 **저장만** 합니다. 이번 화면은 예전처럼 검색창이 키보드를 따라가고(붙잡지 않음),
    //  다음에 켜는 첫 프레임부터 이 높이로 최종 자리에 있게 됩니다.
    LaunchedEffect(imeExtraPx, savedImePx) {
        if (savedImePx > 0 || imeExtraPx <= 0) return@LaunchedEffect
        if (imeSettleMs > 0) delay(imeSettleMs)
        val reached = latestImePx
        if (reached <= 0) return@LaunchedEffect
        Prefs.saveSavedImePx(context, screenHeightDp, reached)
    }

    // v1.2.18: 키보드가 아예 안 뜨는 환경(하드웨어 키보드 등)에서는 영원히 붙잡아 두지 않습니다.
    LaunchedEffect(imeHoldResetTick, savedImePx, holding.value) {
        if (!holding.value || savedImePx <= 0) return@LaunchedEffect
        if (imeTimeoutMs > 0) delay(imeTimeoutMs)
        if (!holding.value) return@LaunchedEffect
        val reached = latestImePx
        holding.value = false
        // 키보드가 일부라도 올라왔는데 저장 값과 다르면 그 값을 새 기준으로 삼습니다(안 뜨면 그대로 둠).
        if (reached > 0 && reached != savedImePx) {
            Prefs.saveSavedImePx(context, screenHeightDp, reached)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgColor)
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(bottom = with(density) { effectiveImePx.toDp() })
    ) {
        // v1.2.8: 결과 목록과 세로 버튼 줄이 함께 쓰는 영역의 높이를 실제로 재서(BoxWithConstraints),
        // 그 안에 버튼 N개가 모두 들어가도록 크기를 정합니다.
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val boxHeightPx = with(density) { maxHeight.roundToPx() }
            // v1.2.17: 저장한 가용 높이(rail_avail_dp)가 있으면 그 값으로 크기를 정해, 다음 실행부터는
            //  키보드가 오르는 동안에도 버튼 크기·간격이 매 프레임 바뀌지 않게 합니다.
            val fitMaxHeightDp = railAnchor
                ?.let { (it.availDp - RAIL_BOTTOM_PAD_DP).toFloat() }
                ?: (maxHeight - RAIL_BOTTOM_PAD_DP.dp).value
            val railFit = if (railSpecs.isEmpty()) {
                null
            } else {
                RailFit.fit(
                    count = railSpecs.size,
                    maxHeightDp = fitMaxHeightDp,
                    spacerCount = railSpecs.count { it.spacer }
                )
            }
            results(railFit)

            // v1.2.17: 오른쪽 아이콘 줄 — 검색창이 아니라 **화면 위에서 잰 절대 Y좌표**에 그립니다.
            if (railFit != null) {
                var railHeightPx by remember(railSpecs.size) { mutableIntStateOf(0) }
                SearchButtonRail(
                    specs = railSpecs,
                    fit = railFit,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(0, railAnchor?.topPx ?: minTopPx) }
                        .padding(end = SearchButtons.RAIL_END_DP.dp)
                        .onSizeChanged { railHeightPx = it.height }
                )

                // v1.2.17: 최초 실행(저장 값 없음) — 키보드가 다 올라와 자리가 잡힌 뒤, 줄의 최하단이
                //  검색창 바로 위에 오는 Y좌표를 계산해 **저장만** 합니다. 이번 화면은 위쪽에 그대로 둡니다.
                if (railAnchor == null) {
                    val latestBoxPx by rememberUpdatedState(boxHeightPx)
                    val latestRailPx by rememberUpdatedState(railHeightPx)
                    LaunchedEffect(imeExtraPx, boxHeightPx, railHeightPx) {
                        if (imeExtraPx <= 0 || railHeightPx <= 0) return@LaunchedEffect
                        if (railSettleMs > 0) delay(railSettleMs)
                        val box = latestBoxPx
                        val rail = latestRailPx
                        if (box <= 0 || rail <= 0) return@LaunchedEffect
                        Prefs.saveRailAnchor(
                            context,
                            Prefs.RailAnchorState(
                                topPx = RailAnchor.targetTopPx(box, rail, bottomPadPx, minTopPx),
                                availDp = (box / density.density).roundToInt(),
                                key = railRestKey
                            )
                        )
                    }
                }
            }
        }

        if (status != null) status()
        searchRow()
    }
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
                val kakaoAction = supportsKakao(hit)
                HitCard(
                    hit = hit,
                    onClick = { onOpen(hit) },
                    onCall = if (phoneActions) ({ onCall(hit) }) else null,
                    onSms = if (canSms(hit)) ({ onSms(hit) }) else null,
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
                    val kakaoAction = supportsKakao(hit)
                    HitCard(
                        hit = hit,
                        onClick = { onOpen(hit) },
                        onCall = if (phoneActions) ({ onCall(hit) }) else null,
                        onSms = if (canSms(hit)) ({ onSms(hit) }) else null,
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

/** 카톡 버튼은 연락처 항목에만 달립니다(통화기록·문자는 번호만 있어 친구를 특정할 수 없음).
 *  v1.2.20: "입력한 번호" 폴백 행에는 전화 버튼만 답니다(연락처가 아니므로 카톡 대상이 없습니다). */
private fun supportsKakao(hit: Hit): Boolean =
    hit.kind == Kind.CONTACT && !PhoneDial.isFallback(hit.sourceKey)

/** 문자 버튼도 폴백 행에는 달지 않습니다 — 성국님 지시는 "오른쪽 전화 버튼"뿐입니다. */
private fun canSms(hit: Hit): Boolean = canDial(hit) && !PhoneDial.isFallback(hit.sourceKey)

/**
 * v1.2.14: 검색창에 포커스를 요청합니다.
 *
 * v1.2.13까지는 `delay(160)` 뒤에 요청해, 화면이 이미 그려진 뒤에도 키보드가 늦게 올라왔습니다.
 * 바로 요청하면 첫 구성에서 아직 노드가 붙기 전이라 예외(FocusRequester is not initialized)가 날 수
 * 있으므로, 그때는 **다음 프레임에 한 번 더** 시도하고 그래도 안 되면 조용히 넘깁니다(키보드만 늦게 뜸).
 * 이 함수는 `LaunchedEffect` 안에서만 호출합니다.
 */
internal suspend fun requestSearchFocus(requester: FocusRequester) {
    if (runCatching { requester.requestFocus() }.isSuccess) return
    withFrameNanos { }
    runCatching { requester.requestFocus() }
}

/**
 * v1.2.12: 앱이 다시 앞으로 나올 때([clearTick] 이 커질 때) **이번 컴포지션에서 곧바로** 알려 줍니다.
 *
 * 성국님 지적: "열 때 마다 검색창 초기화해서 그런지 깜빡임이 있는데 이것은 해결할 수 없을까?"
 *  - 원인: 비우기를 `LaunchedEffect(clearTick)` 에 맡기면, 효과는 **첫 프레임을 그린 다음**에야 돌아
 *    이전 검색어와 결과 목록이 1~2프레임 보였다가 한 번에 지워졌습니다.
 *  - 해결: 컴포지션 중에 값을 비교해 바로 `true` 를 돌려주고, 호출한 쪽이 그 자리에서(query = "") 비웁니다.
 *    그래서 **복귀 첫 프레임부터** 빈 검색창입니다.
 *
 * [clearTick] 이 0(처음 켜는 중)이면 아무것도 비우지 않습니다.
 */
@Composable
internal fun rememberReopenCleared(clearTick: Int): Boolean {
    var handled by remember { mutableIntStateOf(clearTick) }
    if (handled == clearTick) return false
    handled = clearTick
    return clearTick > 0
}

/**
 * v1.2.18(성국님 지시 "검색창도 키보드가 펼쳐진 상태를 기준으로 위치해줘"):
 * 검색창을 키보드 위 최종 자리에 붙잡아 둘지 정하는 상태.
 *
 *  - 앱을 켜면 [savedImePx] > 0 일 때 붙잡은 채로 시작합니다(첫 프레임부터 최종 자리).
 *  - 다시 앞으로 나올 때([resetTick] 이 커질 때)는 `LaunchedEffect` 가 돌기 전인 **이번 구성에서
 *    곧바로** 다시 붙잡습니다. 효과에 맡기면 첫 프레임에 검색창이 최하단에 있다가 올라오는 모습이
 *    한 번 보입니다(성국님이 보신 잔여 깜빡임).
 */
@Composable
internal fun rememberSearchImeHolding(savedImePx: Int, resetTick: Int): MutableState<Boolean> {
    val holding = remember { mutableStateOf(savedImePx > 0) }
    var handled by remember { mutableIntStateOf(resetTick) }
    if (handled != resetTick) {
        handled = resetTick
        holding.value = savedImePx > 0
    }
    return holding
}

/**
 * v1.2.10: 검색창 위 **세로 버튼 줄**에 그릴 버튼 목록을 만듭니다.
 *
 * v1.2.9까지는 `SearchRoute` 안의 지역 함수였는데, 국가법령정보 버튼이 **항상 대한민국 정부 상징**을
 * 쓰는지 같은 규칙을 화면을 띄우지 않고도(단위 테스트로) 확인할 수 있게 파일 수준 함수로 옮겼습니다.
 *
 *  - 설정에서 켠 고정 버튼([SearchButtons.active])에 감지된 앱 버튼을 붙이고, 저장한 순서를 입힙니다.
 *  - 국가법령정보는 설치 앱 아이콘을 쓰지 않고 [R.drawable.ic_gov_kr] 태극 상징을 그립니다(v1.2.10).
 *  - 여울·솔이는 v1.2.14부터 **앱에 내장한 캐릭터 아이콘**([SearchButtons.builtInIcon])을 씁니다.
 *    폰의 피클 앱을 읽지 않으므로 설치 여부·스쿼클 마스크·색 변환과 무관하게 첫 프레임부터 같은 그림입니다.
 *  - v1.2.23: 솔이 자리에 **구글 할 일** 버튼이 들어갑니다. 누르면 [onGoogleTask] 로 검색어를 넘깁니다.
 *    (화면은 그 문구를 백그라운드 POST 로 보내고 결과 토스트만 띄웁니다 — [com.ksk.quicksearch.net.GoogleTasksClient])
 */
internal fun buildRailSpecs(
    context: Context,
    settings: AppSettings,
    query: String,
    onGoogleTask: (String) -> Unit = {}
): List<SearchButtonSpec> {
    val fixed = SearchButtons.active(
        google = settings.googleBarEnabled,
        map = settings.mapBarEnabled,
        stock = settings.stockBarEnabled,
        shop = settings.shopBarEnabled,
        law = settings.lawBarEnabled,
        pickle = settings.pickleBarEnabled,
        googleTasks = settings.googleTasksBarEnabled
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
            // v1.2.8: 폰에 크롬이 있으면 크롬 아이콘을 그대로, 없으면 구글 G 심볼을 그립니다.
            SearchButtons.GOOGLE -> SearchButtonSpec(
                id, "구글 검색", AccentColor, R.drawable.ic_google,
                appPackages = SearchButtons.iconPackages(id)
            ) { Openers.googleSearch(context, query) }
            SearchButtons.MAP -> SearchButtonSpec(
                id, "네이버 지도 검색", NaverGreen, R.drawable.ic_naver_map,
                appPackages = SearchButtons.iconPackages(id)
            ) { Openers.naverMap(context, query) }
            // 네이버 증권·쇼핑은 네이버 앱 안에서 열기 때문에, 전용 앱이 설치돼 있을 때만 그 아이콘을 씁니다.
            SearchButtons.STOCK -> SearchButtonSpec(
                id, "네이버 증권 검색", NaverGreen, R.drawable.ic_naver_stock,
                appPackages = SearchButtons.iconPackages(id)
            ) { Openers.naverStock(context, query) }
            SearchButtons.SHOP -> SearchButtonSpec(
                id, "네이버 쇼핑 검색", NaverGreen, R.drawable.ic_naver_shop,
                appPackages = SearchButtons.iconPackages(id)
            ) { Openers.naverShop(context, query) }
            // v1.2.10: 국가법령정보 — 공식 앱이 설치돼 있어도 그 앱 아이콘을 쓰지 않고, 언제나
            //  **대한민국 정부 상징(태극)** 을 버튼 원형 가득 그립니다(색은 벡터에 든 빨강·파랑 그대로).
            SearchButtons.LAW -> SearchButtonSpec(
                id, "국가법령정보 검색", LawIndigo, R.drawable.ic_gov_kr,
                iconTint = Color.Unspecified,
                fullBleed = true
            ) { Openers.lawGoKr(context, query) }
            // v1.2.14: 여울·솔이는 노션 `📥 Raw > 11` 의 캐릭터 아이콘을 앱에 내장해 그대로 그립니다.
            //  (v1.2.9~v1.2.13: 피클 앱 원본 아이콘을 읽어 연분홍·하늘색만 입혔고, 미설치면 `ㅍ`·`ㄹ`)
            //  원 밖 배경만 투명하게 다듬은 원형 PNG 라, 색을 입히지 않고(Color.Unspecified) 가득 그립니다.
            SearchButtons.PICKLE -> SearchButtonSpec(
                id, "여울(Pickle) 열기", YeoulPink,
                SearchButtons.builtInIcon(id),
                iconTint = Color.Unspecified,
                fullBleed = true
            ) { Openers.yeoul(context, query) }
            // v1.2.23: v1.2.22까지의 솔이(보안폴더) 자리에 들어온 구글 할 일 — 검색어를 Google Tasks 에 등록합니다.
            //  창 전환 없이 백그라운드 POST 한 번이라 결과 토스트만 뜨고 화면은 그대로입니다.
            SearchButtons.GOOGLE_TASKS -> SearchButtonSpec(
                id, "구글 할 일에 등록", GoogleTasksBlue, R.drawable.ic_google_tasks
            ) { onGoogleTask(query) }
            else -> {
                val packageName = SearchButtons.packageOf(id) ?: return@mapNotNull null
                val app = settings.searchApps.firstOrNull { it.packageName == packageName }
                    ?: return@mapNotNull null
                // v1.2.8: 설치 앱 버튼도 그 앱의 실제 아이콘을 그대로 쓰고, 읽지 못하면 첫 글자로 돌아갑니다.
                //  유튜브만 아이콘을 못 읽을 때를 위해 재생 심볼(#FF0000)을 준비해 둡니다.
                val youtube = packageName == SearchButtons.YOUTUBE_PACKAGE
                SearchButtonSpec(
                    id,
                    app.label + " 검색",
                    if (youtube) Color(0xFFFF0000) else AppLinkBlue,
                    if (youtube) R.drawable.ic_youtube else null,
                    letter = SearchableAppScanner.initial(app.label),
                    appPackages = SearchButtons.iconPackages(id)
                ) { Openers.openSearchApp(context, app, query) }
            }
        }
    }
}
