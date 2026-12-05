package com.ksk.quicksearch.access

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ksk.quicksearch.core.KakaoPendingSearch

/**
 * 카카오톡 검색창 자동 입력 접근성 서비스 (v1.1.3).
 *
 * 동작은 **퀵서치에서 카톡 버튼을 눌러 [KakaoPendingSearch]에 이름이 걸려 있을 때(15초)** 뿐입니다.
 * 그 밖에는 카톡 이벤트를 받아도 곧바로 돌아가므로 화면을 읽지 않습니다.
 *
 *  1) 화면에 이미 검색용 `EditText`가 있으면 → `ACTION_SET_TEXT`로 이름을 넣고 대기를 지웁니다.
 *  2) 아직 없으면 → `contentDescription`에 "검색"/"Search"가 있거나 `viewIdResourceName`에
 *     "search"가 들어간 클릭 가능한 노드를 찾아 `ACTION_CLICK`(600ms 쿨다운).
 *     검색 화면이 열리면 다음 이벤트에서 1)이 실행됩니다.
 */
class KakaoAssistService : AccessibilityService() {

    /** 마지막 검색 버튼 클릭 시각(중복 클릭 방지). */
    private var lastClickAt = 0L

    /** 대기 검색어 하나당 검색 버튼을 누르는 최대 횟수. 화면 구조가 다를 때 연타하지 않도록. */
    private var clickAttempts = 0

    /** 지금까지 처리하던 대기 검색어(값이 바뀌면 새 요청으로 봄). */
    private var pendingSeen: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.packageName?.toString() != KAKAO_PACKAGE) return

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

    override fun onInterrupt() {
        // 시스템이 서비스를 멈출 때 할 일 없음.
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // 서비스가 새로 붙으면 이전 대기는 의미가 없습니다.
        lastClickAt = 0L
        clickAttempts = 0
        pendingSeen = null
    }

    // ---------------------------------------------------------------- 검색창 찾기 / 입력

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

        /** 노드 탐색 상한(아주 깊은 화면에서도 한 번에 끝나도록). */
        const val MAX_NODES = 900

        const val MAX_PARENT_DEPTH = 4
    }
}
