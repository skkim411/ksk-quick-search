package com.ksk.quicksearch.index

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.ksk.quicksearch.core.Kind
import com.ksk.quicksearch.core.PickleApps
import com.ksk.quicksearch.data.HitSeed

/**
 * 설치 앱 색인 (v1.1.5).
 *
 * 홈 화면에서 **실행할 수 있는 앱**(ACTION_MAIN + CATEGORY_LAUNCHER)을 모두 찾아
 * 앱 이름 · 패키지 이름 · 사용자 단축어를 검색 대상으로 넣습니다. 자기 자신은 제외합니다.
 *
 * 사용자가 정한 단축어(`packageName -> alias`, 예: `com.kakao.talk -> ㅋ`)는
 * 색인의 `extra` 에 담아 두고, 검색할 때 단축어가 검색어와 같거나 접두 일치하면
 * 그 앱을 앱 섹션 맨 위로 올립니다([aliasMatches]).
 *
 * 안드로이드 API를 직접 만지지 않는 부분([seeds] · [aliasMatches])은 순수 함수라
 * JVM 단위 테스트로 그대로 확인합니다.
 */
object AppIndexer {

    /** 설치 앱 한 건. */
    data class InstalledApp(val label: String, val packageName: String)

    /**
     * 실행 가능한 앱 목록(이름순). `queryIntentActivities` 는 Android 11+ 의 패키지 가시성
     * 필터를 타므로 매니페스트의 `QUERY_ALL_PACKAGES` 권한과 함께 씁니다.
     */
    fun installedApps(context: Context): List<InstalledApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        } catch (t: Throwable) {
            try {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            } catch (t2: Throwable) {
                emptyList()
            }
        }
        val self = context.packageName
        val seen = HashSet<String>(resolved.size * 2)
        val out = ArrayList<InstalledApp>(resolved.size)
        for (info in resolved) {
            val packageName = info.activityInfo?.packageName?.trim().orEmpty()
            if (packageName.isEmpty() || packageName == self) continue
            if (!seen.add(packageName)) continue // 같은 패키지의 런처 액티비티가 여럿이면 한 번만
            val label = try {
                info.loadLabel(pm).toString().trim()
            } catch (t: Throwable) {
                ""
            }
            out.add(InstalledApp(label.ifEmpty { packageName }, packageName))
        }
        out.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
        return out
    }

    /** v1.2.10: 설치 앱 목록에서 메인 Pickle 앱 패키지를 기억한다(프로세스 수명 동안). */
    private val picklePackageValue = java.util.concurrent.atomic.AtomicReference<String?>(null)
    private val picklePackageKnown = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * v1.2.9: 여울·솔이 버튼에 쓸 **피클 앱 원본 아이콘**의 패키지명.
     *
     * 여울 버튼이 여는 앱(일반 영역에 설치된 Pickle)과 같은 앱이고, 솔이(보안폴더)도 원본 아이콘이
     * 같으므로 둘 다 이 패키지의 아이콘을 씁니다. 피클 앱이 없으면 null 입니다.
     *
     * v1.2.10: 설치 앱 전체를 훑는 무거운 조회라, 한 번 찾으면 프로세스가 끝날 때까지 기억합니다.
     * 앱을 켜자마자 백그라운드에서 한 번 부르면 화면은 [cachedPickleIconPackage] 로 **첫 프레임부터**
     * 같은 값을 쓰므로, `ㅍ`·`ㄹ` 이 잠깐 보였다가 피클 아이콘으로 바뀌는 잔상이 생기지 않습니다.
     */
    fun pickleIconPackage(context: Context): String? {
        if (picklePackageKnown.get()) return picklePackageValue.get()
        val found = PickleApps.findPackage(installedApps(context), selfPackage = context.packageName)
        picklePackageValue.set(found)
        picklePackageKnown.set(true)
        return found
    }

    /** v1.2.10: 이미 찾아 둔 피클 앱 패키지(찾기 전이면 null). 화면 그리는 중에 불러도 됩니다. */
    fun cachedPickleIconPackage(): String? =
        if (picklePackageKnown.get()) picklePackageValue.get() else null

    /** v1.2.10: 피클 앱 패키지를 이미 찾아 봤는가(찾기 전과 미설치를 구분). */
    fun isPickleIconPackageKnown(): Boolean = picklePackageKnown.get()

    /** v1.2.10: 기억한 피클 패키지를 지웁니다(테스트·설치 변경 반영용). */
    fun forgetPickleIconPackage() {
        picklePackageValue.set(null)
        picklePackageKnown.set(false)
    }

    /**
     * 앱 목록 + 단축어 → 색인 씨앗.
     * - 제목: 앱 이름, 부제: `앱` 또는 `앱 · 단축어 ㅋ`
     * - 본문: 이름 · 패키지 · 단축어 (패키지 이름 일부로도 찾히게)
     * - ref: 패키지 이름(누르면 바로 실행), extra: 단축어
     */
    fun seeds(apps: List<InstalledApp>, aliases: Map<String, String>): List<HitSeed> {
        val out = ArrayList<HitSeed>(apps.size)
        for (app in apps) {
            val packageName = app.packageName.trim()
            if (packageName.isEmpty()) continue
            val label = app.label.trim().ifEmpty { packageName }
            val alias = normalizeAlias(aliases[packageName].orEmpty())
            out.add(
                HitSeed(
                    sourceKey = "app:$packageName",
                    title = label,
                    subtitle = subtitleOf(alias),
                    body = bodyOf(label, packageName, alias),
                    ref = packageName,
                    extra = alias,
                    modified = 0L
                )
            )
        }
        return out
    }

    /** 부제: 단축어가 있으면 `앱 · 단축어 ㅋ`, 없으면 `앱`. */
    fun subtitleOf(alias: String): String =
        if (alias.isEmpty()) Kind.label(Kind.APP) else Kind.label(Kind.APP) + " · 단축어 " + alias

    /** 검색 본문: 이름 · 패키지 · 단축어. */
    fun bodyOf(label: String, packageName: String, alias: String): String {
        val sb = StringBuilder(label.length + packageName.length + alias.length + 8)
        if (label.isNotEmpty()) sb.append(label)
        if (packageName.isNotEmpty()) {
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(packageName)
        }
        if (alias.isNotEmpty()) {
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(alias)
        }
        return sb.toString()
    }

    /** 단축어 정리: 앞뒤 공백 제거. 탭·줄바꿈은 저장 형식을 깨므로 없앱니다. */
    fun normalizeAlias(alias: String): String {
        if (alias.isEmpty()) return ""
        val sb = StringBuilder(alias.length)
        for (c in alias) {
            if (c == '\n' || c == '\r' || c == '\t') continue
            sb.append(c)
        }
        return sb.toString().trim()
    }

    /**
     * 앱 정렬 비교 (v1.1.5, 순수 함수).
     *
     *  1. 단축어가 맞은 앱이 먼저 ([aliasHit])
     *  2. 제목이 맞은 앱이 먼저 ([titleHit])
     *  3. 최근에 연 앱이 먼저 ([lastUsed])
     *  4. 최근에 바뀐 앱이 먼저 ([modified])
     */
    fun compareRank(
        aliasHitA: Boolean,
        titleHitA: Boolean,
        lastUsedA: Long,
        modifiedA: Long,
        aliasHitB: Boolean,
        titleHitB: Boolean,
        lastUsedB: Long,
        modifiedB: Long
    ): Int {
        if (aliasHitA != aliasHitB) return if (aliasHitA) -1 else 1
        if (titleHitA != titleHitB) return if (titleHitA) -1 else 1
        if (lastUsedA != lastUsedB) return if (lastUsedA > lastUsedB) -1 else 1
        if (modifiedA != modifiedB) return if (modifiedA > modifiedB) -1 else 1
        return 0
    }

    /**
     * 단축어가 검색어와 맞는가.
     *
     *  - 정확히 같거나 (`ㅋ` == `ㅋ`)
     *  - 단축어가 검색어로 시작하거나 (`은행`.startsWith(`은`))
     *  - 검색어가 단축어로 시작할 때 (`ㅋㅋㅋ`.startsWith(`ㅋ`))
     *
     * 두 문자열 모두 공백 제거·소문자화한 값으로 비교합니다.
     */
    fun aliasMatches(alias: String, query: String): Boolean {
        val a = alias.trim().lowercase()
        val q = query.trim().lowercase()
        if (a.isEmpty() || q.isEmpty()) return false
        return a == q || a.startsWith(q) || q.startsWith(a)
    }
}
