package com.ksk.quicksearch.core

import com.ksk.quicksearch.R

/**
 * v1.2.3: 검색창 위 오른쪽에 세로로 쌓이는 원형 라인 버튼들의 **구성 규칙**.
 * v1.2.4: 버튼 순서를 설정에서 바꾸고, 아이콘 사이에 **빈 공간**을 넣을 수 있습니다.
 *
 * 화면(SearchScreen)은 이 규칙만 보고 무엇을 몇 개 그릴지 정합니다.
 * 안드로이드 API를 쓰지 않으므로 `testDebugUnitTest`에서 그대로 검증합니다.
 *
 *  - 켜 둔 버튼은 [ALL] 순서대로 위에서 아래로 쌓입니다(구글 → 지도 → 증권 → 쇼핑 → 여울 → 솔이 → 감지된 앱…).
 *  - v1.2.4: 설정에서 저장한 순서([order])가 있으면 그 순서를 먼저 따르고, 거기에 없는 켜진 버튼은
 *    기본 순서대로 뒤에 붙습니다. 설정에서 끈 버튼은 순서에 남아 있어도 그리지 않습니다.
 *  - 빈 공간은 id가 `spacer:<고유값>` 인 항목입니다([SPACER_PREFIX] · [newSpacerId] · [isSpacer]).
 *    켜고 끄는 개념이 없어 순서 목록에 있으면 항상 그려집니다.
 *  - v1.2.8: `···` 더보기 버튼을 없앴습니다. 켜 둔 버튼과 빈 공간은 **항상 전부** 레일에 그려지고,
 *    자리(세로 높이)가 모자라면 버튼 크기를 줄여 다 들어가게 합니다([RailFit]).
 *  - v1.2.3부터는 설정에서 켠 '검색 가능 앱'이 고정 버튼 뒤에 붙습니다([rail]).
 *    그 버튼의 id는 `app:<패키지명>` 모양입니다([appId] · [packageOf]).
 *  - v1.2.8: 버튼 안쪽에는 가능하면 **폰에 설치된 그 앱의 실제 아이콘**을 씁니다([iconPackages]).
 *    미설치이거나 단위 테스트처럼 아이콘을 읽을 수 없는 환경에서는 기존 원형 라인 심볼로 돌아갑니다.
 *  - v1.2.14: 여울·솔이는 폰의 피클 앱 아이콘 대신 **앱에 내장한 캐릭터 아이콘**을 씁니다([builtInIcon]).
 *  - v1.2.23(성국님 "1번 방법으로 솔이를 빼고 그 자리에 넣어줘"): **솔이(보안폴더) 버튼을 빼고 그 자리에
 *    구글 할 일(Google Tasks) 자동 등록 버튼**을 둡니다([GOOGLE_TASKS]). 저장해 둔 순서에 남아 있는
 *    옛 솔이 id 는 [migrate] 가 새 id 로 옮겨, 기존 사용자도 같은 자리에서 구글 할 일을 봅니다.
 *
 * 새 외부 검색 버튼을 붙일 때는 [ALL]에 id를 하나 더 넣고, 화면 쪽 `railSpecs`에
 * 아이콘·색만 적으면 이 확장 규칙에 그대로 얹힙니다. (켜고 끄는 토글은 Prefs에 키를 하나 더 둡니다.)
 */
object SearchButtons {

    const val GOOGLE = "google"
    const val MAP = "map"
    const val STOCK = "stock"
    const val SHOP = "shop"

    /** v1.2.4: 국가법령정보(law.go.kr) 바로 검색. */
    const val LAW = "law_go_kr"
    const val PICKLE = "pickle"

    /**
     * v1.2.23: 검색어를 **구글 할 일(Google Tasks)** 에 등록하는 버튼. v1.2.22까지 솔이(보안폴더)가 있던 자리입니다.
     */
    const val GOOGLE_TASKS = "google_tasks"

    /**
     * v1.2.22까지의 솔이(보안폴더) 버튼 id. 이제 레일에는 없고,
     * 기기에 저장된 옛 버튼 순서를 [migrate] 로 옮길 때만 씁니다.
     */
    const val LEGACY_SECURE_FOLDER = "securefolder"

    /** v1.2.8: 버튼 아이콘을 가져올 앱 패키지 — 구글(크롬) · 네이버 지도 · 국가법령정보 · 유튜브. */
    const val CHROME_PACKAGE = "com.android.chrome"
    const val NAVER_MAP_PACKAGE = "com.nhn.android.nmap"
    const val LAW_PACKAGE = "com.insideinfo.KoreaLawHybrid"
    const val YOUTUBE_PACKAGE = "com.google.android.youtube"

    /** 네이버 증권·쇼핑 전용 앱이 따로 설치돼 있으면 그 아이콘을 씁니다(없으면 기존 심볼). */
    const val NAVER_STOCK_PACKAGE = "com.nhn.android.stock"
    const val NAVER_SHOP_PACKAGE = "com.nhn.android.shopping"

    /** 감지된 앱 버튼 id의 앞머리. 뒤에 패키지명이 붙습니다. */
    const val APP_PREFIX = "app:"

