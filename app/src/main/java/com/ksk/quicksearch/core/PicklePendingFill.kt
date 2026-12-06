package com.ksk.quicksearch.core

import android.os.SystemClock

/**
 * v1.2.4: 여울(일반 영역 Pickle) 버튼이 남기는 **단발성 자동 입력·전송 대기열**.
 *
 * 퀵서치에서 여울 버튼을 눌러 검색어를 클립보드에 복사한 직후, 아주 짧은 동안(기본 8초)만
 * "이 검색어를 Pickle 입력창에 넣고 보내기까지 해 달라"는 요청을 들고 있습니다.
 * 접근성 서비스([com.ksk.quicksearch.access.KakaoAssistService])는 Pickle 창 이벤트를 받을 때만
 * 이 대기열을 보고, 값이 없거나 시간이 지났으면 화면을 읽지도 건드리지도 않습니다.
 *
 *  - [setPending] : 여울 버튼이 클립보드에 복사한 직후 호출
 *  - [peekFor]    : 접근성 서비스가 창 이벤트를 받을 때 대상 패키지인지 함께 확인
 *  - [clear]      : 입력과 전송을 한 번 처리한 직후(중복 전송 방지) 또는 대상이 아닐 때
 *
 * 패키지 판단([matchesPackage])은 안드로이드 API를 쓰지 않는 순수 함수라 JVM 테스트로 확인합니다.
 */
object PicklePendingFill {

    /** 여울 버튼을 누른 뒤 이 시간 안에만 자동 입력합니다. */
    const val DEFAULT_TIMEOUT_MS = 8_000L

    /** 대기 중인 요청 한 건. */
    data class Pending(
        /** 입력할 검색어(앞뒤 공백 제거). */
        val text: String,
        /** 퀵서치가 찾아 둔 Pickle 패키지. 못 찾았으면 빈 목록이고, 그때는 이름에 pickle 이 든 패키지를 씁니다. */
        val packageNames: List<String>,
        /** 입력 뒤 전송 버튼까지 눌러 줄지. */
        val autoSend: Boolean,
        /** 요청을 건 시각([clock] 기준). */
        val setAt: Long
    )

    /**
     * 시간을 읽는 자리. 앱에서는 부팅 후 경과 시간([SystemClock.elapsedRealtime])을 그대로 쓰고,
     * JVM 검증에서만 가짜 시계로 바꿔 끼웁니다.
     */
    @Volatile
    var clock: () -> Long = { SystemClock.elapsedRealtime() }

    private var pending: Pending? = null

    /**
     * 대기열을 겁니다. 빈 검색어면 대신 지우고 `null`을 돌려줍니다.
     * [packageName]은 퀵서치가 찾은 Pickle 패키지(없으면 null)입니다.
     */
    @Synchronized
    fun setPending(
        text: String,
        packageName: String? = null,
        autoSend: Boolean = true,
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
        val request = Pending(value, names, autoSend, now)
        pending = request
        return request
    }

    /** 아직 유효한 요청이면 그대로, 없거나 [timeoutMs]가 지났으면 `null`. */
    @Synchronized
    fun peek(timeoutMs: Long = DEFAULT_TIMEOUT_MS): Pending? {
        val request = pending ?: return null
        val age = clock() - request.setAt
        // age < 0 은 시계가 뒤로 간 경우라 만료로 봅니다(엉뚱한 자동 입력 방지).
        if (age < 0L || age > timeoutMs) {
            pending = null
            return null
        }
        return request
    }

    /** [packageName] 창이 대상일 때만 요청을 돌려줍니다. 그 밖에는 `null`. */
    @Synchronized
    fun peekFor(packageName: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): Pending? {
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
     *  - 퀵서치가 찾아 둔 Pickle 패키지와 같으면 대상
     *  - 아니어도 패키지명에 `pickle`이 들어 있으면 대상(라벨·패키지명이 다른 기기 대비)
     */
    fun matchesPackage(packageName: String, known: List<String> = emptyList()): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return false
        if (known.any { it.trim().equals(pkg, ignoreCase = true) }) return true
        return pkg.contains("pickle")
    }
}
