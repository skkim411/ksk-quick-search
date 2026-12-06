package com.ksk.quicksearch.core

import com.ksk.quicksearch.index.AppIndexer

/**
 * v1.2.3: 우측 레일의 **여울(메인 Pickle)** · **솔이(보안폴더)** 버튼이 여는 대상을 찾습니다.
 *
 *  - 여울: 설치 앱 중 라벨이 `Pickle` 인 앱. 라벨은 기기 언어에 따라 달라질 수 있어
 *    정확히 같은 이름 → 이름이 Pickle 로 시작 → 이름에 Pickle 포함 → 패키지명에 pickle 포함
 *    순서로 찾습니다. 안드로이드 API를 쓰지 않는 순수 함수라 JVM 테스트로 확인합니다.
 *  - 솔이: 삼성 녹스(Knox) 보안폴더는 격리 프로필이라 바깥에서 내부 Pickle 앱을 직접 실행할 수
 *    없습니다. 그래서 보안폴더 자체의 런처 인텐트를 엽니다([SECURE_FOLDER_PACKAGE]).
 */
object PickleApps {

    /** 삼성 보안폴더 앱의 패키지명. */
    const val SECURE_FOLDER_PACKAGE = "com.samsung.knox.securefolder"

    /** 라벨이 이 이름이면 메인 Pickle 앱으로 봅니다(대소문자 무시). */
    const val PICKLE_LABEL = "pickle"

    /** 기기 언어가 한글일 때 앱 이름이 '피클'로 보이는 경우도 같은 앱으로 봅니다. */
    const val PICKLE_LABEL_KO = "피클"

    /** 알려진 Pickle 패키지 후보(라벨을 읽지 못했을 때만 씀). */
    val KNOWN_PACKAGES: List<String> = listOf(
        "com.pickle",
        "com.pickle.app",
        "com.pickle.android",
        "ai.pickle",
        "ai.pickle.app"
    )

    /**
     * 설치 앱 목록에서 메인 Pickle 앱의 패키지명을 찾습니다. 없으면 null.
     *
     * @param apps [AppIndexer.installedApps] 결과(런처로 실행 가능한 앱).
     * @param selfPackage 자기 자신(올인원)은 제외합니다.
     */
    fun findPackage(apps: List<AppIndexer.InstalledApp>, selfPackage: String = ""): String? {
        val candidates = apps.filter { it.packageName.isNotBlank() && it.packageName != selfPackage }
        val labeled = candidates.filter { labelScore(it.label) > 0 }
        if (labeled.isNotEmpty()) {
            return labeled.maxByOrNull { labelScore(it.label) }?.packageName
        }
        val byPackage = candidates.firstOrNull { app ->
            val pkg = app.packageName.lowercase()
            KNOWN_PACKAGES.any { pkg == it } || pkg.contains("pickle")
        }
        return byPackage?.packageName
    }

    /**
     * 라벨이 Pickle 앱을 얼마나 가리키는지(0이면 아님).
     * 3 = 정확히 `Pickle`(또는 한글 `피클`), 2 = 그 이름으로 시작, 1 = 이름 안에 포함.
     */
    fun labelScore(label: String): Int {
        val value = label.trim().lowercase()
        if (value.isEmpty()) return 0
        val names = listOf(PICKLE_LABEL, PICKLE_LABEL_KO)
        return when {
            names.any { value == it } -> 3
            names.any { value.startsWith(it) } -> 2
            names.any { value.contains(it) } -> 1
            else -> 0
        }
    }
}
