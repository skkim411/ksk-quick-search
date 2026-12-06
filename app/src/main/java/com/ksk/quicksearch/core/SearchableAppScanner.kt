package com.ksk.quicksearch.core

import java.net.URLEncoder

/**
 * v1.2.3: 설치 앱 중 **'검색 바로가기'를 받아 주는 앱**을 찾아 레일 버튼 후보로 만듭니다.
 *
 * 세 갈래로 훑습니다.
 *  1. `ACTION_SEARCH` + `CATEGORY_DEFAULT` 에 응답하는 앱 — 검색어를 `SearchManager.QUERY` 로 받습니다.
 *  2. `ACTION_WEB_SEARCH` 에 응답하는 앱 — 역시 `SearchManager.QUERY` 를 받습니다.
 *  3. 주요 딥링크 후보([DEEP_LINKS])에 응답하는 앱 — 검색어를 URL 에 넣어 넘깁니다.
 *
 * 안드로이드 API 를 쓰지 않는 부분([DEEP_LINKS] · [isExcluded] · [merge] · [encodeQuery] · [searchUri] ·
 * [initial])은 순수 함수/상수라 `testDebugUnitTest` 에서 그대로 검증합니다.
 * 실제 스캔만 [scan] 이 `PackageManager` 로 합니다.
 */
object SearchableAppScanner {

    /** 검색어를 앱에 넘기는 방식(설정 화면 배지에 그대로 씁니다). */
    object Mode {
        const val ACTION_SEARCH = "ACTION_SEARCH"
        const val ACTION_WEB_SEARCH = "ACTION_WEB_SEARCH"
        const val DEEP_LINK = "딥링크"
    }

    /**
     * 감지된 검색 가능 앱 한 건.
     *
     * @param label 앱 이름(설정 화면·버튼 글자에 씀)
     * @param packageName 패키지명(버튼 id `app:<패키지명>` 의 재료)
     * @param mode [Mode] 중 하나
     * @param deepLink 딥링크 템플릿. `%s` 자리에 검색어가 들어갑니다. 없으면 빈 문자열.
     */
    data class App(
        val label: String,
        val packageName: String,
        val mode: String,
        val deepLink: String = ""
    ) {
        /** 설정 화면 배지에 쓸 짧은 이름. */
        val modeLabel: String
            get() = when (mode) {
                Mode.ACTION_SEARCH -> "ACTION_SEARCH"
                Mode.ACTION_WEB_SEARCH -> "ACTION_WEB_SEARCH"
                else -> Mode.DEEP_LINK
            }
    }

    /**
     * 딥링크 후보.
     *
     * @param template `%s` 가 검색어 자리입니다. `%s` 가 없으면 앱만 열고 검색어는 클립보드에 복사합니다.
     */
    data class DeepLinkCandidate(
        val label: String,
        val packageName: String,
        val template: String
    )

    /** v1.2.3 후보 딥링크 6종(성국님 지시 목록 그대로). */
    val DEEP_LINKS: List<DeepLinkCandidate> = listOf(
        DeepLinkCandidate("YouTube", "com.google.android.youtube", "vnd.youtube://results?search_query=%s"),
        DeepLinkCandidate("쿠팡", "com.coupang.mobile", "coupang://search?q=%s"),
        DeepLinkCandidate("네이버", "com.nhn.android.search", "naversearchapp://"),
        DeepLinkCandidate("X", "com.twitter.android", "twitter://search?query=%s"),
        DeepLinkCandidate("당근", "com.towneers.www", "daangn://"),
        DeepLinkCandidate("인스타그램", "com.instagram.android", "instagram://")
    )

