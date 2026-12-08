package com.ksk.quicksearch.ui

import android.content.Context
import com.ksk.quicksearch.core.Prefs
import com.ksk.quicksearch.core.SearchButtons
import com.ksk.quicksearch.index.AppIndexer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * v1.2.10: 앱이 뜨는 **즉시** 우측 버튼 줄에 필요한 것들을 백그라운드에서 미리 읽어 둡니다.
 *
 * 성국님 증상: "앱 실행시 초기화 되어서 그런지 켤 때 아이콘 잔상이 깜빡임".
 *
 * 원인은 검색 화면이 뜨는 동안 (1) 설정을 아직 못 읽어 기본 레일을 먼저 그리고, (2) 버튼 아이콘을
 * 화면 그리는 중에 그때그때 읽었으며, (3) 여울·솔이의 피클 앱 패키지를 화면이 뜬 뒤에 찾았기 때문입니다.
 * 그래서 앱이 뜨자마자 아래 세 가지를 백그라운드에서 준비합니다.
 *
 *  1. 설정([Prefs.settings]) — 검색 화면 첫 프레임부터 실제 버튼 구성·순서로 그립니다.
 *  2. 마지막으로 확인한 아이콘 줄의 절대 위치([Prefs.railAnchor], v1.2.17) — 첫 프레임부터 저장된
 *     자리에 그려, 키보드·검색창과 무관하게 아이콘 줄이 1px도 움직이지 않게 합니다.
 *     (v1.2.11~v1.2.16은 키보드 높이를 기억해 아이콘 줄을 붙잡아 두는 방식을 썼습니다.)
 *  3. 피클 앱 패키지([AppIndexer.pickleIconPackage]) — 여울·솔이 버튼을 **누를 때** 여는 앱을 찾는 값입니다.
 *     v1.2.14부터 버튼 아이콘은 앱에 내장한 그림을 쓰므로 아이콘 준비에는 필요 없지만, 첫 탭이 빨라지게 남겨 둡니다.
 *  4. 아이콘([AppIconStore.preload]) — 설치 앱 아이콘을 미리 읽어, 첫 프레임부터 바로 그립니다.
 *
 * 모두 실패해도 화면은 예전처럼 동작합니다(읽지 못한 아이콘은 검색 화면이 다시 시도).
 */
object RailWarmup {

    /** 화면 그리기를 막지 않도록 앱 수명 동안 쓰는 백그라운드 작업 범위. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun warm(context: Context) {
        val app = context.applicationContext
        // v1.2.17: 아이콘 줄의 저장된 절대 위치는 화면이 그려지기 전(첫 프레임)에 바로 써야 해서 여기서
        //  동기로 한 번 읽어 둡니다(SharedPreferences — 작은 값 세 개라 앱 시작을 막지 않습니다).
        runCatching { Prefs.primeRailAnchor(app) }
        scope.launch {
            val settings = runCatching { Prefs.settings(app) }.getOrNull()
            runCatching { AppIndexer.pickleIconPackage(app) }

            val packages = ArrayList<String>(8)
            // 고정 버튼이 쓰는 앱 아이콘(크롬 · 네이버 지도 · 증권 · 쇼핑 등).
            for (id in SearchButtons.ALL) packages.addAll(SearchButtons.iconPackages(id))
            // 설정에서 켜 둔 검색 앱 버튼.
            settings?.searchApps?.forEach { packages.add(it.packageName) }

            runCatching { AppIconStore.preload(app, packages.distinct()) }
        }
    }
}
