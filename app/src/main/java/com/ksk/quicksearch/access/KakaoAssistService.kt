package com.ksk.quicksearch.access

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ksk.quicksearch.core.KakaoPendingSearch
import com.ksk.quicksearch.core.PicklePendingFill

/**
 * 퀵서치의 **자동 입력 접근성 서비스** (v1.1.3 → v1.2.4).
 *
 * 클래스 이름과 매니페스트 선언은 v1.1.3 그대로라, 성국님이 이미 켜 둔 접근성 권한을 다시 설정할 필요가 없습니다.
 * 안에서 하는 일만 두 갈래로 늘었고, **대기열에 값이 있을 때만** 화면을 읽습니다.
 *
 *  1) 카카오톡(`com.kakao.talk`) — 퀵서치에서 카톡 버튼을 누른 뒤 15초([KakaoPendingSearch])
 *     - 화면에 이미 검색용 `EditText`가 있으면 `ACTION_SET_TEXT`로 이름을 넣고 대기를 지웁니다.
 *     - 아직 없으면 contentDescription·viewId에 search가 있는 노드를 찾아 `ACTION_CLICK`(600ms 쿨다운).
 *  2) Pickle(여울) — 퀵서치에서 **여울 버튼**을 누른 뒤 8초([PicklePendingFill])
 *     - 대상 창(Pickle 패키지, 또는 패키지명에 pickle 포함)이면 입력창(`isEditable`/`EditText`)을 찾아
 *       `ACTION_SET_TEXT`로 넣고(실패하면 `ACTION_FOCUS` + `ACTION_PASTE`),
 *       `보내기`·`전송`·`Send` 로 읽히는 버튼(없으면 입력창과 같은 줄 오른쪽의 클릭 가능한 버튼)을 눌러 전송합니다.
 *     - 중복 전송을 막기 위해 입력·전송을 한 번 처리한 뒤 대기열을 즉시 비웁니다.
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

    // ---------------------------------------------------------------- Pickle(여울) 자동 입력 상태

    /** 지금 처리하던 Pickle 대기 검색어. */
    private var pickleSeen: String? = null

    /** 이번 요청에서 입력창에 글자를 넣는 데 성공했는지(같은 글자를 두 번 넣지 않도록). */
    private var pickleFilled = false

    /** 전송 버튼을 눌러 본 횟수. 화면이 늦게 그려질 때 몇 번만 다시 시도합니다. */
    private var pickleSendAttempts = 0

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName == KAKAO_PACKAGE) {
            handleKakao()
            return
        }
        handlePickle(packageName)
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
        resetPickle()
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

    // ---------------------------------------------------------------- Pickle(여울)

    private fun handlePickle(packageName: String) {
        val pending = PicklePendingFill.peekFor(packageName) ?: return
        if (pending.text != pickleSeen) {
            pickleSeen = pending.text
            pickleFilled = false
            pickleSendAttempts = 0
        }

        val root = rootInActiveWindow ?: return
        // 활성 창이 정말 그 패키지일 때만 손댑니다.
        if (root.packageName?.toString() != packageName) return

        try {
            val editable = findEditable(root) ?: return
            if (!pickleFilled) {
                if (!fillTextWithPasteFallback(editable, pending.text)) return
                pickleFilled = true
            }
            if (!pending.autoSend) {
                resetPickle()
                PicklePendingFill.clear()
                return
            }
            if (clickSendButton(root, editable)) {
                // 한 번 보냈으면 바로 비웁니다(중복 전송 방지).
                resetPickle()
                PicklePendingFill.clear()
            } else if (++pickleSendAttempts >= MAX_SEND_ATTEMPTS) {
                // 전송 버튼을 찾지 못했습니다. 입력은 그대로 두고 대기열만 비웁니다(직접 누르면 됩니다).
                resetPickle()
                PicklePendingFill.clear()
            }
        } catch (t: Throwable) {
            // 다음 이벤트에서 다시 시도합니다.
        }
    }

    private fun resetPickle() {
        pickleSeen = null
        pickleFilled = false
        pickleSendAttempts = 0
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

    // ---------------------------------------------------------------- 전송 버튼 찾기 / 클릭 (v1.2.4)

    /**
     * 전송 버튼을 찾아 누릅니다.
     *  1) `보내기` · `전송` · `Send` 로 읽히는 노드(글자 또는 contentDescription)
     *  2) 없으면 **입력창과 같은 줄의 오른쪽**에 있는 클릭 가능한 노드 중 가장 작은 것(전송 아이콘 버튼)
     */
    private fun clickSendButton(root: AccessibilityNodeInfo, editable: AccessibilityNodeInfo): Boolean {
        var visited = 0
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            if (!isEditable(node) && looksLikeSend(node)) {
                val target = clickableSelfOrAncestor(node)
                if (target != null && target.isEnabled &&
                    target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                ) {
                    return true
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return clickSendByPosition(root, editable)
    }

    /** 입력창과 같은 줄(세로로 겹침)의 오른쪽에 붙은, 가장 작은 클릭 가능 노드를 누릅니다. */
    private fun clickSendByPosition(root: AccessibilityNodeInfo, editable: AccessibilityNodeInfo): Boolean {
        val anchor = Rect()
        editable.getBoundsInScreen(anchor)
        if (anchor.width() <= 0 || anchor.height() <= 0) return false
        val tolerance = (SEND_ROW_TOLERANCE_DP * resources.displayMetrics.density).toInt()

        var best: AccessibilityNodeInfo? = null
        var bestArea = Int.MAX_VALUE
        var visited = 0
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            if (node.isClickable && node.isEnabled && !isEditable(node)) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                val sameRow = bounds.top < anchor.bottom && bounds.bottom > anchor.top
                val rightSide = bounds.left >= anchor.right - tolerance
                val area = bounds.width() * bounds.height()
                if (sameRow && rightSide && area > 0 && area < bestArea) {
                    best = node
                    bestArea = area
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                queue.add(child)
            }
        }
        return best?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    /** 글자나 설명이 보내기·전송·Send를 가리키는가. */
    private fun looksLikeSend(node: AccessibilityNodeInfo): Boolean {
        val text = node.text?.toString()?.trim().orEmpty()
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        val compact = (text + " " + description).replace(" ", "").lowercase()
        if (compact.isBlank()) return false
        return compact.contains("보내기") || compact.contains("전송") || compact.contains("send")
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

        /** Pickle 전송 버튼을 다시 시도하는 최대 횟수. */
        const val MAX_SEND_ATTEMPTS = 5

        /** 같은 줄 판단의 여유(입력창 오른쪽 끝에서 이만큼 왼쪽까지 인정). */
        const val SEND_ROW_TOLERANCE_DP = 12

        /** 노드 탐색 상한(아주 깊은 화면에서도 한 번에 끝나도록). */
        const val MAX_NODES = 900

        const val MAX_PARENT_DEPTH = 4
    }
}
