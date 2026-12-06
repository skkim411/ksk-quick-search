package com.ksk.quicksearch.core

/**
 * v1.2.5: 접근성 자동 입력이 **어떤 버튼을 눌러도 되는지** 판단하는 규칙.
 *
 * v1.2.4에서는 전송 버튼을 못 찾으면 입력창과 같은 줄 오른쪽의 가장 작은 버튼을 눌렀는데,
 * 피클 앱이 글자를 넣은 직후 마이크(녹음) 버튼을 전송 버튼으로 바꾸기 전이라 그 녹음 버튼이
 * 눌리는 일이 많았습니다. 그래서 v1.2.5부터는
 *
 *  - `녹음` · `마이크` · `음성` · `mic` · `record` · `voice` 가 글자나 설명에 있으면 **무조건 제외**하고,
 *  - `보내기` · `전송` · `send`(전송), `검색` · `search`(검색) 가 **분명히 적힌 버튼만** 후보로 삼고,
 *  - 그런 버튼이 없으면 위치로 짐작해 누르지 않고 입력만 남긴 채 끝냅니다.
 *
 * 안드로이드 API를 쓰지 않는 순수 함수라 JVM 단위 테스트로 그대로 확인합니다.
 */
object AutoFillRules {

    /** 눌러도 되는 후보가 아님. */
    const val NONE = 0

    /** 글자·설명에 단어가 들어 있음. */
    const val WEAK = 1

    /** 글자·설명이 그 단어 하나와 같음(가장 확실). */
    const val STRONG = 2

    /** 마이크·녹음 계열을 가리키는 말. 하나라도 있으면 후보에서 뺍니다. */
    val MIC_WORDS: List<String> = listOf("녹음", "마이크", "음성", "mic", "record", "voice")

    /** 전송 버튼을 가리키는 말. */
    val SEND_WORDS: List<String> = listOf("보내기", "전송", "send")

    /** 검색 버튼을 가리키는 말. */
    val SEARCH_WORDS: List<String> = listOf("검색", "search")

    /**
     * 노드의 `text`·`contentDescription`을 비교하기 좋게 합칩니다(공백 제거 · 소문자).
     * 화면 낭독 설명은 `보내기` 처럼 띄어 쓰기도, `보내기버튼` 처럼 붙여 쓰기도 해서 공백을 지웁니다.
     */
    fun compact(text: String?, description: String?): String =
        ((text ?: "") + " " + (description ?: ""))
            .replace(" ", "")
            .replace("\u00A0", "")
            .trim()
            .lowercase()

    /** 글자나 설명이 마이크(녹음) 버튼을 가리키는가. */
    fun isMicLike(text: String?, description: String?): Boolean {
        val label = compact(text, description)
        if (label.isEmpty()) return false
        return MIC_WORDS.any { label.contains(it) }
    }

    /** 전송 버튼으로 볼 수 있는가(마이크 계열은 언제나 제외). */
    fun isSendLike(text: String?, description: String?): Boolean =
        score(PendingAutoFill.Action.SEND, text, description) > NONE

    /** 검색 버튼으로 볼 수 있는가(마이크 계열은 언제나 제외). */
    fun isSearchLike(text: String?, description: String?): Boolean =
        score(PendingAutoFill.Action.SEARCH, text, description) > NONE

    /** [action]에 맞는 버튼일 때 얼마나 확실한지([NONE] · [WEAK] · [STRONG]). */
    fun score(action: PendingAutoFill.Action, text: String?, description: String?): Int {
        if (action == PendingAutoFill.Action.NONE) return NONE
        // 녹음·마이크 버튼은 설명에 '보내기'가 섞여 있어도 절대 누르지 않습니다.
        if (isMicLike(text, description)) return NONE
        val label = compact(text, description)
        if (label.isEmpty()) return NONE
        val words = when (action) {
            PendingAutoFill.Action.SEND -> SEND_WORDS
            PendingAutoFill.Action.SEARCH -> SEARCH_WORDS
            PendingAutoFill.Action.NONE -> emptyList()
        }
        var best = NONE
        for (word in words) {
            if (label == word) return STRONG
            if (label.contains(word)) best = WEAK
        }
        return best
    }

    /** [action]을 수행할 버튼으로 눌러도 되는가(= 확실한 후보가 있는가). */
    fun canClick(action: PendingAutoFill.Action, text: String?, description: String?): Boolean =
        score(action, text, description) > NONE
}
