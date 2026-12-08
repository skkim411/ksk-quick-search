package com.ksk.quicksearch

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.ksk.quicksearch.core.Prefs
import com.ksk.quicksearch.ui.SearchRoute
import com.ksk.quicksearch.ui.theme.KskTheme

/**
 * 검색 화면. 앱 아이콘 / 1×1 위젯 / 퀵세팅 타일 / One Hand Operation+ 제스처 어디서든
 * 이 액티비티가 뜨자마자 검색창에 포커스가 잡히고 키보드가 올라옵니다.
 *
 * v1.2.5: **열 때마다 빈 검색창**.
 * 프로세스와 인메모리 색인은 그대로 살려 둔 채(속도 저하 없음), 화면이 다시 앞으로 나올 때마다
 * 검색어만 비우고 키보드를 올립니다. 판단 기준은 `onStart`입니다.
 *
 *  - 처음 실행(`onCreate` → `onStart`): 아직 [wasStopped]가 false라 비우지 않습니다(키보드 깜빡임 방지).
 *  - 다른 앱·홈에 갔다가 돌아옴(`onStop` → `onStart`): [clearTick]을 올려 검색어를 비웁니다.
 *  - 설정 화면에서 돌아옴: 설정을 바꾸던 중이라 검색어를 그대로 둡니다([preparingSettings]).
 *  - 이미 떠 있는 상태에서 위젯·타일로 다시 부름(`onNewIntent`): 검색어를 비웁니다.
 *
 * v1.2.12(성국님 지적 "열 때마다 검색창 초기화해서 그런지 깜빡임"): [clearTick] 을 올리는 시점을
 * **나가는 순간(`onStop`)** 으로 앞당겼습니다. 돌아오는 `onStart` 에서 올리면 액티비티가 이미
 * 이전 화면을 그린 뒤라 한 프레임 늦습니다. 화면이 안 보일 때 미리 비워 두면, 돌아오는
 * **첫 프레임부터** 빈 검색창이 그려집니다(검색 화면 쪽도 `LaunchedEffect` 대신 컴포지션 중에 비웁니다).
 */
class SearchActivity : ComponentActivity() {

    private val initialQuery = mutableStateOf("")
    private val resumeTick = mutableIntStateOf(0)

    /** v1.2.5: 화면이 다시 앞으로 나올 때마다 +1 — 검색 화면이 이 값을 보고 검색어를 비웁니다. */
    private val clearTick = mutableIntStateOf(0)

    /** v1.2.5: 새 인텐트로 들어온 검색어(딥링크·검색 인텐트). */
    private val incomingQuery = mutableStateOf("")
    private val incomingQueryTick = mutableIntStateOf(0)

    /** 액티비티가 한 번이라도 화면에서 완전히 내려갔는지. */
    private var wasStopped = false

    /** 설정 화면을 이 액티비티에서 열었는지(돌아올 때 검색어를 지우지 않기 위해). */
    private var preparingSettings = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        initialQuery.value = intent?.getStringExtra(EXTRA_QUERY).orEmpty()

        // v1.2.14(성국님 "아직도 깜빡임이 고쳐지지 않았어"): 화면을 그리기 **전에** 첫 프레임이 쓸 값을
        //  동기로 읽어 둡니다. 이게 없으면 콜드 스타트 첫 프레임들에서 버튼 줄이 비었다가 나타나고,
        //  키보드 높이를 모른 채 그려 아이콘 줄이 아래에서 위로 올라왔습니다.
        //  - v1.2.17: 아이콘 줄의 저장된 절대 위치(SharedPreferences · 즉시)
        //  - v1.2.18: 키보드가 완전히 펼쳐졌을 때의 높이(SharedPreferences · 즉시) — 첫 프레임부터
        //    검색창을 키보드 위 최종 자리에 그리는 데 씁니다.
        //  - 설정(DataStore · 최대 400ms까지만 기다림. 넘으면 예전처럼 백그라운드 읽기로 넘어감)
        Prefs.primeRailAnchor(this)
        Prefs.primeSavedImePx(this)
        Prefs.primeSettingsBlocking(this)

        setContent {
            KskTheme {
                SearchRoute(
                    initialQuery = initialQuery.value,
                    resumeTick = resumeTick.value,
                    clearTick = clearTick.value,
                    incomingQuery = incomingQuery.value,
                    incomingQueryTick = incomingQueryTick.value,
                    onSettings = {
                        preparingSettings = true
                        startActivity(Intent(this, SettingsActivity::class.java))
                    },
                    onClose = { finish() },
                    onShowKeyboard = { showKeyboard() }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // 백그라운드에서 다시 앞으로 나왔을 때만 상태를 정리합니다.
        // v1.2.12: 검색어를 비우는 [clearTick] 은 나갈 때(onStop) 이미 올려 두었습니다.
        if (wasStopped) {
            wasStopped = false
            preparingSettings = false
        }
    }

    override fun onStop() {
        super.onStop()
        wasStopped = true
        // v1.2.12: 화면이 가려지는 순간 검색어를 비워, 돌아올 때 첫 프레임부터 빈 검색창이게 합니다.
        //  설정 화면으로 갈 때는(preparingSettings) 그대로 둡니다.
        if (!preparingSettings) {
            clearTick.intValue += 1
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue += 1
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val extra = intent.getStringExtra(EXTRA_QUERY)
        if (!extra.isNullOrBlank()) {
            incomingQuery.value = extra
            incomingQueryTick.intValue += 1
            initialQuery.value = extra
        } else {
            // 검색어 없이 다시 부른 경우(위젯·타일)도 빈 검색창으로 시작합니다.
            clearTick.intValue += 1
        }
    }

    private fun showKeyboard() {
        try {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.ime())
        } catch (t: Throwable) {
            // 키보드를 강제로 띄우지 못하는 기기에서는 무시
        }
    }

    companion object {
        const val EXTRA_QUERY = "com.ksk.quicksearch.extra.QUERY"
    }
}
