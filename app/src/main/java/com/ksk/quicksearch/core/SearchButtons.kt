package com.ksk.quicksearch.core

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
 *  - 10개 이하면 전부 보이고, 11개 이상이면 접힌 상태에서 위 10개만 보이며 그 아래에 `···` 버튼이 붙습니다.
 *    빈 공간도 한 칸으로 세어 이 계산에 함께 들어갑니다(레일 높이를 넘지 않도록).
 *  - `···`를 누르면 [expanded]가 켜져 나머지가 펼쳐지고, 다시 누르면 접힙니다.
 *  - v1.2.3부터는 설정에서 켠 '검색 가능 앱'이 고정 버튼 뒤에 붙습니다([rail]).
 *    그 버튼의 id는 `app:<패키지명>` 모양입니다([appId] · [packageOf]).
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
    const val SECURE_FOLDER = "securefolder"

    /** 감지된 앱 버튼 id의 앞머리. 뒤에 패키지명이 붙습니다. */
    const val APP_PREFIX = "app:"

    /** 빈 공간 항목 id의 앞머리. 뒤에 고유값이 붙습니다. */
    const val SPACER_PREFIX = "spacer:"

    /** 버튼이 놓이는 순서(위 → 아래). 추가 버튼은 여기 뒤에 붙입니다. */
    val ALL: List<String> = listOf(GOOGLE, MAP, STOCK, SHOP, LAW, PICKLE, SECURE_FOLDER)

    /**
     * 접힌 상태에서 보이는 버튼 수(v1.2.3: 4 → 10).
     * 10개까지는 `···` 없이 우측 레일에 전부 바로 보입니다.
     */
    const val COLLAPSED_VISIBLE = 10

    /** 레일 버튼 하나의 지름(dp). v1.2.3부터 10개까지 쌓을 수 있게 34dp. */
    const val RAIL_BUTTON_SIZE_DP = 34

    /** 레일의 오른쪽 여백(dp). */
    const val RAIL_END_DP = 8

    /** v1.2.5: 결과 카드와 레일 사이에 두는 여유(dp). */
    const val RAIL_CLEARANCE_DP = 10

    /**
     * v1.2.5: 레일이 떠 있는 검색 화면에서 결과 카드가 비워 둘 오른쪽 폭(dp).
     * = 버튼 34dp + 오른쪽 여백 8dp + 여유 10dp = 52dp.
     *
     * 이만큼 비워 두어야 연락처 결과의 전화·문자·카톡 버튼이 세로 아이콘 밑에 깔리지 않고
     * 왼쪽으로 당겨져 눌리기 편합니다.
     */
    const val RESULT_END_INSET_DP = RAIL_BUTTON_SIZE_DP + RAIL_END_DP + RAIL_CLEARANCE_DP

    /** 설정에서 켜 둔 고정 버튼 id를 [ALL] 순서대로 돌려줍니다. */
    fun active(
        google: Boolean,
        map: Boolean,
        stock: Boolean,
        shop: Boolean,
        law: Boolean = false,
        pickle: Boolean = false,
        secureFolder: Boolean = false
    ): List<String> {
        val enabled = mapOf(
            GOOGLE to google,
            MAP to map,
            STOCK to stock,
            SHOP to shop,
            LAW to law,
            PICKLE to pickle,
            SECURE_FOLDER to secureFolder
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
        SECURE_FOLDER -> "솔이 (보안폴더)"
        else -> null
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
            val id = raw.trim()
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

    /** `···` 버튼이 필요한가(= 활성 버튼이 [COLLAPSED_VISIBLE]개를 넘는가). */
    fun showsMore(total: Int): Boolean = total > COLLAPSED_VISIBLE

    /** 지금 보여 줄 버튼 수. 10개 이하이거나 펼친 상태면 전부입니다. */
    fun visibleCount(total: Int, expanded: Boolean): Int {
        val count = total.coerceAtLeast(0)
        if (!showsMore(count)) return count
        return if (expanded) count else COLLAPSED_VISIBLE
    }

    /** `···` 뒤에 숨어 있는 버튼 수(접힌 상태에서만 0보다 큽니다). */
    fun hiddenCount(total: Int, expanded: Boolean): Int =
        total.coerceAtLeast(0) - visibleCount(total, expanded)
}
