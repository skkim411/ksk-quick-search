package com.ksk.quicksearch.access

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ksk.quicksearch.core.AutoFillRules
import com.ksk.quicksearch.core.KakaoPendingSearch
import com.ksk.quicksearch.core.PendingAutoFill

/**
 * 퀵서치의 **자동 입력 접근성 서비스** (v1.1.3 → v1.2.5).
 *
 * 클래스 이름과 매니페스트 선언은 v1.1.3 그대로라, 성국님이 이미 켜 둔 접근성 권한을 다시 설정할 필요가 없습니다.
 * 안에서 하는 일만 늘었고, **대기열에 값이 있을 때만** 화면을 읽습니다.
 *
 *  1) 카카오톡(`com.kakao.talk`) — 퀵서치에서 카톡 버튼을 누른 뒤 15초([KakaoPendingSearch])
 *     - 화면에 이미 검색용 `EditText`가 있으면 `ACTION_SET_TEXT`로 이름을 넣고 대기를 지웁니다.
 *     - 아직 없으면 contentDescription·viewId에 search가 있는 노드를 찾아 `ACTION_CLICK`(600ms 쿨다운).
 *  2) 여울(Pickle) · 국가법령정보 앱 — 퀵서치에서 여울·법 버튼을 누른 뒤([PendingAutoFill])
 *     - 대상 창이면 입력창(`isEditable`/`EditText`)을 찾아 `ACTION_SET_TEXT`로 넣고(실패하면 `ACTION_FOCUS` + `ACTION_PASTE`),
 *       **200ms 기다린 뒤 화면을 다시 읽어** `보내기`·`전송`(여울) 또는 `검색`(법령 앱)으로 분명히 적힌 버튼을 누릅니다.
 *     - v1.2.5: `녹음`·`마이크`·`음성`·`mic`·`record`·`voice` 가 적힌 노드는 후보에서 아예 빼고,
 *       분명한 버튼이 없으면 **위치로 짐작해 누르지 않고 입력만 남긴 채 끝냅니다**(녹음 버튼 오클릭 원천 차단).
 *     - 중복 입력을 막기 위해 입력·클릭을 한 번 처리한 뒤 대기열을 즉시 비웁니다.
 *
 * 그 밖의 앱·시점에는 이벤트를 받아도 곧바로 돌아가므로 화면을 읽지도 건드리지도 않습니다.
 */
class KakaoAssistService : AccessibilityService() {

    /** 마지막 검색 버튼 클릭 시각(중복 클릭 방지). */
    private var lastClickAt = 0L

    /** 대기 검색어 하나당 검색 버튼을 누르는 최대 횟수. 화면 구조가 다를 때 연타하지 않도록. */
    private var clickAttempts = 0

    /** 지금까지 처리하던 카톡 대기 검색어(값이 바뀌면 새 요청으로 봄). */
    private var pendingSeen: String? = null

    // ---------------------------------------------------------------- 자동 입력(여울 · 법령 앱) 상태

    /** 지금 처리하던 요청의 신원(검색어 + 요청 시각). 값이 바뀌면 새 요청으로 봅니다. */
    private var fillSeenId: String? = null

    /** 이번 요청에서 입력창에 글자를 넣는 데 성공했는지(같은 글자를 두 번 넣지 않도록). */
    private var fillDone = false

    /** 입력창을 넣은 대상 패키지. 200ms 뒤 다시 읽을 때 같은 앱인지 확인합니다. */
    private var fillPackage: String? = null

    /** 전송·검색 버튼을 눌러 본 횟수. 화면이 늦게 그려질 때 몇 번만 다시 시도합니다. */
    private var actionAttempts = 0

    /** 이미 200ms 뒤 클릭을 예약해 두었는지(이벤트가 여러 번 와도 한 번만). */
    private var actionScheduled = false

