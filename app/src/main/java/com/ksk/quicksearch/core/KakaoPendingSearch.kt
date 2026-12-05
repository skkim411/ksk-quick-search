package com.ksk.quicksearch.core

import android.os.SystemClock

/**
 * 카톡 자동 입력을 위한 **단발성 대기 검색어** (v1.1.3).
 *
 * 퀵서치에서 카톡 버튼을 누른 직후에만 아주 짧은 동안(기본 15초) 값을 들고 있습니다.
 *
 *  - [setPending] : 카톡 버튼이 이름을 클립보드에 복사한 직후 호출
 *  - [peekValid]  : 접근성 서비스가 카톡 화면 이벤트를 받을 때마다 확인(값은 지우지 않음)
 *  - [clear]      : 검색창에 이름을 실제로 입력했을 때 호출
 *
 * 값이 없거나 15초가 지났으면 `null`을 돌려주므로, 평소에 성국님이 카톡을 열 때는
 * 접근성 서비스가 화면을 읽지도 건드리지도 않습니다.
 */
object KakaoPendingSearch {

    /** 퀵서치에서 카톡 버튼을 누른 뒤 이 시간 안에만 자동 입력합니다. */
    const val MAX_AGE_MS = 15_000L

    private var pending: String? = null
    private var setAt: Long = 0L

    /**
     * 시간을 읽는 자리. 앱에서는 부팅 후 경과 시간([SystemClock.elapsedRealtime])을 그대로 쓰고,
     * JVM 검증(T6)에서만 가짜 시계로 바꿔 끼웁니다.
     */
    @Volatile
    var clock: () -> Long = { SystemClock.elapsedRealtime() }

    /** 대기 검색어를 겁니다. 빈 값이면 대신 지웁니다. */
    @Synchronized
    fun setPending(name: String) {
        val value = name.trim()
        if (value.isEmpty()) {
            clear()
            return
        }
        pending = value
        setAt = clock()
    }

    /** 아직 유효한 대기 검색어면 그 값을, 아니면(없음·만료) `null`을 돌려줍니다. */
    @Synchronized
    fun peekValid(maxAgeMs: Long = MAX_AGE_MS): String? {
        val value = pending ?: return null
        val age = clock() - setAt
        // age < 0 은 시계가 뒤로 간 경우라 만료로 봅니다(엉뚱한 자동 입력 방지).
        if (age < 0L || age > maxAgeMs) {
            pending = null
            setAt = 0L
            return null
        }
        return value
    }

    /** 대기 검색어를 지웁니다. */
    @Synchronized
    fun clear() {
        pending = null
        setAt = 0L
    }
}