    /** 빈 공간 항목 id의 앞머리. 뒤에 고유값이 붙습니다. */
    const val SPACER_PREFIX = "spacer:"

    /** 버튼이 놓이는 순서(위 → 아래). 추가 버튼은 여기 뒤에 붙입니다. */
    val ALL: List<String> = listOf(GOOGLE, MAP, STOCK, SHOP, LAW, PICKLE, GOOGLE_TASKS)

    /** 레일의 오른쪽 여백(dp). */
    const val RAIL_END_DP = RailFit.END_DP.toInt()

    /** v1.2.5: 결과 카드와 레일 사이에 두는 여유(dp). */
    const val RAIL_CLEARANCE_DP = RailFit.CLEARANCE_DP.toInt()

    /**
     * v1.2.5: 레일이 떠 있는 검색 화면에서 결과 카드가 비워 둘 오른쪽 폭(dp).
     * v1.2.8: 버튼 최대 지름(36dp) + 오른쪽 여백 8dp + 여유 10dp = 54dp.
     *
     * 이만큼 비워 두어야 연락처 결과의 전화·문자·카톡 버튼이 세로 아이콘 밑에 깔리지 않고
     * 왼쪽으로 당겨져 눌리기 편합니다. 버튼이 작아지면 실제 값은 [RailFit.Fit.endInsetDp]를 씁니다.
     */
    const val RESULT_END_INSET_DP = RailFit.MAX_BUTTON_DP.toInt() + RAIL_END_DP + RAIL_CLEARANCE_DP

    /** 설정에서 켜 둔 고정 버튼 id를 [ALL] 순서대로 돌려줍니다. */
    fun active(
        google: Boolean,
        map: Boolean,
        stock: Boolean,
        shop: Boolean,
        law: Boolean = false,
        pickle: Boolean = false,
        googleTasks: Boolean = false
    ): List<String> {
        val enabled = mapOf(
            GOOGLE to google,
            MAP to map,
            STOCK to stock,
            SHOP to shop,
            LAW to law,
            PICKLE to pickle,
            GOOGLE_TASKS to googleTasks
        )
        return ALL.filter { enabled[it] == true }
    }

    /** 고정 버튼 id의 설정 화면 표시 이름. 모르는 id면 null. */
    fun fixedLabel(id: String): String? = when (id) {
        GOOGLE -> "구글 검색"
        MAP -> "네이버 지도"
        STOCK -> "네이버 증권"
        SHOP -> "네이버 쇼핑"
        LAW -> "국가법령정보"
        PICKLE -> "여울 (Pickle)"
        GOOGLE_TASKS -> "구글 할 일"
        else -> null
    }

    /**
     * v1.2.23: 기기에 저장된 옛 버튼 id 를 지금 id 로 옮깁니다.
     * 옛 솔이 버튼 자리는 그대로 구글 할 일 자리가 됩니다(순서 저장값 `securefolder` → `google_tasks`).
     */
    fun migrate(id: String): String {
        val value = id.trim()
        return if (value == LEGACY_SECURE_FOLDER) GOOGLE_TASKS else value
    }

    /** 패키지명 → 레일 버튼 id. */
    fun appId(packageName: String): String = APP_PREFIX + packageName.trim()

    /** 레일 버튼 id → 패키지명. `app:` 로 시작하지 않으면 null. */
    fun packageOf(id: String): String? {
        if (!id.startsWith(APP_PREFIX)) return null
        val pkg = id.removePrefix(APP_PREFIX).trim()
        return pkg.ifEmpty { null }
    }

    /** 빈 공간 항목인가. */
    fun isSpacer(id: String): Boolean = id.trim().startsWith(SPACER_PREFIX)

    /**
     * 새 빈 공간 id. 같은 밀리초에 여러 번 눌러도 겹치지 않도록 [existing]과 비교해 값을 올립니다.
     * (값을 직접 넣을 수 있게 [stamp]를 열어 두어 JVM 테스트에서 그대로 확인합니다.)
     */
    fun newSpacerId(existing: List<String> = emptyList(), stamp: Long = System.currentTimeMillis()): String {
        var value = if (stamp < 0L) 0L else stamp
        var id = SPACER_PREFIX + value
        while (existing.any { it.trim() == id }) {
            value++
            id = SPACER_PREFIX + value
        }
        return id
    }

    /**
     * 화면에 그릴 전체 버튼 id 목록 = 고정 버튼([fixed]) + 감지된 앱 버튼([appPackages]).
     * 빈 패키지와 중복은 버리고, 들어온 순서를 그대로 지킵니다.
     */
    fun rail(fixed: List<String>, appPackages: List<String>): List<String> {
        val out = ArrayList<String>(fixed.size + appPackages.size)
        val seen = HashSet<String>(fixed.size + appPackages.size)
        for (id in fixed) {
            val trimmed = id.trim()
            if (trimmed.isEmpty()) continue
            if (seen.add(trimmed)) out.add(trimmed)
        }
        for (packageName in appPackages) {
            val pkg = packageName.trim()
            if (pkg.isEmpty()) continue
            val id = appId(pkg)
            if (seen.add(id)) out.add(id)
        }
        return out
    }

