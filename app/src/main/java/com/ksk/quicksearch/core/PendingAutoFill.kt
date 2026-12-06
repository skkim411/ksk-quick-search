package com.ksk.quicksearch.core

import android.os.SystemClock

/**
 * v1.2.4 → v1.2.5: 우측 레일 버튼이 남기는 **단발성 자동 입력 대기열**.
 *
 * 처음에는 여울(일반 영역 Pickle) 전용([PicklePendingFill])이었는데, v1.2.5에서 국가법령정보
 * 공식 앱(`com.insideinfo.KoreaLawHybrid`)까지 같은 접근성 서비스로 입력하게 되면서
 * **대상 패키지와 버튼 동작을 함께 들고 있는 범용 대기열**로 넓혔습니다.
 *
 * 퀵서치에서 버튼을 눌러 검색어를 클립보드에 복사한 직후, 아주 짧은 동안만
 * "이 검색어를 대상 앱 입력창에 넣고, 필요하면 전송·검색 버튼까지 눌러 달라"는 요청을 들고 있습니다.
 * 접근성 서비스([com.ksk.quicksearch.access.KakaoAssistService])는 대상 창 이벤트를 받을 때만
 * 이 대기열을 보고, 값이 없거나 시간이 지났으면 화면을 읽지도 건드리지도 않습니다.
 *
 *  - [submit]  : 버튼이 클립보드에 복사한 직후 호출
 *  - [peekFor] : 접근성 서비스가 창 이벤트를 받을 때 대상 패키지인지 함께 확인
 *  - [clear]   : 입력과 버튼 클릭을 한 번 처리한 직후(중복 입력 방지)
 *
 * 패키지 판단([matchesPackage])은 안드로이드 API를 쓰지 않는 순수 함수라 JVM 테스트로 확인합니다.
 */
object PendingAutoFill {

    /** 여울(Pickle) 버튼을 누른 뒤 이 시간 안에만 자동 입력합니다. */
    const val DEFAULT_TIMEOUT_MS = 8_000L

    /** 국가법령정보 앱은 첫 화면(하이브리드 웹뷰)이 뜨는 데 시간이 걸려 조금 더 기다립니다. */
    const val APP_TIMEOUT_MS = 15_000L

    /** 입력창에 글을 넣은 뒤 어떤 버튼을 눌러 줄지. */
    enum class Action {
        /** 입력만 하고 아무 버튼도 누르지 않습니다. */
        NONE,

        /** `보내기` · `전송` · `Send` 로 읽히는 전송 버튼을 누릅니다(여울). */
        SEND,

        /** `검색` · `Search` 로 읽히는 검색 버튼을 누릅니다(국가법령정보 앱). */
        SEARCH
    }

    /** 대기 중인 요청 한 건. */
    data class Pending(
        /** 입력할 검색어(앞뒤 공백 제거). */
        val text: String,
        /** 대상 앱 패키지 목록. 비어 있으면 이름에 `pickle` 이 든 패키지를 씁니다. */
        val packageNames: List<String>,
        /** 입력 뒤 눌러 줄 버튼. */
        val action: Action = Action.SEND,
        /** 이 시간이 지나면 요청을 버립니다. */
        val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        /** 요청을 건 시각([clock] 기준). */
        val setAt: Long
    ) {
        /** 입력 뒤 버튼까지 눌러 줄 요청인가(이전 이름과의 호환용). */
        val autoSend: Boolean get() = action != Action.NONE
    }

    /**
     * 시간을 읽는 자리. 앱에서는 부팅 후 경과 시간([SystemClock.elapsedRealtime])을 그대로 쓰고,
     * JVM 검증에서만 가짜 시계로 바꿔 끼웁니다.
     */
    @Volatile
    var clock: () -> Long = { SystemClock.elapsedRealtime() }

    private var pending: Pending? = null

    /**
     * 대기열을 겁니다. 빈 검색어면 대신 지우고 `null`을 돌려줍니다.
     * [packageName]은 대상 앱 패키지(없으면 null)입니다.
     */
    @Synchronized
    fun submit(
        text: String,
        packageName: String? = null,
        action: Action = Action.SEND,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        now: Long = clock()
    ): Pending? {
        val value = text.trim()
        if (value.isEmpty()) {
            clear()
            return null
        }
        val names = ArrayList<String>(1)
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isNotEmpty()) names.add(pkg)
        val request = Pending(
            text = value,
            packageNames = names,
            action = action,
            timeoutMs = if (timeoutMs > 0L) timeoutMs else DEFAULT_TIMEOUT_MS,
            setAt = now
        )
        pending = request
        return request
    }

    /** 아직 유효한 요청이면 그대로, 없거나 [timeoutMs]가 지났으면 `null`. */
    @Synchronized
    fun peek(timeoutMs: Long? = null): Pending? {
        val request = pending ?: return null
        val limit = timeoutMs ?: request.timeoutMs
        val age = clock() - request.setAt
        // age < 0 은 시계가 뒤로 간 경우라 만료로 봅니다(엉뚱한 자동 입력 방지).
        if (age < 0L || age > limit) {
            pending = null
            return null
        }
        return request
    }

    /** [packageName] 창이 대상일 때만 요청을 돌려줍니다. 그 밖에는 `null`. */
    @Synchronized
    fun peekFor(packageName: String, timeoutMs: Long? = null): Pending? {
        val request = peek(timeoutMs) ?: return null
        return if (matchesPackage(packageName, request.packageNames)) request else null
    }

    /** 대기열을 비웁니다. */
    @Synchronized
    fun clear() {
        pending = null
    }

    /**
     * [packageName]이 이 요청의 대상인가.
     *  - 대상 패키지를 알고 있으면 **그 패키지와 정확히 같을 때만** 대상입니다.
     *    (국가법령정보 요청이 엉뚱하게 Pickle 창에 입력되는 일을 막습니다.)
     *  - 대상 패키지를 못 찾았을 때만(목록이 비었을 때) 이름에 `pickle` 이 든 패키지를 대상으로 봅니다.
     */
    fun matchesPackage(packageName: String, known: List<String> = emptyList()): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return false
        val names = known.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (names.isNotEmpty()) return names.contains(pkg)
        return pkg.contains("pickle")
    }
}