    /** 200ms 뒤(또는 재시도 시) 화면을 다시 읽고 버튼을 찾는 일. */
    private val actionRunnable = Runnable { attemptAction() }

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName == KAKAO_PACKAGE) {
            handleKakao()
            return
        }
        handleAutoFill(packageName)
    }

    override fun onInterrupt() {
        // 시스템이 서비스를 멈출 때 할 일 없음.
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // 서비스가 새로 붙으면 이전 대기는 의미가 없습니다.
        lastClickAt = 0L
        clickAttempts = 0
        pendingSeen = null
        resetFill()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // ---------------------------------------------------------------- 카카오톡

    private fun handleKakao() {
        val text = KakaoPendingSearch.peekValid() ?: return
        if (text != pendingSeen) {
            pendingSeen = text
            clickAttempts = 0
        }

        val root = rootInActiveWindow ?: return
        try {
            val editable = findEditable(root)
            if (editable != null) {
                if (fillText(editable, text)) {
                    KakaoPendingSearch.clear()
                    pendingSeen = null
                }
                return
            }
            clickSearchButton(root)
        } catch (t: Throwable) {
            // 접근성 노드는 화면이 바뀌면 금방 무효가 됩니다. 다음 이벤트에서 다시 시도합니다.
        }
    }

    // ---------------------------------------------------------------- 자동 입력(여울 · 법령 앱)

    private fun handleAutoFill(packageName: String) {
        val pending = PendingAutoFill.peekFor(packageName) ?: return
        val id = pending.text + "@" + pending.setAt
        if (id != fillSeenId) {
            fillSeenId = id
            fillDone = false
            fillPackage = null
            actionAttempts = 0
            actionScheduled = false
            mainHandler.removeCallbacks(actionRunnable)
        }
        // 이미 입력을 마쳤으면, 버튼 클릭은 예약된 [actionRunnable] 이 맡습니다.
        if (fillDone) return

        val root = rootInActiveWindow ?: return
        // 활성 창이 정말 그 패키지일 때만 손댑니다.
        if (root.packageName?.toString() != packageName) return

        try {
            val editable = findEditable(root) ?: return
            if (!fillTextWithPasteFallback(editable, pending.text)) return
            fillDone = true
            fillPackage = packageName
            if (pending.action == PendingAutoFill.Action.NONE) {
                // 입력만 하고 끝내는 요청(붙여넣기용).
                finishRequest()
                return
            }
            // v1.2.5: 글자를 넣은 직후에는 앱이 아직 마이크 버튼을 전송 버튼으로 바꾸지 않았습니다.
            // 200ms 기다렸다가 화면을 다시 읽어야 전송·검색 버튼을 제대로 찾습니다.
            scheduleAction(FILL_SETTLE_MS)
        } catch (t: Throwable) {
            // 다음 이벤트에서 다시 시도합니다.
        }
    }

    /** [delayMs] 뒤에 화면을 다시 읽고 버튼을 찾습니다(이벤트가 여러 번 와도 한 번만 예약). */
    private fun scheduleAction(delayMs: Long) {
        if (actionScheduled) return
        actionScheduled = true
        mainHandler.removeCallbacks(actionRunnable)
        mainHandler.postDelayed(actionRunnable, delayMs)
    }

    /**
     * 입력이 끝난 뒤 실행됩니다. 화면을 **다시 읽어** 분명한 전송·검색 버튼만 누릅니다.
     *
     * 분명한 버튼을 찾지 못하면 위치로 짐작해 누르지 않고(=녹음 버튼 오클릭 방지) 입력만 남긴 채 끝냅니다.
     */
    private fun attemptAction() {
        actionScheduled = false
        val pending = PendingAutoFill.peek() ?: return
        val packageName = fillPackage ?: return
        if (!PendingAutoFill.matchesPackage(packageName, pending.packageNames)) {
            finishRequest()
            return
        }

        val root = rootInActiveWindow
        val clicked = root != null &&
            root.packageName?.toString() == packageName &&
            clickActionButton(root, pending.action)

        if (clicked) {
            finishRequest()
            return
        }
        if (++actionAttempts >= MAX_ACTION_ATTEMPTS) {
            // 확실한 버튼이 끝내 보이지 않았습니다. 입력은 그대로 두고 대기열만 비웁니다(직접 누르면 됩니다).
            finishRequest()
            return
        }
        scheduleAction(ACTION_RETRY_MS * actionAttempts)
    }

    /** 요청을 끝냅니다(대기열 비우기 + 상태 초기화). */
    private fun finishRequest() {
        resetFill()
        PendingAutoFill.clear()
    }

    private fun resetFill() {
        fillSeenId = null
        fillDone = false
        fillPackage = null
        actionAttempts = 0
        actionScheduled = false
        mainHandler.removeCallbacks(actionRunnable)
    }

    // ---------------------------------------------------------------- 입력창 찾기 / 입력

    /** 화면(창) 안에서 입력 가능한 노드를 찾습니다. */
    private fun findEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var visited = 0
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            if (isEditable(node)) return node
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return null
    }

    private fun isEditable(node: AccessibilityNodeInfo): Boolean {
        if (node.isEditable) return true
        val className = node.className?.toString().orEmpty()
        return className.endsWith("EditText") || className.endsWith("AutoCompleteTextView")
    }

    /** 입력창에 이름을 넣습니다. 성공했을 때만 true. */
    private fun fillText(node: AccessibilityNodeInfo, text: String): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /**
     * v1.2.4: `ACTION_SET_TEXT` 를 먼저 쓰고, 그걸 받지 않는 입력창이면
     * 클립보드에 복사해 둔 검색어를 `ACTION_FOCUS` + `ACTION_PASTE` 로 붙여넣습니다.
     */
    private fun fillTextWithPasteFallback(node: AccessibilityNodeInfo, text: String): Boolean {
        if (fillText(node, text)) return true
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
    }

    // ---------------------------------------------------------------- 검색 버튼 찾기 / 클릭

    private fun clickSearchButton(root: AccessibilityNodeInfo): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (lastClickAt != 0L && now - lastClickAt < CLICK_COOLDOWN_MS) return false
        if (clickAttempts >= MAX_CLICKS) return false

        var visited = 0
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            if (looksLikeSearch(node)) {
                val target = clickableSelfOrAncestor(node)
                if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    lastClickAt = now
                    clickAttempts++
                    return true
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return false
    }

    /** contentDescription·viewId·표시 글자로 검색 버튼을 알아봅니다. */
    private fun looksLikeSearch(node: AccessibilityNodeInfo): Boolean {
        val viewId = node.viewIdResourceName?.lowercase().orEmpty()
        if (viewId.contains("search")) return true

        val description = node.contentDescription?.toString()?.trim().orEmpty()
        if (description.contains("검색") || description.contains("search", ignoreCase = true)) return true

        // 아이콘에 설명이 없고 글자만 "검색"인 경우(툴바 오른쪽 버튼 등).
        val label = node.text?.toString()?.trim().orEmpty()
        return label == "검색" || label.equals("search", ignoreCase = true)
    }

    // ---------------------------------------------------------------- 전송·검색 버튼 찾기 / 클릭 (v1.2.5)

    /**
     * [action]에 맞는 버튼을 찾아 누릅니다.
     *
     *  - 글자·설명이 `보내기`·`전송`·`send`(전송) 또는 `검색`·`search`(검색)인 노드만 후보입니다([AutoFillRules]).
     *  - `녹음`·`마이크`·`음성`·`mic`·`record`·`voice` 가 섞인 노드는 후보에서 빠집니다.
     *  - 글자·설명이 그 단어 하나뿐인 버튼([AutoFillRules.STRONG])을 먼저 누르고,
     *    없을 때만 그 단어가 들어 있는 버튼([AutoFillRules.WEAK])을 누릅니다.
     *  - 위치로 짐작하는 폴백은 v1.2.5에서 없앴습니다(녹음 버튼 오클릭의 원인).
     */
    private fun clickActionButton(root: AccessibilityNodeInfo, action: PendingAutoFill.Action): Boolean {
        var best: AccessibilityNodeInfo? = null
        var bestScore = AutoFillRules.NONE

        var visited = 0
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            if (!isEditable(node)) {
                val score = AutoFillRules.score(
                    action,
                    node.text?.toString(),
                    node.contentDescription?.toString()
                )
                if (score == AutoFillRules.STRONG) {
                    val target = clickableSelfOrAncestor(node)
                    if (target != null && target.isEnabled &&
                        target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    ) {
                        return true
                    }
                } else if (score > bestScore) {
                    // 확실한 버튼이 없을 때를 대비해 '들어 있는' 후보 하나를 기억해 둡니다.
                    val target = clickableSelfOrAncestor(node)
                    if (target != null && target.isEnabled) {
                        best = target
                        bestScore = score
                    }
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return best?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    /** 노드 자신이 클릭 불가면 가까운 부모(최대 4단계) 중 클릭 가능한 노드를 씁니다. */
    private fun clickableSelfOrAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < MAX_PARENT_DEPTH) {
            if (current.isClickable && current.isEnabled) return current
            current = current.parent
            depth++
        }
        return null
    }

    private companion object {
        const val KAKAO_PACKAGE = "com.kakao.talk"

        /** 검색 버튼 중복 클릭 방지 시간. */
        const val CLICK_COOLDOWN_MS = 600L

        /** 대기 검색어 하나당 검색 버튼 클릭 상한. */
        const val MAX_CLICKS = 3

        /** 글자를 넣은 뒤 화면이 전송·검색 버튼으로 바뀌기를 기다리는 시간(v1.2.5). */
        const val FILL_SETTLE_MS = 200L

        /** 전송·검색 버튼을 다시 찾기 전에 기다리는 시간(시도할수록 조금씩 늘립니다). */
        const val ACTION_RETRY_MS = 250L

        /** 전송·검색 버튼을 찾아보는 최대 횟수. */
        const val MAX_ACTION_ATTEMPTS = 5

        /** 노드 탐색 상한(아주 깊은 화면에서도 한 번에 끝나도록). */
        const val MAX_NODES = 900

        const val MAX_PARENT_DEPTH = 4
    }
}