    /**
     * v1.2.4: 켜진 버튼 목록([ids])에 설정에서 저장한 순서([savedOrder])를 입힙니다.
     *
     *  - [savedOrder]에 있는 id 중 지금 켜져 있는 것과 빈 공간은 그 순서대로 앞에 놓습니다.
     *  - [savedOrder]에 없거나 설정에서 꺼 버린 id는 버리고, 남은 켜진 버튼은 기본 순서대로 뒤에 붙입니다.
     *  - 켜진 버튼이 하나도 없으면 빈 공간만 남아도 아무것도 그리지 않습니다(빈 레일 방지).
     */
    fun order(ids: List<String>, savedOrder: List<String>): List<String> {
        val available = LinkedHashSet<String>()
        ids.map { it.trim() }.filter { it.isNotEmpty() }.forEach { available.add(it) }
        if (available.isEmpty()) return emptyList()

        val out = ArrayList<String>(available.size + savedOrder.size)
        val added = HashSet<String>(available.size + savedOrder.size)
        for (raw in savedOrder) {
            // v1.2.23: 옛 솔이 자리는 구글 할 일 자리로 옮겨 그대로 지킵니다.
            val id = migrate(raw)
            if (id.isEmpty()) continue
            if (!isSpacer(id) && !available.contains(id)) continue
            if (added.add(id)) out.add(id)
        }
        for (id in available) {
            if (added.add(id)) out.add(id)
        }
        return out
    }

    /** [ids]에서 [id]를 [delta]칸 옮긴 새 목록. 범위를 벗어나면 그대로 둡니다. */
    fun move(ids: List<String>, id: String, delta: Int): List<String> {
        val index = ids.indexOf(id)
        if (index < 0 || delta == 0) return ids
        val target = (index + delta).coerceIn(0, ids.size - 1)
        if (target == index) return ids
        val out = ids.toMutableList()
        out.add(target, out.removeAt(index))
        return out
    }

    /** [ids]에서 [id] 하나를 뺀 새 목록. 없으면 그대로 둡니다. */
    fun remove(ids: List<String>, id: String): List<String> =
        if (ids.any { it == id }) ids.filterNot { it == id } else ids

    /**
     * v1.2.8: 버튼 안쪽에 쓸 **실제 앱 아이콘**의 패키지 후보(앞에서부터 시도).
     *
     *  - 구글(크롬) · 네이버 지도 · 유튜브는 각 앱의 아이콘을 그대로 씁니다.
     *  - 네이버 증권·쇼핑은 네이버 앱(`com.nhn.android.search`) 안에서 여는 기능이라,
     *    증권·쇼핑 **전용 앱이 설치돼 있을 때만** 그 아이콘을 쓰고(없으면 기존 차트·장바구니 심볼 유지)합니다.
     *  - 그 밖의 감지된 앱 버튼은 그 앱 자신의 패키지입니다.
     *  - 여울·솔이는 **앱에 내장한 캐릭터 아이콘**([builtInIcon])을 쓰므로 빈 목록입니다(v1.2.14).
     *  - **국가법령정보는 v1.2.10부터 빈 목록**입니다. 공식 앱이 설치돼 있어도 그 앱 아이콘을 쓰지 않고,
     *    언제나 대한민국 정부 상징(태극, `ic_gov_kr`)을 그립니다.
     */
    fun iconPackages(id: String): List<String> = when (id.trim()) {
        GOOGLE -> listOf(CHROME_PACKAGE)
        MAP -> listOf(NAVER_MAP_PACKAGE)
        STOCK -> listOf(NAVER_STOCK_PACKAGE)
        SHOP -> listOf(NAVER_SHOP_PACKAGE)
        // v1.2.10: 국가법령정보는 설치 앱 아이콘을 쓰지 않습니다(정부 상징 고정).
        LAW -> emptyList()
        PICKLE, GOOGLE_TASKS -> emptyList()
        else -> packageOf(id)?.let { listOf(it) } ?: emptyList()
    }

    /**
     * v1.2.14: 여울·솔이 버튼이 쓰는 **앱에 내장한 아이콘 리소스**.
     *
     * v1.2.9~v1.2.13은 폰에 설치된 피클 앱 아이콘(`PackageManager`)을 읽어 색만 입혔습니다. 그래서
     *  - 피클 앱이 없으면 `ㅍ`·`ㄹ` 글자로 돌아가고,
     *  - 삼성 One UI 처럼 스쿼클 마스크가 씌워진 아이콘이 오면 모양이 뭉개졌습니다.
     * 이제는 성국님이 노션 `📥 Raw > 11` 에 올린 **솔이·여울이 캐릭터 아이콘**을 PNG 로 앱에 넣어
     * 그대로 그립니다(원 밖 배경만 투명하게 다듬음). 설치 여부·색 변환과 무관하게 늘 같은 그림입니다.
     *
     * @return 내장 아이콘을 쓰는 버튼이면 그 리소스, 아니면 null.
     */
    fun builtInIcon(id: String): Int? = when (id.trim()) {
        PICKLE -> R.drawable.ic_pickle_yeoul
        else -> null
    }
}