    /**
     * 이미 고정 버튼으로 있는 앱 — 감지 목록에서 뺍니다(중복 방지).
     * 크롬(구글 검색) · 네이버 앱(증권·쇼핑) · 네이버 지도 · 구글 앱.
     */
    val FIXED_BUTTON_PACKAGES: Set<String> = setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "com.nhn.android.search",
        "com.nhn.android.nmap",
        "com.google.android.googlequicksearchbox",
        "com.google.android.apps.search.lens"
    )

    /** 패키지명이 제외 대상인가(고정 버튼 앱 · 시스템 리졸버 · 자기 자신은 호출부에서 따로). */
    fun isExcluded(packageName: String, excluded: Set<String> = FIXED_BUTTON_PACKAGES): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return true
        if (pkg == "android") return true
        return excluded.any { it.lowercase() == pkg }
    }

    /**
     * 감지 결과 정리: 패키지명 기준 중복 제거(먼저 온 방식이 이김) 후 이름순.
     * 스캔은 `ACTION_SEARCH → ACTION_WEB_SEARCH → 딥링크` 순서로 모으므로 우선순위가 그대로 지켜집니다.
     */
    fun merge(candidates: List<App>): List<App> {
        val seen = LinkedHashMap<String, App>()
        for (candidate in candidates) {
            val pkg = candidate.packageName.trim()
            if (pkg.isEmpty()) continue
            val current = seen[pkg]
            if (current == null) {
                seen[pkg] = candidate.copy(packageName = pkg)
            } else if (current.label == pkg && candidate.label != pkg) {
                // 이름을 못 읽어 패키지명으로 채워 둔 항목은, 이름이 있는 항목으로 바꿉니다.
                seen[pkg] = candidate.copy(packageName = pkg)
            }
        }
        return seen.values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    /** 검색어 URL 인코딩(공백은 `%20`). */
    fun encodeQuery(query: String): String =
        URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")

    /**
     * 딥링크 템플릿에 검색어를 넣은 주소.
     * 템플릿에 `%s` 가 없으면 검색어를 넘길 수 없으므로 null(앱만 엽니다).
     */
    fun searchUri(template: String, query: String): String? {
        val value = template.trim()
        if (value.isEmpty() || !value.contains("%s")) return null
        return value.replace("%s", encodeQuery(query))
    }

    /** 앱 이름의 첫 글자(버튼에 그릴 글자). 비어 있으면 `?`. */
    fun initial(label: String): String {
        val value = label.trim()
        if (value.isEmpty()) return "?"
        return value.substring(0, 1).uppercase()
    }

    /**
     * 실제 기기 스캔. `QUERY_ALL_PACKAGES` 권한(매니페스트)이 있어야 전체 설치 앱을 봅니다.
     * 실패해도 예외를 밖으로 던지지 않고 빈 목록을 돌려줍니다.
     */
    fun scan(context: android.content.Context): List<App> {
        val pm = context.packageManager
        val self = context.packageName
        val raw = ArrayList<App>()

        fun collect(intent: android.content.Intent, mode: String, deepLink: String = "") {
            val resolved = try {
                pm.queryIntentActivities(intent, android.content.pm.PackageManager.MATCH_ALL)
            } catch (t: Throwable) {
                try {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(intent, 0)
                } catch (t2: Throwable) {
                    emptyList()
                }
            }
            for (info in resolved) {
                val pkg = info.activityInfo?.packageName?.trim().orEmpty()
                if (pkg.isEmpty() || pkg == self || isExcluded(pkg)) continue
                val label = try {
                    info.loadLabel(pm)?.toString()?.trim().orEmpty()
                } catch (t: Throwable) {
                    ""
                }
                raw.add(App(label.ifEmpty { pkg }, pkg, mode, deepLink))
            }
        }

        // 1) ACTION_SEARCH
        collect(
            android.content.Intent(android.content.Intent.ACTION_SEARCH)
                .addCategory(android.content.Intent.CATEGORY_DEFAULT),
            Mode.ACTION_SEARCH
        )
        // 2) ACTION_WEB_SEARCH
        collect(
            android.content.Intent(android.content.Intent.ACTION_WEB_SEARCH)
                .addCategory(android.content.Intent.CATEGORY_DEFAULT),
            Mode.ACTION_WEB_SEARCH
        )
        // 3) 딥링크 후보 — 실제로 응답하는 앱만 담습니다.
        for (candidate in DEEP_LINKS) {
            val probe = candidate.template.replace("%s", "test")
            val intent = android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse(probe)
            )
            val info = try {
                pm.resolveActivity(intent, android.content.pm.PackageManager.MATCH_ALL)
            } catch (t: Throwable) {
                null
            } ?: continue
            val pkg = info.activityInfo?.packageName?.trim().orEmpty()
            if (pkg.isEmpty() || pkg == self || isExcluded(pkg)) continue
            val label = try {
                info.loadLabel(pm)?.toString()?.trim().orEmpty()
            } catch (t: Throwable) {
                ""
            }
            raw.add(App(label.ifEmpty { candidate.label }, pkg, Mode.DEEP_LINK, candidate.template))
        }

        return merge(raw)
    }
}
